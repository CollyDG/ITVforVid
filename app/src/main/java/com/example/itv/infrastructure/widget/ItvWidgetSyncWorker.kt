package com.example.itv.infrastructure.widget

import android.content.Context
import android.os.PowerManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * 초저전력 2×2 홈 화면 위젯 백그라운드 동기화 워커.
 *
 * 배터리 최적화 가드레일:
 * 1. 홈 화면에 배치된 위젯이 0개면 즉시 주기 워커를 취소하고 종료합니다.
 * 2. 화면이 꺼져 있는 동안(수면·주머니 속)에는 OS UsageStats 조회를 건너뛰고 <1ms 만에 종료합니다.
 * 3. WorkManager `setRequiresBatteryNotLow(true)` + 30분 주기(Flex 10분)로 Doze 배치 창에 맞춰 실행됩니다.
 */
class ItvWidgetSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val appCtx = applicationContext
        if (!ItvWidgetUpdater.hasActiveWidgets(appCtx)) {
            ItvWidgetUpdater.cancelPeriodicSync(appCtx)
            return Result.success()
        }

        val force = inputData.getBoolean(KEY_FORCE_REFRESH, false)
        if (!force && !isScreenInteractive(appCtx)) {
            // 화면이 꺼져 있을 땐 누구도 홈 위젯을 보지 않으므로 CPU/UsageStats를 전혀 쓰지 않습니다.
            return Result.success()
        }

        runCatching {
            val snapshot = TodayWidgetHealthEvaluator.evaluate(appCtx)
            ItvWidgetUpdater.pushSnapshot(appCtx, snapshot, force = force)
        }
        return Result.success()
    }

    private fun isScreenInteractive(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return true
        return pm.isInteractive
    }

    companion object {
        const val KEY_FORCE_REFRESH = "key_force_refresh"
    }
}
