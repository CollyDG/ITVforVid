package com.example.itv.domain.sleep

import com.example.itv.domain.records.ObservationKind
import com.example.itv.domain.records.RestInterval
import com.example.itv.domain.records.UsageObservation
import com.example.itv.domain.records.calculateNightReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class PassiveSleepDetectionPolicyTest {

    private val zone: ZoneId = ZoneId.of("Asia/Seoul")

    private fun wallMs(date: LocalDate, hour: Int, minute: Int = 0, second: Int = 0): Long =
        date.atTime(hour, minute, second).atZone(zone).toInstant().toEpochMilli()

    private fun advanceTicks(
        tracker: PassiveSleepMonitorTracker,
        startElapsed: Long,
        startWall: Long,
        durationMs: Long,
        stepMs: Long = 10_000L,
        isBedtimeWindow: Boolean = true,
        isStationary: Boolean = true,
        isDarkAmbient: Boolean = true,
        allowAutoLockPrompt: Boolean = true,
        isBusy: Boolean = false,
        isTestMode: Boolean = false,
    ): PassiveSleepAction {
        var lastAction: PassiveSleepAction = PassiveSleepAction.None
        var offset = stepMs
        while (offset <= durationMs) {
            val action = tracker.evaluateTick(
                nowElapsedMs = startElapsed + offset,
                nowWallMs = startWall + offset,
                isBedtimeWindow = isBedtimeWindow,
                isStationary = isStationary,
                isDarkAmbient = isDarkAmbient,
                allowAutoLockPrompt = allowAutoLockPrompt,
                isOverlayOrModalBusy = isBusy,
                isTestMode = isTestMode,
            )
            if (action !is PassiveSleepAction.None) {
                lastAction = action
                break
            }
            offset += stepMs
        }
        return lastAction
    }

    @Test
    fun `falling asleep with longform on, waking briefly at 0330 to pause and lock, backtracks sleep onset to 0110`() {
        val today = LocalDate.of(2026, 11, 29)
        val tracker = PassiveSleepMonitorTracker()
        val t0Elapsed = 1_000_000L
        val t0Wall = wallMs(today, 1, 0, 0) // 01:00 last touch

        tracker.onUserInteraction(t0Elapsed, t0Wall)

        // 2h 30m of passive stationary dark longform playback with auto-lock disabled (retroactive path)
        val passiveDuration = 150 * 60_000L
        advanceTicks(
            tracker = tracker,
            startElapsed = t0Elapsed,
            startWall = t0Wall,
            durationMs = passiveDuration,
            allowAutoLockPrompt = false,
        )

        // At 03:30:00 user wakes up, picks up phone & taps pause, then presses power 15s later
        val wakeTapElapsed = t0Elapsed + passiveDuration
        val wakeTapWall = t0Wall + passiveDuration
        tracker.onUserInteraction(wakeTapElapsed, wakeTapWall)

        val screenOffElapsed = wakeTapElapsed + 15_000L
        val screenOffWall = wakeTapWall + 15_000L
        val episode = tracker.onScreenOff(screenOffElapsed, screenOffWall, isTestMode = false)

        assertNotNull("Expected passive sleep episode despite brief wake tap before power off", episode)
        assertEquals(t0Wall, episode!!.lastInteractionWallMs)
        assertEquals(wallMs(today, 1, 10, 0), episode.estimatedSleepOnsetWallMs)
        assertEquals(screenOffWall, episode.screenOffWallMs)
        assertFalse(episode.autoLocked)

        // End-to-end NightReport calculation: OS only saw screen off 03:30:15 -> wake 07:30:00
        val realWakeWall = wallMs(today, 7, 30, 0)
        val events = listOf(
            UsageObservation(screenOffWall, ObservationKind.SCREEN_NON_INTERACTIVE, null),
            UsageObservation(realWakeWall, ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(realWakeWall, ObservationKind.KEYGUARD_HIDDEN, null),
        )
        val report = calculateNightReport(
            events = events,
            days = 3,
            zone = zone,
            now = realWakeWall + 5 * 60_000L,
            passiveEpisodes = listOf(episode),
        )
        val seg = report.segments.firstOrNull { it.wakeDate == today }
        assertNotNull(seg)
        assertEquals(wallMs(today, 1, 10, 0), seg!!.start)
        assertEquals(realWakeWall, seg.end)
        assertEquals(1, seg.briefWakeCount)
    }

    @Test
    fun `late brief wake at 0500 leaving only 2h screen off still recovers full 6h sleep via backtracking`() {
        val today = LocalDate.of(2026, 11, 29)
        val episode = PassiveSleepEpisode(
            lastInteractionWallMs = wallMs(today, 1, 0, 0),
            estimatedSleepOnsetWallMs = wallMs(today, 1, 10, 0),
            screenOffWallMs = wallMs(today, 5, 0, 0),
            autoLocked = false,
            preScreenOffBriefUseMs = 12_000L,
        )
        val wakeAt = wallMs(today, 7, 0, 0) // raw screen-off is only 2h (< 3h MIN_SLEEP_MS!)
        val events = listOf(
            UsageObservation(wallMs(today, 5, 0, 5), ObservationKind.SCREEN_NON_INTERACTIVE, null),
            UsageObservation(wakeAt, ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(wakeAt, ObservationKind.KEYGUARD_HIDDEN, null),
        )

        val report = calculateNightReport(
            events = events,
            days = 3,
            zone = zone,
            now = wakeAt + 5 * 60_000L,
            passiveEpisodes = listOf(episode),
        )
        val seg = report.segments.firstOrNull { it.wakeDate == today }
        assertNotNull("Combined 5h50m sleep must be recovered even though raw screen-off was 2h", seg)
        assertEquals(wallMs(today, 1, 10, 0), seg!!.start)
        assertEquals(wakeAt, seg.end)
    }

    @Test
    fun `finishing movie and browsing for 3 minutes before locking does NOT falsely backtrack`() {
        val today = LocalDate.of(2026, 11, 29)
        val tracker = PassiveSleepMonitorTracker()
        val t0Elapsed = 1_000_000L
        val t0Wall = wallMs(today, 0, 0, 0)

        tracker.onUserInteraction(t0Elapsed, t0Wall)
        val watchMs = 45 * 60_000L
        advanceTicks(tracker, t0Elapsed, t0Wall, watchMs, allowAutoLockPrompt = false)

        // User wakes/finishes movie and scrolls KakaoTalk for 3 minutes (> 90s grace window)
        val browseStartElapsed = t0Elapsed + watchMs
        val browseStartWall = t0Wall + watchMs
        tracker.onUserInteraction(browseStartElapsed, browseStartWall)
        advanceTicks(
            tracker = tracker,
            startElapsed = browseStartElapsed,
            startWall = browseStartWall,
            durationMs = 3 * 60_000L,
            isStationary = false,
            allowAutoLockPrompt = false,
        )

        val ep = tracker.onScreenOff(
            nowElapsedMs = browseStartElapsed + 3 * 60_000L,
            nowWallMs = browseStartWall + 3 * 60_000L,
            isTestMode = false,
        )
        assertNull("Prolonged post-watch browsing must discard passive sleep candidate", ep)
    }

    @Test
    fun `holding phone in hand while watching 25m longform does NOT trigger AreYouAsleep prompt`() {
        val today = LocalDate.of(2026, 11, 29)
        val tracker = PassiveSleepMonitorTracker()
        val t0Elapsed = 1_000_000L
        val t0Wall = wallMs(today, 0, 30, 0)
        tracker.onUserInteraction(t0Elapsed, t0Wall)

        val action = advanceTicks(
            tracker = tracker,
            startElapsed = t0Elapsed,
            startWall = t0Wall,
            durationMs = 30 * 60_000L,
            isStationary = false, // holding phone -> micro-motion present
            allowAutoLockPrompt = true,
        )
        assertEquals(PassiveSleepAction.None, action)
    }

    @Test
    fun `stationary dark bedtime triggers 30s prompt and user awake confirmation enforces 45m cooldown`() {
        val today = LocalDate.of(2026, 11, 29)
        val tracker = PassiveSleepMonitorTracker()
        val t0Elapsed = 1_000_000L
        val t0Wall = wallMs(today, 0, 30, 0)
        tracker.onUserInteraction(t0Elapsed, t0Wall)

        val action = advanceTicks(
            tracker = tracker,
            startElapsed = t0Elapsed,
            startWall = t0Wall,
            durationMs = 26 * 60_000L,
            isStationary = true,
            isDarkAmbient = true,
            allowAutoLockPrompt = true,
        )
        assertTrue("Expected 30s AreYouAsleep prompt", action is PassiveSleepAction.ShowAreYouAsleepPrompt)
        assertEquals(30_000L, (action as PassiveSleepAction.ShowAreYouAsleepPrompt).countdownMs)
        assertTrue(tracker.isPromptShowing())

        // User taps "아직 보고 있어요"
        val dismissElapsed = t0Elapsed + 25 * 60_000L + 5_000L
        val dismissWall = t0Wall + 25 * 60_000L + 5_000L
        tracker.onPromptDismissedAwake(dismissElapsed, dismissWall, isTestMode = false)
        assertFalse(tracker.isPromptShowing())

        // Next 40 minutes untouched must stay quiet during 45-minute cooldown
        val duringCooldown = advanceTicks(
            tracker = tracker,
            startElapsed = dismissElapsed,
            startWall = dismissWall,
            durationMs = 40 * 60_000L,
            isStationary = true,
            isDarkAmbient = true,
            allowAutoLockPrompt = true,
        )
        assertEquals(PassiveSleepAction.None, duringCooldown)
    }

    @Test
    fun `auto lock on untouched prompt records clean episode with zero extra brief wake`() {
        val today = LocalDate.of(2026, 11, 29)
        val tracker = PassiveSleepMonitorTracker()
        val t0Elapsed = 1_000_000L
        val t0Wall = wallMs(today, 1, 0, 0)
        tracker.onUserInteraction(t0Elapsed, t0Wall)

        val action = advanceTicks(
            tracker = tracker,
            startElapsed = t0Elapsed,
            startWall = t0Wall,
            durationMs = 26 * 60_000L,
            isStationary = true,
            isDarkAmbient = true,
            allowAutoLockPrompt = true,
        )
        assertTrue(action is PassiveSleepAction.ShowAreYouAsleepPrompt)

        val lockElapsed = t0Elapsed + 25 * 60_000L + 30_000L
        val lockWall = t0Wall + 25 * 60_000L + 30_000L
        val ep = tracker.onAutoLockTriggered(lockElapsed, lockWall, isTestMode = false)
        assertNotNull(ep)
        assertTrue(ep!!.autoLocked)
        assertEquals(wallMs(today, 1, 10, 0), ep.estimatedSleepOnsetWallMs)

        // Subsequent OS SCREEN_OFF right after auto-lock must not emit duplicate episode
        assertNull(tracker.onScreenOff(lockElapsed + 100L, lockWall + 100L, isTestMode = false))

        val backtracked = PassiveSleepBacktracker.apply(
            intervals = listOf(RestInterval(lockWall + 200L, wallMs(today, 7, 30, 0), briefWakeCount = 0)),
            episodes = listOf(ep),
        )
        assertEquals(1, backtracked.size)
        assertEquals(wallMs(today, 1, 10, 0), backtracked[0].start)
        assertEquals(0, backtracked[0].briefWakeCount)
    }

    @Test
    fun `auto lock failure preserves onset so later manual screen off still backtracks`() {
        val today = LocalDate.of(2026, 11, 29)
        val tracker = PassiveSleepMonitorTracker()
        val t0Elapsed = 1_000_000L
        val t0Wall = wallMs(today, 1, 0, 0)
        tracker.onUserInteraction(t0Elapsed, t0Wall)

        advanceTicks(tracker, t0Elapsed, t0Wall, 26 * 60_000L, isStationary = true, isDarkAmbient = true)
        val failElapsed = t0Elapsed + 25 * 60_000L + 30_000L
        tracker.onAutoLockFailed(failElapsed, isTestMode = false)

        // Screen stays on for another hour, then user turns it off at 02:30
        val laterScreenOffElapsed = t0Elapsed + 90 * 60_000L
        val laterScreenOffWall = t0Wall + 90 * 60_000L
        val ep = tracker.onScreenOff(laterScreenOffElapsed, laterScreenOffWall, isTestMode = false)
        assertNotNull(ep)
        assertEquals(wallMs(today, 1, 10, 0), ep!!.estimatedSleepOnsetWallMs)
        assertEquals(laterScreenOffWall, ep.screenOffWallMs)
    }

    @Test
    fun `short screen off under 30m and interval overlap are safely rejected by backtracker`() {
        val today = LocalDate.of(2026, 11, 29)
        val shortInterval = RestInterval(wallMs(today, 1, 30, 0), wallMs(today, 1, 45, 0), 0)
        val epShort = PassiveSleepEpisode(
            lastInteractionWallMs = wallMs(today, 0, 30, 0),
            estimatedSleepOnsetWallMs = wallMs(today, 0, 40, 0),
            screenOffWallMs = wallMs(today, 1, 30, 0),
            autoLocked = false,
        )
        val outShort = PassiveSleepBacktracker.apply(listOf(shortInterval), listOf(epShort))
        assertEquals(wallMs(today, 1, 30, 0), outShort.single().start)

        // Overlap guard: previous interval ends at 02:00, episode tries to backtrack to 01:10 -> clamped to 02:00
        val prev = RestInterval(wallMs(today, 0, 0, 0), wallMs(today, 2, 0, 0), 0)
        val second = RestInterval(wallMs(today, 3, 0, 0), wallMs(today, 7, 0, 0), 0)
        val epOverlap = PassiveSleepEpisode(
            lastInteractionWallMs = wallMs(today, 1, 0, 0),
            estimatedSleepOnsetWallMs = wallMs(today, 1, 10, 0),
            screenOffWallMs = wallMs(today, 3, 0, 0),
            autoLocked = false,
        )
        val outOverlap = PassiveSleepBacktracker.apply(listOf(prev, second), listOf(epOverlap))
        assertEquals(wallMs(today, 2, 0, 0), outOverlap[1].start)
    }

    @Test
    fun `bedside mood lamp dim ambient triggers prompt after 35m stationary and backtracks onset`() {
        val today = LocalDate.of(2026, 11, 29)
        val tracker = PassiveSleepMonitorTracker()
        val t0Elapsed = 1_000_000L
        val t0Wall = wallMs(today, 0, 30, 0)
        tracker.onUserInteraction(t0Elapsed, t0Wall)

        // Helper advance with dim mood-lamp ambient (isDarkAmbient = false, isDimIndoorAmbient = true)
        var action: PassiveSleepAction = PassiveSleepAction.None
        var offset = 10_000L
        // At 26 minutes: should NOT trigger yet (mood lamp uses stricter 35m threshold)
        while (offset <= 26 * 60_000L) {
            action = tracker.evaluateTick(
                nowElapsedMs = t0Elapsed + offset,
                nowWallMs = t0Wall + offset,
                isBedtimeWindow = true,
                isStationary = true,
                isDarkAmbient = false,
                allowAutoLockPrompt = true,
                isOverlayOrModalBusy = false,
                isTestMode = false,
                isDimIndoorAmbient = true,
            )
            if (action !is PassiveSleepAction.None) break
            offset += 10_000L
        }
        assertTrue("Dim mood lamp should wait past 26m", action is PassiveSleepAction.None)

        // Continue until 36 minutes stationary -> should trigger 30s prompt
        while (offset <= 36 * 60_000L) {
            action = tracker.evaluateTick(
                nowElapsedMs = t0Elapsed + offset,
                nowWallMs = t0Wall + offset,
                isBedtimeWindow = true,
                isStationary = true,
                isDarkAmbient = false,
                allowAutoLockPrompt = true,
                isOverlayOrModalBusy = false,
                isTestMode = false,
                isDimIndoorAmbient = true,
            )
            if (action !is PassiveSleepAction.None) break
            offset += 10_000L
        }
        assertTrue("Expected AreYouAsleep prompt at 35m under bedside mood lamp", action is PassiveSleepAction.ShowAreYouAsleepPrompt)
    }

    @Test
    fun `bright room or handheld phone under mood lamp does NOT falsely trigger passive sleep`() {
        val today = LocalDate.of(2026, 11, 29)
        val trackerHandheld = PassiveSleepMonitorTracker()
        val t0Elapsed = 1_000_000L
        val t0Wall = wallMs(today, 0, 30, 0)
        trackerHandheld.onUserInteraction(t0Elapsed, t0Wall)

        // Mood lamp but phone is NOT stationary (handheld) for 50 minutes -> must NOT trigger
        var offset = 10_000L
        while (offset <= 50 * 60_000L) {
            val action = trackerHandheld.evaluateTick(
                nowElapsedMs = t0Elapsed + offset,
                nowWallMs = t0Wall + offset,
                isBedtimeWindow = true,
                isStationary = false,
                isDarkAmbient = false,
                allowAutoLockPrompt = true,
                isOverlayOrModalBusy = false,
                isTestMode = false,
                isDimIndoorAmbient = true,
            )
            assertTrue("Handheld phone under mood lamp must NEVER trigger prompt", action is PassiveSleepAction.None)
            offset += 10_000L
        }

        // Bright lit room (> 80 lux: both isDarkAmbient and isDimIndoorAmbient false) -> must NOT trigger even stationary
        val trackerBright = PassiveSleepMonitorTracker()
        trackerBright.onUserInteraction(t0Elapsed, t0Wall)
        val brightAction = advanceTicks(
            tracker = trackerBright,
            startElapsed = t0Elapsed,
            startWall = t0Wall,
            durationMs = 50 * 60_000L,
            isStationary = true,
            isDarkAmbient = false,
        )
        assertTrue("Bright room must NEVER trigger passive sleep prompt", brightAction is PassiveSleepAction.None)
    }
}
