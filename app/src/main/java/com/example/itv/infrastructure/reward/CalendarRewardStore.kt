package com.example.itv.infrastructure.reward

import android.content.Context
import android.content.SharedPreferences
import com.example.itv.domain.records.DailyHealthAssessment
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.reward.CalendarStreakPolicy
import com.example.itv.domain.reward.CalendarStreakSummary
import com.example.itv.domain.reward.MonthlyChestTier
import com.example.itv.domain.reward.RewardGrantResult
import com.example.itv.domain.reward.StampStreakGrantResult
import com.example.itv.domain.reward.StreakBreakPromptState
import com.example.itv.domain.reward.StreakProtectionSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

internal data class CalendarRewardSnapshot(
    val streakShieldCount: Int = 1,
    val bestStreak: Int = 0,
    val protectedDates: Set<LocalDate> = emptySet(),
    val claimedChestKeys: Set<String> = emptySet(),
    val claimedStreakMilestones: Set<Int> = emptySet(),
    val rewardedStampDates: Set<LocalDate> = emptySet(),
    val recentDayTiers: Map<LocalDate, DailyHealthTier> = emptyMap(),
    val lastAutoProtectedDate: LocalDate? = null,
    val lastAutoProtectionSource: StreakProtectionSource? = null
) {
    fun claimedTiersFor(yearMonth: YearMonth): Set<MonthlyChestTier> {
        val prefix = "$yearMonth:"
        return MonthlyChestTier.entries.filterTo(mutableSetOf()) { tier ->
            (prefix + tier.name) in claimedChestKeys
        }
    }
}

internal data class MonthlyChestClaimResult(
    val tier: MonthlyChestTier,
    val rewardResult: RewardGrantResult,
    val shieldsGained: Int,
    val overflowShieldBonusPoints: Long
)

/**
 * 캘린더 월간 보물상자 수령 상태, 건강 스탬프 스트릭, 자동 스트릭 보호(보호권 -> 부족 시 포인트 자동 사용) 및
 * 아침 스탬프 확정 시 연속 스트릭 보상 자동 지급 상태를 저장합니다.
 */
internal object CalendarRewardStore {
    internal const val PREF_NAME = "itv_calendar_reward_store_v1"
    private const val KEY_INITIALIZED = "key_initialized"
    private const val KEY_STREAK_SHIELDS = "key_streak_shields"
    private const val KEY_BEST_STREAK = "key_best_streak"
    private const val KEY_PROTECTED_DATES = "key_protected_dates"
    private const val KEY_CLAIMED_CHESTS = "key_claimed_chests"
    private const val KEY_CLAIMED_STREAK_MILESTONES = "key_claimed_streak_milestones"
    private const val KEY_REWARDED_STAMP_DATES = "key_rewarded_stamp_dates"
    private const val KEY_RECENT_DAY_TIERS = "key_recent_day_tiers"
    private const val KEY_LAST_AUTO_SHIELD_DATE = "key_last_auto_shield_date"
    private const val KEY_LAST_AUTO_PROTECTION_SOURCE = "key_last_auto_protection_source"
    private const val DEFAULT_STARTER_SHIELDS = 1
    private const val RECENT_TIER_RETENTION_DAYS = 95L

    private val _state = MutableStateFlow<CalendarRewardSnapshot?>(null)
    val state: StateFlow<CalendarRewardSnapshot?> = _state.asStateFlow()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun getSnapshot(context: Context): CalendarRewardSnapshot {
        val p = prefs(context)
        if (!p.getBoolean(KEY_INITIALIZED, false)) {
            p.edit()
                .putBoolean(KEY_INITIALIZED, true)
                .putInt(KEY_STREAK_SHIELDS, DEFAULT_STARTER_SHIELDS)
                .apply()
        }
        val snapshot = readSnapshot(p)
        if (_state.value != snapshot) {
            _state.value = snapshot
        }
        return snapshot
    }

