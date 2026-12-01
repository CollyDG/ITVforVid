package com.example.itv.domain.sleep

import com.example.itv.domain.records.RestInterval
import kotlin.math.abs

/**
 * Recorded passive screen-on sleep episode where the user stopped interacting during the night
 * (e.g., fell asleep watching a long-form video with KEEP_SCREEN_ON) before the screen finally
 * turned off — either via our 30s auto-lock or by briefly waking up later to press Power.
 */
data class PassiveSleepEpisode(
    /** Wall-clock ms when the user's last direct touch/scroll/app-switch occurred. */
    val lastInteractionWallMs: Long,
    /** Estimated actual sleep onset (`lastInteractionWallMs + onsetBufferMs`). */
    val estimatedSleepOnsetWallMs: Long,
    /** Wall-clock ms when the screen finally turned off. */
    val screenOffWallMs: Long,
    /** True when turned off by our 30s "Are you asleep?" auto-lock; false if user woke briefly to turn off. */
    val autoLocked: Boolean,
    /** Brief wake-to-turn-off interaction duration in ms (0 if autoLocked or immediate power press). */
    val preScreenOffBriefUseMs: Long = 0L,
)

/**
 * Action emitted by [PassiveSleepMonitorTracker.evaluateTick].
 */
sealed interface PassiveSleepAction {
    data object None : PassiveSleepAction
    data class ShowAreYouAsleepPrompt(val countdownMs: Long) : PassiveSleepAction
}

/**
 * Pure, O(1), zero-allocation state machine tracking passive nighttime screen-on stillness:
 *
 * 1. Real-time protection: When in bedtime window + dark ambient + prolonged lack of direct
 *    user gestures (25 min) + prolonged physical stillness (10 min stationary, or 45 min
 *    fallback without motion), requests a quiet 30s "혹시 주무시나요?" floating banner.
 *    - If the user touches/dismisses it: enters a 45-min awake cooldown (zero nagging).
 *    - If 30s elapses untouched: caller locks the screen and records a [PassiveSleepEpisode].
 * 2. Retroactive brief-wake capture: If the user falls asleep with the screen on and wakes up
 *    hours later to pause/stop a video and press Power within 90s, preserves the prior passive
 *    stillness candidate across that 90s grace window so [onScreenOff] still captures the real
 *    onset instead of discarding it on the single wake-up tap.
 */
class PassiveSleepMonitorTracker {

    private data class PendingPassiveCandidate(
        val lastInteractionWallMs: Long,
        val lastInteractionElapsedMs: Long,
        val stillnessConfirmed: Boolean,
        val firstWakeInteractionWallMs: Long,
        val firstWakeInteractionElapsedMs: Long,
    )

    private var lastTickElapsedMs: Long = 0L
    private var lastInteractionElapsedMs: Long = 0L
    private var lastInteractionWallMs: Long = 0L

    private var stationaryAccumulatedMs: Long = 0L
    private var darkBedtimePassiveMs: Long = 0L
    private var lastSawBedtimeDark: Boolean = false
    private var lastSawBedtimeDimIndoor: Boolean = false

    private var awakeCooldownUntilElapsedMs: Long = 0L
    private var promptShowing: Boolean = false
    private var pendingCandidate: PendingPassiveCandidate? = null

    fun isPromptShowing(): Boolean = promptShowing

    /**
     * Records a genuine direct user gesture (click, scroll, typing, deliberate app switch,
     * or screen unlock). Never call for passive system notifications or content updates.
     */
    fun onUserInteraction(nowElapsedMs: Long, nowWallMs: Long, isTestMode: Boolean = false) {
        if (lastInteractionElapsedMs > 0L) {
            promoteToPendingCandidateIfQualified(nowElapsedMs, nowWallMs, isTestMode)
        }
        lastInteractionElapsedMs = nowElapsedMs
        lastInteractionWallMs = nowWallMs
        lastTickElapsedMs = nowElapsedMs
        stationaryAccumulatedMs = 0L
        darkBedtimePassiveMs = 0L
        promptShowing = false
    }

