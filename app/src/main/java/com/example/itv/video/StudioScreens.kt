package com.example.itv.video

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
            Caption("시청 시간과 주변 상황을 직접 지정한 뒤 쇼츠나 릴스를 열어 보세요. Jev가 돌려준 확률과 ITV의 보정 기준으로 휴식 제안을 결정해요.")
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
