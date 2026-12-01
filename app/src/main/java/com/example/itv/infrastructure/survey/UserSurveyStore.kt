package com.example.itv.infrastructure.survey

import android.content.Context
import android.content.SharedPreferences
import com.example.itv.domain.coaching.MailboxNotice
import com.example.itv.domain.coaching.MailboxNoticeCategory
import com.example.itv.domain.survey.SurveyStatus
import com.example.itv.domain.survey.SurveySubmitOutcome
import com.example.itv.domain.survey.SurveyValidator
import com.example.itv.domain.survey.UserSurveySpec
import com.example.itv.domain.survey.UserSurveyState
import com.example.itv.domain.survey.UserSurveySubmission
import com.example.itv.infrastructure.reward.UserRewardStore
import com.example.itv.presentation.usage.DailyStampPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Persistent on-device store for User Experience Surveys (SRS FR-15).
 *
 * - Keeps survey participation status, snooze schedule, notice read state, and submitted answers.
 * - Grants completion bonus reward (+30 EXP / +100P) at most ONCE per survey wave.
 * - Synchronizes submitted/skipped responses to Firestore (`survey_responses`) on a best-effort basis.
 */
object UserSurveyStore {
    internal const val PREF_NAME = "itv_user_survey_v1"

    private const val KEY_SURVEY_ID = "survey_id"
    private const val KEY_STATUS = "status"
    private const val KEY_NOTICE_READ = "notice_read"
    private const val KEY_POPUP_SNOOZED_UNTIL = "popup_snoozed_until_ms"
    private const val KEY_FIRST_SEEN_AT = "first_app_seen_at_ms"
    private const val KEY_OVERALL = "overall_satisfaction"
    private const val KEY_HELPFULNESS = "coaching_helpfulness"
    private const val KEY_FATIGUE = "fatigue_reduction"
    private const val KEY_FEATURE = "preferred_feature"
    private const val KEY_COMMENT = "free_comment"
    private const val KEY_SUBMITTED_AT = "submitted_at_ms"
    private const val KEY_REWARD_GRANTED = "reward_granted"
    private const val KEY_SYNCED_TO_CLOUD = "synced_to_cloud"

    private const val DAY_MS = 24L * 60L * 60L * 1000L

    private val _state = MutableStateFlow(UserSurveyState())
    val state: StateFlow<UserSurveyState> = _state.asStateFlow()

    @Volatile
    private var loaded = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun load(context: Context, nowMs: Long = System.currentTimeMillis()): UserSurveyState {
        val p = prefs(context)
        val storedSurveyId = p.getString(KEY_SURVEY_ID, null)
        var firstSeen = p.getLong(KEY_FIRST_SEEN_AT, 0L)
        if (firstSeen <= 0L) {
            firstSeen = nowMs
            p.edit().putLong(KEY_FIRST_SEEN_AT, firstSeen).apply()
        }

        val current = if (storedSurveyId != UserSurveySpec.ACTIVE_SURVEY_ID) {
            UserSurveyState(
                surveyId = UserSurveySpec.ACTIVE_SURVEY_ID,
                status = SurveyStatus.NOT_STARTED,
                noticeRead = false,
                popupSnoozedUntilMs = 0L,
                firstAppSeenAtMs = firstSeen,
                lastSubmission = null,
            )
        } else {
            val status = p.getString(KEY_STATUS, null)
                ?.let { raw -> runCatching { SurveyStatus.valueOf(raw) }.getOrNull() }
                ?: SurveyStatus.NOT_STARTED
            val submission = if (status != SurveyStatus.NOT_STARTED) {
                UserSurveySubmission(
                    surveyId = UserSurveySpec.ACTIVE_SURVEY_ID,
                    status = status,
                    overallSatisfaction = p.getInt(KEY_OVERALL, -1).takeIf { it in 1..5 },
                    coachingHelpfulness = p.getInt(KEY_HELPFULNESS, -1).takeIf { it in 1..5 },
                    fatigueReduction = p.getInt(KEY_FATIGUE, -1).takeIf { it in 1..5 },
                    preferredFeature = p.getString(KEY_FEATURE, null)?.takeIf { it.isNotBlank() },
                    freeComment = p.getString(KEY_COMMENT, "") ?: "",
                    submittedAtMs = p.getLong(KEY_SUBMITTED_AT, 0L),
                    rewardGranted = p.getBoolean(KEY_REWARD_GRANTED, false),
                    syncedToCloud = p.getBoolean(KEY_SYNCED_TO_CLOUD, false),
                )
            } else {
                null
            }
            UserSurveyState(
                surveyId = UserSurveySpec.ACTIVE_SURVEY_ID,
                status = status,
                noticeRead = p.getBoolean(KEY_NOTICE_READ, false),
                popupSnoozedUntilMs = p.getLong(KEY_POPUP_SNOOZED_UNTIL, 0L),
                firstAppSeenAtMs = firstSeen,
                lastSubmission = submission,
            )
        }

        loaded = true
        _state.value = current
        return current
    }

