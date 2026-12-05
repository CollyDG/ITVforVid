package com.example.itv.domain.reward

import kotlin.math.roundToLong

/**
 * 경험치/레벨 달성으로만 해금되는 프로필 테두리(프레임) 스타일.
 * 포인트나 유료 결제로 구매할 수 없으며 오직 레벨 성장으로만 열립니다.
 */
enum class LevelProfileFrame(
    val id: String,
    val requiredLevel: Int,
    val title: String,
    val emoji: String,
    val description: String
) {
    WOOD_CLASSIC(
        id = "wood_classic",
        requiredLevel = 1,
        title = "기본 나무 테두리",
        emoji = "🪵",
        description = "따뜻한 원목 결이 살아있는 첫 프로필 테두리"
    ),
    SPROUT_WOOD(
        id = "sprout_wood",
        requiredLevel = 3,
        title = "새싹 우드 테두리",
        emoji = "🌱",
        description = "나무 테두리 위로 파릇한 새싹이 돋아난 스타일"
    ),
    WARM_SUNLIGHT(
        id = "warm_sunlight",
        requiredLevel = 5,
        title = "따뜻한 햇살 테두리",
        emoji = "☀️",
        description = "포근한 노을빛 햇살 꽃잎이 감싸는 황금 링"
    ),
    NIGHT_STAR(
        id = "night_star",
        requiredLevel = 8,
        title = "밤하늘 별빛 테두리",
        emoji = "🌙",
        description = "깊은 남빛 밤하늘에 초승달과 별이 반짝이는 테두리"
    ),
    SILVER_RIBBON(
        id = "silver_ribbon",
        requiredLevel = 10,
        title = "은빛 리본 테두리",
        emoji = "🎀",
        description = "맑은 은장 테두리 위에 하늘빛 리본을 얹은 스타일"
    ),
    GOLDEN_LAUREL(
        id = "golden_laurel",
        requiredLevel = 15,
        title = "황금 월계수 테두리",
        emoji = "🌿",
        description = "꾸준한 습관을 기리는 황금 월계관 잎사귀 프레임"
    ),
    ROYAL_CROWN(
        id = "royal_crown",
        requiredLevel = 20,
        title = "보석 왕관 테두리",
        emoji = "👑",
        description = "루비 보석과 미니 왕관이 빛나는 평생 단짝 프레임"
    ),
    AURORA_MASTER(
        id = "aurora_master",
        requiredLevel = 30,
        title = "오로라 스페셜 테두리",
        emoji = "✨",
        description = "전설의 웰빙 마스터만 착용하는 신비로운 오로라 링"
    );

    companion object {
        fun fromIdOrNull(id: String?): LevelProfileFrame? =
            entries.firstOrNull { it.id == id }
    }
}

/**
 * 특정 레벨 도달 시 해금되는 칭호·프로필 테두리·실용 혜택 명세.
 */
data class LevelMilestoneReward(
    val requiredLevel: Int,
    val title: String,
    val titleEmoji: String,
    val profileFrame: LevelProfileFrame,
    val maxDogChews: Int,
    val pointBonusPercent: Int,
    val specialPerkLabel: String? = null,
    val summaryDescription: String
)

/**
 * 현재 유저 레벨과 선택 상태에 따른 실효 혜택/장착 정보 스냅샷.
 */
data class LevelPerksSnapshot(
    val level: Int,
    val highestUnlockedMilestone: LevelMilestoneReward,
    val equippedTitleMilestone: LevelMilestoneReward,
    val equippedFrame: LevelProfileFrame,
    val maxDogChews: Int,
    val pointBonusPercent: Int,
    val unlockedMilestones: List<LevelMilestoneReward>,
    val nextMilestone: LevelMilestoneReward?
) {
    val isTitleUnlocked: (Int) -> Boolean
        get() = { reqLevel -> level >= reqLevel }
}

/**
 * 레벨업 축하 팝업에 전달되는 이벤트 모델 (실제 레벨업 및 테스트 탭 미리보기 공용).
 */