    /**
     * 캘린더 월간 평가 결과를 동기화하여:
     * 1. 월 경계에서도 스트릭이 끊기지 않도록 확정된 일별 스탬프 등급을 캐시합니다.
     * 2. 최고 연속 스트릭 및 스트릭 해금 테두리를 갱신합니다.
     * (보호권/포인트 사용 여부는 아침 첫 스탬프 확정 시 사용자 확인 팝업을 통해 결정합니다.)
     */
    @Synchronized
    fun syncWithAssessments(
        context: Context,
        assessments: Map<LocalDate, DailyHealthAssessment>,
        today: LocalDate
    ): Pair<CalendarRewardSnapshot, CalendarStreakSummary> {
        val p = prefs(context)
        var snapshot = getSnapshot(context)

        val mergedTiers = snapshot.recentDayTiers.toMutableMap()
        val cutoff = today.minusDays(RECENT_TIER_RETENTION_DAYS)
        mergedTiers.keys.removeAll { it.isBefore(cutoff) }

        var tiersChanged = false
        for ((date, assessment) in assessments) {
            if (date.isBefore(cutoff)) continue
            if (assessment.tier != DailyHealthTier.NO_DATA && assessment.tier != DailyHealthTier.IN_PROGRESS) {
                if (mergedTiers[date] != assessment.tier) {
                    mergedTiers[date] = assessment.tier
                    tiersChanged = true
                }
            }
        }

        val todayAssessment = assessments[today]
        val todayProjectedTier = todayAssessment?.projectedTier
        val evalMap = mergedTiers.toMutableMap()
        assessments.forEach { (date, assessment) ->
            if (assessment.tier == DailyHealthTier.IN_PROGRESS) {
                evalMap[date] = DailyHealthTier.IN_PROGRESS
            }
        }

        val availablePoints = UserRewardStore.getReward(context).currentPoints

        val summary = CalendarStreakPolicy.evaluateStreak(
            dayTiers = evalMap,
            today = today,
            protectedDates = snapshot.protectedDates,
            availableShields = snapshot.streakShieldCount,
            availablePoints = availablePoints,
            persistedBestStreak = snapshot.bestStreak,
            todayProjectedTier = todayProjectedTier
        )

        val nextBest = maxOf(snapshot.bestStreak, summary.bestStreak)
        if (tiersChanged || nextBest != snapshot.bestStreak) {
            val editor = p.edit()
            if (tiersChanged) {
                editor.putStringSet(
                    KEY_RECENT_DAY_TIERS,
                    mergedTiers.entries.map { "${it.key}=${it.value.name}" }.toSet()
                )
            }
            if (nextBest != snapshot.bestStreak) {
                editor.putInt(KEY_BEST_STREAK, nextBest)
            }
            editor.apply()

            snapshot = snapshot.copy(
                bestStreak = nextBest,
                recentDayTiers = mergedTiers
            )
            _state.value = snapshot
        }

        StampInkStyleStore.syncWithStreak(
            context = context,
            currentStreak = summary.currentStreak,
            bestStreak = nextBest
        )

        return snapshot to summary
    }

    /**
     * [date] 직전 날까지 이어져 오던 기존 연속 스트릭 일수를 계산합니다.
     * 아침 도장 리추얼 상단의 스트릭 불꽃 초기 일수 표시에 사용됩니다.
     */
    @Synchronized
    fun evaluatePriorStreakForDate(
        context: Context,
        date: LocalDate,
        extraAssessments: Map<LocalDate, DailyHealthAssessment> = emptyMap()
    ): Int {
        val snapshot = getSnapshot(context)
        val mergedTiers = snapshot.recentDayTiers.toMutableMap()
        extraAssessments.forEach { (d, assessment) ->
            if (assessment.tier != DailyHealthTier.NO_DATA && assessment.tier != DailyHealthTier.IN_PROGRESS) {
                mergedTiers[d] = assessment.tier
            }
        }
        return CalendarStreakPolicy.evaluatePriorStreakBefore(
            date = date,
            dayTiers = mergedTiers,
            protectedDates = snapshot.protectedDates
        )
    }

    /**
     * 아침 첫 도장을 찍을 때 해당 날짜의 부정 스탬프로 기존 스트릭이 끊기는지 확인합니다.
     * 끊기는 상황이라면 사용자에게 보호권/포인트 사용 여부를 물을 [StreakBreakPromptState]를 반환합니다.
     */
    @Synchronized
    fun evaluateStreakBreakForStamp(
        context: Context,
        date: LocalDate,
        tier: DailyHealthTier,
        extraAssessments: Map<LocalDate, DailyHealthAssessment> = emptyMap()
    ): StreakBreakPromptState? {
        val snapshot = getSnapshot(context)
        val mergedTiers = snapshot.recentDayTiers.toMutableMap()
        extraAssessments.forEach { (d, assessment) ->
            if (assessment.tier != DailyHealthTier.NO_DATA && assessment.tier != DailyHealthTier.IN_PROGRESS) {
                mergedTiers[d] = assessment.tier
            }
        }
        mergedTiers[date] = tier
        val availablePoints = UserRewardStore.getReward(context).currentPoints
        return CalendarStreakPolicy.evaluateStreakBreakPrompt(
            date = date,
            tier = tier,
            dayTiers = mergedTiers,
            protectedDates = snapshot.protectedDates,
            availableShields = snapshot.streakShieldCount,
            availablePoints = availablePoints,
            isTestPreview = false
        )
    }

