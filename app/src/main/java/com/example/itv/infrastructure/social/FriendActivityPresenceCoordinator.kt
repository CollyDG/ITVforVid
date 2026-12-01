package com.example.itv.infrastructure.social

import android.content.Context
import android.content.pm.ApplicationInfo
import com.example.itv.domain.jev.JevSettings
import com.example.itv.domain.social.FriendActivityCategory
import com.example.itv.domain.social.FriendActivityPresence
import com.example.itv.domain.social.FriendStreakPolicy
import com.example.itv.infrastructure.observation.GeneralAppTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * 실시간 사용 카테고리 공유 Opt-in 설정 저장소 (기본값: false / OFF).
 * - 메모리 캐시를 유지해 1초 코칭 관측 틱에서 디스크 I/O 없이 O(1)으로 켜짐/꺼짐을 판별합니다.
 */
internal object FriendActivitySharePrefs {
    const val PREF_NAME = "itv_friend_activity_share_v1"
    private const val KEY_ENABLED = "activity_category_sharing_enabled"
    private const val KEY_KNOCK_RECEIVE_ENABLED = "friend_knock_receive_enabled"
    private const val KEY_FAVORITE_UIDS_PREFIX = "favorite_friend_uids_"
    private const val KEY_HAS_CONFIRMED_FRIENDS_PREFIX = "has_confirmed_friends_"
    private const val KEY_HAS_PENDING_SOCIAL_PREFIX = "has_pending_social_"

    @Volatile
    private var cachedEnabled: Boolean? = null

    @Volatile
    private var cachedKnockReceiveEnabled: Boolean? = null

    private val cachedHasConfirmedFriends = ConcurrentHashMap<String, Boolean>()
    private val cachedHasPendingSocial = ConcurrentHashMap<String, Boolean>()

