package com.example.itv.domain.widget

import com.example.itv.domain.records.DailyHealthAssessment
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.reward.StreakFlameStage
import com.example.itv.presentation.components.PuppyMood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDate

class HomeWidgetStatusPolicyTest {

    private fun assessment(
        score: Int,
        projectedTier: DailyHealthTier,
        tier: DailyHealthTier = DailyHealthTier.IN_PROGRESS
    ): DailyHealthAssessment = DailyHealthAssessment(
        date = LocalDate.of(2026, 12, 5),
        tier = tier,
        projectedTier = projectedTier,
        score = score,
        headline = "",
        praises = emptyList(),
        cautions = emptyList(),
        axes = emptyList(),
        isPartialData = false,
        evaluatedAxesCount = 4,
        totalAxesCount = 4
    )

    @Test
    fun goldScore86_mapsToBrightMoodAndRelaxedZone() {
        val snap = HomeWidgetStatusPolicy.resolve(
            dateIso = "2026-12-05",
            todayAssessment = assessment(score = 86, projectedTier = DailyHealthTier.GOLD),
            streakDays = 7,
            flameStage = StreakFlameStage.GOLDEN,
            hasPendingYesterdayStamp = false
        )

        assertEquals(PuppyMood.BRIGHT, snap.mood)
        assertEquals("해맑", snap.tierShortLabel)
        assertEquals(WidgetBoundaryZone.RELAXED, snap.boundaryZone)
        assertEquals(12, snap.marginFromBoundary)
        assertEquals("여유 +12", snap.bottomBadgeText)
        assertEquals("✨ 7일", snap.streakPillText)
    }

    @Test
    fun silverScore79_isStillRelaxedWithPlus5Margin() {
        val snap = HomeWidgetStatusPolicy.resolve(
            dateIso = "2026-12-05",
            todayAssessment = assessment(score = 79, projectedTier = DailyHealthTier.SILVER),
            streakDays = 3,
            flameStage = StreakFlameStage.WARM,
            hasPendingYesterdayStamp = false
        )

        assertEquals(PuppyMood.SMILE, snap.mood)
        assertEquals("웃음", snap.tierShortLabel)
        assertEquals(WidgetBoundaryZone.RELAXED, snap.boundaryZone)
        assertEquals("여유 +5", snap.bottomBadgeText)
    }

    @Test
    fun silverScore74To78_mapsToSmileMoodWithCautionZoneNearBoundary() {
        val at78 = HomeWidgetStatusPolicy.resolve(
            dateIso = "2026-12-05",
            todayAssessment = assessment(score = 78, projectedTier = DailyHealthTier.SILVER),
            streakDays = 5,
            flameStage = StreakFlameStage.WARM,
            hasPendingYesterdayStamp = false
        )
        val at74 = HomeWidgetStatusPolicy.resolve(
            dateIso = "2026-12-05",
            todayAssessment = assessment(score = 74, projectedTier = DailyHealthTier.SILVER),
            streakDays = 5,
            flameStage = StreakFlameStage.WARM,
            hasPendingYesterdayStamp = false
        )

        assertEquals(PuppyMood.SMILE, at78.mood)
        assertEquals(WidgetBoundaryZone.CAUTION, at78.boundaryZone)
        assertEquals("주의 +4", at78.bottomBadgeText)

        assertEquals(PuppyMood.SMILE, at74.mood)
        assertEquals(WidgetBoundaryZone.CAUTION, at74.boundaryZone)
        assertEquals("주의 +0", at74.bottomBadgeText)
    }

