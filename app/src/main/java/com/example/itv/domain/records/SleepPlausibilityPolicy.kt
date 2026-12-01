package com.example.itv.domain.records

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

internal data class HabitualSleepReference(
    val avgStartMinute: Int,
    val avgEndMinute: Int,
    val avgDurationMinutes: Long,
    val sampleCount: Int
)

internal data class ScoredSleepCandidate(
    val segment: NightSegment,
    val score: Double,
    val overlapScore: Double,
    val wakeScore: Double,
    val startScore: Double,
    val durationScore: Double,
    val deepNightOverlapMinutes: Double
) {
    val timingScore: Double get() = overlapScore + wakeScore + startScore
}

internal data class AmbiguousSleepCheck(
    val isAmbiguous: Boolean,
    val rankedCandidates: List<ScoredSleepCandidate>,
    val recommended: NightSegment?
)

/**
 * Pure domain policy that distinguishes actual sleep from daytime/evening non-use gaps:
 * 1. Scores `>= 3h` non-use candidates by circadian & personal habitual sleep plausibility
 *    (instead of blindly picking the longest interval).
 * 2. Detects premature early-night wake-ups (e.g., 19:30~01:00 errands ending at 01:00 when the
 *    user opens ITV at 01:30 before actually going to sleep) so yesterday's finalization & morning
 *    stamp are silently deferred until real sleep concludes.
 * 3. Detects genuinely ambiguous multi-candidate nights so the UI can ask the user to confirm
 *    their actual sleep segment right before stamping yesterday.
 */
internal object SleepPlausibilityPolicy {

    /** Without a personal profile, auto-wakeups ending before 04:30 AM are treated as premature until 09:00 AM. */
    private const val DEFAULT_PREMATURE_WAKE_CUTOFF_MIN = 4 * 60 + 30 // 04:30
    private const val DEFAULT_LOW_SCORE_WAKE_CUTOFF_MIN = 5 * 60 + 30 // 05:30
    private const val DEFAULT_DEFER_UNTIL_MIN = 9 * 60 // 09:00

    /**
     * Derives the best habitual sleep reference for a given [wakeDate] from [weeklyProfile].
     * Uses the day-of-week profile once it has >= 2 valid samples (or when global has < 2 samples),
     * falling back smoothly to the global average so a single outlier day never distorts scoring.
     */
    fun referenceForWakeDate(
        wakeDate: LocalDate,
        weeklyProfile: SleepSummaryPolicy.WeeklySleepProfile?
    ): HabitualSleepReference? {
        if (weeklyProfile == null) return null
        val dowProfile = weeklyProfile.dayProfiles[wakeDate.dayOfWeek]
        if (dowProfile != null && (dowProfile.validCount >= 2 || weeklyProfile.globalWindow.validCount < 2)) {
            return HabitualSleepReference(
                avgStartMinute = dowProfile.avgStartHour * 60 + dowProfile.avgStartMinute,
                avgEndMinute = dowProfile.avgWakeHour * 60 + dowProfile.avgWakeMinute,
                avgDurationMinutes = dowProfile.avgDurationMinutes,
                sampleCount = dowProfile.validCount
            )
        }
        val global = weeklyProfile.globalWindow
        if (global.validCount <= 0) return null
        return HabitualSleepReference(
            avgStartMinute = global.avgStartHour * 60 + global.avgStartMinute,
            avgEndMinute = global.avgEndHour * 60 + global.avgEndMinute,
            avgDurationMinutes = global.avgDurationMinutes,
            sampleCount = global.validCount
        )
    }

    /**
     * Lightweight circular average builder from archived (bedtimeMinute, wakeupMinute) pairs,
     * used in storage sync paths that do not construct a full [SleepSummaryPolicy.WeeklySleepProfile].
     */
    fun referenceFromArchivedMinutes(
        records: List<Pair<Int, Int>>
    ): HabitualSleepReference? {
        if (records.isEmpty()) return null
        val avgBed = circularAverageMinuteOfDay(records.map { it.first })
        val avgWake = circularAverageMinuteOfDay(records.map { it.second })
        val avgDur = records.map { (bed, wake) ->
            val diff = ((wake - bed) % 1440 + 1440) % 1440
            diff.coerceIn(180, 960).toLong()
        }.average().toLong()
        return HabitualSleepReference(
            avgStartMinute = avgBed,
            avgEndMinute = avgWake,
            avgDurationMinutes = avgDur,
            sampleCount = records.size
        )
    }

