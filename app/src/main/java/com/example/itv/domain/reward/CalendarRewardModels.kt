package com.example.itv.domain.reward

import com.example.itv.domain.records.DailyHealthTier
import java.time.LocalDate
import java.time.YearMonth

/**
 * 월간 해맑음(GOLD) + 웃음(SILVER) 스탬프 누적 보상 상자 등급 (5개 / 12개 / 20개)
 */
internal enum class MonthlyChestTier(
    val requiredHappyStamps: Int,
    val title: String,
    val shortTitle: String,
    val keyLabel: String,
    val rewardExp: Long,
    val rewardPoints: Long,
    val bonusShields: Int
) {
    BRONZE(
        requiredHappyStamps = 5,
        title = "나무 보물상자",
        shortTitle = "나무 상자",
        keyLabel = "무쇠 뼈다귀 열쇠",
        rewardExp = 60L,
        rewardPoints = 120L,
        bonusShields = 0
    ),
    SILVER(
        requiredHappyStamps = 12,
        title = "은 보물상자",
        shortTitle = "은 상자",
        keyLabel = "은 별빛 열쇠",
        rewardExp = 120L,
        rewardPoints = 250L,
        bonusShields = 1
    ),
    GOLD(
        requiredHappyStamps = 20,
        title = "황동 보물상자",
        shortTitle = "황동 상자",
        keyLabel = "황동 왕관 열쇠",
        rewardExp = 250L,
        rewardPoints = 500L,
        bonusShields = 1
    )
}

internal enum class ChestClaimStatus {
    LOCKED,
    UNLOCKED_CLAIMABLE,
    CLAIMED
}

internal data class MonthlyChestItemState(
    val tier: MonthlyChestTier,
    val status: ChestClaimStatus,
    val remainingToUnlock: Int,
    val progressFraction: Float
)

internal data class MonthlyCounterState(
    val yearMonth: YearMonth,
    val happyCount: Int,
    val goldCount: Int,
    val silverCount: Int,
    val chests: List<MonthlyChestItemState>
) {
    val maxTarget: Int get() = MonthlyChestTier.GOLD.requiredHappyStamps
    val overallProgress: Float get() = (happyCount.toFloat() / maxTarget.toFloat()).coerceIn(0f, 1f)
    val claimableCount: Int get() = chests.count { it.status == ChestClaimStatus.UNLOCKED_CLAIMABLE }
    val nextLockedChest: MonthlyChestItemState? get() = chests.firstOrNull { it.status == ChestClaimStatus.LOCKED }
}

internal enum class StreakProtectionSource {
    SHIELD,
    POINTS
}

/**
 * 연속 건강 스트릭 마일스톤 정의.
 * 추후 달성 일수(requiredDays)나 보상 수치는 [StreakRewardConfig.MILESTONES]에서 한 번에 수정할 수 있습니다.
 */
internal data class StreakMilestoneSpec(
    val requiredDays: Int,
    val title: String,
    val badgeEmoji: String,
    val rewardExp: Long,
    val rewardPoints: Long,
    val bonusShields: Int
)

/**
 * 아침 스탬프(해맑음·웃음)가 찍힐 때 함께 지급되는 데일리 연속 보너스.
 */
internal data class DailyStreakBonusSpec(
    val exp: Long,
    val points: Long
)

/**
 * 연속 스트릭 일수에 따른 시각적 불꽃 단계 & 칭호.
 */
internal enum class StreakFlameStage(
    val minDays: Int,
    val emoji: String,
    val label: String
) {
    NONE(0, "🐾", "첫 스트릭 대기"),
    SPARK(1, "🔥", "작은 불씨"),
    WARM(3, "🔥", "작심삼일 돌파"),
    GOLDEN(7, "✨", "일주일 리듬"),
    BLUE(14, "💠", "습관 정착기"),
    CROWN(30, "👑", "건강 마스터")
}

/**
 * 아침 스탬프 확정 시 자동 지급된 연속 스트릭 보상 결과 (데일리 보너스 + 신규 달성 마일스톤 합산).
 */
