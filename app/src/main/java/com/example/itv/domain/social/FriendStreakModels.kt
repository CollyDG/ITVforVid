package com.example.itv.domain.social

import com.example.itv.domain.coaching.OfferBubbleContent
import com.example.itv.domain.coaching.ReasonBadge
import com.example.itv.domain.records.DailyHealthTier
import java.security.SecureRandom
import java.time.LocalDate

/**
 * 친구 함께하기(Friend Streak)에 공개되는 최소 프로필 정보.
 * 이메일·전화번호·구체적인 수면 시각·앱 사용 내역 등 민감 정보는 절대 포함하지 않습니다.
 */
internal data class PublicFriendProfile(
    val uid: String,
    val friendCode: String,
    val displayName: String,
    val characterId: String = "puppy",
    val level: Int = 1,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val lastPositiveDate: LocalDate? = null,
    val lastStampTier: DailyHealthTier? = null,
    val updatedAt: Long = 0L,
    val equippedTitleLevel: Int? = null,
    val equippedFrameId: String? = null
)

internal enum class FriendRequestStatus {
    PENDING,
    ACCEPTED,
    DECLINED
}

internal data class FriendRequestItem(
    val id: String,
    val fromUid: String,
    val toUid: String,
    val fromName: String,
    val fromCharacterId: String = "puppy",
    val fromStreak: Int = 0,
    val fromStampTier: DailyHealthTier? = null,
    val toName: String = "",
    val status: FriendRequestStatus = FriendRequestStatus.PENDING,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

internal data class FriendshipRecord(
    val pairId: String,
    val uidA: String,
    val uidB: String,
    val members: List<String>,
    val friendStreak: Int = 0,
    val bestFriendStreak: Int = 0,
    val lastJointDate: LocalDate? = null,
    val aLastPositiveDate: LocalDate? = null,
    val bLastPositiveDate: LocalDate? = null,
    val aLastNudgeDate: LocalDate? = null,
    val bLastNudgeDate: LocalDate? = null,
    val aLastNudgeMsg: String? = null,
    val bLastNudgeMsg: String? = null,
    val aLastNudgeAt: Long? = null,
    val bLastNudgeAt: Long? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

/**
 * 친구에게 실시간으로 공유할 수 있는 고수준 사용 활동 카테고리 (1안: 카테고리 기반 프라이버시 안전 공유).
 * - 개별 앱 이름(예: 특정 게임/은행/메신저 앱명), 화면 텍스트, 접근성 데이터는 절대 포함하지 않습니다.
 */
internal enum class FriendActivityCategory(
    val emoji: String,
    val shortLabel: String,
    val statusLabel: String
) {
    SHORTFORM("📱", "숏폼", "숏폼 시청 중"),
    VIDEO("🎬", "영상", "영상 시청 중"),
    SOCIAL_FEED("💬", "SNS·피드", "SNS·피드 보는 중"),
    GAME("🎮", "게임", "게임 플레이 중"),
    MUSIC_AUDIO("🎵", "음악", "음악 감상 중"),
    WEB_READING("🌐", "웹·탐색", "웹·탐색 중"),
    WORK_CHAT("📝", "메신저·문서", "메신저·문서 사용 중"),
    BEDTIME_PREP("🌙", "취침 준비", "취침 준비 중"),
    RESTING("🌿", "휴식", "휴식 중")
}

/**
 * 서로 수락한 친구에게만(`friend_presence/{uid}`) 공개되는 실시간 활동 카테고리 상태.
 * - 매 분 서버에 기록하지 않고 카테고리 전환 시점의 `startedAtMs`와 만료 시각 `expiresAtMs`(TTL 30분)만 저장합니다.
 */
internal data class FriendActivityPresence(
    val uid: String,
    val category: FriendActivityCategory,
    val startedAtMs: Long,
    val expiresAtMs: Long,
    val updatedAt: Long
)

/**
 * 친구에게 보내는 '똑똑' 사전 개입 노크 레코드 (`friend_knocks/{fromUid}__{toUid}`).
 * - 일반 사전 개입/격상(2회 무시 -> 강한 개입)과는 완전히 독립적으로 동작합니다.
 */
internal data class FriendKnockRecord(
    val id: String,
    val fromUid: String,
    val toUid: String,
    val fromName: String,
    val message: String,
    val createdAt: Long,
    val expiresAtMs: Long,
    val consumed: Boolean = false,
    val consumedAt: Long? = null
)

internal data class FriendStreakViewItem(
    val friendship: FriendshipRecord,
    val friendUid: String,
    val friendProfile: PublicFriendProfile?,
    val effectiveFriendStreak: Int,
    val bestFriendStreak: Int,
    val didICompleteLatestDay: Boolean,
    val didFriendCompleteLatestDay: Boolean,
    val didBothCompleteLatestDay: Boolean,
    val canNudgeToday: Boolean,
    val receivedNudgeToday: String?,
    val activityPresence: FriendActivityPresence? = null,
    val lastSentKnockAtMs: Long? = null,
    val isFavorite: Boolean = false
)

internal data class FriendSocialState(
    val isSocialSignedIn: Boolean = false,
    val isLoading: Boolean = false,
    val isBusyAction: Boolean = false,
    val myProfile: PublicFriendProfile? = null,
    val isActivitySharingEnabled: Boolean = false,
    val isFriendKnockReceiveEnabled: Boolean = true,
    val myActivityPresence: FriendActivityPresence? = null,
    val friends: List<FriendStreakViewItem> = emptyList(),
    val incomingRequests: List<FriendRequestItem> = emptyList(),
    val outgoingRequests: List<FriendRequestItem> = emptyList(),
    val errorMessage: String? = null,
    val lastSyncedAtMs: Long = 0L
)

/**
 * 친구 코드, 페어 ID, 공동 스트릭(Friend Streak) 계산 및 1일 1회 응원·똑똑 규칙을 담당하는 순수 도메인 정책.
 */
internal object FriendStreakPolicy {
    const val MAX_FRIENDS = 20
    const val MAX_HOME_PREVIEW_FRIENDS = 5
    const val FRIEND_CODE_LENGTH = 6
    const val ACTIVITY_PRESENCE_TTL_MS = 30 * 60_000L
    const val ACTIVITY_PRESENCE_MAX_MINUTES = 720
    const val FRIEND_KNOCK_COOLDOWN_MS = 30 * 60_000L
    const val FRIEND_KNOCK_TTL_MS = 10 * 60_000L
    const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // 혼동되는 0/O/1/I 제외
    private val CODE_REGEX = Regex("^[A-HJ-NP-Z2-9]{6}$")
    private val secureRandom = SecureRandom()

    val DEFAULT_NUDGE_MESSAGES: List<String> = listOf(
        "오늘도 같이 꿀잠·건강 스탬프 도전해요! 🐾",
        "우리 스트릭 이어가자! 오늘도 응원해요 🔥",
        "잠들기 전 폰 내려놓고 푹 쉬어요 🌙"
    )

    private val KNOCK_HEADLINES: List<String> = listOf(
        "잠깐 눈 쉬어갈래요? 🐾",
        "물 한 모금 마시고 쉬어요 ☕",
        "잠깐 기지개 한 번 켜볼까요? 🌿"
    )

    fun generateFriendCode(): String {
        val sb = StringBuilder(FRIEND_CODE_LENGTH)
        repeat(FRIEND_CODE_LENGTH) {
            sb.append(CODE_ALPHABET[secureRandom.nextInt(CODE_ALPHABET.length)])
        }
        return sb.toString()
    }

    /**
     * 입력 문자열("itv-abc234", "ABC 234", "itv://invite?code=ABC234")에서 6자리 친구 코드를 정규화해 반환합니다.
     * 형식이 올바르지 않으면 null을 반환합니다.
     */
    fun normalizeFriendCode(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val extracted = if (trimmed.contains("code=", ignoreCase = true)) {
            trimmed.substringAfter("code=", "")
                .substringBefore('&')
                .substringBefore(' ')
        } else {
            trimmed
        }
        val cleaned = extracted
            .uppercase()
            .removePrefix("ITV-")
            .removePrefix("ITV")
            .filter { it.isLetterOrDigit() }
        return cleaned.takeIf { CODE_REGEX.matches(it) }
    }

    fun isValidFriendCode(code: String?): Boolean =
        code != null && CODE_REGEX.matches(code)

    fun buildRequestId(fromUid: String, toUid: String): String = "${fromUid}__${toUid}"

    fun buildPair(uid1: String, uid2: String): Triple<String, String, String> {
        val (a, b) = if (uid1 <= uid2) uid1 to uid2 else uid2 to uid1
        return Triple("${a}__${b}", a, b)
    }

    fun buildShareInviteText(displayName: String, friendCode: String): String {
        val safeName = displayName.ifBlank { "친구" }
        return "🐾 ${safeName}님이 ITV 함께 스트릭에 초대했어요!\n" +
            "우리 같이 건강한 수면·휴식 스탬프 이어가요 🔥\n\n" +
            "친구 코드: $friendCode\n" +
            "초대 링크: itv://invite?code=$friendCode"
    }

    fun isDisplayableStampTier(tier: DailyHealthTier?): Boolean =
        tier != null && tier != DailyHealthTier.NO_DATA && tier != DailyHealthTier.IN_PROGRESS

    /**
     * Firestore `public_profiles/{uid}` 문서의 불필요한 재저장을 막기 위해
     * 기존 프로필과 동기화할 필드가 완전히 동일한지 판별합니다.
     */
    fun isPublicProfileUnchanged(
        existing: PublicFriendProfile,
        displayName: String,
        characterId: String,
        level: Int,
        currentStreak: Int,
        bestStreak: Int,
        lastPositiveDate: LocalDate?,
        lastStampTier: DailyHealthTier?,
        equippedTitleLevel: Int? = existing.equippedTitleLevel,
        equippedFrameId: String? = existing.equippedFrameId
    ): Boolean = existing.displayName == displayName &&
        existing.characterId == characterId &&
        existing.level == level &&
        existing.currentStreak == currentStreak &&
        existing.bestStreak == bestStreak &&
        existing.lastPositiveDate == lastPositiveDate &&
        existing.lastStampTier == lastStampTier &&
        existing.equippedTitleLevel == equippedTitleLevel &&
        existing.equippedFrameId == equippedFrameId

    /**
     * 확정된 최근 스탬프 맵에서 가장 최신 날짜의 스탬프 등급(해맑음/웃음/슬픔/화남/아픔)을 반환합니다.
     * 긍정/부정 여부와 무관하게 오늘(또는 가장 최근 확정된) 스탬프 얼굴을 프로필 아바타에 반영합니다.
     */
    fun resolveLatestStampTier(recentDayTiers: Map<LocalDate, DailyHealthTier>): DailyHealthTier? =
        recentDayTiers.entries
            .filter { isDisplayableStampTier(it.value) }
            .maxByOrNull { it.key }
            ?.value

    /**
     * ITV는 아침에 '어제(today - 1)' 스탬프를 확정하므로,
     * 아직 어제 스탬프를 찍기 전인 오늘 아침 시점에는 '그제(today - 2)'까지 함께 완료한 기록이 유효 스트릭으로 유지됩니다.
     */
    fun computeEffectiveFriendStreak(
        storedStreak: Int,
        lastJointDate: LocalDate?,
        today: LocalDate
    ): Int {
        if (storedStreak <= 0 || lastJointDate == null) return 0
        val oldestAliveDate = today.minusDays(2)
        return if (!lastJointDate.isBefore(oldestAliveDate)) storedStreak else 0
    }

    /**
     * 특정 멤버(actorUid)의 최신 양성 스탬프 날짜(positiveDate)를 반영해
     * 두 친구가 함께 달성한 공동 스트릭(friendStreak)과 최고 기록을 갱신합니다.
     */
    fun applyMemberPositiveDate(
        friendship: FriendshipRecord,
        actorUid: String,
        positiveDate: LocalDate,
        nowMs: Long
    ): FriendshipRecord {
        val isA = actorUid == friendship.uidA
        val isB = actorUid == friendship.uidB
        if (!isA && !isB) return friendship

        val nextA = if (isA) maxDate(friendship.aLastPositiveDate, positiveDate) else friendship.aLastPositiveDate
        val nextB = if (isB) maxDate(friendship.bLastPositiveDate, positiveDate) else friendship.bLastPositiveDate

        val jointCandidate = if (nextA != null && nextB != null) {
            if (nextA.isBefore(nextB)) nextA else nextB
        } else {
            null
        }

        var nextStreak = friendship.friendStreak.coerceAtLeast(0)
        var nextBest = friendship.bestFriendStreak.coerceAtLeast(nextStreak)
        var nextJointDate = friendship.lastJointDate

        if (jointCandidate != null && (nextJointDate == null || jointCandidate.isAfter(nextJointDate))) {
            nextStreak = if (nextJointDate != null && jointCandidate == nextJointDate.plusDays(1)) {
                (nextStreak + 1).coerceAtMost(3650)
            } else {
                1
            }
            nextBest = maxOf(nextBest, nextStreak)
            nextJointDate = jointCandidate
        }

        val changed = nextA != friendship.aLastPositiveDate ||
            nextB != friendship.bLastPositiveDate ||
            nextStreak != friendship.friendStreak ||
            nextBest != friendship.bestFriendStreak ||
            nextJointDate != friendship.lastJointDate

        if (!changed) return friendship

        return friendship.copy(
            friendStreak = nextStreak,
            bestFriendStreak = nextBest,
            lastJointDate = nextJointDate,
            aLastPositiveDate = nextA,
            bLastPositiveDate = nextB,
            updatedAt = maxOf(nowMs, friendship.updatedAt)
        )
    }

    /**
     * 하루 1회 응원 메시지 반영. 오늘 이미 보냈으면 null을 반환합니다.
     */
    fun applyMemberNudge(
        friendship: FriendshipRecord,
        actorUid: String,
        message: String,
        today: LocalDate,
        nowMs: Long
    ): FriendshipRecord? {
        val cleanMsg = message.trim().take(80).ifBlank { DEFAULT_NUDGE_MESSAGES.first() }
        return when (actorUid) {
            friendship.uidA -> {
                if (friendship.aLastNudgeDate == today) return null
                friendship.copy(
                    aLastNudgeDate = today,
                    aLastNudgeMsg = cleanMsg,
                    aLastNudgeAt = nowMs,
                    updatedAt = maxOf(nowMs, friendship.updatedAt)
                )
            }
            friendship.uidB -> {
                if (friendship.bLastNudgeDate == today) return null
                friendship.copy(
                    bLastNudgeDate = today,
                    bLastNudgeMsg = cleanMsg,
                    bLastNudgeAt = nowMs,
                    updatedAt = maxOf(nowMs, friendship.updatedAt)
                )
            }
            else -> null
        }
    }

    fun resolveActivePresence(
        presence: FriendActivityPresence?,
        nowMs: Long
    ): FriendActivityPresence? {
        if (presence == null) return null
        if (nowMs > presence.expiresAtMs) return null
        if (presence.startedAtMs > nowMs + 60_000L) return null
        return presence
    }

    fun computePresenceElapsedMinutes(
        presence: FriendActivityPresence,
        nowMs: Long
    ): Int {
        val elapsedMs = (nowMs - presence.startedAtMs).coerceAtLeast(0L)
        return (elapsedMs / 60_000L).toInt().coerceIn(0, ACTIVITY_PRESENCE_MAX_MINUTES)
    }

    fun formatActivityDuration(elapsedMinutes: Int): String = when {
        elapsedMinutes <= 0 -> "방금 시작"
        elapsedMinutes < 60 -> "${elapsedMinutes}분째"
        else -> {
            val hours = elapsedMinutes / 60
            val mins = elapsedMinutes % 60
            if (mins == 0) "${hours}시간째" else "${hours}시간 ${mins}분째"
        }
    }

    fun formatCompactActivityBadge(
        presence: FriendActivityPresence,
        nowMs: Long
    ): String {
        val elapsedMin = computePresenceElapsedMinutes(presence, nowMs)
        return if (presence.category == FriendActivityCategory.RESTING && elapsedMin <= 0) {
            "${presence.category.emoji} ${presence.category.statusLabel}"
        } else {
            "${presence.category.emoji} ${presence.category.shortLabel} · ${formatActivityDuration(elapsedMin)}"
        }
    }

    fun formatDetailedActivityStatus(
        presence: FriendActivityPresence,
        nowMs: Long
    ): String {
        val elapsedMin = computePresenceElapsedMinutes(presence, nowMs)
        return "${presence.category.emoji} ${presence.category.statusLabel} · ${formatActivityDuration(elapsedMin)}"
    }

    fun buildKnockId(fromUid: String, toUid: String): String = "${fromUid}__${toUid}"

    /**
     * 친구가 현재 폰을 사용 중(휴식 상태가 아니며 활동 TTL 유효)인지 판별합니다.
     */
    fun isFriendActivelyUsingPhone(
        presence: FriendActivityPresence?,
        nowMs: Long
    ): Boolean {
        val active = resolveActivePresence(presence, nowMs) ?: return false
        return active.category != FriendActivityCategory.RESTING
    }

    /**
     * 특정 친구에게 마지막으로 '똑똑'을 보낸 뒤 남은 쿨다운 시간(ms)을 반환합니다.
     */
    fun knockCooldownRemainingMs(
        lastSentKnockAtMs: Long?,
        nowMs: Long
    ): Long {
        if (lastSentKnockAtMs == null || lastSentKnockAtMs <= 0L) return 0L
        return ((lastSentKnockAtMs + FRIEND_KNOCK_COOLDOWN_MS) - nowMs).coerceAtLeast(0L)
    }

    fun canKnockFriend(
        presence: FriendActivityPresence?,
        lastSentKnockAtMs: Long?,
        nowMs: Long
    ): Boolean = isFriendActivelyUsingPhone(presence, nowMs) &&
        knockCooldownRemainingMs(lastSentKnockAtMs, nowMs) == 0L

    fun isIncomingKnockValid(
        knock: FriendKnockRecord?,
        nowMs: Long
    ): Boolean {
        if (knock == null || knock.consumed) return false
        if (knock.fromUid.isBlank() || knock.toUid.isBlank() || knock.fromName.isBlank()) return false
        if (nowMs > knock.expiresAtMs) return false
        if (knock.createdAt > nowMs + 60_000L) return false
        return true
    }

    fun buildFriendlyKnockMessage(senderName: String, seed: Long = 0L): String {
        val safeName = senderName.trim().take(20).ifBlank { "친구" }
        val templates = listOf(
            "${safeName}님이 똑똑! 잠깐 눈 쉬어가자고 두드렸어요 🐾",
            "${safeName}님이 보낸 똑똑! 물 한 모금 마시고 잠깐 쉬어가요 ☕",
            "${safeName}님이 똑똑 노크했어요! 잠깐 기지개 켜고 쉬어볼까요? 🌿"
        )
        val idx = ((seed.coerceAtLeast(0L)) % templates.size).toInt()
        return templates[idx].take(100)
    }

    fun buildFriendKnockBubbleContent(
        senderName: String,
        seed: Long = 0L
    ): OfferBubbleContent {
        val safeName = senderName.trim().take(16).ifBlank { "친구" }
        val idx = ((seed.coerceAtLeast(0L)) % KNOCK_HEADLINES.size).toInt()
        return OfferBubbleContent(
            badges = listOf(ReasonBadge("👋 ${safeName}님이 보낸 똑똑", isAlert = false)),
            headline = KNOCK_HEADLINES[idx],
            subline = "${safeName}님이 챙겨줬어요 · 누르면 바로 휴식"
        )
    }

    /**
     * 친구 목록 정렬: 즐겨찾기 친구를 최상단에 배치하고, 각 그룹 내부는 한국어 가나다 순으로 정렬합니다.
     */
    fun sortFriendViewItems(items: List<FriendStreakViewItem>): List<FriendStreakViewItem> {
        val collator = java.text.Collator.getInstance(java.util.Locale.KOREAN).apply {
            strength = java.text.Collator.PRIMARY
        }
        return items.sortedWith { a, b ->
            if (a.isFavorite != b.isFavorite) {
                return@sortedWith if (a.isFavorite) -1 else 1
            }
            val nameA = a.friendProfile?.displayName?.trim().orEmpty()
            val nameB = b.friendProfile?.displayName?.trim().orEmpty()
            val byName = collator.compare(nameA, nameB)
            if (byName != 0) return@sortedWith byName
            val byExact = nameA.compareTo(nameB)
            if (byExact != 0) byExact else a.friendUid.compareTo(b.friendUid)
        }
    }

    fun toViewItem(
        friendship: FriendshipRecord,
        myUid: String,
        friendProfile: PublicFriendProfile?,
        today: LocalDate,
        activityPresence: FriendActivityPresence? = null,
        lastSentKnockAtMs: Long? = null,
        isFavorite: Boolean = false
    ): FriendStreakViewItem {
        val iAmA = friendship.uidA == myUid
        val friendUid = if (iAmA) friendship.uidB else friendship.uidA
        val myLastPos = if (iAmA) friendship.aLastPositiveDate else friendship.bLastPositiveDate
        val friendLastPos = if (iAmA) friendship.bLastPositiveDate else friendship.aLastPositiveDate
        val myLastNudge = if (iAmA) friendship.aLastNudgeDate else friendship.bLastNudgeDate
        val friendLastNudge = if (iAmA) friendship.bLastNudgeDate else friendship.aLastNudgeDate
        val friendNudgeMsg = if (iAmA) friendship.bLastNudgeMsg else friendship.aLastNudgeMsg

        val latestStampTarget = today.minusDays(1)
        val didIComplete = myLastPos != null && !myLastPos.isBefore(latestStampTarget)
        val didFriendComplete = friendLastPos != null && !friendLastPos.isBefore(latestStampTarget)
        val didBothComplete = friendship.lastJointDate != null && !friendship.lastJointDate.isBefore(latestStampTarget)

        val effectiveStreak = computeEffectiveFriendStreak(
            storedStreak = friendship.friendStreak,
            lastJointDate = friendship.lastJointDate,
            today = today
        )

        return FriendStreakViewItem(
            friendship = friendship,
            friendUid = friendUid,
            friendProfile = friendProfile,
            effectiveFriendStreak = effectiveStreak,
            bestFriendStreak = maxOf(friendship.bestFriendStreak, effectiveStreak),
            didICompleteLatestDay = didIComplete,
            didFriendCompleteLatestDay = didFriendComplete,
            didBothCompleteLatestDay = didBothComplete,
            canNudgeToday = myLastNudge != today,
            receivedNudgeToday = if (friendLastNudge == today) friendNudgeMsg?.takeIf { it.isNotBlank() } else null,
            activityPresence = activityPresence,
            lastSentKnockAtMs = lastSentKnockAtMs,
            isFavorite = isFavorite
        )
    }

    private fun maxDate(a: LocalDate?, b: LocalDate): LocalDate =
        if (a == null || b.isAfter(a)) b else a
}
