package com.example.itv.composition

import android.content.Context
import java.time.*
import com.example.itv.application.records.RecordService
import com.example.itv.infrastructure.records.AndroidRecordSource
import com.example.itv.domain.records.*

internal fun queryNightReport(
    context: Context,
    days: Int,
    finalizeActiveWake: Boolean = false
): NightReport {
    val now = System.currentTimeMillis()
    val liveSleep = com.example.itv.infrastructure.sleep.SleepWakeCycleStore
        .getLastCompletedSleep(context)
        ?.let { it.sleepStartWallMs to it.sleepEndWallMs }
    val passiveEpisodes = com.example.itv.infrastructure.sleep.PassiveSleepEpisodeStore
        .getRecentEpisodes(context, now)
    return RecordService(AndroidRecordSource(context)).nightReport(
        days = days,
        now = now,
        zone = ZoneId.systemDefault(),
        finalizeActiveWake = finalizeActiveWake,
        fallbackLiveSleep = liveSleep,
        passiveEpisodes = passiveEpisodes
    )
}
internal fun Context.queryUsageReport(days: Int, targetDate: LocalDate? = null): Report =
    RecordService(AndroidRecordSource(this)).usageReport(days, targetDate, System.currentTimeMillis(), ZoneId.systemDefault())
