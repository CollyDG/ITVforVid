package com.example.itv.infrastructure.sleep

import android.content.Context
import android.content.SharedPreferences
import java.time.Instant
import java.time.ZoneId

data class BedtimeMemo(
    val content: String,
    val savedAt: Long,
    val isPendingBriefing: Boolean
)

class BedtimeMemoStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("itv_bedtime_memo", Context.MODE_PRIVATE)

    fun saveMemo(text: String) {
        prefs.edit()
            .putString(KEY_MEMO_CONTENT, text)
            .putLong(KEY_MEMO_TIME, System.currentTimeMillis())
            .putBoolean(KEY_PENDING_BRIEFING, true)
            .apply()
    }

    fun getPendingMemo(): BedtimeMemo? {
        val pending = prefs.getBoolean(KEY_PENDING_BRIEFING, false)
        if (!pending) return null
        val content = prefs.getString(KEY_MEMO_CONTENT, null) ?: return null
        val time = prefs.getLong(KEY_MEMO_TIME, 0L)
        return BedtimeMemo(content, time, true)
    }

    fun dismissBriefing() {
        prefs.edit()
            .putBoolean(KEY_PENDING_BRIEFING, false)
            .apply()
    }

    fun restoreMemo(content: String?, savedAt: Long?, isPending: Boolean) {
        val editor = prefs.edit().clear()
        if (!content.isNullOrBlank() && savedAt != null && savedAt > 0L) {
            editor
                .putString(KEY_MEMO_CONTENT, content)
                .putLong(KEY_MEMO_TIME, savedAt)
                .putBoolean(KEY_PENDING_BRIEFING, isPending)
        }
        editor.commit()
    }

    fun clear() {
        prefs.edit().clear().commit()
    }

    companion object {
        private const val KEY_MEMO_CONTENT = "memo_content"
        private const val KEY_MEMO_TIME = "memo_time"
        private const val KEY_PENDING_BRIEFING = "pending_briefing"

        const val MIN_BRIEFING_ELAPSED_MS: Long = 3L * 60 * 60 * 1000L
        const val FALLBACK_ELAPSED_MS: Long = 6L * 60 * 60 * 1000L

        /**
         * Determines whether a pending bedtime memo is ready to be shown as a morning briefing.
         * Prevents the briefing from firing immediately at night (e.g., turning screen on 30s
         * later to set an alarm or waking briefly for the bathroom at 02:00 AM).
         */
        fun isReadyForMorningBriefing(
            memo: BedtimeMemo,
            nowWallMs: Long,
            hasCompletedSleepSinceMemo: Boolean,
            zone: ZoneId = ZoneId.systemDefault()
        ): Boolean {
            if (!memo.isPendingBriefing) return false
            if (memo.savedAt <= 0L) return true
            val elapsedMs = nowWallMs - memo.savedAt
            if (elapsedMs < MIN_BRIEFING_ELAPSED_MS) return false
            if (hasCompletedSleepSinceMemo) return true
            val nowHour = Instant.ofEpochMilli(nowWallMs).atZone(zone).hour
            return nowHour >= 5 || elapsedMs >= FALLBACK_ELAPSED_MS
        }

        @Volatile
        private var instance: BedtimeMemoStore? = null

        fun getInstance(context: Context): BedtimeMemoStore {
            return instance ?: synchronized(this) {
                instance ?: BedtimeMemoStore(context.applicationContext).also { instance = it }
            }
        }
    }
}
