package com.example.itv.infrastructure.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.itv.domain.records.DailyHealthAssessment
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.reward.CalendarStreakSummary
import com.example.itv.domain.reward.StreakRewardConfig
import com.example.itv.domain.widget.HomeWidgetStatusPolicy
import com.example.itv.domain.widget.HomeWidgetStatusSnapshot
import com.example.itv.infrastructure.customization.AppCustomizationStore
import com.example.itv.presentation.widget.ItvStatusWidget
import com.example.itv.presentation.widget.ItvStatusWidgetReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * 홈 화면 2×2 위젯의 상태 푸시, 주기 동기화 스케줄링, 이벤트 기반 스로틀 갱신을 전담합니다.
 *
 * 핵심 배터리 절약 원칙:
 * - 홈 화면에 위젯이 1개도 없으면 모든 호출이 <0.1ms 만에 no-op으로 반환됩니다.
 * - 직전 푸시된 [HomeWidgetStatusSnapshot.fingerprint]와 완전히 동일하면 DataStore·RemoteViews IPC를 생략합니다.
 * - 캘린더 화면에서 이미 계산된 데이터는 추가 조회 없이 그대로 위젯에 푸시합니다(0 extra I/O).
 */
internal object ItvWidgetUpdater {

    private const val PREF_NAME = "itv_home_widget_meta_v1"
    private const val KEY_LAST_FINGERPRINT = "key_last_fingerprint"

    private const val UNIQUE_PERIODIC_WORK = "itv_home_widget_periodic_sync_v1"
    private const val UNIQUE_IMMEDIATE_WORK = "itv_home_widget_immediate_sync_v1"

    /** 30분 주기 + 10분 flex: OS Doze 배치 창과 자연스럽게 합쳐져 배터리 소모를 극소화 */
    private const val PERIODIC_INTERVAL_MINUTES = 30L
    private const val PERIODIC_FLEX_MINUTES = 10L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lastThrottledRefreshWallMs = AtomicLong(0L)

    fun hasActiveWidgets(context: Context): Boolean {
        val appCtx = context.applicationContext
        val manager = AppWidgetManager.getInstance(appCtx) ?: return false
        val component = ComponentName(appCtx, ItvStatusWidgetReceiver::class.java)
        return runCatching { manager.getAppWidgetIds(component).isNotEmpty() }.getOrDefault(false)
    }

