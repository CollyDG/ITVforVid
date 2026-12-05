package com.example.itv.video

import com.example.itv.domain.coaching.PreInterventionKind.*
import org.junit.Assert.*
import org.junit.Test

class ScenarioTest {
    @Test fun presetsProduceDistinctFilmingConditions() {
        val kinds = presets.map { it.second.evaluate().cue?.kind }
        assertEquals(listOf(null, DARK_BRIGHT_SCREEN, POST_BEDTIME, null), kinds)
    }
    @Test fun darkRoomUsesActualDaytimeDurationThresholds() {
        val dark = Scenario(dark = true)
        assertNull(dark.copy(watchMinutes = 3).evaluate().cue)
        assertEquals(DARK_BRIGHT_SCREEN, dark.copy(watchMinutes = 4).evaluate().cue?.kind)
        assertNull(dark.copy(bright = false, watchMinutes = 7).evaluate().cue)
        assertEquals(DARK_DIM_SCREEN, dark.copy(bright = false, watchMinutes = 8).evaluate().cue?.kind)
    }
    @Test fun bothSidesOfMidnightUseTheChosenBedtime() {
        assertEquals(PRE_BEDTIME_PREP, Scenario(clock = 23 * 60 + 45, bedtime = 15).evaluate().cue?.kind)
        assertEquals(POST_BEDTIME, Scenario(clock = 15, bedtime = 23 * 60).evaluate().cue?.kind)
        assertNull(Scenario(clock = 15, bedtime = 23 * 60, watchMinutes = 0).evaluate().cue)
    }
    @Test fun callsAndWritingSuppressAnEligibleCue() {
        val scene = Scenario(dark = true)
        assertNotNull(scene.evaluate().cue)
        assertNull(scene.copy(calling = true).evaluate().cue)
        assertNull(scene.copy(writing = true).evaluate().cue)
    }
}