internal data class StampStreakGrantResult(
    val date: LocalDate,
    val tier: DailyHealthTier,
    val resultingStreak: Int,
    val dailyBonusExp: Long,
    val dailyBonusPoints: Long,
    val unlockedMilestones: List<StreakMilestoneSpec>,
    val totalExpGained: Long,
    val totalPointsGained: Long,
    val shieldsGained: Int,
    val overflowShieldBonusPoints: Long,
    val didLevelUp: Boolean,
    val newLevel: Int,
    val autonomousExpGained: Long = 0L,
    val autonomousPointsGained: Long = 0L,
    val autonomousWalksGranted: Int = 0,
    val spareRestBonusPercent: Int = 0,
    val spareRestMinutes: Int = 0,
    val creditedAutonomousRestSeconds: Long = 0L
)

/**
 * 연속 스트릭 보상/마일스톤 중앙 설정.
 * 날짜(일수)나 보상 값을 추후 변경할 때 이 객체만 수정하면 도메인·저장소·UI 전체에 일괄 반영됩니다.
 */
internal object StreakRewardConfig {
    val MILESTONES: List<StreakMilestoneSpec> = listOf(
        StreakMilestoneSpec(
            requiredDays = 3,
            title = "작심삼일 돌파",
            badgeEmoji = "🔥",
            rewardExp = 50L,
            rewardPoints = 80L,
            bonusShields = 0
        ),
        StreakMilestoneSpec(
            requiredDays = 7,
            title = "첫 주 리듬 완성",
            badgeEmoji = "✨",
            rewardExp = 100L,
            rewardPoints = 150L,
            bonusShields = 1
        ),
        StreakMilestoneSpec(
            requiredDays = 14,
            title = "습관 정착기",
            badgeEmoji = "💠",
            rewardExp = 180L,
            rewardPoints = 300L,
            bonusShields = 1
        ),
        StreakMilestoneSpec(
            requiredDays = 30,
            title = "한 달 마스터",
            badgeEmoji = "👑",
            rewardExp = 350L,
            rewardPoints = 600L,
            bonusShields = 1
        ),
        StreakMilestoneSpec(
            requiredDays = 60,
            title = "두 달의 기적",
            badgeEmoji = "🌟",
            rewardExp = 500L,
            rewardPoints = 900L,
            bonusShields = 1
        ),
        StreakMilestoneSpec(
            requiredDays = 100,
            title = "백일 레전드",
            badgeEmoji = "🏆",
            rewardExp = 800L,
            rewardPoints = 1500L,
            bonusShields = 1
        )
    )

    fun flameStageFor(currentStreak: Int): StreakFlameStage = when {
        currentStreak >= StreakFlameStage.CROWN.minDays -> StreakFlameStage.CROWN
        currentStreak >= StreakFlameStage.BLUE.minDays -> StreakFlameStage.BLUE
        currentStreak >= StreakFlameStage.GOLDEN.minDays -> StreakFlameStage.GOLDEN
        currentStreak >= StreakFlameStage.WARM.minDays -> StreakFlameStage.WARM
        currentStreak >= StreakFlameStage.SPARK.minDays -> StreakFlameStage.SPARK
        else -> StreakFlameStage.NONE
    }

    fun dailyStampBonusFor(streakDay: Int, tier: DailyHealthTier): DailyStreakBonusSpec {
        if (streakDay <= 0 || !CalendarStreakPolicy.isPositiveStamp(tier)) {
            return DailyStreakBonusSpec(exp = 0L, points = 0L)
        }
        val tierExp = if (tier == DailyHealthTier.GOLD) 15L else 10L
        val streakPoints = when {
            streakDay >= 30 -> 35L
            streakDay >= 14 -> 30L
            streakDay >= 7 -> 20L
            streakDay >= 3 -> 15L
            else -> 10L
        }
        return DailyStreakBonusSpec(exp = tierExp, points = streakPoints)
    }

    fun nextMilestoneSpecAfter(currentStreak: Int): StreakMilestoneSpec? =
        MILESTONES.firstOrNull { it.requiredDays > currentStreak }
}

internal data class StreakRewardPayoutPlan(
    val dailyBonus: DailyStreakBonusSpec,
    val unlockedMilestones: List<StreakMilestoneSpec>,
    val totalExp: Long,
    val totalPoints: Long,
    val shieldsGained: Int,
    val overflowShieldBonusPoints: Long
)

