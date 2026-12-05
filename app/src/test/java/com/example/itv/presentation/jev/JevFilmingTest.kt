package com.example.itv.presentation.jev

import com.example.itv.domain.coaching.CharacterIntensity
import com.example.itv.domain.coaching.CoachingTone
import com.example.itv.domain.jev.JevCandidatePolicy
import com.example.itv.domain.jev.JevSettings
import com.example.itv.infrastructure.jev.captureForRelay
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLStreamHandler
import java.time.Instant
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
            writing, calling, CoachingTone.SOFT)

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
        val session = FilmingSession()
        session.shown(CharacterIntensity.GENTLE)
        assertNull(session.intensity(take, cutoff - .00001))
        assertEquals(CharacterIntensity.NORMAL, session.intensity(take, cutoff))
        assertEquals(CharacterIntensity.NORMAL, session.intensity(take, 1.0))
    }
    @Test fun gentleIsShownOnceAndOnlyRealResistanceEscalatesFollowingOffers() {
        val take = run(FilmTarget.SHORTS)
        val session = FilmingSession()
        assertEquals(CharacterIntensity.GENTLE, session.intensity(take, 0.0))
        session.shown(CharacterIntensity.GENTLE)
        assertNull(session.intensity(take, 0.0))
        assertEquals(CharacterIntensity.NORMAL, session.intensity(take, 1.0))
        session.escalation.recordResistance()
        assertEquals(CharacterIntensity.NORMAL, session.intensity(take, 1.0))
        session.escalation.recordResistance()
        assertNull(session.intensity(take, 0.0))
        assertEquals(CharacterIntensity.STRONG, session.intensity(take, 1.0))
        session.reset()
        assertEquals(CharacterIntensity.GENTLE, session.intensity(take, 0.0))
        session.shown(CharacterIntensity.GENTLE)
        assertEquals(CharacterIntensity.NORMAL, session.intensity(take, 1.0))
    }
    @Test fun brightDaytimeScenarioStartsWithNormalWhenApproved() {
        val scene = InterventionContextTestBuilder.build(CategoryMinutesInput(youtubeShorts = 20),
            lux = 250f, screenBrightness = 145, baseBedtimeHour = 23, baseBedtimeMinute = 30,
            bedtimeOffsetMinutes = -600)
        val input = scene.filmingInput(FilmTarget.SHORTS, "youtube", JevSettings(actualIntervention = true),
            false, false, CoachingTone.SOFT)
        val session = FilmingSession()
        assertNull(input.gentle)
        assertNull(session.intensity(input, 0.0))
        assertEquals(CharacterIntensity.NORMAL, session.intensity(input, 1.0))
    }
    @Test fun filmingPresetsCarryTheInputsForAllFifteenScenes() {
        val groups = FilmSceneCatalog.groups.map { it.second }
        assertEquals(listOf(5, 5, 5), groups.map { it.size })
        val scenes = groups.flatten()
        assertEquals(15, scenes.map { it.title }.distinct().size)
        assertTrue(scenes.all { it.description.isNotBlank() && it.values.minutes.totalRawMinutes > 0 })
        // The same usage patterns can escalate only through actual responses during filming.
        assertEquals(groups[1].map { it.values }, groups[2].map { it.values })
        for (scene in groups[0]) {
            val v = scene.values
            val context = InterventionContextTestBuilder.build(v.minutes, lux = v.lux.toFloat(),
                screenBrightness = v.brightness, baseBedtimeHour = 23, baseBedtimeMinute = 30,
                bedtimeOffsetMinutes = v.bedtimeOffset)
            val target = if (v.minutes.instaReels > 0) FilmTarget.REELS else FilmTarget.SHORTS
            val input = context.filmingInput(target, target.pkg, JevSettings(actualIntervention = true),
                false, false, CoachingTone.SOFT)
            assertEquals(scene.title, CharacterIntensity.GENTLE, FilmingSession().intensity(input, 0.0))
        }
    }

    // Use the same HttpURLConnection Date parsing as the Android client without a live relay.
    private fun healthEndpoint(dateHeader: String?): URL = URL(null, "https://relay.test/health",
        object : URLStreamHandler() {
            override fun openConnection(url: URL) = object : HttpURLConnection(url) {
                override fun getResponseCode() = 200
                override fun getHeaderField(name: String?) = if (name.equals("date", true)) dateHeader else null
                override fun connect() {}
                override fun disconnect() {}
                override fun usingProxy() = false
            }
        })

    @Test fun longOpenAndClockSkewedScenesUseTheRelayDateOnEachRequest() {
        val relayNow = Instant.parse("2026-12-05T12:00:00Z").toEpochMilli()
        val first = healthEndpoint("Sat, 05 Dec 2026 12:00:00 GMT")
        val next = healthEndpoint("Sat, 05 Dec 2026 12:15:00 GMT")
        for (target in FilmTarget.entries) {
            for (offset in listOf(-3_600_000L, 3_600_000L)) {
                val scene = run(target).context.copy(observedAt = relayNow + offset)
                assertEquals(scene.copy(observedAt = relayNow), scene.captureForRelay(first))
                assertEquals(scene.copy(observedAt = relayNow + 900_000), scene.captureForRelay(next))
            }
        }
    }

    @Test fun missingRelayDateStopsTheRequestBeforeSendingAStaleObservation() {
        for (header in listOf(null, "not a date")) {
            assertThrows(IOException::class.java) { built.jevContext.captureForRelay(healthEndpoint(header)) }
        }
    }

    @Test fun protectedSituationsStillHaveARequestContextAndHoldEvenAtOneHundredPercent() {
        val writing = run(FilmTarget.REELS, writing = true)
        val calling = run(FilmTarget.SHORTS, calling = true)
        assertEquals("WRITING_COMMENT", writing.context.activityPhase)
        assertEquals("IN_CALL", calling.context.activityPhase)
        assertEquals("댓글 작성 중", writing.holdReason())
        assertEquals("통화 중", calling.holdReason())
        assertNull(FilmingSession().intensity(writing, 1.0))
        assertNull(FilmingSession().intensity(calling, 1.0))
        val observe = writing.copy(writing = false, settings = writing.settings.copy(actualIntervention = false))
        assertEquals("관찰만 선택", observe.holdReason())
    }
}