    fun scoreCandidate(
        segment: NightSegment,
        zone: ZoneId,
        reference: HabitualSleepReference? = null
    ): ScoredSleepCandidate {
        val endMs = segment.end ?: return ScoredSleepCandidate(
            segment = segment,
            score = 0.0,
            overlapScore = 0.0,
            wakeScore = 0.0,
            startScore = 0.0,
            durationScore = 0.0,
            deepNightOverlapMinutes = 0.0
        )
        val midnightMs = segment.wakeDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val startOff = (segment.start - midnightMs) / 60_000.0
        val endOff = (endMs - midnightMs) / 60_000.0
        val durMin = ((endMs - segment.start) / 60_000.0).coerceAtLeast(1.0)

        // Core deep-night band 22:00..06:00 ([-120, 360]) used to distinguish evening-into-night gaps from daytime work shifts
        val deepNightOverlap = intervalOverlap(startOff, endOff, -120.0, 360.0)

        // 1. Default population circadian scores
        val broadNightOverlap = intervalOverlap(startOff, endOff, -90.0, 630.0) // 22:30..10:30
        val coreSleepOverlap = intervalOverlap(startOff, endOff, 0.0, 540.0)    // 00:00..09:00
        val defaultOverlap = 40.0 * (
            0.60 * (broadNightOverlap / durMin).coerceIn(0.0, 1.0) +
                0.40 * (coreSleepOverlap / durMin).coerceIn(0.0, 1.0)
            )
        val defaultWake = defaultWakePlausibilityScore(endOff)
        val defaultStart = defaultStartPlausibilityScore(startOff)

        // 2. Personal habitual profile scores (when learned history is available)
        val personalWeight = when {
            reference == null || reference.sampleCount <= 0 -> 0.0
            reference.sampleCount >= 2 -> 0.85
            else -> 0.50
        }

        val overlapScore: Double
        val wakeScore: Double
        val startScore: Double
        if (reference != null && personalWeight > 0.0) {
            val refEndOff = reference.avgEndMinute.toDouble()
            val rawRefStartOff = if (reference.avgStartMinute > reference.avgEndMinute) {
                reference.avgStartMinute - 1440.0
            } else {
                reference.avgStartMinute.toDouble()
            }
            val refSpan = refEndOff - rawRefStartOff
            val refStartOff = if (refSpan in 180.0..960.0) {
                rawRefStartOff
            } else {
                refEndOff - reference.avgDurationMinutes.coerceIn(240L, 600L).toDouble()
            }
            val refDur = (refEndOff - refStartOff).coerceAtLeast(180.0)

            val personalOv = intervalOverlap(startOff, endOff, refStartOff - 60.0, refEndOff + 60.0)
            val precision = (personalOv / durMin).coerceIn(0.0, 1.0)
            val coverage = (personalOv / refDur).coerceIn(0.0, 1.0)
            val personalOverlap = 40.0 * (0.65 * precision + 0.35 * coverage)

            val wakeDiff = abs(endOff - refEndOff)
            val personalWake = when {
                wakeDiff <= 90.0 -> 30.0
                wakeDiff <= 240.0 -> lerp(30.0, 8.0, (wakeDiff - 90.0) / 150.0)
                wakeDiff <= 360.0 -> lerp(8.0, 0.0, (wakeDiff - 240.0) / 120.0)
                else -> 0.0
            }

            val startDiff = abs(startOff - refStartOff)
            val personalStart = when {
                startDiff <= 90.0 -> 15.0
                startDiff <= 360.0 -> lerp(15.0, 0.0, (startDiff - 90.0) / 270.0)
                else -> 0.0
            }

            val defaultWeight = 1.0 - personalWeight
            overlapScore = personalWeight * personalOverlap + defaultWeight * defaultOverlap
            wakeScore = personalWeight * personalWake + defaultWeight * defaultWake
            startScore = personalWeight * personalStart + defaultWeight * defaultStart
        } else {
            overlapScore = defaultOverlap
            wakeScore = defaultWake
            startScore = defaultStart
        }

        // 3. Duration bonus (0..15 pts): helpful tie-breaker, capped so a 5.5h evening gap can't beat 4.5h actual sleep
        val durationScore = when {
            durMin <= 180.0 -> 5.0
            durMin <= 420.0 -> lerp(5.0, 15.0, (durMin - 180.0) / 240.0)
            durMin <= 660.0 -> 15.0
            durMin <= 840.0 -> lerp(15.0, 12.0, (durMin - 660.0) / 180.0)
            else -> 12.0
        }

        val total = (overlapScore + wakeScore + startScore + durationScore).coerceIn(0.0, 100.0)
        return ScoredSleepCandidate(
            segment = segment,
            score = total,
            overlapScore = overlapScore,
            wakeScore = wakeScore,
            startScore = startScore,
            durationScore = durationScore,
            deepNightOverlapMinutes = deepNightOverlap
        )
    }