data class LevelUpCelebrationEvent(
    val oldLevel: Int,
    val newLevel: Int,
    val levelUpBonusPoints: Long,
    val newlyUnlockedMilestones: List<LevelMilestoneReward>,
    val previousMaxDogChews: Int,
    val newMaxDogChews: Int,
    val previousPointBonusPercent: Int,
    val newPointBonusPercent: Int,
    val nextMilestoneAfter: LevelMilestoneReward?,
    val isTestPreview: Boolean = false
) {
    val gainedLevels: Int get() = (newLevel - oldLevel).coerceAtLeast(1)
    val primaryUnlockedMilestone: LevelMilestoneReward? get() = newlyUnlockedMilestones.lastOrNull()
    val didIncreaseDogChewCap: Boolean get() = newMaxDogChews > previousMaxDogChews
    val didIncreasePointBonus: Boolean get() = newPointBonusPercent > previousPointBonusPercent
}

/**
 * 레벨별 보상·칭호·프로필 테두리·개껌 보유 한도·포인트 보너스 중앙 정책 (순수 도메인 로직).
 */
object LevelRewardPolicy {
    /** 매 레벨업 시 자동 지급되는 축하 보너스 포인트 */
    const val LEVEL_UP_BONUS_POINTS: Long = 50L

    /** 레벨별 개껌(스트릭 보호권) 최대 보유 상한 (클라우드 동기화/저장소 공용 상한) */
    const val ABSOLUTE_MAX_DOG_CHEWS: Int = 5

    val MILESTONES: List<LevelMilestoneReward> = listOf(
        LevelMilestoneReward(
            requiredLevel = 1,
            title = "어색한 첫 만남",
            titleEmoji = "🐾",
            profileFrame = LevelProfileFrame.WOOD_CLASSIC,
            maxDogChews = 2,
            pointBonusPercent = 0,
            specialPerkLabel = null,
            summaryDescription = "강아지와 건강한 디지털 습관 여정을 시작했어요."
        ),
        LevelMilestoneReward(
            requiredLevel = 3,
            title = "말 트인 사이",
            titleEmoji = "🌱",
            profileFrame = LevelProfileFrame.SPROUT_WOOD,
            maxDogChews = 2,
            pointBonusPercent = 5,
            specialPerkLabel = "캐릭터 터치 리액션 확장",
            summaryDescription = "포인트 획득 +5% 보너스와 새싹 우드 테두리가 열려요."
        ),
        LevelMilestoneReward(
            requiredLevel = 5,
            title = "단짝 산책 메이트",
            titleEmoji = "☀️",
            profileFrame = LevelProfileFrame.WARM_SUNLIGHT,
            maxDogChews = 3,
            pointBonusPercent = 5,
            specialPerkLabel = "친근한 코칭 대사 해금",
            summaryDescription = "개껌 최대 보유 한도가 3개로 늘어나고 햇살 테두리가 열려요."
        ),
        LevelMilestoneReward(
            requiredLevel = 8,
            title = "습관 지킴이",
            titleEmoji = "🌙",
            profileFrame = LevelProfileFrame.NIGHT_STAR,
            maxDogChews = 3,
            pointBonusPercent = 10,
            specialPerkLabel = "야간 응원 대사 추가",
            summaryDescription = "포인트 획득 +10% 보너스와 밤하늘 별빛 테두리가 열려요."
        ),
        LevelMilestoneReward(
            requiredLevel = 10,
            title = "마음 통하는 파트너",
            titleEmoji = "🎀",
            profileFrame = LevelProfileFrame.SILVER_RIBBON,
            maxDogChews = 3,
            pointBonusPercent = 10,
            specialPerkLabel = "아침 도장 스페셜 반짝임",
            summaryDescription = "은빛 리본 테두리와 파트너 전용 칭호를 착용할 수 있어요."
        ),
        LevelMilestoneReward(
            requiredLevel = 15,
            title = "든든한 룸메이트",
            titleEmoji = "🌿",
            profileFrame = LevelProfileFrame.GOLDEN_LAUREL,
            maxDogChews = 4,
            pointBonusPercent = 15,
            specialPerkLabel = "개껌 한도 4개 확장",
            summaryDescription = "개껌 최대 보유 4개 · 포인트 +15% · 황금 월계수 테두리가 열려요."
        ),
        LevelMilestoneReward(
            requiredLevel = 20,
            title = "평생 단짝",
            titleEmoji = "👑",
            profileFrame = LevelProfileFrame.ROYAL_CROWN,
            maxDogChews = 5,
            pointBonusPercent = 20,
            specialPerkLabel = "개껌 한도 최대 5개 달성",
            summaryDescription = "개껌 최대 5개 · 포인트 +20% · 보석 왕관 테두리가 열려요."
        ),
        LevelMilestoneReward(
            requiredLevel = 30,
            title = "전설의 웰빙 마스터",
            titleEmoji = "✨",
            profileFrame = LevelProfileFrame.AURORA_MASTER,
            maxDogChews = 5,
            pointBonusPercent = 20,
            specialPerkLabel = "전설 마스터 강조 칭호",
            summaryDescription = "최고 등급 오로라 스페셜 테두리와 마스터 칭호를 획득해요."
        )
    )