    /**
     * Called when the user explicitly confirms they are still awake on the "혹시 주무시나요?" prompt
     * (or interacts while the prompt is visible). Enters a 45-minute cooldown and discards any
     * pending passive sleep candidate.
     */
    fun onPromptDismissedAwake(nowElapsedMs: Long, nowWallMs: Long, isTestMode: Boolean) {
        promptShowing = false
        pendingCandidate = null
        lastInteractionElapsedMs = nowElapsedMs
        lastInteractionWallMs = nowWallMs
        lastTickElapsedMs = nowElapsedMs
        stationaryAccumulatedMs = 0L
        darkBedtimePassiveMs = 0L
        awakeCooldownUntilElapsedMs = nowElapsedMs + awakeCooldownMs(isTestMode)
    }

    /**
     * Evaluates current passive stillness in O(1) while the screen is unlocked and outside ITV.
     *
     * Supports two ambient tiers during bedtime:
     * - Dark room ([isDarkAmbient], <= 25 lux): prompt after 25m untouched + 10m stationary (or 45m dark fallback).
     * - Dim bedside lamp / TV glow ([isDimIndoorAmbient], 25..80 lux): stricter stationary requirement,
     *   prompt after 35m untouched + 15m stationary (never triggers without stillness or in bright rooms).
     */
    fun evaluateTick(
        nowElapsedMs: Long,
        nowWallMs: Long,
        isBedtimeWindow: Boolean,
        isStationary: Boolean,
        isDarkAmbient: Boolean,
        allowAutoLockPrompt: Boolean,
        isOverlayOrModalBusy: Boolean,
        isTestMode: Boolean,
        isDimIndoorAmbient: Boolean = false,
    ): PassiveSleepAction {
        if (lastInteractionElapsedMs == 0L) {
            lastInteractionElapsedMs = nowElapsedMs
            lastInteractionWallMs = nowWallMs
            lastTickElapsedMs = nowElapsedMs
            return PassiveSleepAction.None
        }

        val deltaMs = (nowElapsedMs - lastTickElapsedMs).coerceIn(0L, MAX_TICK_DELTA_MS)
        lastTickElapsedMs = nowElapsedMs

        // Expire pending brief-wake candidate if user stayed awake interacting past grace window.
        val pending = pendingCandidate
        if (pending != null && (nowElapsedMs - pending.firstWakeInteractionElapsedMs) > briefWakeToScreenOffMaxMs(isTestMode)) {
            pendingCandidate = null
        }

        val inNightDark = isBedtimeWindow && isDarkAmbient
        val inNightDimIndoor = isBedtimeWindow && !isDarkAmbient && isDimIndoorAmbient
        lastSawBedtimeDark = inNightDark
        lastSawBedtimeDimIndoor = inNightDimIndoor

        if (inNightDark) {
            darkBedtimePassiveMs += deltaMs
        } else {
            darkBedtimePassiveMs = 0L
        }

        if (isStationary) {
            stationaryAccumulatedMs += deltaMs
        } else {
            // User picked up the phone (e.g., woke up to turn it off): preserve candidate for 90s.
            promoteToPendingCandidateIfQualified(nowElapsedMs, nowWallMs, isTestMode)
            stationaryAccumulatedMs = 0L
        }

        if (!allowAutoLockPrompt || promptShowing || isOverlayOrModalBusy) {
            return PassiveSleepAction.None
        }
        if ((!inNightDark && !inNightDimIndoor) || nowElapsedMs < awakeCooldownUntilElapsedMs) {
            return PassiveSleepAction.None
        }

        val noInteractionMs = (nowElapsedMs - lastInteractionElapsedMs).coerceAtLeast(0L)
        val darkQualified = inNightDark && (
            (noInteractionMs >= promptNoInteractionMs(isTestMode) &&
                stationaryAccumulatedMs >= minStationaryForPromptMs(isTestMode)) ||
                (noInteractionMs >= prolongedDarkFallbackMs(isTestMode) &&
                    darkBedtimePassiveMs >= prolongedDarkFallbackMs(isTestMode))
            )
        val dimIndoorQualified = inNightDimIndoor &&
            noInteractionMs >= dimPromptNoInteractionMs(isTestMode) &&
            stationaryAccumulatedMs >= dimMinStationaryForPromptMs(isTestMode)

        if (darkQualified || dimIndoorQualified) {
            promptShowing = true
            return PassiveSleepAction.ShowAreYouAsleepPrompt(promptCountdownMs(isTestMode))
        }
        return PassiveSleepAction.None
    }

