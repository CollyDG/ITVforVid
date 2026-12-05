package com.example.itv.presentation.jev

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import com.example.itv.domain.coaching.CharacterIntensity
import com.example.itv.domain.coaching.CoachingTone
import com.example.itv.domain.coaching.InterventionReasonResolver
import com.example.itv.domain.jev.*
import com.example.itv.infrastructure.jev.*
import com.example.itv.infrastructure.observation.accessibility.WritingGuard
import com.example.itv.presentation.coaching.CoachingAutoStart
import com.example.itv.presentation.coaching.CoachingMonitorService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

internal enum class FilmTarget(val label: String, val pkg: String, val url: String) {
    SHORTS("YouTube 쇼츠", JevSettings.YOUTUBE, "https://www.youtube.com/shorts/"),
    REELS("Instagram 릴스", JevSettings.INSTAGRAM, "https://www.instagram.com/reels/");

    fun link(context: Context): Intent? {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
        val pm = context.packageManager
        val handlers = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        val default = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        val chosen = handlers.firstOrNull { it.activityInfo.packageName == pkg }
            ?: handlers.firstOrNull { it.activityInfo.packageName == default }
            ?: handlers.firstOrNull() ?: return null
        return intent.setClassName(chosen.activityInfo.packageName, chosen.activityInfo.name)
    }
}

internal data class FilmingInput(
    val target: FilmTarget, val foreground: String, val context: JevContext, val settings: JevSettings,
    val writing: Boolean, val calling: Boolean, val reasons: List<String>,
    val intensity: CharacterIntensity, val tone: CoachingTone
) {
    fun holdReason(probability: Double): String? = when {
        !JevCandidatePolicy.passes(probability, settings, context) -> "확률이 기준 미만"
        !settings.actualIntervention -> "관찰만 선택"
        calling -> "통화 중"
        writing -> "댓글 작성 중"
        else -> null
    }
}

internal fun BuiltInterventionTestContext.filmingInput(
    target: FilmTarget, foreground: String, settings: JevSettings, writing: Boolean, calling: Boolean,
    intensity: CharacterIntensity, tone: CoachingTone
): FilmingInput {
    val frozen = jevContext.copy(
        sessionId = UUID.randomUUID().toString(), packageName = target.pkg, appCategory = "SHORTFORM",
        youtubeWatchMode = if (target == FilmTarget.SHORTS) "SHORTS" else null,
        activityPhase = when { calling -> "IN_CALL"; writing -> "WRITING_COMMENT"; else -> "BROWSING" },
        observedAt = LocalDate.now().atTime(simulatedLocalTime).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    )
    val reasons = InterventionReasonResolver.resolveReasons(true, frozen, frozen.continuousMs, ambient,
        target.label, simulatedLocalTime, categoryDurationsMs)
    return FilmingInput(target, foreground, frozen, settings, writing, calling, reasons, intensity, tone)
}

/** The owning activity and coaching service run in one process, on the main thread. */
internal object JevFilming {
    val status = MutableStateFlow("")
    private var active: FilmingInput? = null
    private var job: Job? = null
    private var finished = false

    fun open(activity: Context, link: Intent, input: FilmingInput) {
        if (active != null) return
        active = input
        finished = false
        status.value = "${input.target.label} · Jev 요청 중"
        try {
            // Keep live automatic offers out of this one manual trial. Restore the saved mode on return.
            activity.stopService(Intent(activity, CoachingMonitorService::class.java))
            CoachingMonitorService.triggerTest(activity, filmingId = input.context.sessionId)
            activity.startActivity(link)
        } catch (e: RuntimeException) {
            status.value = "실행 실패 · ${e.localizedMessage}"
            finish(activity)
        }
    }

    fun finish(context: Context) {
        if (active == null) return
        if (job?.isActive == true && !finished) status.value = "대상 앱에서 돌아와 시연을 종료했어요."
        active = null
        job?.cancel()
        job = null
        context.stopService(Intent(context, CoachingMonitorService::class.java))
        CoachingAutoStart.sync(context)
    }

    fun run(service: CoachingMonitorService, scope: CoroutineScope, id: String) {
        val input = active?.takeIf { it.context.sessionId == id } ?: return
        if (job != null) return
        job = scope.launch {
            val repository = JevRepository.get(service)
            val settings = input.settings
            fun onTarget() = !WritingGuard.inAppForeground && JevObservationHub.foregroundPackage == input.foreground &&
                SystemClock.elapsedRealtime() - JevObservationHub.checkedAt in 0..JevRuntime.FOREGROUND_FRESHNESS_MS
            fun report(text: String) {
                finished = true
                status.value = "${input.target.label} · $text"
                Toast.makeText(service, status.value, Toast.LENGTH_LONG).show()
            }
            try {
                val started = SystemClock.elapsedRealtime()
                val answer = repository.evaluate(input.context, settings, "MANUAL", "FILM_${input.target.name}")
                val threshold = JevCandidatePolicy.effectiveThreshold(settings, input.context)
                val scores = "Jev ${JevPercentFormat.formatRatioPct(answer.probability)}% / 기준 ${JevPercentFormat.formatRatioPct(threshold)}%"
                val remainingMs = settings.resultTtlSeconds * 1000L - (SystemClock.elapsedRealtime() - started)
                val arrived = withTimeoutOrNull(remainingMs) {
                    while (!onTarget()) delay(100)
                    // The observer publishes the package before inspecting its keyboard and focus.
                    val entered = SystemClock.elapsedRealtime()
                    while (onTarget() && WritingGuard.checkedAt < entered) delay(80)
                    onTarget()
                } ?: false
                if (!arrived || repository.store.settings.value.revision != settings.revision) {
                    report("$scores · 표시 취소 (대상 화면 또는 설정 변경)")
                    return@launch
                }
                val hold = input.holdReason(answer.probability)
                if (hold != null) { report("$scores · 개입 없음 ($hold)"); return@launch }
                val blocked = service.showFilmingOffer(input.reasons, input.intensity, input.tone)
                report("$scores · " + (blocked?.let { "개입 보류 ($it)" } ?: "휴식 제안 표시"))
                if (blocked == null) repository.displayed(answer.trial.id)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                report((if (finished) "표시 기록 저장 실패" else "Jev 요청 실패") + " · " + (e.message ?: "연결을 확인해 주세요."))
            } finally {
                // A take can also end via Home/another app, without returning to the editor.
                if (finished && active === input) {
                    delay(4000)
                    while (onTarget() || service.hasFilmingMission()) delay(1000)
                    if (active === input) finish(service)
                }
            }
        }
    }
}
