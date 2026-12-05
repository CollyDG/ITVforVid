package com.example.itv.infrastructure.sleep

import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.example.itv.MainActivity
import com.example.itv.R
import com.example.itv.composition.queryNightReport
import com.example.itv.composition.sleepConfirmationService
import com.example.itv.domain.jev.JevSettings
import com.example.itv.domain.records.ArchivedSleepRecord
import com.example.itv.domain.records.CalendarDayCyclePolicy
import com.example.itv.domain.records.SleepPlausibilityPolicy
import com.example.itv.domain.records.SleepSummaryPolicy
import com.example.itv.infrastructure.coaching.CoachingNotifications
import com.example.itv.infrastructure.observation.GeneralAppTracker
import com.example.itv.infrastructure.observation.InferredAppCategory
import com.example.itv.infrastructure.observation.InterventionEligibility
import com.example.itv.infrastructure.observation.accessibility.WritingGuard
import com.example.itv.infrastructure.storage.AccountDataBoundaryStore
import com.example.itv.infrastructure.storage.MonthlyUsageArchiveStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

internal data class SleepSelectionNavRequest(
    val nonce: Int = 0,
    val wakeDateIso: String? = null
)

/**
 * Lightweight in-process navigation signal used when the user taps an ambiguous-sleep notification
 * so [com.example.itv.presentation.navigation.ItvMainScreen] immediately opens the Sleep tab and
 * displays the sleep-segment selection dialog for that wake date.
 */
internal object SleepSelectionNavigationBus {
    private val _request = MutableStateFlow(SleepSelectionNavRequest())
    val request: StateFlow<SleepSelectionNavRequest> = _request.asStateFlow()
    private val consumedNonce = AtomicInteger(0)

    fun requestOpenSleepSelection(wakeDateIso: String) {
        val clean = wakeDateIso.trim()
        if (clean.isEmpty()) return
        val nextNonce = _request.value.nonce + 1
        _request.value = SleepSelectionNavRequest(nonce = nextNonce, wakeDateIso = clean)
    }

    fun consumeRequest(nonce: Int): Boolean {
        if (nonce <= 0) return false
        while (true) {
            val prev = consumedNonce.get()
            if (nonce <= prev) return false
            if (consumedNonce.compareAndSet(prev, nonce)) return true
        }
    }
}

/**
 * Pure gating decision for whether an ambiguous-sleep confirmation notification may be delivered now.
 */
internal data class AmbiguousSleepNotificationContext(
    val isScreenInteractive: Boolean,
    val isDeviceLocked: Boolean,
    val localHour: Int,
    val isInOwnApp: Boolean,
    val isCoachingOverlayOrMissionActive: Boolean,
    val isWritingActive: Boolean,
    val isProtectedContext: Boolean,
    val isInterruptibleNow: Boolean
)

internal object AmbiguousSleepNotificationPolicy {
    const val EARLIEST_HOUR = 8
    const val LATEST_HOUR = 22

    fun canNotifyNow(ctx: AmbiguousSleepNotificationContext): Boolean {
        if (!ctx.isScreenInteractive || ctx.isDeviceLocked) return false
        if (ctx.localHour !in EARLIEST_HOUR..LATEST_HOUR) return false
        if (ctx.isInOwnApp) return false
        if (ctx.isCoachingOverlayOrMissionActive) return false
        if (ctx.isWritingActive) return false
        if (ctx.isProtectedContext) return false
        if (!ctx.isInterruptibleNow) return false
        return true
    }
}

/**
 * Context-aware on-device coordinator that detects when a night has 2+ competing `>= 3h` non-use
 * candidates that cannot be confidently auto-selected ([SleepPlausibilityPolicy.evaluateAmbiguity])
 * and sends a gentle notification so the user can tap and pick their actual sleep segment.
 *
 * Resource footprint:
 * - Zero extra background services or polling loops (piggies on `CoachingMonitorService`'s tick).
 * - Throttled to at most once every 15 minutes with an O(1) in-memory fast-path when today has
 *   already been notified or confirmed.
 */
internal object AmbiguousSleepNotificationCoordinator {