    /**
     * Called when the 30-second "혹시 주무시나요?" countdown expires untouched and we auto-lock.
     */
    fun onAutoLockTriggered(nowElapsedMs: Long, nowWallMs: Long, isTestMode: Boolean): PassiveSleepEpisode? {
        promptShowing = false
        val episode = buildEpisodeIfValid(
            lastIntWallMs = lastInteractionWallMs,
            screenOffWallMs = nowWallMs,
            autoLocked = true,
            preScreenOffBriefUseMs = 0L,
            isTestMode = isTestMode,
        )
        resetForScreenOff(nowElapsedMs)
        return episode
    }

    /**
     * Called if auto-lock could not actually lock the screen (e.g. Accessibility lock unavailable).
     * Applies prompt cooldown to avoid repeated banners while preserving [lastInteractionWallMs]
     * so retroactive backtracking still works when the screen eventually turns off.
     */
    fun onAutoLockFailed(nowElapsedMs: Long, isTestMode: Boolean) {
        promptShowing = false
        awakeCooldownUntilElapsedMs = nowElapsedMs + awakeCooldownMs(isTestMode)
    }

    /**
     * Called when the screen turns off (`ACTION_SCREEN_OFF`).
     * Captures either an active passive stillness period or a recent pending brief-wake candidate
     * (user woke up after hours of passive screen-on sleep, tapped pause/home, and turned off
     * the screen within 90 seconds).
     */
    fun onScreenOff(nowElapsedMs: Long, nowWallMs: Long, isTestMode: Boolean): PassiveSleepEpisode? {
        promptShowing = false
        val activeQualified = isCurrentlyQualifiedForRetroactive(nowElapsedMs, isTestMode)
        val episode = when {
            activeQualified -> buildEpisodeIfValid(
                lastIntWallMs = lastInteractionWallMs,
                screenOffWallMs = nowWallMs,
                autoLocked = false,
                preScreenOffBriefUseMs = 0L,
                isTestMode = isTestMode,
            )

            else -> {
                val cand = pendingCandidate
                if (cand != null &&
                    (nowElapsedMs - cand.firstWakeInteractionElapsedMs) <= briefWakeToScreenOffMaxMs(isTestMode)
                ) {
                    buildEpisodeIfValid(
                        lastIntWallMs = cand.lastInteractionWallMs,
                        screenOffWallMs = nowWallMs,
                        autoLocked = false,
                        preScreenOffBriefUseMs = (nowWallMs - cand.firstWakeInteractionWallMs).coerceAtLeast(0L),
                        isTestMode = isTestMode,
                    )
                } else {
                    null
                }
            }
        }
        resetForScreenOff(nowElapsedMs)
        return episode
    }

    fun reset() {
        lastTickElapsedMs = 0L
        lastInteractionElapsedMs = 0L
        lastInteractionWallMs = 0L
        stationaryAccumulatedMs = 0L
        darkBedtimePassiveMs = 0L
        lastSawBedtimeDark = false
        lastSawBedtimeDimIndoor = false
        awakeCooldownUntilElapsedMs = 0L
        promptShowing = false
        pendingCandidate = null
    }

    private fun resetForScreenOff(nowElapsedMs: Long) {
        lastTickElapsedMs = nowElapsedMs
        lastInteractionElapsedMs = 0L
        lastInteractionWallMs = 0L
        stationaryAccumulatedMs = 0L
        darkBedtimePassiveMs = 0L
        lastSawBedtimeDark = false
        lastSawBedtimeDimIndoor = false
        promptShowing = false
        pendingCandidate = null
    }