    /**
     * 위젯이 홈 화면에 추가되었을 때(`onEnabled`) 배터리 안전 제약이 걸린 30분 주기 워커를 등록합니다.
     */
    fun ensurePeriodicSyncScheduled(context: Context) {
        val appCtx = context.applicationContext
        if (!hasActiveWidgets(appCtx)) {
            cancelPeriodicSync(appCtx)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<ItvWidgetSyncWorker>(
            PERIODIC_INTERVAL_MINUTES,
            TimeUnit.MINUTES,
            PERIODIC_FLEX_MINUTES,
            TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .build()
        runCatching {
            WorkManager.getInstance(appCtx).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }

    /**
     * 위젯이 모두 제거되었을 때(`onDisabled`) 백그라운드 워커를 즉시 완전 취소합니다.
     */
    fun cancelPeriodicSync(context: Context) {
        val appCtx = context.applicationContext
        runCatching {
            val wm = WorkManager.getInstance(appCtx)
            wm.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
            wm.cancelUniqueWork(UNIQUE_IMMEDIATE_WORK)
        }
        clearCachedFingerprint(appCtx)
    }

    /**
     * 위젯이 처음 배치된 직후(`onEnabled`) 1회 초기 상태를 채우기 위한 일회성 동기화를 예약합니다.
     * (`onUpdate`에서 호출하지 않으므로 WorkManager `RescheduleReceiver` 루프가 발생하지 않습니다.)
     */
    fun enqueueInitialSync(context: Context) {
        val appCtx = context.applicationContext
        if (!hasActiveWidgets(appCtx)) return
        val request = OneTimeWorkRequestBuilder<ItvWidgetSyncWorker>()
            .setInputData(workDataOf(ItvWidgetSyncWorker.KEY_FORCE_REFRESH to true))
            .build()
        runCatching {
            WorkManager.getInstance(appCtx).enqueueUniqueWork(
                UNIQUE_IMMEDIATE_WORK,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }

    /**
     * 캘린더 화면 등에서 이미 계산 완료된 오늘 점수·스트릭을 추가 쿼리 없이 위젯에 즉시 반영합니다.
     */
    fun pushFromCalendarData(
        context: Context,
        today: LocalDate,
        todayAssessment: DailyHealthAssessment?,
        yesterdayAssessment: DailyHealthAssessment?,
        stampedDates: Set<String>,
        streakSummary: CalendarStreakSummary
    ) {
        val appCtx = context.applicationContext
        if (!hasActiveWidgets(appCtx)) return

        val yesterday = today.minusDays(1)
        val hasPendingYesterdayStamp = yesterdayAssessment != null &&
            yesterdayAssessment.tier != DailyHealthTier.NO_DATA &&
            yesterdayAssessment.tier != DailyHealthTier.IN_PROGRESS &&
            yesterday.toString() !in stampedDates

        val paperThemeId = AppCustomizationStore.getEffectiveCalendarTheme(appCtx).id
        val snapshot = HomeWidgetStatusPolicy.resolve(
            dateIso = today.toString(),
            todayAssessment = todayAssessment,
            streakDays = streakSummary.currentStreak,
            flameStage = StreakRewardConfig.flameStageFor(streakSummary.currentStreak),
            hasPendingYesterdayStamp = hasPendingYesterdayStamp,
            paperThemeId = paperThemeId
        )

        scope.launch {
            runCatching { pushSnapshot(appCtx, snapshot, force = false) }
        }
    }

    /**
     * 스탬프 수령·코칭 이벤트 발생 시 쿨다운을 두고 백그라운드에서 가볍게 갱신합니다.
     */
    fun refreshInBackgroundThrottled(
        context: Context,
        minIntervalMs: Long = 180_000L,
        force: Boolean = false
    ) {
        val appCtx = context.applicationContext
        if (!hasActiveWidgets(appCtx)) return

        val now = System.currentTimeMillis()
        if (!force) {
            val prev = lastThrottledRefreshWallMs.get()
            if (now - prev in 0L until minIntervalMs) return
            if (!lastThrottledRefreshWallMs.compareAndSet(prev, now)) return
        } else {
            lastThrottledRefreshWallMs.set(now)
        }

        scope.launch {
            runCatching {
                val snapshot = TodayWidgetHealthEvaluator.evaluate(appCtx)
                pushSnapshot(appCtx, snapshot, force = force)
            }
        }
    }

    /**
     * 앱 캘린더 테마가 바뀌었을 때 UsageStats 조회 없이 위젯 테마 색감만 즉시 반영합니다.
     */
    fun notifyThemeChanged(context: Context) {
        val appCtx = context.applicationContext
        if (!hasActiveWidgets(appCtx)) return
        val nextThemeId = AppCustomizationStore.getEffectiveCalendarTheme(appCtx).id
        scope.launch {
            runCatching {
                val widget = ItvStatusWidget()
                val glanceIds = GlanceAppWidgetManager(appCtx).getGlanceIds(ItvStatusWidget::class.java)
                if (glanceIds.isEmpty()) return@runCatching
                var updatedAny = false
                for (glanceId in glanceIds) {
                    updateAppWidgetState(appCtx, glanceId) { prefs ->
                        val prevTheme = prefs[ItvStatusWidget.KEY_PAPER_THEME_ID]
                        if (prevTheme != nextThemeId) {
                            prefs[ItvStatusWidget.KEY_PAPER_THEME_ID] = nextThemeId
                            prefs[ItvStatusWidget.KEY_REVISION] = (prefs[ItvStatusWidget.KEY_REVISION] ?: 0) + 1
                            updatedAny = true
                        }
                    }
                    if (updatedAny) {
                        widget.update(appCtx, glanceId)
                    }
                }
                if (updatedAny) {
                    clearCachedFingerprint(appCtx)
                }
            }
        }
    }

    /**
     * 로그아웃/계정 초기화 시 위젯에 이전 계정의 스트릭·점수가 남지 않도록 깨끗하게 비웁니다.
     */
    fun resetForLogout(context: Context) {
        val appCtx = context.applicationContext
        clearCachedFingerprint(appCtx)
        if (!hasActiveWidgets(appCtx)) return
        scope.launch {
            runCatching {
                pushSnapshot(appCtx, HomeWidgetStatusSnapshot.empty(), force = true)
            }
        }
    }

    /**
     * 실제 Glance Preferences DataStore를 갱신하고 `widget.update(context, glanceId)`를 호출합니다.
     * 지문([HomeWidgetStatusSnapshot.fingerprint])이 같고 `!force`면 IPC를 0회로 건너뜁니다.
     */
    suspend fun pushSnapshot(
        context: Context,
        snapshot: HomeWidgetStatusSnapshot,
        force: Boolean = false
    ) {
        val appCtx = context.applicationContext
        if (!hasActiveWidgets(appCtx)) return

        val fingerprint = snapshot.fingerprint()
        val metaPrefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (!force && metaPrefs.getString(KEY_LAST_FINGERPRINT, null) == fingerprint) {
            return
        }

        val widget = ItvStatusWidget()
        val glanceIds = GlanceAppWidgetManager(appCtx).getGlanceIds(ItvStatusWidget::class.java)
        if (glanceIds.isEmpty()) return

        for (glanceId in glanceIds) {
            updateAppWidgetState(appCtx, glanceId) { prefs ->
                prefs[ItvStatusWidget.KEY_DATE_ISO] = snapshot.dateIso
                prefs[ItvStatusWidget.KEY_STREAK_DAYS] = snapshot.streakDays
                prefs[ItvStatusWidget.KEY_FLAME_STAGE] = snapshot.flameStage.name
                prefs[ItvStatusWidget.KEY_MOOD] = snapshot.mood.name
                prefs[ItvStatusWidget.KEY_TIER_LABEL] = snapshot.tierShortLabel
                prefs[ItvStatusWidget.KEY_BOUNDARY_ZONE] = snapshot.boundaryZone.name
                prefs[ItvStatusWidget.KEY_PREDICTED_SCORE] = snapshot.predictedScore
                prefs[ItvStatusWidget.KEY_MARGIN] = snapshot.marginFromBoundary
                prefs[ItvStatusWidget.KEY_PENDING_STAMP] = snapshot.hasPendingYesterdayStamp
                prefs[ItvStatusWidget.KEY_PAPER_THEME_ID] = snapshot.paperThemeId
                prefs[ItvStatusWidget.KEY_REVISION] = (prefs[ItvStatusWidget.KEY_REVISION] ?: 0) + 1
            }
            widget.update(appCtx, glanceId)
        }

        metaPrefs.edit().putString(KEY_LAST_FINGERPRINT, fingerprint).apply()
    }

    private fun clearCachedFingerprint(context: Context) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_LAST_FINGERPRINT)
            .apply()
    }
}
