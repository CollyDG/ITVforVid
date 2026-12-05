package com.example.itv.infrastructure.guide

import android.content.Context

/**
 * 첫 실행 이용 가이드(튜토리얼) 노출 상태를 관리합니다.
 * - 1회 이상 확인한 사용자는 앱을 다시 실행할 때 자동으로 뜨지 않습니다.
 * - 설정 › 이용 가이드 또는 레벨 보상 화면의 안내 버튼에서는 언제든 다시 열 수 있습니다.
 */
object AppGuideTutorialPrefs {
    internal const val PREF_NAME = "itv_app_guide_tutorial_prefs"
    private const val KEY_HAS_SEEN_V1 = "has_seen_guide_v1"
    private const val KEY_VIEW_COUNT = "view_count"
    private const val KEY_LAST_SEEN_AT_MS = "last_seen_at_ms"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun hasSeen(context: Context): Boolean {
        val p = prefs(context)
        return p.getBoolean(KEY_HAS_SEEN_V1, false) || p.getInt(KEY_VIEW_COUNT, 0) > 0
    }

    fun shouldAutoShowOnLaunch(context: Context): Boolean = !hasSeen(context)

    fun markSeen(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val p = prefs(context)
        val nextCount = p.getInt(KEY_VIEW_COUNT, 0) + 1
        p.edit()
            .putBoolean(KEY_HAS_SEEN_V1, true)
            .putInt(KEY_VIEW_COUNT, nextCount)
            .putLong(KEY_LAST_SEEN_AT_MS, nowMs)
            .apply()
    }

    fun restoreFromCloud(context: Context, seen: Boolean, mergeWithLocal: Boolean) {
        val nextSeen = if (mergeWithLocal) (hasSeen(context) || seen) else seen
        val p = prefs(context)
        if (nextSeen) {
            val nextCount = maxOf(p.getInt(KEY_VIEW_COUNT, 0), 1)
            p.edit()
                .putBoolean(KEY_HAS_SEEN_V1, true)
                .putInt(KEY_VIEW_COUNT, nextCount)
                .commit()
        } else {
            p.edit().clear().commit()
        }
    }

    fun reset(context: Context) {
        prefs(context).edit().clear().commit()
    }

    fun resetForTesting(context: Context) {
        reset(context)
    }
}
