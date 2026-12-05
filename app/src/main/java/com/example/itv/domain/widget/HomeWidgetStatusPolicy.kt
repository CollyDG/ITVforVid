package com.example.itv.domain.widget

import com.example.itv.domain.customization.CalendarPaperTheme
import com.example.itv.domain.records.DailyHealthAssessment
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.reward.StreakFlameStage
import com.example.itv.presentation.components.PuppyMood

/**
 * 2×2 홈 화면 위젯의 74점(웃음/슬픔 경계선) 기반 3단계 경고 톤.
 * 강아지 얼굴 표정은 ITV 캘린더 5단계([PuppyMood])를 100% 그대로 사용하고,
 * 배경·테두리·하단 배지는 74점 경계선 대비 여유 폭으로 직관적인 3단 신호등을 제공합니다.
 */
internal enum class WidgetBoundaryZone(val label: String) {
    /** 아직 오늘 사용 기록이 없는 막 시작한 상태 */
    FRESH_DAY("시작"),

    /** 74점 경계선보다 5점 이상 여유 (예측 79점+, 스트릭 안전권) */
    RELAXED("여유"),

    /** 웃음(74점) 이상이지만 경계선 턱걸이 (74~78점, 조금만 더 쓰면 슬픔으로 하락) */
    CAUTION("주의"),

    /** 73점 이하이거나 심각 트리거로 슬픔/화남/아픔 예측 (지금 쉬어야 회복 가능) */
    DANGER("위험");

    companion object {
        fun fromNameOrDefault(raw: String?): WidgetBoundaryZone =
            entries.firstOrNull { it.name == raw } ?: FRESH_DAY
    }
}

/**
 * 홈 화면 2×2 위젯에 렌더링할 불변 상태 스냅샷.
 * [fingerprint]가 직전 푸시와 동일하면 DataStore/RemoteViews IPC를 생략해 배터리 소모를 최소화합니다.
 */
internal data class HomeWidgetStatusSnapshot(
    val dateIso: String,
    val streakDays: Int,
    val flameStage: StreakFlameStage,
    val mood: PuppyMood,
    val tierShortLabel: String,
    val boundaryZone: WidgetBoundaryZone,
    val predictedScore: Int, // -1 when NO_DATA
    val marginFromBoundary: Int,
    val hasPendingYesterdayStamp: Boolean,
    val paperThemeId: String
) {
    val bottomBadgeText: String
        get() = HomeWidgetStatusPolicy.formatBottomBadgeText(
            boundaryZone = boundaryZone,
            marginFromBoundary = marginFromBoundary,
            hasPendingYesterdayStamp = hasPendingYesterdayStamp
        )

    val streakPillText: String
        get() = HomeWidgetStatusPolicy.formatStreakPillText(
            streakDays = streakDays,
            flameStage = flameStage
        )

    /** 위젯 UI가 실제로 달라졌을 때만 RemoteViews를 갱신하기 위한 경량 지문 */
    fun fingerprint(): String = buildString(64) {
        append(dateIso).append('|')
        append(streakDays).append('|')
        append(flameStage.name).append('|')
        append(mood.name).append('|')
        append(tierShortLabel).append('|')
        append(boundaryZone.name).append('|')
        append(predictedScore).append('|')
        append(hasPendingYesterdayStamp).append('|')
        append(paperThemeId)
    }

    companion object {
        fun empty(
            dateIso: String = "",
            paperThemeId: String = CalendarPaperTheme.DEFAULT.id
        ): HomeWidgetStatusSnapshot = HomeWidgetStatusSnapshot(
            dateIso = dateIso,
            streakDays = 0,
            flameStage = StreakFlameStage.NONE,
            mood = PuppyMood.SMILE,
            tierShortLabel = "시작",
            boundaryZone = WidgetBoundaryZone.FRESH_DAY,
            predictedScore = -1,
            marginFromBoundary = 0,
            hasPendingYesterdayStamp = false,
            paperThemeId = paperThemeId
        )
    }
}

/**
 * ITV 캘린더 5단계 표정 + 74점(웃음/슬픔 경계선) 기반 3단계 경고 톤 판정 순수 도메인 정책 (B안).
 */
internal object HomeWidgetStatusPolicy {

    /** DailyHealthEvaluator의 웃음(SILVER) 하한이자 스트릭 유지 분기점 */
    const val SMILE_BOUNDARY_SCORE: Int = 74

    /** 경계선 대비 +5점(79점) 이상이면 안정권(여유), +0~+4점(74~78점)이면 경계 주의 */
    const val RELAXED_MIN_MARGIN: Int = 5
    const val RELAXED_MIN_SCORE: Int = SMILE_BOUNDARY_SCORE + RELAXED_MIN_MARGIN // 79