    /**
     * 사용자가 스트릭 보호 확인 팝업에서 '사용하기'를 선택했을 때,
     * 보유 보호권을 우선 1장 차감하고 보호권이 없다면 포인트([CalendarStreakPolicy.SHIELD_COST_POINTS])를 차감해
     * 해당 날짜([date])를 보호 처리합니다.
     */
    @Synchronized
    fun applyManualStreakProtection(
        context: Context,
        date: LocalDate
    ): StreakProtectionSource? {
        val p = prefs(context)
        val snapshot = getSnapshot(context)
        if (date in snapshot.protectedDates) {
            return snapshot.lastAutoProtectionSource ?: StreakProtectionSource.SHIELD
        }

        var nextShields = snapshot.streakShieldCount
        val appliedSource: StreakProtectionSource? = when {
            nextShields > 0 -> {
                nextShields = (nextShields - 1).coerceAtLeast(0)
                StreakProtectionSource.SHIELD
            }
            UserRewardStore.spendPoints(context, CalendarStreakPolicy.SHIELD_COST_POINTS) -> {
                StreakProtectionSource.POINTS
            }
            else -> null
        }

        if (appliedSource == null) return null

        val nextProtected = snapshot.protectedDates + date
        p.edit()
            .putInt(KEY_STREAK_SHIELDS, nextShields)
            .putStringSet(KEY_PROTECTED_DATES, nextProtected.map { it.toString() }.toSet())
            .putString(KEY_LAST_AUTO_SHIELD_DATE, date.toString())
            .putString(KEY_LAST_AUTO_PROTECTION_SOURCE, appliedSource.name)
            .apply()

        _state.value = snapshot.copy(
            streakShieldCount = nextShields,
            protectedDates = nextProtected,
            lastAutoProtectedDate = date,
            lastAutoProtectionSource = appliedSource
        )
        com.example.itv.infrastructure.widget.ItvWidgetUpdater.refreshInBackgroundThrottled(
            context = context,
            minIntervalMs = 3_000L,
            force = true
        )
        return appliedSource
    }

    enum class DogChewPurchaseResult {
        PURCHASED,
        ALREADY_AT_MAX,
        INSUFFICIENT_POINTS
    }

    /**
     * 앱 꾸미기 상점에서 150P로 개껌(스트릭 보호권)을 미리 구매해 보관합니다.
     * 현재 유저 레벨의 최대 보유 한도([LevelRewardPolicy.maxDogChewsForLevel])를 초과할 수 없습니다.
     */
    @Synchronized
    fun purchaseDogChew(context: Context): DogChewPurchaseResult {
        val snapshot = getSnapshot(context)
        val userLevel = UserRewardStore.getReward(context).currentLevel
        val maxChews = com.example.itv.domain.reward.LevelRewardPolicy.maxDogChewsForLevel(userLevel)
        if (snapshot.streakShieldCount >= maxChews) {
            return DogChewPurchaseResult.ALREADY_AT_MAX
        }
        if (!UserRewardStore.spendPoints(context, CalendarStreakPolicy.SHIELD_COST_POINTS)) {
            return DogChewPurchaseResult.INSUFFICIENT_POINTS
        }
        val nextShields = (snapshot.streakShieldCount + 1).coerceAtMost(maxChews)
        prefs(context).edit()
            .putInt(KEY_STREAK_SHIELDS, nextShields)
            .apply()
        _state.value = snapshot.copy(streakShieldCount = nextShields)
        return DogChewPurchaseResult.PURCHASED
    }

