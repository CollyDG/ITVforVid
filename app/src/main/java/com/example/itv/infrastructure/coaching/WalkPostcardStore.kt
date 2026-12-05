package com.example.itv.infrastructure.coaching

import android.content.Context
import android.util.AtomicFile
import com.example.itv.domain.coaching.WalkCoursePolicy
import com.example.itv.domain.coaching.WalkCourseTheme
import com.example.itv.domain.coaching.WalkPostcardEntry
import com.example.itv.domain.coaching.WalkPostcardGenerator
import com.example.itv.domain.reward.DailyRestRewardPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * 온디바이스 강아지 산책 일지 + 위로·힐링 엽서 저장소 (Firestore 호출 0회).
 *
 * - 휴식을 완료할 때마다 횟수와 실제 휴식 시간을 조용히 누적 합산합니다.
 * - 매 산책마다 엽서를 띄우지 않고, 산책 코스 엽서(1/10/25/50/100회)가 새로 해금될 때만
 *   지금까지 누적된 총 휴식 시간을 담아 산책 일지와 위로 엽서를 발행합니다.
 * - 코스당 1장(최대 5장)만 저장하므로 디스크 용량(수 KB 이하)과 메모리 부담을 최소화합니다.
 */
internal object WalkPostcardStore {

    internal const val FILE_NAME = "walk_postcards_v1.json"
    private val MAX_STORED_POSTCARDS: Int = WalkCourseTheme.entries.size
    private const val DAILY_WALK_COUNT_RETENTION_DAYS = 14L

    private val mutex = Mutex()
    @Volatile
    private var loaded = false

    private val _postcards = MutableStateFlow<List<WalkPostcardEntry>>(emptyList())
    val postcards: StateFlow<List<WalkPostcardEntry>> = _postcards.asStateFlow()

    private val _totalWalkCount = MutableStateFlow(0)
    val totalWalkCount: StateFlow<Int> = _totalWalkCount.asStateFlow()

    private val _totalRestSeconds = MutableStateFlow(0L)
    val totalRestSeconds: StateFlow<Long> = _totalRestSeconds.asStateFlow()

    private var dailyWalkCounts: MutableMap<LocalDate, Int> = mutableMapOf()

    private fun storeFile(context: Context): File =
        File(context.applicationContext.noBackupFilesDir, FILE_NAME)

    suspend fun loadIfNeeded(context: Context) = withContext(Dispatchers.IO) {
        if (loaded) return@withContext
        mutex.withLock {
            if (loaded) return@withLock
            val snapshot = readFromFile(context.applicationContext)
            _postcards.value = snapshot.items
            _totalWalkCount.value = maxOf(snapshot.totalRestCount, snapshot.items.size)
            _totalRestSeconds.value = snapshot.totalRestSeconds
            dailyWalkCounts = snapshot.dailyWalkCounts.toMutableMap()
            loaded = true
        }
    }

    /**
     * 개입 휴식 완료 시 호출되어 누적 휴식 횟수와 총 휴식 시간을 합산합니다.
     * - 하루 최대 [DailyRestRewardPolicy.DAILY_REWARD_CAP]회(3회)까지만 산책 카운트를 인정합니다.
     * - 새로운 산책 코스 엽서가 해금된 경우에만 누적 총 휴식 시간을 담은 엽서를 배달하고 반환합니다.
     */
    suspend fun recordCompletedRestAndDeliverPostcard(
        context: Context,
        restDurationSeconds: Long,
        nowMs: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now(),
    ): WalkPostcardEntry? = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        loadIfNeeded(appCtx)

