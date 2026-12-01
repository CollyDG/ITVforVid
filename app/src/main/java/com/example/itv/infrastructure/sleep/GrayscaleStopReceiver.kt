package com.example.itv.infrastructure.sleep

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * BroadcastReceiver triggered from the explicit notification action button
 * to restore normal full color mode and notify bedtime snooze tracking.
 */
class GrayscaleStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != GrayscaleOverlayController.ACTION_STOP_GRAYSCALE) return
        val controller = GrayscaleOverlayController.getInstance(context)
        if (controller.isActive()) {
            controller.disableGrayscale(manualByUser = true)
            Toast.makeText(context, "화면 색상이 원래대로 복원되었습니다.", Toast.LENGTH_SHORT).show()
        }
    }
}