    @Synchronized
    fun claimMonthlyChest(
        context: Context,
        yearMonth: YearMonth,
        tier: MonthlyChestTier,
        happyCount: Int
    ): MonthlyChestClaimResult? {
        if (happyCount < tier.requiredHappyStamps) return null
        val p = prefs(context)
        val snapshot = getSnapshot(context)
        val claimKey = chestKey(yearMonth, tier)
        if (claimKey in snapshot.claimedChestKeys) return null

        val userLevel = UserRewardStore.getReward(context).currentLevel
        val maxChews = com.example.itv.domain.reward.LevelRewardPolicy.maxDogChewsForLevel(userLevel)
        val currentShields = snapshot.streakShieldCount
        val roomForShields = (maxChews - currentShields).coerceAtLeast(0)
        val shieldsGained = tier.bonusShields.coerceAtMost(roomForShields)
        val overflowShields = (tier.bonusShields - shieldsGained).coerceAtLeast(0)
        val overflowBonusPoints = overflowShields * CalendarStreakPolicy.OVERFLOW_SHIELD_BONUS_POINTS

        val totalPointsToGrant = tier.rewardPoints + overflowBonusPoints
        val rewardResult = UserRewardStore.grantBonusReward(
            context = context,
            expGain = tier.rewardExp,
            pointGain = totalPointsToGrant
        )

        val nextClaimed = snapshot.claimedChestKeys + claimKey
        val nextMaxChews = com.example.itv.domain.reward.LevelRewardPolicy.maxDogChewsForLevel(rewardResult.newLevel)
        val nextShields = (currentShields + shieldsGained).coerceAtMost(maxOf(maxChews, nextMaxChews))

        p.edit()
            .putStringSet(KEY_CLAIMED_CHESTS, nextClaimed)
            .putInt(KEY_STREAK_SHIELDS, nextShields)
            .apply()

        _state.value = snapshot.copy(
            claimedChestKeys = nextClaimed,
            streakShieldCount = nextShields
        )

        return MonthlyChestClaimResult(
            tier = tier,
            rewardResult = rewardResult,
            shieldsGained = shieldsGained,
            overflowShieldBonusPoints = overflowBonusPoints
        )
    }

