package com.example.itv.video

import android.app.TimePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.itv.presentation.components.PuppyMascot

internal val Pine = Color(0xFF195245)
internal val Paper = Color(0xFFFAF8F1)
private val Mint = Color(0xFFE1EFE4)
private val Ink = Color(0xFF173D34)
private val Soft = Color(0xFF53655C)
private val Round = RoundedCornerShape(20.dp)

@Composable
private fun Heading(text: String) = Text(text, color = Ink, fontWeight = FontWeight.Bold, fontSize = 22.sp)

@Composable
private fun Caption(text: String) = Text(text, color = Soft, fontSize = 14.sp, lineHeight = 21.sp)

@Composable
internal fun IntroScreen(onStart: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Paper).safeDrawingPadding().padding(horizontal = 20.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Spacer(Modifier.height(2.dp))
            Text("ITV  /  기능 소개", color = Pine, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().clip(Round).background(Pine).padding(20.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("언제 잠깐\n쉬면 좋을까?", color = Color.White, fontSize = 30.sp,
                        lineHeight = 38.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text("숏폼 시청 중의 휴식 코칭", color = Color(0xFFDBE9CC), fontSize = 14.sp)
                }
                PuppyMascot(Modifier.size(84.dp))
            }
            Heading("ITV가 살펴보는 맥락")
            IntroRow("시청 패턴", "앱과 화면 종류, 연속 시청 시간, 영상을 넘기는 빈도를 살펴 과몰입 신호를 찾고 사용 기록을 요약해요.")
            IntroRow("주변 환경", "조도 센서와 화면 밝기를 함께 봐요. 어두운 곳에서 밝은 화면을 오래 보면 눈을 쉬도록 제안해요.")
            IntroRow("생활 리듬", "사용 시각을 목표·추정 취침 시각과 비교해 취침 준비나 취침 지연을 안내해요.")
            IntroRow("방해를 피할 순간", "통화나 텍스트 입력 중에는 휴식 제안을 미뤄요.")
            IntroRow("휴식과 돌아보기", "캐릭터가 휴식 미션을 제안해요. 사용 캘린더와 주간 리포트에서는 시청 습관의 변화를 돌아볼 수 있어요.")
            Caption("이번 시연에서는 센서와 사용 기록 대신 직접 정한 값으로 숏폼 진입 시점의 사전 개입을 재현해요.")
            Spacer(Modifier.height(2.dp))
        }
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).height(50.dp)) {
            Text("상황 설정하기")
        }
    }
}

@Composable
private fun IntroRow(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = Pine, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Caption(body)
        HorizontalDivider(Modifier.padding(top = 7.dp), color = Color(0xFFDCDED4))
    }
}

@Composable
internal fun ControlsScreen(scene: Scenario, update: (Scenario) -> Unit, sample: Boolean,
    setSample: (Boolean) -> Unit, open: (Destination) -> Unit, back: () -> Unit) {
    var editDuration by rememberSaveable { mutableStateOf(false) }
    val outcome = scene.evaluate()
    Column(Modifier.fillMaxSize().background(Paper).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Heading("상황 설정")
            Spacer(Modifier.weight(1f))
            TextButton(onClick = back) { Text("기능 소개") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Caption("장면을 고른 뒤 조건을 바꿔 보세요.")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                presets.forEach { (name, preset) ->
                    FilterChip(selected = scene == preset, onClick = { update(preset) }, label = { Text(name) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClockField("가상 시각", scene.clock, Modifier.weight(1f)) { update(scene.copy(clock = it)) }
                ClockField("목표 취침", scene.bedtime, Modifier.weight(1f)) { update(scene.copy(bedtime = it)) }
            }
            Row(Modifier.fillMaxWidth().clip(Round).background(Color.White)
                .clickable { editDuration = true }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("연속 시청 시간", Modifier.weight(1f), color = Ink)
                Text("${scene.watchMinutes}분  변경", color = Pine, fontWeight = FontWeight.Bold)
            }
            Toggle("어두운 방", if (scene.dark) "시청 내내 2 lx" else "시청 내내 200 lx", scene.dark) { update(scene.copy(dark = it)) }
            Toggle("밝은 화면", if (scene.bright) "밝기 200 / 255" else "밝기 50 / 255", scene.bright) { update(scene.copy(bright = it)) }
            Toggle("댓글 작성 중", null, scene.writing) { update(scene.copy(writing = it)) }
            Toggle("통화 중", null, scene.calling) { update(scene.copy(calling = it)) }
            Spacer(Modifier.height(4.dp))
        }
        Column(Modifier.fillMaxWidth().background(Mint).padding(horizontal = 18.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("예상 결과  ·  ${outcome.title}", color = Pine, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Caption(outcome.reason)
            Toggle("촬영용 샘플 화면", if (sample) "기기 안에서 재현" else "설치된 앱 또는 웹 열기", sample, setSample)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Destination.entries.forEach { target ->
                    Button(onClick = { open(target) }, modifier = Modifier.weight(1f)) { Text(target.label, maxLines = 1) }
                }
            }
        }
    }
    if (editDuration) {
        var value by rememberSaveable { mutableStateOf(scene.watchMinutes.toString()) }
        val minutes = value.toIntOrNull()?.takeIf { it in 0..1440 }
        AlertDialog(onDismissRequest = { editDuration = false }, title = { Text("연속 시청 시간") },
            text = { OutlinedTextField(value, { if (it.length <= 4 && it.all(Char::isDigit)) value = it },
                singleLine = true, label = { Text("0~1440분") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)) },
            confirmButton = { TextButton(enabled = minutes != null, onClick = {
                minutes?.let { update(scene.copy(watchMinutes = it)) }; editDuration = false
            }) { Text("적용") } }, dismissButton = { TextButton(onClick = { editDuration = false }) { Text("취소") } })
    }
}

@Composable
private fun ClockField(label: String, value: Int, modifier: Modifier, onChange: (Int) -> Unit) {
    val context = LocalContext.current
    Column(modifier.clip(Round).background(Mint).clickable {
        TimePickerDialog(context, { _, h, m -> onChange(h * 60 + m) }, value / 60, value % 60, true).show()
    }.padding(14.dp)) {
        Caption(label)
        Text(clockText(value), color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Toggle(title: String, detail: String?, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = change)
        .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontWeight = FontWeight.Medium)
            if (detail != null) Text(detail, color = Soft, fontSize = 12.sp, lineHeight = 15.sp)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
