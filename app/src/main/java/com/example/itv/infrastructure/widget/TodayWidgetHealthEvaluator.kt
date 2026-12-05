package com.example.itv.infrastructure.widget

import android.content.Context
import com.example.itv.data.local.ItvDatabase
import com.example.itv.domain.records.DailyHealthAssessment
import com.example.itv.domain.records.DailyHealthContext
import com.example.itv.domain.records.DailyHealthEvaluator
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.records.calculateDailyHourlyBreakdowns
import com.example.itv.domain.reward.CalendarStreakPolicy
import com.example.itv.domain.reward.StreakRewardConfig
import com.example.itv.domain.widget.HomeWidgetStatusPolicy
import com.example.itv.domain.widget.HomeWidgetStatusSnapshot
import com.example.itv.infrastructure.coaching.DailyDismissStore
import com.example.itv.infrastructure.coaching.UserCoachingSettingsStore
import com.example.itv.infrastructure.customization.AppCustomizationStore
import com.example.itv.infrastructure.records.AndroidRecordSource
import com.example.itv.infrastructure.reward.CalendarRewardStore
import com.example.itv.infrastructure.storage.AccountDataBoundaryStore
import com.example.itv.infrastructure.storage.CalendarHealthLoader
import com.example.itv.infrastructure.storage.MonthlyUsageArchiveStore
import com.example.itv.infrastructure.storage.shortform.ShortformPersonalStatsStore
import com.example.itv.presentation.usage.DailyStampPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * 초저전력 2×2 홈 위젯 전용 오늘 건강 점수·스트릭 계산기.
 *
 * 배터리 소모를 위젯 미설치 상태와 거의 동일하게 유지하기 위해:
 * 1. 최근 10분 내 앱에서 이미 계산한 [CalendarHealthLoader] 월간 캐시가 있으면 쿼리 0회로 즉시 재사용합니다.
 * 2. 백그라운드 갱신 시에는 전체 월(36일)이나 45일 수면 리포트를 스캔하지 않고,
 *    **오늘 1일치 UsageEvents + 오늘 Room 숏폼 기록 + 이미 저장된 아카이브 기준선**만 읽어
 *    동일한 [DailyHealthEvaluator]로 예측 점수와 5단계 표정을 산출합니다.
 */
internal object TodayWidgetHealthEvaluator {

    private const val MIN_PHONE_SESSION_MS = 120_000L
    private const val CACHE_REUSE_MAX_AGE_MS = 10L * 60L * 1000L

    suspend fun evaluate(context: Context): HomeWidgetStatusSnapshot = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val yesterday = today.minusDays(1)
        val stampedDates = DailyStampPrefs.getStampedDates(appCtx)
        val paperThemeId = AppCustomizationStore.getEffectiveCalendarTheme(appCtx).id
        val rewardSnapshot = CalendarRewardStore.getSnapshot(appCtx)

        // 1. 앱이 최근에 이미 계산한 월간 캐시가 있으면 0-cost 즉시 재사용
        val cachedBundle = CalendarHealthLoader.getCachedMonth(
            viewMonth = YearMonth.from(today),
            today = today,
            stampedDates = stampedDates,
            maxAgeMs = CACHE_REUSE_MAX_AGE_MS
        )

        val todayAssessment: DailyHealthAssessment
        val yesterdayTierFromData: DailyHealthTier?
        if (cachedBundle != null) {
            todayAssessment = cachedBundle.assessments[today]
                ?: DailyHealthEvaluator.evaluate(DailyHealthContext(date = today, isToday = true, isFinalized = false))
            yesterdayTierFromData = cachedBundle.assessments[yesterday]?.tier
        } else {
            todayAssessment = evaluateTodayLightweight(appCtx = appCtx, today = today, zone = zone)
            yesterdayTierFromData = rewardSnapshot.recentDayTiers[yesterday]
        }