    fun highestMilestoneFor(level: Int): LevelMilestoneReward {
        val safeLevel = level.coerceAtLeast(1)
        return MILESTONES.lastOrNull { it.requiredLevel <= safeLevel } ?: MILESTONES.first()
    }

    fun nextMilestoneAfter(level: Int): LevelMilestoneReward? {
        val safeLevel = level.coerceAtLeast(1)
        return MILESTONES.firstOrNull { it.requiredLevel > safeLevel }
    }

    fun unlockedMilestonesFor(level: Int): List<LevelMilestoneReward> {
        val safeLevel = level.coerceAtLeast(1)
        return MILESTONES.filter { it.requiredLevel <= safeLevel }
    }

    fun maxDogChewsForLevel(level: Int): Int = highestMilestoneFor(level).maxDogChews

    fun pointBonusPercentForLevel(level: Int): Int = highestMilestoneFor(level).pointBonusPercent

    /**
     * 기본 획득 포인트에 현재 레벨의 포인트 보너스(%)를 반영합니다.
     * Lv.1~2(0%)에서는 입력값 그대로 반환됩니다.
     */
    fun applyPointBonus(basePoints: Long, level: Int): Long {
        if (basePoints <= 0L) return 0L
        val pct = pointBonusPercentForLevel(level)
        if (pct <= 0) return basePoints
        return (basePoints * (100.0 + pct) / 100.0).roundToLong()
    }

    fun buildPerks(
        level: Int,
        selectedTitleLevel: Int? = null,
        selectedFrameId: String? = null
    ): LevelPerksSnapshot {
        val safeLevel = level.coerceAtLeast(1)
        val unlocked = unlockedMilestonesFor(safeLevel)
        val highest = unlocked.lastOrNull() ?: MILESTONES.first()
        val equippedTitle = selectedTitleLevel
            ?.let { req -> unlocked.firstOrNull { it.requiredLevel == req } }
            ?: highest
        val equippedFrame = LevelProfileFrame.fromIdOrNull(selectedFrameId)
            ?.takeIf { it.requiredLevel <= safeLevel }
            ?: highest.profileFrame

        return LevelPerksSnapshot(
            level = safeLevel,
            highestUnlockedMilestone = highest,
            equippedTitleMilestone = equippedTitle,
            equippedFrame = equippedFrame,
            maxDogChews = highest.maxDogChews,
            pointBonusPercent = highest.pointBonusPercent,
            unlockedMilestones = unlocked,
            nextMilestone = nextMilestoneAfter(safeLevel)
        )
    }

    fun buildLevelUpEvent(
        oldLevel: Int,
        newLevel: Int,
        isTestPreview: Boolean = false
    ): LevelUpCelebrationEvent {
        val safeOld = oldLevel.coerceAtLeast(1)
        val safeNew = newLevel.coerceAtLeast(safeOld + 1)
        val gainedLevels = (safeNew - safeOld).coerceAtLeast(1)
        val unlocked = MILESTONES.filter { it.requiredLevel in (safeOld + 1)..safeNew }
        return LevelUpCelebrationEvent(
            oldLevel = safeOld,
            newLevel = safeNew,
            levelUpBonusPoints = gainedLevels * LEVEL_UP_BONUS_POINTS,
            newlyUnlockedMilestones = unlocked,
            previousMaxDogChews = maxDogChewsForLevel(safeOld),
            newMaxDogChews = maxDogChewsForLevel(safeNew),
            previousPointBonusPercent = pointBonusPercentForLevel(safeOld),
            newPointBonusPercent = pointBonusPercentForLevel(safeNew),
            nextMilestoneAfter = nextMilestoneAfter(safeNew),
            isTestPreview = isTestPreview
        )
    }
}
