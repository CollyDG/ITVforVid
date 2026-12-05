package com.example.itv.presentation.jev

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import com.example.itv.domain.coaching.CharacterIntensity
import com.example.itv.domain.coaching.CharacterEscalationTracker
import com.example.itv.domain.coaching.ContextualPreInterventionPolicy
import com.example.itv.domain.coaching.PreInterventionDecision
import com.example.itv.domain.coaching.CoachingTone
import com.example.itv.domain.coaching.InterventionReasonResolver
import com.example.itv.domain.jev.*
import com.example.itv.infrastructure.jev.*
import com.example.itv.infrastructure.observation.BedtimePhase
import com.example.itv.infrastructure.observation.accessibility.WritingGuard
import com.example.itv.presentation.coaching.CoachingAutoStart
import com.example.itv.presentation.coaching.CoachingMonitorService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

internal enum class FilmTarget(val label: String, val pkg: String, val url: String) {
    SHORTS("YouTube 쇼츠", JevSettings.YOUTUBE, "https://www.youtube.com/shorts/"),
    REELS("Instagram 릴스", JevSettings.INSTAGRAM, "https://www.instagram.com/reels/");

    fun link(context: Context): Intent? {
        val pm = context.packageManager
        if (this == REELS) {
            val reelsHome = Intent(Intent.ACTION_VIEW, Uri.parse("instagram://reels_home"))
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .setPackage(pkg)
            val native = pm.resolveActivity(reelsHome, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
            if (native?.packageName == pkg) return reelsHome.setClassName(pkg, native.name)
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
        val handlers = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).filterNot {
            // Instagram can consume its HTTPS link but land on the home feed.
            this == REELS && it.activityInfo.packageName == pkg
        }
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
    val gentle: PreInterventionDecision?, val tone: CoachingTone, val previewIntensity: CharacterIntensity? = null
) {
    fun holdReason(): String? = when {
        !settings.actualIntervention -> "관찰만 선택"
        calling -> "통화 중"
        writing -> "댓글 작성 중"
        else -> null
    }
}

internal fun BuiltInterventionTestContext.filmingInput(
    target: FilmTarget, foreground: String, settings: JevSettings, writing: Boolean, calling: Boolean,
    tone: CoachingTone, previewIntensity: CharacterIntensity? = null
): FilmingInput {
    val frozen = jevContext.copy(
        sessionId = UUID.randomUUID().toString(), packageName = target.pkg, appCategory = "SHORTFORM",
        youtubeWatchMode = if (target == FilmTarget.SHORTS) "SHORTS" else null,
        activityPhase = when { calling -> "IN_CALL"; writing -> "WRITING_COMMENT"; else -> "BROWSING" }
    )
    val reasons = InterventionReasonResolver.resolveReasons(true, frozen, frozen.continuousMs, ambient,
        target.label, simulatedLocalTime, categoryDurationsMs)
    val distance = frozen.bedtimeDistanceMinutes
    // A prepared take models a constant ambient light level over the entered usage time.
    val gentle = ContextualPreInterventionPolicy.evaluate(
        ambientLux = frozen.ambientLux, isOccluded = ambient.isOccluded,
        bedtimeDistanceMinutes = distance,
        isPastBedtime = ambient.bedtimePhase == BedtimePhase.PAST_BEDTIME,
        isApproachingBedtime = ambient.bedtimePhase == BedtimePhase.APPROACHING,
        continuousUsedMs = frozen.continuousMs,
        darkAccumulatedMs = if (frozen.isEffectiveDarkRoom == true) frozen.continuousMs else 0L,
        alreadyTriggeredInSession = false, screenBrightness = frozen.screenBrightness,
        isEveningOrNight = ContextualPreInterventionPolicy.isEveningOrNightHour(simulatedLocalTime.hour)
    )
    return FilmingInput(target, foreground, frozen, settings, writing, calling, reasons, gentle, tone, previewIntensity)
}

internal data class FilmingHistory(val gentleShown: Boolean = false, val consecutiveLater: Int = 0)

internal class FilmingSession(history: FilmingHistory = FilmingHistory()) {
    val escalation = CharacterEscalationTracker()
    private var gentleShown = history.gentleShown

    init {
        repeat(history.consecutiveLater) { escalation.recordResistance() }
    }

    fun intensity(input: FilmingInput, probability: Double): CharacterIntensity? = when {
        input.holdReason() != null -> null
        input.previewIntensity != null ->
            input.previewIntensity.takeIf { JevCandidatePolicy.passes(probability, input.settings, input.context) }
        !gentleShown && input.gentle != null -> CharacterIntensity.GENTLE
        JevCandidatePolicy.passes(probability, input.settings, input.context) ->
            escalation.resolveEffectiveIntensity(CharacterIntensity.NORMAL)
        else -> null
    }

    fun shown(intensity: CharacterIntensity) {
        if (intensity == CharacterIntensity.GENTLE) gentleShown = true
    }

    fun reset() {
        gentleShown = false
        escalation.reset()
    }
}

/** The owning activity and coaching service run in one process, on the main thread. */
internal object JevFilming {
    val status = MutableStateFlow("")
    val session = FilmingSession()
    private var takeSession = session
    private var active: FilmingInput? = null
    private var job: Job? = null
    private var finished = false

    fun automaticSession(id: String): FilmingSession? = takeSession.takeIf {
        active?.let { it.context.sessionId == id && it.previewIntensity == null } == true
    }

    fun open(activity: Context, link: Intent, input: FilmingInput, history: FilmingHistory? = null) {
        if (active != null) return
        active = input
        // Each preset replays its own starting history, including on a retake.
        takeSession = history?.let(::FilmingSession) ?: session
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
        takeSession = session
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
            launch {
                try {
                    showFilmingScenePreview(input, service, ::onTarget)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: RuntimeException) {
                    if (onTarget()) Toast.makeText(service,
                        if (input.calling) "시연용 통화창을 표시할 수 없어요." else "영상의 댓글 버튼을 눌러 주세요.",
                        Toast.LENGTH_LONG).show()
                }
            }
            try {
                val started = SystemClock.elapsedRealtime()
                val answer = repository.evaluateScene(input.context, settings, "FILM_${input.target.name}")
                val threshold = JevCandidatePolicy.effectiveThreshold(settings, input.context)
                val scores = "Jev ${JevPercentFormat.formatRatioPct(answer.probability)}% / 기준 ${JevPercentFormat.formatRatioPct(threshold)}%"
                val remainingMs = settings.resultTtlSeconds * 1000L - (SystemClock.elapsedRealtime() - started)
                val arrived = withTimeoutOrNull(remainingMs) {
                    while (!onTarget()) delay(100)
                    // The observer publishes the package before inspecting its keyboard and focus.
                    val entered = SystemClock.elapsedRealtime()
                    while (onTarget() && WritingGuard.checkedAt < entered) delay(80)
                    // Android can publish the new package before its application window is available.
                    if (input.holdReason() == null) withTimeoutOrNull(2_000) {
                        while (onTarget() && WritingGuard.blockReason()?.contains("확인 불가") == true) delay(100)
                    }
                    onTarget()
                } ?: false
                if (!arrived || repository.store.settings.value.revision != settings.revision) {
                    report("$scores · 표시 취소 (대상 화면 또는 설정 변경)")
                    return@launch
                }
                val hold = input.holdReason()
                if (hold != null) { report("$scores · 개입 없음 ($hold)"); return@launch }
                val intensity = takeSession.intensity(input, answer.probability)
                if (intensity == null) { report("$scores · 개입 없음 (확률이 기준 미만)"); return@launch }
                val blocked = service.showFilmingOffer(input, intensity)
                if (blocked != null) { report("$scores · 개입 보류 ($blocked)"); return@launch }
                if (input.previewIntensity == null) takeSession.shown(intensity)
                val label = when (intensity) {
                    CharacterIntensity.GENTLE -> "약한 사전 안내"
                    CharacterIntensity.NORMAL -> "일반 휴식 제안"
                    CharacterIntensity.STRONG -> "강한 휴식 제안"
                }
                report("$scores · $label 표시")
                repository.displayed(answer.trial.id)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                report((if (finished) "표시 기록 저장 실패" else "Jev 요청 실패") + " · " + (e.message ?: "연결을 확인해 주세요."))
            } finally {
                // A take can also end via Home/another app, without returning to the editor.
                if (finished && active === input) {
                    delay(4000)
                    while (service.keepFilmingMissionActive(input.foreground) || onTarget()) delay(1000)
                    if (active === input) finish(service)
                }
            }
        }
    }
}
