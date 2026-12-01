package com.example.itv.infrastructure.sleep

import android.content.Context
import com.example.itv.domain.sleep.PassiveSleepEpisode
import com.example.itv.infrastructure.storage.CalendarHealthLoader
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight, zero-lag persistence for recent [PassiveSleepEpisode] records.
 * Uses a volatile in-memory cache so reads during night report queries perform zero disk I/O
 * after initial load, and writes occur only once per detected passive screen-off event.
 */
object PassiveSleepEpisodeStore {
    private const val PREF_NAME = "itv_passive_sleep_episodes_v1"
    private const val KEY_EPISODES_JSON = "episodes_json"
    private const val MAX_EPISODES = 14
    private const val RETENTION_MS = 14L * 24L * 60L * 60L * 1000L

    @Volatile
    private var loaded: Boolean = false

    @Volatile
    private var cached: List<PassiveSleepEpisode> = emptyList()

    private fun ensureLoaded(context: Context): List<PassiveSleepEpisode> {
        if (loaded) return cached
        synchronized(this) {
            if (loaded) return cached
            val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_EPISODES_JSON, null)
            cached = parseJson(raw)
            loaded = true
            return cached
        }
    }

    fun getRecentEpisodes(context: Context, nowWallMs: Long = System.currentTimeMillis()): List<PassiveSleepEpisode> {
        val list = ensureLoaded(context)
        val cutoff = nowWallMs - RETENTION_MS
        return list.filter { it.screenOffWallMs >= cutoff }
    }

    fun recordEpisode(
        context: Context,
        episode: PassiveSleepEpisode,
        nowWallMs: Long = System.currentTimeMillis(),
    ) {
        val appCtx = context.applicationContext
        synchronized(this) {
            val cutoff = nowWallMs - RETENTION_MS
            val merged = ensureLoaded(appCtx)
                .filter { ep ->
                    ep.screenOffWallMs >= cutoff &&
                        kotlin.math.abs(ep.screenOffWallMs - episode.screenOffWallMs) > 60_000L
                }
                .plus(episode)
                .sortedBy { it.screenOffWallMs }
                .takeLast(MAX_EPISODES)

            cached = merged
            loaded = true
            appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_EPISODES_JSON, toJson(merged))
                .apply()
        }
        CalendarHealthLoader.clearCache()
    }

    fun clear(context: Context) {
        synchronized(this) {
            cached = emptyList()
            loaded = true
            context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
    }

    private fun parseJson(raw: String?): List<PassiveSleepEpisode> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val lastInt = o.optLong("lastInt", 0L)
                    val onset = o.optLong("onset", 0L)
                    val screenOff = o.optLong("screenOff", 0L)
                    if (lastInt > 0L && onset > 0L && screenOff > onset) {
                        add(
                            PassiveSleepEpisode(
                                lastInteractionWallMs = lastInt,
                                estimatedSleepOnsetWallMs = onset,
                                screenOffWallMs = screenOff,
                                autoLocked = o.optBoolean("autoLocked", false),
                                preScreenOffBriefUseMs = o.optLong("briefUse", 0L),
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun toJson(list: List<PassiveSleepEpisode>): String {
        val arr = JSONArray()
        for (ep in list) {
            arr.put(
                JSONObject().apply {
                    put("lastInt", ep.lastInteractionWallMs)
                    put("onset", ep.estimatedSleepOnsetWallMs)
                    put("screenOff", ep.screenOffWallMs)
                    put("autoLocked", ep.autoLocked)
                    put("briefUse", ep.preScreenOffBriefUseMs)
                }
            )
        }
        return arr.toString()
    }
}