    private const val PREF_NAME = "ambiguous_sleep_notif_v1"
    private const val KEY_NOTIFIED_DATES = "notified_wake_dates"
    private const val NOTIFICATION_ID = 42029
    private const val CHECK_THROTTLE_ELAPSED_MS = 15 * 60_000L

    @Volatile
    private var cachedNotifiedDates: Set<String>? = null

    @Volatile
    private var lastTickCheckElapsedMs: Long = 0L

    private val checkInFlight = AtomicBoolean(false)

    private fun notifiedDates(context: Context): Set<String> {
        cachedNotifiedDates?.let { return it }
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getStringSet(KEY_NOTIFIED_DATES, emptySet())?.toSet() ?: emptySet()
        cachedNotifiedDates = stored
        return stored
    }

    private fun recordNotifiedDate(context: Context, wakeDateIso: String) {
        val appCtx = context.applicationContext
        val updated = (notifiedDates(appCtx) + wakeDateIso).toList().takeLast(32).toSet()
        cachedNotifiedDates = updated
        appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_NOTIFIED_DATES, updated)
            .apply()
    }

    fun markResolvedAndCancelTray(context: Context, wakeDateIso: String) {
        recordNotifiedDate(context, wakeDateIso)
        runCatching {
            context.applicationContext
                .getSystemService(NotificationManager::class.java)
                ?.cancel(NOTIFICATION_ID)
        }
    }

    fun reset(context: Context) {
        val appCtx = context.applicationContext
        cachedNotifiedDates = emptySet()
        lastTickCheckElapsedMs = 0L
        appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
        runCatching {
            appCtx.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }
    }

    fun onMonitorTick(
        context: Context,
        scope: CoroutineScope,
        isCoachingOverlayOrMissionActive: Boolean,
        isWritingActive: Boolean,
        currentForegroundPkg: String?
    ) {
        val nowElapsed = SystemClock.elapsedRealtime()
        if (lastTickCheckElapsedMs != 0L && nowElapsed - lastTickCheckElapsedMs < CHECK_THROTTLE_ELAPSED_MS) {
            return
        }

        val appCtx = context.applicationContext
        val nowTime = LocalTime.now()
        val pm = appCtx.getSystemService(PowerManager::class.java)
        val km = appCtx.getSystemService(KeyguardManager::class.java)
        val genSnap = GeneralAppTracker.snapshot.value
        val fgPkg = currentForegroundPkg ?: genSnap.packageName
        val cat = genSnap.category

        val isProtected = cat == InferredAppCategory.FINANCE ||
            cat == InferredAppCategory.MESSENGER ||
            cat == InferredAppCategory.VOICE_CALL ||
            cat == InferredAppCategory.DOCUMENT ||
            cat == InferredAppCategory.SYSTEM ||
            GeneralAppTracker.isFinancialPackage(fgPkg, genSnap.appName) ||
            JevSettings.isDocumentOrMessagingPackage(fgPkg) ||
            JevSettings.isExcludedSystemPackage(fgPkg)

        val isInterruptible = genSnap.eligibility == InterventionEligibility.ELIGIBLE ||
            cat == InferredAppCategory.HOME_LAUNCHER

        val evalCtx = AmbiguousSleepNotificationContext(
            isScreenInteractive = pm?.isInteractive == true,
            isDeviceLocked = km?.isKeyguardLocked == true,
            localHour = nowTime.hour,
            isInOwnApp = WritingGuard.inAppForeground || cat == InferredAppCategory.ITV_OWN || fgPkg == appCtx.packageName,
            isCoachingOverlayOrMissionActive = isCoachingOverlayOrMissionActive,
            isWritingActive = isWritingActive || WritingGuard.blocked,
            isProtectedContext = isProtected,
            isInterruptibleNow = isInterruptible
        )
        if (!AmbiguousSleepNotificationPolicy.canNotifyNow(evalCtx)) return

        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val known = cachedNotifiedDates
        if (known != null && today.toString() in known && yesterday.toString() in known) {
            lastTickCheckElapsedMs = nowElapsed
            return
        }

        if (!checkInFlight.compareAndSet(false, true)) return
        lastTickCheckElapsedMs = nowElapsed

        scope.launch(Dispatchers.IO) {
            try {
                val alreadyNotified = notifiedDates(appCtx)
                val targetDates = listOf(today, yesterday).filter { it.toString() !in alreadyNotified }
                if (targetDates.isEmpty()) return@launch

                val rawNight = queryNightReport(appCtx, 7, finalizeActiveWake = true)
                val boundaryMs = AccountDataBoundaryStore.getFreshStartEpochMs(appCtx)
                val nightRep = AccountDataBoundaryStore.filterNightReport(rawNight, boundaryMs) ?: return@launch
                val zone = nightRep.zone
                val nowLocalTime = Instant.ofEpochMilli(nightRep.now).atZone(zone).toLocalTime()

                val allArchived = MonthlyUsageArchiveStore.getAllDailyRecords(appCtx)
                val parsedArchived = allArchived.values.mapNotNull { rec ->
                    val bed = rec.bedtimeMinute ?: return@mapNotNull null
                    val wake = rec.wakeupMinute ?: return@mapNotNull null
                    val d = runCatching { LocalDate.parse(rec.date) }.getOrNull() ?: return@mapNotNull null
                    ArchivedSleepRecord(wakeDate = d, bedtimeMinute = bed, wakeupMinute = wake)
                }
                val dateKeys = (
                    (0L..30L).map { today.minusDays(it).toString() } +
                        allArchived.keys +
                        nightRep.candidates.map { it.wakeDate.toString() }
                    ).distinct()
                val confirmations = sleepConfirmationService(appCtx).readDates(dateKeys)

                val merged = CalendarDayCyclePolicy.mergeArchivedSleepData(
                    liveSegments = nightRep.segments,
                    liveCandidates = nightRep.candidates,
                    archivedRecords = parsedArchived,
                    confirmations = confirmations,
                    zone = zone
                )
                val weeklyProfile = SleepSummaryPolicy.estimateWeeklySleepProfile(
                    confirmations = confirmations,
                    candidates = merged.candidates,
                    zone = zone
                )

                for (wakeDate in targetDates) {
                    val key = wakeDate.toString()
                    if (confirmations[key] != null) {
                        recordNotifiedDate(appCtx, key)
                        continue
                    }
                    val dayCandidates = nightRep.candidates.filter { it.wakeDate == wakeDate && it.end != null }
                    if (dayCandidates.size < 2) continue

                    val ref = SleepPlausibilityPolicy.referenceForWakeDate(wakeDate, weeklyProfile)
                    val check = SleepPlausibilityPolicy.evaluateAmbiguity(dayCandidates, zone, ref)
                    if (!check.isAmbiguous) continue

                    // Avoid notifying for today's early-night gap before real sleep has finished
                    val recommended = check.recommended
                    if (wakeDate == today && recommended != null &&
                        SleepPlausibilityPolicy.isPrematureAutoWakeup(recommended, zone, nowLocalTime, ref)
                    ) {
                        continue
                    }

                    if (postAmbiguousSleepNotification(appCtx, wakeDate, check.rankedCandidates.size)) {
                        recordNotifiedDate(appCtx, key)
                    }
                    break
                }
            } catch (_: Throwable) {
                // Best-effort; retries on next throttled tick
            } finally {
                checkInFlight.set(false)
            }
        }
    }

    private fun postAmbiguousSleepNotification(
        context: Context,
        wakeDate: LocalDate,
        candidateCount: Int
    ): Boolean {
        CoachingNotifications.channels(context)
        if (!CoachingNotifications.sleepConfirmAllowed(context)) return false

        val nightDate = wakeDate.minusDays(1)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(MainActivity.EXTRA_OPEN_SLEEP_SELECTION_DATE, wakeDate.toString())
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = "${nightDate.monthValue}월 ${nightDate.dayOfMonth}일 밤 비사용 구간이 ${candidateCount}개 감지되어 자동 선택이 어려웠어요. 눌러서 실제 취침 시간을 선택해 주세요."
        val notification = NotificationCompat.Builder(context, CoachingNotifications.SLEEP_CONFIRM)
            .setSmallIcon(R.drawable.ic_coaching_notification)
            .setContentTitle("🌙 실제 수면 시간을 선택해 주세요")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            context.getSystemService(NotificationManager::class.java)
                ?.notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }
}
