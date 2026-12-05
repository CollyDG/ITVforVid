package com.example.itv.infrastructure.subscription

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SubscriptionSource {
    NONE,
    DEV_PREVIEW,
    GOOGLE_PLAY_BILLING
}

data class SubscriptionEntitlementState(
    val isPlusActive: Boolean = false,
    val source: SubscriptionSource = SubscriptionSource.NONE,
    val planName: String? = null
)

/**
 * ITV Plus 구독 권한 중앙 저장소.
 *
 * 현재는 개발/테스트용 시뮬레이션 토글([setDevPreviewPlusActive])을 지원하며,
 * 향후 Google Play Billing + 서버 영수증 검증 연동 시 [updateVerifiedBillingEntitlement]만 연결하면
 * 앱 꾸미기 상점·4계절 배경·말풍선·캐릭터·포인트 보너스 전체가 코드 수정 없이 그대로 동작합니다.
 */
object SubscriptionEntitlementStore {
    internal const val PREF_NAME = "itv_subscription_entitlement_v1"
    private const val KEY_DEV_PREVIEW_ACTIVE = "key_dev_preview_plus_active"
    private const val KEY_BILLING_ACTIVE = "key_billing_plus_active"
    private const val KEY_PLAN_NAME = "key_plan_name"

    private val _state = MutableStateFlow(SubscriptionEntitlementState())
    val state: StateFlow<SubscriptionEntitlementState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun initialize(context: Context) {
        if (initialized) return
        val p = prefs(context)
        val billingActive = p.getBoolean(KEY_BILLING_ACTIVE, false)
        val devActive = p.getBoolean(KEY_DEV_PREVIEW_ACTIVE, false)
        val planName = p.getString(KEY_PLAN_NAME, null)
        _state.value = resolveState(billingActive, devActive, planName)
        initialized = true
    }

    private fun resolveState(
        billingActive: Boolean,
        devActive: Boolean,
        planName: String?
    ): SubscriptionEntitlementState = when {
        billingActive -> SubscriptionEntitlementState(
            isPlusActive = true,
            source = SubscriptionSource.GOOGLE_PLAY_BILLING,
            planName = planName ?: "ITV Plus"
        )
        devActive -> SubscriptionEntitlementState(
            isPlusActive = true,
            source = SubscriptionSource.DEV_PREVIEW,
            planName = "ITV Plus (미리보기)"
        )
        else -> SubscriptionEntitlementState(
            isPlusActive = false,
            source = SubscriptionSource.NONE,
            planName = null
        )
    }

    fun isPlusActive(context: Context): Boolean {
        initialize(context)
        return _state.value.isPlusActive
    }

    fun getState(context: Context): SubscriptionEntitlementState {
        initialize(context)
        return _state.value
    }

    @Synchronized
    fun setDevPreviewPlusActive(context: Context, active: Boolean) {
        initialize(context)
        val p = prefs(context)
        p.edit().putBoolean(KEY_DEV_PREVIEW_ACTIVE, active).apply()
        _state.value = resolveState(
            billingActive = p.getBoolean(KEY_BILLING_ACTIVE, false),
            devActive = active,
            planName = p.getString(KEY_PLAN_NAME, null)
        )
    }

    @Synchronized
    fun updateVerifiedBillingEntitlement(
        context: Context,
        active: Boolean,
        planName: String? = if (active) "ITV Plus" else null
    ) {
        initialize(context)
        val p = prefs(context)
        p.edit()
            .putBoolean(KEY_BILLING_ACTIVE, active)
            .apply {
                if (planName != null) putString(KEY_PLAN_NAME, planName) else remove(KEY_PLAN_NAME)
            }
            .apply()
        _state.value = resolveState(
            billingActive = active,
            devActive = p.getBoolean(KEY_DEV_PREVIEW_ACTIVE, false),
            planName = planName
        )
    }

    @Synchronized
    fun reset(context: Context) {
        prefs(context).edit().clear().commit()
        _state.value = SubscriptionEntitlementState()
        initialized = false
    }

    @Composable
    fun rememberIsPlusActive(): Boolean {
        val context = LocalContext.current
        initialize(context)
        val current by state.collectAsState()
        return current.isPlusActive
    }
}
