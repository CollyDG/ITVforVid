package com.example.itv.domain.reward

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelRewardPolicyTest {

    @Test
    fun milestonesAreStrictlyOrderedAndCoverAllFrames() {
        val requiredLevels = LevelRewardPolicy.MILESTONES.map { it.requiredLevel }
        assertEquals(listOf(1, 3, 5, 8, 10, 15, 20, 30), requiredLevels)
        assertEquals(
            LevelProfileFrame.entries.toSet(),
            LevelRewardPolicy.MILESTONES.map { it.profileFrame }.toSet()
        )
    }

    @Test
    fun maxDogChewsScaleByLevelAndNeverExceedAbsoluteCap() {
        assertEquals(2, LevelRewardPolicy.maxDogChewsForLevel(1))
        assertEquals(2, LevelRewardPolicy.maxDogChewsForLevel(4))
        assertEquals(3, LevelRewardPolicy.maxDogChewsForLevel(5))
        assertEquals(3, LevelRewardPolicy.maxDogChewsForLevel(14))
        assertEquals(4, LevelRewardPolicy.maxDogChewsForLevel(15))
        assertEquals(4, LevelRewardPolicy.maxDogChewsForLevel(19))
        assertEquals(5, LevelRewardPolicy.maxDogChewsForLevel(20))
        assertEquals(5, LevelRewardPolicy.maxDogChewsForLevel(30))
        assertEquals(LevelRewardPolicy.ABSOLUTE_MAX_DOG_CHEWS, LevelRewardPolicy.maxDogChewsForLevel(99))
    }

    @Test
    fun pointBonusScalesAndAppliesAccurately() {
        assertEquals(0, LevelRewardPolicy.pointBonusPercentForLevel(1))
        assertEquals(5, LevelRewardPolicy.pointBonusPercentForLevel(3))
        assertEquals(10, LevelRewardPolicy.pointBonusPercentForLevel(8))
        assertEquals(15, LevelRewardPolicy.pointBonusPercentForLevel(15))
        assertEquals(20, LevelRewardPolicy.pointBonusPercentForLevel(20))

        assertEquals(100L, LevelRewardPolicy.applyPointBonus(100L, level = 1))
        assertEquals(105L, LevelRewardPolicy.applyPointBonus(100L, level = 3))
        assertEquals(110L, LevelRewardPolicy.applyPointBonus(100L, level = 8))
        assertEquals(115L, LevelRewardPolicy.applyPointBonus(100L, level = 15))
        assertEquals(120L, LevelRewardPolicy.applyPointBonus(100L, level = 20))
        assertEquals(0L, LevelRewardPolicy.applyPointBonus(0L, level = 20))
    }

    @Test
    fun buildPerksFallsBackToHighestUnlockedWhenSelectionIsLockedOrMissing() {
        val defaultLv5 = LevelRewardPolicy.buildPerks(level = 5)
        assertEquals(5, defaultLv5.equippedTitleMilestone.requiredLevel)
        assertEquals(LevelProfileFrame.WARM_SUNLIGHT, defaultLv5.equippedFrame)
        assertEquals(8, defaultLv5.nextMilestone?.requiredLevel)

        // Selecting an already-unlocked earlier title & frame works
        val customLv10 = LevelRewardPolicy.buildPerks(
            level = 10,
            selectedTitleLevel = 3,
            selectedFrameId = LevelProfileFrame.WOOD_CLASSIC.id
        )
        assertEquals(3, customLv10.equippedTitleMilestone.requiredLevel)
        assertEquals(LevelProfileFrame.WOOD_CLASSIC, customLv10.equippedFrame)

        // Selecting a locked higher-level title or frame falls back to highest unlocked
        val lockedRequest = LevelRewardPolicy.buildPerks(
            level = 5,
            selectedTitleLevel = 20,
            selectedFrameId = LevelProfileFrame.AURORA_MASTER.id
        )
        assertEquals(5, lockedRequest.equippedTitleMilestone.requiredLevel)
        assertEquals(LevelProfileFrame.WARM_SUNLIGHT, lockedRequest.equippedFrame)

        // At Lv.30 there is no next milestone
        val lv30 = LevelRewardPolicy.buildPerks(level = 30)
        assertNull(lv30.nextMilestone)
    }

    @Test
    fun buildLevelUpEventDetectsSingleAndMultiLevelUnlocksAndBonusPoints() {
        // Regular level-up without milestone unlock (Lv.1 -> Lv.2)
        val regular = LevelRewardPolicy.buildLevelUpEvent(oldLevel = 1, newLevel = 2)
        assertEquals(1, regular.gainedLevels)
        assertEquals(LevelRewardPolicy.LEVEL_UP_BONUS_POINTS, regular.levelUpBonusPoints)
        assertTrue(regular.newlyUnlockedMilestones.isEmpty())
        assertNull(regular.primaryUnlockedMilestone)
        assertFalse(regular.didIncreaseDogChewCap)
        assertFalse(regular.didIncreasePointBonus)

        // Milestone level-up (Lv.4 -> Lv.5): dog chew cap increases 2 -> 3
        val lv5 = LevelRewardPolicy.buildLevelUpEvent(oldLevel = 4, newLevel = 5)
        assertEquals(1, lv5.gainedLevels)
        assertEquals(50L, lv5.levelUpBonusPoints)
        assertEquals(1, lv5.newlyUnlockedMilestones.size)
        assertEquals(LevelProfileFrame.WARM_SUNLIGHT, lv5.primaryUnlockedMilestone?.profileFrame)
        assertTrue(lv5.didIncreaseDogChewCap)
        assertEquals(2, lv5.previousMaxDogChews)
        assertEquals(3, lv5.newMaxDogChews)

        // Multi-level jump (Lv.2 -> Lv.8): unlocks Lv.3, Lv.5, Lv.8 & awards 6 * 50P
        val multi = LevelRewardPolicy.buildLevelUpEvent(oldLevel = 2, newLevel = 8)
        assertEquals(6, multi.gainedLevels)
        assertEquals(300L, multi.levelUpBonusPoints)
        assertEquals(listOf(3, 5, 8), multi.newlyUnlockedMilestones.map { it.requiredLevel })
        assertEquals(8, multi.primaryUnlockedMilestone?.requiredLevel)
        assertTrue(multi.didIncreaseDogChewCap)
        assertTrue(multi.didIncreasePointBonus)
        assertEquals(0, multi.previousPointBonusPercent)
        assertEquals(10, multi.newPointBonusPercent)
    }
}