    /**
     * Gentle popup eligibility rule:
     * - Never interrupts users who already submitted or explicitly skipped.
     * - Respects 7-day snooze when the user taps "나중에 우편함에서 할게요".
     * - Waits until the user has minimal real usage (>= 1 completed mission OR >= 1 calendar stamp OR >= 24h since install),
     *   while the survey card remains immediately available inside Mailbox `[공지]` from Day 1.
     */
    fun shouldShowInvitationPopup(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val current = if (loaded) _state.value else load(context, nowMs)
        if (current.status != SurveyStatus.NOT_STARTED) return false
        if (nowMs < current.popupSnoozedUntilMs) return false

        val reward = UserRewardStore.getReward(context)
        val hasCompletedMission = reward.totalCompletedMissions >= 1
        val hasStampedDay = DailyStampPrefs.getStampedDates(context).isNotEmpty()
        val elapsedAtLeastOneDay = current.firstAppSeenAtMs > 0L && (nowMs - current.firstAppSeenAtMs) >= DAY_MS

        return hasCompletedMission || hasStampedDay || elapsedAtLeastOneDay
    }

    fun markNoticeRead(context: Context) {
        val current = if (loaded) _state.value else load(context)
        if (current.noticeRead) return
        prefs(context).edit()
            .putString(KEY_SURVEY_ID, UserSurveySpec.ACTIVE_SURVEY_ID)
            .putBoolean(KEY_NOTICE_READ, true)
            .apply()
        _state.value = current.copy(noticeRead = true)
    }

    fun snoozePopup(
        context: Context,
        days: Long = UserSurveySpec.POPUP_SNOOZE_DAYS,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val current = if (loaded) _state.value else load(context, nowMs)
        val until = nowMs + days.coerceAtLeast(1L) * DAY_MS
        prefs(context).edit()
            .putString(KEY_SURVEY_ID, UserSurveySpec.ACTIVE_SURVEY_ID)
            .putLong(KEY_POPUP_SNOOZED_UNTIL, until)
            .apply()
        _state.value = current.copy(popupSnoozedUntilMs = until)
    }

    suspend fun skipSurvey(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
    ): UserSurveySubmission = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val current = if (loaded) _state.value else load(appCtx, nowMs)
        if (current.status == SurveyStatus.SUBMITTED && current.lastSubmission != null) {
            return@withContext current.lastSubmission
        }

        val skipped = UserSurveySubmission(
            surveyId = UserSurveySpec.ACTIVE_SURVEY_ID,
            status = SurveyStatus.SKIPPED,
            submittedAtMs = nowMs,
            rewardGranted = current.isRewardGranted,
            syncedToCloud = false,
        )
        persistSubmission(appCtx, skipped, noticeRead = true)