internal data class CalendarStreakSummary(
    val currentStreak: Int,
    val bestStreak: Int,
    val nextMilestone: Int,
    val daysToNextMilestone: Int,
    val activeShieldProtectedDates: Set<LocalDate>,
    val autoShieldCandidateDate: LocalDate?,
    val autoProtectionSource: StreakProtectionSource?,
    val isTodayProjectedPositive: Boolean
)

/**
 * 아침 첫 스탬프가 부정 등급(슬픔/화남/아픔)으로 기존 연속 스트릭을 끊게 될 때
 * 사용자에게 보호권 또는 포인트 사용 여부를 묻기 위한 UI 상태 모델.
 */
internal data class StreakBreakPromptState(
    val date: LocalDate,
    val tier: DailyHealthTier,
    val priorStreak: Int,
    val availableShields: Int,
    val availablePoints: Long,
    val pointCost: Long = CalendarStreakPolicy.SHIELD_COST_POINTS,
    val isTestPreview: Boolean = false
) {
    val preferredSource: StreakProtectionSource?
        get() = when {
            availableShields > 0 -> StreakProtectionSource.SHIELD
            availablePoints >= pointCost -> StreakProtectionSource.POINTS
            else -> null
        }

    val canProtect: Boolean get() = preferredSource != null
}

/**
 * 캘린더 날짜 셀에 연속 스트릭 연결 띠와 불꽃(🔥) 배지를 그리기 위한 순수 시각 메타데이터.
 */
internal data class CalendarDayStreakVisual(
    val date: LocalDate,
    val runLength: Int,
    val dayIndexInRun: Int,
    val isCurrentActiveRun: Boolean,
    val isShieldBridge: Boolean,
    val hasRibbon: Boolean,
    val connectsLeft: Boolean,
    val connectsRight: Boolean,
    val showFlameBadge: Boolean,
    val isMilestoneDay: Boolean,
    val flameStage: StreakFlameStage
)

/**
 * 월간 건강 스탬프 카운터(해맑음 + 웃음) 및 연속 건강 스트릭·보호권 계산 정책 (순수 도메인 로직)
 */
internal object CalendarStreakPolicy {
    const val MAX_STREAK_SHIELDS = 2
    const val SHIELD_COST_POINTS = 150L
    const val OVERFLOW_SHIELD_BONUS_POINTS = 100L
    val STREAK_MILESTONES: List<Int>
        get() = StreakRewardConfig.MILESTONES.map { it.requiredDays }

    fun isPositiveStamp(tier: DailyHealthTier?): Boolean =
        tier == DailyHealthTier.GOLD || tier == DailyHealthTier.SILVER

    /**
     * 현재 연속 스트릭에 도달했지만 아직 수령하지 않은 마일스톤 목록을 오름차순으로 반환합니다.
     * (일부러 스트릭을 끊고 낮은 마일스톤을 반복 수령하는 어뷰징을 막기 위해 최초 달성 1회만 지급)
     */
    fun findNewlyUnlockedMilestones(
        currentStreak: Int,
        claimedMilestones: Set<Int>
    ): List<StreakMilestoneSpec> {
        if (currentStreak <= 0) return emptyList()
        return StreakRewardConfig.MILESTONES.filter { spec ->
            spec.requiredDays <= currentStreak && spec.requiredDays !in claimedMilestones
        }
    }

