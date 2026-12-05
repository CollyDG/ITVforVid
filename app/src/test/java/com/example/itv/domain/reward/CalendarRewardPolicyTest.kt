package com.example.itv.domain.reward

import com.example.itv.domain.records.DailyHealthTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CalendarRewardPolicyTest {

    @Test
    fun monthlyCounterUnlocksAt5_12_20AndTracksClaimedChests() {
        val ym = YearMonth.of(2026, 11)

        // 4개(해맑음 2 + 웃음 2): 모두 잠금
        val c4 = CalendarStreakPolicy.evaluateMonthlyCounter(ym, goldCount = 2, silverCount = 2, claimedTiers = emptySet())
        assertEquals(4, c4.happyCount)
        assertEquals(0, c4.claimableCount)
        assertTrue(c4.chests.all { it.status == ChestClaimStatus.LOCKED })
        assertEquals(1, c4.chests.first { it.tier == MonthlyChestTier.BRONZE }.remainingToUnlock)

        // 12개(해맑음 7 + 웃음 5), 동 상자는 이미 수령
        val c12 = CalendarStreakPolicy.evaluateMonthlyCounter(
            ym,
            goldCount = 7,
            silverCount = 5,
            claimedTiers = setOf(MonthlyChestTier.BRONZE)
        )
        assertEquals(12, c12.happyCount)
        assertEquals(ChestClaimStatus.CLAIMED, c12.chests[0].status)
        assertEquals(ChestClaimStatus.UNLOCKED_CLAIMABLE, c12.chests[1].status)
        assertEquals(ChestClaimStatus.LOCKED, c12.chests[2].status)
        assertEquals(8, c12.chests[2].remainingToUnlock)
        assertEquals(1, c12.claimableCount)

        // 20개 달성: 금 상자까지 모두 열림
        val c20 = CalendarStreakPolicy.evaluateMonthlyCounter(
            ym,
            goldCount = 12,
            silverCount = 8,
            claimedTiers = setOf(MonthlyChestTier.BRONZE, MonthlyChestTier.SILVER)
        )
        assertEquals(20, c20.happyCount)
        assertEquals(ChestClaimStatus.UNLOCKED_CLAIMABLE, c20.chests[2].status)
        assertEquals(1f, c20.overallProgress, 0.001f)
    }

    @Test
    fun streakCountsConsecutivePositiveDaysAcrossMonthBoundaryAndInProgressToday() {
        val today = LocalDate.of(2026, 11, 3)
        val dayTiers = mapOf(
            LocalDate.of(2026, 10, 30) to DailyHealthTier.GOLD,
            LocalDate.of(2026, 10, 31) to DailyHealthTier.SILVER,
            LocalDate.of(2026, 11, 1) to DailyHealthTier.GOLD,
            LocalDate.of(2026, 11, 2) to DailyHealthTier.SILVER,
            LocalDate.of(2026, 11, 3) to DailyHealthTier.IN_PROGRESS
        )

        val summary = CalendarStreakPolicy.evaluateStreak(
            dayTiers = dayTiers,
            today = today,
            protectedDates = emptySet(),
            availableShields = 1,
            persistedBestStreak = 2,
            todayProjectedTier = DailyHealthTier.GOLD
        )

        assertEquals(4, summary.currentStreak)
        assertEquals(4, summary.bestStreak)
        assertEquals(7, summary.nextMilestone)
        assertEquals(3, summary.daysToNextMilestone)
        assertNull(summary.autoShieldCandidateDate)
        assertTrue(summary.isTodayProjectedPositive)
    }

    @Test
    fun streakAutoShieldCandidateTriggersWhenPriorStreakExistsAndPreservesOnceProtected() {
        val today = LocalDate.of(2026, 11, 10)
        val missedDay = LocalDate.of(2026, 11, 9)
        val dayTiers = mapOf(
            LocalDate.of(2026, 11, 6) to DailyHealthTier.GOLD,
            LocalDate.of(2026, 11, 7) to DailyHealthTier.SILVER,
            LocalDate.of(2026, 11, 8) to DailyHealthTier.GOLD,
            missedDay to DailyHealthTier.BRONZE, // 하루 삐끗 (슬픔)
            today to DailyHealthTier.IN_PROGRESS
        )

        // 보호권 보유 중: 직전 3일 스트릭이 있으므로 11/9가 보호권(SHIELD) 자동 방어 후보로 잡힘
        val beforeProtect = CalendarStreakPolicy.evaluateStreak(
            dayTiers = dayTiers,
            today = today,
            protectedDates = emptySet(),
            availableShields = 1,
            availablePoints = 0L
        )
        assertEquals(missedDay, beforeProtect.autoShieldCandidateDate)
        assertEquals(StreakProtectionSource.SHIELD, beforeProtect.autoProtectionSource)
        assertEquals(0, beforeProtect.currentStreak)

        // 보호권은 없지만 포인트가 150P 이상이면 포인트(POINTS) 자동 방어 후보로 잡힘
        val pointsFallback = CalendarStreakPolicy.evaluateStreak(
            dayTiers = dayTiers,
            today = today,
            protectedDates = emptySet(),
            availableShields = 0,
            availablePoints = 200L
        )
        assertEquals(missedDay, pointsFallback.autoShieldCandidateDate)
        assertEquals(StreakProtectionSource.POINTS, pointsFallback.autoProtectionSource)

        // 보호권 적용 후: 11/9가 protectedDates에 들어가면서 기존 3일 스트릭이 끊기지 않고 유지됨
        val afterProtect = CalendarStreakPolicy.evaluateStreak(
            dayTiers = dayTiers,
            today = today,
            protectedDates = setOf(missedDay),
            availableShields = 0,
            availablePoints = 0L
        )
        assertNull(afterProtect.autoShieldCandidateDate)
        assertNull(afterProtect.autoProtectionSource)
        assertEquals(3, afterProtect.currentStreak)
        assertEquals(setOf(missedDay), afterProtect.activeShieldProtectedDates)
    }

    @Test
    fun streakDoesNotWasteShieldOrPointsWhenNoPriorStreakExists() {
        val today = LocalDate.of(2026, 11, 10)
        val dayTiers = mapOf(
            LocalDate.of(2026, 11, 8) to DailyHealthTier.WARNING,
            LocalDate.of(2026, 11, 9) to DailyHealthTier.BRONZE,
            today to DailyHealthTier.IN_PROGRESS
        )

        val summary = CalendarStreakPolicy.evaluateStreak(
            dayTiers = dayTiers,
            today = today,
            protectedDates = emptySet(),
            availableShields = 2,
            availablePoints = 500L
        )
        assertEquals(0, summary.currentStreak)
        assertNull(summary.autoShieldCandidateDate)
        assertNull(summary.autoProtectionSource)
    }

    @Test
    fun dailyStampBonusScalesWithStreakAndRejectsNegativeTiers() {
        val day1Gold = StreakRewardConfig.dailyStampBonusFor(1, DailyHealthTier.GOLD)
        assertEquals(15L, day1Gold.exp)
        assertEquals(10L, day1Gold.points)

        val day3Silver = StreakRewardConfig.dailyStampBonusFor(3, DailyHealthTier.SILVER)
        assertEquals(10L, day3Silver.exp)
        assertEquals(15L, day3Silver.points)

        val day7Gold = StreakRewardConfig.dailyStampBonusFor(7, DailyHealthTier.GOLD)
        assertEquals(15L, day7Gold.exp)
        assertEquals(20L, day7Gold.points)

        val day14Gold = StreakRewardConfig.dailyStampBonusFor(14, DailyHealthTier.GOLD)
        assertEquals(15L, day14Gold.exp)
        assertEquals(30L, day14Gold.points)

        val day30Gold = StreakRewardConfig.dailyStampBonusFor(30, DailyHealthTier.GOLD)
        assertEquals(15L, day30Gold.exp)
        assertEquals(35L, day30Gold.points)

        val negative = StreakRewardConfig.dailyStampBonusFor(10, DailyHealthTier.BRONZE)
        assertEquals(0L, negative.exp)
        assertEquals(0L, negative.points)
    }

    @Test
    fun stampStreakPayoutUnlocksMilestonesOnceAndConvertsOverflowShieldsToPoints() {
        // 3일 달성 시: 데일리 보너스(15 EXP / 15 P) + 3일 마일스톤(50 EXP / 80 P)
        val day3 = CalendarStreakPolicy.computeStampStreakPayout(
            resultingStreak = 3,
            tier = DailyHealthTier.GOLD,
            currentShields = 1,
            claimedMilestones = emptySet()
        )
        assertEquals(listOf(3), day3.unlockedMilestones.map { it.requiredDays })
        assertEquals(65L, day3.totalExp)
        assertEquals(95L, day3.totalPoints)
        assertEquals(0, day3.shieldsGained)
        assertEquals(0L, day3.overflowShieldBonusPoints)

        // 이미 3일 마일스톤을 수령한 뒤 끊겼다 다시 3일이 되면 데일리 보너스만 지급 (마일스톤 중복 파밍 방지)
        val day3Repeat = CalendarStreakPolicy.computeStampStreakPayout(
            resultingStreak = 3,
            tier = DailyHealthTier.GOLD,
            currentShields = 1,
            claimedMilestones = setOf(3)
        )
        assertTrue(day3Repeat.unlockedMilestones.isEmpty())
        assertEquals(15L, day3Repeat.totalExp)
        assertEquals(15L, day3Repeat.totalPoints)

        // 7일 달성 시 보호권이 이미 최대치(2개)라면 보호권 대신 초과 환산 포인트(+100 P) 자동 지급
        val day7Overflow = CalendarStreakPolicy.computeStampStreakPayout(
            resultingStreak = 7,
            tier = DailyHealthTier.SILVER,
            currentShields = CalendarStreakPolicy.MAX_STREAK_SHIELDS,
            claimedMilestones = setOf(3)
        )
        assertEquals(listOf(7), day7Overflow.unlockedMilestones.map { it.requiredDays })
        assertEquals(0, day7Overflow.shieldsGained)
        assertEquals(CalendarStreakPolicy.OVERFLOW_SHIELD_BONUS_POINTS, day7Overflow.overflowShieldBonusPoints)
        assertEquals(10L + 100L, day7Overflow.totalExp)
        assertEquals(20L + 150L + CalendarStreakPolicy.OVERFLOW_SHIELD_BONUS_POINTS, day7Overflow.totalPoints)

        // 기존 장기 스트릭 사용자(10일)가 업데이트 후 처음 스탬프를 찍으면 미수령 3일·7일 마일스톤 모두 누락 없이 지급
        val catchUp = CalendarStreakPolicy.computeStampStreakPayout(
            resultingStreak = 10,
            tier = DailyHealthTier.GOLD,
            currentShields = 0,
            claimedMilestones = emptySet()
        )
        assertEquals(listOf(3, 7), catchUp.unlockedMilestones.map { it.requiredDays })
        assertEquals(1, catchUp.shieldsGained)
        assertEquals(0L, catchUp.overflowShieldBonusPoints)
    }

    @Test
    fun flameStageEvolvesAcrossMilestones() {
        assertEquals(StreakFlameStage.NONE, StreakRewardConfig.flameStageFor(0))
        assertEquals(StreakFlameStage.SPARK, StreakRewardConfig.flameStageFor(1))
        assertEquals(StreakFlameStage.WARM, StreakRewardConfig.flameStageFor(3))
        assertEquals(StreakFlameStage.GOLDEN, StreakRewardConfig.flameStageFor(7))
        assertEquals(StreakFlameStage.BLUE, StreakRewardConfig.flameStageFor(14))
        assertEquals(StreakFlameStage.CROWN, StreakRewardConfig.flameStageFor(30))
    }

    @Test
    fun calendarStreakVisualsConnectRunsMarkTipsAndMilestonesAndCapAtWeekEdges() {
        // 2026-05: May 1 is Friday, May 2 is Saturday, May 3 is Sunday, May 4 is Monday ...
        val month = YearMonth.of(2026, 5)
        val today = LocalDate.of(2026, 5, 14)

        val tiers = mapOf(
            // Past 3-day run crossing Sat(2) -> Sun(3) -> Mon(4)
            LocalDate.of(2026, 5, 2) to DailyHealthTier.GOLD,
            LocalDate.of(2026, 5, 3) to DailyHealthTier.SILVER,
            LocalDate.of(2026, 5, 4) to DailyHealthTier.GOLD,
            // Past isolated 1-day stamp (should NOT show ribbon or flame)
            LocalDate.of(2026, 5, 7) to DailyHealthTier.GOLD,
            // Current active 3-positive-day run with a shield bridge on May 12: May 10(Sun), 11(Mon), 12(SHIELD), 13(Wed)
            LocalDate.of(2026, 5, 10) to DailyHealthTier.GOLD,
            LocalDate.of(2026, 5, 11) to DailyHealthTier.SILVER,
            LocalDate.of(2026, 5, 12) to DailyHealthTier.WARNING,
            LocalDate.of(2026, 5, 13) to DailyHealthTier.GOLD,
            LocalDate.of(2026, 5, 14) to DailyHealthTier.IN_PROGRESS
        )
        val protectedDates = setOf(LocalDate.of(2026, 5, 12))

        val visuals = CalendarStreakPolicy.computeCalendarStreakVisuals(
            viewMonth = month,
            dayTiers = tiers,
            today = today,
            protectedDates = protectedDates
        )

        // Past isolated day 7 excluded
        assertNull(visuals[LocalDate.of(2026, 5, 7)])

        // Past 3-day run (May 2-4): Sat(2) capped on right, Sun(3) capped on left & connected right, Mon(4) is milestone 3 & tip
        val may2 = visuals[LocalDate.of(2026, 5, 2)]!!
        assertFalse(may2.isCurrentActiveRun)
        assertTrue(may2.hasRibbon)
        assertFalse(may2.connectsRight) // Saturday edge!
        assertFalse(may2.showFlameBadge)

        val may3 = visuals[LocalDate.of(2026, 5, 3)]!!
        assertFalse(may3.connectsLeft) // Sunday edge!
        assertTrue(may3.connectsRight)

        val may4 = visuals[LocalDate.of(2026, 5, 4)]!!
        assertTrue(may4.connectsLeft)
        assertFalse(may4.connectsRight)
        assertTrue(may4.isMilestoneDay)
        assertTrue(may4.showFlameBadge)

        // 4-day run (May 2-5): day 3 milestone (May 4) should NOT show duplicate flame; only run end (May 5) shows flame
        val tiersFourDay = tiers + (LocalDate.of(2026, 5, 5) to DailyHealthTier.SILVER)
        val visualsFourDay = CalendarStreakPolicy.computeCalendarStreakVisuals(
            viewMonth = month,
            dayTiers = tiersFourDay,
            today = today,
            protectedDates = protectedDates
        )
        assertFalse(visualsFourDay[LocalDate.of(2026, 5, 4)]!!.showFlameBadge)
        assertTrue(visualsFourDay[LocalDate.of(2026, 5, 5)]!!.showFlameBadge)

        // Current active run (May 10-13) with shield bridge on May 12
        val may10 = visuals[LocalDate.of(2026, 5, 10)]!!
        assertTrue(may10.isCurrentActiveRun)
        assertFalse(may10.connectsLeft)
        assertTrue(may10.connectsRight)

        val may12 = visuals[LocalDate.of(2026, 5, 12)]!!
        assertTrue(may12.isCurrentActiveRun)
        assertTrue(may12.isShieldBridge)
        assertTrue(may12.connectsLeft)
        assertTrue(may12.connectsRight)
        assertFalse(may12.showFlameBadge)

        val may13 = visuals[LocalDate.of(2026, 5, 13)]!!
        assertTrue(may13.isCurrentActiveRun)
        assertEquals(3, may13.dayIndexInRun)
        assertTrue(may13.isMilestoneDay)
        assertTrue(may13.showFlameBadge)
        assertTrue(may13.connectsLeft)
        assertFalse(may13.connectsRight)
    }

    @Test
    fun streakBreakPromptCoversShieldPointsInsufficientAndSkipCases() {
        val breakDate = LocalDate.of(2026, 12, 1)
        val priorDays = mapOf(
            LocalDate.of(2026, 11, 28) to DailyHealthTier.GOLD,
            LocalDate.of(2026, 11, 29) to DailyHealthTier.SILVER,
            LocalDate.of(2026, 11, 30) to DailyHealthTier.GOLD,
            breakDate to DailyHealthTier.BRONZE
        )

        // 1. Shield available -> prefers SHIELD
        val shieldPrompt = CalendarStreakPolicy.evaluateStreakBreakPrompt(
            date = breakDate,
            tier = DailyHealthTier.BRONZE,
            dayTiers = priorDays,
            protectedDates = emptySet(),
            availableShields = 1,
            availablePoints = 300L
        )!!
        assertEquals(3, shieldPrompt.priorStreak)
        assertEquals(StreakProtectionSource.SHIELD, shieldPrompt.preferredSource)
        assertTrue(shieldPrompt.canProtect)

        // 2. No shield, enough points -> prefers POINTS
        val pointsPrompt = CalendarStreakPolicy.evaluateStreakBreakPrompt(
            date = breakDate,
            tier = DailyHealthTier.WARNING,
            dayTiers = priorDays,
            protectedDates = emptySet(),
            availableShields = 0,
            availablePoints = 150L
        )!!
        assertEquals(3, pointsPrompt.priorStreak)
        assertEquals(StreakProtectionSource.POINTS, pointsPrompt.preferredSource)
        assertTrue(pointsPrompt.canProtect)

        // 3. No shield and insufficient points -> prompt informs user (canProtect = false)
        val insufficientPrompt = CalendarStreakPolicy.evaluateStreakBreakPrompt(
            date = breakDate,
            tier = DailyHealthTier.CRITICAL,
            dayTiers = priorDays,
            protectedDates = emptySet(),
            availableShields = 0,
            availablePoints = 80L
        )!!
        assertEquals(3, insufficientPrompt.priorStreak)
        assertNull(insufficientPrompt.preferredSource)
        assertFalse(insufficientPrompt.canProtect)

        // 4. Positive stamp -> no prompt
        assertNull(
            CalendarStreakPolicy.evaluateStreakBreakPrompt(
                date = breakDate,
                tier = DailyHealthTier.SILVER,
                dayTiers = priorDays + (breakDate to DailyHealthTier.SILVER),
                protectedDates = emptySet(),
                availableShields = 1,
                availablePoints = 300L
            )
        )

        // 5. Already protected date -> no prompt
        assertNull(
            CalendarStreakPolicy.evaluateStreakBreakPrompt(
                date = breakDate,
                tier = DailyHealthTier.BRONZE,
                dayTiers = priorDays,
                protectedDates = setOf(breakDate),
                availableShields = 1,
                availablePoints = 300L
            )
        )

        // 6. No prior streak -> no prompt
        assertNull(
            CalendarStreakPolicy.evaluateStreakBreakPrompt(
                date = breakDate,
                tier = DailyHealthTier.BRONZE,
                dayTiers = mapOf(breakDate to DailyHealthTier.BRONZE),
                protectedDates = emptySet(),
                availableShields = 2,
                availablePoints = 500L
            )
        )
    }
}
