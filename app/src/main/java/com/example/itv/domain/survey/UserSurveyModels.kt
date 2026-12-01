package com.example.itv.domain.survey

/**
 * Domain models for the in-app User Experience Survey (SRS FR-15 / FD-015 / UI-07).
 *
 * Delivered cleanly via:
 * 1) Mailbox `[공지]` tab notice card (always accessible, zero extra bottom/settings tabs), and
 * 2) A gentle conditional invitation popup on Home with Snooze ("나중에 우편함에서") and Skip ("건너뛰기").
 */
object UserSurveySpec {
    const val ACTIVE_SURVEY_ID = "itv_ux_survey_v1"
    const val NOTICE_ID = "notice-ux-survey-v1"
    const val REWARD_EXP = 30L
    const val REWARD_POINTS = 100L
    const val MAX_COMMENT_LENGTH = 500
    const val POPUP_SNOOZE_DAYS = 7L

    val HELPFUL_FEATURES: List<String> = listOf(
        "캐릭터 코칭",
        "알림만 받기",
        "휴식 미션",
        "수면·캘린더 리포트",
        "주간 코치 편지",
        "취침 케어",
    )
}

enum class SurveyStatus(val label: String) {
    NOT_STARTED("미참여"),
    SKIPPED("건너뜀"),
    SUBMITTED("참여 완료"),
}

data class UserSurveySubmission(
    val surveyId: String = UserSurveySpec.ACTIVE_SURVEY_ID,
    val status: SurveyStatus = SurveyStatus.NOT_STARTED,
    val overallSatisfaction: Int? = null,
    val coachingHelpfulness: Int? = null,
    val fatigueReduction: Int? = null,
    val preferredFeature: String? = null,
    val freeComment: String = "",
    val submittedAtMs: Long = 0L,
    val rewardGranted: Boolean = false,
    val syncedToCloud: Boolean = false,
)

data class UserSurveyState(
    val surveyId: String = UserSurveySpec.ACTIVE_SURVEY_ID,
    val status: SurveyStatus = SurveyStatus.NOT_STARTED,
    val noticeRead: Boolean = false,
    val popupSnoozedUntilMs: Long = 0L,
    val firstAppSeenAtMs: Long = 0L,
    val lastSubmission: UserSurveySubmission? = null,
) {
    val isSubmitted: Boolean get() = status == SurveyStatus.SUBMITTED
    val isRewardGranted: Boolean get() = lastSubmission?.rewardGranted == true
    val hasUnreadNotice: Boolean get() = !noticeRead && status != SurveyStatus.SUBMITTED
}

data class SurveySubmitOutcome(
    val submission: UserSurveySubmission,
    val rewardJustGranted: Boolean,
    val expGained: Long,
    val pointsGained: Long,
    val syncedToCloud: Boolean,
)

internal object SurveyValidator {
    fun validateRatings(
        overallSatisfaction: Int?,
        coachingHelpfulness: Int?,
        fatigueReduction: Int?,
    ): String? {
        if (overallSatisfaction == null || overallSatisfaction !in 1..5) {
            return "전반적인 앱 만족도를 선택해 주세요."
        }
        if (coachingHelpfulness == null || coachingHelpfulness !in 1..5) {
            return "코칭·휴식 미션 도움 정도를 선택해 주세요."
        }
        if (fatigueReduction == null || fatigueReduction !in 1..5) {
            return "시청 피로·과몰입 완화 체감 정도를 선택해 주세요."
        }
        return null
    }

    fun sanitizeComment(raw: String): String =
        raw.trim().take(UserSurveySpec.MAX_COMMENT_LENGTH)
}
