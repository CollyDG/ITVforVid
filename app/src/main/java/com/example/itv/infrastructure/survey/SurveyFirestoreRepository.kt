package com.example.itv.infrastructure.survey

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.example.itv.domain.survey.SurveyStatus
import com.example.itv.domain.survey.UserSurveySubmission
import com.example.itv.infrastructure.support.SupportFirestoreRepository
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class AdminSurveyResponseItem(
    val id: String,
    val uid: String,
    val authorProvider: String,
    val surveyId: String,
    val status: SurveyStatus,
    val overallSatisfaction: Int?,
    val coachingHelpfulness: Int?,
    val fatigueReduction: Int?,
    val preferredFeature: String?,
    val freeComment: String,
    val submittedAtMs: Long,
    val appVersion: String,
)

/**
 * Cloud Firestore gateway for User Experience Survey responses (`survey_responses/{responseId}`).
 *
 * Document ID is deterministic per `(surveyId, uid)` so repeated updates remain idempotent
 * and strictly validated by `firestore.rules`.
 */
object SurveyFirestoreRepository {
    private const val TAG = "ITV_SURVEY_CLOUD"
    private const val COLLECTION_SURVEY_RESPONSES = "survey_responses"
    private const val REQUEST_TIMEOUT_MS = 8_000L

    private fun firestore(): FirebaseFirestore = Firebase.firestore

    suspend fun uploadSubmission(
        context: Context,
        submission: UserSurveySubmission,
    ): Boolean = withContext(Dispatchers.IO) {
        if (submission.status == SurveyStatus.NOT_STARTED) return@withContext false

        val author = SupportFirestoreRepository.resolveOrCreateAuthorIdentity(
            context = context.applicationContext,
            allowAnonymousSignIn = true,
        ) ?: return@withContext false

        val safeUidSuffix = author.uid.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(40)
        val docId = "${submission.surveyId}_$safeUidSuffix".take(80)
        val appVersion = resolveAppVersion(context.applicationContext)

        val payload = hashMapOf<String, Any?>(
            "uid" to author.uid,
            "authorProvider" to author.provider,
            "surveyId" to submission.surveyId,
            "status" to submission.status.name,
            "overallSatisfaction" to submission.overallSatisfaction,
            "coachingHelpfulness" to submission.coachingHelpfulness,
            "fatigueReduction" to submission.fatigueReduction,
            "preferredFeature" to submission.preferredFeature?.take(40),
            "freeComment" to submission.freeComment.take(500),
            "submittedAt" to submission.submittedAtMs,
            "appVersion" to appVersion,
        )

        val outcome = withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
            runCatching {
                firestore()
                    .collection(COLLECTION_SURVEY_RESPONSES)
                    .document(docId)
                    .set(payload)
                    .awaitTask()
                true
            }.onFailure { err ->
                Log.w(TAG, "Survey Firestore upload failed: ${err.message}")
            }.getOrDefault(false)
        }
        outcome == true
    }

    /**
     * Fetches all user experience survey responses for verified support admins.
     * Sorted client-side by `submittedAtMs` descending so no custom Firestore index is needed.
     */
    suspend fun fetchAllResponsesForAdmin(): Result<List<AdminSurveyResponseItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val snap = withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
                firestore()
                    .collection(COLLECTION_SURVEY_RESPONSES)
                    .limit(300)
                    .get()
                    .awaitTask()
            } ?: throw IllegalStateException("설문 응답 조회 시간이 초과되었습니다.")

            snap.documents
                .mapNotNull(::documentToAdminItem)
                .sortedByDescending { it.submittedAtMs }
        }
    }

    private fun documentToAdminItem(doc: DocumentSnapshot): AdminSurveyResponseItem? {
        val statusRaw = doc.getString("status") ?: return null
        val status = runCatching { SurveyStatus.valueOf(statusRaw) }.getOrNull() ?: return null
        return AdminSurveyResponseItem(
            id = doc.id,
            uid = doc.getString("uid") ?: "",
            authorProvider = doc.getString("authorProvider") ?: "GUEST",
            surveyId = doc.getString("surveyId") ?: "",
            status = status,
            overallSatisfaction = doc.getLong("overallSatisfaction")?.toInt()?.takeIf { it in 1..5 },
            coachingHelpfulness = doc.getLong("coachingHelpfulness")?.toInt()?.takeIf { it in 1..5 },
            fatigueReduction = doc.getLong("fatigueReduction")?.toInt()?.takeIf { it in 1..5 },
            preferredFeature = doc.getString("preferredFeature")?.takeIf { it.isNotBlank() },
            freeComment = doc.getString("freeComment") ?: "",
            submittedAtMs = doc.getLong("submittedAt") ?: 0L,
            appVersion = doc.getString("appVersion") ?: "-",
        )
    }

    private fun resolveAppVersion(context: Context): String = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0)
        }
        (info.versionName ?: "1.0").take(32)
    }.getOrDefault("1.0")

    private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { exception ->
            if (cont.isActive) cont.resumeWithException(exception)
        }
        addOnCanceledListener {
            cont.cancel()
        }
    }
}
