package com.example.itv.infrastructure.coaching

import android.content.Context
import android.content.SharedPreferences
import com.example.itv.domain.coaching.DailyDismissPolicy
import com.example.itv.domain.coaching.DailyDismissRecordResult
import com.example.itv.domain.coaching.DailyDismissStatus
import java.time.LocalDate
import java.time.ZoneId

/**
 * Lightweight local-only SharedPreferences store tracking per-day coaching dismiss counts
 * (and optional bonus free dismiss tickets for future rewarded-ad / Pro features).
 *
 * Keeps zero network/Firestore overhead and prunes entries older than [RETENTION_DAYS] days.
 */
class DailyDismissStore private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val lock = Any()

    fun getStatus(date: LocalDate = today()): DailyDismissStatus = synchronized(lock) {
        val dateKey = date.toString()
        val count = prefs.getInt(KEY_COUNT_PREFIX + dateKey, 0).coerceAtLeast(0)
        val bonus = prefs.getInt(KEY_BONUS_PREFIX + dateKey, 0).coerceAtLeast(0)
        DailyDismissPolicy.evaluate(
            date = date,
            dismissCount = count,
            bonusFreeQuota = bonus
        )
    }

    fun recordDismiss(date: LocalDate = today()): DailyDismissRecordResult = synchronized(lock) {
        val current = getStatus(date)
        val result = DailyDismissPolicy.applyDismiss(current)
        val editor = prefs.edit()
        editor.putInt(KEY_COUNT_PREFIX + date.toString(), result.updatedStatus.safeDismissCount)
        pruneExpiredKeys(editor, date)
        editor.apply()
        if (result.appliedPenaltyPoints > 0) {
            com.example.itv.infrastructure.widget.ItvWidgetUpdater.refreshInBackgroundThrottled(
                context = appContext,
                minIntervalMs = 60_000L
            )
        }
        result
    }

    fun grantBonusFreeDismiss(count: Int = 1, date: LocalDate = today()): DailyDismissStatus = synchronized(lock) {
        if (count <= 0) return@synchronized getStatus(date)
        val current = getStatus(date)
        val updatedBonus = (current.bonusFreeQuota + count).coerceAtLeast(0)
        val editor = prefs.edit()
        editor.putInt(KEY_BONUS_PREFIX + date.toString(), updatedBonus)
        pruneExpiredKeys(editor, date)
        editor.apply()
        DailyDismissPolicy.evaluate(
            date = date,
            dismissCount = current.safeDismissCount,
            bonusFreeQuota = updatedBonus
        )
    }

    fun clearAll() = synchronized(lock) {
        prefs.edit().clear().apply()
    }

    private fun pruneExpiredKeys(editor: SharedPreferences.Editor, referenceDate: LocalDate) {
        val cutoff = referenceDate.minusDays(RETENTION_DAYS)
        prefs.all.keys.forEach { key ->
            val rawDate = when {
                key.startsWith(KEY_COUNT_PREFIX) -> key.removePrefix(KEY_COUNT_PREFIX)
                key.startsWith(KEY_BONUS_PREFIX) -> key.removePrefix(KEY_BONUS_PREFIX)
                else -> null
            } ?: return@forEach
            val parsed = runCatching { LocalDate.parse(rawDate) }.getOrNull() ?: return@forEach
            if (parsed.isBefore(cutoff)) {
                editor.remove(key)
            }
        }
    }

    private fun today(): LocalDate = LocalDate.now(ZoneId.systemDefault())

    companion object {
        private const val PREFS_NAME = "itv_daily_dismiss_store"
        private const val KEY_COUNT_PREFIX = "dismiss_count_"
        private const val KEY_BONUS_PREFIX = "bonus_quota_"
        private const val RETENTION_DAYS = 65L

        @Volatile
        private var instance: DailyDismissStore? = null

        fun getInstance(context: Context): DailyDismissStore {
            return instance ?: synchronized(this) {
                instance ?: DailyDismissStore(context.applicationContext).also { instance = it }
            }
        }
    }
}