    @Test
    fun bronzeWarningCritical_mapToExactFiveStageMoodsAndDangerZone() {
        val bronze = HomeWidgetStatusPolicy.resolve(
            dateIso = "2026-12-05",
            todayAssessment = assessment(score = 73, projectedTier = DailyHealthTier.BRONZE),
            streakDays = 4,
            flameStage = StreakFlameStage.WARM,
            hasPendingYesterdayStamp = false
        )
        val warning = HomeWidgetStatusPolicy.resolve(
            dateIso = "2026-12-05",
            todayAssessment = assessment(score = 58, projectedTier = DailyHealthTier.WARNING),
            streakDays = 4,
            flameStage = StreakFlameStage.WARM,
            hasPendingYesterdayStamp = false
        )
        val critical = HomeWidgetStatusPolicy.resolve(
            dateIso = "2026-12-05",
            todayAssessment = assessment(score = 45, projectedTier = DailyHealthTier.CRITICAL),
            streakDays = 4,
            flameStage = StreakFlameStage.WARM,
            hasPendingYesterdayStamp = false
        )

        assertEquals(PuppyMood.SAD, bronze.mood)
        assertEquals("슬픔", bronze.tierShortLabel)
        assertEquals(WidgetBoundaryZone.DANGER, bronze.boundaryZone)
        assertEquals("위험 -1", bronze.bottomBadgeText)

        assertEquals(PuppyMood.ANGRY, warning.mood)
        assertEquals("화남", warning.tierShortLabel)
        assertEquals(WidgetBoundaryZone.DANGER, warning.boundaryZone)
        assertEquals("위험 -16", warning.bottomBadgeText)

        assertEquals(PuppyMood.SICK, critical.mood)
        assertEquals("아픔", critical.tierShortLabel)
        assertEquals(WidgetBoundaryZone.DANGER, critical.boundaryZone)
        assertEquals("위험 -29", critical.bottomBadgeText)
    }

    @Test
    fun severeTriggerDemotionAbove74_stillFlagsDangerAndAngryMood() {
        val snap = HomeWidgetStatusPolicy.resolve(
            dateIso = "2026-12-05",
            todayAssessment = assessment(score = 76, projectedTier = DailyHealthTier.WARNING),
            streakDays = 10,
            flameStage = StreakFlameStage.GOLDEN,
            hasPendingYesterdayStamp = false
        )

        assertEquals(PuppyMood.ANGRY, snap.mood)
        assertEquals(WidgetBoundaryZone.DANGER, snap.boundaryZone)
        assertEquals("위험 · 쉬기", snap.bottomBadgeText)
    }

    @Test
    fun noDataFreshDay_andPendingYesterdayStampBadge_behaveCorrectly() {
        val fresh = HomeWidgetStatusPolicy.resolve(
            dateIso = "2026-12-05",
            todayAssessment = assessment(score = 0, projectedTier = DailyHealthTier.NO_DATA, tier = DailyHealthTier.NO_DATA),
            streakDays = 0,
            flameStage = StreakFlameStage.NONE,
            hasPendingYesterdayStamp = false
        )
        assertEquals(PuppyMood.SMILE, fresh.mood)
        assertEquals(WidgetBoundaryZone.FRESH_DAY, fresh.boundaryZone)
        assertEquals("오늘 시작", fresh.bottomBadgeText)
        assertEquals("🐾 0일", fresh.streakPillText)

        val pending = HomeWidgetStatusPolicy.resolve(
            dateIso = "2026-12-05",
            todayAssessment = assessment(score = 84, projectedTier = DailyHealthTier.GOLD),
            streakDays = 14,
            flameStage = StreakFlameStage.BLUE,
            hasPendingYesterdayStamp = true
        )
        assertEquals("🐾 도장 찍기!", pending.bottomBadgeText)
        assertEquals("💠 14일", pending.streakPillText)
    }

    @Test
    fun fingerprint_changesOnlyWhenVisibleWidgetStateChanges() {
        val a = HomeWidgetStatusPolicy.resolve(
            dateIso = "2026-12-05",
            todayAssessment = assessment(score = 82, projectedTier = DailyHealthTier.SILVER),
            streakDays = 6,
            flameStage = StreakFlameStage.WARM,
            hasPendingYesterdayStamp = false,
            paperThemeId = "classic_grid"
        )
        val b = HomeWidgetStatusPolicy.resolve(
            dateIso = "2026-12-05",
            todayAssessment = assessment(score = 82, projectedTier = DailyHealthTier.SILVER),
            streakDays = 6,
            flameStage = StreakFlameStage.WARM,
            hasPendingYesterdayStamp = false,
            paperThemeId = "classic_grid"
        )
        val c = a.copy(paperThemeId = "sakura_paper")

        assertEquals(a.fingerprint(), b.fingerprint())
        assertNotEquals(a.fingerprint(), c.fingerprint())
    }
}