        val synced = SurveyFirestoreRepository.uploadSubmission(appCtx, skipped)
        val finalSubmission = skipped.copy(syncedToCloud = synced)
        if (synced) {
            persistSubmission(appCtx, finalSubmission, noticeRead = true)
        }
        finalSubmission
    }

    suspend fun submitSurvey(
        context: Context,
        overallSatisfaction: Int,
        coachingHelpfulness: Int,
        fatigueReduction: Int,
        preferredFeature: String?,
        freeComment: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Result<SurveySubmitOutcome> = withContext(Dispatchers.IO) {
        val validationError = SurveyValidator.validateRatings(
            overallSatisfaction = overallSatisfaction,
            coachingHelpfulness = coachingHelpfulness,
            fatigueReduction = fatigueReduction,
        )
        if (validationError != null) {
            return@withContext Result.failure(IllegalArgumentException(validationError))
        }

        val appCtx = context.applicationContext
        val current = if (loaded) _state.value else load(appCtx, nowMs)
        val alreadyRewarded = current.isRewardGranted
        val safeComment = SurveyValidator.sanitizeComment(freeComment)

        var expGained = 0L
        var pointsGained = 0L
        val grantNow = !alreadyRewarded
        if (grantNow) {
            val grant = UserRewardStore.grantBonusReward(
                context = appCtx,
                expGain = UserSurveySpec.REWARD_EXP,
                pointGain = UserSurveySpec.REWARD_POINTS,
            )
            expGained = grant.expGained
            pointsGained = grant.pointsGained
        }

        val submission = UserSurveySubmission(
            surveyId = UserSurveySpec.ACTIVE_SURVEY_ID,
            status = SurveyStatus.SUBMITTED,
            overallSatisfaction = overallSatisfaction,
            coachingHelpfulness = coachingHelpfulness,
            fatigueReduction = fatigueReduction,
            preferredFeature = preferredFeature?.takeIf { it.isNotBlank() },
            freeComment = safeComment,
            submittedAtMs = nowMs,
            rewardGranted = true,
            syncedToCloud = false,
        )
        persistSubmission(appCtx, submission, noticeRead = true)

        val synced = SurveyFirestoreRepository.uploadSubmission(appCtx, submission)
        val finalSubmission = submission.copy(syncedToCloud = synced)
        if (synced) {
            persistSubmission(appCtx, finalSubmission, noticeRead = true)
        }

        Result.success(
            SurveySubmitOutcome(
                submission = finalSubmission,
                rewardJustGranted = grantNow,
                expGained = expGained,
                pointsGained = pointsGained,
                syncedToCloud = synced,
            )
        )
    }

    /**
     * Builds the live Mailbox `[공지]` notice item for the active UX survey.
     */
    internal fun buildMailboxSurveyNotice(
        surveyState: UserSurveyState,
        today: LocalDate = LocalDate.now(),
    ): MailboxNotice {
        return if (surveyState.isSubmitted) {
            MailboxNotice(
                id = UserSurveySpec.NOTICE_ID,
                category = MailboxNoticeCategory.SURVEY,
                title = "사용자 경험 설문조사 참여 완료 (+${UserSurveySpec.REWARD_POINTS}P 지급됨)",
                body = "소중한 의견을 보내주셔서 감사해요!\n" +
                    "응답해 주신 내용은 더 편안하고 똑똑한 ITV 코칭을 만드는 데 반영됩니다.",
                publishedDate = today,
                isPinned = false,
                isRead = true,
                actionLabel = "내 응답 확인하기",
                actionKey = "OPEN_SURVEY",
            )
        } else {
            MailboxNotice(
                id = UserSurveySpec.NOTICE_ID,
                category = MailboxNoticeCategory.SURVEY,
                title = "1분 사용자 경험 설문조사 참여하고 +${UserSurveySpec.REWARD_POINTS}P 받기",
                body = "ITV의 코칭과 휴식 미션이 실제 스마트폰 사용 습관에 얼마나 도움이 되고 있는지 들려주세요.\n\n" +
                    "3개의 간단한 별점과 한 줄 의견만 남겨주시면 감사 보상(+${UserSurveySpec.REWARD_EXP} EXP · +${UserSurveySpec.REWARD_POINTS}P)을 바로 드려요!",
                publishedDate = today,
                isPinned = true,
                isRead = surveyState.noticeRead,
                actionLabel = "설문 참여하기 (+${UserSurveySpec.REWARD_POINTS}P)",
                actionKey = "OPEN_SURVEY",
            )
        }
    }

    private fun persistSubmission(
        context: Context,
        submission: UserSurveySubmission,
        noticeRead: Boolean,
    ) {
        val current = _state.value
        val edit = prefs(context).edit()
            .putString(KEY_SURVEY_ID, submission.surveyId)
            .putString(KEY_STATUS, submission.status.name)
            .putBoolean(KEY_NOTICE_READ, noticeRead)
            .putLong(KEY_SUBMITTED_AT, submission.submittedAtMs)
            .putBoolean(KEY_REWARD_GRANTED, submission.rewardGranted)
            .putBoolean(KEY_SYNCED_TO_CLOUD, submission.syncedToCloud)
            .putString(KEY_COMMENT, submission.freeComment)
        if (submission.overallSatisfaction != null) edit.putInt(KEY_OVERALL, submission.overallSatisfaction) else edit.remove(KEY_OVERALL)
        if (submission.coachingHelpfulness != null) edit.putInt(KEY_HELPFULNESS, submission.coachingHelpfulness) else edit.remove(KEY_HELPFULNESS)
        if (submission.fatigueReduction != null) edit.putInt(KEY_FATIGUE, submission.fatigueReduction) else edit.remove(KEY_FATIGUE)
        if (submission.preferredFeature != null) edit.putString(KEY_FEATURE, submission.preferredFeature) else edit.remove(KEY_FEATURE)
        edit.apply()

        _state.value = current.copy(
            surveyId = submission.surveyId,
            status = submission.status,
            noticeRead = noticeRead,
            lastSubmission = submission,
        )
    }

    fun reset(context: Context) {
        prefs(context).edit().clear().apply()
        loaded = false
        _state.value = UserSurveyState()
    }
}
