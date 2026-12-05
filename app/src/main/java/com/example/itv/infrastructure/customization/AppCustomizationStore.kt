package com.example.itv.infrastructure.customization

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import com.example.itv.domain.customization.AppCustomizationPolicy
import com.example.itv.domain.customization.AppCustomizationSnapshot
import com.example.itv.domain.customization.CalendarPaperTheme
import com.example.itv.domain.customization.CoachingBubbleStyle
import com.example.itv.domain.customization.CustomizationAccessPolicy
import com.example.itv.domain.customization.SeasonTrialStatus
import com.example.itv.infrastructure.reward.UserRewardStore
import com.example.itv.infrastructure.subscription.SubscriptionEntitlementStore
import com.example.itv.infrastructure.theme.SeasonThemeMode
import com.example.itv.infrastructure.theme.UserThemeStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

sealed class CustomizationPurchaseResult {
    data class Purchased(
        val unlockedAutoSeasonBonus: Boolean = false
    ) : CustomizationPurchaseResult()
    data object AlreadyOwned : CustomizationPurchaseResult()
    data object InsufficientPoints : CustomizationPurchaseResult()
    data object PlusOnlyRequired : CustomizationPurchaseResult()
    data object InvalidItem : CustomizationPurchaseResult()
}

/**
 * 앱 꾸미기 상점(코칭 말풍선·앱 캘린더 테마·4계절 배경·첫 계절 7일 체험) 상태 및 구매/장착 저장소.
 */
object AppCustomizationStore {
    internal const val PREF_NAME = "itv_app_customization_store_v1"
    private const val KEY_OWNED_ITEMS = "key_owned_item_ids_v1"
    private const val KEY_SELECTED_BUBBLE = "key_selected_bubble_style_v1"
    private const val KEY_SELECTED_CALENDAR = "key_selected_calendar_theme_v1"
    private const val KEY_TRIAL_SEASON = "key_season_trial_season_v1"
    private const val KEY_TRIAL_STARTED_AT = "key_season_trial_started_at_v1"

    private val _snapshot = MutableStateFlow(AppCustomizationSnapshot())
    val snapshot: StateFlow<AppCustomizationSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var initialized = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun initialize(context: Context, nowMs: Long = System.currentTimeMillis()) {
        if (initialized) return
        val appCtx = context.applicationContext
        val p = prefs(appCtx)
        val owned = p.getStringSet(KEY_OWNED_ITEMS, emptySet()).orEmpty().toSet()
        val bubble = CoachingBubbleStyle.fromId(p.getString(KEY_SELECTED_BUBBLE, CoachingBubbleStyle.DEFAULT.id))
        val calendar = CalendarPaperTheme.fromId(p.getString(KEY_SELECTED_CALENDAR, CalendarPaperTheme.DEFAULT.id))

        var trialSeason = p.getString(KEY_TRIAL_SEASON, null)?.let { name ->
            runCatching { SeasonThemeMode.valueOf(name) }.getOrNull()
        }?.takeIf { AppCustomizationPolicy.isPurchasableSeason(it) }
        var trialStartedAt = p.getLong(KEY_TRIAL_STARTED_AT, 0L)

        // 첫 실행 시 현재 달의 계절 1개를 7일간 무료 체험할 수 있도록 자동 시작합니다.
        if (trialSeason == null || trialStartedAt <= 0L) {
            val currentCalendarSeason = UserThemeStore.resolveActiveSeason(SeasonThemeMode.AUTO)
                .takeIf { AppCustomizationPolicy.isPurchasableSeason(it) }
                ?: SeasonThemeMode.WINTER
            trialSeason = currentCalendarSeason
            trialStartedAt = nowMs
            p.edit()
                .putString(KEY_TRIAL_SEASON, trialSeason.name)
                .putLong(KEY_TRIAL_STARTED_AT, trialStartedAt)
                .apply()
        }

        _snapshot.value = AppCustomizationSnapshot(
            ownedItemIds = owned,
            selectedBubbleStyle = bubble,
            selectedCalendarTheme = calendar,
            seasonTrialSeason = trialSeason,
            seasonTrialStartedAtMs = trialStartedAt
        )
        initialized = true
    }

    @Synchronized
    fun getSnapshot(context: Context): AppCustomizationSnapshot {
        initialize(context)
        return _snapshot.value
    }

