package com.example.itv.domain.sleep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BedtimeSnoozePolicyTest {

    @Test
    fun warmFilterSnooze_escalatesToGrayscaleAfter10Min_thenFinalCheckInAfterAnother10Min() {
        val tracker = BedtimeSnoozeTracker()
        val t0 = 1_000_000L

        tracker.startSnooze(t0, BedtimeScreenFilterKind.WARM_BLUE_LIGHT, isTestMode = false)
        assertEquals(BedtimeSnoozePhase.SNOOZING, tracker.phase)
        assertEquals(1, tracker.modalsShown)

        // Before 10 min -> no action
        assertEquals(
            BedtimeSnoozeAction.None,
            tracker.evaluateTick(t0 + BedtimeSnoozeTracker.SNOOZE_DURATION_MS - 1L, isTestMode = false)
        )

        // At 10 min -> quiet grayscale escalation + banner (still only 1 modal shown)
        val t10 = t0 + BedtimeSnoozeTracker.SNOOZE_DURATION_MS
        assertEquals(
            BedtimeSnoozeAction.EscalateToGrayscaleWithBanner,
            tracker.evaluateTick(t10, isTestMode = false)
        )
        assertEquals(BedtimeScreenFilterKind.GRAYSCALE, tracker.activeFilter)
        assertEquals(1, tracker.modalsShown)

        // Before second 10 min -> no action
        assertEquals(
            BedtimeSnoozeAction.None,
            tracker.evaluateTick(t10 + BedtimeSnoozeTracker.SNOOZE_DURATION_MS - 1L, isTestMode = false)
        )

        // At 20 min -> single final check-in modal
        val t20 = t10 + BedtimeSnoozeTracker.SNOOZE_DURATION_MS
        assertEquals(
            BedtimeSnoozeAction.TriggerFinalCheckIn(BedtimeFollowUpReason.SNOOZE_EXPIRED),
            tracker.evaluateTick(t20, isTestMode = false)
        )
        assertTrue(tracker.isFinalCheckInDue())

        // After final check-in shown -> hard cap reached (FINALIZED), never prompts again
        tracker.onFinalCheckInShown()
        assertEquals(BedtimeSnoozePhase.FINALIZED, tracker.phase)
        assertEquals(BedtimeSnoozeTracker.MAX_NIGHT_MODALS, tracker.modalsShown)
        assertEquals(
            BedtimeSnoozeAction.None,
            tracker.evaluateTick(t20 + 60 * 60_000L, isTestMode = false)
        )
    }

    @Test
    fun grayscaleSnooze_triggersFinalCheckInAfter10Min() {
        val tracker = BedtimeSnoozeTracker()
        val t0 = 500_000L

        tracker.startSnooze(t0, BedtimeScreenFilterKind.GRAYSCALE, isTestMode = false)
        assertEquals(
            BedtimeSnoozeAction.None,
            tracker.evaluateTick(t0 + 5 * 60_000L, isTestMode = false)
        )

        val t10 = t0 + BedtimeSnoozeTracker.SNOOZE_DURATION_MS
        assertEquals(
            BedtimeSnoozeAction.TriggerFinalCheckIn(BedtimeFollowUpReason.SNOOZE_EXPIRED),
            tracker.evaluateTick(t10, isTestMode = false)
        )
    }

    @Test
    fun earlyManualFilterRelease_schedulesSingleCheckInAfterShortCooldown() {
        val tracker = BedtimeSnoozeTracker()
        val t0 = 2_000_000L

        tracker.startSnooze(t0, BedtimeScreenFilterKind.GRAYSCALE, isTestMode = false)

        // User turns off grayscale 10 seconds after accepting snooze
        val releaseAt = t0 + 10_000L
        assertTrue(tracker.onManualFilterReleased(releaseAt, isTestMode = false))
        assertEquals(BedtimeSnoozePhase.EARLY_RELEASE_PENDING, tracker.phase)

        // Still quiet right after release (no immediate nagging)
        assertEquals(
            BedtimeSnoozeAction.None,
            tracker.evaluateTick(releaseAt + 30_000L, isTestMode = false)
        )

        // At 2 minutes after early release -> single check-in triggers
        val dueAt = releaseAt + BedtimeSnoozeTracker.EARLY_RELEASE_FOLLOWUP_DELAY_MS
        assertEquals(
            BedtimeSnoozeAction.TriggerFinalCheckIn(BedtimeFollowUpReason.EARLY_FILTER_RELEASE),
            tracker.evaluateTick(dueAt, isTestMode = false)
        )

        // Showing it enforces hard cap even if user toggles filter off again later
        tracker.onFinalCheckInShown()
        assertFalse(tracker.onManualFilterReleased(dueAt + 5_000L, isTestMode = false))
        assertEquals(
            BedtimeSnoozeAction.None,
            tracker.evaluateTick(dueAt + 30 * 60_000L, isTestMode = false)
        )
    }

    @Test
    fun ambientLightRecovery_clearsSnoozeWithoutFalseCheckIn() {
        val tracker = BedtimeSnoozeTracker()
        val t0 = 100_000L

        tracker.startSnooze(t0, BedtimeScreenFilterKind.GRAYSCALE, isTestMode = false)
        tracker.onAmbientLightRecovered()

        assertEquals(BedtimeSnoozePhase.IDLE, tracker.phase)
        assertFalse(tracker.isActive())
        assertEquals(
            BedtimeSnoozeAction.None,
            tracker.evaluateTick(t0 + 20 * 60_000L, isTestMode = false)
        )
    }

    @Test
    fun testMode_usesShortIntervals_andResetRestoresFreshSession() {
        val tracker = BedtimeSnoozeTracker()
        val t0 = 50_000L

        tracker.startSnooze(t0, BedtimeScreenFilterKind.WARM_BLUE_LIGHT, isTestMode = true)
        assertTrue(tracker.onManualFilterReleased(t0 + 1_000L, isTestMode = true))

        val dueAt = t0 + 1_000L + BedtimeSnoozeTracker.TEST_EARLY_RELEASE_FOLLOWUP_DELAY_MS
        assertEquals(
            BedtimeSnoozeAction.TriggerFinalCheckIn(BedtimeFollowUpReason.EARLY_FILTER_RELEASE),
            tracker.evaluateTick(dueAt, isTestMode = true)
        )
        tracker.onFinalCheckInShown()
        assertEquals(BedtimeSnoozePhase.FINALIZED, tracker.phase)

        // Next night session after confirmed rest
        tracker.reset()
        assertEquals(BedtimeSnoozePhase.IDLE, tracker.phase)
        assertEquals(0, tracker.modalsShown)
    }
}