    /**
     * 아침 스탬프 확정 시 지급할 데일리 연속 보너스 + 신규 마일스톤 보상 + 보호권 초과 환산 포인트를 계산합니다.
     */
    fun computeStampStreakPayout(
        resultingStreak: Int,
        tier: DailyHealthTier,
        currentShields: Int,
        claimedMilestones: Set<Int>,
        maxShields: Int = MAX_STREAK_SHIELDS
    ): StreakRewardPayoutPlan {
        val dailyBonus = StreakRewardConfig.dailyStampBonusFor(resultingStreak, tier)
        val unlocked = findNewlyUnlockedMilestones(resultingStreak, claimedMilestones)

        val milestoneExp = unlocked.sumOf { it.rewardExp }
        val milestonePoints = unlocked.sumOf { it.rewardPoints }
        val rawBonusShields = unlocked.sumOf { it.bonusShields }

        val effectiveMax = maxShields.coerceAtLeast(MAX_STREAK_SHIELDS)
        val safeShields = currentShields.coerceIn(0, effectiveMax)
        val shieldRoom = (effectiveMax - safeShields).coerceAtLeast(0)
        val shieldsGained = rawBonusShields.coerceAtMost(shieldRoom)
        val overflowShields = (rawBonusShields - shieldsGained).coerceAtLeast(0)
        val overflowBonusPoints = overflowShields * OVERFLOW_SHIELD_BONUS_POINTS

        return StreakRewardPayoutPlan(
            dailyBonus = dailyBonus,
            unlockedMilestones = unlocked,
            totalExp = dailyBonus.exp + milestoneExp,
            totalPoints = dailyBonus.points + milestonePoints + overflowBonusPoints,
            shieldsGained = shieldsGained,
            overflowShieldBonusPoints = overflowBonusPoints
        )
    }

    fun evaluateMonthlyCounter(
        yearMonth: YearMonth,
        goldCount: Int,
        silverCount: Int,
        claimedTiers: Set<MonthlyChestTier>
    ): MonthlyCounterState {
        val safeGold = goldCount.coerceAtLeast(0)
        val safeSilver = silverCount.coerceAtLeast(0)
        val happy = safeGold + safeSilver
        val chests = MonthlyChestTier.entries.map { tier ->
            val unlocked = happy >= tier.requiredHappyStamps
            val status = when {
                tier in claimedTiers -> ChestClaimStatus.CLAIMED
                unlocked -> ChestClaimStatus.UNLOCKED_CLAIMABLE
                else -> ChestClaimStatus.LOCKED
            }
            MonthlyChestItemState(
                tier = tier,
                status = status,
                remainingToUnlock = (tier.requiredHappyStamps - happy).coerceAtLeast(0),
                progressFraction = (happy.toFloat() / tier.requiredHappyStamps.toFloat()).coerceIn(0f, 1f)
            )
        }
        return MonthlyCounterState(
            yearMonth = yearMonth,
            happyCount = happy,
            goldCount = safeGold,
            silverCount = safeSilver,
            chests = chests
        )
    }

    /**
     * 해맑음(GOLD)·웃음(SILVER) 스탬프의 연속 스트릭과 자동 보호(보호권 우선 -> 없으면 포인트 자동 차감) 상태를 계산합니다.
     *
     * - 오늘(또는 아직 기상 미확정인 어제)이 `IN_PROGRESS`인 동안은 스트릭을 끊지 않고 직전 확정일부터 계산합니다.
     * - 이미 보호된 날짜(`protectedDates`)는 연속 기록을 끊지 않고 연결합니다(양성 일수 +1은 부여하지 않음).
     * - 직전 확정일이 양성 스탬프가 아니지만 그 전날까지 이어지던 스트릭이 1일 이상 존재하고
     *   (1) 보유 보호권이 있거나 (2) 보호권이 없더라도 보유 포인트가 [SHIELD_COST_POINTS] 이상이면
     *   해당 날짜를 `autoShieldCandidateDate`와 `autoProtectionSource`로 반환해 자동 방어할 수 있도록 합니다.
     */
    fun evaluateStreak(
        dayTiers: Map<LocalDate, DailyHealthTier>,
        today: LocalDate,
        protectedDates: Set<LocalDate>,
        availableShields: Int,
        availablePoints: Long = 0L,
        persistedBestStreak: Int = 0,
        todayProjectedTier: DailyHealthTier? = null
    ): CalendarStreakSummary {
        val todayTier = dayTiers[today]
        val yesterday = today.minusDays(1)
        val yesterdayTier = dayTiers[yesterday]

        val anchorDate = when {
            isPositiveStamp(todayTier) -> today
            yesterdayTier == DailyHealthTier.IN_PROGRESS -> today.minusDays(2)
            else -> yesterday
        }

        val canAutoProtect = availableShields > 0 || availablePoints >= SHIELD_COST_POINTS
        var autoShieldCandidate: LocalDate? = null
        var autoProtectionSource: StreakProtectionSource? = null
        val anchorTier = dayTiers[anchorDate]
        if (!isPositiveStamp(anchorTier) &&
            anchorDate !in protectedDates &&
            canAutoProtect &&
            anchorTier != DailyHealthTier.IN_PROGRESS
        ) {
            // 직전 날까지 실제 이어지던 건강 스트릭이 있을 때만 자동 방어 발동
            val priorStreak = walkBackwardStreak(
                startDate = anchorDate.minusDays(1),
                dayTiers = dayTiers,
                protectedDates = protectedDates
            ).first
            if (priorStreak >= 1) {
                autoShieldCandidate = anchorDate
                autoProtectionSource = if (availableShields > 0) {
                    StreakProtectionSource.SHIELD
                } else {
                    StreakProtectionSource.POINTS
                }
            }
        }

        val (currentStreak, usedProtectedInCurrent) = walkBackwardStreak(
            startDate = anchorDate,
            dayTiers = dayTiers,
            protectedDates = protectedDates
        )

        val historicalBest = computeHistoricalBestStreak(dayTiers, protectedDates)
        val bestStreak = maxOf(persistedBestStreak, historicalBest, currentStreak)
        val nextMilestone = STREAK_MILESTONES.firstOrNull { it > currentStreak }
            ?: (((currentStreak / 30) + 1) * 30)
        val daysToNext = (nextMilestone - currentStreak).coerceAtLeast(0)

        return CalendarStreakSummary(
            currentStreak = currentStreak,
            bestStreak = bestStreak,
            nextMilestone = nextMilestone,
            daysToNextMilestone = daysToNext,
            activeShieldProtectedDates = usedProtectedInCurrent,
            autoShieldCandidateDate = autoShieldCandidate,
            autoProtectionSource = autoProtectionSource,
            isTodayProjectedPositive = isPositiveStamp(todayTier) || isPositiveStamp(todayProjectedTier)
        )
    }

