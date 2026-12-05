package com.example.itv.domain.coaching

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class WalkPostcardPolicyTest {

    @Test
    fun isUnlocked_defaultCourseAlwaysUnlockedEvenAtZero() {
        assertTrue(
            WalkCoursePolicy.isUnlocked(
                theme = WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK,
                totalRestCount = 0,
            )
        )
        assertEquals(
            listOf(WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK),
            WalkCoursePolicy.unlockedThemes(totalRestCount = 0),
        )
        assertEquals(
            listOf(WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK),
            WalkCoursePolicy.unlockedThemes(totalRestCount = -5),
        )
    }

    @Test
    fun isUnlocked_unlocksStrictlyByRestCountMilestones() {
        // 한강 노을: 누적 휴식 10회
        assertFalse(WalkCoursePolicy.isUnlocked(WalkCourseTheme.HAN_RIVER_SUNSET, 9))
        assertTrue(WalkCoursePolicy.isUnlocked(WalkCourseTheme.HAN_RIVER_SUNSET, 10))

        // 숲속 오솔길: 누적 휴식 25회
        assertFalse(WalkCoursePolicy.isUnlocked(WalkCourseTheme.FOREST_PINE_TRAIL, 24))
        assertTrue(WalkCoursePolicy.isUnlocked(WalkCourseTheme.FOREST_PINE_TRAIL, 25))

        // 별빛 밤바다 방파제: 누적 휴식 50회
        assertFalse(WalkCoursePolicy.isUnlocked(WalkCourseTheme.STARRY_SEASIDE_PIER, 49))
        assertTrue(WalkCoursePolicy.isUnlocked(WalkCourseTheme.STARRY_SEASIDE_PIER, 50))

        // 하얀 눈꽃 마을길: 누적 휴식 100회
        assertFalse(WalkCoursePolicy.isUnlocked(WalkCourseTheme.SNOWY_VILLAGE_PATH, 99))
        assertTrue(WalkCoursePolicy.isUnlocked(WalkCourseTheme.SNOWY_VILLAGE_PATH, 100))

        assertEquals(WalkCourseTheme.HAN_RIVER_SUNSET, WalkCoursePolicy.nextLockedTheme(3))
        assertEquals(7, WalkCoursePolicy.remainingRestsFor(WalkCourseTheme.HAN_RIVER_SUNSET, 3))
        assertNull(WalkCoursePolicy.nextLockedTheme(100))
        assertEquals(
            WalkCourseTheme.entries.toList(),
            WalkCoursePolicy.unlockedThemes(totalRestCount = 100),
        )
    }

    @Test
    fun pickCourseForWalk_prioritizesNewlyUnlockedUnvisitedCourseAndCyclesAfterward() {
        val visitedFirst = setOf(WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK.id)
        val newlyUnlockedPick = WalkCoursePolicy.pickCourseForWalk(
            restCountNumber = 10,
            visitedThemeIds = visitedFirst,
        )
        assertEquals(WalkCourseTheme.HAN_RIVER_SUNSET, newlyUnlockedPick)

        val allTwoVisited = setOf(
            WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK.id,
            WalkCourseTheme.HAN_RIVER_SUNSET.id,
        )
        assertEquals(
            WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK,
            WalkCoursePolicy.pickCourseForWalk(
                restCountNumber = 11,
                visitedThemeIds = allTwoVisited,
            ),
        )
        assertEquals(
            WalkCourseTheme.HAN_RIVER_SUNSET,
            WalkCoursePolicy.pickCourseForWalk(
                restCountNumber = 12,
                visitedThemeIds = allTwoVisited,
            ),
        )
    }

    @Test
    fun newlyUnlockedThemes_onlyTriggersOnUnlockMilestonesAndSkipsAlreadyOwned() {
        // 0회: 아직 휴식 전이므로 발행 없음
        assertTrue(WalkCoursePolicy.newlyUnlockedThemes(totalRestCount = 0, ownedThemeIds = emptySet()).isEmpty())

        // 1회: 기본 벚꽃 공원 엽서 최초 해금
        assertEquals(
            listOf(WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK),
            WalkCoursePolicy.newlyUnlockedThemes(totalRestCount = 1, ownedThemeIds = emptySet()),
        )

        // 2~9회: 이미 보유 중이므로 새 엽서 발행 없음 (휴식 시간만 누적)
        val ownedFirst = setOf(WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK.id)
        for (count in 2..9) {
            assertTrue(
                "should not unlock new postcard at rest #$count",
                WalkCoursePolicy.newlyUnlockedThemes(totalRestCount = count, ownedThemeIds = ownedFirst).isEmpty(),
            )
        }

        // 10회: 한강 노을 산책로 엽서 해금!
        assertEquals(
            listOf(WalkCourseTheme.HAN_RIVER_SUNSET),
            WalkCoursePolicy.newlyUnlockedThemes(totalRestCount = 10, ownedThemeIds = ownedFirst),
        )

        // 100회 모든 엽서 보유 후에는 더 이상 중복 발행되지 않음
        val ownedAll = WalkCourseTheme.entries.map { it.id }.toSet()
        assertTrue(
            WalkCoursePolicy.newlyUnlockedThemes(totalRestCount = 101, ownedThemeIds = ownedAll).isEmpty(),
        )
    }

    @Test
    fun formatRestDurationKo_formatsSecondsMinutesHoursAndClampsMinimum() {
        assertEquals("1초", WalkPostcardGenerator.formatRestDurationKo(0L))
        assertEquals("1초", WalkPostcardGenerator.formatRestDurationKo(-10L))
        assertEquals("45초", WalkPostcardGenerator.formatRestDurationKo(45L))
        assertEquals("3분", WalkPostcardGenerator.formatRestDurationKo(180L))
        assertEquals("2분 30초", WalkPostcardGenerator.formatRestDurationKo(150L))
        assertEquals("12분", WalkPostcardGenerator.formatRestDurationKo(755L))
        assertEquals("1시간", WalkPostcardGenerator.formatRestDurationKo(3600L))
        assertEquals("2시간 15분", WalkPostcardGenerator.formatRestDurationKo(2L * 3600L + 15L * 60L))
    }

    @Test
    fun buildPostcard_mentionsCumulativeRestAndHealingAcrossAllThemes() {
        val deliveredAt = ZonedDateTime.of(2026, 5, 10, 19, 30, 0, 0, ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val date = LocalDate.of(2026, 5, 10)

        for (theme in WalkCourseTheme.entries) {
            val postcard = WalkPostcardGenerator.buildPostcard(
                id = "test_${theme.id}",
                courseTheme = theme,
                date = date,
                deliveredAtMs = deliveredAt,
                restDurationSeconds = 480L, // 8분
                dailyTotalRestSeconds = 480L,
                cumulativeTotalRestSeconds = 3L * 3600L + 20L * 60L, // 3시간 20분
                walkCountNumber = 25,
            )
            assertTrue("headline should mention cumulative rest for $theme", postcard.headline.contains("3시간 20분"))
            assertTrue("diary should mention cumulative rest total for $theme", postcard.walkDiaryNote.contains("3시간 20분"))
            assertTrue(
                "letter should mention cumulative rest total for $theme",
                postcard.comfortLetterBody.contains("3시간 20분"),
            )
            assertTrue(
                "letter should contain comforting words for $theme",
                postcard.comfortLetterBody.contains("고생") || postcard.comfortLetterBody.contains("수고"),
            )
        }
    }

    @Test
    fun buildPostcard_includesUnlockCountAndCumulativeTotalWhenMilestoneReached() {
        val deliveredAt = ZonedDateTime.of(2026, 5, 10, 14, 0, 0, 0, ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val postcard = WalkPostcardGenerator.buildPostcard(
            id = "test_cumulative",
            courseTheme = WalkCourseTheme.HAN_RIVER_SUNSET,
            date = LocalDate.of(2026, 5, 10),
            deliveredAtMs = deliveredAt,
            restDurationSeconds = 180L,
            dailyTotalRestSeconds = 600L,
            cumulativeTotalRestSeconds = 4500L, // 1시간 15분
            walkCountNumber = 10,
        )
        assertTrue(postcard.walkDiaryNote.contains("10번의 휴식"))
        assertTrue(postcard.walkDiaryNote.contains("1시간 15분"))
        assertTrue(postcard.comfortLetterBody.contains("10번의 휴식"))
        assertTrue(postcard.comfortLetterBody.contains("1시간 15분"))
    }
}