    fun getSeasonTrialStatus(
        context: Context,
        nowMs: Long = System.currentTimeMillis()
    ): SeasonTrialStatus {
        val snap = getSnapshot(context)
        return AppCustomizationPolicy.evaluateSeasonTrial(
            trialSeason = snap.seasonTrialSeason,
            startedAtMs = snap.seasonTrialStartedAtMs,
            nowMs = nowMs
        )
    }

    fun getEffectiveBubbleStyle(context: Context): CoachingBubbleStyle {
        val snap = getSnapshot(context)
        val isPlus = SubscriptionEntitlementStore.isPlusActive(context)
        return AppCustomizationPolicy.resolveEffectiveBubbleStyle(
            requested = snap.selectedBubbleStyle,
            ownedItemIds = snap.ownedItemIds,
            isPlusActive = isPlus
        )
    }

    fun getEffectiveCalendarTheme(context: Context): CalendarPaperTheme {
        val snap = getSnapshot(context)
        val isPlus = SubscriptionEntitlementStore.isPlusActive(context)
        return AppCustomizationPolicy.resolveEffectiveCalendarTheme(
            requested = snap.selectedCalendarTheme,
            ownedItemIds = snap.ownedItemIds,
            isPlusActive = isPlus
        )
    }

    fun getEffectiveSeasonMode(
        context: Context,
        requestedMode: SeasonThemeMode = UserThemeStore.getSeasonMode(context),
        nowMs: Long = System.currentTimeMillis()
    ): SeasonThemeMode {
        val snap = getSnapshot(context)
        val isPlus = SubscriptionEntitlementStore.isPlusActive(context)
        val trial = AppCustomizationPolicy.evaluateSeasonTrial(
            trialSeason = snap.seasonTrialSeason,
            startedAtMs = snap.seasonTrialStartedAtMs,
            nowMs = nowMs
        )
        return AppCustomizationPolicy.resolveEffectiveSeasonMode(
            requestedMode = requestedMode,
            ownedItemIds = snap.ownedItemIds,
            isPlusActive = isPlus,
            trialStatus = trial
        )
    }

    @Synchronized
    fun purchaseBubbleStyle(context: Context, style: CoachingBubbleStyle): CustomizationPurchaseResult {
        initialize(context)
        if (style.accessPolicy == CustomizationAccessPolicy.PLUS_ONLY) {
            return CustomizationPurchaseResult.PlusOnlyRequired
        }
        val snap = _snapshot.value
        if (AppCustomizationPolicy.isBubbleStyleOwned(style, snap.ownedItemIds)) {
            equipBubbleStyle(context, style)
            return CustomizationPurchaseResult.AlreadyOwned
        }
        if (!UserRewardStore.spendPoints(context, style.pricePoints)) {
            return CustomizationPurchaseResult.InsufficientPoints
        }
        val nextOwned = snap.ownedItemIds + style.ownershipKey
        prefs(context).edit()
            .putStringSet(KEY_OWNED_ITEMS, nextOwned)
            .putString(KEY_SELECTED_BUBBLE, style.id)
            .apply()
        _snapshot.value = snap.copy(
            ownedItemIds = nextOwned,
            selectedBubbleStyle = style
        )
        return CustomizationPurchaseResult.Purchased()
    }

    @Synchronized
    fun equipBubbleStyle(context: Context, style: CoachingBubbleStyle): Boolean {
        initialize(context)
        val snap = _snapshot.value
        val isPlus = SubscriptionEntitlementStore.isPlusActive(context)
        if (!AppCustomizationPolicy.isBubbleStyleUsable(style, snap.ownedItemIds, isPlus)) {
            return false
        }
        prefs(context).edit().putString(KEY_SELECTED_BUBBLE, style.id).apply()
        _snapshot.value = snap.copy(selectedBubbleStyle = style)
        return true
    }

