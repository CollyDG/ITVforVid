package com.example.itv.video

import com.example.itv.domain.coaching.ContextualPreInterventionPolicy as Policy
import com.example.itv.domain.coaching.PreInterventionDecision
import com.example.itv.domain.sleep.SleepWakeCyclePolicy
import java.io.Serializable
import java.util.Locale

internal enum class Destination(val label: String, val app: String, val url: String) {
    SHORTS("YouTube 쇼츠", "com.google.android.youtube", "https://www.youtube.com/shorts/"),
    REELS("Instagram 릴스", "com.instagram.android", "https://www.instagram.com/reels/")
}

internal data class Scenario(
    val clock: Int = 14 * 60,
    val bedtime: Int = 23 * 60,
    val watchMinutes: Int = 6,
    val dark: Boolean = false,
    val bright: Boolean = true,
    val writing: Boolean = false,
    val calling: Boolean = false
) : Serializable {
    fun evaluate(): Outcome {
        if (calling) return Outcome("통화 중에는 휴식 제안을 보류해요.")
        if (writing) return Outcome("댓글을 작성하는 동안에는 입력을 방해하지 않아요.")
        val distance = SleepWakeCyclePolicy.circularMinuteDiff(clock, bedtime)
        val duration = watchMinutes * 60_000L
        val cue = Policy.evaluate(
            ambientLux = if (dark) 2f else 200f,
            isOccluded = false,
            bedtimeDistanceMinutes = distance,
            isPastBedtime = false, // evaluate resolves the phase from the signed clock distance.
            isApproachingBedtime = false,
            continuousUsedMs = duration,
            darkAccumulatedMs = if (dark) duration else 0L,
            alreadyTriggeredInSession = false,
            screenBrightness = if (bright) 200 else 50,
            isEveningOrNight = Policy.isEveningOrNightHour(clock / 60)
        )
        return Outcome(cue?.reason ?: "지정한 시각과 시청 시간에서는 사전 개입 조건에 도달하지 않았어요.", cue)
    }
}

internal data class Outcome(val reason: String, val cue: PreInterventionDecision? = null) {
    val title get() = if (cue == null) "개입 없음" else "사전 개입"
}

internal val presets = listOf(
    "밝은 낮" to Scenario(),
    "어두운 방" to Scenario(dark = true),
    "취침 후" to Scenario(clock = 15),
    "댓글 작성" to Scenario(dark = true, writing = true)
)

internal fun clockText(minutes: Int) = String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)
