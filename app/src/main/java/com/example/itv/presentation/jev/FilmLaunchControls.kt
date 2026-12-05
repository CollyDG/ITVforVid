package com.example.itv.presentation.jev

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import com.example.itv.domain.jev.JevPercentFormat
import com.example.itv.domain.jev.JevSettings
import com.example.itv.infrastructure.observation.accessibility.WritingGuard

internal data class FilmNumber(val label: String, val value: Int, val range: IntRange, val apply: (Int) -> Unit)

@Composable
internal fun FilmLaunchControls(vm: JevTestViewModel, settings: JevSettings, built: BuiltInterventionTestContext,
    intensity: CharacterIntensity, tone: CoachingTone, busy: Boolean, onConnection: () -> Unit,
    onIntensityChange: (CharacterIntensity) -> Unit, numbers: List<FilmNumber>) {
    val activity = LocalContext.current
    val token by vm.store.tokenConfigured.collectAsState()
    val status by JevFilming.status.collectAsState()
    var base by rememberSaveable(settings.probabilityThreshold) {
        mutableStateOf(JevPercentFormat.formatRatioPct(settings.probabilityThreshold))
    }
    var writing by rememberSaveable { mutableStateOf(false) }
    var calling by rememberSaveable { mutableStateOf(false) }
    var allow by rememberSaveable { mutableStateOf(true) }
    var error by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    val percent = base.toDoubleOrNull()?.takeIf { it in 0.0..100.0 }
    TestSection("현재 입력으로 Jev 판단받기") {
        Text("Jev가 휴식 제안을 승인하면 선택한 강도로 캐릭터를 표시합니다.")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CharacterIntensity.entries.forEach { choice ->
                val label = when (choice) {
                    CharacterIntensity.GENTLE -> "약한 개입"
                    CharacterIntensity.NORMAL -> "일반 개입"
                    CharacterIntensity.STRONG -> "강한 개입"
                }
                FilterChip(selected = choice == intensity, onClick = { onIntensityChange(choice) },
                    label = { Text(label) })
            }
        }
        OutlinedButton(onClick = { editing = true }) { Text("수치 직접 입력 · 환산 ${"%.1f".format(built.jevContext.continuousMs / 60000.0)}분") }
        OutlinedTextField(base, { base = it }, label = { Text("이번 실행의 기본 개입 기준 (%)") },
            isError = percent == null, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        FilmToggle("댓글 작성 중", writing) { writing = it }
        FilmToggle("통화 중", calling) { calling = it }
        FilmToggle("기준 충족 시 실제 개입", allow) { allow = it }
        if (!settings.collectionConsent || !token) {
            TextButton(onClick = onConnection) { Text("Jev 연결 설정 · 전송 동의 및 토큰") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilmTarget.entries.forEach { target ->
                Button(modifier = Modifier.weight(1f), enabled = !busy && percent != null && settings.collectionConsent && token,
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
                                val input = built.filmingInput(target, link.component!!.packageName, runSettings, writing, calling, intensity, tone)
                                JevFilming.open(activity, link, input)
                            }
                        }
                    }) { Text(target.label) }
            }
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        if (status.isNotBlank()) Text("최근 실행 · $status")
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