    fun rankCandidates(
        candidates: List<NightSegment>,
        zone: ZoneId,
        reference: HabitualSleepReference? = null
    ): List<ScoredSleepCandidate> {
        return candidates
            .filter { it.end != null && it.end > it.start }
            .map { scoreCandidate(it, zone, reference) }
            .sortedWith(
                Comparator { a, b ->
                    val scoreDiff = b.score - a.score
                    if (abs(scoreDiff) > 1.0) {
                        scoreDiff.compareTo(0.0)
                    } else {
                        val durDiff = ((b.segment.end ?: b.segment.start) - b.segment.start) -
                            ((a.segment.end ?: a.segment.start) - a.segment.start)
                        if (durDiff != 0L) durDiff.compareTo(0L)
                        else a.segment.start.compareTo(b.segment.start)
                    }
                }
            )
    }

    fun selectMainSegment(
        candidates: List<NightSegment>,
        zone: ZoneId,
        reference: HabitualSleepReference? = null
    ): NightSegment? {
        return rankCandidates(candidates, zone, reference).firstOrNull()?.segment
    }

    /**
     * Returns true when an unconfirmed automatic wake-up candidate ended abnormally early
     * (e.g., 19:30~01:00 non-use gap while the user is still awake at 01:30 AM) and should
     * silently stay deferred (`IN_PROGRESS`) instead of finalizing yesterday & triggering the stamp.
     *
     * Never defers past [CalendarDayCyclePolicy.ALL_NIGHTER_FINALIZE_CUTOFF] (12:00 noon),
     * preventing permanent deadlocks if the user genuinely only slept in the early night.
     */
    fun isPrematureAutoWakeup(
        segment: NightSegment,
        zone: ZoneId,
        nowTime: LocalTime,
        reference: HabitualSleepReference? = null
    ): Boolean {
        val endMs = segment.end ?: return false
        val cutoff = CalendarDayCyclePolicy.resolveAllNighterFinalizeCutoff(reference)
        if (nowTime >= cutoff) return false

        val endZdt = Instant.ofEpochMilli(endMs).atZone(zone)
        val wakeMin = endZdt.hour * 60 + endZdt.minute
        val nowMin = nowTime.hour * 60 + nowTime.minute
        val scored = scoreCandidate(segment, zone, reference)

        if (reference != null && reference.sampleCount >= 2) {
            val expectedWakeMin = reference.avgEndMinute
            val deferUntilMin = (expectedWakeMin - 90).coerceIn(6 * 60, 12 * 60)
            if (expectedWakeMin >= 5 * 60 && wakeMin < expectedWakeMin - 180 && nowMin < deferUntilMin) {
                val isStrongFullSleep = scored.score >= 65.0 &&
                    segment.minutes >= (reference.avgDurationMinutes * 0.85).coerceAtLeast(360.0)
                if (!isStrongFullSleep) return true
            }
            if (scored.score < 45.0 && wakeMin < DEFAULT_PREMATURE_WAKE_CUTOFF_MIN && nowMin < deferUntilMin) {
                return true
            }
            return false
        }

        // Without enough personal history: defer early-night gaps ending before 04:30 until 09:00 AM
        // (or until an actual morning sleep segment arrives).
        if (wakeMin < DEFAULT_PREMATURE_WAKE_CUTOFF_MIN && nowMin < DEFAULT_DEFER_UNTIL_MIN) {
            return true
        }
        if (wakeMin < DEFAULT_LOW_SCORE_WAKE_CUTOFF_MIN && scored.score < 45.0 && nowMin < DEFAULT_DEFER_UNTIL_MIN) {
            return true
        }
        return false
    }