    fun resolve(
        dateIso: String,
        todayAssessment: DailyHealthAssessment?,
        streakDays: Int,
        flameStage: StreakFlameStage,
        hasPendingYesterdayStamp: Boolean,
        paperThemeId: String = CalendarPaperTheme.DEFAULT.id
    ): HomeWidgetStatusSnapshot {
        val safeStreak = streakDays.coerceAtLeast(0)
        val effectiveTier = when {
            todayAssessment == null -> DailyHealthTier.NO_DATA
            todayAssessment.tier == DailyHealthTier.NO_DATA -> DailyHealthTier.NO_DATA
            todayAssessment.tier == DailyHealthTier.IN_PROGRESS -> todayAssessment.projectedTier
            else -> todayAssessment.tier
        }

        if (effectiveTier == DailyHealthTier.NO_DATA || todayAssessment == null) {
            return HomeWidgetStatusSnapshot(
                dateIso = dateIso,
                streakDays = safeStreak,
                flameStage = flameStage,
                mood = PuppyMood.SMILE,
                tierShortLabel = "시작",
                boundaryZone = WidgetBoundaryZone.FRESH_DAY,
                predictedScore = -1,
                marginFromBoundary = 0,
                hasPendingYesterdayStamp = hasPendingYesterdayStamp,
                paperThemeId = paperThemeId
            )
        }

        val score = todayAssessment.score.coerceIn(0, 100)
        val margin = score - SMILE_BOUNDARY_SCORE
        val mood = mapTierToMood(effectiveTier)
        val tierShortLabel = mapTierToWidgetLabel(effectiveTier)
        val zone = resolveBoundaryZone(score = score, effectiveTier = effectiveTier)

        return HomeWidgetStatusSnapshot(
            dateIso = dateIso,
            streakDays = safeStreak,
            flameStage = flameStage,
            mood = mood,
            tierShortLabel = tierShortLabel,
            boundaryZone = zone,
            predictedScore = score,
            marginFromBoundary = margin,
            hasPendingYesterdayStamp = hasPendingYesterdayStamp,
            paperThemeId = paperThemeId
        )
    }

    fun mapTierToMood(tier: DailyHealthTier): PuppyMood = when (tier) {
        DailyHealthTier.GOLD -> PuppyMood.BRIGHT
        DailyHealthTier.SILVER -> PuppyMood.SMILE
        DailyHealthTier.BRONZE -> PuppyMood.SAD
        DailyHealthTier.WARNING -> PuppyMood.ANGRY
        DailyHealthTier.CRITICAL -> PuppyMood.SICK
        DailyHealthTier.IN_PROGRESS, DailyHealthTier.NO_DATA -> PuppyMood.SMILE
    }

    fun mapTierToWidgetLabel(tier: DailyHealthTier): String = when (tier) {
        DailyHealthTier.GOLD -> "해맑"
        DailyHealthTier.SILVER -> "웃음"
        DailyHealthTier.BRONZE -> "슬픔"
        DailyHealthTier.WARNING -> "화남"
        DailyHealthTier.CRITICAL -> "아픔"
        DailyHealthTier.IN_PROGRESS, DailyHealthTier.NO_DATA -> "시작"
    }

    /**
     * 74점(웃음/슬픔 경계) 기준으로 여유/주의/위험 3단계를 계산합니다.
     * 점수가 74점 이상이더라도 `severeTriggers` 등으로 티어가 슬픔/화남/아픔으로 강등된 경우
     * 내일 실제 스탬프와 일치하도록 [WidgetBoundaryZone.DANGER]로 판정합니다.
     */
    fun resolveBoundaryZone(
        score: Int,
        effectiveTier: DailyHealthTier
    ): WidgetBoundaryZone {
        if (effectiveTier == DailyHealthTier.NO_DATA) return WidgetBoundaryZone.FRESH_DAY
        val isPositiveTier = effectiveTier == DailyHealthTier.GOLD || effectiveTier == DailyHealthTier.SILVER
        if (!isPositiveTier || score < SMILE_BOUNDARY_SCORE) {
            return WidgetBoundaryZone.DANGER
        }
        return if (score >= RELAXED_MIN_SCORE) {
            WidgetBoundaryZone.RELAXED
        } else {
            WidgetBoundaryZone.CAUTION
        }
    }

    fun formatStreakPillText(streakDays: Int, flameStage: StreakFlameStage): String {
        val safeDays = streakDays.coerceAtLeast(0)
        return if (safeDays <= 0) {
            "🐾 0일"
        } else {
            "${flameStage.emoji} ${safeDays}일"
        }
    }

    fun formatBottomBadgeText(
        boundaryZone: WidgetBoundaryZone,
        marginFromBoundary: Int,
        hasPendingYesterdayStamp: Boolean
    ): String {
        if (hasPendingYesterdayStamp) {
            return "🐾 도장 찍기!"
        }
        return when (boundaryZone) {
            WidgetBoundaryZone.FRESH_DAY -> "오늘 시작"
            WidgetBoundaryZone.RELAXED -> "여유 +${marginFromBoundary.coerceAtLeast(0)}"
            WidgetBoundaryZone.CAUTION -> "주의 +${marginFromBoundary.coerceAtLeast(0)}"
            WidgetBoundaryZone.DANGER -> {
                if (marginFromBoundary < 0) {
                    "위험 $marginFromBoundary"
                } else {
                    "위험 · 쉬기"
                }
            }
        }
    }
}
