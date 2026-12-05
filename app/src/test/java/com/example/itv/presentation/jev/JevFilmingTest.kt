package com.example.itv.presentation.jev

import com.example.itv.domain.coaching.CharacterIntensity
import com.example.itv.domain.coaching.CoachingTone
import com.example.itv.domain.jev.JevCandidatePolicy
import com.example.itv.domain.jev.JevSettings
import org.junit.Assert.*
import org.junit.Test

class JevFilmingTest {
    private val built = InterventionContextTestBuilder.build(
        CategoryMinutesInput(youtubeShorts = 8, instaReels = 14), lux = 3f, screenBrightness = 80,
        baseBedtimeHour = 23, baseBedtimeMinute = 30, bedtimeOffsetMinutes = 35,
        effectiveSpm1m = 15.0, shortformSwipeCount = 36, returns10m = 4
    )
    private fun run(target: FilmTarget, writing: Boolean = false, calling: Boolean = false) =
        built.filmingInput(target, "com.android.chrome", JevSettings(actualIntervention = true),
            writing, calling, CharacterIntensity.NORMAL, CoachingTone.SOFT)

    @Test fun buttonsFreezeTheSelectedPackageAndAllEnteredMetrics() {
        val a = run(FilmTarget.SHORTS).context
        val b = run(FilmTarget.REELS).context
        assertEquals(JevSettings.YOUTUBE, a.packageName)
        assertEquals("SHORTS", a.youtubeWatchMode)
        assertEquals(JevSettings.INSTAGRAM, b.packageName)
        assertNull(b.youtubeWatchMode)
        for (c in listOf(a, b)) {
            assertEquals(22 * 60000L, c.continuousMs)
            assertEquals(35, c.bedtimePassedMinutes)
            assertEquals(4, c.returns10m)
            assertEquals(36, c.shortformSwipeCount)
            assertEquals(15.0, c.effectiveSpm1m!!, 0.0)
            assertEquals(3f, c.ambientLux)
        }
        assertNotEquals(a.sessionId, b.sessionId)
    }
    @Test fun actualServerProbabilityIsComparedToTheAdjustedThresholdInclusively() {
        val take = run(FilmTarget.SHORTS)
        val cutoff = JevCandidatePolicy.effectiveThreshold(take.settings, take.context)
        assertNotEquals(take.settings.probabilityThreshold, cutoff, 0.0001)
        assertNotNull(take.holdReason(cutoff - .00001))
        assertNull(take.holdReason(cutoff))
        assertNull(take.holdReason(1.0))
    }
    @Test fun bothButtonsTimestampAtCaptureEvenWhenTheSceneWasPreparedEarlier() {
        val oldScene = built.copy(jevContext = built.jevContext.copy(observedAt = 1L),
            simulatedLocalTime = java.time.LocalTime.now().plusHours(8))
        for (target in FilmTarget.entries) {
            val start = System.currentTimeMillis()
            val request = oldScene.filmingInput(target, target.pkg, JevSettings(), false, false,
                CharacterIntensity.NORMAL, CoachingTone.SOFT).context
            assertTrue(request.observedAt in start..System.currentTimeMillis())
            assertEquals(oldScene.jevContext.bedtimeDistanceMinutes, request.bedtimeDistanceMinutes)
            assertEquals(35, request.bedtimePassedMinutes)
        }
    }
    @Test fun protectedSituationsStillHaveARequestContextAndHoldEvenAtOneHundredPercent() {
        val writing = run(FilmTarget.REELS, writing = true)
        val calling = run(FilmTarget.SHORTS, calling = true)
        assertEquals("WRITING_COMMENT", writing.context.activityPhase)
        assertEquals("IN_CALL", calling.context.activityPhase)
        assertEquals("댓글 작성 중", writing.holdReason(1.0))
        assertEquals("통화 중", calling.holdReason(1.0))
        val observe = writing.copy(writing = false, settings = writing.settings.copy(actualIntervention = false))
        assertEquals("관찰만 선택", observe.holdReason(1.0))
    }
}