    @Synchronized
    fun purchaseCalendarTheme(context: Context, theme: CalendarPaperTheme): CustomizationPurchaseResult {
        initialize(context)
        if (theme.accessPolicy == CustomizationAccessPolicy.PLUS_ONLY) {
            return CustomizationPurchaseResult.PlusOnlyRequired
        }
        val snap = _snapshot.value
        if (AppCustomizationPolicy.isCalendarThemeOwned(theme, snap.ownedItemIds)) {
            equipCalendarTheme(context, theme)
            return CustomizationPurchaseResult.AlreadyOwned
        }
        if (!UserRewardStore.spendPoints(context, theme.pricePoints)) {
            return CustomizationPurchaseResult.InsufficientPoints
        }
        val nextOwned = snap.ownedItemIds + theme.ownershipKey
        prefs(context).edit()
            .putStringSet(KEY_OWNED_ITEMS, nextOwned)
            .putString(KEY_SELECTED_CALENDAR, theme.id)
            .apply()
        _snapshot.value = snap.copy(
            ownedItemIds = nextOwned,
            selectedCalendarTheme = theme
        )
        com.example.itv.infrastructure.widget.ItvWidgetUpdater.notifyThemeChanged(context)
        return CustomizationPurchaseResult.Purchased()
    }

    @Synchronized
    fun equipCalendarTheme(context: Context, theme: CalendarPaperTheme): Boolean {
        initialize(context)
        val snap = _snapshot.value
        val isPlus = SubscriptionEntitlementStore.isPlusActive(context)
        if (!AppCustomizationPolicy.isCalendarThemeUsable(theme, snap.ownedItemIds, isPlus)) {
            return false
        }
        prefs(context).edit().putString(KEY_SELECTED_CALENDAR, theme.id).apply()
        _snapshot.value = snap.copy(selectedCalendarTheme = theme)
        com.example.itv.infrastructure.widget.ItvWidgetUpdater.notifyThemeChanged(context)
        return true
    }

    @Synchronized
    fun purchaseSeason(context: Context, mode: SeasonThemeMode): CustomizationPurchaseResult {
        initialize(context)
        if (!AppCustomizationPolicy.isPurchasableSeason(mode)) {
            return CustomizationPurchaseResult.InvalidItem
        }
        val snap = _snapshot.value
        val hadAllBefore = AppCustomizationPolicy.hasAllFourSeasonsOwned(snap.ownedItemIds)
        if (AppCustomizationPolicy.isSeasonPermanentlyOwned(mode, snap.ownedItemIds)) {
            equipSeason(context, mode)
            return CustomizationPurchaseResult.AlreadyOwned
        }
        if (!UserRewardStore.spendPoints(context, AppCustomizationPolicy.SEASON_UNLOCK_PRICE_POINTS)) {
            return CustomizationPurchaseResult.InsufficientPoints
        }
        val nextOwned = snap.ownedItemIds + AppCustomizationPolicy.seasonOwnershipKey(mode)
        prefs(context).edit()
            .putStringSet(KEY_OWNED_ITEMS, nextOwned)
            .apply()
        _snapshot.value = snap.copy(ownedItemIds = nextOwned)
        UserThemeStore.setSeasonMode(context, mode)
        val unlockedAutoNow = !hadAllBefore && AppCustomizationPolicy.hasAllFourSeasonsOwned(nextOwned)
        return CustomizationPurchaseResult.Purchased(unlockedAutoSeasonBonus = unlockedAutoNow)
    }

    @Synchronized
    fun equipSeason(
        context: Context,
        mode: SeasonThemeMode,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        initialize(context, nowMs)
        val snap = _snapshot.value
        val isPlus = SubscriptionEntitlementStore.isPlusActive(context)
        val trial = AppCustomizationPolicy.evaluateSeasonTrial(
            trialSeason = snap.seasonTrialSeason,
            startedAtMs = snap.seasonTrialStartedAtMs,
            nowMs = nowMs
        )
        if (!AppCustomizationPolicy.isSeasonUsable(mode, snap.ownedItemIds, isPlus, trial)) {
            return false
        }
        UserThemeStore.setSeasonMode(context, mode)
        return true
    }

    /**
     * 테스트/개발용: 첫 계절 7일 체험을 현재 달 계절로 방금 시작한 상태로 되돌립니다.
     */
    @Synchronized
    fun resetSeasonTrialForTesting(context: Context, nowMs: Long = System.currentTimeMillis()) {
        initialize(context, nowMs)
        val currentSeason = UserThemeStore.resolveActiveSeason(SeasonThemeMode.AUTO)
            .takeIf { AppCustomizationPolicy.isPurchasableSeason(it) }
            ?: SeasonThemeMode.WINTER
        prefs(context).edit()
            .putString(KEY_TRIAL_SEASON, currentSeason.name)
            .putLong(KEY_TRIAL_STARTED_AT, nowMs)
            .apply()
        _snapshot.value = _snapshot.value.copy(
            seasonTrialSeason = currentSeason,
            seasonTrialStartedAtMs = nowMs
        )
        UserThemeStore.setSeasonMode(context, currentSeason)
    }

