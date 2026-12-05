package com.example.itv.domain.coaching

import java.time.LocalDate

/**
 * Daily free dismiss quota & health-score penalty policy.
 *
 * - Users receive [DailyDismissPolicy.BASE_FREE_DAILY_DISMISS_QUOTA] free dismiss per day (0 penalty).
 * - Each dismiss beyond the daily free quota deducts [DailyDismissPolicy.PENALTY_POINTS_PER_EXCESS_DISMISS] points
 *   from that day's health score & stamp, capped at [DailyDismissPolicy.MAX_DAILY_DISMISS_PENALTY] points/day.
 * - [bonusFreeQuota] is built into the status model so future rewarded-ad or Pro bonus
 *   dismiss tickets can plug in without changing policy consumers.
 */
data class DailyDismissStatus(
    val date: LocalDate,
    val dismissCount: Int,
    val bonusFreeQuota: Int = 0
) {
    val safeDismissCount: Int
        get() = dismissCount.coerceAtLeast(0)

    val totalFreeQuota: Int
        get() = DailyDismissPolicy.BASE_FREE_DAILY_DISMISS_QUOTA + bonusFreeQuota.coerceAtLeast(0)

    val remainingFreeDismisses: Int
        get() = (totalFreeQuota - safeDismissCount).coerceAtLeast(0)

    val penalizedDismissCount: Int
        get() = (safeDismissCount - totalFreeQuota).coerceAtLeast(0)

    val totalPenaltyPoints: Int
        get() = (penalizedDismissCount * DailyDismissPolicy.PENALTY_POINTS_PER_EXCESS_DISMISS)
            .coerceAtMost(DailyDismissPolicy.MAX_DAILY_DISMISS_PENALTY)

    val nextDismissIsFree: Boolean
        get() = remainingFreeDismisses > 0

    val nextDismissPenaltyPoints: Int
        get() {
            if (nextDismissIsFree) return 0
            val nextTotal = ((penalizedDismissCount + 1) * DailyDismissPolicy.PENALTY_POINTS_PER_EXCESS_DISMISS)
                .coerceAtMost(DailyDismissPolicy.MAX_DAILY_DISMISS_PENALTY)
            return (nextTotal - totalPenaltyPoints).coerceAtLeast(0)
        }

    val isAtPenaltyCap: Boolean
        get() = !nextDismissIsFree && nextDismissPenaltyPoints == 0
}

data class DailyDismissRecordResult(
    val previousStatus: DailyDismissStatus,
    val updatedStatus: DailyDismissStatus,
    val wasFree: Boolean,
    val appliedPenaltyPoints: Int
)

object DailyDismissPolicy {
    const val BASE_FREE_DAILY_DISMISS_QUOTA: Int = 1
    const val PENALTY_POINTS_PER_EXCESS_DISMISS: Int = 6
    const val MAX_DAILY_DISMISS_PENALTY: Int = 18

    fun evaluate(
        date: LocalDate,
        dismissCount: Int,
        bonusFreeQuota: Int = 0
    ): DailyDismissStatus = DailyDismissStatus(
        date = date,
        dismissCount = dismissCount.coerceAtLeast(0),
        bonusFreeQuota = bonusFreeQuota.coerceAtLeast(0)
    )

    fun applyDismiss(current: DailyDismissStatus): DailyDismissRecordResult {
        val updated = current.copy(dismissCount = current.safeDismissCount + 1)
        val wasFree = current.nextDismissIsFree
        val appliedPenalty = (updated.totalPenaltyPoints - current.totalPenaltyPoints).coerceAtLeast(0)
        return DailyDismissRecordResult(
            previousStatus = current,
            updatedStatus = updated,
            wasFree = wasFree,
            appliedPenaltyPoints = appliedPenalty
        )
    }

    /** Short hint shown in the grab guide line for the cage option. */
    fun grabGuideCageLine(status: DailyDismissStatus): String {
        return when {
            status.nextDismissIsFree ->
                "철창: 닫기 (오늘 무료 ${status.remainingFreeDismisses}회)"
            status.nextDismissPenaltyPoints > 0 ->
                "철창: 닫기 (건강점수 -${status.nextDismissPenaltyPoints}점)"
            else ->
                "철창: 닫기 (감점 상한 도달)"
        }
    }

    /** Short subline shown under HOVER_CAGE speech while dragging the character onto the cage. */
    fun hoverCageSubline(status: DailyDismissStatus): String {
        return when {
            status.nextDismissIsFree ->
                "오늘 무료 닫기 ${status.remainingFreeDismisses}회 남음 · 감점 없음"
            status.nextDismissPenaltyPoints > 0 ->
                "무료 소진 · 오늘 건강점수 -${status.nextDismissPenaltyPoints}점"
            else ->
                "무료 소진 · 오늘 감점 상한(-${MAX_DAILY_DISMISS_PENALTY}점) 도달"
        }
    }

    /** Short confirmation subline shown after dropping the character into the cage. */
    fun dropReactionSubline(result: DailyDismissRecordResult): String {
        return when {
            result.wasFree ->
                "오늘 무료 닫기 사용 · 감점 없음"
            result.appliedPenaltyPoints > 0 && result.updatedStatus.totalPenaltyPoints > result.appliedPenaltyPoints ->
                "오늘 건강점수 -${result.appliedPenaltyPoints}점 (누적 -${result.updatedStatus.totalPenaltyPoints}점)"
            result.appliedPenaltyPoints > 0 ->
                "오늘 건강점수 -${result.appliedPenaltyPoints}점 반영"
            else ->
                "오늘 닫기 감점 상한(-${MAX_DAILY_DISMISS_PENALTY}점) 유지"
        }
    }

    /** Short transparent hint for the notification 4-choice dialog. */
    fun notificationDismissHint(status: DailyDismissStatus): String {
        return when {
            status.nextDismissIsFree ->
                "오늘 무료 닫기 ${status.remainingFreeDismisses}회 남음 · 지금 닫아도 감점 없음"
            status.nextDismissPenaltyPoints > 0 ->
                "무료 닫기 소진 · 닫기/계속하기 시 오늘 건강점수 -${status.nextDismissPenaltyPoints}점"
            else ->
                "무료 닫기 소진 · 오늘 감점 상한(-${MAX_DAILY_DISMISS_PENALTY}점) 도달"
        }
    }
}
