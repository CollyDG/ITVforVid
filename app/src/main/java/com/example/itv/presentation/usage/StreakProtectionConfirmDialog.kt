package com.example.itv.presentation.usage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.itv.domain.reward.StreakBreakPromptState
import com.example.itv.domain.reward.StreakProtectionSource
import com.example.itv.presentation.components.DogChewIcon
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvLine
import com.example.itv.presentation.components.LocalDarkTheme

/**
 * 아침 첫 도장에서 슬픔·화남·아픔 스탬프로 기존 스트릭이 끊길 때 띄우는 강아지 껌 선택 다이얼로그.
 * 강아지 껌 1개(또는 포인트)를 건네면 캐릭터가 이번 한 번만 눈감아 주고 연속 스트릭을 이어갑니다.
 */
@Composable
internal fun StreakProtectionConfirmDialog(
    state: StreakBreakPromptState,
    character: StampCharacterSpec = StampCharacterRegistry.default,
    onConfirmProtect: (StreakProtectionSource) -> Unit,
    onDeclineBreak: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE4ECE6) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)
    val chewAccent = if (isDark) Color(0xFFF0B866) else Color(0xFFA6631B)
    val pointAccent = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
    val flameAccent = if (isDark) Color(0xFFFFB770) else Color(0xFFC2410C)

    val hasChew = state.availableShields > 0
    val canUsePoints = !hasChew && state.availablePoints >= state.pointCost
    val context = androidx.compose.ui.platform.LocalContext.current
    val currentLevel = remember { com.example.itv.infrastructure.reward.UserRewardStore.getReward(context).currentLevel }
    val maxChews = com.example.itv.domain.reward.LevelRewardPolicy.maxDogChewsForLevel(currentLevel)
    val accentColor = if (hasChew) chewAccent else pointAccent

    com.example.itv.presentation.components.PauseSeasonalMotionWhileActive()

    Dialog(
        onDismissRequest = onDeclineBreak,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            shape = RoundedCornerShape(24.dp),
            color = ItvCardSurface,
            border = BorderStroke(1.8.dp, ItvInkBorder),
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. 스탬프
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = if (isDark) 0.14f else 0.10f)),
                    contentAlignment = Alignment.Center
                ) {
                    DailyHealthStampBadge(
                        tier = state.tier,
                        size = 86.dp,
                        character = character
                    )
                }

                // 2. 몇일 연속 스트릭인지 + 강아지 껌 안내 문구
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = flameAccent.copy(alpha = if (isDark) 0.18f else 0.11f),
                    border = BorderStroke(1.dp, flameAccent.copy(alpha = 0.42f))
                ) {
                    Text(
                        text = "🔥 ${state.priorStreak}일 연속 스트릭",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = flameAccent,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Text(
                    text = "강아지 껌을 건네면 이번 한 번만 눈감아 줄게요!",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = subInk,
                    textAlign = TextAlign.Center
                )

                // 3. 강아지 껌이 있으면 개껌만, 없으면 포인트만 표시
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = accentColor.copy(alpha = if (isDark) 0.16f else 0.10f),
                    border = BorderStroke(1.3.dp, accentColor.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasChew) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DogChewIcon(modifier = Modifier.size(24.dp))
                                Text(
                                    text = "강아지 껌",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = textInk
                                )
                            }
                            Text(
                                text = "${state.availableShields} / ${maxChews}개",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = chewAccent
                            )
                        } else {
                            Text(
                                text = "🪙 포인트",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = textInk
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${state.availablePoints} P",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (canUsePoints) pointAccent else subInk
                                )
                                Text(
                                    text = "/ ${state.pointCost} P",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = subInk
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))

                // 4. 버튼: 강아지 껌 주기 (보유 시) 또는 포인트로 개껌 사서 주기 (미보유 시) + 그냥 넘어가기
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasChew) {
                        Button(
                            onClick = { onConfirmProtect(StreakProtectionSource.SHIELD) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ItvGreen,
                                contentColor = Color.White
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                DogChewIcon(modifier = Modifier.size(20.dp))
                                Text(
                                    text = "강아지 껌 주기",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = { onConfirmProtect(StreakProtectionSource.POINTS) },
                            enabled = canUsePoints,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = pointAccent,
                                contentColor = Color.White,
                                disabledContainerColor = ItvInsetSurface,
                                disabledContentColor = subInk.copy(alpha = 0.65f)
                            )
                        ) {
                            Text(
                                text = "🪙 ${state.pointCost} P로 개껌 사서 주기",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onDeclineBreak,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.2.dp, ItvLine)
                    ) {
                        Text(
                            text = "주지 않기",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = subInk
                        )
                    }
                }
            }
        }
    }
}
