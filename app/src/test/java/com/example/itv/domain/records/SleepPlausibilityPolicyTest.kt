package com.example.itv.domain.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class SleepPlausibilityPolicyTest {

    private val zone: ZoneId = ZoneId.of("Asia/Seoul")

    private fun wallMs(date: LocalDate, hour: Int, minute: Int = 0): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `shorter real morning sleep 0430-0900 beats longer evening non-use 1930-0100 and flags ambiguity`() {
        val yesterday = LocalDate.of(2026, 11, 28)
        val today = LocalDate.of(2026, 11, 29)

        val eveningGap = NightSegment(
            wakeDate = today,
            start = wallMs(yesterday, 19, 30),
            end = wallMs(today, 1, 0),
            minutes = 330.0 // 5h 30m
        )
        val realSleep = NightSegment(
            wakeDate = today,
            start = wallMs(today, 4, 30),
            end = wallMs(today, 9, 0),
            minutes = 270.0 // 4h 30m
        )

        // Without personal profile
        val pickedNoProfile = SleepPlausibilityPolicy.selectMainSegment(
            candidates = listOf(eveningGap, realSleep),
            zone = zone,
            reference = null
        )
        assertEquals(realSleep, pickedNoProfile)

        val ambiguityNoProfile = SleepPlausibilityPolicy.evaluateAmbiguity(
            candidates = listOf(eveningGap, realSleep),
            zone = zone,
            reference = null
        )
        assertTrue("Longer night-touching evening gap + shorter morning sleep should trigger pre-stamp chooser", ambiguityNoProfile.isAmbiguous)
        assertEquals(realSleep, ambiguityNoProfile.recommended)
        assertEquals(2, ambiguityNoProfile.rankedCandidates.size)
        assertEquals(realSleep, ambiguityNoProfile.rankedCandidates[0].segment)
        assertEquals(eveningGap, ambiguityNoProfile.rankedCandidates[1].segment)

        // With regular sleeper personal profile (23:30 ~ 07:30, 7 days)
        val regularProfile = HabitualSleepReference(
            avgStartMinute = 23 * 60 + 30,
            avgEndMinute = 7 * 60 + 30,
            avgDurationMinutes = 480L,
            sampleCount = 7
        )
        val pickedWithProfile = SleepPlausibilityPolicy.selectMainSegment(
            candidates = listOf(eveningGap, realSleep),
            zone = zone,
            reference = regularProfile
        )
        assertEquals(realSleep, pickedWithProfile)
    }

    @Test
    fun `opening app at 0130 after 1930-0100 non-use silently defers yesterday finalization`() {
        val yesterday = LocalDate.of(2026, 11, 28)
        val today = LocalDate.of(2026, 11, 29)

        val eveningGap = NightSegment(
            wakeDate = today,
            start = wallMs(yesterday, 19, 30),
            end = wallMs(today, 1, 0),
            minutes = 330.0
        )

        val resolvedAt0130 = CalendarDayCyclePolicy.resolveNightSleepForDate(
            date = yesterday,
            zone = zone,
            wakeConf = null,
            segments = listOf(eveningGap),
            candidates = listOf(eveningGap),
            nextArchiveBedtimeMin = null,
            nextArchiveWakeupMin = null,
            habitualReference = null,
            deferPrematureNowTime = LocalTime.of(1, 30)
        )

        assertTrue("19:30~01:00 at 01:30 AM must be silently deferred as premature", resolvedAt0130.isDeferredPrematureWakeup)
        assertFalse("Yesterday must not resolve wake-up yet at 01:30 AM", resolvedAt0130.hasWakeupResolved)
        assertNull("Deferred premature segment must not leak into matchedSegment/archive", resolvedAt0130.matchedSegment)
        assertFalse(
            "Yesterday must remain IN_PROGRESS (no premature stamp) at 01:30 AM",
            CalendarDayCyclePolicy.isDateFinalized(
                date = yesterday,
                today = today,
                nowTime = LocalTime.of(1, 30),
                nightSleep = resolvedAt0130,
                isDateStamped = false
            )
        )

        // Later after user actually sleeps 04:30~09:00 and opens ITV at 09:05:
        val realSleep = NightSegment(
            wakeDate = today,
            start = wallMs(today, 4, 30),
            end = wallMs(today, 9, 0),
            minutes = 270.0
        )
        val resolvedAt0905 = CalendarDayCyclePolicy.resolveNightSleepForDate(
            date = yesterday,
            zone = zone,
            wakeConf = null,
            segments = listOf(realSleep),
            candidates = listOf(eveningGap, realSleep),
            nextArchiveBedtimeMin = null,
            nextArchiveWakeupMin = null,
            habitualReference = null,
            deferPrematureNowTime = LocalTime.of(9, 5)
        )

        assertFalse(resolvedAt0905.isDeferredPrematureWakeup)
        assertTrue(resolvedAt0905.hasWakeupResolved)
        assertEquals(realSleep, resolvedAt0905.matchedSegment)
        assertTrue(
            "Yesterday finalizes cleanly once actual morning sleep concludes",
            CalendarDayCyclePolicy.isDateFinalized(
                date = yesterday,
                today = today,
                nowTime = LocalTime.of(9, 5),
                nightSleep = resolvedAt0905,
                isDateStamped = false
            )
        )
    }

    @Test
    fun `explicit user confirmation bypasses premature deferral and sets exact confirmed matchedSegment`() {
        val yesterday = LocalDate.of(2026, 11, 28)
        val today = LocalDate.of(2026, 11, 29)
        val startMs = wallMs(yesterday, 19, 30)
        val endMs = wallMs(today, 1, 0)
        val eveningGap = NightSegment(today, startMs, endMs, 330.0, briefWakeCount = 1)
        val conf = SleepConfirmation(
            date = today.toString(),
            zoneId = zone.id,
            choice = "SLEEP",
            startMs = startMs,
            endMs = endMs,
            origin = "CANDIDATE_SELECTED",
            updatedAt = wallMs(today, 1, 30)
        )

        val resolved = CalendarDayCyclePolicy.resolveNightSleepForDate(
            date = yesterday,
            zone = zone,
            wakeConf = conf,
            segments = listOf(eveningGap),
            candidates = listOf(eveningGap),
            nextArchiveBedtimeMin = null,
            nextArchiveWakeupMin = null,
            habitualReference = null,
            deferPrematureNowTime = LocalTime.of(1, 30)
        )

        assertFalse(resolved.isDeferredPrematureWakeup)
        assertTrue(resolved.hasWakeupResolved)
        val matched = resolved.matchedSegment
        assertNotNull(matched)
        assertEquals(startMs, matched!!.start)
        assertEquals(endMs, matched.end)
        assertEquals(1, matched.briefWakeCount)
    }

    @Test
    fun `genuine early-night-only sleep stops deferring after morning cutoff so it never deadlocks`() {
        val yesterday = LocalDate.of(2026, 11, 28)
        val today = LocalDate.of(2026, 11, 29)
        val eveningOnly = NightSegment(
            wakeDate = today,
            start = wallMs(yesterday, 19, 30),
            end = wallMs(today, 1, 0),
            minutes = 330.0
        )

        assertTrue(
            SleepPlausibilityPolicy.isPrematureAutoWakeup(
                segment = eveningOnly,
                zone = zone,
                nowTime = LocalTime.of(3, 0),
                reference = null
            )
        )
        assertFalse(
            "After 09:00 AM with no profile, finalize instead of deferring forever",
            SleepPlausibilityPolicy.isPrematureAutoWakeup(
                segment = eveningOnly,
                zone = zone,
                nowTime = LocalTime.of(9, 15),
                reference = null
            )
        )
    }

    @Test
    fun `normal night sleep plus daytime non-use or work shift is NOT flagged as ambiguous`() {
        val yesterday = LocalDate.of(2026, 11, 28)
        val today = LocalDate.of(2026, 11, 29)

        // Case A: 23:30~07:30 (8h) + 13:00~17:00 (4h)
        val normalSleep = NightSegment(today, wallMs(yesterday, 23, 30), wallMs(today, 7, 30), 480.0)
        val afternoonNap = NightSegment(today, wallMs(today, 13, 0), wallMs(today, 17, 0), 240.0)
        val checkA = SleepPlausibilityPolicy.evaluateAmbiguity(listOf(normalSleep, afternoonNap), zone)
        assertFalse("Clear night sleep + shorter afternoon gap must not annoy user", checkA.isAmbiguous)
        assertEquals(normalSleep, checkA.recommended)

        // Case B: 23:30~06:00 (6.5h) + longer daytime work shift 09:00~16:00 (7h)
        val shorterNightSleep = NightSegment(today, wallMs(yesterday, 23, 30), wallMs(today, 6, 0), 390.0)
        val daytimeWorkShift = NightSegment(today, wallMs(today, 9, 0), wallMs(today, 16, 0), 420.0)
        val checkB = SleepPlausibilityPolicy.evaluateAmbiguity(listOf(shorterNightSleep, daytimeWorkShift), zone)
        assertFalse("Daytime work shift 09:00~16:00 must not falsely trigger ambiguity", checkB.isAmbiguous)
        assertEquals(shorterNightSleep, checkB.recommended)
    }

    @Test
    fun `split night sleep with two plausible segments triggers pre-stamp chooser`() {
        val yesterday = LocalDate.of(2026, 11, 28)
        val today = LocalDate.of(2026, 11, 29)

        val firstHalf = NightSegment(today, wallMs(yesterday, 23, 0), wallMs(today, 3, 30), 270.0)
        val secondHalf = NightSegment(today, wallMs(today, 5, 0), wallMs(today, 9, 0), 240.0)
        val check = SleepPlausibilityPolicy.evaluateAmbiguity(listOf(firstHalf, secondHalf), zone)

        assertTrue("Split night sleep should let the user pick before stamping", check.isAmbiguous)
        assertEquals(secondHalf, check.recommended)
    }

    @Test
    fun `shift worker with learned daytime sleep profile prefers daytime sleep over early night gap`() {
        val today = LocalDate.of(2026, 11, 29)
        val shiftProfile = HabitualSleepReference(
            avgStartMinute = 8 * 60,
            avgEndMinute = 15 * 60,
            avgDurationMinutes = 420L,
            sampleCount = 5
        )
        val earlyNightBreak = NightSegment(today, wallMs(today, 0, 0), wallMs(today, 3, 30), 210.0)
        val daytimeShiftSleep = NightSegment(today, wallMs(today, 8, 15), wallMs(today, 15, 0), 405.0)

        val picked = SleepPlausibilityPolicy.selectMainSegment(
            candidates = listOf(earlyNightBreak, daytimeShiftSleep),
            zone = zone,
            reference = shiftProfile
        )
        assertEquals(daytimeShiftSleep, picked)
    }

    @Test
    fun `calculateNightReport end-to-end picks 0430-0900 as main segment while preserving 1930-0100 as candidate`() {
        val yesterday = LocalDate.of(2026, 11, 28)
        val today = LocalDate.of(2026, 11, 29)

        val events = listOf(
            // Non-use 1: 19:30 ~ 01:00 (5h 30m)
            UsageObservation(wallMs(yesterday, 19, 30), ObservationKind.SCREEN_NON_INTERACTIVE, null),
            UsageObservation(wallMs(today, 1, 0), ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(wallMs(today, 1, 0), ObservationKind.KEYGUARD_HIDDEN, null),
            UsageObservation(wallMs(today, 1, 30), ObservationKind.ACTIVITY_RESUMED, "com.example.itv"),
            // Real sleep 2: 04:30 ~ 09:00 (4h 30m)
            UsageObservation(wallMs(today, 4, 30), ObservationKind.SCREEN_NON_INTERACTIVE, null),
            UsageObservation(wallMs(today, 9, 0), ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(wallMs(today, 9, 0), ObservationKind.KEYGUARD_HIDDEN, null),
            UsageObservation(wallMs(today, 9, 5), ObservationKind.ACTIVITY_RESUMED, "com.example.itv")
        )

        val report = calculateNightReport(
            events = events,
            days = 3,
            zone = zone,
            now = wallMs(today, 9, 6),
            finalizeActiveWake = true
        )

        val main = report.segments.firstOrNull { it.wakeDate == today }
        assertNotNull(main)
        assertEquals(wallMs(today, 4, 30), main!!.start)
        assertEquals(wallMs(today, 9, 0), main.end)

        val dayCandidates = report.candidates.filter { it.wakeDate == today }
        assertEquals(2, dayCandidates.size)
        assertTrue(dayCandidates.any { it.start == wallMs(yesterday, 19, 30) && it.end == wallMs(today, 1, 0) })
        assertTrue(dayCandidates.any { it.start == wallMs(today, 4, 30) && it.end == wallMs(today, 9, 0) })
    }
}
