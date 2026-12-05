package com.example.itv.presentation.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.example.itv.infrastructure.widget.ItvWidgetUpdater

/**
 * 2×2 ITV 강아지 상태 위젯의 AppWidget Receiver.
 *
 * - 첫 위젯이 홈 화면에 놓일 때(`onEnabled`): 30분 주기 저전력 WorkManager 동기화 등록 + 초기 1회 동기화.
 * - 마지막 위젯이 홈 화면에서 제거될 때(`onDisabled`): 주기 워커 즉시 완전 취소(배터리 소모 0).
 */
class ItvStatusWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = ItvStatusWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        ItvWidgetUpdater.ensurePeriodicSyncScheduled(context)
        ItvWidgetUpdater.enqueueInitialSync(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        ItvWidgetUpdater.cancelPeriodicSync(context)
    }
}
