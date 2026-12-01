package com.example.itv.infrastructure.sleep

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class BedtimeCareGuardPolicyTest {

    private val zone: ZoneId = ZoneId.of("Asia/Seoul")

    private fun wallMs(date: LocalDate, hour: Int, minute: Int = 0, second: Int = 0): Long =
        date.atTime(hour, minute, second).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `morning briefing does NOT fire 30 seconds after saving bedtime memo at night`() {
        val night = LocalDate.of(2026, 11, 25)
        val memo = BedtimeMemo(
            content = "내일 아침 9시 보고서 제출",
            savedAt = wallMs(night, 23, 40, 0),
            isPendingBriefing = true
        )
        val checkAlarmAt = wallMs(night, 23, 40, 30)

        assertFalse(
            "Turning on screen 30s later to set alarm must NOT fire morning briefing",
            BedtimeMemoStore.isReadyForMorningBriefing(
                memo = memo,
                nowWallMs = checkAlarmAt,
                hasCompletedSleepSinceMemo = false,
                zone = zone
            )
        )
    }

    @Test
    fun `morning briefing waits during brief 02_00 bathroom wake and 03_30 premature wake`() {
        val night = LocalDate.of(2026, 11, 25)
        val morning = LocalDate.of(2026, 11, 26)
        val memo = BedtimeMemo(
            content = "치과 예약 전화하기",
            savedAt = wallMs(night, 23, 40, 0),
            isPendingBriefing = true
        )

        assertFalse(
            "02:00 AM wake (< 3h elapsed) must NOT fire briefing",
            BedtimeMemoStore.isReadyForMorningBriefing(
                memo = memo,
                nowWallMs = wallMs(morning, 2, 0),
                hasCompletedSleepSinceMemo = false,
                zone = zone
            )
        )
        assertFalse(
            "03:30 AM premature wake without completed sleep must wait for morning",
            BedtimeMemoStore.isReadyForMorningBriefing(
                memo = memo,
                nowWallMs = wallMs(morning, 3, 30),
                hasCompletedSleepSinceMemo = false,
                zone = zone
            )
        )
    }

    @Test
    fun `morning briefing fires on morning wake-up after sleep`() {
        val night = LocalDate.of(2026, 11, 25)
        val morning = LocalDate.of(2026, 11, 26)
        val memo = BedtimeMemo(
            content = "내일 아침 9시 보고서 제출",
            savedAt = wallMs(night, 23, 40, 0),
            isPendingBriefing = true
        )

        assertTrue(
            "07:00 AM wake-up should display morning briefing",
            BedtimeMemoStore.isReadyForMorningBriefing(
                memo = memo,
                nowWallMs = wallMs(morning, 7, 0),
                hasCompletedSleepSinceMemo = true,
                zone = zone
            )
        )
    }

    @Test
    fun `morning briefing fires at 04_45 when genuine completed sleep after memo is detected`() {
        val morning = LocalDate.of(2026, 11, 26)
        val memo = BedtimeMemo(
            content = "새벽 기차표 확인",
            savedAt = wallMs(morning, 1, 15, 0),
            isPendingBriefing = true
        )

        assertTrue(
            "Genuine 3.5h sleep ending at 04:45 should show morning briefing",
            BedtimeMemoStore.isReadyForMorningBriefing(
                memo = memo,
                nowWallMs = wallMs(morning, 4, 45),
                hasCompletedSleepSinceMemo = true,
                zone = zone
            )
        )
    }

    @Test
    fun `stale screen filter auto-restore waits during active night and restores on morning unlock`() {
        val morning = LocalDate.of(2026, 11, 26)
        val enabledAt = wallMs(morning, 0, 10)

        assertFalse(
            "Should NOT auto-restore after only 50 minutes at 01:00 AM",
            GrayscaleOverlayController.shouldAutoRestoreStaleFilter(
                enabledAtWallMs = enabledAt,
                nowWallMs = wallMs(morning, 1, 0),
                zone = zone
            )
        )
        assertFalse(
            "Should NOT auto-restore at 03:30 AM (pre-morning hours)",
            GrayscaleOverlayController.shouldAutoRestoreStaleFilter(
                enabledAtWallMs = enabledAt,
                nowWallMs = wallMs(morning, 3, 30),
                zone = zone
            )
        )
        assertTrue(
            "Should auto-restore at 07:30 AM morning unlock even in dark room / after process restart",
            GrayscaleOverlayController.shouldAutoRestoreStaleFilter(
                enabledAtWallMs = enabledAt,
                nowWallMs = wallMs(morning, 7, 30),
                zone = zone
            )
        )
        assertTrue(
            "Should always auto-restore if >= 8h elapsed even past 19:00",
            GrayscaleOverlayController.shouldAutoRestoreStaleFilter(
                enabledAtWallMs = enabledAt,
                nowWallMs = wallMs(morning, 19, 30),
                zone = zone
            )
        )
    }
}