    /**
     * [date] 직전 날까지 실제로 이어져 오던 연속 스트릭 일수를 계산합니다.
     * 아침 첫 스탬프가 부정 등급(슬픔/화남/아픔)일 때 스트릭이 끊기는 상황인지 판별하는 데 사용됩니다.
     */
    fun evaluatePriorStreakBefore(
        date: LocalDate,
        dayTiers: Map<LocalDate, DailyHealthTier>,
        protectedDates: Set<LocalDate>
    ): Int = walkBackwardStreak(
        startDate = date.minusDays(1),
        dayTiers = dayTiers,
        protectedDates = protectedDates
    ).first

    /**
     * 아침에 처음 도장을 찍는 순간 스트릭이 끊기는지 판별하여,
     * 사용자에게 보호권 사용(또는 포인트 사용) 여부를 물을 팝업 상태를 반환합니다.
     * - 양성 스탬프(GOLD/SILVER), 이미 보호된 날짜, 또는 기존 스트릭이 0일이면 `null`을 반환합니다.
     */
    fun evaluateStreakBreakPrompt(
        date: LocalDate,
        tier: DailyHealthTier,
        dayTiers: Map<LocalDate, DailyHealthTier>,
        protectedDates: Set<LocalDate>,
        availableShields: Int,
        availablePoints: Long,
        isTestPreview: Boolean = false
    ): StreakBreakPromptState? {
        if (isPositiveStamp(tier) ||
            tier == DailyHealthTier.NO_DATA ||
            tier == DailyHealthTier.IN_PROGRESS ||
            date in protectedDates
        ) {
            return null
        }
        val priorStreak = evaluatePriorStreakBefore(
            date = date,
            dayTiers = dayTiers,
            protectedDates = protectedDates
        )
        if (priorStreak < 1) return null
        return StreakBreakPromptState(
            date = date,
            tier = tier,
            priorStreak = priorStreak,
            availableShields = availableShields.coerceAtLeast(0),
            availablePoints = availablePoints.coerceAtLeast(0L),
            pointCost = SHIELD_COST_POINTS,
            isTestPreview = isTestPreview
        )
    }