    /**
     * 아침 스탬프(해맑음/웃음)가 확정되어 찍힐 때 연속 스트릭 보상을 자동 지급합니다.
     * - 날짜별 1회 지급(`rewardedStampDates`) 및 마일스톤 최초 1회 지급(`claimedStreakMilestones`)으로
     *   재시청/뒤로가기/중복 호출 시에도 중복 지급이 절대 발생하지 않습니다.
     */
    @Synchronized
    fun grantMorningStampStreakRewards(
        context: Context,
        date: LocalDate,
        tier: DailyHealthTier,
        today: LocalDate = LocalDate.now(),
        actualPhoneSeconds: Long? = null,
        dailyGoalSeconds: Long? = null
    ): StampStreakGrantResult? {
        if (!CalendarStreakPolicy.isPositiveStamp(tier)) return null
        val p = prefs(context)
        val snapshot = getSnapshot(context)
        if (date in snapshot.rewardedStampDates) return null

        val effectiveToday = if (date.isAfter(today)) date else today
        val cutoff = effectiveToday.minusDays(RECENT_TIER_RETENTION_DAYS)
        val mergedTiers = snapshot.recentDayTiers.toMutableMap()
        mergedTiers.keys.removeAll { it.isBefore(cutoff) }
        mergedTiers[date] = tier

        val userReward = UserRewardStore.getReward(context)
        val availablePoints = userReward.currentPoints
        val maxChews = com.example.itv.domain.reward.LevelRewardPolicy.maxDogChewsForLevel(userReward.currentLevel)
        val summary = CalendarStreakPolicy.evaluateStreak(
            dayTiers = mergedTiers,
            today = effectiveToday,
            protectedDates = snapshot.protectedDates,
            availableShields = snapshot.streakShieldCount,
            availablePoints = availablePoints,
            persistedBestStreak = snapshot.bestStreak
        )
        // 방금 찍은 date가 어제(또는 오늘)인 정상 흐름에서는 summary.currentStreak을 사용하고,
        // 혹시 기준일 경계 차이가 있어도 양성 스탬프 1일 이상은 보장합니다.
        val resultingStreak = summary.currentStreak.coerceAtLeast(1)

        val payout = CalendarStreakPolicy.computeStampStreakPayout(
            resultingStreak = resultingStreak,
            tier = tier,
            currentShields = snapshot.streakShieldCount,
            claimedMilestones = snapshot.claimedStreakMilestones,
            maxShields = maxChews
        )

        // 개입 없이 건강하게 지킨 유저를 위한 아침 자율 조절 보너스 + 여유 휴식 비율 보너스(최대 +15%)
        val completedMissionsOnDate = UserRewardStore.getMissionCountForDate(context, date)
        val autonomous = com.example.itv.domain.reward.DailyRestRewardPolicy.computeAutonomousDaySettlement(
            tier = tier,
            completedMissionsOnDate = completedMissionsOnDate,
            actualPhoneSeconds = actualPhoneSeconds,
            dailyGoalSeconds = dailyGoalSeconds
        )

        val combinedExp = payout.totalExp + autonomous.totalExp
        val combinedPoints = payout.totalPoints + autonomous.totalPoints

        val rewardResult = UserRewardStore.grantBonusReward(
            context = context,
            expGain = combinedExp,
            pointGain = combinedPoints
        )

        val nextMaxChews = com.example.itv.domain.reward.LevelRewardPolicy.maxDogChewsForLevel(rewardResult.newLevel)
        val nextShields = (snapshot.streakShieldCount + payout.shieldsGained)
            .coerceIn(0, maxOf(maxChews, nextMaxChews))
        val nextBest = maxOf(snapshot.bestStreak, summary.bestStreak, resultingStreak)
        val nextClaimedMilestones = snapshot.claimedStreakMilestones +
            payout.unlockedMilestones.map { it.requiredDays }
        val nextRewardedDates = (snapshot.rewardedStampDates + date)
            .filterTo(mutableSetOf()) { !it.isBefore(cutoff) }

        p.edit()
            .putInt(KEY_STREAK_SHIELDS, nextShields)
            .putInt(KEY_BEST_STREAK, nextBest)
            .putStringSet(KEY_CLAIMED_STREAK_MILESTONES, nextClaimedMilestones.map { it.toString() }.toSet())
            .putStringSet(KEY_REWARDED_STAMP_DATES, nextRewardedDates.map { it.toString() }.toSet())
            .putStringSet(
                KEY_RECENT_DAY_TIERS,
                mergedTiers.entries.map { "${it.key}=${it.value.name}" }.toSet()
            )
            .apply()

        _state.value = snapshot.copy(
            streakShieldCount = nextShields,
            bestStreak = nextBest,
            claimedStreakMilestones = nextClaimedMilestones,
            rewardedStampDates = nextRewardedDates,
            recentDayTiers = mergedTiers
        )

        StampInkStyleStore.syncWithStreak(
            context = context,
            currentStreak = resultingStreak,
            bestStreak = nextBest
        )
        com.example.itv.infrastructure.widget.ItvWidgetUpdater.refreshInBackgroundThrottled(
            context = context,
            minIntervalMs = 3_000L,
            force = true
        )

        return StampStreakGrantResult(
            date = date,
            tier = tier,
            resultingStreak = resultingStreak,
            dailyBonusExp = payout.dailyBonus.exp,
            dailyBonusPoints = payout.dailyBonus.points,
            unlockedMilestones = payout.unlockedMilestones,
            totalExpGained = combinedExp,
            totalPointsGained = rewardResult.pointsGained,
            shieldsGained = payout.shieldsGained,
            overflowShieldBonusPoints = payout.overflowShieldBonusPoints,
            didLevelUp = rewardResult.didLevelUp,
            newLevel = rewardResult.newLevel,
            autonomousExpGained = autonomous.totalExp,
            autonomousPointsGained = autonomous.totalPoints,
            autonomousWalksGranted = autonomous.autonomousWalkSlots,
            spareRestBonusPercent = autonomous.spareRestBonusPercent,
            spareRestMinutes = autonomous.spareRestMinutes,
            creditedAutonomousRestSeconds = autonomous.creditedAutonomousRestSeconds
        )
    }

    /**
     * 긍정/부정 여부와 관계없이 확정된 아침 스탬프 등급을 최근 스탬프 캐시에 즉시 반영합니다.
     * 친구 프로필의 '오늘의 스탬프 얼굴' 동기화가 슬픔/화남/아픔 스탬프에도 즉시 반응하도록 보장합니다.
     */
    @Synchronized
    fun recordFinalizedStampTier(
        context: Context,
        date: LocalDate,
        tier: DailyHealthTier,
        today: LocalDate = LocalDate.now()
    ) {
        if (tier == DailyHealthTier.NO_DATA || tier == DailyHealthTier.IN_PROGRESS) return
        val p = prefs(context)
        val snapshot = getSnapshot(context)
        val effectiveToday = if (date.isAfter(today)) date else today
        val cutoff = effectiveToday.minusDays(RECENT_TIER_RETENTION_DAYS)
        val mergedTiers = snapshot.recentDayTiers.toMutableMap()
        mergedTiers.keys.removeAll { it.isBefore(cutoff) }
        if (mergedTiers[date] == tier) return
        mergedTiers[date] = tier

        p.edit()
            .putStringSet(
                KEY_RECENT_DAY_TIERS,
                mergedTiers.entries.map { "${it.key}=${it.value.name}" }.toSet()
            )
            .apply()

        _state.value = snapshot.copy(recentDayTiers = mergedTiers)
    }