        // 2. 스트릭 계산 (이미 캐시된 recentDayTiers + protectedDates 재사용)
        val mergedTiers = rewardSnapshot.recentDayTiers.toMutableMap()
        if (todayAssessment.tier != DailyHealthTier.NO_DATA) {
            mergedTiers[today] = todayAssessment.tier
        }
        val streakSummary = CalendarStreakPolicy.evaluateStreak(
            dayTiers = mergedTiers,
            today = today,
            protectedDates = rewardSnapshot.protectedDates,
            availableShields = rewardSnapshot.streakShieldCount,
            persistedBestStreak = rewardSnapshot.bestStreak,
            todayProjectedTier = todayAssessment.projectedTier
        )

        // 3. 어제 미수령 도장 존재 여부 (아침 스탬프 리텐션 유도)
        val hasPendingYesterdayStamp = yesterdayTierFromData != null &&
            yesterdayTierFromData != DailyHealthTier.NO_DATA &&
            yesterdayTierFromData != DailyHealthTier.IN_PROGRESS &&
            yesterday.toString() !in stampedDates

        HomeWidgetStatusPolicy.resolve(
            dateIso = today.toString(),
            todayAssessment = todayAssessment,
            streakDays = streakSummary.currentStreak,
            flameStage = StreakRewardConfig.flameStageFor(streakSummary.currentStreak),
            hasPendingYesterdayStamp = hasPendingYesterdayStamp,
            paperThemeId = paperThemeId
        )
    }

    /**
     * 오늘 단 하루 구간만 읽어 [DailyHealthEvaluator.evaluate]를 수행합니다 (36일 전체 스캔 대비 ~30배 경량).
     */
    private suspend fun evaluateTodayLightweight(
        appCtx: Context,
        today: LocalDate,
        zone: ZoneId
    ): DailyHealthAssessment {
        val nowWallMs = System.currentTimeMillis()
        val todayKey = today.toString()
        val boundaryMs = AccountDataBoundaryStore.getFreshStartEpochMs(appCtx)
        val startWallMs = AccountDataBoundaryStore.clampStartWallMs(
            today.atStartOfDay(zone).toInstant().toEpochMilli(),
            boundaryMs
        )

        // 1. 오늘 1일치 UsageEvents 조회 (화면이 꺼져 있을 땐 Worker가 미리 스킵함)
        val events = if (startWallMs < nowWallMs) {
            runCatching { AndroidRecordSource(appCtx).events(startWallMs, nowWallMs) }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val todayPhoneSessions = ShortformPersonalStatsStore.parsePhoneSessions(events)
            .filter { it.date == today }
            .mapNotNull { s ->
                val dur = (minOf(s.endWallMs, nowWallMs) - maxOf(s.startWallMs, startWallMs))
                if (dur > 0L) dur else null
            }
        val sessionsSumMs = todayPhoneSessions.sum()
        val validPhoneSessions = todayPhoneSessions.filter { it >= MIN_PHONE_SESSION_MS }
        val phoneAvgSessionMs = if (validPhoneSessions.isNotEmpty()) validPhoneSessions.average().toLong() else null
        val phoneMaxSessionMs = validPhoneSessions.maxOrNull()

        val hourlyBreakdown = if (events.isNotEmpty()) {
            calculateDailyHourlyBreakdowns(events, zone, startWallMs, nowWallMs)[today]
        } else {
            null
        }
        val breakdownMs = ((hourlyBreakdown?.totalMinutes ?: 0.0) * 60_000.0).toLong()
        val totalPhoneMs = maxOf(breakdownMs, sessionsSumMs)

        // 2. 오늘 숏폼 기록 (Room + 세션 스토어)
        val db = ItvDatabase.get(appCtx)
        val todaySfRows = runCatching {
            db.shortformDao().all("demo-guest").filter { it.localDate == todayKey }
        }.getOrDefault(emptyList())
        val todaySfSessions = ShortformPersonalStatsStore.getStoredSessionsSnapshot(appCtx)
            .filter { it.date == todayKey }

        val sfTotalMsFromRows = todaySfRows.sumOf { it.durationMs }
        val sfSwipesFromRows = todaySfRows.sumOf { it.transitionCount }
        val sfTotalMsFromSessions = todaySfSessions.sumOf { it.durationMs }
        val sfSwipesFromSessions = todaySfSessions.sumOf { it.swipes.toLong() }

        val shortformMs = maxOf(sfTotalMsFromRows, sfTotalMsFromSessions)
        val shortformSwipes = maxOf(sfSwipesFromRows, sfSwipesFromSessions)
        val sfAvgSessionMs = if (todaySfSessions.isNotEmpty()) {
            todaySfSessions.map { it.durationMs }.average().toLong()
        } else null
        val sfMaxSessionMs = todaySfSessions.maxOfOrNull { it.durationMs }
        val sfSpm = if (shortformMs >= 30_000L && shortformSwipes > 0L) {
            shortformSwipes.toDouble() / (shortformMs.toDouble() / 60_000.0)
        } else null
        val hasShortformTracking = shortformMs > 0L || todaySfRows.isNotEmpty() || todaySfSessions.isNotEmpty()

        // 3. 이미 저장된 아카이브 기준선 (SharedPrefs O(1) 메모리 조회)
        val allRecords = MonthlyUsageArchiveStore.getAllDailyRecords(appCtx)
        val pastRecords = allRecords.values.filter { it.date < todayKey }
        val phoneSamples = pastRecords.mapNotNull { rec -> rec.totalPhoneMs.takeIf { it > 0L } }
        val baselinePhoneDailyMs = phoneSamples
            .takeIf { it.size >= DailyHealthEvaluator.MIN_PERSONAL_PHONE_BASELINE_DAYS }
            ?.average()
            ?.toLong()
        val sfSamples = pastRecords.mapNotNull { rec -> rec.shortformMs.takeIf { it > 0L } }
        val baselineSfDailyMs = sfSamples.takeIf { it.size >= 3 }?.average()?.toLong()
        val spmSamples = pastRecords.mapNotNull { rec ->
            if (rec.shortformMs >= 60_000L && rec.shortformSwipes > 0L) {
                rec.shortformSwipes.toDouble() / (rec.shortformMs.toDouble() / 60_000.0)
            } else null
        }
        val baselineSpm = spmSamples.takeIf { it.size >= 3 }?.average()

        val goalBedtimeMin = runCatching {
            val settings = UserCoachingSettingsStore(appCtx).loadSettings()
            if (settings.customBedtimeHour != null && settings.customBedtimeMinute != null) {
                settings.customBedtimeHour * 60 + settings.customBedtimeMinute
            } else {
                val goal = db.dao().goal("demo-guest", "BEDTIME")
                val detail = goal?.goalId?.let { db.dao().bedtimeGoal(it) }
                if (goal?.enabled == true && detail != null) detail.localMinuteOfDay else null
            }
        }.getOrNull()

        // 4. 오늘 코칭 개입 닫기 감점 반영
        val dismissStatus = DailyDismissStore.getInstance(appCtx).getStatus(today)
        val isRestDay = today.dayOfWeek == DayOfWeek.SATURDAY || today.dayOfWeek == DayOfWeek.SUNDAY

        val ctx = DailyHealthContext(
            date = today,
            isToday = true,
            isFinalized = false,
            goalBedtimeMinute = goalBedtimeMin,
            hasShortformTracking = hasShortformTracking,
            shortformTotalMs = shortformMs,
            shortformSwipes = shortformSwipes,
            shortformAvgSessionMs = sfAvgSessionMs,
            shortformMaxSessionMs = sfMaxSessionMs,
            shortformSpm = sfSpm,
            baselineShortformDailyMs = baselineSfDailyMs,
            baselineSpm = baselineSpm,
            totalPhoneMs = totalPhoneMs,
            phoneAvgSessionMs = phoneAvgSessionMs,
            phoneMaxSessionMs = phoneMaxSessionMs,
            phoneShortformRatio = if (hasShortformTracking && totalPhoneMs > 0L) {
                (shortformMs.toDouble() / totalPhoneMs.toDouble()).coerceIn(0.0, 1.0)
            } else null,
            baselinePhoneDailyMs = baselinePhoneDailyMs,
            baselinePhoneDailySampleDays = phoneSamples.size,
            isRestDay = isRestDay,
            dismissPenaltyPoints = dismissStatus.totalPenaltyPoints,
            penalizedDismissCount = dismissStatus.penalizedDismissCount
        )
        return DailyHealthEvaluator.evaluate(ctx)
    }
}