    private fun walkBackwardStreak(
        startDate: LocalDate,
        dayTiers: Map<LocalDate, DailyHealthTier>,
        protectedDates: Set<LocalDate>
    ): Pair<Int, Set<LocalDate>> {
        var streak = 0
        val usedProtected = mutableSetOf<LocalDate>()
        var cursor = startDate
        var steps = 0
        // 안전 상한 365일
        while (steps < 365) {
            val tier = dayTiers[cursor]
            when {
                isPositiveStamp(tier) -> {
                    streak++
                    cursor = cursor.minusDays(1)
                }
                cursor in protectedDates -> {
                    usedProtected += cursor
                    cursor = cursor.minusDays(1)
                }
                else -> break
            }
            steps++
        }
        // 보호권만 있고 앞에 양성 기록이 하나도 없는 경우는 유효 스트릭 0으로 정리
        return if (streak > 0) streak to usedProtected else 0 to emptySet()
    }

    private fun computeHistoricalBestStreak(
        dayTiers: Map<LocalDate, DailyHealthTier>,
        protectedDates: Set<LocalDate>
    ): Int {
        val allDates = (dayTiers.keys + protectedDates)
        if (allDates.isEmpty()) return 0
        val minDate = allDates.minOrNull() ?: return 0
        val maxDate = allDates.maxOrNull() ?: return 0
        var best = 0
        var running = 0
        var cursor = minDate
        while (!cursor.isAfter(maxDate)) {
            val tier = dayTiers[cursor]
            when {
                isPositiveStamp(tier) -> {
                    running++
                    if (running > best) best = running
                }
                cursor in protectedDates -> {
                    // 보호권으로 이어진 날은 기존 running을 유지 (양성 1일 이상 진행 중일 때만 의미 있음)
                }
                tier == DailyHealthTier.IN_PROGRESS -> {
                    // 집계 진행 중인 날은 과거 최고 기록을 끊지 않고 건너뜀
                }
                else -> {
                    running = 0
                }
            }
            cursor = cursor.plusDays(1)
        }
        return best
    }

