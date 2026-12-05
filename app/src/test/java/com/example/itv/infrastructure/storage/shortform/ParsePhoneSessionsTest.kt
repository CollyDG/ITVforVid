package com.example.itv.infrastructure.storage.shortform

import com.example.itv.domain.records.ObservationKind
import com.example.itv.domain.records.UsageObservation
import com.example.itv.domain.records.calculateDailyHourlyBreakdowns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ParsePhoneSessionsTest {

    private val zone = ZoneId.systemDefault()
    private val baseDay = LocalDate.of(2026, 12, 1)

    private fun at(hour: Int, minute: Int, second: Int = 0): Long =
        baseDay.atTime(hour, minute, second).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun continuousYouTubeSessionSurvivesPeriodicOtherEvents() {
        val start = at(10, 0, 0)
        val youtubeStart = at(10, 0, 2)
        val youtubeEnd = at(15, 13, 2) // 5h 13m = 313 minutes
        val screenOff = at(15, 13, 3)

        val events = mutableListOf<UsageObservation>()
        events += UsageObservation(start, ObservationKind.SCREEN_INTERACTIVE, null)
        events += UsageObservation(youtubeStart, ObservationKind.ACTIVITY_RESUMED, ShortformPersonalStatsStore.PKG_YOUTUBE)

        // Emit realistic ObservationKind.OTHER system events every 35 seconds during continuous viewing
        var cursor = youtubeStart + 35_000L
        while (cursor < youtubeEnd) {
            events += UsageObservation(cursor, ObservationKind.OTHER, ShortformPersonalStatsStore.PKG_YOUTUBE)
            cursor += 35_000L
        }

        events += UsageObservation(youtubeEnd, ObservationKind.ACTIVITY_PAUSED, ShortformPersonalStatsStore.PKG_YOUTUBE)
        events += UsageObservation(screenOff, ObservationKind.SCREEN_NON_INTERACTIVE, null)

        val sessions = ShortformPersonalStatsStore.parsePhoneSessions(events)
        assertEquals("Expected single continuous 5h13m session", 1, sessions.size)
        val session = sessions.single()
        assertEquals(screenOff - start, session.durationMs)
        assertEquals(screenOff - start, session.shortformMs)
        assertEquals(0L, session.generalMs)
    }

    @Test
    fun multiAppSessionCreditsFullDurationsWithout60sCap() {
        val t0 = at(12, 0, 0)
        val t1 = at(14, 0, 0) // 2h YouTube
        val t2 = at(15, 0, 0) // 1h Chrome

        val events = listOf(
            UsageObservation(t0, ObservationKind.ACTIVITY_RESUMED, ShortformPersonalStatsStore.PKG_YOUTUBE),
            UsageObservation(t0 + 45_000L, ObservationKind.OTHER, "com.android.systemui"),
            UsageObservation(t1, ObservationKind.ACTIVITY_RESUMED, "com.android.chrome"),
            UsageObservation(t1 + 45_000L, ObservationKind.OTHER, "com.android.chrome"),
            UsageObservation(t2, ObservationKind.SCREEN_NON_INTERACTIVE, null)
        )

        val sessions = ShortformPersonalStatsStore.parsePhoneSessions(events)
        assertEquals(1, sessions.size)
        val s = sessions.single()
        assertEquals(3L * 60 * 60_000L, s.durationMs)
        assertEquals(2L * 60 * 60_000L, s.shortformMs)
        assertEquals(1L * 60 * 60_000L, s.generalMs)
    }

    @Test
    fun missedScreenOffDoesNotBridgeSleepGapOnScreenInteractive() {
        val nightStart = at(22, 0, 0)
        val nightSwitch = at(22, 15, 0)
        // Missing PAUSED & SCREEN_NON_INTERACTIVE here, then next morning screen turns on
        val morningWake = baseDay.plusDays(1).atTime(7, 0, 0).atZone(zone).toInstant().toEpochMilli()
        val morningApp = morningWake + 2_000L
        val morningOff = morningWake + 10 * 60_000L

        val events = listOf(
            UsageObservation(nightStart, ObservationKind.ACTIVITY_RESUMED, "com.kakao.talk"),
            UsageObservation(nightSwitch, ObservationKind.ACTIVITY_RESUMED, "com.android.chrome"),
            UsageObservation(morningWake, ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(morningApp, ObservationKind.ACTIVITY_RESUMED, "com.kakao.talk"),
            UsageObservation(morningOff, ObservationKind.SCREEN_NON_INTERACTIVE, null)
        )

        val sessions = ShortformPersonalStatsStore.parsePhoneSessions(events)
        assertEquals(2, sessions.size)
        assertEquals(15 * 60_000L, sessions[0].durationMs)
        assertEquals(10 * 60_000L, sessions[1].durationMs)
    }

    @Test
    fun missedScreenOffAfterPauseSplitsBeforeNextActivityResume() {
        val t0 = at(9, 0, 0)
        val t1 = at(9, 10, 0) // 10m app use then paused, SCREEN_NON_INTERACTIVE missed
        val t2 = at(11, 10, 0) // 2h later next app resumes
        val t3 = at(11, 20, 0)

        val events = listOf(
            UsageObservation(t0, ObservationKind.ACTIVITY_RESUMED, "com.kakao.talk"),
            UsageObservation(t1, ObservationKind.ACTIVITY_PAUSED, "com.kakao.talk"),
            UsageObservation(t2, ObservationKind.ACTIVITY_RESUMED, "com.android.chrome"),
            UsageObservation(t3, ObservationKind.SCREEN_NON_INTERACTIVE, null)
        )

        val sessions = ShortformPersonalStatsStore.parsePhoneSessions(events)
        assertEquals(2, sessions.size)
        assertEquals(10 * 60_000L, sessions[0].durationMs)
        assertEquals(10 * 60_000L, sessions[1].durationMs)
    }

    @Test
    fun latePauseFromPreviousAppDoesNotCloseNewForegroundApp() {
        val t0 = at(13, 0, 0)
        val t1 = at(13, 5, 0)
        val t1LatePause = t1 + 20L
        val t2 = at(13, 35, 0)

        val events = listOf(
            UsageObservation(t0, ObservationKind.ACTIVITY_RESUMED, "com.kakao.talk"),
            UsageObservation(t1, ObservationKind.ACTIVITY_RESUMED, ShortformPersonalStatsStore.PKG_YOUTUBE),
            UsageObservation(t1LatePause, ObservationKind.ACTIVITY_PAUSED, "com.kakao.talk"),
            UsageObservation(t1 + 60_000L, ObservationKind.OTHER, ShortformPersonalStatsStore.PKG_YOUTUBE),
            UsageObservation(t2, ObservationKind.SCREEN_NON_INTERACTIVE, null)
        )

        val sessions = ShortformPersonalStatsStore.parsePhoneSessions(events)
        assertEquals(1, sessions.size)
        assertEquals(35 * 60_000L, sessions.single().durationMs)
        assertEquals(30 * 60_000L, sessions.single().shortformMs)
        assertEquals(5 * 60_000L, sessions.single().generalMs)
    }

    @Test
    fun pureLockscreenPeekWithoutAnyAppResumeIsIgnored() {
        val events = listOf(
            UsageObservation(at(8, 0, 0), ObservationKind.SCREEN_INTERACTIVE, null),
            UsageObservation(at(8, 0, 15), ObservationKind.SCREEN_NON_INTERACTIVE, null)
        )
        val sessions = ShortformPersonalStatsStore.parsePhoneSessions(events)
        assertTrue(sessions.isEmpty())
    }

    @Test
    fun parsePhoneSessionsMatchesHourlyBreakdownFor8h16mDayWith5h13mYouTube() {
        val dayStart = baseDay.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = baseDay.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val events = mutableListOf<UsageObservation>()
        // Session 1: 09:00 ~ 14:13 (5h 13m YouTube with OTHER events every 40s)
        val s1Start = at(9, 0, 0)
        val s1End = at(14, 13, 0)
        events += UsageObservation(s1Start, ObservationKind.ACTIVITY_RESUMED, ShortformPersonalStatsStore.PKG_YOUTUBE)
        var t = s1Start + 40_000L
        while (t < s1End) {
            events += UsageObservation(t, ObservationKind.OTHER, ShortformPersonalStatsStore.PKG_YOUTUBE)
            t += 40_000L
        }
        events += UsageObservation(s1End, ObservationKind.ACTIVITY_PAUSED, ShortformPersonalStatsStore.PKG_YOUTUBE)
        events += UsageObservation(s1End + 500L, ObservationKind.SCREEN_NON_INTERACTIVE, null)

        // Session 2: 16:00 ~ 19:03 (3h 03m other apps -> total 8h 16m = 496m)
        val s2Start = at(16, 0, 0)
        val s2End = at(19, 3, 0)
        events += UsageObservation(s2Start, ObservationKind.ACTIVITY_RESUMED, "com.android.chrome")
        t = s2Start + 40_000L
        while (t < s2End) {
            events += UsageObservation(t, ObservationKind.OTHER, "com.android.chrome")
            t += 40_000L
        }
        events += UsageObservation(s2End, ObservationKind.ACTIVITY_PAUSED, "com.android.chrome")
        events += UsageObservation(s2End + 500L, ObservationKind.SCREEN_NON_INTERACTIVE, null)

        val sessionsTotalMs = ShortformPersonalStatsStore.parsePhoneSessions(events).sumOf { it.durationMs }
        val breakdown = calculateDailyHourlyBreakdowns(events, zone, dayStart, dayEnd)[baseDay]!!
        val breakdownTotalMs = (breakdown.totalMinutes * 60_000.0).toLong()

        val expectedMs = 496L * 60_000L // 8h 16m
        assertEquals(expectedMs, breakdownTotalMs)
        assertTrue(
            "Expected sessionsTotalMs ($sessionsTotalMs) to closely match breakdownTotalMs ($breakdownTotalMs)",
            kotlin.math.abs(sessionsTotalMs - breakdownTotalMs) <= 2_000L
        )
    }
}
