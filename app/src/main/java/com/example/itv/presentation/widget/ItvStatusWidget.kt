package com.example.itv.presentation.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.itv.MainActivity
import com.example.itv.R
import com.example.itv.domain.customization.CalendarPaperTheme
import com.example.itv.domain.reward.StreakFlameStage
import com.example.itv.domain.widget.HomeWidgetStatusSnapshot
import com.example.itv.domain.widget.WidgetBoundaryZone
import com.example.itv.presentation.components.PuppyMood

/**
 * 2×2 ITV 홈 화면 강아지 상태 & 스트릭 위젯 (Jetpack Glance).
 *
 * - 표정: ITV 캘린더 5단계(`해맑 / 웃음 / 슬픔 / 화남 / 아픔`) 그대로 표시
 * - 경고 톤: 74점(웃음/슬픔 경계선) 기준 3단계(`여유 / 주의 / 위험`)로 링·배지 색상 강조
 * - 상단 좌측: 연속 스트릭 불꽃(`🔥 N일`), 우측: 현재 표정 단계
 * - 하단: 74점 대비 여유 폭(`여유 +12` / `주의 +2` / `위험 -5`) 또는 미수령 어제 도장 알림(`🐾 도장 찍기!`)
 * - 메모리 안전: Android 17 `RemoteViews` 비트맵 한도 준수를 위해 `provideContent` 바깥에서 캐시된 160×160 비트맵을 공유합니다.
 * - 라이트/다크 자동 대응: `androidx.glance.color.ColorProvider(day, night)`를 사용해 시스템 다크모드 전환 시 앱을 깨우지 않고 즉시 전환됩니다.
 */
class ItvStatusWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        // Glance 세션이 활성 상태(~45초)인 동안 revision이 바뀌면 즉시 새 표정 비트맵으로 교체
        var cachedRevision = Int.MIN_VALUE
        var cachedKey = ""
        var cachedAvatar: Bitmap = WidgetPuppyAvatarRenderer.getAvatarBitmap(
            context = context,
            mood = PuppyMood.SMILE,
            zone = WidgetBoundaryZone.FRESH_DAY,
            isDark = isDark
        )

        provideContent {
            val prefs = currentState<Preferences>()
            val revision = prefs[KEY_REVISION] ?: 0
            val snapshot = readSnapshotFromPreferences(prefs)
            val avatarKey = "${snapshot.mood.name}:${snapshot.boundaryZone.name}:$isDark"

            if (revision != cachedRevision || avatarKey != cachedKey) {
                cachedRevision = revision
                cachedKey = avatarKey
                cachedAvatar = WidgetPuppyAvatarRenderer.getAvatarBitmap(
                    context = context,
                    mood = snapshot.mood,
                    zone = snapshot.boundaryZone,
                    isDark = isDark
                )
            }

            ItvStatusWidgetContent(
                snapshot = snapshot,
                avatarBitmap = cachedAvatar
            )
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable
    ) {
        // Zero-bitmap text-only fallback so Android 17 memory limits never leave a broken widget
        val fallback = RemoteViews(context.packageName, R.layout.itv_widget_error_fallback)
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    private fun readSnapshotFromPreferences(prefs: Preferences): HomeWidgetStatusSnapshot {
        val dateIso = prefs[KEY_DATE_ISO] ?: return HomeWidgetStatusSnapshot.empty()
        val streakDays = prefs[KEY_STREAK_DAYS] ?: 0
        val flameStage = StreakFlameStage.entries.firstOrNull { it.name == prefs[KEY_FLAME_STAGE] }
            ?: StreakFlameStage.NONE
        val mood = PuppyMood.entries.firstOrNull { it.name == prefs[KEY_MOOD] }
            ?: PuppyMood.SMILE
        val tierLabel = prefs[KEY_TIER_LABEL] ?: "시작"
        val zone = WidgetBoundaryZone.fromNameOrDefault(prefs[KEY_BOUNDARY_ZONE])
        val score = prefs[KEY_PREDICTED_SCORE] ?: -1
        val margin = prefs[KEY_MARGIN] ?: 0
        val pendingStamp = prefs[KEY_PENDING_STAMP] ?: false
        val paperThemeId = prefs[KEY_PAPER_THEME_ID] ?: CalendarPaperTheme.DEFAULT.id

        return HomeWidgetStatusSnapshot(
            dateIso = dateIso,
            streakDays = streakDays,
            flameStage = flameStage,
            mood = mood,
            tierShortLabel = tierLabel,
            boundaryZone = zone,
            predictedScore = score,
            marginFromBoundary = margin,
            hasPendingYesterdayStamp = pendingStamp,
            paperThemeId = paperThemeId
        )
    }

    companion object {
        val KEY_REVISION = intPreferencesKey("widget_revision")
        val KEY_DATE_ISO = stringPreferencesKey("widget_date_iso")
        val KEY_STREAK_DAYS = intPreferencesKey("widget_streak_days")
        val KEY_FLAME_STAGE = stringPreferencesKey("widget_flame_stage")
        val KEY_MOOD = stringPreferencesKey("widget_mood")
        val KEY_TIER_LABEL = stringPreferencesKey("widget_tier_label")
        val KEY_BOUNDARY_ZONE = stringPreferencesKey("widget_boundary_zone")
        val KEY_PREDICTED_SCORE = intPreferencesKey("widget_predicted_score")
        val KEY_MARGIN = intPreferencesKey("widget_margin")
        val KEY_PENDING_STAMP = booleanPreferencesKey("widget_pending_stamp")
        val KEY_PAPER_THEME_ID = stringPreferencesKey("widget_paper_theme_id")
    }
}