    fun isEnabled(context: Context): Boolean {
        cachedEnabled?.let { return it }
        val loaded = runCatching {
            context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false)
        }.getOrDefault(false)
        cachedEnabled = loaded
        return loaded
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        cachedEnabled = enabled
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .apply()
        }
    }

    fun isKnockReceiveEnabled(context: Context): Boolean {
        cachedKnockReceiveEnabled?.let { return it }
        val loaded = runCatching {
            context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_KNOCK_RECEIVE_ENABLED, true)
        }.getOrDefault(true)
        cachedKnockReceiveEnabled = loaded
        return loaded
    }

    fun setKnockReceiveEnabled(context: Context, enabled: Boolean) {
        cachedKnockReceiveEnabled = enabled
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_KNOCK_RECEIVE_ENABLED, enabled)
                .apply()
        }
    }

    fun getFavoriteFriendUids(context: Context, ownerUid: String): Set<String> {
        if (ownerUid.isBlank()) return emptySet()
        return runCatching {
            context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getStringSet(KEY_FAVORITE_UIDS_PREFIX + ownerUid, emptySet())
                ?.toSet()
                ?: emptySet()
        }.getOrDefault(emptySet())
    }

    fun setFavoriteFriend(
        context: Context,
        ownerUid: String,
        friendUid: String,
        favorite: Boolean
    ): Set<String> {
        if (ownerUid.isBlank() || friendUid.isBlank()) return emptySet()
        val updated = getFavoriteFriendUids(context, ownerUid).toMutableSet()
        if (favorite) updated.add(friendUid) else updated.remove(friendUid)
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putStringSet(KEY_FAVORITE_UIDS_PREFIX + ownerUid, HashSet(updated))
                .apply()
        }
        return updated
    }

    fun removeFavoriteFriend(context: Context, ownerUid: String, friendUid: String) {
        if (ownerUid.isBlank() || friendUid.isBlank()) return
        val current = getFavoriteFriendUids(context, ownerUid)
        if (friendUid !in current) return
        setFavoriteFriend(context, ownerUid, friendUid, favorite = false)
    }

    fun hasConfirmedFriends(context: Context, ownerUid: String): Boolean {
        if (ownerUid.isBlank()) return false
        cachedHasConfirmedFriends[ownerUid]?.let { return it }
        val loaded = runCatching {
            context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_HAS_CONFIRMED_FRIENDS_PREFIX + ownerUid, false)
        }.getOrDefault(false)
        cachedHasConfirmedFriends[ownerUid] = loaded
        return loaded
    }

    /**
     * 확정된 친구 유무를 저장하고, 이전 값과 달라졌는지 반환합니다.
     */
    fun setHasConfirmedFriends(context: Context, ownerUid: String, hasFriends: Boolean): Boolean {
        if (ownerUid.isBlank()) return false
        val previous = hasConfirmedFriends(context, ownerUid)
        if (previous == hasFriends) return false
        cachedHasConfirmedFriends[ownerUid] = hasFriends
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_HAS_CONFIRMED_FRIENDS_PREFIX + ownerUid, hasFriends)
                .apply()
        }
        return true
    }

    fun hasPendingSocialActivity(context: Context, ownerUid: String): Boolean {
        if (ownerUid.isBlank()) return false
        cachedHasPendingSocial[ownerUid]?.let { return it }
        val loaded = runCatching {
            context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_HAS_PENDING_SOCIAL_PREFIX + ownerUid, false)
        }.getOrDefault(false)
        cachedHasPendingSocial[ownerUid] = loaded
        return loaded
    }

    fun setHasPendingSocialActivity(context: Context, ownerUid: String, hasPending: Boolean) {
        if (ownerUid.isBlank()) return
        val previous = hasPendingSocialActivity(context, ownerUid)
        if (previous == hasPending) return
        cachedHasPendingSocial[ownerUid] = hasPending
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_HAS_PENDING_SOCIAL_PREFIX + ownerUid, hasPending)
                .apply()
        }
    }

    /**
     * 앱 시작 시 친구 요청 배지 자동 동기화가 필요한지 판별합니다.
     * 친구도 없고 초대 공유·대기 요청도 없는 사용자는 불필요한 서버 조회를 하지 않습니다.
     */
    fun shouldAutoSyncOnAppStart(context: Context, ownerUid: String): Boolean =
        hasConfirmedFriends(context, ownerUid) || hasPendingSocialActivity(context, ownerUid)

    fun reset(context: Context) {
        cachedEnabled = false
        cachedKnockReceiveEnabled = true
        cachedHasConfirmedFriends.clear()
        cachedHasPendingSocial.clear()
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit()
        }
    }
}

/**
 * UsageStats 포그라운드 패키지명 + Android 공식 ApplicationInfo.category 만으로
 * 고수준 활동 카테고리를 분류하는 프라이버시 안전 분류기.
 *
 * - AccessibilityService(접근성) 텍스트·화면 정보는 절대 사용하지 않습니다.
 * - 금융/뱅킹/건강/인증/시스템 앱 및 미분류 개인 앱은 공유 대상에서 제외(null)합니다.
 * - 패키지별 1회 캐시로 런타임 CPU/배터리 부하를 사실상 0으로 유지합니다.
 */
internal object FriendActivityCategoryClassifier {
    private const val SENTINEL_NONE = "__NONE__"
    private val packageCache = ConcurrentHashMap<String, String>()

    private val SHORTFORM_ONLY_PACKAGES = setOf(
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.ss.android.ugc.aweme"
    )

    private val VIDEO_PACKAGES = setOf(
        JevSettings.YOUTUBE,
        "com.netflix.mediaclient",
        "com.disney.disneyplus",
        "net.cj.cjhv.gs.tving",
        "kr.co.captv.pooqV2",
        "com.coupang.mobile.play",
        "com.frograms.wplay",
        "com.nhn.android.naverplayer",
        "tv.twitch.android.app",
        "kr.co.nowcom.mobile.afreeca",
        "com.navercorp.game.android.community",
        "com.amazon.avod.thirdpartyclient",
        "com.vimeo.android.videoapp",
        "org.videolan.vlc",
        "com.mxtech.videoplayer.ad",
        "com.mxtech.videoplayer.pro"
    )

