package com.example.itv.video

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.LinearLayout
import android.widget.TextView
import com.example.itv.domain.coaching.PreInterventionDecision

/** One launch, one cue. All session state is confined to the main thread. */
class VideoCueService : AccessibilityService() {
    companion object {
        internal var connected: VideoCueService? = null
            private set
    }

    private val timer = Handler(Looper.getMainLooper())
    private val windows by lazy { getSystemService(WindowManager::class.java) }
    private var target: String? = null
    private var cue: PreInterventionDecision? = null
    private var arrived = false
    private var bubble: View? = null

    override fun onServiceConnected() { connected = this }

    internal fun arm(target: String, cue: PreInterventionDecision) {
        clear()
        this.target = target
        this.cue = cue
        timer.postDelayed({ clear() }, 30_000)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (target == null || event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val foreground = event.packageName?.toString() ?: return
        // The accessibility overlay can announce its own window. Returning to the
        // studio is handled by VideoStudioActivity.onResume().
        if (foreground == packageName) return
        if (foreground == target && !arrived) {
            arrived = true
            timer.postDelayed({ showCue() }, 1200)
        } else if (arrived && foreground != target) {
            clear()
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun showCue() {
        val decision = cue ?: return
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.rgb(255, 251, 236))
                cornerRadius = dp(20).toFloat()
            }
            elevation = dp(6).toFloat()
            setOnClickListener { clear() }
        }
        fun line(text: String, size: Float) = TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(Color.rgb(34, 56, 48))
        }
        panel.addView(line("ITV   ·   촬영용 휴식 제안", 13f))
        panel.addView(line(decision.bubbleContent.headline, 19f).apply {
            setPadding(0, dp(6), 0, dp(4))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        panel.addView(line(decision.reason, 15f))
        panel.addView(line("탭하여 닫기", 12f).apply { setPadding(0, dp(8), 0, 0) })
        val layout = WindowManager.LayoutParams(
            dp(300).coerceAtMost(resources.displayMetrics.widthPixels - dp(32)),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(68)
            setTitle("ITV 촬영용 휴식 제안")
        }
        windows.addView(panel, layout)
        bubble = panel
    }

    internal fun clear() {
        timer.removeCallbacksAndMessages(null)
        bubble?.let { windows.removeViewImmediate(it) }
        bubble = null
        target = null
        cue = null
        arrived = false
    }

    override fun onInterrupt() = clear()
    override fun onDestroy() {
        clear()
        connected = null
        super.onDestroy()
    }
}