private data class DayNightColor(val day: Color, val night: Color) {
    fun asProvider() = ColorProvider(day = day, night = night)
}

private data class WidgetVisualPalette(
    val outerBorder: DayNightColor,
    val cardSurface: DayNightColor,
    val streakPillBg: DayNightColor,
    val streakPillText: DayNightColor,
    val tierLabelText: DayNightColor,
    val bottomPillBg: DayNightColor,
    val bottomPillText: DayNightColor
)

private fun resolveWidgetPalette(snapshot: HomeWidgetStatusSnapshot): WidgetVisualPalette {
    val paperTheme = CalendarPaperTheme.fromId(snapshot.paperThemeId)
    val cardSurface = DayNightColor(
        day = Color(paperTheme.lightCardArgb),
        night = Color(paperTheme.darkCardArgb)
    )

    val streakBg = when {
        snapshot.streakDays <= 0 -> DayNightColor(Color(0xFFF1F5F2), Color(0xFF28322B))
        snapshot.flameStage == StreakFlameStage.CROWN -> DayNightColor(Color(0xFFFFF4D6), Color(0xFF3E3012))
        snapshot.flameStage == StreakFlameStage.BLUE -> DayNightColor(Color(0xFFE0F2FE), Color(0xFF192B45))
        else -> DayNightColor(Color(0xFFFFEFE3), Color(0xFF3C2518))
    }
    val streakText = when {
        snapshot.streakDays <= 0 -> DayNightColor(Color(0xFF5D6B61), Color(0xFFA8B5AC))
        snapshot.flameStage == StreakFlameStage.CROWN -> DayNightColor(Color(0xFFB45309), Color(0xFFFACC15))
        snapshot.flameStage == StreakFlameStage.BLUE -> DayNightColor(Color(0xFF0369A1), Color(0xFF7DD3FC))
        else -> DayNightColor(Color(0xFFC2410C), Color(0xFFFB923C))
    }

    val border: DayNightColor
    val badgeBg: DayNightColor
    val badgeText: DayNightColor
    val tierText: DayNightColor
    when (snapshot.boundaryZone) {
        WidgetBoundaryZone.FRESH_DAY -> {
            border = DayNightColor(Color(0xFF22A06B), Color(0xFF4ADE80))
            badgeBg = DayNightColor(Color(0xFFE6F8ED), Color(0xFF1E3528))
            badgeText = DayNightColor(Color(0xFF15803D), Color(0xFF86EFAC))
            tierText = DayNightColor(Color(0xFF15803D), Color(0xFF86EFAC))
        }
        WidgetBoundaryZone.RELAXED -> {
            border = DayNightColor(Color(0xFF16A34A), Color(0xFF4ADE80))
            badgeBg = DayNightColor(Color(0xFFE6F8ED), Color(0xFF1E3528))
            badgeText = DayNightColor(Color(0xFF15803D), Color(0xFF86EFAC))
            tierText = DayNightColor(Color(0xFF15803D), Color(0xFF86EFAC))
        }
        WidgetBoundaryZone.CAUTION -> {
            border = DayNightColor(Color(0xFFD97706), Color(0xFFFBBF24))
            badgeBg = DayNightColor(Color(0xFFFFF3D6), Color(0xFF3D2E12))
            badgeText = DayNightColor(Color(0xFFB45309), Color(0xFFFDE68A))
            tierText = DayNightColor(Color(0xFFB45309), Color(0xFFFCD34D))
        }
        WidgetBoundaryZone.DANGER -> {
            border = DayNightColor(Color(0xFFDC2626), Color(0xFFF87171))
            badgeBg = DayNightColor(Color(0xFFFEE2E2), Color(0xFF3E1D21))
            badgeText = DayNightColor(Color(0xFFB91C1C), Color(0xFFFCA5A5))
            tierText = DayNightColor(Color(0xFFB91C1C), Color(0xFFFCA5A5))
        }
    }

    val finalBottomBg = if (snapshot.hasPendingYesterdayStamp) {
        DayNightColor(Color(0xFFDFF7E8), Color(0xFF1E3A2A))
    } else {
        badgeBg
    }
    val finalBottomText = if (snapshot.hasPendingYesterdayStamp) {
        DayNightColor(Color(0xFF15803D), Color(0xFF4ADE80))
    } else {
        badgeText
    }

    return WidgetVisualPalette(
        outerBorder = border,
        cardSurface = cardSurface,
        streakPillBg = streakBg,
        streakPillText = streakText,
        tierLabelText = tierText,
        bottomPillBg = finalBottomBg,
        bottomPillText = finalBottomText
    )
}