    private val SOCIAL_FEED_PACKAGES = setOf(
        JevSettings.INSTAGRAM,
        "com.instagram.barcelona",
        "com.facebook.katana",
        "com.twitter.android",
        "com.reddit.frontpage",
        "com.nhn.android.navercafe",
        "com.everytime.v2",
        "com.teamblind.blind",
        "com.dcinside.app.android",
        "com.pinterest",
        "com.nhn.android.band",
        "com.kakao.story",
        "com.tumblr",
        "com.linkedin.android"
    )

    private val MUSIC_AUDIO_PACKAGES = setOf(
        "com.spotify.music",
        "com.iloen.melon",
        "com.ktmusic.geniemusic",
        "skplanet.musicmate",
        "com.neowiz.android.bugs",
        "com.naver.vibe",
        "com.google.android.apps.youtube.music",
        "com.apple.android.music",
        "com.soundcloud.android",
        "com.audible.application",
        "com.nhn.android.audioclip",
        "com.podbbang.app"
    )

    private val WEB_READING_PACKAGES = setOf(
        "com.android.chrome",
        "com.sec.android.app.sbrowser",
        "com.naver.whale",
        "org.mozilla.firefox",
        "com.microsoft.emmx",
        "com.opera.browser",
        "com.nhn.android.search",
        "net.daum.android.daum",
        "com.google.android.googlequicksearchbox",
        "com.nhn.android.webtoon",
        "com.kakao.page",
        "com.ridi.books",
        "kr.co.millie.millieshelf"
    )

    private val SENSITIVE_PRIVATE_KEYWORDS = listOf(
        "bank", "card", "pay", "证券", "stock", "invest", "toss", "kakaobank", "kbank",
        "shinhan", "kbstar", "woori", "hana", "nhbank", "ibk", "pass", "auth",
        "health", "hospital", "clinic", "medical", "doctor", "pharmacy", "period",
        "dating", "tinder", "bumble", "hinge", "glam", "wippy", "amanda",
        "gov", "tax", "hometax", "minwon", "insurance", "telecom"
    )

    fun classify(
        context: Context,
        isUnlocked: Boolean,
        foregroundPkg: String?,
        isOwnApp: Boolean,
        isBedtimeCareActive: Boolean
    ): FriendActivityCategory? {
        if (!isUnlocked) return FriendActivityCategory.RESTING
        if (isBedtimeCareActive) return FriendActivityCategory.BEDTIME_PREP
        if (foregroundPkg.isNullOrBlank() || isOwnApp) return FriendActivityCategory.RESTING
        if (JevSettings.isLauncherPackage(foregroundPkg) || JevSettings.isExcludedSystemPackage(foregroundPkg)) {
            return FriendActivityCategory.RESTING
        }

        val cached = packageCache[foregroundPkg]
        if (cached != null) {
            return if (cached == SENTINEL_NONE) null else runCatching { FriendActivityCategory.valueOf(cached) }.getOrNull()
        }

        val resolved = resolvePackageCategory(context.applicationContext, foregroundPkg)
        packageCache[foregroundPkg] = resolved?.name ?: SENTINEL_NONE
        return resolved
    }