    private fun isCurrentlyQualifiedForRetroactive(nowElapsedMs: Long, isTestMode: Boolean): Boolean {
        if (lastInteractionElapsedMs <= 0L || lastInteractionWallMs <= 0L) return false
        val noInteractionMs = (nowElapsedMs - lastInteractionElapsedMs).coerceAtLeast(0L)
        val stationaryCase = lastSawBedtimeDark &&
            noInteractionMs >= minRetroactiveNoInteractionMs(isTestMode) &&
            stationaryAccumulatedMs >= minStationaryForRetroactiveMs(isTestMode)
        val prolongedDarkCase = lastSawBedtimeDark &&
            noInteractionMs >= prolongedRetroactiveNoInteractionMs(isTestMode) &&
            darkBedtimePassiveMs >= minRetroactiveNoInteractionMs(isTestMode)
        val dimIndoorStationaryCase = lastSawBedtimeDimIndoor &&
            noInteractionMs >= dimMinRetroactiveNoInteractionMs(isTestMode) &&
            stationaryAccumulatedMs >= dimMinStationaryForRetroactiveMs(isTestMode)
        return stationaryCase || prolongedDarkCase || dimIndoorStationaryCase
    }

    private fun promoteToPendingCandidateIfQualified(
        nowElapsedMs: Long,
        nowWallMs: Long,
        isTestMode: Boolean,
    ) {
        if (pendingCandidate != null) return
        if (!isCurrentlyQualifiedForRetroactive(nowElapsedMs, isTestMode)) return
        pendingCandidate = PendingPassiveCandidate(
            lastInteractionWallMs = lastInteractionWallMs,
            lastInteractionElapsedMs = lastInteractionElapsedMs,
            stillnessConfirmed = stationaryAccumulatedMs >= minStationaryForRetroactiveMs(isTestMode),
            firstWakeInteractionWallMs = nowWallMs,
            firstWakeInteractionElapsedMs = nowElapsedMs,
        )
    }

    private fun buildEpisodeIfValid(
        lastIntWallMs: Long,
        screenOffWallMs: Long,
        autoLocked: Boolean,
        preScreenOffBriefUseMs: Long,
        isTestMode: Boolean,
    ): PassiveSleepEpisode? {
        if (lastIntWallMs <= 0L || screenOffWallMs <= lastIntWallMs) return null
        val bufferMs = onsetBufferMs(isTestMode)
        val estimatedOnset = (lastIntWallMs + bufferMs).coerceAtMost(screenOffWallMs)
        if (estimatedOnset >= screenOffWallMs) return null
        val passiveSpan = screenOffWallMs - estimatedOnset
        if (passiveSpan < minEffectiveBacktrackMs(isTestMode)) return null
        return PassiveSleepEpisode(
            lastInteractionWallMs = lastIntWallMs,
            estimatedSleepOnsetWallMs = estimatedOnset,
            screenOffWallMs = screenOffWallMs,
            autoLocked = autoLocked,
            preScreenOffBriefUseMs = preScreenOffBriefUseMs,
        )
    }

