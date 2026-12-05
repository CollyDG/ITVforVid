package com.example.itv.presentation.jev

import com.example.itv.domain.coaching.CharacterIntensity
import com.example.itv.domain.coaching.CoachingTone
import com.example.itv.domain.coaching.PreInterventionKind
import com.example.itv.domain.jev.JevCandidatePolicy
import com.example.itv.domain.jev.JevSettings
import org.junit.Assert.*
import org.junit.Test

class FilmPresetTest {
    @Test fun allTwelveScenesProduceTheirFilmingThresholdAndWallClock() {
        val thresholds = listOf(70.1, 47.8, 65.8, 56.0, 69.4, 65.4, 35.0, 52.9, 63.7, 95.0, 56.0, 63.7)
        assertEquals(12, filmingPresets.map { it.title }.distinct().size)
        assertEquals(listOf(3, 3, 3, 3), FilmPresetGroup.entries.map { group -> filmingPresets.count { it.group == group } })
        assertEquals(12, filmingPresets.map { it.description }.distinct().size)
        val settings = JevSettings(probabilityThreshold = .75, personalizedEnabled = true, actualIntervention = true)
        val gentleReasons = mutableListOf<PreInterventionKind>()
        val actualThresholds = filmingPresets.map { p ->
            val built = InterventionContextTestBuilder.build(CategoryMinutesInput(p.shortsMinutes, p.reelsMinutes),
                lux = p.lux.toFloat(), screenBrightness = p.brightness, baseBedtimeHour = 0, baseBedtimeMinute = 0,
                bedtimeOffsetMinutes = p.bedtimeOffset, personalAvgSessionMinutes = p.averageMinutes,
                effectiveSpm1m = p.swipesPerMinute.toDouble(), shortformSwipeCount = p.totalSwipes, returns10m = p.returns)
            assertTrue(p.title, "${p.watchMinutes}분" in p.description)
            assertEquals(p.title, p.clock, built.simulatedLocalTime)
            assertEquals(p.target.pkg, built.jevContext.packageName)
            val take = built.filmingInput(p.target, p.target.pkg, settings, p.writing, p.calling, CoachingTone.SOFT, previewIntensity = p.intensity)
            assertEquals(if (p.writing || p.calling) null else p.intensity, FilmingSession().intensity(take, 1.0))
            assertNull(FilmingSession().intensity(take, 0.0))
            val automatic = built.filmingInput(p.target, p.target.pkg, settings, p.writing, p.calling, CoachingTone.SOFT)
            val session = FilmingSession(p.history)
            assertNull(automatic.previewIntensity)
            val cutoff = JevCandidatePolicy.effectiveThreshold(settings, automatic.context)
            val expected = when (p.group) {
                FilmPresetGroup.GENTLE -> CharacterIntensity.GENTLE
                FilmPresetGroup.NORMAL -> CharacterIntensity.NORMAL
                FilmPresetGroup.STRONG -> CharacterIntensity.STRONG
                FilmPresetGroup.NONE -> null
            }
            // The short midday scene was scored 7% on the device. Protected scenes must hold even at 100%.
            val score = if (p.group == FilmPresetGroup.NONE && !p.writing && !p.calling) .07 else cutoff
            assertEquals(p.title, expected, session.intensity(automatic, score))
            if (expected == CharacterIntensity.GENTLE) {
                gentleReasons.add(requireNotNull(automatic.gentle).kind)
                session.shown(CharacterIntensity.GENTLE)
                assertNull(session.intensity(automatic, 0.0))
                assertEquals(expected, FilmingSession(p.history).intensity(automatic, 0.0))
            }
            if (expected == CharacterIntensity.STRONG) {
                val oneDeferral = FilmingSession(p.history.copy(consecutiveLater = 1))
                assertEquals(CharacterIntensity.NORMAL, oneDeferral.intensity(automatic, cutoff))
            }
            assertNull(p.title, session.intensity(automatic, cutoff - .001))
            if (p.writing || p.calling) assertNull(session.intensity(automatic, 1.0))
            assertEquals(p.watchMinutes * 60_000L, take.context.continuousMs)
            assertEquals(p.swipesPerMinute.toDouble(), take.context.effectiveSpm1m!!, 0.0)
            assertEquals(p.totalSwipes, take.context.shortformSwipeCount)
            assertNull(p.title, take.context.effectiveSessionSpm)
            kotlin.math.round(cutoff * 1000) / 10
        }
        assertEquals(thresholds, actualThresholds)
        assertEquals(listOf(PreInterventionKind.DARK_BRIGHT_SCREEN, PreInterventionKind.DARK_DIM_SCREEN,
            PreInterventionKind.PRE_BEDTIME_PREP), gentleReasons)
    }

    @Test fun protectedScenesKeepTheMatchingIntensityAndChangeOnlyTheProtectiveToggle() {
        val (short, comment, call) = filmingPresets.filter { it.group == FilmPresetGroup.NONE }
        assertFalse(short.writing || short.calling)
        assertEquals(CharacterIntensity.GENTLE, short.intensity)
        val dinner = filmingPresets.first { it.group == FilmPresetGroup.NORMAL }
        val weekend = filmingPresets.single { it.group == FilmPresetGroup.STRONG && it.clock == call.clock }
        assertEquals(dinner.copy(title = comment.title, description = comment.description, group = comment.group, writing = true), comment)
        assertEquals(weekend.copy(title = call.title, description = call.description, group = call.group, calling = true), call)
    }
}