    /**
     * Checks whether multiple `>= 3h` candidates for a wake date are genuinely ambiguous,
     * warranting a pre-stamp confirmation chooser:
     * - Condition A: Two plausible sleep candidates with close plausibility scores (`gap <= 25`, `top2 >= 35`).
     * - Condition B: Another candidate is longer than the plausibility winner by `> 15 min` AND
     *   either has reasonable timing plausibility (`timingScore >= 25`) or touches deep night (`>= 30 min` in 22:00..06:00).
     *   (Pure daytime work/meeting gaps like 09:00~16:00 do NOT falsely trigger Condition B.)
     */
    fun evaluateAmbiguity(
        candidates: List<NightSegment>,
        zone: ZoneId,
        reference: HabitualSleepReference? = null
    ): AmbiguousSleepCheck {
        val ranked = rankCandidates(candidates, zone, reference)
        if (ranked.isEmpty()) {
            return AmbiguousSleepCheck(isAmbiguous = false, rankedCandidates = emptyList(), recommended = null)
        }
        val top1 = ranked.first()
        if (ranked.size < 2) {
            return AmbiguousSleepCheck(isAmbiguous = false, rankedCandidates = ranked, recommended = top1.segment)
        }
        val top2 = ranked[1]
        val closePlausibility = (top1.score - top2.score) <= 25.0 && top2.score >= 35.0
        val longerCompetingCandidate = ranked.drop(1).any { other ->
            other.segment.minutes > top1.segment.minutes + 15.0 &&
                (other.timingScore >= 25.0 || other.deepNightOverlapMinutes >= 30.0)
        }
        return AmbiguousSleepCheck(
            isAmbiguous = closePlausibility || longerCompetingCandidate,
            rankedCandidates = ranked,
            recommended = top1.segment
        )
    }

    private fun defaultWakePlausibilityScore(endOff: Double): Double = when {
        endOff in 330.0..690.0 -> 30.0                                              // 05:30..11:30
        endOff in 270.0..330.0 -> lerp(18.0, 30.0, (endOff - 270.0) / 60.0)         // 04:30..05:30
        endOff in 690.0..810.0 -> lerp(30.0, 18.0, (endOff - 690.0) / 120.0)        // 11:30..13:30
        endOff in 180.0..270.0 -> lerp(6.0, 18.0, (endOff - 180.0) / 90.0)          // 03:00..04:30
        endOff in 810.0..960.0 -> lerp(18.0, 6.0, (endOff - 810.0) / 150.0)         // 13:30..16:00
        endOff < 180.0 -> (endOff.coerceAtLeast(0.0) / 180.0) * 6.0                 // 00:00..03:00
        else -> ((1440.0 - endOff).coerceAtLeast(0.0) / 480.0) * 6.0                // 16:00..24:00
    }

    private fun defaultStartPlausibilityScore(startOff: Double): Double = when {
        startOff in -150.0..300.0 -> 15.0                                            // 21:30..05:00
        startOff in -210.0..-150.0 -> lerp(8.0, 15.0, (startOff + 210.0) / 60.0)     // 20:30..21:30
        startOff in 300.0..420.0 -> lerp(15.0, 8.0, (startOff - 300.0) / 120.0)      // 05:00..07:00
        startOff < -210.0 -> lerp(0.0, 8.0, ((startOff + 360.0) / 150.0).coerceIn(0.0, 1.0)) // 18:00..20:30
        else -> lerp(8.0, 0.0, ((startOff - 420.0) / 180.0).coerceIn(0.0, 1.0))      // 07:00..10:00
    }

    private fun intervalOverlap(aStart: Double, aEnd: Double, bStart: Double, bEnd: Double): Double {
        return (minOf(aEnd, bEnd) - maxOf(aStart, bStart)).coerceAtLeast(0.0)
    }

    private fun lerp(a: Double, b: Double, t: Double): Double {
        val clamped = t.coerceIn(0.0, 1.0)
        return a + (b - a) * clamped
    }

    private fun circularAverageMinuteOfDay(minutesList: List<Int>): Int {
        var sumSin = 0.0
        var sumCos = 0.0
        for (raw in minutesList) {
            val norm = ((raw % 1440) + 1440) % 1440
            val angle = norm / 1440.0 * 2.0 * Math.PI
            sumSin += Math.sin(angle)
            sumCos += Math.cos(angle)
        }
        val avgAngle = (Math.atan2(sumSin, sumCos) + 2.0 * Math.PI) % (2.0 * Math.PI)
        return (Math.round(avgAngle / (2.0 * Math.PI) * 1440.0) % 1440L).toInt()
    }
}