    companion object {
        private const val MAX_TICK_DELTA_MS = 15_000L

        const val PROMPT_NO_INTERACTION_MS = 25 * 60_000L
        const val MIN_STATIONARY_FOR_PROMPT_MS = 10 * 60_000L
        const val PROLONGED_DARK_FALLBACK_MS = 45 * 60_000L
        const val DIM_PROMPT_NO_INTERACTION_MS = 35 * 60_000L
        const val DIM_MIN_STATIONARY_FOR_PROMPT_MS = 15 * 60_000L
        const val PROMPT_COUNTDOWN_MS = 30_000L
        const val AWAKE_COOLDOWN_MS = 45 * 60_000L

        const val MIN_RETROACTIVE_NO_INTERACTION_MS = 20 * 60_000L
        const val MIN_STATIONARY_FOR_RETROACTIVE_MS = 10 * 60_000L
        const val DIM_MIN_RETROACTIVE_NO_INTERACTION_MS = 30 * 60_000L
        const val DIM_MIN_STATIONARY_FOR_RETROACTIVE_MS = 15 * 60_000L
        const val PROLONGED_RETROACTIVE_NO_INTERACTION_MS = 35 * 60_000L
        const val BRIEF_WAKE_TO_SCREEN_OFF_MAX_MS = 90_000L
        const val ONSET_BUFFER_MS = 10 * 60_000L
        const val MIN_EFFECTIVE_BACKTRACK_MS = 5 * 60_000L

        // Compact thresholds for in-app test mode
        const val TEST_PROMPT_NO_INTERACTION_MS = 25_000L
        const val TEST_MIN_STATIONARY_FOR_PROMPT_MS = 10_000L
        const val TEST_PROLONGED_DARK_FALLBACK_MS = 40_000L
        const val TEST_DIM_PROMPT_NO_INTERACTION_MS = 35_000L
        const val TEST_DIM_MIN_STATIONARY_FOR_PROMPT_MS = 15_000L
        const val TEST_PROMPT_COUNTDOWN_MS = 10_000L
        const val TEST_AWAKE_COOLDOWN_MS = 30_000L
        const val TEST_MIN_RETROACTIVE_NO_INTERACTION_MS = 20_000L
        const val TEST_MIN_STATIONARY_FOR_RETROACTIVE_MS = 8_000L
        const val TEST_DIM_MIN_RETROACTIVE_NO_INTERACTION_MS = 30_000L
        const val TEST_DIM_MIN_STATIONARY_FOR_RETROACTIVE_MS = 12_000L
        const val TEST_PROLONGED_RETROACTIVE_NO_INTERACTION_MS = 30_000L
        const val TEST_BRIEF_WAKE_TO_SCREEN_OFF_MAX_MS = 20_000L
        const val TEST_ONSET_BUFFER_MS = 5_000L
        const val TEST_MIN_EFFECTIVE_BACKTRACK_MS = 5_000L

        fun promptNoInteractionMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_PROMPT_NO_INTERACTION_MS else PROMPT_NO_INTERACTION_MS

        fun minStationaryForPromptMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_MIN_STATIONARY_FOR_PROMPT_MS else MIN_STATIONARY_FOR_PROMPT_MS

        fun prolongedDarkFallbackMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_PROLONGED_DARK_FALLBACK_MS else PROLONGED_DARK_FALLBACK_MS

        fun dimPromptNoInteractionMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_DIM_PROMPT_NO_INTERACTION_MS else DIM_PROMPT_NO_INTERACTION_MS

        fun dimMinStationaryForPromptMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_DIM_MIN_STATIONARY_FOR_PROMPT_MS else DIM_MIN_STATIONARY_FOR_PROMPT_MS

        fun promptCountdownMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_PROMPT_COUNTDOWN_MS else PROMPT_COUNTDOWN_MS

        fun awakeCooldownMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_AWAKE_COOLDOWN_MS else AWAKE_COOLDOWN_MS

        fun minRetroactiveNoInteractionMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_MIN_RETROACTIVE_NO_INTERACTION_MS else MIN_RETROACTIVE_NO_INTERACTION_MS

        fun minStationaryForRetroactiveMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_MIN_STATIONARY_FOR_RETROACTIVE_MS else MIN_STATIONARY_FOR_RETROACTIVE_MS

        fun dimMinRetroactiveNoInteractionMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_DIM_MIN_RETROACTIVE_NO_INTERACTION_MS else DIM_MIN_RETROACTIVE_NO_INTERACTION_MS

        fun dimMinStationaryForRetroactiveMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_DIM_MIN_STATIONARY_FOR_RETROACTIVE_MS else DIM_MIN_STATIONARY_FOR_RETROACTIVE_MS

        fun prolongedRetroactiveNoInteractionMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_PROLONGED_RETROACTIVE_NO_INTERACTION_MS else PROLONGED_RETROACTIVE_NO_INTERACTION_MS

        fun briefWakeToScreenOffMaxMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_BRIEF_WAKE_TO_SCREEN_OFF_MAX_MS else BRIEF_WAKE_TO_SCREEN_OFF_MAX_MS

        fun onsetBufferMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_ONSET_BUFFER_MS else ONSET_BUFFER_MS

        fun minEffectiveBacktrackMs(isTestMode: Boolean): Long =
            if (isTestMode) TEST_MIN_EFFECTIVE_BACKTRACK_MS else MIN_EFFECTIVE_BACKTRACK_MS
    }
}

