package com.example.itv.presentation.jev

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.Chronometer
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.itv.infrastructure.observation.accessibility.WritingGuardService
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/** Only invoked by an explicit Shorts/Reels test launch. No comment content is inspected. */
internal suspend fun showFilmingScenePreview(input: FilmingInput, context: Context, onTarget: () -> Boolean) {
    if (!input.calling && !input.writing) return
    withTimeoutOrNull(12_000) {
        while (!onTarget()) delay(150)
        true
    } ?: return
    val accessibility = WritingGuardService.activeInstance ?: return
    if (input.calling) {
        showFilmingCall(accessibility, onTarget)
        return
    }
    val opened = input.foreground == input.target.pkg &&
        openFilmingComments(accessibility, input.target, onTarget)
    if (!opened && onTarget()) {
        Toast.makeText(context, "댓글창을 자동으로 열 수 없어요. 영상의 댓글 버튼을 눌러 주세요.", Toast.LENGTH_LONG).show()
    }
}

@Suppress("DEPRECATION")
private suspend fun openFilmingComments(
    service: AccessibilityService, target: FilmTarget, onTarget: () -> Boolean
): Boolean {
    val reels = target == FilmTarget.REELS
    val viewers = if (reels) listOf("clips_viewer_view_pager", "clips_video_container", "clips_viewer_content_layout")
        else listOf("reel_recycler", "reel_watch_fragment_root", "shorts_container")
    val sheets = if (reels) listOf("layout_comment_thread_parent", "layout_comment_thread_edittext", "comments_list")
        else listOf("comments_header_layout", "comments_section_header")
    val buttons = if (reels) listOf("clips_ufi_comments_button") else listOf("shorts_comment", "comment_button")
    var clicked = false
    return withTimeoutOrNull(6_000) {
        while (onTarget()) {
            val root = service.rootInActiveWindow
            try {
                if (root?.packageName == target.pkg) {
                    fun match(ids: List<String>, accept: (AccessibilityNodeInfo) -> Boolean = { true }) = ids.any { id ->
                        val nodes = root.findAccessibilityNodeInfosByViewId("${target.pkg}:id/$id")
                        try { nodes.any { it.isVisibleToUser && accept(it) } }
                        finally { nodes.forEach { it.recycle() } }
                    }
                    if (match(sheets)) return@withTimeoutOrNull true
                    if (!clicked && match(viewers)) {
                        clicked = match(buttons) { button ->
                            if (button.isClickable) button.isEnabled && button.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                            else {
                                // Some releases put the ID on the icon and the action on its wrapper.
                                val parent = button.parent ?: return@match false
                                try { parent.isVisibleToUser && parent.isEnabled && parent.isClickable &&
                                    parent.performAction(AccessibilityNodeInfo.ACTION_CLICK) }
                                finally { parent.recycle() }
                            }
                        }
                    }
                }
            } finally { root?.recycle() }
            delay(250)
        }
        false
    } == true
}

private suspend fun showFilmingCall(service: AccessibilityService, onTarget: () -> Boolean) {
    fun dp(value: Int) = (value * service.resources.displayMetrics.density).roundToInt()
    val panel = LinearLayout(service).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(20), dp(14), dp(20), dp(12))
        background = GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(Color.rgb(32, 43, 42))
        }
    }
    fun label(value: String, size: Float) = TextView(service).apply {
        text = value
        textSize = size
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
    }
    panel.addView(label("시연용 통화", 13f))
    panel.addView(label("친구", 24f).apply { setTypeface(typeface, Typeface.BOLD) })
    val timer = Chronometer(service).apply {
        format = "스피커폰 통화 중 · %s"
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        base = SystemClock.elapsedRealtime()
    }
    panel.addView(timer)
    var ended = false
    panel.addView(Button(service).apply {
        text = "통화 종료"
        setTextColor(Color.WHITE)
        backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(176, 49, 59))
        setOnClickListener { ended = true }
    })
    val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        y = dp(16)
        title = "ITV 시연용 통화"
    }
    val windows = service.getSystemService(WindowManager::class.java)
    windows.addView(panel, params)
    try {
        timer.start()
        while (!ended && onTarget() && WritingGuardService.activeInstance === service) delay(150)
    } finally {
        timer.stop()
        try { windows.removeViewImmediate(panel) } catch (_: IllegalArgumentException) { /* Service disconnected. */ }
    }
}