    @Synchronized
    fun reset(context: Context) {
        prefs(context).edit().clear().apply()
        _state.value = null
    }

    /**
     * Restores streak shields, best streak, auto-protected dates, claimed monthly chests, and recent
     * day tiers from Cloud Firestore.
     * - [mergeWithLocal] = true (Guest -> Social linking): merges cloud & local without losing progress.
     * - [mergeWithLocal] = false (Fresh install / new device): replaces local state with cloud state.
     */
    @Synchronized
    fun restoreFromCloud(
        context: Context,
        remote: CalendarRewardSnapshot,
        mergeWithLocal: Boolean
    ) {
        val p = prefs(context)
        val local = if (mergeWithLocal) getSnapshot(context) else CalendarRewardSnapshot(streakShieldCount = 0)
        val userMaxChews = com.example.itv.domain.reward.LevelRewardPolicy.maxDogChewsForLevel(
            UserRewardStore.getReward(context).currentLevel
        )
        val merged = mergeSnapshots(
            local = local,
            remote = remote,
            mergeWithLocal = mergeWithLocal,
            maxShields = maxOf(userMaxChews, CalendarStreakPolicy.MAX_STREAK_SHIELDS)
        )

        val editor = p.edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putInt(KEY_STREAK_SHIELDS, merged.streakShieldCount)
            .putInt(KEY_BEST_STREAK, merged.bestStreak)
            .putStringSet(KEY_PROTECTED_DATES, merged.protectedDates.map { it.toString() }.toSet())
            .putStringSet(KEY_CLAIMED_CHESTS, merged.claimedChestKeys)
            .putStringSet(
                KEY_CLAIMED_STREAK_MILESTONES,
                merged.claimedStreakMilestones.map { it.toString() }.toSet()
            )
            .putStringSet(
                KEY_REWARDED_STAMP_DATES,
                merged.rewardedStampDates.map { it.toString() }.toSet()
            )
            .putStringSet(
                KEY_RECENT_DAY_TIERS,
                merged.recentDayTiers.entries.map { "${it.key}=${it.value.name}" }.toSet()
            )
        if (merged.lastAutoProtectedDate != null) {
            editor.putString(KEY_LAST_AUTO_SHIELD_DATE, merged.lastAutoProtectedDate.toString())
        } else {
            editor.remove(KEY_LAST_AUTO_SHIELD_DATE)
        }
        if (merged.lastAutoProtectionSource != null) {
            editor.putString(KEY_LAST_AUTO_PROTECTION_SOURCE, merged.lastAutoProtectionSource.name)
        } else {
            editor.remove(KEY_LAST_AUTO_PROTECTION_SOURCE)
        }
        editor.apply()
        _state.value = merged
    }

    internal fun mergeSnapshots(
        local: CalendarRewardSnapshot,
        remote: CalendarRewardSnapshot,
        mergeWithLocal: Boolean,
        maxShields: Int = CalendarStreakPolicy.MAX_STREAK_SHIELDS
    ): CalendarRewardSnapshot {
        if (!mergeWithLocal) {
            return remote.copy(
                streakShieldCount = remote.streakShieldCount.coerceIn(0, maxShields),
                bestStreak = remote.bestStreak.coerceAtLeast(0)
            )
        }
        val mergedProtected = local.protectedDates + remote.protectedDates
        val mergedClaimed = local.claimedChestKeys + remote.claimedChestKeys
        val mergedClaimedMilestones = local.claimedStreakMilestones + remote.claimedStreakMilestones
        val mergedRewardedDates = local.rewardedStampDates + remote.rewardedStampDates
        val mergedTiers = buildMap {
            putAll(remote.recentDayTiers)
            putAll(local.recentDayTiers)
        }
        val (latestDate, latestSource) = when {
            local.lastAutoProtectedDate == null -> remote.lastAutoProtectedDate to remote.lastAutoProtectionSource
            remote.lastAutoProtectedDate == null -> local.lastAutoProtectedDate to local.lastAutoProtectionSource
            remote.lastAutoProtectedDate.isAfter(local.lastAutoProtectedDate) ->
                remote.lastAutoProtectedDate to remote.lastAutoProtectionSource
            else -> local.lastAutoProtectedDate to local.lastAutoProtectionSource
        }
        return CalendarRewardSnapshot(
            streakShieldCount = maxOf(local.streakShieldCount, remote.streakShieldCount).coerceIn(0, maxShields),
            bestStreak = maxOf(local.bestStreak, remote.bestStreak).coerceAtLeast(0),
            protectedDates = mergedProtected,
            claimedChestKeys = mergedClaimed,
            claimedStreakMilestones = mergedClaimedMilestones,
            rewardedStampDates = mergedRewardedDates,
            recentDayTiers = mergedTiers,
            lastAutoProtectedDate = latestDate,
            lastAutoProtectionSource = latestSource
        )
    }

