package com.example.itv.infrastructure.coaching

import com.example.itv.domain.coaching.CharacterIntensity
import com.example.itv.domain.coaching.CoachingTone
import com.example.itv.domain.coaching.RestRecommendation
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachingNotificationOfferBusTest {

    @Test
    fun `open choice sheet request is consumed only once across activity recreations`() {
        CoachingNotificationOfferBus.requestOpenChoiceSheet()
        val nonce = CoachingNotificationOfferBus.openChoiceSheetNonce.value

        assertTrue(CoachingNotificationOfferBus.consumeOpenChoiceSheetRequest(nonce))
        assertFalse(
            "Recreating Activity must not replay an already-consumed open request",
            CoachingNotificationOfferBus.consumeOpenChoiceSheetRequest(nonce)
        )
    }

    @Test
    fun `clearing pending offer marks outstanding open request as consumed`() {
        val offer = PendingNotificationOffer(
            offerId = "offer-test-1",
            title = "잠깐 쉬어갈까요?",
            message = "눈이 피로할 수 있어요.",
            reasons = listOf("연속 사용"),
            recommendation = RestRecommendation(
                title = "30초 휴식",
                action = "잠시 눈을 감고 쉬어주세요.",
                isFacedownRequired = false
            ),
            tone = CoachingTone.SOFT,
            intensity = CharacterIntensity.NORMAL
        )
        CoachingNotificationOfferBus.publish(offer)
        CoachingNotificationOfferBus.requestOpenChoiceSheet()
        val nonce = CoachingNotificationOfferBus.openChoiceSheetNonce.value

        CoachingNotificationOfferBus.clear(offer.offerId)

        assertFalse(
            "Cleared offer must not re-trigger an expired choice dialog on later Activity launch",
            CoachingNotificationOfferBus.consumeOpenChoiceSheetRequest(nonce)
        )
    }

    @Test
    fun `mailbox navigation request is consumed only once per nonce`() {
        MailboxNavigationBus.requestOpenMailbox()
        val nonce = MailboxNavigationBus.openMailboxNonce.value

        assertTrue(MailboxNavigationBus.consumeOpenMailboxRequest(nonce))
        assertFalse(MailboxNavigationBus.consumeOpenMailboxRequest(nonce))
    }

    @Test
    fun `bedtime care notification offer retains 3-choice context metadata until cleared`() {
        val offer = PendingNotificationOffer(
            offerId = "bedtime-offer-1",
            title = "🌙 취침할 시간이에요",
            message = "취침 케어를 선택해 보세요.",
            reasons = listOf("야간 취침 케어 권장"),
            recommendation = RestRecommendation(
                title = "잠시 눈 감기",
                action = "화면을 끄고 눈을 감아요.",
                isFacedownRequired = false
            ),
            tone = CoachingTone.SOFT,
            intensity = CharacterIntensity.NORMAL,
            isBedtimeCare = true,
            bedtimePassedMinutes = 20,
            continuousMinutes = 35.0,
            jevProbabilityDiff = 0.12
        )
        CoachingNotificationOfferBus.publish(offer)
        val published = CoachingNotificationOfferBus.pendingOffer.value

        assertTrue(published?.isBedtimeCare == true)
        org.junit.Assert.assertEquals(20, published?.bedtimePassedMinutes)
        org.junit.Assert.assertEquals(35.0, published?.continuousMinutes)
        org.junit.Assert.assertEquals(0.12, published?.jevProbabilityDiff)

        CoachingNotificationOfferBus.clear(offer.offerId)
        org.junit.Assert.assertNull(CoachingNotificationOfferBus.pendingOffer.value)
    }
}
