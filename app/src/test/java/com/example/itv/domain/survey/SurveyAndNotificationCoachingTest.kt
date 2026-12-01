package com.example.itv.domain.survey

import com.example.itv.application.coaching.CoachingAccessService
import com.example.itv.domain.coaching.CoachingAccessSource
import com.example.itv.domain.coaching.CoachingAvailability
import com.example.itv.domain.coaching.MailboxNoticeCategory
import com.example.itv.infrastructure.storage.LocalDataWiper
import com.example.itv.infrastructure.survey.UserSurveyStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SurveyAndNotificationCoachingTest {

    @Test
    fun surveyValidatorRequiresAllThreeRatingsInRange() {
        assertNotNull(SurveyValidator.validateRatings(null, 4, 4))
        assertNotNull(SurveyValidator.validateRatings(0, 4, 4))
        assertNotNull(SurveyValidator.validateRatings(5, 6, 4))
        assertNotNull(SurveyValidator.validateRatings(5, 4, null))
        assertNull(SurveyValidator.validateRatings(1, 3, 5))
    }

    @Test
    fun surveyValidatorSanitizesAndCapsCommentLength() {
        val longText = "  " + "가".repeat(600) + "  "
        val sanitized = SurveyValidator.sanitizeComment(longText)
        assertEquals(UserSurveySpec.MAX_COMMENT_LENGTH, sanitized.length)
        assertFalse(sanitized.startsWith(" "))
    }

    @Test
    fun mailboxSurveyNoticeReflectsPendingAndSubmittedStates() {
        val today = LocalDate.of(2026, 11, 28)

        val pendingState = UserSurveyState(
            status = SurveyStatus.NOT_STARTED,
            noticeRead = false,
        )
        val pendingNotice = UserSurveyStore.buildMailboxSurveyNotice(pendingState, today)
        assertEquals(MailboxNoticeCategory.SURVEY, pendingNotice.category)
        assertEquals("OPEN_SURVEY", pendingNotice.actionKey)
        assertTrue(pendingNotice.isPinned)
        assertFalse(pendingNotice.isRead)
        assertTrue(pendingState.hasUnreadNotice)

        val submittedState = UserSurveyState(
            status = SurveyStatus.SUBMITTED,
            noticeRead = true,
            lastSubmission = UserSurveySubmission(
                status = SurveyStatus.SUBMITTED,
                overallSatisfaction = 5,
                coachingHelpfulness = 5,
                fatigueReduction = 4,
                rewardGranted = true,
            ),
        )
        val submittedNotice = UserSurveyStore.buildMailboxSurveyNotice(submittedState, today)
        assertFalse(submittedNotice.isPinned)
        assertTrue(submittedNotice.isRead)
        assertFalse(submittedState.hasUnreadNotice)
        assertEquals("내 응답 확인하기", submittedNotice.actionLabel)
    }

    @Test
    fun coachingAvailabilityAllowsNotificationOnlyWithoutOverlayPermission() {
        val availability = CoachingAvailability(
            consent = true,
            overlay = false,
            notifications = true,
        )
        assertFalse(availability.ready)
        assertTrue(availability.notificationReady)

        val accessService = CoachingAccessService(
            object : CoachingAccessSource {
                override fun consent(): Boolean = true
                override fun overlay(): Boolean = false
                override fun notifications(): Boolean = true
            }
        )
        assertFalse(accessService.ready())
        assertTrue(accessService.readyForNotificationOnly())
    }

    @Test
    fun localDataWiperClearsUserSurveyPrefsOnSignOutAndDeletion() {
        assertTrue(UserSurveyStore.PREF_NAME in LocalDataWiper.SIGN_OUT_PREF_NAMES_TO_CLEAR)
        assertTrue(UserSurveyStore.PREF_NAME in LocalDataWiper.SHARED_PREF_NAMES_TO_CLEAR)
    }
}