    internal fun serializeToJsonObject(
        snapshot: CalendarRewardSnapshot,
        cutoffDateStr: String,
        cutoffMonthStr: String,
        includeRecentTiers: Boolean = true
    ): JSONObject {
        val obj = JSONObject()
        obj.put("shields", snapshot.streakShieldCount.coerceIn(0, CalendarStreakPolicy.MAX_STREAK_SHIELDS))
        obj.put("bestStreak", snapshot.bestStreak.coerceAtLeast(0))

        val protectedArr = JSONArray()
        snapshot.protectedDates
            .map { it.toString() }
            .filter { it >= cutoffDateStr }
            .sorted()
            .takeLast(60)
            .forEach { protectedArr.put(it) }
        obj.put("protectedDates", protectedArr)

        val claimedArr = JSONArray()
        snapshot.claimedChestKeys
            .filter { key ->
                val ym = key.substringBefore(':', "")
                ym.length == 7 && ym >= cutoffMonthStr
            }
            .sorted()
            .takeLast(30)
            .forEach { claimedArr.put(it) }
        obj.put("claimedChests", claimedArr)

        val milestoneArr = JSONArray()
        snapshot.claimedStreakMilestones
            .filter { it > 0 }
            .sorted()
            .take(30)
            .forEach { milestoneArr.put(it) }
        obj.put("claimedStreakMilestones", milestoneArr)

        val rewardedDatesArr = JSONArray()
        snapshot.rewardedStampDates
            .map { it.toString() }
            .filter { it >= cutoffDateStr }
            .sorted()
            .takeLast(60)
            .forEach { rewardedDatesArr.put(it) }
        obj.put("rewardedStampDates", rewardedDatesArr)

        if (includeRecentTiers && snapshot.recentDayTiers.isNotEmpty()) {
            val tiersObj = JSONObject()
            snapshot.recentDayTiers.entries
                .filter { it.key.toString() >= cutoffDateStr }
                .sortedBy { it.key }
                .takeLast(100)
                .forEach { (d, tier) -> tiersObj.put(d.toString(), tier.name) }
            obj.put("recentDayTiers", tiersObj)
        }

        snapshot.lastAutoProtectedDate
            ?.takeIf { it.toString() >= cutoffDateStr }
            ?.let { obj.put("lastAutoProtectedDate", it.toString()) }
        snapshot.lastAutoProtectionSource?.let { obj.put("lastAutoProtectionSource", it.name) }
        return obj
    }

