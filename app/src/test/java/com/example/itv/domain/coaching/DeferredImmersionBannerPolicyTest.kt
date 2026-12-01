package com.example.itv.domain.coaching

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeferredImmersionBannerPolicyTest {

    @Test
    fun `does not trigger before wait threshold in normal mode`() {
        val tracker = DeferredImmersionBannerTracker()

        assertNull(
            tracker.evaluateTick(
                nowElapsedMs = 1_000L,
                isInterventionPending = true,
                immersionKind = DeferredImmersionKind.GAME_OR_MEDIA,
                isTestMode = false
            )
        )
        assertNull(
            tracker.evaluateTick(
                nowElapsedMs = 1_000L + DeferredImmersionBannerPolicy.WAIT_THRESHOLD_MS - 1L,
                isInterventionPending = true,
                immersionKind = DeferredImmersionKind.GAME_OR_MEDIA,
                isTestMode = false
            )
        )
        assertEquals(1_000L, tracker.waitingSinceElapsedMs)
    }

    @Test
    fun `triggers once wait threshold is reached in normal mode regardless of day or night`() {
        val tracker = DeferredImmersionBannerTracker()

        assertNull(
            tracker.evaluateTick(
                nowElapsedMs = 10_000L,
                isInterventionPending = true,
                immersionKind = DeferredImmersionKind.LONGFORM,
                isTestMode = false
            )
        )

        val decision = tracker.evaluateTick(
            nowElapsedMs = 10_000L + DeferredImmersionBannerPolicy.WAIT_THRESHOLD_MS,
            isInterventionPending = true,
            immersionKind = DeferredImmersionKind.LONGFORM,
            isTestMode = false
        )

        assertNotNull(decision)
        assertEquals(DeferredImmersionKind.LONGFORM, decision!!.kind)
        assertEquals(DeferredImmersionBannerPolicy.WAIT_THRESHOLD_MS, decision.waitedMs)
        assertEquals(1, decision.occurrenceIndex)
        assertTrue(decision.message.contains("영상"))
    }

    @Test
    fun `triggers after 15 seconds in test mode and enforces 30 second repeat cooldown`() {
        val tracker = DeferredImmersionBannerTracker()

        assertNull(
            tracker.evaluateTick(
                nowElapsedMs = 0L,
                isInterventionPending = true,
                immersionKind = DeferredImmersionKind.SHORTFORM,
                isTestMode = true
            )
        )

        val first = tracker.evaluateTick(
            nowElapsedMs = DeferredImmersionBannerPolicy.TEST_WAIT_THRESHOLD_MS,
            isInterventionPending = true,
            immersionKind = DeferredImmersionKind.SHORTFORM,
            isTestMode = true
        )
        assertNotNull(first)
        assertEquals(1, first!!.occurrenceIndex)

        // Immediately after first banner -> blocked by repeat cooldown
        assertNull(
            tracker.evaluateTick(
                nowElapsedMs = DeferredImmersionBannerPolicy.TEST_WAIT_THRESHOLD_MS +
                    DeferredImmersionBannerPolicy.TEST_REPEAT_COOLDOWN_MS - 1L,
                isInterventionPending = true,
                immersionKind = DeferredImmersionKind.SHORTFORM,
                isTestMode = true
            )
        )

        // Once repeat cooldown elapses -> second gentle reminder allowed
        val second = tracker.evaluateTick(
            nowElapsedMs = DeferredImmersionBannerPolicy.TEST_WAIT_THRESHOLD_MS +
                DeferredImmersionBannerPolicy.TEST_REPEAT_COOLDOWN_MS,
            isInterventionPending = true,
            immersionKind = DeferredImmersionKind.SHORTFORM,
            isTestMode = true
        )
        assertNotNull(second)
        assertEquals(2, second!!.occurrenceIndex)
    }

    @Test
    fun `resets continuous wait timer when leaving immersion or when intervention is no longer pending`() {
        val tracker = DeferredImmersionBannerTracker()

        assertNull(
            tracker.evaluateTick(
                nowElapsedMs = 1_000L,
                isInterventionPending = true,
                immersionKind = DeferredImmersionKind.GAME_OR_MEDIA,
                isTestMode = true
            )
        )
        // Leaves immersion (e.g., returned to lobby or switched to messenger)
        assertNull(
            tracker.evaluateTick(
                nowElapsedMs = 10_000L,
                isInterventionPending = true,
                immersionKind = null,
                isTestMode = true
            )
        )
        assertNull(tracker.waitingSinceElapsedMs)

        // Re-enters immersion -> timer restarts from 12_000L, so 20_000L (8s) must not fire
        assertNull(
            tracker.evaluateTick(
                nowElapsedMs = 12_000L,
                isInterventionPending = true,
                immersionKind = DeferredImmersionKind.LANDSCAPE,
                isTestMode = true
            )
        )
        assertNull(
            tracker.evaluateTick(
                nowElapsedMs = 20_000L,
                isInterventionPending = true,
                immersionKind = DeferredImmersionKind.LANDSCAPE,
                isTestMode = true
            )
        )

        // At 12_000 + 15_000 = 27_000L -> fires
        val decision = tracker.evaluateTick(
            nowElapsedMs = 27_000L,
            isInterventionPending = true,
            immersionKind = DeferredImmersionKind.LANDSCAPE,
            isTestMode = true
        )
        assertNotNull(decision)
        assertEquals(DeferredImmersionKind.LANDSCAPE, decision!!.kind)

        // Intervention cleared -> episode resets
        assertNull(
            tracker.evaluateTick(
                nowElapsedMs = 28_000L,
                isInterventionPending = false,
                immersionKind = DeferredImmersionKind.LANDSCAPE,
                isTestMode = true
            )
        )
        assertNull(tracker.waitingSinceElapsedMs)
        assertEquals(0, tracker.shownCountInEpisode)
    }

    @Test
    fun `does not overlap another active banner and respects external night banner cooldown`() {
        val tracker = DeferredImmersionBannerTracker()

        tracker.evaluateTick(
            nowElapsedMs = 0L,
            isInterventionPending = true,
            immersionKind = DeferredImmersionKind.GAME_OR_MEDIA,
            isTestMode = false
        )

        // Another banner is currently visible -> wait without firing
        assertNull(
            tracker.evaluateTick(
                nowElapsedMs = DeferredImmersionBannerPolicy.WAIT_THRESHOLD_MS,
                isInterventionPending = true,
                immersionKind = DeferredImmersionKind.GAME_OR_MEDIA,
                isTestMode = false,
                isAnotherBannerShowing = true
            )
        )

        // External night budget banner just fired -> sync cooldown
        tracker.recordExternalBannerShown(DeferredImmersionBannerPolicy.WAIT_THRESHOLD_MS)
        assertNull(
            tracker.evaluateTick(
                nowElapsedMs = DeferredImmersionBannerPolicy.WAIT_THRESHOLD_MS + 5_000L,
                isInterventionPending = true,
                immersionKind = DeferredImmersionKind.GAME_OR_MEDIA,
                isTestMode = false,
                isAnotherBannerShowing = false
            )
        )

        // After repeat cooldown elapses -> allowed again
        val decision = tracker.evaluateTick(
            nowElapsedMs = DeferredImmersionBannerPolicy.WAIT_THRESHOLD_MS +
                DeferredImmersionBannerPolicy.REPEAT_COOLDOWN_MS,
            isInterventionPending = true,
            immersionKind = DeferredImmersionKind.GAME_OR_MEDIA,
            isTestMode = false,
            isAnotherBannerShowing = false
        )
        assertNotNull(decision)
    }
}
