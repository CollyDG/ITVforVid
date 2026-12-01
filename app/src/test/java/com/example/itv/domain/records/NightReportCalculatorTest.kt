package com.example.itv.domain.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class NightReportCalculatorTest {

    private val zone: ZoneId = ZoneId.of("Asia/Seoul")

    private fun wallMs(date: LocalDate, hour: Int, minute: Int = 0, second: Int = 0): Long =
        date.atTime(hour, minute, second).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `opening ITV within 15 seconds of waking up from 6h sleep immediately resolves yesterday for stamping`() {
        val yesterday = LocalDate.of(2026, 11, 25)
        val today = LocalDate.of(2026, 11, 26)

        val sleepStart = wallMs(today, 0, 30, 0)
        val wakeAt = wallMs(today, 6, 58, 0)
        val openItvAt = wallMs(today, 6, 58, 15) // only 15s after unlock (< 60s buffer!)

        val events = listOf(
            UsageObservation(sleepStart, ObservationKind.SCREEN_NON_INTERACTIVE, null),
            UsageObservation(wakeAt, ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(wakeAt, ObservationKind.KEYGUARD_HIDDEN, null),
            UsageObservation(openItvAt, ObservationKind.ACTIVITY_RESUMED, "com.example.itv")
        )

        // Conservative background query still waits 60s
        val backgroundReport = calculateNightReport(events, days = 7, zone = zone, now = openItvAt, finalizeActiveWake = false)
        assertTrue(backgroundReport.segments.none { it.wakeDate == today })

        // Foreground ITV query immediately finalizes the 6h+ sleep so the morning stamp triggers right away!
        val foregroundReport = calculateNightReport(events, days = 7, zone = zone, now = openItvAt, finalizeActiveWake = true)
        val seg = foregroundReport.segments.firstOrNull { it.wakeDate == today }
        assertTrue("Expected immediate wake segment for today", seg != null)
        assertEquals(sleepStart, seg!!.start)
        assertEquals(wakeAt, seg.end)

        val resolved = CalendarDayCyclePolicy.resolveNightSleepForDate(
            date = yesterday,
            zone = zone,
            wakeConf = null,
            segments = foregroundReport.segments,
            candidates = foregroundReport.candidates,
            nextArchiveBedtimeMin = null,
            nextArchiveWakeupMin = null
        )
        assertTrue("Yesterday should finalize immediately upon opening ITV", CalendarDayCyclePolicy.isDateFinalized(
            date = yesterday,
            today = today,
            nowTime = LocalTime.of(6, 58),
            nightSleep = resolved,
            isDateStamped = false
        ))
    }

    @Test
    fun `fingerprint unlock where KEYGUARD_HIDDEN precedes SCREEN_INTERACTIVE is still detected`() {
        val today = LocalDate.of(2026, 11, 26)
        val sleepStart = wallMs(today, 0, 0, 0)
        val keyguardHiddenAt = wallMs(today, 6, 30, 0)
        val screenOnAt = keyguardHiddenAt + 50L
        val now = wallMs(today, 6, 32, 0)

        val events = listOf(
            UsageObservation(sleepStart, ObservationKind.SCREEN_NON_INTERACTIVE, null),
            UsageObservation(keyguardHiddenAt, ObservationKind.KEYGUARD_HIDDEN, null),
            UsageObservation(screenOnAt, ObservationKind.SCREEN_INTERACTIVE, null)
        )

        val report = calculateNightReport(events, days = 3, zone = zone, now = now)
        val seg = report.segments.firstOrNull { it.wakeDate == today }
        assertTrue("Expected sleep segment when KEYGUARD_HIDDEN precedes SCREEN_INTERACTIVE", seg != null)
        assertEquals(sleepStart, seg!!.start)
        assertEquals(screenOnAt, seg.end)
    }

    @Test
    fun `no lock screen user app activity wakes sleep while lockscreen alarm does not`() {
        val today = LocalDate.of(2026, 11, 26)
        val sleepStart = wallMs(today, 0, 0, 0)
        val alarmAt = wallMs(today, 5, 0, 0)
        val alarmOffAt = wallMs(today, 5, 1, 30)
        val realWakeAt = wallMs(today, 7, 0, 0)
        val now = wallMs(today, 7, 5, 0)

        val events = listOf(
            UsageObservation(sleepStart, ObservationKind.SCREEN_NON_INTERACTIVE, null),
            // Alarm rings for 90s with no KEYGUARD_SHOWN -> must NOT split sleep!
            UsageObservation(alarmAt, ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(alarmAt + 500L, ObservationKind.ACTIVITY_RESUMED, "com.sec.android.app.clockpackage"),
            UsageObservation(alarmOffAt, ObservationKind.SCREEN_NON_INTERACTIVE, null),
            // Real wake-up without lock screen: user opens KakaoTalk
            UsageObservation(realWakeAt, ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(realWakeAt + 1_000L, ObservationKind.ACTIVITY_RESUMED, "com.kakao.talk")
        )

        val report = calculateNightReport(events, days = 3, zone = zone, now = now)
        val seg = report.segments.firstOrNull { it.wakeDate == today }
        assertTrue("Expected full sleep segment ending at real user app wake-up", seg != null)
        assertEquals(sleepStart, seg!!.start)
        assertEquals(realWakeAt + 1_000L, seg.end)
    }

    @Test
    fun `fallback live sleep fills today only when UsageEvents missed sleep`() {
        val today = LocalDate.of(2026, 11, 26)
        val fbStart = wallMs(today, 0, 20, 0)
        val fbEnd = wallMs(today, 6, 50, 0)
        val now = wallMs(today, 6, 51, 0)

        val report = calculateNightReport(
            events = emptyList(),
            days = 3,
            zone = zone,
            now = now,
            finalizeActiveWake = true,
            fallbackLiveSleep = fbStart to fbEnd
        )
        val seg = report.segments.firstOrNull { it.wakeDate == today }
        assertTrue("Expected fallback live sleep segment for today", seg != null)
        assertEquals(fbStart, seg!!.start)
        assertEquals(fbEnd, seg.end)
        assertFalse(report.candidates.isEmpty())
    }

    @Test
    fun `brief 2-minute nocturnal bathroom wake merges split sleep into single 7_5h segment`() {
        val today = LocalDate.of(2026, 11, 26)
        val sleepStart = wallMs(today, 0, 0, 0)
        val midWake = wallMs(today, 3, 30, 0)
        val backToSleep = wallMs(today, 3, 32, 0) // 2 min (> 60s NightRestTracker cutoff)
        val finalWake = wallMs(today, 7, 30, 0)
        val now = wallMs(today, 7, 40, 0)

        val events = listOf(
            UsageObservation(sleepStart, ObservationKind.SCREEN_NON_INTERACTIVE, null),
            UsageObservation(midWake, ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(midWake, ObservationKind.KEYGUARD_HIDDEN, null),
            UsageObservation(backToSleep, ObservationKind.SCREEN_NON_INTERACTIVE, null),
            UsageObservation(finalWake, ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(finalWake, ObservationKind.KEYGUARD_HIDDEN, null)
        )

        val report = calculateNightReport(events, days = 3, zone = zone, now = now)
        val seg = report.segments.firstOrNull { it.wakeDate == today }
        assertTrue("Expected merged full-night sleep segment", seg != null)
        assertEquals(sleepStart, seg!!.start)
        assertEquals(finalWake, seg.end)
        assertEquals(450.0, seg.minutes, 0.1)
        assertEquals(1, seg.briefWakeCount)
        assertEquals("Should produce a single merged candidate instead of two fragments", 1, report.candidates.count { it.wakeDate == today })
    }

    @Test
    fun `two 2_5h nocturnal fragments split by 70s wake merge into 5h sleep instead of vanishing`() {
        val today = LocalDate.of(2026, 11, 26)
        val sleepStart = wallMs(today, 0, 30, 0)
        val midWake = wallMs(today, 3, 0, 0)        // 2.5h (< 3h alone)
        val backToSleep = wallMs(today, 3, 1, 10)   // 70s wake
        val finalWake = wallMs(today, 5, 30, 0)     // ~2.5h (< 3h alone)
        val now = wallMs(today, 5, 40, 0)

        val events = listOf(
            UsageObservation(sleepStart, ObservationKind.SCREEN_NON_INTERACTIVE, null),
            UsageObservation(midWake, ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(midWake, ObservationKind.KEYGUARD_HIDDEN, null),
            UsageObservation(backToSleep, ObservationKind.SCREEN_NON_INTERACTIVE, null),
            UsageObservation(finalWake, ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(finalWake, ObservationKind.KEYGUARD_HIDDEN, null)
        )

        val report = calculateNightReport(events, days = 3, zone = zone, now = now)
        val seg = report.segments.firstOrNull { it.wakeDate == today }
        assertTrue("5h split sleep must NOT vanish as an all-nighter", seg != null)
        assertEquals(sleepStart, seg!!.start)
        assertEquals(finalWake, seg.end)
        assertEquals(300.0, seg.minutes, 0.1)
        assertEquals(1, seg.briefWakeCount)
    }

    @Test
    fun `daytime meetings split by 5-minute break at 11_00 are NOT merged`() {
        val today = LocalDate.of(2026, 11, 26)
        val m1Start = wallMs(today, 9, 0, 0)
        val m1End = wallMs(today, 11, 0, 0)   // 2h
        val m2Start = wallMs(today, 11, 5, 0) // 5m break during daytime
        val m2End = wallMs(today, 13, 0, 0)   // 2h
        val now = wallMs(today, 13, 10, 0)

        val events = listOf(
            UsageObservation(m1Start, ObservationKind.SCREEN_NON_INTERACTIVE, null),
            UsageObservation(m1End, ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(m1End, ObservationKind.KEYGUARD_HIDDEN, null),
            UsageObservation(m2Start, ObservationKind.SCREEN_NON_INTERACTIVE, null),
            UsageObservation(m2End, ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(m2End, ObservationKind.KEYGUARD_HIDDEN, null)
        )

        val report = calculateNightReport(events, days = 3, zone = zone, now = now)
        assertTrue("Daytime 2h+2h meetings must NOT merge into a fake 4h sleep", report.segments.none { it.wakeDate == today })
    }

    @Test
    fun `morning wake followed by 25-minute shower screen-off is NOT merged into sleep`() {
        val today = LocalDate.of(2026, 11, 26)
        val sleepStart = wallMs(today, 0, 0, 0)
        val realWake = wallMs(today, 7, 0, 0)
        val showerStart = wallMs(today, 7, 3, 0) // 3m phone check
        val showerEnd = wallMs(today, 7, 28, 0)  // 25m screen-off (< 45m fragment threshold)
        val now = wallMs(today, 7, 40, 0)

        val events = listOf(
            UsageObservation(sleepStart, ObservationKind.SCREEN_NON_INTERACTIVE, null),
            UsageObservation(realWake, ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(realWake, ObservationKind.KEYGUARD_HIDDEN, null),
            UsageObservation(showerStart, ObservationKind.SCREEN_NON_INTERACTIVE, null),
            UsageObservation(showerEnd, ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(showerEnd, ObservationKind.KEYGUARD_HIDDEN, null)
        )

        val report = calculateNightReport(events, days = 3, zone = zone, now = now)
        val seg = report.segments.firstOrNull { it.wakeDate == today }
        assertTrue(seg != null)
        assertEquals("Wake time must stay at 07:00, not absorb 25m shower", realWake, seg!!.end)
    }
}