    private fun resolvePackageCategory(context: Context, pkg: String): FriendActivityCategory? {
        // 금융·결제·의료·인증·데이팅 등 민감 패키지는 절대 카테고리 공유하지 않음
        if (GeneralAppTracker.isFinancialPackage(pkg)) return null
        val lower = pkg.lowercase()
        if (SENSITIVE_PRIVATE_KEYWORDS.any { lower.contains(it) }) return null

        if (pkg in SHORTFORM_ONLY_PACKAGES) return FriendActivityCategory.SHORTFORM
        if (pkg in VIDEO_PACKAGES) return FriendActivityCategory.VIDEO
        if (pkg in SOCIAL_FEED_PACKAGES) return FriendActivityCategory.SOCIAL_FEED
        if (pkg in MUSIC_AUDIO_PACKAGES) return FriendActivityCategory.MUSIC_AUDIO
        if (pkg in WEB_READING_PACKAGES) return FriendActivityCategory.WEB_READING
        if (JevSettings.isDocumentOrMessagingPackage(pkg)) return FriendActivityCategory.WORK_CHAT

        val appInfo = runCatching {
            context.packageManager.getApplicationInfo(pkg, 0)
        }.getOrNull() ?: return null

        @Suppress("DEPRECATION")
        val isFlagGame = (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
        if (isFlagGame) return FriendActivityCategory.GAME

        return when (appInfo.category) {
            ApplicationInfo.CATEGORY_GAME -> FriendActivityCategory.GAME
            ApplicationInfo.CATEGORY_VIDEO -> FriendActivityCategory.VIDEO
            ApplicationInfo.CATEGORY_AUDIO -> FriendActivityCategory.MUSIC_AUDIO
            ApplicationInfo.CATEGORY_SOCIAL -> FriendActivityCategory.SOCIAL_FEED
            ApplicationInfo.CATEGORY_NEWS -> FriendActivityCategory.WEB_READING
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> FriendActivityCategory.WORK_CHAT
            else -> null
        }
    }
}

/**
 * 이벤트 기반·저전력·저용량 실시간 활동 카테고리 발행 코디네이터.
 *
 * - 기본 OFF(Opt-in) 상태에서는 1줄 boolean 체크로 즉시 반환해 부하가 0입니다.
 * - 카테고리 전환 시 30초 디바운스로 잦은 앱 전환 스팸 쓰기를 차단합니다.
 * - 동일 활동 카테고리 유지 중에는 15분마다 TTL(30분) 연장 heartbeat만 전송해 일일 쓰기 횟수를 최소화합니다.
 * - 화면 꺼짐 시 즉시 `RESTING`(휴식 중)으로 1회만 전환하며(추가 heartbeat 없음), 30분 후 자동 만료됩니다.
 */
internal object FriendActivityPresenceCoordinator {
    private const val TRANSITION_DEBOUNCE_MS = 30_000L
    private const val HEARTBEAT_INTERVAL_MS = 15 * 60_000L
    private const val MIN_WRITE_INTERVAL_MS = 25_000L

    private val lock = Any()
    private var pendingCategory: FriendActivityCategory? = null
    private var hasPendingValue: Boolean = false
    private var pendingSinceElapsedMs: Long = 0L

    private var publishedCategory: FriendActivityCategory? = null
    private var publishedStartedAtMs: Long = 0L
    private var lastPublishWallMs: Long = 0L

    private fun hasConfirmedFriendsForActiveUser(context: Context): Boolean {
        val uid = runCatching {
            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        }.getOrNull()?.takeIf { !it.isAnonymous && it.uid.isNotBlank() }?.uid ?: return false
        return FriendActivitySharePrefs.hasConfirmedFriends(context, uid)
    }

