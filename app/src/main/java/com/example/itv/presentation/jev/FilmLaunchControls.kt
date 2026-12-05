package com.example.itv.presentation.jev

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.itv.composition.CoachingAccess
import com.example.itv.domain.coaching.CharacterIntensity
import com.example.itv.domain.coaching.CoachingTone
import com.example.itv.domain.jev.JevSettings
import com.example.itv.infrastructure.observation.accessibility.WritingGuard

internal data class FilmNumber(val label: String, val value: Int, val range: IntRange, val apply: (Int) -> Unit)

@Composable
internal fun FilmLaunchControls(vm: JevTestViewModel, settings: JevSettings, built: BuiltInterventionTestContext,
    intensity: CharacterIntensity?, tone: CoachingTone, busy: Boolean, onConnection: () -> Unit,
    base: String, setBase: (String) -> Unit, lastPreset: FilmPreset?, applyScene: (FilmPreset) -> Unit, numbers: List<FilmNumber>) {
    val activity = LocalContext.current
    val token by vm.store.tokenConfigured.collectAsState()
    val status by JevFilming.status.collectAsState()
    var choosing by rememberSaveable { mutableStateOf(false) }
    var writing by rememberSaveable { mutableStateOf(false) }
    var calling by rememberSaveable { mutableStateOf(false) }
    var allow by rememberSaveable { mutableStateOf(true) }
    var error by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    val percent = base.toDoubleOrNull()?.takeIf { it in 0.0..100.0 }
    val automatic = intensity == null
    TestSection("현재 입력으로 Jev 판단받기") {
        OutlinedButton(onClick = { choosing = true }, modifier = Modifier.fillMaxWidth()) {
            Text(lastPreset?.let {
                if (automatic) "최근 적용 · ${it.title}" else "최근 적용 · ${it.group.label} · ${it.title}"
            } ?: "일상 촬영 상황 선택 (12개)")
        }
        lastPreset?.let {
            Text(it.description, style = MaterialTheme.typography.bodyLarge)
            val strength = intensity?.let { level -> "강도 ${level.title}" } ?: "${it.group.label} 예상 · 강도 자동 판정"
            Text("${it.target.label} · ${built.simulatedLocalTime} · $strength",
                style = MaterialTheme.typography.labelLarge)
            if (automatic) {
                val priorNotice = if (it.history.gentleShown) "받음" else "없음"
                Text("가정한 이력 · 사전 안내 $priorNotice · 휴식 제안 연속 미루기 ${it.history.consecutiveLater}회",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilmTarget.entries.forEach { target ->
                Button(modifier = Modifier.weight(1f),
                    colors = if (lastPreset == null || lastPreset.target == target) ButtonDefaults.buttonColors()
                        else ButtonDefaults.filledTonalButtonColors(), enabled = !busy && percent != null && settings.collectionConsent && token,
                    onClick = {
                        error = ""
                        val link = target.link(activity)
                        when {
                            link?.component == null -> error = "이 링크를 열 앱이나 브라우저가 없습니다."
                            !WritingGuard.connected -> {
                                error = "ITV 작성 보호 접근성을 켜고 돌아와 다시 눌러 주세요."
                                activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            }
                            allow && !Settings.canDrawOverlays(activity) && !CoachingAccess.notifications(activity) -> {
                                error = "캐릭터를 표시하려면 다른 앱 위에 표시를 허용하세요."
                                activity.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${activity.packageName}")))
                            }
                            allow && CoachingAccess.isNotificationOnly(activity) && !CoachingAccess.notifications(activity) ->
                                error = "알림 전용 코칭을 사용하려면 ITV 알림을 허용하세요."
                            else -> {
                                val runSettings = settings.copy(probabilityThreshold = percent!! / 100, actualIntervention = allow)
                                val input = built.filmingInput(target, link.component!!.packageName, runSettings, writing, calling, tone, previewIntensity = intensity)
                                JevFilming.open(activity, link, input, history = lastPreset?.history.takeIf { automatic })
                            }
                        }
                    }) { Text(target.label) }
            }
        }
        Text("ITV는 시청 시간·재진입·스와이프로 시청 패턴을 살피고, 주변 밝기와 취침 시각을 개입 기준에 반영합니다. 쇼츠나 릴스를 열면 입력한 값으로 Jev 판단을 받아 휴식을 제안할지 결정합니다. 댓글 작성이나 통화 중에는 제안을 보류합니다.")
        OutlinedButton(onClick = { editing = true }) { Text("수치 직접 입력 · 환산 ${"%.1f".format(built.jevContext.continuousMs / 60000.0)}분") }
        OutlinedTextField(base, setBase, label = { Text("이번 실행의 기본 개입 기준 (%)") },
            isError = percent == null, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        FilmToggle("댓글 작성 중", writing) { writing = it }
        FilmToggle("통화 중", calling) { calling = it }
        FilmToggle("기준 충족 시 실제 개입", allow) { allow = it }
        if (!settings.collectionConsent || !token) {
            TextButton(onClick = onConnection) { Text("Jev 연결 설정 · 전송 동의 및 토큰") }
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        if (status.isNotBlank()) Text("최근 실행 · $status")
    }
    if (choosing) {
        AlertDialog(onDismissRequest = { choosing = false }, title = { Text("촬영 상황 선택") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for (group in FilmPresetGroup.entries) {
                    Text(if (automatic) "${group.label} 예상 · ${group.situation}" else group.label, modifier = Modifier.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    filmingPresets.filter { it.group == group }.forEach { preset ->
                        Column(Modifier.fillMaxWidth().clickable {
                            applyScene(preset)
                            writing = preset.writing
                            calling = preset.calling
                            allow = true
                            error = ""
                            choosing = false
                        }.padding(vertical = 8.dp)) {
                            Text(preset.title)
                            Text("${preset.clock} · ${preset.target.label} ${preset.watchMinutes}분",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { choosing = false }) { Text("닫기") } })
    }
    if (editing) FilmNumberDialog(numbers) { editing = false }
}

@Composable
private fun FilmNumberDialog(numbers: List<FilmNumber>, close: () -> Unit) {
    var values by rememberSaveable { mutableStateOf(ArrayList(numbers.map { it.value.toString() })) }
    val valid = numbers.indices.all { values[it].toIntOrNull() in numbers[it].range }
    AlertDialog(onDismissRequest = close, title = { Text("Jev 입력 수치") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            numbers.forEachIndexed { i, field ->
                OutlinedTextField(values[i], { value ->
                    values = ArrayList(values).apply { set(i, value) }
                }, label = { Text(field.label) }, supportingText = { Text("${field.range.first}~${field.range.last}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            }
        }
    }, confirmButton = { TextButton(enabled = valid, onClick = {
        numbers.forEachIndexed { i, field -> field.apply(values[i].toInt()) }
        close()
    }) { Text("적용") } }, dismissButton = { TextButton(onClick = close) { Text("취소") } })
}

@Composable
private fun FilmToggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onCheckedChange = change)
    }
}
