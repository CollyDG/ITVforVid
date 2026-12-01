package com.example.itv.infrastructure.social

import com.example.itv.domain.social.FriendStreakPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 딥링크(`itv://invite?code=XXXXXX`)로 유입된 친구 초대 코드를
 * MainActivity -> ItvMainScreen으로 안전하게 1회 전달하는 경량 이벤트 버스.
 */
object FriendInviteBus {
    private val _pendingCode = MutableStateFlow<String?>(null)
    val pendingCode: StateFlow<String?> = _pendingCode.asStateFlow()

    fun dispatchRawInvite(rawCodeOrUri: String?) {
        val normalized = FriendStreakPolicy.normalizeFriendCode(rawCodeOrUri) ?: return
        _pendingCode.value = normalized
    }

    fun consume() {
        _pendingCode.value = null
    }
}
