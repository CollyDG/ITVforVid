package com.example.itv.presentation.reward

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.itv.domain.reward.LevelMilestoneReward
import com.example.itv.domain.reward.LevelProfileFrame
import com.example.itv.domain.reward.LevelRewardPolicy
import com.example.itv.domain.reward.UserReward
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvDialogInsetSection
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvTactileDialog
import com.example.itv.presentation.components.LocalDarkTheme

/**
 * 레벨별 칭호·프로필 테두리·실용 혜택(개껌 보유 한도, 포인트 보너스%) 확인 및 장착 다이얼로그.
 * 실제 캐릭터 탭과 테스트 탭 미리보기 모두 이 동일한 다이얼로그를 공유합니다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LevelRewardsDialog(
    userReward: UserReward,
    equippedTitleLevel: Int,
    equippedFrame: LevelProfileFrame,
    isTestPreview: Boolean = false,
    onSelectTitle: (Int) -> Unit,
    onSelectFrame: (LevelProfileFrame) -> Unit,
    onOpenRewardGuide: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)

    val currentLevel = userReward.currentLevel.coerceAtLeast(1)
    val perks = remember(currentLevel, equippedTitleLevel, equippedFrame) {
        LevelRewardPolicy.buildPerks(
            level = currentLevel,
            selectedTitleLevel = equippedTitleLevel,
            selectedFrameId = equippedFrame.id
        )
    }

    // Previewing a locked/unlocked milestone in the hero stage
    var previewFrame by remember(equippedFrame) { mutableStateOf(perks.equippedFrame) }
    var previewTitleLevel by remember(equippedTitleLevel) { mutableIntStateOf(perks.equippedTitleMilestone.requiredLevel) }
    val previewMilestone = remember(previewTitleLevel) {
        LevelRewardPolicy.MILESTONES.firstOrNull { it.requiredLevel == previewTitleLevel }
            ?: perks.equippedTitleMilestone
    }

    ItvTactileDialog(
        onDismiss = onDismiss,
        title = "레벨 성장 & 보상",
        icon = "🏆",
        subtitle = "경험치로만 열리는 칭호 · 프로필 테두리 · 혜택",
        widthFraction = 0.94f,
        maxHeight = 690.dp,
        titleBadge = when {
            isTestPreview -> {
                {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isDark) Color(0xFF3A2F1D) else Color(0xFFFFF3DC),
                        border = BorderStroke(1.dp, Color(0xFFD99A2E).copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "미리보기",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isDark) Color(0xFFFFD480) else Color(0xFF9A6208),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            onOpenRewardGuide != null -> {
                {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ItvGreen.copy(alpha = if (isDark) 0.22f else 0.12f),
                        border = BorderStroke(1.dp, ItvGreen.copy(alpha = 0.50f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenRewardGuide)
                    ) {
                        Text(
                            text = "보상 안내 ?",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ItvGreen,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            else -> null
        },
        confirmLabel = "닫기",
        onConfirm = onDismiss
    ) {
        // 1) 상단 히어로 카드: 현재 프로필 테두리 + 칭호 + 경험치 바 + 적용 중인 실용 혜택
        ItvDialogInsetSection(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalSpacing = 10.dp
        ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LevelProfileAvatar(
                        frame = previewFrame,
                        size = 74.dp,
                        locked = currentLevel < previewFrame.requiredLevel
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = ItvGreen
                            ) {
                                Text(
                                    text = "Lv.$currentLevel",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            LevelTitleChip(
                                emoji = previewMilestone.titleEmoji,
                                title = previewMilestone.title,
                                frame = previewFrame,
                                compact = true
                            )
                        }

                        if (previewFrame != perks.equippedFrame || previewTitleLevel != perks.equippedTitleMilestone.requiredLevel) {
                            Text(
                                text = "미리보기 중 · Lv.${previewFrame.requiredLevel} ${previewFrame.title}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = levelFrameAccentColor(previewFrame, isDark)
                            )
                        } else {
                            Text(
                                text = "${userReward.currentLevelExp} / ${userReward.nextLevelExpRequired} EXP (${(userReward.progressPercent * 100).toInt()}%)",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = subInk
                            )
                        }

                        LinearProgressIndicator(
                            progress = { userReward.progressPercent },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = ItvGreen,
                            trackColor = if (isDark) Color(0xFF141E18) else Color(0xFFE3DACB)
                        )
                    }
                }

                // 현재 적용 중인 패시브 혜택 요약 칩
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LevelPerkPill(
                        text = "🦴 개껌 보유 한도 ${perks.maxDogChews}개",
                        accent = if (isDark) Color(0xFFF3BF72) else Color(0xFF9C5D18),
                        bg = if (isDark) Color(0xFF332617) else Color(0xFFFFF4E0)
                    )
                    LevelPerkPill(
                        text = "🪙 포인트 보너스 +${perks.pointBonusPercent}%",
                        accent = if (isDark) Color(0xFF8BE29B) else Color(0xFF236E38),
                        bg = if (isDark) Color(0xFF1B3022) else Color(0xFFE7F6EA)
                    )
                    LevelPerkPill(
                        text = "🎉 레벨업마다 +${LevelRewardPolicy.LEVEL_UP_BONUS_POINTS} P",
                        accent = if (isDark) Color(0xFF9AC5FF) else Color(0xFF2E5EA8),
                        bg = if (isDark) Color(0xFF1A263A) else Color(0xFFE9F2FF)
                    )
                }
        }

        // 2) 레벨별 해금 트랙 리스트 (Lv.1 ~ Lv.30)
        Text(
            text = "레벨별 해금 보상 (${perks.unlockedMilestones.size}/${LevelRewardPolicy.MILESTONES.size} 해금)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            color = textInk
        )

        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            LevelRewardPolicy.MILESTONES.forEach { milestone ->
                val isUnlocked = currentLevel >= milestone.requiredLevel
                val isTitleEquipped = perks.equippedTitleMilestone.requiredLevel == milestone.requiredLevel
                val isFrameEquipped = perks.equippedFrame == milestone.profileFrame
                val isPreviewing = previewFrame == milestone.profileFrame &&
                    previewTitleLevel == milestone.requiredLevel
                LevelMilestoneRowCard(
                    milestone = milestone,
                    isUnlocked = isUnlocked,
                    isTitleEquipped = isTitleEquipped,
                    isFrameEquipped = isFrameEquipped,
                    isPreviewing = isPreviewing,
                    onPreviewClick = {
                        previewFrame = milestone.profileFrame
                        previewTitleLevel = milestone.requiredLevel
                    },
                    onEquipTitle = {
                        onSelectTitle(milestone.requiredLevel)
                        previewTitleLevel = milestone.requiredLevel
                    },
                    onEquipFrame = {
                        onSelectFrame(milestone.profileFrame)
                        previewFrame = milestone.profileFrame
                    }
                )
            }
        }
    }
}

@Composable
private fun LevelPerkPill(
    text: String,
    accent: Color,
    bg: Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LevelMilestoneRowCard(
    milestone: LevelMilestoneReward,
    isUnlocked: Boolean,
    isTitleEquipped: Boolean,
    isFrameEquipped: Boolean,
    isPreviewing: Boolean,
    onPreviewClick: () -> Unit,
    onEquipTitle: () -> Unit,
    onEquipFrame: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)
    val accent = levelFrameAccentColor(milestone.profileFrame, isDark)
    val borderCol = when {
        isPreviewing -> accent
        isUnlocked -> ItvInkBorder.copy(alpha = 0.55f)
        else -> ItvInkBorder.copy(alpha = 0.25f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onPreviewClick() },
        shape = RoundedCornerShape(16.dp),
        color = if (isPreviewing) {
            levelFrameChipBg(milestone.profileFrame, isDark).copy(alpha = if (isDark) 0.55f else 0.72f)
        } else {
            ItvCardSurface
        },
        border = BorderStroke(if (isPreviewing) 1.8.dp else 1.2.dp, borderCol)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LevelProfileAvatar(
                    frame = milestone.profileFrame,
                    size = 52.dp,
                    locked = !isUnlocked
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isUnlocked) ItvGreen else subInk.copy(alpha = 0.22f)
                        ) {
                            Text(
                                text = "Lv.${milestone.requiredLevel}",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isUnlocked) Color.White else subInk,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "${milestone.titleEmoji} ${milestone.title}",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isUnlocked) textInk else subInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = "테두리: ${milestone.profileFrame.title}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isUnlocked) accent else subInk
                    )

                    Text(
                        text = milestone.summaryDescription,
                        fontSize = 11.sp,
                        color = subInk,
                        lineHeight = 15.sp
                    )
                }
            }

            // 혜택 요약 칩들
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (milestone.maxDogChews > 2) {
                    LevelPerkPill(
                        text = "🦴 개껌 최대 ${milestone.maxDogChews}개",
                        accent = if (isDark) Color(0xFFF3BF72) else Color(0xFF9C5D18),
                        bg = if (isDark) Color(0xFF2D2317) else Color(0xFFFFF4E0)
                    )
                }
                if (milestone.pointBonusPercent > 0) {
                    LevelPerkPill(
                        text = "🪙 포인트 +${milestone.pointBonusPercent}%",
                        accent = if (isDark) Color(0xFF8BE29B) else Color(0xFF236E38),
                        bg = if (isDark) Color(0xFF1A2C20) else Color(0xFFE7F6EA)
                    )
                }
                milestone.specialPerkLabel?.let { perk ->
                    LevelPerkPill(
                        text = "✨ $perk",
                        accent = accent,
                        bg = levelFrameChipBg(milestone.profileFrame, isDark)
                    )
                }
            }

            // 장착 또는 잠금 표시 바
            if (isUnlocked) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isTitleEquipped) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = ItvGreen.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, ItvGreen.copy(alpha = 0.5f))
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "칭호 장착 중 ✓",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ItvGreen
                                )
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = onEquipTitle,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text("칭호 장착", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (isFrameEquipped) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = accent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "테두리 장착 중 ✓",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accent
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = onEquipFrame,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ItvGreen),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text("테두리 장착", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(1.dp))
                Text(
                    text = "🔒 Lv.${milestone.requiredLevel} 달성 시 자동 해금 (탭하여 미리보기)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = subInk
                )
            }
        }
    }
}
