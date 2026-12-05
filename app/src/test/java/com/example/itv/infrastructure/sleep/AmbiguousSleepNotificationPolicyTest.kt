package com.example.itv.infrastructure.sleep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbiguousSleepNotificationPolicyTest {

    private fun baseContext() = AmbiguousSleepNotificationContext(
        isScreenInteractive = true,
        isDeviceLocked = false,
        localHour = 10,
        isInOwnApp = false,
        isCoachingOverlayOrMissionActive = false,
        isWritingActive = false,
        isProtectedContext = false,
        isInterruptibleNow = true
    )

    @Test
    fun allowsNotificationDuringDaytimeWhenInterruptible() {
        assertTrue(AmbiguousSleepNotificationPolicy.canNotifyNow(baseContext()))
        assertTrue(
            AmbiguousSleepNotificationPolicy.canNotifyNow(
                baseContext().copy(localHour = AmbiguousSleepNotificationPolicy.EARLIEST_HOUR)
            )
        )
        assertTrue(
            AmbiguousSleepNotificationPolicy.canNotifyNow(
                baseContext().copy(localHour = AmbiguousSleepNotificationPolicy.LATEST_HOUR)
            )
        )
    }

    @Test
    fun blocksNotificationDuringQuietHours() {
        assertFalse(AmbiguousSleepNotificationPolicy.canNotifyNow(baseContext().copy(localHour = 7)))
        assertFalse(AmbiguousSleepNotificationPolicy.canNotifyNow(baseContext().copy(localHour = 23)))
        assertFalse(AmbiguousSleepNotificationPolicy.canNotifyNow(baseContext().copy(localHour = 2)))
    }

    @Test
    fun blocksNotificationWhenLockedOrScreenOff() {
        assertFalse(AmbiguousSleepNotificationPolicy.canNotifyNow(baseContext().copy(isScreenInteractive = false)))
        assertFalse(AmbiguousSleepNotificationPolicy.canNotifyNow(baseContext().copy(isDeviceLocked = true)))
    }

    @Test
    fun blocksNotificationWhenInOwnAppProtectedWritingOrOverlayActive() {
        assertFalse(AmbiguousSleepNotificationPolicy.canNotifyNow(baseContext().copy(isInOwnApp = true)))
        assertFalse(AmbiguousSleepNotificationPolicy.canNotifyNow(baseContext().copy(isCoachingOverlayOrMissionActive = true)))
        assertFalse(AmbiguousSleepNotificationPolicy.canNotifyNow(baseContext().copy(isWritingActive = true)))
        assertFalse(AmbiguousSleepNotificationPolicy.canNotifyNow(baseContext().copy(isProtectedContext = true)))
        assertFalse(AmbiguousSleepNotificationPolicy.canNotifyNow(baseContext().copy(isInterruptibleNow = false)))
    }

    @Test
    fun navigationBusEmitsAndConsumesOncePerNonce() {
        val before = SleepSelectionNavigationBus.request.value.nonce
        SleepSelectionNavigationBus.requestOpenSleepSelection("2026-12-03")
        val after = SleepSelectionNavigationBus.request.value
        assertEquals(before + 1, after.nonce)
        assertEquals("2026-12-03", after.wakeDateIso)
        assertTrue(SleepSelectionNavigationBus.consumeRequest(after.nonce))
        assertFalse(SleepSelectionNavigationBus.consumeRequest(after.nonce))
        assertFalse(SleepSelectionNavigationBus.consumeRequest(0))
    }
}