    fun observeForeground(
        context: Context,
        scope: CoroutineScope,
        isUnlocked: Boolean,
        foregroundPkg: String?,
        isOwnApp: Boolean,
        isBedtimeCareActive: Boolean,
        nowElapsedMs: Long,
        nowWallMs: Long
    ) {
        if (!FriendActivitySharePrefs.isEnabled(context)) return
        if (!hasConfirmedFriendsForActiveUser(context)) return

        val candidate = FriendActivityCategoryClassifier.classify(
            context = context,
            isUnlocked = isUnlocked,
            foregroundPkg = foregroundPkg,
            isOwnApp = isOwnApp,
            isBedtimeCareActive = isBedtimeCareActive
        )

        var actionToPublish: Pair<FriendActivityCategory, Long>? = null
        var shouldClear = false

        synchronized(lock) {
            if (!hasPendingValue || pendingCategory != candidate) {
                hasPendingValue = true
                pendingCategory = candidate
                pendingSinceElapsedMs = nowElapsedMs
                return
            }

            val stableMs = (nowElapsedMs - pendingSinceElapsedMs).coerceAtLeast(0L)
            if (stableMs < TRANSITION_DEBOUNCE_MS) return

            val sinceLastWrite = (nowWallMs - lastPublishWallMs).coerceAtLeast(0L)
            if (candidate == null) {
                if (publishedCategory != null && sinceLastWrite >= MIN_WRITE_INTERVAL_MS) {
                    publishedCategory = null
                    publishedStartedAtMs = 0L
                    lastPublishWallMs = nowWallMs
                    shouldClear = true
                }
            } else {
                val categoryChanged = publishedCategory != candidate
                val heartbeatDue = !categoryChanged &&
                    candidate != FriendActivityCategory.RESTING &&
                    sinceLastWrite >= HEARTBEAT_INTERVAL_MS
                if ((categoryChanged && sinceLastWrite >= MIN_WRITE_INTERVAL_MS) || heartbeatDue) {
                    val startedAt = if (categoryChanged) {
                        (nowWallMs - stableMs.coerceAtMost(TRANSITION_DEBOUNCE_MS)).coerceAtLeast(1_577_836_800_000L)
                    } else {
                        publishedStartedAtMs.takeIf { it > 0L } ?: nowWallMs
                    }
                    publishedCategory = candidate
                    publishedStartedAtMs = startedAt
                    lastPublishWallMs = nowWallMs
                    actionToPublish = candidate to startedAt
                }
            }
        }

        if (shouldClear) {
            scope.launch(Dispatchers.IO) {
                FriendStreakRepository.clearMyActivityPresence()
            }
        } else {
            actionToPublish?.let { (category, startedAtMs) ->
                val expiresAtMs = nowWallMs + FriendStreakPolicy.ACTIVITY_PRESENCE_TTL_MS
                scope.launch(Dispatchers.IO) {
                    FriendStreakRepository.publishMyActivityPresence(
                        category = category,
                        startedAtMs = startedAtMs,
                        expiresAtMs = expiresAtMs,
                        nowWallMs = nowWallMs
                    )
                }
            }
        }
    }

    fun onScreenOff(
        context: Context,
        scope: CoroutineScope,
        nowWallMs: Long
    ) {
        if (!FriendActivitySharePrefs.isEnabled(context)) return
        if (!hasConfirmedFriendsForActiveUser(context)) return

        var shouldPublishResting = false
        synchronized(lock) {
            hasPendingValue = true
            pendingCategory = FriendActivityCategory.RESTING
            pendingSinceElapsedMs = 0L
            if (publishedCategory != null && publishedCategory != FriendActivityCategory.RESTING) {
                publishedCategory = FriendActivityCategory.RESTING
                publishedStartedAtMs = nowWallMs
                lastPublishWallMs = nowWallMs
                shouldPublishResting = true
            }
        }

        if (shouldPublishResting) {
            scope.launch(Dispatchers.IO) {
                FriendStreakRepository.publishMyActivityPresence(
                    category = FriendActivityCategory.RESTING,
                    startedAtMs = nowWallMs,
                    expiresAtMs = nowWallMs + FriendStreakPolicy.ACTIVITY_PRESENCE_TTL_MS,
                    nowWallMs = nowWallMs
                )
            }
        }
    }

    fun seedPublishedPresence(presence: FriendActivityPresence?) {
        synchronized(lock) {
            if (presence == null) {
                publishedCategory = null
                publishedStartedAtMs = 0L
                lastPublishWallMs = 0L
            } else {
                publishedCategory = presence.category
                publishedStartedAtMs = presence.startedAtMs
                lastPublishWallMs = presence.updatedAt
            }
        }
    }

    fun resetInMemory() {
        synchronized(lock) {
            pendingCategory = null
            hasPendingValue = false
            pendingSinceElapsedMs = 0L
            publishedCategory = null
            publishedStartedAtMs = 0L
            lastPublishWallMs = 0L
        }
    }
}
