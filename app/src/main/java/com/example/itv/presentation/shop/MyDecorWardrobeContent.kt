package com.example.itv.presentation.shop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.itv.domain.customization.AppCustomizationPolicy
import com.example.itv.domain.customization.CalendarPaperTheme
import com.example.itv.domain.customization.CoachingBubbleStyle
import com.example.itv.domain.customization.CustomizationAccessPolicy
import com.example.itv.domain.customization.SeasonTrialStatus
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.reward.StampInkStyle
import com.example.itv.infrastructure.theme.SeasonThemeMode
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInkShadow
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvLine
import com.example.itv.presentation.components.ItvMint
import com.example.itv.presentation.components.ItvTactileButton
import com.example.itv.presentation.components.ItvTactileCard
import com.example.itv.presentation.components.LocalDarkTheme
import com.example.itv.presentation.components.PuppyFaceMascot
import com.example.itv.presentation.components.calendarPaperBackdrop
import com.example.itv.presentation.usage.DailyHealthStampBadge

/**
 * 상점 내부 '내 꾸미기' 모드.
 * 구매 전 잠긴 아이템을 제외하고, 현재 사용자가 바로 장착할 수 있는 아이템만 모아
 * 한 번의 탭으로 말풍선·캘린더 테마·계절 배경·도장 테두리를 갈아입힐 수 있습니다.
 */