/**
 * Pure retroactive backtracking helper applied to OS [RestInterval]s before final sleep selection.
 */
object PassiveSleepBacktracker {
    /** Max allowed clock/flush skew between ACTION_SCREEN_OFF and OS SCREEN_NON_INTERACTIVE. */
    const val SCREEN_OFF_MATCH_TOLERANCE_MS: Long = 3 * 60_000L

    /** Minimum real screen-off duration after passive stillness to accept backtracking (prevents evening false positives). */
    const val MIN_POST_PASSIVE_SCREEN_OFF_MS: Long = 30 * 60_000L

    /** Hard cap on how far back a single passive episode can extend sleep onset (6 hours). */
    const val MAX_BACKTRACK_SPAN_MS: Long = 6L * 60 * 60 * 1000L

    internal fun apply(
        intervals: List<RestInterval>,
        episodes: List<PassiveSleepEpisode>,
    ): List<RestInterval> {
        if (intervals.isEmpty() || episodes.isEmpty()) return intervals

        val sortedIntervals = intervals.sortedBy { it.start }
        val result = ArrayList<RestInterval>(sortedIntervals.size)

        for (i in sortedIntervals.indices) {
            val current = sortedIntervals[i]
            val end = current.end
            if (end == null || (end - current.start) < MIN_POST_PASSIVE_SCREEN_OFF_MS) {
                result.add(current)
                continue
            }

            val matched = findMatchingEpisode(current.start, episodes)
            if (matched == null) {
                result.add(current)
                continue
            }

            val earliestAllowed = maxOf(
                current.start - MAX_BACKTRACK_SPAN_MS,
                result.lastOrNull()?.end ?: Long.MIN_VALUE
            )
            val adjustedStart = matched.estimatedSleepOnsetWallMs.coerceAtLeast(earliestAllowed)

            if (adjustedStart < current.start) {
                val extraBriefWake = if (matched.autoLocked) 0 else 1
                result.add(
                    RestInterval(
                        start = adjustedStart,
                        end = end,
                        briefWakeCount = current.briefWakeCount + extraBriefWake,
                    )
                )
            } else {
                result.add(current)
            }
        }
        return result
    }

    /**
     * Resolves an effective sleep start wall-clock timestamp for a live screen-off -> wake cycle.
     */
    fun backtrackSingleScreenOff(
        screenOffWallMs: Long,
        wakeWallMs: Long,
        episodes: List<PassiveSleepEpisode>,
    ): Long {
        if (episodes.isEmpty() || (wakeWallMs - screenOffWallMs) < MIN_POST_PASSIVE_SCREEN_OFF_MS) {
            return screenOffWallMs
        }
        val matched = findMatchingEpisode(screenOffWallMs, episodes) ?: return screenOffWallMs
        val earliestAllowed = screenOffWallMs - MAX_BACKTRACK_SPAN_MS
        val adjusted = matched.estimatedSleepOnsetWallMs.coerceAtLeast(earliestAllowed)
        return if (adjusted < screenOffWallMs) adjusted else screenOffWallMs
    }

    private fun findMatchingEpisode(
        intervalStartMs: Long,
        episodes: List<PassiveSleepEpisode>,
    ): PassiveSleepEpisode? {
        return episodes
            .asSequence()
            .filter { ep ->
                ep.estimatedSleepOnsetWallMs < intervalStartMs &&
                    abs(ep.screenOffWallMs - intervalStartMs) <= SCREEN_OFF_MATCH_TOLERANCE_MS
            }
            .minByOrNull { ep -> abs(ep.screenOffWallMs - intervalStartMs) }
    }
}
