package com.example.itv.domain.reward

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StampInkStylePolicyTest {

    @Test
    fun zeroStreakOnlyUnlocksDefaultBorder() {
        val unlocked = StampInkStylePolicy.unlockedStyles(highestStreak = 0)
        assertEquals(listOf(StampInkStyle.FOREST_DEFAULT), unlocked)
        assertTrue(StampInkStylePolicy.isUnlocked(StampInkStyle.FOREST_DEFAULT, highestStreak = 0))
        assertFalse(StampInkStylePolicy.isUnlocked(StampInkStyle.SAKURA_BLOSSOM, highestStreak = 0))
        assertFalse(StampInkStylePolicy.isUnlocked(StampInkStyle.ROYAL_GOLD, highestStreak = 29))
    }

    @Test
    fun streakThresholdsUnlockExactBorderStyles() {
        assertEquals(
            listOf(StampInkStyle.FOREST_DEFAULT, StampInkStyle.SAKURA_BLOSSOM),
            StampInkStylePolicy.unlockedStyles(highestStreak = 3)
        )
        assertEquals(
            listOf(
                StampInkStyle.FOREST_DEFAULT,
                StampInkStyle.SAKURA_BLOSSOM,
                StampInkStyle.STARLIGHT_DAWN
            ),
            StampInkStylePolicy.unlockedStyles(highestStreak = 7)
        )
        assertEquals(
            listOf(
                StampInkStyle.FOREST_DEFAULT,
                StampInkStyle.SAKURA_BLOSSOM,
                StampInkStyle.STARLIGHT_DAWN,
                StampInkStyle.MUGUNGHWA_BLOOM
            ),
            StampInkStylePolicy.unlockedStyles(highestStreak = 14)
        )
        assertEquals(
            StampInkStyle.entries.toList(),
            StampInkStylePolicy.unlockedStyles(highestStreak = 30)
        )
    }

    @Test
    fun persistedUnlockStaysPermanentEvenWhenCurrentStreakDrops() {
        val persisted = setOf(StampInkStyle.FOREST_DEFAULT.id, StampInkStyle.STARLIGHT_DAWN.id)
        assertTrue(
            StampInkStylePolicy.isUnlocked(
                style = StampInkStyle.STARLIGHT_DAWN,
                highestStreak = 0,
                persistedUnlockedIds = persisted
            )
        )
        assertEquals(
            StampInkStyle.STARLIGHT_DAWN,
            StampInkStylePolicy.resolveSelectedStyle(
                requestedStyleId = StampInkStyle.STARLIGHT_DAWN.id,
                highestStreak = 0,
                persistedUnlockedIds = persisted
            )
        )
    }

    @Test
    fun legacyVintageFountainIdMapsCleanlyToMugunghwaBorder() {
        assertEquals(StampInkStyle.MUGUNGHWA_BLOOM, StampInkStyle.fromId("vintage_fountain"))
        assertTrue(
            StampInkStylePolicy.isUnlocked(
                style = StampInkStyle.MUGUNGHWA_BLOOM,
                highestStreak = 0,
                persistedUnlockedIds = setOf("vintage_fountain")
            )
        )
    }

    @Test
    fun lockedSelectionFallsBackToDefaultBorder() {
        assertEquals(
            StampInkStyle.FOREST_DEFAULT,
            StampInkStylePolicy.resolveSelectedStyle(
                requestedStyleId = StampInkStyle.ROYAL_GOLD.id,
                highestStreak = 10,
                persistedUnlockedIds = emptySet()
            )
        )
    }

    @Test
    fun newlyUnlockedStylesExcludesAlreadyUnlockedAndDefault() {
        val newly = StampInkStylePolicy.newlyUnlockedStyles(
            highestStreak = 7,
            previouslyUnlockedIds = setOf(StampInkStyle.FOREST_DEFAULT.id, StampInkStyle.SAKURA_BLOSSOM.id)
        )
        assertEquals(listOf(StampInkStyle.STARLIGHT_DAWN), newly)
    }

    @Test
    fun milestoneMappingMatchesStreakExclusiveBorderDays() {
        assertEquals(StampInkStyle.SAKURA_BLOSSOM, StampInkStylePolicy.unlockedForMilestone(3))
        assertEquals(StampInkStyle.STARLIGHT_DAWN, StampInkStylePolicy.unlockedForMilestone(7))
        assertEquals(StampInkStyle.MUGUNGHWA_BLOOM, StampInkStylePolicy.unlockedForMilestone(14))
        assertEquals(StampInkStyle.ROYAL_GOLD, StampInkStylePolicy.unlockedForMilestone(30))
        assertNull(StampInkStylePolicy.unlockedForMilestone(0))
        assertNull(StampInkStylePolicy.unlockedForMilestone(60))
    }

    @Test
    fun catalogProgressComputesRemainingDaysAndFractionAccurately() {
        val catalog = StampInkStylePolicy.buildCatalogProgress(
            selectedStyle = StampInkStyle.SAKURA_BLOSSOM,
            highestStreak = 5
        )
        val sakura = catalog.first { it.style == StampInkStyle.SAKURA_BLOSSOM }
        assertTrue(sakura.isUnlocked)
        assertTrue(sakura.isSelected)
        assertEquals(0, sakura.remainingDays)
        assertEquals(1f, sakura.progressFraction, 0.001f)

        val starlight = catalog.first { it.style == StampInkStyle.STARLIGHT_DAWN }
        assertFalse(starlight.isUnlocked)
        assertFalse(starlight.isSelected)
        assertEquals(2, starlight.remainingDays)
        assertEquals(5f / 7f, starlight.progressFraction, 0.001f)
    }
}
