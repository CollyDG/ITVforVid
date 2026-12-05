package com.example.itv.domain.reward

/**
 * Decorative outer border style drawn around the existing rubber-stamp badge.
 */
enum class StampInkFrameStyle {
    NONE,
    SAKURA_WREATH,
    STARLIGHT_RING,
    MUGUNGHWA_WREATH,
    ROYAL_CROWN_DOUBLE
}

/**
 * Streak-exclusive calendar stamp border styles.
 *
 * Keeps the existing 5-tier health stamp colors intact and decorates the outer border.
 * Points cannot purchase these borders — they are unlocked solely by reaching
 * consecutive healthy stamp streak milestones (and stay permanently unlocked once earned).
 */
enum class StampInkStyle(
    val id: String,
    val title: String,
    val emoji: String,
    val description: String,
    val requiredStreakDays: Int,
    val frameStyle: StampInkFrameStyle
) {
    FOREST_DEFAULT(
        id = "forest_default",
        title = "기본 테두리",
        emoji = "🌿",
        description = "기존 도장을 깔끔하게 그대로 보여주는 기본 스타일이에요.",
        requiredStreakDays = 0,
        frameStyle = StampInkFrameStyle.NONE
    ),
    SAKURA_BLOSSOM(
        id = "sakura_blossom",
        title = "봄 벚꽃 테두리",
        emoji = "🌸",
        description = "화사한 벚꽃 송이와 흩날리는 꽃잎이 감싸는 봄 테두리",
        requiredStreakDays = 3,
        frameStyle = StampInkFrameStyle.SAKURA_WREATH
    ),
    STARLIGHT_DAWN(
        id = "starlight_dawn",
        title = "새벽 별빛 테두리",
        emoji = "🌙",
        description = "고요한 새벽빛 링 위에 초승달과 반짝이는 별빛 테두리",
        requiredStreakDays = 7,
        frameStyle = StampInkFrameStyle.STARLIGHT_RING
    ),
    MUGUNGHWA_BLOOM(
        id = "mugunghwa_bloom",
        title = "무궁화 테두리",
        emoji = "🌺",
        description = "연분홍 꽃잎과 붉은 단심, 초록 잎이 어우러진 무궁화 테두리",
        requiredStreakDays = 14,
        frameStyle = StampInkFrameStyle.MUGUNGHWA_WREATH
    ),
    ROYAL_GOLD(
        id = "royal_gold",
        title = "황금 왕관 테두리",
        emoji = "👑",
        description = "찬란한 황금 이중 링 위에 반짝이는 왕관이 장식된 테두리",
        requiredStreakDays = 30,
        frameStyle = StampInkFrameStyle.ROYAL_CROWN_DOUBLE
    );

    companion object {
        val DEFAULT: StampInkStyle = FOREST_DEFAULT

        fun fromId(id: String?): StampInkStyle = when (id) {
            // Backward compatibility for earlier saved dev preference
            "vintage_fountain" -> MUGUNGHWA_BLOOM
            else -> entries.firstOrNull { it.id == id } ?: DEFAULT
        }
    }
}

data class StampInkStyleProgress(
    val style: StampInkStyle,
    val isUnlocked: Boolean,
    val isSelected: Boolean,
    val currentBestStreak: Int,
    val remainingDays: Int,
    val progressFraction: Float
)

/**
 * Pure domain policy for streak-only stamp border unlocks & selection validation.
 */
object StampInkStylePolicy {

    private fun normalizedUnlockedIds(persistedUnlockedIds: Set<String>): Set<String> =
        if ("vintage_fountain" in persistedUnlockedIds) {
            persistedUnlockedIds + StampInkStyle.MUGUNGHWA_BLOOM.id
        } else {
            persistedUnlockedIds
        }

    fun isUnlocked(
        style: StampInkStyle,
        highestStreak: Int,
        persistedUnlockedIds: Set<String> = emptySet()
    ): Boolean {
        val safeStreak = highestStreak.coerceAtLeast(0)
        val normalized = normalizedUnlockedIds(persistedUnlockedIds)
        return style.requiredStreakDays <= 0 ||
            safeStreak >= style.requiredStreakDays ||
            style.id in normalized
    }

    fun unlockedStyles(
        highestStreak: Int,
        persistedUnlockedIds: Set<String> = emptySet()
    ): List<StampInkStyle> = StampInkStyle.entries.filter {
        isUnlocked(it, highestStreak, persistedUnlockedIds)
    }

    fun newlyUnlockedStyles(
        highestStreak: Int,
        previouslyUnlockedIds: Set<String>
    ): List<StampInkStyle> {
        val safeStreak = highestStreak.coerceAtLeast(0)
        val normalized = normalizedUnlockedIds(previouslyUnlockedIds)
        return StampInkStyle.entries.filter { style ->
            style.requiredStreakDays > 0 &&
                safeStreak >= style.requiredStreakDays &&
                style.id !in normalized
        }
    }

    fun resolveSelectedStyle(
        requestedStyleId: String?,
        highestStreak: Int,
        persistedUnlockedIds: Set<String> = emptySet()
    ): StampInkStyle {
        val candidate = StampInkStyle.fromId(requestedStyleId)
        return if (isUnlocked(candidate, highestStreak, persistedUnlockedIds)) {
            candidate
        } else {
            StampInkStyle.DEFAULT
        }
    }

    fun unlockedForMilestone(milestoneDays: Int): StampInkStyle? =
        StampInkStyle.entries.firstOrNull { it.requiredStreakDays > 0 && it.requiredStreakDays == milestoneDays }

    fun buildCatalogProgress(
        selectedStyle: StampInkStyle,
        highestStreak: Int,
        persistedUnlockedIds: Set<String> = emptySet()
    ): List<StampInkStyleProgress> {
        val safeStreak = highestStreak.coerceAtLeast(0)
        val effectiveSelected = resolveSelectedStyle(selectedStyle.id, safeStreak, persistedUnlockedIds)
        return StampInkStyle.entries.map { style ->
            val unlocked = isUnlocked(style, safeStreak, persistedUnlockedIds)
            val remaining = if (unlocked || style.requiredStreakDays <= 0) {
                0
            } else {
                (style.requiredStreakDays - safeStreak).coerceAtLeast(0)
            }
            val fraction = when {
                unlocked || style.requiredStreakDays <= 0 -> 1f
                else -> (safeStreak.toFloat() / style.requiredStreakDays.toFloat()).coerceIn(0f, 1f)
            }
            StampInkStyleProgress(
                style = style,
                isUnlocked = unlocked,
                isSelected = effectiveSelected == style,
                currentBestStreak = safeStreak,
                remainingDays = remaining,
                progressFraction = fraction
            )
        }
    }
}