    /**
     * 테스트/개발용: 첫 계절 7일 체험을 즉시 만료시켜 폴백 동작을 확인합니다.
     */
    @Synchronized
    fun expireSeasonTrialForTesting(context: Context, nowMs: Long = System.currentTimeMillis()) {
        initialize(context, nowMs)
        val expiredStart = (nowMs - AppCustomizationPolicy.SEASON_TRIAL_DURATION_MS - 60_000L).coerceAtLeast(1L)
        val existingSeason = _snapshot.value.seasonTrialSeason ?: SeasonThemeMode.WINTER
        prefs(context).edit()
            .putString(KEY_TRIAL_SEASON, existingSeason.name)
            .putLong(KEY_TRIAL_STARTED_AT, expiredStart)
            .apply()
        _snapshot.value = _snapshot.value.copy(
            seasonTrialSeason = existingSeason,
            seasonTrialStartedAtMs = expiredStart
        )
    }

    @Synchronized
    fun exportCloudJson(context: Context): JSONObject {
        val snap = getSnapshot(context)
        return JSONObject().apply {
            put("v", 1)
            put("ownedItemIds", JSONArray(snap.ownedItemIds.sorted()))
            put("selectedBubbleId", snap.selectedBubbleStyle.id)
            put("selectedCalendarId", snap.selectedCalendarTheme.id)
            snap.seasonTrialSeason?.let { put("trialSeason", it.name) }
            if (snap.seasonTrialStartedAtMs > 0L) {
                put("trialStartedAtMs", snap.seasonTrialStartedAtMs)
            }
        }
    }

    internal fun mergeSnapshots(
        local: AppCustomizationSnapshot,
        remote: AppCustomizationSnapshot,
        mergeWithLocal: Boolean
    ): AppCustomizationSnapshot {
        if (!mergeWithLocal) return remote
        val mergedOwned = local.ownedItemIds + remote.ownedItemIds
        val mergedBubble = if (remote.selectedBubbleStyle != CoachingBubbleStyle.DEFAULT) {
            remote.selectedBubbleStyle
        } else {
            local.selectedBubbleStyle
        }
        val mergedCalendar = if (remote.selectedCalendarTheme != CalendarPaperTheme.DEFAULT) {
            remote.selectedCalendarTheme
        } else {
            local.selectedCalendarTheme
        }
        // Keep earliest valid trial start so re-linking/re-installing cannot reset the 7-day trial
        val (trialSeason, trialStart) = when {
            local.seasonTrialStartedAtMs > 0L && remote.seasonTrialStartedAtMs > 0L -> {
                if (remote.seasonTrialStartedAtMs <= local.seasonTrialStartedAtMs) {
                    remote.seasonTrialSeason to remote.seasonTrialStartedAtMs
                } else {
                    local.seasonTrialSeason to local.seasonTrialStartedAtMs
                }
            }
            remote.seasonTrialStartedAtMs > 0L -> remote.seasonTrialSeason to remote.seasonTrialStartedAtMs
            else -> local.seasonTrialSeason to local.seasonTrialStartedAtMs
        }
        return AppCustomizationSnapshot(
            ownedItemIds = mergedOwned,
            selectedBubbleStyle = mergedBubble,
            selectedCalendarTheme = mergedCalendar,
            seasonTrialSeason = trialSeason,
            seasonTrialStartedAtMs = trialStart
        )
    }

