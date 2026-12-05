package com.example.itv.domain.coaching

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DailyDismissPolicyTest {

    private val today = LocalDate.of(2026, 12, 1)

    @Test
    fun `first dismiss of the day is free with zero penalty`() {
        val initial = DailyDismissPolicy.evaluate(today, dismissCount = 0)
        assertTrue(initial.nextDismissIsFree)
        assertEquals(1, initial.remainingFreeDismisses)
        assertEquals(0, initial.nextDismissPenaltyPoints)
        assertEquals(0, initial.totalPenaltyPoints)
        assertTrue(DailyDismissPolicy.hoverCageSubline(initial).contains("무료 닫기 1회 남음"))

        val firstResult = DailyDismissPolicy.applyDismiss(initial)
        assertTrue(firstResult.wasFree)
        assertEquals(0, firstResult.appliedPenaltyPoints)
        assertEquals(1, firstResult.updatedStatus.dismissCount)
        assertEquals(0, firstResult.updatedStatus.remainingFreeDismisses)
        assertEquals(0, firstResult.updatedStatus.penalizedDismissCount)
        assertEquals(0, firstResult.updatedStatus.totalPenaltyPoints)
        assertTrue(DailyDismissPolicy.dropReactionSubline(firstResult).contains("무료 닫기 사용"))
    }

    @Test
    fun `excess dismisses deduct 6 points each up to daily cap of 18`() {
        var status = DailyDismissPolicy.evaluate(today, dismissCount = 1)
        assertFalse(status.nextDismissIsFree)
        assertEquals(6, status.nextDismissPenaltyPoints)
        assertTrue(DailyDismissPolicy.hoverCageSubline(status).contains("-6점"))

        // 2nd dismiss -> -6
        val second = DailyDismissPolicy.applyDismiss(status)
        assertFalse(second.wasFree)
        assertEquals(6, second.appliedPenaltyPoints)
        assertEquals(1, second.updatedStatus.penalizedDismissCount)
        assertEquals(6, second.updatedStatus.totalPenaltyPoints)
        assertTrue(DailyDismissPolicy.dropReactionSubline(second).contains("-6점"))
        status = second.updatedStatus

        // 3rd dismiss -> -6 (cumulative -12)
        val third = DailyDismissPolicy.applyDismiss(status)
        assertEquals(6, third.appliedPenaltyPoints)
        assertEquals(12, third.updatedStatus.totalPenaltyPoints)
        assertTrue(DailyDismissPolicy.dropReactionSubline(third).contains("누적 -12점"))
        status = third.updatedStatus

        // 4th dismiss -> -6 (cumulative -18, reaches cap)
        val fourth = DailyDismissPolicy.applyDismiss(status)
        assertEquals(6, fourth.appliedPenaltyPoints)
        assertEquals(18, fourth.updatedStatus.totalPenaltyPoints)
        status = fourth.updatedStatus

        // 5th dismiss -> capped (0 additional penalty, stays at 18)
        assertTrue(status.isAtPenaltyCap)
        assertEquals(0, status.nextDismissPenaltyPoints)
        assertTrue(DailyDismissPolicy.hoverCageSubline(status).contains("상한"))
        val fifth = DailyDismissPolicy.applyDismiss(status)
        assertEquals(0, fifth.appliedPenaltyPoints)
        assertEquals(18, fifth.updatedStatus.totalPenaltyPoints)
        assertTrue(DailyDismissPolicy.dropReactionSubline(fifth).contains("상한"))
    }

    @Test
    fun `bonus free quota extends free dismisses cleanly for future ad or pro tickets`() {
        val withBonus = DailyDismissPolicy.evaluate(today, dismissCount = 1, bonusFreeQuota = 1)
        assertTrue(withBonus.nextDismissIsFree)
        assertEquals(1, withBonus.remainingFreeDismisses)
        assertEquals(0, withBonus.totalPenaltyPoints)

        val result = DailyDismissPolicy.applyDismiss(withBonus)
        assertTrue(result.wasFree)
        assertEquals(0, result.appliedPenaltyPoints)
        assertEquals(0, result.updatedStatus.totalPenaltyPoints)
        assertFalse(result.updatedStatus.nextDismissIsFree)
    }
}
