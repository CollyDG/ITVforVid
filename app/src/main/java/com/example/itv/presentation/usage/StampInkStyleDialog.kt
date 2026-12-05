package com.example.itv.presentation.usage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.reward.StampInkStyle
import com.example.itv.domain.reward.StampInkStylePolicy
import com.example.itv.domain.reward.StampInkStyleProgress
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInkShadow
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvLine
import com.example.itv.presentation.components.ItvTactileButton
import com.example.itv.presentation.components.ItvTactileCard
import com.example.itv.presentation.components.ItvTactileDialog
import com.example.itv.presentation.components.LocalDarkTheme

/**
 * 스트릭 전용 도장 잉크 스타일 해금 & 적용 다이얼로그.
 *
 * - 포인트로 구매할 수 없으며, 연속 건강 스탬프 스트릭 마일스톤(3/7/14/30일) 달성으로만 해금됩니다.
 * - 잠긴 잉크도 탭해서 상단 5단계 미리보기 무대에서 어떻게 찍히는지 확인할 수 있습니다.
 * - 실제 캘린더 화면과 테스트 탭 미리보기 모두 이 동일한 다이얼로그를 공유합니다.
 */
@Composable
internal fun StampInkStyleDialog(
    highestStreak: Int,
    selectedStyle: StampInkStyle,
    unlockedStyleIds: Set<String> = emptySet(),
    isTestPreview: Boolean = false,
    character: StampCharacterSpec = StampCharacterRegistry.default,
    preloadedOutlineBitmap: ImageBitmap? = null,
    onSelectStyle: (StampInkStyle) -> Unit,
    onPreviewRitual: ((DailyHealthTier, StampInkStyle) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)

    val catalog = remember(selectedStyle, highestStreak, unlockedStyleIds) {
        StampInkStylePolicy.buildCatalogProgress(
            selectedStyle = selectedStyle,
            highestStreak = highestStreak,
            persistedUnlockedIds = unlockedStyleIds
        )
    }
    val unlockedCount = remember(catalog) { catalog.count { it.isUnlocked } }

    var inspectedStyle by remember { mutableStateOf(selectedStyle) }
    var previewSlamKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedStyle) {
        inspectedStyle = selectedStyle
    }

    val inspectedProgress = remember(catalog, inspectedStyle) {
        catalog.firstOrNull { it.style == inspectedStyle } ?: catalog.first()
    }
    val previewAccent = stampBorderAccentColor(inspectedStyle)

    ItvTactileDialog(
        onDismiss = onDismiss,
        title = "도장 테두리 컬렉션",
        icon = "🎨",
        subtitle = "연속 스트릭으로만 해금되는 도장 테두리",
        widthFraction = 0.94f,
        maxHeight = 680.dp,
        titleBadge = if (isTestPreview) {
            {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isDark) Color(0xFF3A2F1D) else Color(0xFFFFF3DC),
                    border = BorderStroke(1.dp, Color(0xFFDDA11E).copy(alpha = 0.65f))
                ) {
                    Text(
                        text = "미리보기",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isDark) Color(0xFFFFDF7A) else Color(0xFF946200),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        } else null,
        headerActions = {
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = ItvCardSurface,
                border = BorderStroke(1.1.dp, ItvInkBorder.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.5.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "해금 $unlockedCount/${StampInkStyle.entries.size}",
                        fontSize = 10.8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ItvGreen
                    )
                    Text(
                        text = "최고 ${highestStreak.coerceAtLeast(0)}일",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = subInk
                    )
                }
            }
        },
        confirmLabel = "닫기"
    ) {
        // Live 5-Tier Stamp Preview Stage
        StampInkPreviewStage(
                        progress = inspectedProgress,
                        accentColor = previewAccent,
                        slamKey = previewSlamKey,
                        character = character,
                        isDark = isDark,
                        textInk = textInk,
                        subInk = subInk,
                        onTapStage = { previewSlamKey++ },
                        onApplyInspected = {
                            if (inspectedProgress.isUnlocked && !inspectedProgress.isSelected) {
                                onSelectStyle(inspectedProgress.style)
                                previewSlamKey++
                            }
                        },
                        onPreviewRitual = onPreviewRitual
                    )

                    // Catalog list
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        catalog.forEach { item ->
                            StampInkStyleCard(
                                item = item,
                                isInspected = item.style == inspectedStyle,
                                character = character,
                                preloadedOutlineBitmap = preloadedOutlineBitmap,
                                isDark = isDark,
                                textInk = textInk,
                                subInk = subInk,
                                onInspect = {
                                    inspectedStyle = item.style
                                    previewSlamKey++
                                },
                                onSelect = {
                                    if (item.isUnlocked) {
                                        inspectedStyle = item.style
                                        onSelectStyle(item.style)
                                        previewSlamKey++
                                    }
                                }
                            )
                        }
                    }

        // Streak-only policy footnote
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = ItvInsetSurface,
            border = BorderStroke(0.9.dp, ItvLine.copy(alpha = 0.7f))
        ) {
            Text(
                text = "💡 한 번 해금한 테두리는 스트릭이 끊겨도 영구 소장돼요. 적용한 테두리는 캘린더 도장과 아침 '쾅!' 연출에 바로 반영됩니다.",
                fontSize = 11.sp,
                color = subInk,
                lineHeight = 15.5.sp,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun StampInkPreviewStage(
    progress: StampInkStyleProgress,
    accentColor: Color,
    slamKey: Int,
    character: StampCharacterSpec,
    isDark: Boolean,
    textInk: Color,
    subInk: Color,
    onTapStage: () -> Unit,
    onApplyInspected: () -> Unit,
    onPreviewRitual: ((DailyHealthTier, StampInkStyle) -> Unit)?
) {
    val tiers = remember {
        listOf(
            DailyHealthTier.GOLD,
            DailyHealthTier.SILVER,
            DailyHealthTier.BRONZE,
            DailyHealthTier.WARNING,
            DailyHealthTier.CRITICAL
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onTapStage),
        shape = RoundedCornerShape(18.dp),
        color = accentColor.copy(alpha = if (isDark) 0.14f else 0.08f),
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = if (isDark) 0.5f else 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = progress.style.emoji, fontSize = 16.sp)
                    Text(
                        text = progress.style.title,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = textInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = when {
                            progress.isSelected -> ItvGreen.copy(alpha = if (isDark) 0.25f else 0.14f)
                            progress.isUnlocked -> accentColor.copy(alpha = if (isDark) 0.24f else 0.15f)
                            else -> if (isDark) Color(0xFF2B3530) else Color(0xFFECE5DA)
                        }
                    ) {
                        Text(
                            text = when {
                                progress.isSelected -> "적용 중 ✓"
                                progress.isUnlocked -> "해금됨"
                                else -> "🔒 미리보기"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                progress.isSelected -> ItvGreen
                                progress.isUnlocked -> accentColor
                                else -> subInk
                            },
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = "탭해서 찍어보기",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = subInk
                )
            }

            // 5-tier stamp showcase
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tiers.forEach { tier ->
                    val tierInk = stampInkColor(tier, inkStyleOverride = progress.style)
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        SlammablePuppyStamp(
                            tier = tier,
                            slamKey = slamKey,
                            size = 44.dp,
                            tiltDegrees = -4f,
                            character = character,
                            inkStyleOverride = progress.style
                        )
                        Text(
                            text = tier.label,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = tierInk,
                            maxLines = 1
                        )
                    }
                }
            }

            // Contextual action bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!progress.isUnlocked) {
                    Text(
                        text = "🔒 ${progress.style.requiredStreakDays}일 연속 달성 시 해금 (${progress.remainingDays}일 남음)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = subInk,
                        modifier = Modifier.weight(1f)
                    )
                } else if (!progress.isSelected) {
                    ItvTactileButton(
                        onClick = onApplyInspected,
                        shape = RoundedCornerShape(11.dp),
                        containerColor = ItvGreen,
                        contentColor = Color.White,
                        borderColor = ItvInkBorder,
                        shadowColor = ItvInkShadow,
                        borderWidth = 1.4.dp,
                        shadowOffsetX = 1.dp,
                        shadowOffsetY = 2.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "이 테두리 적용하기",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                } else {
                    Text(
                        text = "✓ 현재 캘린더에 적용 중인 테두리예요",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ItvGreen,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (onPreviewRitual != null) {
                    Surface(
                        onClick = { onPreviewRitual(DailyHealthTier.GOLD, progress.style) },
                        shape = RoundedCornerShape(10.dp),
                        color = ItvCardSurface,
                        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "쾅! 연출",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StampInkStyleCard(
    item: StampInkStyleProgress,
    isInspected: Boolean,
    character: StampCharacterSpec,
    preloadedOutlineBitmap: ImageBitmap?,
    isDark: Boolean,
    textInk: Color,
    subInk: Color,
    onInspect: () -> Unit,
    onSelect: () -> Unit
) {
    val accent = stampBorderAccentColor(item.style)
    val borderColor = when {
        item.isSelected -> ItvGreen
        isInspected -> accent
        else -> ItvLine.copy(alpha = if (isDark) 0.55f else 0.85f)
    }
    val containerColor = when {
        item.isSelected -> ItvGreen.copy(alpha = if (isDark) 0.14f else 0.08f)
        isInspected -> accent.copy(alpha = if (isDark) 0.11f else 0.06f)
        else -> ItvInsetSurface
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onInspect),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (item.isSelected || isInspected) 1.6.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Live mini stamp thumbnail
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.size(46.dp),
                    shape = CircleShape,
                    color = ItvCardSurface,
                    border = BorderStroke(1.dp, accent.copy(alpha = if (item.isUnlocked) 0.45f else 0.22f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        DailyHealthStampBadge(
                            tier = DailyHealthTier.GOLD,
                            size = 38.dp,
                            character = character,
                            preloadedOutlineBitmap = preloadedOutlineBitmap,
                            inkStyleOverride = item.style,
                            modifier = Modifier.alpha(if (item.isUnlocked) 1f else 0.55f)
                        )
                    }
                }
                if (!item.isUnlocked) {
                    Surface(
                        shape = CircleShape,
                        color = if (isDark) Color(0xFF1F2722) else Color(0xFFF6F1E7),
                        border = BorderStroke(1.dp, ItvInkBorder.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(18.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("🔒", fontSize = 9.sp)
                        }
                    }
                }
            }

            // Style metadata & streak progress
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "${item.style.emoji} ${item.style.title}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = textInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (item.isUnlocked) {
                            accent.copy(alpha = if (isDark) 0.22f else 0.13f)
                        } else {
                            if (isDark) Color(0xFF28332C) else Color(0xFFECE5DA)
                        }
                    ) {
                        Text(
                            text = if (item.style.requiredStreakDays <= 0) {
                                "기본 지급"
                            } else {
                                "🔥 ${item.style.requiredStreakDays}일"
                            },
                            fontSize = 9.8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (item.isUnlocked) accent else subInk,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                        )
                    }
                }

                Text(
                    text = item.style.description,
                    fontSize = 11.sp,
                    color = subInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 14.5.sp
                )

                if (!item.isUnlocked && item.style.requiredStreakDays > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (isDark) Color(0xFF2B3830) else Color(0xFFE5DDD1))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(item.progressFraction.coerceIn(0.03f, 1f))
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(accent.copy(alpha = 0.85f))
                            )
                        }
                        Text(
                            text = "${item.currentBestStreak}/${item.style.requiredStreakDays}일 · ${item.remainingDays}일 남음 (스트릭 전용)",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = subInk
                        )
                    }
                }
            }

            // Right action CTA
            when {
                item.isSelected -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ItvGreen,
                        border = BorderStroke(1.2.dp, ItvInkBorder)
                    ) {
                        Text(
                            text = "적용 중 ✓",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                    }
                }
                item.isUnlocked -> {
                    Surface(
                        onClick = onSelect,
                        shape = RoundedCornerShape(10.dp),
                        color = ItvCardSurface,
                        border = BorderStroke(1.3.dp, ItvGreen)
                    ) {
                        Text(
                            text = "적용하기",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ItvGreen,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                else -> {
                    Surface(
                        onClick = onInspect,
                        shape = RoundedCornerShape(10.dp),
                        color = if (isInspected) accent.copy(alpha = 0.16f) else Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            if (isInspected) accent else ItvLine
                        )
                    ) {
                        Text(
                            text = if (isInspected) "보는 중" else "미리보기",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isInspected) accent else subInk,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}