@Composable
private fun ItvStatusWidgetContent(
    snapshot: HomeWidgetStatusSnapshot,
    avatarBitmap: Bitmap
) {
    val palette = resolveWidgetPalette(snapshot = snapshot)

    // 외곽 테두리(2dp)를 깔끔하게 표현하는 2중 라운드 박스 구조
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(22.dp)
            .background(palette.outerBorder.asProvider())
            .padding(2.dp)
            .clickable(actionStartActivity<MainActivity>()),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(20.dp)
                .background(palette.cardSurface.asProvider())
                .padding(horizontal = 9.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. 상단 바: 좌측 스트릭 불꽃 + 우측 5단계 표정 라벨
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(999.dp)
                        .background(palette.streakPillBg.asProvider())
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = snapshot.streakPillText,
                        style = TextStyle(
                            color = palette.streakPillText.asProvider(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }

                Spacer(modifier = GlanceModifier.defaultWeight())

                Text(
                    text = snapshot.tierShortLabel,
                    style = TextStyle(
                        color = palette.tierLabelText.asProvider(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }

            Spacer(modifier = GlanceModifier.height(4.dp))

            // 2. 중앙 메인: ITV 실제 5단계 강아지 표정 원형 아바타
            Image(
                provider = ImageProvider(avatarBitmap),
                contentDescription = "오늘의 강아지 표정: ${snapshot.tierShortLabel}",
                contentScale = ContentScale.Fit,
                modifier = GlanceModifier.size(72.dp)
            )

            Spacer(modifier = GlanceModifier.height(4.dp))

            // 3. 하단 상태 배지: 74점 경계 기준 여유/주의/위험 또는 어제 미수령 도장 알림
            Box(
                modifier = GlanceModifier
                    .cornerRadius(999.dp)
                    .background(palette.bottomPillBg.asProvider())
                    .padding(horizontal = 9.dp, vertical = 2.5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = snapshot.bottomBadgeText,
                    style = TextStyle(
                        color = palette.bottomPillText.asProvider(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
        }
    }
}
