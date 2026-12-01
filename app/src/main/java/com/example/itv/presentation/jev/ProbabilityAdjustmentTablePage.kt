package com.example.itv.presentation.jev

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvLine

private data class PolicyTableRow(
    val condition: String,
    val value: String,
    val note: String = "",
    val accent: PolicyRowAccent = PolicyRowAccent.NEUTRAL
)

private enum class PolicyRowAccent {
    NEUTRAL,
    SENSITIVE, // 기준 확률 하향(-%p) / 경고·강화
    RELAXED,   // 기준 확률 상향(+%p) / 완화
    CUTOFF     // 커트라인 / 핵심 기준
}

@Composable
internal fun ProbabilityAdjustmentTablePage() {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TestSection("확률 조정 · 취침 3분기 기준표 (전체 커트라인)") {
            Text(
                text = "실시간 측정값이 아니라 앱 내부 정책에 정의된 동적 확률 보정 공식과 취침 3분기 판정 커트라인 전체 표입니다.\n" +
                    "• 음수(-%p): 개입 기준 확률을 낮춰 더 민감하게 개입\n" +
                    "• 양수(+%p): 개입 기준 확률을 높여 개입을 완화",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 1. 전체 확률 보정 요약
            PolicyTableSection(
                title = "1. 동적 확률 보정 전체 요약",
                subtitle = "기본 기준 확률(설정값, 기본 75%) + 5개 항목 합산 → 최종 유효 기준 확률",
                headers = Triple("보정 항목", "보정 범위", "적용 조건 / 비고"),
                rows = listOf(
                    PolicyTableRow("① 세션 과몰입", "+10%p ~ -10%p", "개인 평균 세션 대비 0.5배 ~ 1.5배 선형", PolicyRowAccent.NEUTRAL),
                    PolicyTableRow("② 스와이프 과열", "0%p ~ -10%p", "숏폼 화면 전용 (쇼츠·릴스 · 5 SPM 초과)", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("③ 취침 환경 · 조도", "-30%p ~ +15%p", "권장 취침 3구간 · 조도 · 화면 밝기 · 센서 가림 제외", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("④ 연속 시청 피로", "0%p ~ -4%p", "등가 연속 사용 15분 ~ 45분+ 선형", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("⑤ 롱폼 전환 · 누적 스와이프", "0%p ~ -10%p", "롱폼 전환(2회+) + 숏폼 누적(11회+) 합산 상한", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("총 보정 합계 제한", "-40%p ~ +25%p", "5개 항목 합산 클램프", PolicyRowAccent.CUTOFF),
                    PolicyTableRow("최종 유효 기준 확률", "15% ~ 95%", "기본 기준 + 총 보정 최종 클램프", PolicyRowAccent.CUTOFF)
                )
            )

            // 2. 취침 3분기 케어 판정 점수표 (100% 만점 · 커트라인 60%)
            PolicyTableSection(
                title = "2. 취침 3분기 케어 판정표 (커트라인 60%)",
                subtitle = "LightAndBrightnessTracker.bedtimeScore (0~100%) + CoachingMonitorService 발동 게이트",
                headers = Triple("판정 요소", "배점 / 조건", "세부 기준"),
                rows = listOf(
                    PolicyTableRow("시간대 — 취침 진입·경과", "+40%", "권장 취침 시작(예: 23:00) ~ +6시간", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("시간대 — 취침 1시간 전", "+30%", "권장 취침 시작 60분 전 ~ 1분 전", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("시간대 — 일상 활동", "0%", "그 외 시간대 또는 수면 완료 후 기상 시", PolicyRowAccent.NEUTRAL),
                    PolicyTableRow("암실 조도 — 완전 암실", "+30%", "실질 암실 & 비그림자 상태 · ≤ 3 lx", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("암실 조도 — 어두운 방", "+25%", "실질 암실 & 비그림자 상태 · 4 ~ 8 lx", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("암실 조도 — 그림자·밝음", "0%", "8 lx 초과 또는 10분 내 25 lx+ 그림자 의심", PolicyRowAccent.RELAXED),
                    PolicyTableRow("파지 자세 (누움)", "+15%", "중력 센서 기준 누운 자세(LYING_DOWN)", PolicyRowAccent.NEUTRAL),
                    PolicyTableRow("정지 / 충전 / Wi-Fi", "각 +5%", "정지(+5%) · 충전 중(+5%) · Wi-Fi(+5%) = 최대 +15%", PolicyRowAccent.NEUTRAL),
                    PolicyTableRow("필수 통과 조건 (4가지 AND)", "60% 이상", "①실질 암실 ②그림자 아님 ③취침 시간대 ④점수 ≥ 60%", PolicyRowAccent.CUTOFF),
                    PolicyTableRow("취침 1시간 전 전환 조건", "연속 30분+", "취침 전 구간은 어두운 방 30분+(테스트 30초) 시 3분기 전환", PolicyRowAccent.CUTOFF),
                    PolicyTableRow("사전 개입 선행 → 유예", "2분 유예", "미발동 세션은 약한 사전 개입 먼저 표시 후 2분(테스트 15초) 대기", PolicyRowAccent.CUTOFF),
                    PolicyTableRow("10분 미루기 화면 보호", "흑백 / 블루라이트", "마감 +15분+ 또는 연속 30분+ 또는 초과폭 10%p+ → 흑백, 미만 → 블루라이트", PolicyRowAccent.NEUTRAL)
                )
            )

            // 3-A. 취침 시간별 보정표 (권장 취침 연동)
            PolicyTableSection(
                title = "3-A. 취침 시간별 보정 — 권장 취침 연동 (예: 23:00~00:00)",
                subtitle = "권장 구간 폭 기본 60분(30~120분) · 완전암실(≤5lx·어두운 화면)과 일반 실내(비암실·밝음 활성점수 < 0.25) 보정",
                headers = Triple("시간 구간 (23:00~00:00 예)", "가중치 / 암실 최대", "일반 실내 단독 보정"),
                rows = listOf(
                    PolicyTableRow("3~2시간 전 (20:00~21:00)", "0.00→0.35 · 0→-5.3%p", "0%p", PolicyRowAccent.NEUTRAL),
                    PolicyTableRow("2~1시간 전 (21:00~22:00)", "0.35→0.55 · -5.3→-8.3%p", "-1.5%p → -3.0%p", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("1~0시간 전 (22:00~23:00)", "0.55→0.75 · -8.3→-11.3%p", "-3.5%p → -6.0%p", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("권장 구간 안 (23:00~00:00)", "0.75→1.00 · -15→-25%p", "-6.0%p → -9.0%p", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("마감 초과 (00:00~00:30+)", "1.00 · -25→-30%p", "-9.0%p → -12.0%p", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("새벽 완화 (+4~6시간)", "1.00→0.30 · 점진 완화", "0%p (240분 이후 종료)", PolicyRowAccent.NEUTRAL)
                )
            )

            // 3-B. 취침 시간별 보정표 (권장 없음 · 평소 추정 취침 폴백)
            PolicyTableSection(
                title = "3-B. 취침 시간별 보정 — 평소 추정 취침 단독 (폴백)",
                subtitle = "권장 취침 시간대가 산출되지 않았을 때 단일 취침 시각 기준으로 적용",
                headers = Triple("기준 시각 대비 거리", "가중치 (bedtimeWeight)", "완전암실 최대 보정"),
                rows = listOf(
                    PolicyTableRow("4~3시간 전 (-240 ~ -180분)", "0.00 → 0.70", "0%p → -10.5%p", PolicyRowAccent.NEUTRAL),
                    PolicyTableRow("3~1시간 전 (-180 ~ -60분)", "0.70 → 1.00", "-10.5%p → -15.0%p", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("1~0시간 전 (-60 ~ -1분)", "1.00", "-15.0%p", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("취침 경과 (0 ~ +30분+)", "1.00", "-25.0%p → -30.0%p", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("새벽 완화 (+241 ~ +360분)", "1.00 → 0.30", "점진 완화", PolicyRowAccent.NEUTRAL)
                )
            )

            // 3-C. 조도 · 화면 밝기 · 그림자 가드 통합 커트라인
            PolicyTableSection(
                title = "3-C. 조도(lx) · 밝기 · 그림자 가드 통합 커트라인",
                subtitle = "사전 개입 · Jev 확률 보정 · 급암실 이벤트 · 주 개입 말풍선 · 취침 3분기 전체 단일 기준",
                headers = Triple("환경 / 조도 기준", "적용 값 / 컷", "적용 대상 및 설명"),
                rows = listOf(
                    PolicyTableRow("주간 실질 암실 (07~20시)", "≤ 3 lx (소등 3분)", "비취침 · 비누움 (4~19 lx 머리/책상 그림자 차단)", PolicyRowAccent.CUTOFF),
                    PolicyTableRow("저녁·야간 실질 암실 (20~07시)", "≤ 6 lx (소등 1분)", "비취침 · 비누움 (어두운 방 화면 반사광 수용)", PolicyRowAccent.CUTOFF),
                    PolicyTableRow("취침 시간대 · 누운 자세", "≤ 8 lx (소등 45초)", "취침 1시간 전/구간/경과 또는 누운 자세 상한", PolicyRowAccent.CUTOFF),
                    PolicyTableRow("그림자 가드 (최근 10분)", "최근 ≥ 25 lx 이력", "밝은 실내 이력이 있으면 일시 저조도(예: 17 lx)를 전 모듈 암실 제외", PolicyRowAccent.CUTOFF),
                    PolicyTableRow("통합 암실 강도 (≤ 5 lx)", "암실 강도 100%", "실질 암실 통과 시 Jev 보정·사유 점수 최대치 적용", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("통합 암실 강도 (5 ~ 8 lx)", "100% → 65% 선형", "취침·누움 실질 암실 구간 (8 lx 초과는 일반 모드 0%)", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("중립 실내 (9 ~ 40 lx)", "0% (중립)", "암실 감점·밝음 완화 모두 0 (권장 취침 시간 단독 보정만 적용)", PolicyRowAccent.NEUTRAL),
                    PolicyTableRow("밝은 환경 (40 ~ 200+ lx)", "최대 +15%p 완화", "주간/밝은 실내 완화 (권장 마감 초과는 +5%p 상한)", PolicyRowAccent.RELAXED),
                    PolicyTableRow("화면 밝기 어두움 / 밝음 경계", "≤ 75 / > 75 (0~255)", "전 모듈 공통 (≤75 암실 계수 1.0배 · 125+ 0.75배)", PolicyRowAccent.CUTOFF),
                    PolicyTableRow("근접 센서 가림", "근접 & ≤ 10 lx", "손·이불·주머니 가림 → 전 모듈 암실·보정 제외(0%p)", PolicyRowAccent.CUTOFF)
                )
            )

            // 4. 세션 과몰입 보정표
            PolicyTableSection(
                title = "4. 세션 과몰입 보정 (+10%p ~ -10%p)",
                subtitle = "현재 세션 시간 ÷ 개인 평균 세션 시간 (0.5배 ~ 1.5배 구간 선형 보간)",
                headers = Triple("개인 평균 대비 배수", "확률 보정", "비고"),
                rows = listOf(
                    PolicyTableRow("0.5배 이하 (50% 이하)", "+10.0%p", "짧은 사용 → 개입 기준 완화", PolicyRowAccent.RELAXED),
                    PolicyTableRow("0.75배 (75%)", "+5.0%p", "평균 미만 사용", PolicyRowAccent.RELAXED),
                    PolicyTableRow("1.0배 (100%)", "0.0%p", "개인 평균과 동일", PolicyRowAccent.NEUTRAL),
                    PolicyTableRow("1.25배 (125%)", "-5.0%p", "후보 사유 PERSONAL_SESSION_EXCEEDED 활성화", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("1.5배 이상 (150%+)", "-10.0%p", "최대 민감화 클램프", PolicyRowAccent.SENSITIVE)
                )
            )

            // 5. 스와이프 과열 보정표
            PolicyTableSection(
                title = "5. 스와이프 과열 보정 (0%p ~ -10%p · 숏폼 전용)",
                subtitle = "유튜브 쇼츠 · 인스타 릴스 화면에서만 적용 (롱폼·피드·일반 앱 0%p)",
                headers = Triple("스와이프 지표", "확률 보정", "비고"),
                rows = listOf(
                    PolicyTableRow("≤ 5.0 SPM & 스트릭 < 2", "0.0%p", "안정 탐색 구간", PolicyRowAccent.NEUTRAL),
                    PolicyTableRow("7.5 SPM", "-2.0%p", "5~15 SPM 선형 보간 구간", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("10.0 SPM", "-4.0%p", "스트릭 3회+ 동반 시 과열 판정", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("15.0 SPM 이상", "-8.0%p", "SPM 기본 보정 상한", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("빠른 연속 스트릭 (3회 / 4회+)", "-1.0%p / -2.0%p", "SPM 보정에 추가 (총합 -10%p 상한)", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("가속도 보너스 (≥ +2.0 SPM/m)", "-1.0%p", "스트릭 < 3일 때 보조 가점", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("과열 후보 사유 기준", "RAPID_SWIPE", "(스트릭≥3 & SPM≥10) 또는 (SPM≥12 & 가속≥3)", PolicyRowAccent.CUTOFF)
                )
            )

            // 6. 연속 시청 피로 & 등가 환산
            PolicyTableSection(
                title = "6. 연속 시청 피로 누적 (0%p ~ -4%p) & 시간 환산",
                subtitle = "등가 연속 사용 시간 기준 선형 보간 · 3분 자연 휴식 시 초기화",
                headers = Triple("구간 / 앱 유형", "보정 / 환산 비율", "비고"),
                rows = listOf(
                    PolicyTableRow("등가 연속 15분 미만", "0.0%p", "정상 집중 구간", PolicyRowAccent.NEUTRAL),
                    PolicyTableRow("등가 연속 15 ~ 30분", "0.0%p → -2.0%p", "선형 증가 (전두엽 피로 도입)", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("등가 연속 30 ~ 45분+", "-2.0%p → -4.0%p", "30분+ CONTINUOUS_FATIGUE 사유 추가", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("숏폼 (쇼츠 · 릴스)", "1 : 1 환산", "실사용 1분 = 등가 1분", PolicyRowAccent.CUTOFF),
                    PolicyTableRow("피드 · SNS · 게임", "1 : 2 환산", "실사용 2분 = 등가 1분", PolicyRowAccent.NEUTRAL),
                    PolicyTableRow("롱폼 영상 · 일반 앱", "1 : 3 환산", "실사용 3분 = 등가 1분", PolicyRowAccent.NEUTRAL)
                )
            )

            // 7. 롱폼 전환 & 숏폼 누적 스와이프
            PolicyTableSection(
                title = "7. 롱폼 연속 전환 · 숏폼 누적 스와이프 (합산 최대 -10%p)",
                subtitle = "3분 자연 휴식까지 유지되는 세션 통합 지표",
                headers = Triple("전환 / 누적 횟수", "확률 보정", "비고"),
                rows = listOf(
                    PolicyTableRow("롱폼 전환 0 ~ 1회", "0.0%p", "단발 시청 / 탐색", PolicyRowAccent.NEUTRAL),
                    PolicyTableRow("롱폼 전환 2 / 3 / 4회", "-2.5 / -5.0 / -7.5%p", "1회당 -2.5%p (3회+ LONGFORM_BINGE_CHAIN)", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("롱폼 전환 5회 이상", "-10.0%p", "최대 상한 도달", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("숏폼 누적 0 ~ 10회", "0.0%p", "가벼운 탐색", PolicyRowAccent.NEUTRAL),
                    PolicyTableRow("숏폼 누적 20 / 30 / 40회", "-2.5 / -5.0 / -7.5%p", "10회당 -2.5%p (30회+ SHORTFORM_SWIPE_COUNT)", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("숏폼 누적 50회 이상", "-10.0%p", "롱폼+숏폼 합산 상한 -10.0%p", PolicyRowAccent.SENSITIVE)
                )
            )

            // 8. 동적 재평가 간격표
            PolicyTableSection(
                title = "8. 동적 재평가 간격표 (기준 확률 − 현재 확률 격차)",
                subtitle = "기준 미달 시 다음 Jev 요청까지 대기하는 등가 시청 시간",
                headers = Triple("확률 격차 (기준 − 현재)", "숏폼 간격", "롱폼 · 일반 간격 (실사용)"),
                rows = listOf(
                    PolicyTableRow("0%p 이하 (기준 도달)", "30초", "60초 (약 3분)", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("0 ~ 15%p (근접)", "30 → 90초", "60 → 120초 (3~6분)", PolicyRowAccent.SENSITIVE),
                    PolicyTableRow("15 ~ 30%p (중간)", "90 → 210초", "120 → 240초 (6~12분)", PolicyRowAccent.NEUTRAL),
                    PolicyTableRow("30 ~ 50%p+ (원거리)", "210 → 360초", "240 → 360초 (12~18분)", PolicyRowAccent.RELAXED)
                )
            )
        }
    }
}

@Composable
private fun PolicyTableSection(
    title: String,
    subtitle: String,
    headers: Triple<String, String, String>,
    rows: List<PolicyTableRow>
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ItvLine)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ItvGreen.copy(alpha = 0.08f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ItvGreen
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Table Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = headers.first,
                    modifier = Modifier.weight(1.25f),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = headers.second,
                    modifier = Modifier.weight(0.95f).padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = headers.third,
                    modifier = Modifier.weight(1.3f),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            rows.forEachIndexed { idx, row ->
                HorizontalDivider(color = ItvLine.copy(alpha = 0.6f))
                val rowBg = when {
                    row.accent == PolicyRowAccent.CUTOFF -> Color(0xFFFEF3C7).copy(alpha = 0.35f)
                    idx % 2 == 1 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                    else -> Color.Transparent
                }
                val valueColor = when (row.accent) {
                    PolicyRowAccent.SENSITIVE -> Color(0xFFB91C1C)
                    PolicyRowAccent.RELAXED -> Color(0xFF1D4ED8)
                    PolicyRowAccent.CUTOFF -> Color(0xFF92400E)
                    PolicyRowAccent.NEUTRAL -> MaterialTheme.colorScheme.onSurface
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(rowBg)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = row.condition,
                        modifier = Modifier.weight(1.25f),
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        fontWeight = if (row.accent == PolicyRowAccent.CUTOFF) FontWeight.Bold else FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = row.value,
                        modifier = Modifier.weight(0.95f).padding(horizontal = 4.dp),
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = valueColor
                    )
                    Text(
                        text = row.note,
                        modifier = Modifier.weight(1.3f),
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