    /**
     * 특정 월([viewMonth])의 각 날짜에 표시할 연속 스트릭 연결 띠 및 불꽃(🔥) 배지 정보를 계산합니다.
     *
     * - 현재 진행 중인 스트릭 구간은 선명하게 강조(`isCurrentActiveRun = true`)되며, 1일차에도 불꽃을 표시합니다.
     * - 과거에 달성했던 2일 이상 연속 구간도 은은한 연결 띠(`isCurrentActiveRun = false`)와 끝점/마일스톤 불꽃으로 표시합니다.
     * - 일요일/토요일 또는 월 경계에서는 연결 띠를 끊고 둥근 끝 캡으로 마감해 7열 달력 행에서 깔끔하게 보이도록 합니다.
     */
    fun computeCalendarStreakVisuals(
        viewMonth: YearMonth,
        dayTiers: Map<LocalDate, DailyHealthTier>,
        today: LocalDate,
        protectedDates: Set<LocalDate>
    ): Map<LocalDate, CalendarDayStreakVisual> {
        val monthStart = viewMonth.atDay(1)
        val monthEnd = viewMonth.atEndOfMonth()

        // 현재 진행 중인 스트릭의 기준일과 포함 날짜 집합 계산
        val todayTier = dayTiers[today]
        val yesterday = today.minusDays(1)
        val yesterdayTier = dayTiers[yesterday]
        val anchorDate = when {
            isPositiveStamp(todayTier) -> today
            yesterdayTier == DailyHealthTier.IN_PROGRESS -> today.minusDays(2)
            else -> yesterday
        }
        val activeRunDates = mutableSetOf<LocalDate>()
        val (activePositiveCount, _) = walkBackwardStreak(
            startDate = anchorDate,
            dayTiers = dayTiers,
            protectedDates = protectedDates
        )
        if (activePositiveCount > 0) {
            var cur = anchorDate
            var steps = 0
            while (steps < 365) {
                val t = dayTiers[cur]
                if (isPositiveStamp(t) || cur in protectedDates) {
                    activeRunDates += cur
                    cur = cur.minusDays(1)
                } else {
                    break
                }
                steps++
            }
        }

        // 월 경계를 넘어가는 연속 스트릭의 정확한 일차 계산을 위해 전후 여유 구간까지 스캔
        val allKnownDates = dayTiers.keys + protectedDates
        val earliestKnown = allKnownDates.minOrNull()
        val scanStart = listOfNotNull(earliestKnown, monthStart.minusDays(120)).maxOrNull()
            ?.let { if (it.isBefore(monthStart)) it else monthStart }
            ?: monthStart
        val scanEnd = maxOf(monthEnd.plusDays(14), today)

        val milestoneSet = STREAK_MILESTONES.toSet()
        val result = mutableMapOf<LocalDate, CalendarDayStreakVisual>()

        data class RunEntry(val date: LocalDate, val positiveIndex: Int, val isShieldBridge: Boolean)

        val currentRunEntries = mutableListOf<RunEntry>()
        var runningPositive = 0

        fun flushRun() {
            if (currentRunEntries.isEmpty() || runningPositive <= 0) {
                currentRunEntries.clear()
                runningPositive = 0
                return
            }
            // 앞쪽에 붙은 의미 없는 보호 날짜 제거
            while (currentRunEntries.isNotEmpty() && currentRunEntries.first().isShieldBridge) {
                currentRunEntries.removeAt(0)
            }
            if (currentRunEntries.isEmpty()) {
                runningPositive = 0
                return
            }

            val isCurrentActive = currentRunEntries.any { it.date in activeRunDates }
            val runTotalPositive = runningPositive
            // 과거 단발(1일) 달성일은 표시하지 않음; 현재 진행 중인 1일차만 새 불꽃으로 표시
            if (!isCurrentActive && runTotalPositive < 2) {
                currentRunEntries.clear()
                runningPositive = 0
                return
            }

            val runDateSet = currentRunEntries.mapTo(HashSet()) { it.date }
            val lastPositiveDate = currentRunEntries.lastOrNull { !it.isShieldBridge }?.date
            val stage = StreakRewardConfig.flameStageFor(runTotalPositive)
            val hasRibbon = currentRunEntries.size >= 2

            for (entry in currentRunEntries) {
                if (entry.date.isBefore(monthStart) || entry.date.isAfter(monthEnd)) continue
                val d = entry.date
                val prevSameRow = d.dayOfWeek != java.time.DayOfWeek.SUNDAY &&
                    d.dayOfMonth > 1 &&
                    d.minusDays(1) in runDateSet
                val nextSameRow = d.dayOfWeek != java.time.DayOfWeek.SATURDAY &&
                    d.dayOfMonth < viewMonth.lengthOfMonth() &&
                    d.plusDays(1) in runDateSet

                val isMilestone = !entry.isShieldBridge && entry.positiveIndex in milestoneSet
                val isRunTip = !entry.isShieldBridge && d == lastPositiveDate
                // 한 연속 구간당 마지막(또는 현재 최신) 달성일에만 불꽃 배지를 표시해 달력이 깔끔하게 읽히도록 함
                val showFlame = isRunTip

                result[d] = CalendarDayStreakVisual(
                    date = d,
                    runLength = runTotalPositive,
                    dayIndexInRun = entry.positiveIndex,
                    isCurrentActiveRun = isCurrentActive,
                    isShieldBridge = entry.isShieldBridge,
                    hasRibbon = hasRibbon,
                    connectsLeft = hasRibbon && prevSameRow,
                    connectsRight = hasRibbon && nextSameRow,
                    showFlameBadge = showFlame,
                    isMilestoneDay = isMilestone,
                    flameStage = stage
                )
            }

            currentRunEntries.clear()
            runningPositive = 0
        }

        var cursor = scanStart
        while (!cursor.isAfter(scanEnd)) {
            val tier = dayTiers[cursor]
            when {
                isPositiveStamp(tier) -> {
                    runningPositive++
                    currentRunEntries += RunEntry(
                        date = cursor,
                        positiveIndex = runningPositive,
                        isShieldBridge = false
                    )
                }
                cursor in protectedDates && runningPositive > 0 -> {
                    currentRunEntries += RunEntry(
                        date = cursor,
                        positiveIndex = 0,
                        isShieldBridge = true
                    )
                }
                tier == DailyHealthTier.IN_PROGRESS && cursor == today -> {
                    // 오늘은 진행 중이므로 기존 연속 구간을 끊지 않고 마감만 보류
                }
                else -> {
                    flushRun()
                }
            }
            cursor = cursor.plusDays(1)
        }
        flushRun()

        return result
    }
}
