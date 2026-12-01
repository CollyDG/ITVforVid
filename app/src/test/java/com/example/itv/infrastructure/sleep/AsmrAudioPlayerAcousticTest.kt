package com.example.itv.infrastructure.sleep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AsmrAudioPlayerAcousticTest {

    @Test
    fun allAsmrTypes_haveDistinctRawResourcesAndValidGains() {
        val types = AsmrType.entries
        assertEquals(4, types.size)
        val rawIds = types.map { it.rawResId }.toSet()
        assertEquals("Each ASMR track must map to a distinct raw audio resource", types.size, rawIds.size)
        types.forEach { type ->
            assertTrue("Track ${type.name} rawResId must be non-zero", type.rawResId != 0)
            assertTrue("Track ${type.name} baseGain must be in (0, 1]", type.baseGain in 0.1f..1.0f)
            assertTrue("Track ${type.name} title must not be blank", type.title.isNotBlank())
        }
    }

    @Test
    fun fadeInGain_rampsSmoothlyFromZeroToOne() {
        assertEquals(0f, AsmrPlaybackMath.computeFadeInGain(0L, 1500L), 0.001f)
        val mid = AsmrPlaybackMath.computeFadeInGain(750L, 1500L)
        assertTrue("Midpoint fade-in gain should be between 0.5 and 0.9, was $mid", mid in 0.5f..0.9f)
        assertEquals(1f, AsmrPlaybackMath.computeFadeInGain(1500L, 1500L), 0.001f)
        assertEquals(1f, AsmrPlaybackMath.computeFadeInGain(5000L, 1500L), 0.001f)
    }

    @Test
    fun timerFadeOutGain_holdsFullVolumeUntilWindowThenFadesToZero() {
        assertEquals(1f, AsmrPlaybackMath.computeTimerFadeOutGain(null, 15_000L), 0.001f)
        assertEquals(1f, AsmrPlaybackMath.computeTimerFadeOutGain(60_000L, 15_000L), 0.001f)
        assertEquals(1f, AsmrPlaybackMath.computeTimerFadeOutGain(15_000L, 15_000L), 0.001f)
        val mid = AsmrPlaybackMath.computeTimerFadeOutGain(7_500L, 15_000L)
        assertTrue("Midpoint fade-out should be strictly between 0 and 1, was $mid", mid in 0.5f..0.9f)
        assertEquals(0f, AsmrPlaybackMath.computeTimerFadeOutGain(0L, 15_000L), 0.001f)
    }

    @Test
    fun equalPowerCrossfade_maintainsConstantPerceivedEnergy() {
        for (step in 0..20) {
            val progress = step / 20f
            val (outGain, inGain) = AsmrPlaybackMath.computeCrossfadeGains(progress)
            val totalEnergy = outGain * outGain + inGain * inGain
            assertTrue(
                "Equal-power crossfade energy at p=$progress should stay near 1.0, was $totalEnergy",
                abs(totalEnergy - 1f) < 0.01f
            )
        }
    }

    @Test
    fun resolveCrossfadeMs_capsSafelyForShortAndLongTracks() {
        assertEquals(0L, AsmrPlaybackMath.resolveCrossfadeMs(1_500))
        assertEquals(1_000L, AsmrPlaybackMath.resolveCrossfadeMs(4_000, preferredMs = 1_400L))
        assertEquals(1_400L, AsmrPlaybackMath.resolveCrossfadeMs(30_000, preferredMs = 1_400L))
    }

    @Test
    fun sleepTimerFormatting_handlesContinuousRemainingAndFadeWindow() {
        assertEquals("계속 재생 중", AsmrPlaybackMath.formatRemainingStatus(null))
        assertEquals("곧 부드럽게 종료됩니다", AsmrPlaybackMath.formatRemainingStatus(10_000L))
        assertEquals("약 15분 뒤 자동 종료", AsmrPlaybackMath.formatRemainingStatus(15L * 60_000L))
        assertEquals("약 1분 뒤 자동 종료", AsmrPlaybackMath.formatRemainingStatus(20_000L))
    }

    @Test
    fun sleepTimerPresets_coverExpectedDurations() {
        assertEquals(15L * 60_000L, AsmrSleepTimer.MIN_15.durationMs)
        assertEquals(30L * 60_000L, AsmrSleepTimer.MIN_30.durationMs)
        assertEquals(60L * 60_000L, AsmrSleepTimer.MIN_60.durationMs)
        assertEquals(null, AsmrSleepTimer.CONTINUOUS.durationMs)
    }

    @Test
    fun bundledOggFiles_arePureVorbisWithoutOggSkeletonHeader() {
        val rawDir = java.io.File("src/main/res/raw").takeIf { it.exists() }
            ?: java.io.File("app/src/main/res/raw")
        assertTrue("Expected res/raw directory at ${rawDir.absolutePath}", rawDir.isDirectory)

        val expectedFiles = listOf("asmr_rain.ogg", "asmr_fireplace.ogg", "asmr_wave.ogg", "asmr_night.ogg")
        expectedFiles.forEach { fileName ->
            val file = java.io.File(rawDir, fileName)
            assertTrue("Missing bundled ASMR file: $fileName", file.isFile && file.length() > 10_000L)
            val bytes = file.readBytes()
            assertEquals("OggS magic missing in $fileName", "OggS", String(bytes, 0, 4, Charsets.US_ASCII))
            val nSegs = bytes[26].toInt() and 0xFF
            val payloadOffset = 27 + nSegs
            val codecTag = String(bytes, payloadOffset + 1, 6, Charsets.US_ASCII)
            assertEquals(
                "$fileName must start with single-stream Vorbis (not Ogg Skeleton fishead) for Android MediaPlayer",
                "vorbis",
                codecTag
            )
            assertEquals("Vorbis identification packet type byte missing in $fileName", 0x01, bytes[payloadOffset].toInt() and 0xFF)
        }
    }
}
