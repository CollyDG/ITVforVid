package com.example.itv.domain.social

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FriendStreakPolicyTest {

    @Test
    fun generateFriendCode_producesValidSixCharCodeWithoutConfusingChars() {
        repeat(100) {
            val code = FriendStreakPolicy.generateFriendCode()
            assertEquals(FriendStreakPolicy.FRIEND_CODE_LENGTH, code.length)
            assertTrue("Generated invalid code: $code", FriendStreakPolicy.isValidFriendCode(code))
            assertFalse(code.contains('0'))
            assertFalse(code.contains('O'))
            assertFalse(code.contains('1'))
            assertFalse(code.contains('I'))
        }
    }

    @Test
    fun normalizeFriendCode_parsesPlainPrefixedSpacedAndDeepLinkFormats() {
        assertEquals("ABC234", FriendStreakPolicy.normalizeFriendCode("abc234"))
        assertEquals("ABC234", FriendStreakPolicy.normalizeFriendCode("  itv-abc234 "))
        assertEquals("ABC234", FriendStreakPolicy.normalizeFriendCode("ITV ABC 234"))
        assertEquals("ABC234", FriendStreakPolicy.normalizeFriendCode("itv://invite?code=abc234"))
        assertEquals("XYZ789", FriendStreakPolicy.normalizeFriendCode("초대 링크: itv://invite?code=xyz789&utm=kakao"))
        assertNull(FriendStreakPolicy.normalizeFriendCode("ABC012")) // contains 0 and 1
        assertNull(FriendStreakPolicy.normalizeFriendCode("ABC23"))  // too short
        assertNull(FriendStreakPolicy.normalizeFriendCode(""))
        assertNull(FriendStreakPolicy.normalizeFriendCode(null))
    }

    @Test
    fun buildPair_isCanonicalRegardlessOfArgumentOrder() {
        val p1 = FriendStreakPolicy.buildPair("uid_b", "uid_a")
        val p2 = FriendStreakPolicy.buildPair("uid_a", "uid_b")
        assertEquals(p1, p2)
        assertEquals("uid_a__uid_b", p1.first)
        assertEquals("uid_a", p1.second)
        assertEquals("uid_b", p1.third)
    }

    @Test
    fun computeEffectiveFriendStreak_respectsMorningYesterdayCycleGraceWindow() {
        val today = LocalDate.of(2026, 5, 10)
        // Completed today or yesterday or day-before-yesterday (today - 2) -> still alive
        assertEquals(5, FriendStreakPolicy.computeEffectiveFriendStreak(5, today, today))
        assertEquals(5, FriendStreakPolicy.computeEffectiveFriendStreak(5, today.minusDays(1), today))
        assertEquals(5, FriendStreakPolicy.computeEffectiveFriendStreak(5, today.minusDays(2), today))
        // Missed a full stamp cycle (last joint was today - 3) -> expired to 0
        assertEquals(0, FriendStreakPolicy.computeEffectiveFriendStreak(5, today.minusDays(3), today))
        assertEquals(0, FriendStreakPolicy.computeEffectiveFriendStreak(0, today, today))
        assertEquals(0, FriendStreakPolicy.computeEffectiveFriendStreak(3, null, today))
    }

    @Test
    fun applyMemberPositiveDate_advancesOnlyWhenBothMembersCompleteSameDay() {
        val d1 = LocalDate.of(2026, 5, 1)
        val d2 = LocalDate.of(2026, 5, 2)
        val base = FriendshipRecord(
            pairId = "uA__uB",
            uidA = "uA",
            uidB = "uB",
            members = listOf("uA", "uB"),
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_000L
        )

        // Only A completes d1 -> streak stays 0
        val afterA1 = FriendStreakPolicy.applyMemberPositiveDate(base, "uA", d1, 1_700_000_001_000L)
        assertEquals(d1, afterA1.aLastPositiveDate)
        assertNull(afterA1.bLastPositiveDate)
        assertEquals(0, afterA1.friendStreak)
        assertNull(afterA1.lastJointDate)

        // B completes d1 -> joint streak becomes 1!
        val afterB1 = FriendStreakPolicy.applyMemberPositiveDate(afterA1, "uB", d1, 1_700_000_002_000L)
        assertEquals(1, afterB1.friendStreak)
        assertEquals(1, afterB1.bestFriendStreak)
        assertEquals(d1, afterB1.lastJointDate)

        // Re-applying d1 for B is idempotent (no double increment!)
        val repeatB1 = FriendStreakPolicy.applyMemberPositiveDate(afterB1, "uB", d1, 1_700_000_003_000L)
        assertEquals(afterB1, repeatB1)

        // Next consecutive day d2: B first, then A -> streak becomes 2!
        val afterB2 = FriendStreakPolicy.applyMemberPositiveDate(afterB1, "uB", d2, 1_700_000_004_000L)
        assertEquals(1, afterB2.friendStreak)
        assertEquals(d1, afterB2.lastJointDate)

        val afterA2 = FriendStreakPolicy.applyMemberPositiveDate(afterB2, "uA", d2, 1_700_000_005_000L)
        assertEquals(2, afterA2.friendStreak)
        assertEquals(2, afterA2.bestFriendStreak)
        assertEquals(d2, afterA2.lastJointDate)

        // Gap of 2 days (d5) resets friendStreak to 1 while preserving bestFriendStreak = 2
        val d5 = LocalDate.of(2026, 5, 5)
        val afterA5 = FriendStreakPolicy.applyMemberPositiveDate(afterA2, "uA", d5, 1_700_000_006_000L)
        val afterB5 = FriendStreakPolicy.applyMemberPositiveDate(afterA5, "uB", d5, 1_700_000_007_000L)
        assertEquals(1, afterB5.friendStreak)
        assertEquals(2, afterB5.bestFriendStreak)
        assertEquals(d5, afterB5.lastJointDate)

        // Unknown actor UID is ignored
        assertEquals(afterB5, FriendStreakPolicy.applyMemberPositiveDate(afterB5, "stranger", d5.plusDays(1), 1_700_000_008_000L))
    }

    @Test
    fun applyMemberNudge_enforcesOncePerDayPerMemberAndSanitizesMessage() {
        val today = LocalDate.of(2026, 5, 10)
        val base = FriendshipRecord(
            pairId = "uA__uB",
            uidA = "uA",
            uidB = "uB",
            members = listOf("uA", "uB"),
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_000L
        )

        // First nudge from A succeeds
        val afterA = FriendStreakPolicy.applyMemberNudge(base, "uA", "  오늘도 화이팅!  ", today, 1_700_000_001_000L)
        assertNotNull(afterA)
        assertEquals(today, afterA!!.aLastNudgeDate)
        assertEquals("오늘도 화이팅!", afterA.aLastNudgeMsg)
        assertNull(afterA.bLastNudgeDate)

        // Second nudge from A on the same day returns null
        assertNull(FriendStreakPolicy.applyMemberNudge(afterA, "uA", "또 보내기", today, 1_700_000_002_000L))

        // Nudge from B on the same day still succeeds independently
        val afterB = FriendStreakPolicy.applyMemberNudge(afterA, "uB", "", today, 1_700_000_003_000L)
        assertNotNull(afterB)
        assertEquals(today, afterB!!.bLastNudgeDate)
        assertEquals(FriendStreakPolicy.DEFAULT_NUDGE_MESSAGES.first(), afterB.bLastNudgeMsg)

        // Next day A can nudge again
        val tomorrow = today.plusDays(1)
        val afterATomorrow = FriendStreakPolicy.applyMemberNudge(afterB, "uA", "내일도 화이팅!", tomorrow, 1_700_000_004_000L)
        assertNotNull(afterATomorrow)
        assertEquals(tomorrow, afterATomorrow!!.aLastNudgeDate)
    }

    @Test
    fun toViewItem_surfacesCompletionStatusAndReceivedNudgeForViewingUser() {
        val today = LocalDate.of(2026, 5, 10)
        val yesterday = today.minusDays(1)
        val friendship = FriendshipRecord(
            pairId = "uA__uB",
            uidA = "uA",
            uidB = "uB",
            members = listOf("uA", "uB"),
            friendStreak = 4,
            bestFriendStreak = 7,
            lastJointDate = yesterday,
            aLastPositiveDate = yesterday,
            bLastPositiveDate = yesterday,
            aLastNudgeDate = today.minusDays(1),
            bLastNudgeDate = today,
            aLastNudgeMsg = "어제 응원",
            bLastNudgeMsg = "오늘도 꿀잠 자자! 🌙",
            aLastNudgeAt = 1_700_000_000_000L,
            bLastNudgeAt = 1_700_000_010_000L,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_010_000L
        )
        val friendProfile = PublicFriendProfile(
            uid = "uB",
            friendCode = "ABC234",
            displayName = "민지",
            characterId = "cat",
            level = 5,
            currentStreak = 6,
            bestStreak = 12
        )

        val viewForA = FriendStreakPolicy.toViewItem(
            friendship = friendship,
            myUid = "uA",
            friendProfile = friendProfile,
            today = today
        )

        assertEquals("uB", viewForA.friendUid)
        assertEquals(4, viewForA.effectiveFriendStreak)
        assertEquals(7, viewForA.bestFriendStreak)
        assertTrue(viewForA.didICompleteLatestDay)
        assertTrue(viewForA.didFriendCompleteLatestDay)
        assertTrue(viewForA.didBothCompleteLatestDay)
        assertTrue(viewForA.canNudgeToday)
        assertEquals("오늘도 꿀잠 자자! 🌙", viewForA.receivedNudgeToday)
    }

    @Test
    fun resolveLatestStampTier_returnsMostRecentFinalizedTierIncludingNonPositive() {
        val d1 = LocalDate.of(2026, 5, 8)
        val d2 = LocalDate.of(2026, 5, 9)
        val d3 = LocalDate.of(2026, 5, 10)
        val d4 = LocalDate.of(2026, 5, 11)

        val tiers = mapOf(
            d1 to com.example.itv.domain.records.DailyHealthTier.GOLD,
            d2 to com.example.itv.domain.records.DailyHealthTier.WARNING,
            d3 to com.example.itv.domain.records.DailyHealthTier.IN_PROGRESS,
            d4 to com.example.itv.domain.records.DailyHealthTier.NO_DATA
        )

        assertEquals(
            com.example.itv.domain.records.DailyHealthTier.WARNING,
            FriendStreakPolicy.resolveLatestStampTier(tiers)
        )
        assertNull(
            FriendStreakPolicy.resolveLatestStampTier(
                mapOf(d3 to com.example.itv.domain.records.DailyHealthTier.IN_PROGRESS)
            )
        )
    }

    @Test
    fun resolveActivePresence_filtersExpiredAndFutureSkewedPresence() {
        val now = 1_750_000_000_000L
        val active = FriendActivityPresence(
            uid = "uB",
            category = FriendActivityCategory.SHORTFORM,
            startedAtMs = now - 14 * 60_000L,
            expiresAtMs = now + 6 * 60_000L,
            updatedAt = now - 60_000L
        )
        assertEquals(active, FriendStreakPolicy.resolveActivePresence(active, now))

        // Expired by 1ms -> null
        val expired = active.copy(expiresAtMs = now - 1L)
        assertNull(FriendStreakPolicy.resolveActivePresence(expired, now))

        // Far-future startedAt (> 60s skew) -> null
        val futureSkew = active.copy(startedAtMs = now + 120_000L, expiresAtMs = now + 600_000L)
        assertNull(FriendStreakPolicy.resolveActivePresence(futureSkew, now))

        assertNull(FriendStreakPolicy.resolveActivePresence(null, now))
    }

    @Test
    fun formatActivityStatus_formatsMinutesHoursAndRestingCleanly() {
        val now = 1_750_000_000_000L
        val shortform14m = FriendActivityPresence(
            uid = "uB",
            category = FriendActivityCategory.SHORTFORM,
            startedAtMs = now - 14 * 60_000L,
            expiresAtMs = now + 20 * 60_000L,
            updatedAt = now
        )
        assertEquals("📱 숏폼 · 14분째", FriendStreakPolicy.formatCompactActivityBadge(shortform14m, now))
        assertEquals("📱 숏폼 시청 중 · 14분째", FriendStreakPolicy.formatDetailedActivityStatus(shortform14m, now))

        val game90m = FriendActivityPresence(
            uid = "uB",
            category = FriendActivityCategory.GAME,
            startedAtMs = now - 90 * 60_000L,
            expiresAtMs = now + 20 * 60_000L,
            updatedAt = now
        )
        assertEquals("🎮 게임 · 1시간 30분째", FriendStreakPolicy.formatCompactActivityBadge(game90m, now))
        assertEquals("🎮 게임 플레이 중 · 1시간 30분째", FriendStreakPolicy.formatDetailedActivityStatus(game90m, now))

        val restingJustNow = FriendActivityPresence(
            uid = "uB",
            category = FriendActivityCategory.RESTING,
            startedAtMs = now - 10_000L,
            expiresAtMs = now + 20 * 60_000L,
            updatedAt = now
        )
        assertEquals("🌿 휴식 중", FriendStreakPolicy.formatCompactActivityBadge(restingJustNow, now))
        assertEquals("🌿 휴식 중 · 방금 시작", FriendStreakPolicy.formatDetailedActivityStatus(restingJustNow, now))
    }

    @Test
    fun friendKnockPolicy_checksActiveUsageCooldownTtlAndFriendlySenderBubble() {
        val now = 1_750_000_000_000L
        val activePresence = FriendActivityPresence(
            uid = "uB",
            category = FriendActivityCategory.SHORTFORM,
            startedAtMs = now - 5 * 60_000L,
            expiresAtMs = now + 15 * 60_000L,
            updatedAt = now
        )
        val restingPresence = activePresence.copy(category = FriendActivityCategory.RESTING)
        val expiredPresence = activePresence.copy(expiresAtMs = now - 1L)

        // Active & no prior knock -> allowed
        assertTrue(FriendStreakPolicy.isFriendActivelyUsingPhone(activePresence, now))
        assertTrue(FriendStreakPolicy.canKnockFriend(activePresence, null, now))

        // Resting or expired or null -> disallowed
        assertFalse(FriendStreakPolicy.isFriendActivelyUsingPhone(restingPresence, now))
        assertFalse(FriendStreakPolicy.canKnockFriend(restingPresence, null, now))
        assertFalse(FriendStreakPolicy.canKnockFriend(expiredPresence, null, now))
        assertFalse(FriendStreakPolicy.canKnockFriend(null, null, now))

        // Within 30-min cooldown -> disallowed; after 30 min -> allowed again
        val sentTenMinAgo = now - 10 * 60_000L
        assertEquals(20 * 60_000L, FriendStreakPolicy.knockCooldownRemainingMs(sentTenMinAgo, now))
        assertFalse(FriendStreakPolicy.canKnockFriend(activePresence, sentTenMinAgo, now))

        val sentThirtyMinAgo = now - FriendStreakPolicy.FRIEND_KNOCK_COOLDOWN_MS
        assertEquals(0L, FriendStreakPolicy.knockCooldownRemainingMs(sentThirtyMinAgo, now))
        assertTrue(FriendStreakPolicy.canKnockFriend(activePresence, sentThirtyMinAgo, now))

        // Incoming knock validation (unconsumed & unexpired)
        val validKnock = FriendKnockRecord(
            id = FriendStreakPolicy.buildKnockId("uA", "uB"),
            fromUid = "uA",
            toUid = "uB",
            fromName = "지은",
            message = FriendStreakPolicy.buildFriendlyKnockMessage("지은", now),
            createdAt = now - 10_000L,
            expiresAtMs = now + FriendStreakPolicy.FRIEND_KNOCK_TTL_MS,
            consumed = false
        )
        assertTrue(FriendStreakPolicy.isIncomingKnockValid(validKnock, now))
        assertFalse(FriendStreakPolicy.isIncomingKnockValid(validKnock.copy(consumed = true), now))
        assertFalse(FriendStreakPolicy.isIncomingKnockValid(validKnock.copy(expiresAtMs = now - 1L), now))

        // Friendly sender-named message & bubble content
        val bubble = FriendStreakPolicy.buildFriendKnockBubbleContent("지은", seed = 0L)
        assertTrue(bubble.badges.any { it.text.contains("지은") && !it.isAlert })
        assertTrue(bubble.subline!!.contains("지은"))
        assertTrue(validKnock.message.contains("지은"))
    }

    @Test
    fun sortFriendViewItems_placesFavoritesFirstAndSortsKoreanAlphabetically() {
        val today = LocalDate.of(2026, 5, 10)
        fun mkFriend(uid: String, name: String, fav: Boolean): FriendStreakViewItem {
            val (pairId, a, b) = FriendStreakPolicy.buildPair("me", uid)
            return FriendStreakPolicy.toViewItem(
                friendship = FriendshipRecord(pairId = pairId, uidA = a, uidB = b, members = listOf(a, b)),
                myUid = "me",
                friendProfile = PublicFriendProfile(uid = uid, friendCode = "ABC234", displayName = name),
                today = today,
                isFavorite = fav
            )
        }

        val unsorted = listOf(
            mkFriend("u1", "하준", fav = false),
            mkFriend("u2", "지은", fav = true),
            mkFriend("u3", "서연", fav = false),
            mkFriend("u4", "가영", fav = true),
            mkFriend("u5", "유진", fav = false)
        )

        val sortedNames = FriendStreakPolicy.sortFriendViewItems(unsorted)
            .map { it.friendProfile?.displayName }

        assertEquals(listOf("가영", "지은", "서연", "유진", "하준"), sortedNames)
    }

    @Test
    fun isPublicProfileUnchanged_detectsMatchingAndModifiedFields() {
        val date = LocalDate.of(2026, 5, 10)
        val profile = PublicFriendProfile(
            uid = "uA",
            friendCode = "H7K9M2",
            displayName = "민수",
            characterId = "puppy",
            level = 6,
            currentStreak = 4,
            bestStreak = 12,
            lastPositiveDate = date,
            lastStampTier = com.example.itv.domain.records.DailyHealthTier.GOLD,
            updatedAt = 1_750_000_000_000L
        )

        assertTrue(
            FriendStreakPolicy.isPublicProfileUnchanged(
                existing = profile,
                displayName = "민수",
                characterId = "puppy",
                level = 6,
                currentStreak = 4,
                bestStreak = 12,
                lastPositiveDate = date,
                lastStampTier = com.example.itv.domain.records.DailyHealthTier.GOLD
            )
        )

        assertFalse(
            FriendStreakPolicy.isPublicProfileUnchanged(
                existing = profile,
                displayName = "민수2",
                characterId = "puppy",
                level = 6,
                currentStreak = 4,
                bestStreak = 12,
                lastPositiveDate = date,
                lastStampTier = com.example.itv.domain.records.DailyHealthTier.GOLD
            )
        )

        assertFalse(
            FriendStreakPolicy.isPublicProfileUnchanged(
                existing = profile,
                displayName = "민수",
                characterId = "puppy",
                level = 6,
                currentStreak = 5,
                bestStreak = 12,
                lastPositiveDate = date,
                lastStampTier = com.example.itv.domain.records.DailyHealthTier.GOLD
            )
        )

        assertEquals(30 * 60_000L, FriendStreakPolicy.ACTIVITY_PRESENCE_TTL_MS)
    }
}
