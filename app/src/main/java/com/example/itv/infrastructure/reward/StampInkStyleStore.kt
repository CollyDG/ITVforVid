package com.example.itv.infrastructure.reward

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.itv.domain.reward.StampInkStyle
import com.example.itv.domain.reward.StampInkStylePolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class StampInkStyleState(
    val selectedStyle: StampInkStyle = StampInkStyle.DEFAULT,
    val unlockedStyleIds: Set<String> = setOf(StampInkStyle.DEFAULT.id)
)

/**
 * Local-only SharedPreferences store for streak-unlocked stamp ink styles.
 *
 * Keeps zero network/Firestore overhead while preserving permanently unlocked ink styles
 * once the user reaches their streak milestone.
 */
object StampInkStyleStore {
    internal const val PREF_NAME = "itv_stamp_ink_style_store_v1"
    private const val KEY_SELECTED_STYLE_ID = "key_selected_style_id"
    private const val KEY_UNLOCKED_STYLE_IDS = "key_unlocked_style_ids"

    private val _state = MutableStateFlow<StampInkStyleState?>(null)
    val state: StateFlow<StampInkStyleState?> = _state.asStateFlow()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun getState(context: Context, highestStreak: Int = 0): StampInkStyleState {
        val p = prefs(context)
        val storedUnlocked = p.getStringSet(KEY_UNLOCKED_STYLE_IDS, null)
            .orEmpty()
            .toMutableSet()
            .apply { add(StampInkStyle.DEFAULT.id) }

        val newlyUnlocked = StampInkStylePolicy.newlyUnlockedStyles(highestStreak, storedUnlocked)
        if (newlyUnlocked.isNotEmpty()) {
            newlyUnlocked.forEach { storedUnlocked.add(it.id) }
            p.edit().putStringSet(KEY_UNLOCKED_STYLE_IDS, storedUnlocked).apply()
        }

        val resolvedSelected = StampInkStylePolicy.resolveSelectedStyle(
            requestedStyleId = p.getString(KEY_SELECTED_STYLE_ID, StampInkStyle.DEFAULT.id),
            highestStreak = highestStreak,
            persistedUnlockedIds = storedUnlocked
        )

        val snapshot = StampInkStyleState(
            selectedStyle = resolvedSelected,
            unlockedStyleIds = storedUnlocked.toSet()
        )
        if (_state.value != snapshot) {
            _state.value = snapshot
        }
        return snapshot
    }

    @Synchronized
    fun syncWithStreak(
        context: Context,
        currentStreak: Int,
        bestStreak: Int
    ): List<StampInkStyle> {
        val highest = maxOf(currentStreak, bestStreak, 0)
        val p = prefs(context)
        val prevUnlocked = p.getStringSet(KEY_UNLOCKED_STYLE_IDS, null)
            .orEmpty()
            .toMutableSet()
            .apply { add(StampInkStyle.DEFAULT.id) }

        val newlyUnlocked = StampInkStylePolicy.newlyUnlockedStyles(highest, prevUnlocked)
        if (newlyUnlocked.isNotEmpty()) {
            newlyUnlocked.forEach { prevUnlocked.add(it.id) }
            p.edit().putStringSet(KEY_UNLOCKED_STYLE_IDS, prevUnlocked).apply()
        }

        val resolvedSelected = StampInkStylePolicy.resolveSelectedStyle(
            requestedStyleId = p.getString(KEY_SELECTED_STYLE_ID, StampInkStyle.DEFAULT.id),
            highestStreak = highest,
            persistedUnlockedIds = prevUnlocked
        )
        _state.value = StampInkStyleState(
            selectedStyle = resolvedSelected,
            unlockedStyleIds = prevUnlocked.toSet()
        )
        return newlyUnlocked
    }

    @Synchronized
    fun selectStyle(
        context: Context,
        style: StampInkStyle,
        highestStreak: Int = 0
    ): Boolean {
        val current = getState(context, highestStreak)
        if (!StampInkStylePolicy.isUnlocked(style, highestStreak, current.unlockedStyleIds)) {
            return false
        }
        val nextUnlocked = current.unlockedStyleIds + style.id
        prefs(context).edit()
            .putString(KEY_SELECTED_STYLE_ID, style.id)
            .putStringSet(KEY_UNLOCKED_STYLE_IDS, nextUnlocked)
            .apply()
        _state.value = StampInkStyleState(
            selectedStyle = style,
            unlockedStyleIds = nextUnlocked
        )
        return true
    }

    @Synchronized
    fun restoreFromCloud(
        context: Context,
        selectedStyleId: String?,
        unlockedStyleIds: Set<String>,
        highestStreak: Int,
        mergeWithLocal: Boolean
    ) {
        val p = prefs(context)
        val localUnlocked = if (mergeWithLocal) {
            p.getStringSet(KEY_UNLOCKED_STYLE_IDS, null).orEmpty()
        } else {
            emptySet()
        }
        val validIds = StampInkStyle.entries.map { it.id }.toSet()
        val combinedUnlocked = buildSet {
            add(StampInkStyle.DEFAULT.id)
            localUnlocked.filterTo(this) { it in validIds }
            unlockedStyleIds.filterTo(this) { it in validIds }
            StampInkStylePolicy.newlyUnlockedStyles(highestStreak, this).forEach { add(it.id) }
        }
        val preferredId = selectedStyleId?.takeIf { it in validIds }
            ?: if (mergeWithLocal) p.getString(KEY_SELECTED_STYLE_ID, StampInkStyle.DEFAULT.id) else StampInkStyle.DEFAULT.id
        val resolvedSelected = StampInkStylePolicy.resolveSelectedStyle(
            requestedStyleId = preferredId,
            highestStreak = highestStreak,
            persistedUnlockedIds = combinedUnlocked
        )
        p.edit()
            .putString(KEY_SELECTED_STYLE_ID, resolvedSelected.id)
            .putStringSet(KEY_UNLOCKED_STYLE_IDS, combinedUnlocked)
            .commit()
        _state.value = StampInkStyleState(
            selectedStyle = resolvedSelected,
            unlockedStyleIds = combinedUnlocked
        )
    }

    @Synchronized
    fun clearAll(context: Context) {
        prefs(context).edit().clear().apply()
        _state.value = StampInkStyleState()
    }

    @Composable
    fun rememberSelectedStyle(): StampInkStyle {
        val context = LocalContext.current
        val initial = remember(context) { getState(context).selectedStyle }
        val stateValue by state.collectAsState()
        return stateValue?.selectedStyle ?: initial
    }
}