    internal fun parseFromJsonObject(
        obj: JSONObject,
        cutoffDateStr: String,
        cutoffMonthStr: String
    ): CalendarRewardSnapshot {
        val shields = obj.optInt("shields", DEFAULT_STARTER_SHIELDS)
            .coerceIn(0, CalendarStreakPolicy.MAX_STREAK_SHIELDS)
        val best = obj.optInt("bestStreak", 0).coerceAtLeast(0)

        val protected = mutableSetOf<LocalDate>()
        obj.optJSONArray("protectedDates")?.let { arr ->
            for (i in 0 until arr.length()) {
                val raw = arr.optString(i)
                if (raw.isNotBlank() && raw >= cutoffDateStr) {
                    runCatching { LocalDate.parse(raw) }.getOrNull()?.let { protected.add(it) }
                }
            }
        }

        val claimed = mutableSetOf<String>()
        obj.optJSONArray("claimedChests")?.let { arr ->
            for (i in 0 until arr.length()) {
                val key = arr.optString(i)
                val ym = key.substringBefore(':', "")
                val tierName = key.substringAfter(':', "")
                if (ym.length == 7 && ym >= cutoffMonthStr &&
                    MonthlyChestTier.entries.any { it.name == tierName }
                ) {
                    claimed.add(key)
                }
            }
        }

        val claimedMilestones = mutableSetOf<Int>()
        obj.optJSONArray("claimedStreakMilestones")?.let { arr ->
            for (i in 0 until arr.length()) {
                val days = arr.optInt(i, -1)
                if (days > 0) claimedMilestones.add(days)
            }
        }

        val rewardedDates = mutableSetOf<LocalDate>()
        obj.optJSONArray("rewardedStampDates")?.let { arr ->
            for (i in 0 until arr.length()) {
                val raw = arr.optString(i)
                if (raw.isNotBlank() && raw >= cutoffDateStr) {
                    runCatching { LocalDate.parse(raw) }.getOrNull()?.let { rewardedDates.add(it) }
                }
            }
        }

        val recentTiers = mutableMapOf<LocalDate, DailyHealthTier>()
        obj.optJSONObject("recentDayTiers")?.let { tiersObj ->
            tiersObj.keys().forEach { dateStr ->
                if (dateStr >= cutoffDateStr) {
                    val d = runCatching { LocalDate.parse(dateStr) }.getOrNull()
                    val t = runCatching { DailyHealthTier.valueOf(tiersObj.optString(dateStr)) }.getOrNull()
                    if (d != null && t != null) recentTiers[d] = t
                }
            }
        }

        val lastAutoDate = obj.optString("lastAutoProtectedDate")
            .takeIf { it.isNotBlank() && it >= cutoffDateStr }
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val lastAutoSource = obj.optString("lastAutoProtectionSource")
            .takeIf { it.isNotBlank() }
            ?.let { runCatching { StreakProtectionSource.valueOf(it) }.getOrNull() }

        return CalendarRewardSnapshot(
            streakShieldCount = shields,
            bestStreak = best,
            protectedDates = protected,
            claimedChestKeys = claimed,
            claimedStreakMilestones = claimedMilestones,
            rewardedStampDates = rewardedDates,
            recentDayTiers = recentTiers,
            lastAutoProtectedDate = lastAutoDate,
            lastAutoProtectionSource = lastAutoSource
        )
    }

    private fun chestKey(yearMonth: YearMonth, tier: MonthlyChestTier): String = "$yearMonth:${tier.name}"

    private fun readSnapshot(p: SharedPreferences): CalendarRewardSnapshot {
        val shields = p.getInt(KEY_STREAK_SHIELDS, DEFAULT_STARTER_SHIELDS)
            .coerceIn(0, com.example.itv.domain.reward.LevelRewardPolicy.ABSOLUTE_MAX_DOG_CHEWS)
        val best = p.getInt(KEY_BEST_STREAK, 0).coerceAtLeast(0)
        val protected = p.getStringSet(KEY_PROTECTED_DATES, emptySet())
            ?.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.toSet()
            ?: emptySet()
        val claimed = p.getStringSet(KEY_CLAIMED_CHESTS, emptySet())?.toSet() ?: emptySet()
        val claimedMilestones = p.getStringSet(KEY_CLAIMED_STREAK_MILESTONES, emptySet())
            ?.mapNotNull { it.toIntOrNull()?.takeIf { d -> d > 0 } }
            ?.toSet()
            ?: emptySet()
        val rewardedDates = p.getStringSet(KEY_REWARDED_STAMP_DATES, emptySet())
            ?.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.toSet()
            ?: emptySet()
        val recentTiers = buildMap {
            p.getStringSet(KEY_RECENT_DAY_TIERS, emptySet())?.forEach { entry ->
                val parts = entry.split('=')
                if (parts.size == 2) {
                    val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull()
                    val tier = runCatching { DailyHealthTier.valueOf(parts[1]) }.getOrNull()
                    if (date != null && tier != null) put(date, tier)
                }
            }
        }
        val lastAuto = p.getString(KEY_LAST_AUTO_SHIELD_DATE, null)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val lastAutoSource = p.getString(KEY_LAST_AUTO_PROTECTION_SOURCE, null)
            ?.let { runCatching { StreakProtectionSource.valueOf(it) }.getOrNull() }

        return CalendarRewardSnapshot(
            streakShieldCount = shields,
            bestStreak = best,
            protectedDates = protected,
            claimedChestKeys = claimed,
            claimedStreakMilestones = claimedMilestones,
            rewardedStampDates = rewardedDates,
            recentDayTiers = recentTiers,
            lastAutoProtectedDate = lastAuto,
            lastAutoProtectionSource = lastAutoSource
        )
    }
}
