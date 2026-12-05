package com.example.itv.presentation.mailbox

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.itv.domain.coaching.WalkCoursePolicy
import com.example.itv.domain.coaching.WalkCourseTheme
import com.example.itv.domain.coaching.WalkPostcardEntry
import com.example.itv.domain.coaching.WalkPostcardGenerator
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInkShadow
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvTactileButton
import com.example.itv.presentation.components.ItvTactileCard
import com.example.itv.presentation.components.LocalDarkTheme

/**
 * 우편함 '개인' 탭의 두 번째 서브탭: 누적 휴식 기반 강아지 산책 일지 + 위로·힐링 엽서 목록.
 */
@Composable
internal fun WalkPostcardInboxSection(
    postcards: List<WalkPostcardEntry>,
    totalWalkCount: Int,
    totalRestSeconds: Long,
    isDark: Boolean,
    onOpenPostcard: (WalkPostcardEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedFilterTheme by remember { mutableStateOf<WalkCourseTheme?>(null) }
    var inspectedLockedTheme by remember { mutableStateOf<WalkCourseTheme?>(null) }

    val effectiveRestCount = maxOf(
        totalWalkCount,
        postcards.maxOfOrNull { it.walkCountNumber } ?: 0,
        postcards.size,
    )
    val effectiveRestSeconds = maxOf(
        totalRestSeconds,
        postcards.maxOfOrNull { it.cumulativeTotalRestSeconds } ?: 0L,
    )
    val unlockedSet = remember(effectiveRestCount, postcards) {
        val byPolicy = WalkCoursePolicy.unlockedThemes(effectiveRestCount).map { it.id }.toSet()
        val byOwned = postcards.map { it.courseTheme.id }.toSet()
        byPolicy + byOwned
    }
    val nextLocked = remember(effectiveRestCount) {
        WalkCoursePolicy.nextLockedTheme(effectiveRestCount)
    }

    val filteredPostcards = remember(postcards, selectedFilterTheme) {
        val filter = selectedFilterTheme
        if (filter == null) postcards else postcards.filter { it.courseTheme == filter }
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(top = 2.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 0. 누적 휴식 합산 현황 & 다음 산책 코스 해금 진행 배너
        item(key = "walk_rest_summary_banner", contentType = "rest_summary") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = ItvGreen.copy(alpha = if (isDark) 0.16f else 0.09f),
                border = BorderStroke(1.1.dp, ItvGreen.copy(alpha = 0.38f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (effectiveRestSeconds > 0L) {
                                "🌿 누적 휴식 ${effectiveRestCount}회 · 총 ${WalkPostcardGenerator.formatRestDurationKo(effectiveRestSeconds)} 쉼"
                            } else {
                                "🌿 누적 휴식 0회 · 첫 휴식을 기다리고 있어요"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ItvGreen,
                        )
                    }
                    Text(
                        text = if (nextLocked != null) {
                            val remain = WalkCoursePolicy.remainingRestsFor(nextLocked, effectiveRestCount)
                            "다음 엽서 '${nextLocked.emoji} ${nextLocked.title}' 해금까지 휴식 ${remain}회 남았어요 (해금 시 누적 휴식 일지 도착)"
                        } else {
                            "모든 산책 엽서를 해금했어요! 누적된 휴식 기록이 엽서에 담겼어요 ✨"
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // 1. 산책 코스 테마 컬렉션 스트립
        item(key = "walk_course_collection_strip", contentType = "course_strip") {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "🗺️ 산책 코스 테마 (${unlockedSet.size}/${WalkCourseTheme.entries.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (selectedFilterTheme != null) {
                        Text(
                            text = "전체 보기",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ItvGreen,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedFilterTheme = null }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    } else {
                        Text(
                            text = "휴식 횟수로 해금",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(
                        items = WalkCourseTheme.entries,
                        key = { it.id },
                    ) { theme ->
                        val unlocked = theme.id in unlockedSet
                        val isSelected = selectedFilterTheme == theme || inspectedLockedTheme == theme
                        WalkCourseThemeMiniCard(
                            theme = theme,
                            isUnlocked = unlocked,
                            isSelected = isSelected,
                            isDark = isDark,
                            onClick = {
                                if (unlocked) {
                                    inspectedLockedTheme = null
                                    selectedFilterTheme = if (selectedFilterTheme == theme) null else theme
                                } else {
                                    selectedFilterTheme = null
                                    inspectedLockedTheme = if (inspectedLockedTheme == theme) null else theme
                                }
                            },
                        )
                    }
                }

                // 잠긴 코스를 눌렀을 때 보여주는 해금 안내 + 사진 미리보기 배너
                inspectedLockedTheme?.let { locked ->
                    val accent = walkCourseAccentColor(locked, isDark)
                    val remaining = WalkCoursePolicy.remainingRestsFor(locked, effectiveRestCount)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = ItvCardSurface,
                        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.5f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            WalkCourseIllustration(
                                theme = locked,
                                showPostageStamp = false,
                                cornerRadiusDp = 10,
                                modifier = Modifier
                                    .width(86.dp)
                                    .height(58.dp),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "🔒 ${locked.emoji} ${locked.title}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = locked.subtitle,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "해금 조건: ${WalkCoursePolicy.unlockConditionLabel(locked)} (${effectiveRestCount}/${locked.requiredRestCount}회 · ${remaining}회 남음)",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. 도착한 산책 일지 + 위로·힐링 엽서 리스트
        if (filteredPostcards.isEmpty()) {
            item(key = "walk_postcard_empty", contentType = "empty_postcard") {
                EmptyWalkPostcardState(
                    filterTheme = selectedFilterTheme,
                    onResetFilter = { selectedFilterTheme = null },
                )
            }
        } else {
            items(
                items = filteredPostcards,
                key = { it.id },
                contentType = { "walk_postcard_card" },
            ) { entry ->
                WalkPostcardListCard(
                    entry = entry,
                    isDark = isDark,
                    onClick = { onOpenPostcard(entry) },
                )
            }
        }
    }
}

@Composable
private fun WalkCourseThemeMiniCard(
    theme: WalkCourseTheme,
    isUnlocked: Boolean,
    isSelected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    val accent = walkCourseAccentColor(theme, isDark)
    Surface(
        modifier = Modifier
            .width(108.dp)
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(13.dp),
        color = if (isSelected) accent.copy(alpha = if (isDark) 0.22f else 0.12f) else ItvCardSurface,
        border = BorderStroke(
            width = if (isSelected) 1.7.dp else 1.dp,
            color = if (isSelected) accent else ItvInkBorder.copy(alpha = 0.28f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                WalkCourseIllustration(
                    theme = theme,
                    showPostageStamp = false,
                    cornerRadiusDp = 9,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(if (isUnlocked) 1f else 0.45f),
                )
                if (!isUnlocked) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF1D231F).copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(22.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("🔒", fontSize = 10.sp)
                        }
                    }
                }
            }
            Text(
                text = "${theme.emoji} ${theme.shortTitle}",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (isUnlocked) {
                    if (isSelected) "선택 중" else "해금됨 ✓"
                } else {
                    "🌿 휴식 ${theme.requiredRestCount}회"
                },
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isUnlocked) ItvGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun WalkPostcardListCard(
    entry: WalkPostcardEntry,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    val accent = walkCourseAccentColor(entry.courseTheme, isDark)
    val cumulativeLabel = remember(entry.cumulativeTotalRestSeconds) {
        WalkPostcardGenerator.formatRestDurationKo(entry.cumulativeTotalRestSeconds)
    }
    val dateLabel = "${entry.date.monthValue}.${entry.date.dayOfMonth}"

    ItvTactileCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        containerColor = ItvCardSurface,
        borderColor = if (!entry.isRead) accent else ItvInkBorder,
        shadowColor = ItvInkShadow,
        borderWidth = if (!entry.isRead) 2.dp else 1.5.dp,
        shadowOffsetX = 1.5.dp,
        shadowOffsetY = 3.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 상단 산책 코스 사진 엽서 배너
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(106.dp)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                WalkCourseIllustration(
                    theme = entry.courseTheme,
                    showPostageStamp = true,
                    postmarkLabel = "$dateLabel · ${entry.courseTheme.title}",
                    cornerRadiusDp = 12,
                    modifier = Modifier.fillMaxSize(),
                )
                if (!entry.isRead) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFFC8433A),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.8f)),
                    ) {
                        Text(
                            text = "NEW 엽서",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            // 하단 휴식 요약 + 위로 문구 미리보기
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 13.dp, end = 13.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (entry.courseTheme.requiredRestCount <= 0) {
                            "🐾 첫 휴식 해금 · #${entry.walkCountNumber}회"
                        } else {
                            "🐾 누적 ${entry.walkCountNumber}회 달성 해금"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ItvGreen.copy(alpha = if (isDark) 0.22f else 0.12f),
                    ) {
                        Text(
                            text = "⏱️ 누적 총 $cumulativeLabel 쉼",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ItvGreen,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }

                Text(
                    text = entry.headline,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = entry.comfortLetterBody.replace("\n\n", " "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.5.sp,
                )
            }
        }
    }
}

@Composable
private fun EmptyWalkPostcardState(
    filterTheme: WalkCourseTheme?,
    onResetFilter: () -> Unit,
) {
    val previewTheme = filterTheme ?: WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = ItvCardSurface,
        border = BorderStroke(1.2.dp, ItvInkBorder.copy(alpha = 0.28f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            WalkCourseIllustration(
                theme = previewTheme,
                showPostageStamp = true,
                postmarkLabel = previewTheme.title,
                cornerRadiusDp = 14,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .alpha(0.88f),
            )
            Text(
                text = if (filterTheme != null) {
                    "아직 '${filterTheme.title}' 엽서는 도착하지 않았어요"
                } else {
                    "아직 도착한 산책 엽서가 없어요"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "휴식을 쌓아 산책 엽서를 해금하면, 그때까지 누적된 총 휴식 시간을 모아 산책 일지와 위로·힐링 엽서가 도착해요!",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
            )
            if (filterTheme != null) {
                Surface(
                    onClick = onResetFilter,
                    shape = RoundedCornerShape(10.dp),
                    color = ItvInsetSurface,
                    border = BorderStroke(1.dp, ItvGreen),
                ) {
                    Text(
                        text = "전체 엽서 보기",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = ItvGreen,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

/**
 * 산책 일지 + 위로·힐링 편지/엽서 전체 읽기 화면.
 */
@Composable
internal fun WalkPostcardReaderView(
    postcard: WalkPostcardEntry,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isDark = LocalDarkTheme.current
    val accent = walkCourseAccentColor(postcard.courseTheme, isDark)
    val cumulativeLabel = remember(postcard.cumulativeTotalRestSeconds) {
        WalkPostcardGenerator.formatRestDurationKo(postcard.cumulativeTotalRestSeconds)
    }
    val paperBg = if (isDark) Color(0xFF1A241E) else Color(0xFFFFFCF5)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 상단 네비게이션 바
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ItvTactileButton(
                onClick = onBack,
                shape = RoundedCornerShape(12.dp),
                containerColor = ItvCardSurface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                borderColor = ItvInkBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 1.4.dp,
                shadowOffsetX = 1.dp,
                shadowOffsetY = 2.dp,
            ) {
                Text(
                    text = "‹ 목록",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            Text(
                text = "${postcard.courseTheme.emoji} 산책 엽서",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss),
                shape = CircleShape,
                color = ItvCardSurface,
                border = BorderStroke(1.5.dp, ItvInkBorder),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "✕",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        // 스크롤 가능한 엽서 전면 + 산책 리프레쉬 일지 + 합산 휴식 위로 편지 본문
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. 엽서 전면 사진 (화이트 매트 프레임)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = paperBg,
                border = BorderStroke(1.8.dp, ItvInkBorder),
                shadowElevation = 2.dp,
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WalkCourseIllustration(
                        theme = postcard.courseTheme,
                        showPostageStamp = true,
                        postmarkLabel = "${postcard.date.year}.${postcard.date.monthValue}.${postcard.date.dayOfMonth} · ${postcard.courseTheme.locationTag}",
                        cornerRadiusDp = 14,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(196.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "${postcard.courseTheme.emoji} ${postcard.courseTheme.title}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (postcard.courseTheme.requiredRestCount <= 0) {
                                    "🐾 첫 휴식 달성으로 해금된 엽서"
                                } else {
                                    "🐾 누적 ${postcard.walkCountNumber}회 휴식 달성으로 해금"
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = accent.copy(alpha = if (isDark) 0.22f else 0.12f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.End,
                            ) {
                                Text(
                                    text = "🌿 누적 총 $cumulativeLabel",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accent,
                                )
                                Text(
                                    text = "휴식 ${postcard.walkCountNumber}회 합산",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ItvGreen,
                                )
                            }
                        }
                    }
                }
            }

            // 2. 강아지의 산책 리프레쉬 일지 카드
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = ItvInsetSurface,
                border = BorderStroke(1.1.dp, ItvInkBorder.copy(alpha = 0.25f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "🐾 해금 산책 리프레쉬 일지",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent,
                    )
                    Text(
                        text = postcard.walkDiaryNote,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 21.sp,
                    )
                }
            }

            // 3. 합산 휴식 시간을 언급하며 고생했다고 위로와 힐링을 전하는 편지 본문
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = paperBg,
                border = BorderStroke(1.5.dp, ItvInkBorder.copy(alpha = 0.55f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "💌 고생한 당신에게 보내는 힐링 편지",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = ItvGreen,
                    )
                    Text(
                        text = postcard.headline,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 23.sp,
                    )
                    HorizontalDivider(color = ItvInkBorder.copy(alpha = 0.16f))
                    Text(
                        text = postcard.comfortLetterBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 22.5.sp,
                    )
                    HorizontalDivider(color = ItvInkBorder.copy(alpha = 0.16f))
                    Text(
                        text = postcard.closingLine,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = ItvGreen,
                        lineHeight = 19.sp,
                    )
                    Text(
                        text = "— 오늘도 당신 곁에서 산책하는 강아지가 🐾",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
