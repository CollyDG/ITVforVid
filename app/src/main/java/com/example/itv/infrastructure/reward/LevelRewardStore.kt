package com.example.itv.infrastructure.reward

import android.content.Context
import android.content.SharedPreferences
import com.example.itv.domain.reward.LevelPerksSnapshot
import com.example.itv.domain.reward.LevelProfileFrame
import com.example.itv.domain.reward.LevelRewardPolicy
import com.example.itv.domain.reward.LevelUpCelebrationEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LevelCustomizationState(
    val selectedTitleLevel: Int? = null,
    val selectedFrameId: String? = null
)

/**
 * 유저가 장착한 레벨 칭호·프로필 테두리 저장 및 실시간 레벨업 축하 이벤트 큐를 관리합니다.
 */
object LevelRewardStore {
    internal const val PREF_NAME = "itv_level_reward_store_v1"
    private const val KEY_SELECTED_TITLE_LEVEL = "key_selected_title_level"
    private const val KEY_SELECTED_FRAME_ID = "key_selected_frame_id"

    private val _customization = MutableStateFlow<LevelCustomizationState?>(null)
    val customization: StateFlow<LevelCustomizationState?> = _customization.asStateFlow()

    private val _pendingLevelUp = MutableStateFlow<LevelUpCelebrationEvent?>(null)
    val pendingLevelUp: StateFlow<LevelUpCelebrationEvent?> = _pendingLevelUp.asStateFlow()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun getCustomization(context: Context): LevelCustomizationState {
        _customization.value?.let { return it }
        val p = prefs(context)
        val titleLvl = p.getInt(KEY_SELECTED_TITLE_LEVEL, -1).takeIf { it > 0 }
        val frameId = p.getString(KEY_SELECTED_FRAME_ID, null)?.takeIf { it.isNotBlank() }
        return LevelCustomizationState(
            selectedTitleLevel = titleLvl,
            selectedFrameId = frameId
        ).also { _customization.value = it }
    }

    fun getPerks(context: Context, level: Int = UserRewardStore.getReward(context).currentLevel): LevelPerksSnapshot {
        val custom = getCustomization(context)
        return LevelRewardPolicy.buildPerks(
            level = level,
            selectedTitleLevel = custom.selectedTitleLevel,
            selectedFrameId = custom.selectedFrameId
        )
    }

    @Synchronized
    fun selectTitle(context: Context, requiredLevel: Int, currentLevel: Int): Boolean {
        if (currentLevel < requiredLevel) return false
        if (LevelRewardPolicy.MILESTONES.none { it.requiredLevel == requiredLevel }) return false
        val current = getCustomization(context)
        prefs(context).edit()
            .putInt(KEY_SELECTED_TITLE_LEVEL, requiredLevel)
            .apply()
        _customization.value = current.copy(selectedTitleLevel = requiredLevel)
        return true
    }

    @Synchronized
    fun selectProfileFrame(context: Context, frame: LevelProfileFrame, currentLevel: Int): Boolean {
        if (currentLevel < frame.requiredLevel) return false
        val current = getCustomization(context)
        prefs(context).edit()
            .putString(KEY_SELECTED_FRAME_ID, frame.id)
            .apply()
        _customization.value = current.copy(selectedFrameId = frame.id)
        return true
    }

    /**
     * 실제 레벨업 발생 시 호출됩니다.
     * - 새로 해금된 칭호·테두리가 있다면 기본 자동 장착(아직 수동 고정하지 않은 경우)되도록 유지하며,
     *   메인 화면에서 축하 팝업을 띄울 수 있도록 [pendingLevelUp] 이벤트를 발행합니다.
     */
    @Synchronized
    fun notifyLevelUp(context: Context, oldLevel: Int, newLevel: Int): LevelUpCelebrationEvent? {
        if (newLevel <= oldLevel) return null
        val event = LevelRewardPolicy.buildLevelUpEvent(
            oldLevel = oldLevel,
            newLevel = newLevel,
            isTestPreview = false
        )
        val latestUnlock = event.primaryUnlockedMilestone
        if (latestUnlock != null) {
            val current = getCustomization(context)
            // 새로 해금된 마일스톤 칭호/테두리를 즉시 체감할 수 있도록 자동 반영
            prefs(context).edit()
                .putInt(KEY_SELECTED_TITLE_LEVEL, latestUnlock.requiredLevel)
                .putString(KEY_SELECTED_FRAME_ID, latestUnlock.profileFrame.id)
                .apply()
            _customization.value = current.copy(
                selectedTitleLevel = latestUnlock.requiredLevel,
                selectedFrameId = latestUnlock.profileFrame.id
            )
        }

        // 이미 대기 중인 레벨업 이벤트가 있다면 oldLevel을 보존해 누적 레벨업으로 병합
        val existing = _pendingLevelUp.value
        _pendingLevelUp.value = if (existing != null && !existing.isTestPreview && existing.newLevel <= newLevel) {
            LevelRewardPolicy.buildLevelUpEvent(
                oldLevel = minOf(existing.oldLevel, oldLevel),
                newLevel = newLevel,
                isTestPreview = false
            )
        } else {
            event
        }
        return _pendingLevelUp.value
    }

    fun consumePendingLevelUp() {
        _pendingLevelUp.value = null
    }

    @Synchronized
    fun restoreFromCloud(
        context: Context,
        selectedTitleLevel: Int?,
        selectedFrameId: String?,
        mergeWithLocal: Boolean
    ) {
        val current = getCustomization(context)
        val validTitle = selectedTitleLevel?.takeIf { lvl ->
            LevelRewardPolicy.MILESTONES.any { it.requiredLevel == lvl }
        }
        val validFrame = selectedFrameId?.takeIf { id ->
            LevelProfileFrame.entries.any { it.id == id }
        }
        val nextTitle = if (mergeWithLocal) (validTitle ?: current.selectedTitleLevel) else validTitle
        val nextFrame = if (mergeWithLocal) (validFrame ?: current.selectedFrameId) else validFrame

        val editor = prefs(context).edit()
        if (nextTitle != null) editor.putInt(KEY_SELECTED_TITLE_LEVEL, nextTitle) else editor.remove(KEY_SELECTED_TITLE_LEVEL)
        if (nextFrame != null) editor.putString(KEY_SELECTED_FRAME_ID, nextFrame) else editor.remove(KEY_SELECTED_FRAME_ID)
        editor.commit()
        _customization.value = LevelCustomizationState(
            selectedTitleLevel = nextTitle,
            selectedFrameId = nextFrame
        )
    }

    @Synchronized
    fun reset(context: Context) {
        prefs(context).edit().clear().apply()
        _customization.value = LevelCustomizationState()
        _pendingLevelUp.value = null
    }
}