    @Synchronized
    fun restoreFromCloudJson(
        context: Context,
        obj: JSONObject,
        mergeWithLocal: Boolean
    ) {
        initialize(context)
        val validBubbleKeys = CoachingBubbleStyle.entries.map { it.ownershipKey }.toSet()
        val validCalendarKeys = CalendarPaperTheme.entries.map { it.ownershipKey }.toSet()
        val validSeasonKeys = AppCustomizationPolicy.PURCHASABLE_SEASONS
            .map { AppCustomizationPolicy.seasonOwnershipKey(it) }
            .toSet()
        val allValidKeys = validBubbleKeys + validCalendarKeys + validSeasonKeys

        val remoteOwned = mutableSetOf<String>()
        obj.optJSONArray("ownedItemIds")?.let { arr ->
            for (i in 0 until arr.length()) {
                val id = arr.optString(i, "")
                if (id in allValidKeys) remoteOwned.add(id)
            }
        }
        val remoteBubble = CoachingBubbleStyle.fromId(obj.optString("selectedBubbleId", ""))
        val remoteCalendar = CalendarPaperTheme.fromId(obj.optString("selectedCalendarId", ""))
        val remoteTrialSeason = obj.optString("trialSeason", "")
            .takeIf { it.isNotBlank() }
            ?.let { runCatching { SeasonThemeMode.valueOf(it) }.getOrNull() }
            ?.takeIf { AppCustomizationPolicy.isPurchasableSeason(it) }
        val remoteTrialStart = obj.optLong("trialStartedAtMs", 0L).coerceAtLeast(0L)

        val remoteSnap = AppCustomizationSnapshot(
            ownedItemIds = remoteOwned,
            selectedBubbleStyle = remoteBubble,
            selectedCalendarTheme = remoteCalendar,
            seasonTrialSeason = remoteTrialSeason,
            seasonTrialStartedAtMs = remoteTrialStart
        )
        val merged = mergeSnapshots(
            local = _snapshot.value,
            remote = remoteSnap,
            mergeWithLocal = mergeWithLocal
        )

        val editor = prefs(context).edit()
            .putStringSet(KEY_OWNED_ITEMS, merged.ownedItemIds)
            .putString(KEY_SELECTED_BUBBLE, merged.selectedBubbleStyle.id)
            .putString(KEY_SELECTED_CALENDAR, merged.selectedCalendarTheme.id)
        if (merged.seasonTrialSeason != null && merged.seasonTrialStartedAtMs > 0L) {
            editor.putString(KEY_TRIAL_SEASON, merged.seasonTrialSeason.name)
            editor.putLong(KEY_TRIAL_STARTED_AT, merged.seasonTrialStartedAtMs)
        }
        editor.commit()
        _snapshot.value = merged
        com.example.itv.infrastructure.widget.ItvWidgetUpdater.notifyThemeChanged(context)
    }

    @Synchronized
    fun reset(context: Context) {
        prefs(context).edit().clear().commit()
        _snapshot.value = AppCustomizationSnapshot()
        initialized = false
    }

    @Composable
    fun rememberEffectiveBubbleStyle(): CoachingBubbleStyle {
        val context = LocalContext.current
        initialize(context)
        val snap by snapshot.collectAsState()
        val isPlus = SubscriptionEntitlementStore.rememberIsPlusActive()
        return AppCustomizationPolicy.resolveEffectiveBubbleStyle(
            requested = snap.selectedBubbleStyle,
            ownedItemIds = snap.ownedItemIds,
            isPlusActive = isPlus
        )
    }

    @Composable
    fun rememberEffectiveCalendarTheme(): CalendarPaperTheme {
        val context = LocalContext.current
        initialize(context)
        val snap by snapshot.collectAsState()
        val isPlus = SubscriptionEntitlementStore.rememberIsPlusActive()
        return AppCustomizationPolicy.resolveEffectiveCalendarTheme(
            requested = snap.selectedCalendarTheme,
            ownedItemIds = snap.ownedItemIds,
            isPlusActive = isPlus
        )
    }

    @Composable
    fun rememberEffectiveSeasonMode(): SeasonThemeMode {
        val context = LocalContext.current
        initialize(context)
        val snap by snapshot.collectAsState()
        val isPlus = SubscriptionEntitlementStore.rememberIsPlusActive()
        val requested by UserThemeStore.seasonModeState.collectAsState()
        UserThemeStore.initialize(context)
        val trial = AppCustomizationPolicy.evaluateSeasonTrial(
            trialSeason = snap.seasonTrialSeason,
            startedAtMs = snap.seasonTrialStartedAtMs
        )
        return AppCustomizationPolicy.resolveEffectiveSeasonMode(
            requestedMode = requested,
            ownedItemIds = snap.ownedItemIds,
            isPlusActive = isPlus,
            trialStatus = trial
        )
    }
}