        mutex.withLock {
            val recordedToday = dailyWalkCounts[today] ?: 0
            if (recordedToday >= DailyRestRewardPolicy.DAILY_REWARD_CAP) {
                return@withLock null
            }
            val safeRestSec = restDurationSeconds.coerceAtLeast(15L)
            val existing = deduplicateByTheme(_postcards.value.filter { !it.isPreview }).toMutableList()
            val nextRestCount = maxOf(_totalWalkCount.value, existing.size) + 1
            val nextCumulativeRestSeconds = _totalRestSeconds.value.coerceAtLeast(0L) + safeRestSec
            dailyWalkCounts[today] = recordedToday + 1
            pruneDailyWalkCounts(today)

            val ownedThemeIds = existing.map { it.courseTheme.id }.toSet()
            val newlyUnlockedThemes = WalkCoursePolicy.newlyUnlockedThemes(
                totalRestCount = nextRestCount,
                ownedThemeIds = ownedThemeIds,
            )

            var latestDelivered: WalkPostcardEntry? = null
            newlyUnlockedThemes.forEachIndexed { offset, theme ->
                val deliveredAt = nowMs + offset
                val created = WalkPostcardGenerator.buildPostcard(
                    id = "walk_${theme.id}_${nextRestCount}",
                    courseTheme = theme,
                    date = today,
                    deliveredAtMs = deliveredAt,
                    restDurationSeconds = safeRestSec,
                    dailyTotalRestSeconds = nextCumulativeRestSeconds,
                    cumulativeTotalRestSeconds = nextCumulativeRestSeconds,
                    walkCountNumber = nextRestCount,
                    isRead = false,
                    isPreview = false,
                )
                existing.removeAll { it.courseTheme == theme }
                existing.add(0, created)
                latestDelivered = created
            }

            val compacted = deduplicateByTheme(existing)
            writeToFile(appCtx, compacted, nextRestCount, nextCumulativeRestSeconds, dailyWalkCounts)
            _postcards.value = compacted
            _totalWalkCount.value = nextRestCount
            _totalRestSeconds.value = nextCumulativeRestSeconds
            latestDelivered
        }
    }

    /**
     * 아침 스탬프(해맑음 3회 / 웃음 2회) 정산 시 개입 없이 건강하게 지킨 자율 산책 횟수와
     * 여유 휴식 시간을 조용히 합산합니다.
     * - 이미 해당 날짜에 기록된 개입 산책 횟수를 포함해 [targetDailyTotalWalks](최대 3회)까지만 채웁니다.
     * - 새 산책 코스(1/10/25/50/100회)가 해금되면 누적 총 휴식 시간 엽서를 우편함에 배달합니다.
     */
    suspend fun recordAutonomousWalksAndDeliverPostcard(
        context: Context,
        date: LocalDate,
        targetDailyTotalWalks: Int,
        totalRestSecondsDelta: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): WalkPostcardEntry? = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        loadIfNeeded(appCtx)

        mutex.withLock {
            val cappedTarget = targetDailyTotalWalks.coerceIn(0, DailyRestRewardPolicy.DAILY_REWARD_CAP)
            val alreadyRecorded = dailyWalkCounts[date] ?: 0
            val walkDelta = (cappedTarget - alreadyRecorded).coerceAtLeast(0)
            if (walkDelta <= 0) return@withLock null

            val safeRestDelta = totalRestSecondsDelta.coerceAtLeast(walkDelta * 60L)
            val existing = deduplicateByTheme(_postcards.value.filter { !it.isPreview }).toMutableList()
            val nextRestCount = maxOf(_totalWalkCount.value, existing.size) + walkDelta
            val nextCumulativeRestSeconds = _totalRestSeconds.value.coerceAtLeast(0L) + safeRestDelta
            dailyWalkCounts[date] = alreadyRecorded + walkDelta
            pruneDailyWalkCounts(maxOf(date, LocalDate.now()))

            val ownedThemeIds = existing.map { it.courseTheme.id }.toSet()
            val newlyUnlockedThemes = WalkCoursePolicy.newlyUnlockedThemes(
                totalRestCount = nextRestCount,
                ownedThemeIds = ownedThemeIds,
            )

            var latestDelivered: WalkPostcardEntry? = null
            newlyUnlockedThemes.forEachIndexed { offset, theme ->
                val deliveredAt = nowMs + offset
                val created = WalkPostcardGenerator.buildPostcard(
                    id = "walk_${theme.id}_${nextRestCount}",
                    courseTheme = theme,
                    date = date,
                    deliveredAtMs = deliveredAt,
                    restDurationSeconds = safeRestDelta,
                    dailyTotalRestSeconds = nextCumulativeRestSeconds,
                    cumulativeTotalRestSeconds = nextCumulativeRestSeconds,
                    walkCountNumber = nextRestCount,
                    isRead = false,
                    isPreview = false,
                )
                existing.removeAll { it.courseTheme == theme }
                existing.add(0, created)
                latestDelivered = created
            }

            val compacted = deduplicateByTheme(existing)
            writeToFile(appCtx, compacted, nextRestCount, nextCumulativeRestSeconds, dailyWalkCounts)
            _postcards.value = compacted
            _totalWalkCount.value = nextRestCount
            _totalRestSeconds.value = nextCumulativeRestSeconds
            latestDelivered
        }
    }

    private fun pruneDailyWalkCounts(referenceDate: LocalDate) {
        val cutoff = referenceDate.minusDays(DAILY_WALK_COUNT_RETENTION_DAYS)
        dailyWalkCounts.keys.removeAll { it.isBefore(cutoff) }
    }

    suspend fun markAsRead(context: Context, postcardId: String) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        loadIfNeeded(appCtx)
        mutex.withLock {
            val current = _postcards.value
            val target = current.firstOrNull { it.id == postcardId } ?: return@withLock
            if (target.isRead || target.isPreview) return@withLock
            val updated = current.map { item ->
                if (item.id == postcardId) item.copy(isRead = true) else item
            }
            writeToFile(appCtx, updated, _totalWalkCount.value, _totalRestSeconds.value, dailyWalkCounts)
            _postcards.value = updated
        }
    }

    suspend fun clearAll(context: Context) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        mutex.withLock {
            runCatching { storeFile(appCtx).delete() }
            _postcards.value = emptyList()
            _totalWalkCount.value = 0
            _totalRestSeconds.value = 0L
            dailyWalkCounts.clear()
            loaded = true
        }
    }

    /**
     * 클라우드 동기화(`goalsJson.walkPostcards`)용 초경량 직렬화.
     * 산책 엽서 본문 텍스트는 복원 시 [WalkPostcardGenerator.buildPostcard]로 결정론적 재생성되므로
     * 메타데이터만 담아 1KB 미만으로 유지합니다.
     */
    suspend fun exportCloudJson(
        context: Context,
        today: LocalDate = LocalDate.now(),
    ): JSONObject = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        loadIfNeeded(appCtx)
        mutex.withLock {
            pruneDailyWalkCounts(today)
            serializeCloudSnapshot(
                StoredSnapshot(
                    items = _postcards.value.filter { !it.isPreview },
                    totalRestCount = _totalWalkCount.value,
                    totalRestSeconds = _totalRestSeconds.value,
                    dailyWalkCounts = dailyWalkCounts.toMap(),
                ),
                today = today,
            )
        }
    }

    suspend fun restoreFromCloudJson(
        context: Context,
        obj: JSONObject,
        mergeWithLocal: Boolean,
        today: LocalDate = LocalDate.now(),
    ) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        loadIfNeeded(appCtx)
        val remote = parseCloudSnapshot(obj, today)
        mutex.withLock {
            val local = StoredSnapshot(
                items = _postcards.value.filter { !it.isPreview },
                totalRestCount = _totalWalkCount.value,
                totalRestSeconds = _totalRestSeconds.value,
                dailyWalkCounts = dailyWalkCounts.toMap(),
            )
            val next = mergeSnapshots(
                local = local,
                remote = remote,
                mergeWithLocal = mergeWithLocal,
                today = today,
            )
            writeToFile(
                context = appCtx,
                items = next.items,
                totalCount = next.totalRestCount,
                totalRestSeconds = next.totalRestSeconds,
                dailyCounts = next.dailyWalkCounts,
            )
            _postcards.value = next.items
            _totalWalkCount.value = next.totalRestCount
            _totalRestSeconds.value = next.totalRestSeconds
            dailyWalkCounts = next.dailyWalkCounts.toMutableMap()
            loaded = true
        }
    }

    internal fun serializeCloudSnapshot(
        snapshot: StoredSnapshot,
        today: LocalDate = LocalDate.now(),
    ): JSONObject {
        val cutoff = today.minusDays(DAILY_WALK_COUNT_RETENTION_DAYS)
        return JSONObject().apply {
            put("v", 1)
            put("totalWalkCount", snapshot.totalRestCount.coerceAtLeast(0))
            put("totalRestSeconds", snapshot.totalRestSeconds.coerceAtLeast(0L))
            val dailyJson = JSONObject()
            snapshot.dailyWalkCounts.forEach { (date, cnt) ->
                if (!date.isBefore(cutoff) && cnt > 0) {
                    dailyJson.put(date.toString(), cnt)
                }
            }
            put("dailyWalkCounts", dailyJson)
            val arr = JSONArray()
            deduplicateByTheme(snapshot.items.filter { !it.isPreview }).forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("theme", item.courseTheme.id)
                        put("date", item.date.toString())
                        put("deliveredAtMs", item.deliveredAtMs)
                        put("restSec", item.restDurationSeconds)
                        put("dailySec", item.dailyTotalRestSeconds)
                        put("cumSec", item.cumulativeTotalRestSeconds)
                        put("walkNum", item.walkCountNumber)
                        put("read", item.isRead)
                    }
                )
            }
            put("postcards", arr)
        }
    }

    internal fun parseCloudSnapshot(
        obj: JSONObject,
        today: LocalDate = LocalDate.now(),
    ): StoredSnapshot {
        val cutoff = today.minusDays(DAILY_WALK_COUNT_RETENTION_DAYS)
        val totalCount = obj.optInt("totalWalkCount", 0).coerceAtLeast(0)
        val totalRestSec = obj.optLong("totalRestSeconds", 0L).coerceAtLeast(0L)
        val dailyCounts = mutableMapOf<LocalDate, Int>()
        obj.optJSONObject("dailyWalkCounts")?.let { dailyObj ->
            val keys = dailyObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val date = runCatching { LocalDate.parse(key) }.getOrNull()
                val cnt = dailyObj.optInt(key, 0).coerceAtLeast(0)
                if (date != null && !date.isBefore(cutoff) && cnt > 0) {
                    dailyCounts[date] = cnt
                }
            }
        }
        val items = mutableListOf<WalkPostcardEntry>()
        val arr = obj.optJSONArray("postcards")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val theme = WalkCourseTheme.fromId(item.optString("theme", ""))
                val date = runCatching { LocalDate.parse(item.optString("date", "")) }.getOrNull() ?: continue
                val restSec = item.optLong("restSec", 60L).coerceAtLeast(1L)
                val dailySec = item.optLong("dailySec", restSec).coerceAtLeast(restSec)
                val cumSec = item.optLong("cumSec", dailySec).coerceAtLeast(dailySec)
                val walkNum = item.optInt("walkNum", theme.requiredRestCount.coerceAtLeast(1)).coerceAtLeast(1)
                val id = item.optString("id", "").ifBlank { "walk_${theme.id}_$walkNum" }
                items.add(
                    WalkPostcardGenerator.buildPostcard(
                        id = id,
                        courseTheme = theme,
                        date = date,
                        deliveredAtMs = item.optLong("deliveredAtMs", System.currentTimeMillis()),
                        restDurationSeconds = restSec,
                        dailyTotalRestSeconds = dailySec,
                        cumulativeTotalRestSeconds = cumSec,
                        walkCountNumber = walkNum,
                        isRead = item.optBoolean("read", false),
                        isPreview = false,
                    )
                )
            }
        }
        val compacted = deduplicateByTheme(items)
        val fallbackTotalSec = compacted.maxOfOrNull { it.cumulativeTotalRestSeconds } ?: 0L
        return StoredSnapshot(
            items = compacted,
            totalRestCount = maxOf(totalCount, compacted.size),
            totalRestSeconds = maxOf(totalRestSec, fallbackTotalSec),
            dailyWalkCounts = dailyCounts,
        )
    }

    internal fun mergeSnapshots(
        local: StoredSnapshot,
        remote: StoredSnapshot,
        mergeWithLocal: Boolean,
        today: LocalDate = LocalDate.now(),
    ): StoredSnapshot {
        val cutoff = today.minusDays(DAILY_WALK_COUNT_RETENTION_DAYS)
        if (!mergeWithLocal) {
            return remote.copy(
                items = deduplicateByTheme(remote.items),
                dailyWalkCounts = remote.dailyWalkCounts.filter { !it.key.isBefore(cutoff) && it.value > 0 },
            )
        }
        val byTheme = linkedMapOf<String, WalkPostcardEntry>()
        (local.items + remote.items).forEach { entry ->
            val key = entry.courseTheme.id
            val existing = byTheme[key]
            if (existing == null) {
                byTheme[key] = entry
            } else {
                val winner = when {
                    entry.cumulativeTotalRestSeconds > existing.cumulativeTotalRestSeconds -> entry
                    existing.cumulativeTotalRestSeconds > entry.cumulativeTotalRestSeconds -> existing
                    entry.deliveredAtMs >= existing.deliveredAtMs -> entry
                    else -> existing
                }
                byTheme[key] = winner.copy(isRead = existing.isRead || entry.isRead)
            }
        }
        val mergedDaily = mutableMapOf<LocalDate, Int>()
        local.dailyWalkCounts.forEach { (d, cnt) ->
            if (!d.isBefore(cutoff) && cnt > 0) mergedDaily[d] = cnt
        }
        remote.dailyWalkCounts.forEach { (d, cnt) ->
            if (!d.isBefore(cutoff) && cnt > 0) mergedDaily[d] = maxOf(mergedDaily[d] ?: 0, cnt)
        }
        val compacted = deduplicateByTheme(byTheme.values.toList())
        return StoredSnapshot(
            items = compacted,
            totalRestCount = maxOf(local.totalRestCount, remote.totalRestCount, compacted.size),
            totalRestSeconds = maxOf(local.totalRestSeconds, remote.totalRestSeconds),
            dailyWalkCounts = mergedDaily,
        )
    }

    /**
     * 테스트 탭 미리보기용 산책 일지 + 위로·힐링 엽서 목록을 생성합니다.
     * 5개 산책 코스 테마(0/10/25/50/100회)와 누적 합산 휴식 시간 편지를 실사용과 동일하게 확인할 수 있습니다.
     */
    suspend fun buildPreviewPostcardsForTestTab(
        context: Context,
        preferRealData: Boolean = false,
    ): List<WalkPostcardEntry> = withContext(Dispatchers.IO) {
        if (preferRealData) {
            loadIfNeeded(context)
            val real = _postcards.value
            if (real.isNotEmpty()) return@withContext real
        }

        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val sampleSpecs = listOf(
            // (daysAgo, hour, restSec, dailyTotalSec, cumulativeTotalSec, restCount, theme, isRead)
            SamplePostcardSpec(0, 21, 12L * 60L, 28L * 60L, 15L * 3600L + 40L * 60L, 100, WalkCourseTheme.SNOWY_VILLAGE_PATH, false),
            SamplePostcardSpec(1, 22, 10L * 60L, 20L * 60L, 7L * 3600L + 15L * 60L, 50, WalkCourseTheme.STARRY_SEASIDE_PIER, false),
            SamplePostcardSpec(3, 15, 8L * 60L, 16L * 60L, 3L * 3600L + 20L * 60L, 25, WalkCourseTheme.FOREST_PINE_TRAIL, true),
            SamplePostcardSpec(5, 18, 7L * 60L, 14L * 60L, 1L * 3600L + 15L * 60L, 10, WalkCourseTheme.HAN_RIVER_SUNSET, true),
            SamplePostcardSpec(8, 10, 3L * 60L, 3L * 60L, 3L * 60L, 1, WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK, true),
        )
        sampleSpecs.mapIndexed { idx, spec ->
            val date = today.minusDays(spec.daysAgo.toLong())
            val deliveredMs = date.atTime(spec.hour, 20).atZone(zone).toInstant().toEpochMilli()
            WalkPostcardGenerator.buildPostcard(
                id = "preview_walk_${spec.theme.id}_$idx",
                courseTheme = spec.theme,
                date = date,
                deliveredAtMs = deliveredMs,
                restDurationSeconds = spec.restSeconds,
                dailyTotalRestSeconds = spec.dailyTotalSeconds,
                cumulativeTotalRestSeconds = spec.cumulativeTotalSeconds,
                walkCountNumber = spec.restCountNumber,
                isRead = spec.isRead,
                isPreview = true,
            )
        }
    }

    internal data class StoredSnapshot(
        val items: List<WalkPostcardEntry>,
        val totalRestCount: Int,
        val totalRestSeconds: Long,
        val dailyWalkCounts: Map<LocalDate, Int> = emptyMap(),
    )

    private data class SamplePostcardSpec(
        val daysAgo: Int,
        val hour: Int,
        val restSeconds: Long,
        val dailyTotalSeconds: Long,
        val cumulativeTotalSeconds: Long,
        val restCountNumber: Int,
        val theme: WalkCourseTheme,
        val isRead: Boolean,
    )

    /**
     * 코스 테마당 가장 최신 1장만 유지하여 저장소 용량(최대 5장)과 메모리 점유를 최소화합니다.
     */
    private fun deduplicateByTheme(items: List<WalkPostcardEntry>): List<WalkPostcardEntry> {
        if (items.isEmpty()) return emptyList()
        val seenThemes = HashSet<String>(MAX_STORED_POSTCARDS)
        val result = ArrayList<WalkPostcardEntry>(MAX_STORED_POSTCARDS)
        for (entry in items.sortedByDescending { it.deliveredAtMs }) {
            if (seenThemes.add(entry.courseTheme.id)) {
                result.add(entry)
                if (result.size >= MAX_STORED_POSTCARDS) break
            }
        }
        return result
    }

    private fun readFromFile(context: Context): StoredSnapshot {
        val file = storeFile(context)
        if (!file.exists()) return StoredSnapshot(emptyList(), 0, 0L)
        return runCatching {
            val raw = AtomicFile(file).readFully().toString(Charsets.UTF_8)
            val root = JSONObject(raw)
            val totalCount = root.optInt("totalWalkCount", 0)
            val arr = root.optJSONArray("postcards") ?: JSONArray()
            val list = ArrayList<WalkPostcardEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                val dateStr = obj.optString("date", "")
                val date = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: continue
                val restSec = obj.optLong("restDurationSeconds", 180L)
                val dailySec = obj.optLong("dailyTotalRestSeconds", restSec)
                val cumSec = obj.optLong("cumulativeTotalRestSeconds", dailySec)
                list.add(
                    WalkPostcardEntry(
                        id = id,
                        courseTheme = WalkCourseTheme.fromId(obj.optString("courseThemeId", "")),
                        date = date,
                        deliveredAtMs = obj.optLong("deliveredAtMs", System.currentTimeMillis()),
                        restDurationSeconds = restSec,
                        dailyTotalRestSeconds = dailySec,
                        cumulativeTotalRestSeconds = cumSec,
                        walkCountNumber = obj.optInt("walkCountNumber", i + 1),
                        headline = obj.optString("headline", ""),
                        walkDiaryNote = obj.optString("walkDiaryNote", ""),
                        comfortLetterBody = obj.optString("comfortLetterBody", ""),
                        closingLine = obj.optString("closingLine", ""),
                        isRead = obj.optBoolean("isRead", false),
                        isPreview = false,
                    )
                )
            }
            val fallbackTotalSec = maxOf(
                list.maxOfOrNull { it.cumulativeTotalRestSeconds } ?: 0L,
                list.sumOf { it.restDurationSeconds },
            )
            val totalRestSec = root.optLong("totalRestSeconds", fallbackTotalSec).coerceAtLeast(fallbackTotalSec)
            val dailyObj = root.optJSONObject("dailyWalkCounts")
            val parsedDailyCounts = mutableMapOf<LocalDate, Int>()
            if (dailyObj != null) {
                val keys = dailyObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val parsedDate = runCatching { LocalDate.parse(key) }.getOrNull()
                    val cnt = dailyObj.optInt(key, 0).coerceAtLeast(0)
                    if (parsedDate != null && cnt > 0) {
                        parsedDailyCounts[parsedDate] = cnt
                    }
                }
            }
            val compacted = deduplicateByTheme(list)
            val effectiveCount = maxOf(totalCount, list.size)
            StoredSnapshot(compacted, effectiveCount, totalRestSec, parsedDailyCounts)
        }.getOrElse { StoredSnapshot(emptyList(), 0, 0L) }
    }

    private fun writeToFile(
        context: Context,
        items: List<WalkPostcardEntry>,
        totalCount: Int,
        totalRestSeconds: Long,
        dailyCounts: Map<LocalDate, Int>,
    ) {
        val file = storeFile(context)
        val root = JSONObject().apply {
            put("version", 3)
            put("totalWalkCount", totalCount)
            put("totalRestSeconds", totalRestSeconds)
            val dailyJson = JSONObject()
            dailyCounts.forEach { (d, cnt) ->
                if (cnt > 0) dailyJson.put(d.toString(), cnt)
            }
            put("dailyWalkCounts", dailyJson)
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("courseThemeId", item.courseTheme.id)
                        put("date", item.date.toString())
                        put("deliveredAtMs", item.deliveredAtMs)
                        put("restDurationSeconds", item.restDurationSeconds)
                        put("dailyTotalRestSeconds", item.dailyTotalRestSeconds)
                        put("cumulativeTotalRestSeconds", item.cumulativeTotalRestSeconds)
                        put("walkCountNumber", item.walkCountNumber)
                        put("headline", item.headline)
                        put("walkDiaryNote", item.walkDiaryNote)
                        put("comfortLetterBody", item.comfortLetterBody)
                        put("closingLine", item.closingLine)
                        put("isRead", item.isRead)
                    }
                )
            }
            put("postcards", arr)
        }
        val atomic = AtomicFile(file)
        val out = atomic.startWrite()
        try {
            out.write(root.toString().toByteArray(Charsets.UTF_8))
            atomic.finishWrite(out)
        } catch (t: Throwable) {
            atomic.failWrite(out)
            throw t
        }
    }
}