@Composable
internal fun MyDecorWardrobeContent(
    usableBubbles: List<CoachingBubbleStyle>,
    effectiveBubble: CoachingBubbleStyle,
    usableCalendars: List<CalendarPaperTheme>,
    effectiveCalendar: CalendarPaperTheme,
    usableSeasons: List<SeasonThemeMode>,
    effectiveSeason: SeasonThemeMode,
    usableStampStyles: List<StampInkStyle>,
    selectedStampStyle: StampInkStyle,
    ownedIds: Set<String>,
    isPlusActive: Boolean,
    trialStatus: SeasonTrialStatus,
    onEquipBubble: (CoachingBubbleStyle) -> Unit,
    onEquipCalendar: (CalendarPaperTheme) -> Unit,
    onEquipSeason: (SeasonThemeMode) -> Unit,
    onEquipStampStyle: (StampInkStyle) -> Unit,
    onOpenShopCategory: (Int) -> Unit
) {
    val isDark = LocalDarkTheme.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. 현재 적용 중 요약 카드
        item(key = "my_decor_summary") {
            ItvTactileCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                containerColor = ItvCardSurface,
                borderColor = ItvInkBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 1.6.dp,
                shadowOffsetX = 1.5.dp,
                shadowOffsetY = 3.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "✨ 현재 적용 중인 꾸미기",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "지금 바로 사용할 수 있는 아이템만 모았어요. 누르면 즉시 적용돼요!",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ActiveDecorSummaryTile(
                            category = "말풍선",
                            emoji = effectiveBubble.emoji,
                            value = effectiveBubble.title,
                            modifier = Modifier.weight(1f)
                        )
                        ActiveDecorSummaryTile(
                            category = "캘린더",
                            emoji = effectiveCalendar.emoji,
                            value = effectiveCalendar.title,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ActiveDecorSummaryTile(
                            category = "계절 배경",
                            emoji = effectiveSeason.emoji,
                            value = effectiveSeason.label,
                            modifier = Modifier.weight(1f)
                        )
                        ActiveDecorSummaryTile(
                            category = "도장 테두리",
                            emoji = selectedStampStyle.emoji,
                            value = selectedStampStyle.title,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. 내 코칭 말풍선
        item(key = "my_decor_bubbles") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DecorSectionHeader(
                    title = "💬 내 코칭 말풍선 (${usableBubbles.size})",
                    showMoreAction = usableBubbles.size < CoachingBubbleStyle.entries.size,
                    onMoreClick = { onOpenShopCategory(0) }
                )

                // 현재 적용 중인 말풍선 라이브 미리보기
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ItvCardSurface)
                        .border(1.2.dp, ItvLine, RoundedCornerShape(16.dp))
                        .padding(vertical = 10.dp, horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        CoachingBubblePreviewCanvas(
                            style = effectiveBubble,
                            headline = "지금 눈을 잠깐 쉬어가 볼까요? 🐾",
                            subline = "현재 적용 중: ${effectiveBubble.title}"
                        )
                        PuppyFaceMascot(modifier = Modifier.size(40.dp))
                    }
                }

                // 보유/사용 가능 말풍선 2열 카드
                usableBubbles.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { style ->
                            val isEquipped = style == effectiveBubble
                            val sourceTag = when {
                                style.accessPolicy == CustomizationAccessPolicy.FREE -> "기본"
                                style.accessPolicy == CustomizationAccessPolicy.PLUS_ONLY -> "Plus"
                                else -> "보유"
                            }
                            Surface(
                                onClick = { onEquipBubble(style) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                color = if (isEquipped) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    ItvCardSurface
                                },
                                border = BorderStroke(
                                    width = if (isEquipped) 2.dp else 1.2.dp,
                                    color = if (isEquipped) ItvGreen else ItvLine
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        Color(style.fillColorArgb),
                                                        Color(style.fillSecondaryColorArgb)
                                                    )
                                                )
                                            )
                                            .border(
                                                1.8.dp,
                                                Color(style.strokeColorArgb),
                                                RoundedCornerShape(10.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = style.emoji, fontSize = 15.sp)
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = style.title,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        DecorStatusPill(
                                            isEquipped = isEquipped,
                                            idleLabel = sourceTag
                                        )
                                    }
                                }
                            }
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // 3. 내 앱 캘린더 테마
        item(key = "my_decor_calendars") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DecorSectionHeader(
                    title = "📒 내 캘린더 테마 (${usableCalendars.size})",
                    showMoreAction = usableCalendars.size < CalendarPaperTheme.entries.size,
                    onMoreClick = { onOpenShopCategory(1) }
                )

                usableCalendars.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { theme ->
                            val isEquipped = theme == effectiveCalendar
                            val primary = Color(if (isDark) theme.darkPrimaryArgb else theme.lightPrimaryArgb)
                            val lineColor = Color(if (isDark) theme.darkLineArgb else theme.lightLineArgb)
                            val sourceTag = when {
                                theme.accessPolicy == CustomizationAccessPolicy.FREE -> "기본"
                                theme.accessPolicy == CustomizationAccessPolicy.PLUS_ONLY -> "Plus"
                                else -> "보유"
                            }

                            Surface(
                                onClick = { onEquipCalendar(theme) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                color = if (isEquipped) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    ItvCardSurface
                                },
                                border = BorderStroke(
                                    width = if (isEquipped) 2.dp else 1.2.dp,
                                    color = if (isEquipped) ItvGreen else ItvLine
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    // 일러스트 페이퍼 썸네일 미리보기
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .calendarPaperBackdrop(
                                                theme = theme,
                                                isDark = isDark,
                                                isCompactPreview = true
                                            )
                                            .border(1.2.dp, lineColor, RoundedCornerShape(11.dp))
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.align(Alignment.TopStart),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(text = theme.emoji, fontSize = 13.sp)
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .clip(CircleShape)
                                                    .background(primary)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier.align(Alignment.BottomEnd)
                                        ) {
                                            DecorStatusPill(
                                                isEquipped = isEquipped,
                                                idleLabel = sourceTag
                                            )
                                        }
                                    }

                                    Text(
                                        text = theme.title,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // 4. 내 계절 배경
        item(key = "my_decor_seasons") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DecorSectionHeader(
                    title = "🌸 내 계절 배경 (${usableSeasons.size})",
                    showMoreAction = usableSeasons.size < SeasonThemeMode.entries.size,
                    onMoreClick = { onOpenShopCategory(2) }
                )

                usableSeasons.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { mode ->
                            val isEquipped = mode == effectiveSeason
                            val isOwnedPerm = AppCustomizationPolicy.isSeasonPermanentlyOwned(mode, ownedIds)
                            val isTrialOnly = !isOwnedPerm && !isPlusActive &&
                                trialStatus.isActive && trialStatus.trialSeason == mode
                            val idleLabel = when {
                                mode == SeasonThemeMode.OFF -> "기본"
                                isTrialOnly -> "체험 D-${trialStatus.remainingDays}"
                                isOwnedPerm -> "보유"
                                isPlusActive -> "Plus"
                                else -> "사용 가능"
                            }

                            Surface(
                                onClick = { onEquipSeason(mode) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                color = if (isEquipped) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    ItvCardSurface
                                },
                                border = BorderStroke(
                                    width = if (isEquipped) 2.dp else 1.2.dp,
                                    color = if (isEquipped) ItvGreen else ItvLine
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(ItvMint)
                                            .border(1.dp, ItvLine, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = mode.emoji, fontSize = 16.sp)
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = mode.label,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        DecorStatusPill(
                                            isEquipped = isEquipped,
                                            idleLabel = idleLabel,
                                            isTrialHighlight = isTrialOnly && !isEquipped
                                        )
                                    }
                                }
                            }
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // 5. 내 스트릭 도장 테두리
        item(key = "my_decor_stamp_borders") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DecorSectionHeader(
                    title = "💮 내 도장 테두리 (${usableStampStyles.size})",
                    showMoreAction = false,
                    onMoreClick = {}
                )

                usableStampStyles.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { style ->
                            val isEquipped = style == selectedStampStyle
                            val idleLabel = if (style.requiredStreakDays <= 0) {
                                "기본"
                            } else {
                                "${style.requiredStreakDays}일 달성"
                            }

                            Surface(
                                onClick = { onEquipStampStyle(style) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                color = if (isEquipped) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    ItvCardSurface
                                },
                                border = BorderStroke(
                                    width = if (isEquipped) 2.dp else 1.2.dp,
                                    color = if (isEquipped) ItvGreen else ItvLine
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    DailyHealthStampBadge(
                                        tier = DailyHealthTier.GOLD,
                                        size = 42.dp,
                                        inkStyleOverride = style
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = style.title,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        DecorStatusPill(
                                            isEquipped = isEquipped,
                                            idleLabel = idleLabel
                                        )
                                    }
                                }
                            }
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                if (usableStampStyles.size < StampInkStyle.entries.size) {
                    Text(
                        text = "🔥 연속 건강 도장 스트릭을 쌓으면 새 도장 테두리가 자동으로 여기에 추가돼요!",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }
            }
        }

        // 6. 하단 상점 바로가기 버튼
        item(key = "my_decor_browse_shop_cta") {
            ItvTactileButton(
                onClick = { onOpenShopCategory(0) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                containerColor = ItvMint,
                borderColor = ItvInkBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 1.6.dp,
                shadowOffsetX = 1.5.dp,
                shadowOffsetY = 3.dp
            ) {
                Text(
                    text = "🛍️ 상점에서 새로운 꾸미기 아이템 구경하기",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ItvGreen,
                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun ActiveDecorSummaryTile(
    category: String,
    emoji: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(13.dp),
        color = ItvInsetSurface,
        border = BorderStroke(1.dp, ItvLine)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = category,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$emoji $value",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DecorSectionHeader(
    title: String,
    showMoreAction: Boolean,
    onMoreClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (showMoreAction) {
            Text(
                text = "상점에서 더 보기 →",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = ItvGreen,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onMoreClick)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun DecorStatusPill(
    isEquipped: Boolean,
    idleLabel: String,
    isTrialHighlight: Boolean = false
) {
    val bgColor = when {
        isEquipped -> ItvGreen
        isTrialHighlight -> Color(0xFFFFF3D6)
        else -> ItvInsetSurface
    }
    val textColor = when {
        isEquipped -> Color.White
        isTrialHighlight -> Color(0xFF8C5A08)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = when {
        isEquipped -> ItvGreen
        isTrialHighlight -> Color(0xFFC58A1E)
        else -> ItvLine
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Text(
            text = if (isEquipped) "적용 중 ✓" else idleLabel,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = textColor,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}
