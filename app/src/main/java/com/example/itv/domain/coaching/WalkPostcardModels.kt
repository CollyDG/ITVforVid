package com.example.itv.domain.coaching

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * 우편함 '개인' 탭 내부의 2분할 서브 탭.
 */
internal enum class PersonalMailboxSubTab(val label: String, val emoji: String) {
    COACH_LETTER("코치 편지", "✉️"),
    WALK_POSTCARD("산책 일지 · 엽서", "🐾"),
}

/**
 * 강아지 산책 일지 & 위로 엽서에 담기는 산책 코스 테마.
 * - 스탬프 테두리는 '스트릭' 전용, 산책 코스 엽서는 '누적 휴식 완료 횟수' 전용으로 역할을 분리합니다.
 */
enum class WalkCourseTheme(
    val id: String,
    val title: String,
    val shortTitle: String,
    val emoji: String,
    val locationTag: String,
    val subtitle: String,
    val requiredRestCount: Int,
) {
    NEIGHBORHOOD_CHERRY_PARK(
        id = "neighborhood_cherry_park",
        title = "동네 벚꽃 공원",
        shortTitle = "벚꽃 공원",
        emoji = "🌸",
        locationTag = "봄바람 벚꽃길",
        subtitle = "연분홍 벚꽃잎이 흩날리는 포근한 동네 공원 산책로",
        requiredRestCount = 0,
    ),
    HAN_RIVER_SUNSET(
        id = "han_river_sunset",
        title = "한강 노을 산책로",
        shortTitle = "한강 노을",
        emoji = "🌅",
        locationTag = "노을빛 강변길",
        subtitle = "주황빛 노을이 강물 위로 반짝이는 저녁 강변 산책로",
        requiredRestCount = 10,
    ),
    FOREST_PINE_TRAIL(
        id = "forest_pine_trail",
        title = "고요한 숲속 오솔길",
        shortTitle = "숲속 오솔길",
        emoji = "🌲",
        locationTag = "초록 피톤치드 숲",
        subtitle = "초록 나뭇잎 사이로 햇살이 스며드는 차분한 숲길",
        requiredRestCount = 25,
    ),
    STARRY_SEASIDE_PIER(
        id = "starry_seaside_pier",
        title = "별빛 밤바다 방파제",
        shortTitle = "밤바다 등대",
        emoji = "🌊",
        locationTag = "등대빛 밤바다",
        subtitle = "잔잔한 파도 소리와 등대 불빛이 반기는 별빛 해변길",
        requiredRestCount = 50,
    ),
    SNOWY_VILLAGE_PATH(
        id = "snowy_village_path",
        title = "하얀 눈꽃 마을길",
        shortTitle = "눈꽃 마을길",
        emoji = "❄️",
        locationTag = "포근한 겨울 마을",
        subtitle = "따뜻한 가로등 아래 소복이 눈이 쌓인 고요한 마을길",
        requiredRestCount = 100,
    );

    companion object {
        val DEFAULT: WalkCourseTheme = NEIGHBORHOOD_CHERRY_PARK

        fun fromId(id: String?): WalkCourseTheme =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * 휴식을 마친 뒤 강아지가 산책 다녀와 우편함에 넣어둔 산책 일지 + 위로·힐링 엽서.
 */
internal data class WalkPostcardEntry(
    val id: String,
    val courseTheme: WalkCourseTheme,
    val date: LocalDate,
    val deliveredAtMs: Long,
    val restDurationSeconds: Long,
    val dailyTotalRestSeconds: Long,
    val cumulativeTotalRestSeconds: Long = dailyTotalRestSeconds,
    val walkCountNumber: Int,
    val headline: String,
    val walkDiaryNote: String,
    val comfortLetterBody: String,
    val closingLine: String,
    val isRead: Boolean = false,
    val isPreview: Boolean = false,
)

/**
 * 산책 코스 테마 해금 및 추천 코스 선택 정책 (오직 누적 휴식 완료 횟수 기준).
 */
object WalkCoursePolicy {

    fun isUnlocked(
        theme: WalkCourseTheme,
        totalRestCount: Int,
    ): Boolean {
        val safeRests = totalRestCount.coerceAtLeast(0)
        return theme.requiredRestCount <= 0 || safeRests >= theme.requiredRestCount
    }

    fun unlockedThemes(totalRestCount: Int): List<WalkCourseTheme> =
        WalkCourseTheme.entries.filter { isUnlocked(it, totalRestCount) }

    fun nextLockedTheme(totalRestCount: Int): WalkCourseTheme? =
        WalkCourseTheme.entries.firstOrNull { !isUnlocked(it, totalRestCount) }

    fun remainingRestsFor(theme: WalkCourseTheme, totalRestCount: Int): Int =
        (theme.requiredRestCount - totalRestCount.coerceAtLeast(0)).coerceAtLeast(0)

    fun unlockConditionLabel(theme: WalkCourseTheme): String {
        if (theme.requiredRestCount <= 0) return "기본 코스"
        return "누적 휴식 ${theme.requiredRestCount}회"
    }

    /**
     * 이번 누적 휴식 횟수에 도달하면서 새로 해금된(아직 엽서를 받지 않은) 산책 코스 목록을 반환합니다.
     * - 휴식 횟수가 0회 이하이면 아직 산책을 시작하지 않았으므로 빈 목록을 반환합니다.
     * - 엽서는 매 산책마다가 아니라 산책 코스가 새로 해금될 때만 발행됩니다.
     */
    fun newlyUnlockedThemes(
        totalRestCount: Int,
        ownedThemeIds: Set<String> = emptySet(),
    ): List<WalkCourseTheme> {
        if (totalRestCount <= 0) return emptyList()
        return unlockedThemes(totalRestCount).filter { it.id !in ownedThemeIds }
    }

    /**
     * 새로 해금된 코스가 있다면 우선적으로 소개하고, 아니면 해금된 코스들을 휴식 회차에 따라 순환합니다.
     */
    fun pickCourseForWalk(
        restCountNumber: Int,
        visitedThemeIds: Set<String> = emptySet(),
    ): WalkCourseTheme {
        val unlocked = unlockedThemes(restCountNumber)
        if (unlocked.isEmpty()) return WalkCourseTheme.DEFAULT
        val unvisited = unlocked.firstOrNull { it.id !in visitedThemeIds }
        if (unvisited != null) return unvisited
        val index = (restCountNumber - 1).coerceAtLeast(0) % unlocked.size
        return unlocked[index]
    }
}

/**
 * 산책 코스 엽서가 해금되는 시점에 지금까지 누적 합산된 휴식 시간과 횟수를 바탕으로
 * 산책의 리프레쉬·힐링과 따뜻한 위로를 담은 강아지 산책 일지 + 편지/엽서를 생성합니다.
 */
internal object WalkPostcardGenerator {

    fun formatRestDurationKo(seconds: Long): String {
        val safe = seconds.coerceAtLeast(1L)
        val hours = safe / 3600L
        val mins = (safe % 3600L) / 60L
        val remSec = safe % 60L
        return when {
            hours > 0L && mins == 0L -> "${hours}시간"
            hours > 0L -> "${hours}시간 ${mins}분"
            mins <= 0L -> "${safe}초"
            remSec == 0L -> "${mins}분"
            mins >= 10L -> "${mins}분"
            else -> "${mins}분 ${remSec}초"
        }
    }

    fun buildPostcard(
        id: String,
        courseTheme: WalkCourseTheme,
        date: LocalDate,
        deliveredAtMs: Long,
        restDurationSeconds: Long,
        dailyTotalRestSeconds: Long,
        cumulativeTotalRestSeconds: Long = dailyTotalRestSeconds,
        walkCountNumber: Int,
        isRead: Boolean = false,
        isPreview: Boolean = false,
    ): WalkPostcardEntry {
        val safeRest = restDurationSeconds.coerceAtLeast(1L)
        val safeDailyTotal = dailyTotalRestSeconds.coerceAtLeast(safeRest)
        val safeCumulativeTotal = cumulativeTotalRestSeconds.coerceAtLeast(safeDailyTotal)
        val safeWalkCount = walkCountNumber.coerceAtLeast(1)

        val cumulativeLabel = formatRestDurationKo(safeCumulativeTotal)
        val hour = runCatching {
            Instant.ofEpochMilli(deliveredAtMs).atZone(ZoneId.systemDefault()).toLocalTime().hour
        }.getOrElse { LocalTime.now().hour }

        val timeGreeting = when (hour) {
            in 5..10 -> "상쾌한 아침 공기 속에서"
            in 11..16 -> "바쁘게 흘러가는 낮 시간 중에"
            in 17..21 -> "하루의 열기가 가라앉는 저녁에"
            else -> "세상이 고요히 잠든 밤에"
        }

        val headline = when (courseTheme) {
            WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK ->
                "총 ${cumulativeLabel}의 첫 산책 쉼표, 봄바람처럼 가벼워졌길"
            WalkCourseTheme.HAN_RIVER_SUNSET ->
                "누적 ${cumulativeLabel}의 휴식, 한강 노을처럼 따뜻해요"
            WalkCourseTheme.FOREST_PINE_TRAIL ->
                "누적 ${cumulativeLabel}의 숨 고르기, 숲속 공기처럼 맑아졌어요"
            WalkCourseTheme.STARRY_SEASIDE_PIER ->
                "누적 ${cumulativeLabel} 동안 쌓아온 고요한 밤바다의 위로"
            WalkCourseTheme.SNOWY_VILLAGE_PATH ->
                "총 ${cumulativeLabel}의 포근한 휴식, 눈꽃처럼 쌓였어요"
        }

        val walkDiaryNote = when (courseTheme) {
            WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK ->
                "당신이 화면을 내려놓고 총 ${cumulativeLabel} 동안 눈을 쉬게 해준 덕분에, 연분홍 꽃잎이 흩날리는 동네 벚꽃 공원 산책 코스가 열렸어요. 코끝을 스치는 선선한 봄바람과 부드러운 햇살 덕분에 머릿속까지 맑게 환기되는 기분이 들었답니다."
            WalkCourseTheme.HAN_RIVER_SUNSET ->
                "${safeWalkCount}번의 휴식을 모아 총 ${cumulativeLabel} 동안 휴대폰을 내려놓아 준 덕분에 주황빛 노을이 물든 한강 산책로가 해금됐어요. 탁 트인 강물 위로 반짝이는 윤슬과 시원한 강바람을 맞으며 그 산뜻한 해방감을 이 엽서에 고스란히 담아 왔어요."
            WalkCourseTheme.FOREST_PINE_TRAIL ->
                "지금까지 ${safeWalkCount}번에 걸쳐 총 ${cumulativeLabel} 동안 온전히 쉬어간 발걸음이 모여 피톤치드 향이 은은한 숲속 오솔길에 도착했어요. 초록 나뭇잎 사이로 내려오는 햇살과 바스락거리는 흙길 소리가 지친 눈과 어깨를 포근하게 풀어주는 듯했어요."
            WalkCourseTheme.STARRY_SEASIDE_PIER ->
                "${safeWalkCount}번의 휴식, 총 ${cumulativeLabel}의 쉼표가 차곡차곡 쌓여 별빛이 가득 내려앉은 밤바다 방파제가 열렸어요. 잔잔하게 밀려왔다 사라지는 파도 소리와 시원한 밤공기가 하루 동안 엉켜 있던 생각들을 부드럽게 씻어내 주었어요."
            WalkCourseTheme.SNOWY_VILLAGE_PATH ->
                "어느새 ${safeWalkCount}번의 휴식과 총 ${cumulativeLabel}의 소중한 시간이 모여 하얀 눈꽃 마을길까지 함께 걸어왔어요. 차갑지만 맑은 겨울 공기와 따뜻한 가로등 불빛이 어우러져 마음 깊은 곳까지 차분히 힐링되는 산책이었어요."
        }

        val restAccumulationSentence = buildString {
            if (safeWalkCount > 1) {
                append("${timeGreeting} 새로운 산책 엽서 '${courseTheme.title}'가 해금됐어요! 지금까지 ${safeWalkCount}번의 휴식을 차곡차곡 모아 총 ${cumulativeLabel} 동안 내 눈과 마음을 지켜주셨어요.")
            } else {
                append("${timeGreeting} 첫 번째 산책 엽서 '${courseTheme.title}'가 해금됐어요! 화면을 내려놓고 총 ${cumulativeLabel} 동안 스스로에게 선물한 이 소중한 쉼표가 건강한 리프레쉬의 첫걸음이 될 거예요.")
            }
        }

        val comfortAndHealingParagraph = when (courseTheme) {
            WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK ->
                "쉴 틈 없이 쏟아지는 화면 속에서 잠깐 멈춰 선다는 게 생각보다 큰 용기라는 걸 알아요. 잠시 시선을 멀리 두고 숨을 깊게 들이마신 이 ${cumulativeLabel}의 시간이 벚꽃잎 스치는 바람처럼 당신의 하루를 한결 산뜻하게 리프레쉬해 줬으면 좋겠어요. 오늘도 애쓰느라 참 고생 많았어요."
            WalkCourseTheme.HAN_RIVER_SUNSET ->
                "해가 저무는 강변을 바라보면 복잡하던 고민도 잠시 작아지곤 하죠. 지금까지 차곡차곡 모아온 총 ${cumulativeLabel}의 휴식이 노을빛처럼 당신의 지친 하루를 따뜻하게 감싸주고 있어요. 누구보다 열심히 버텨온 오늘, 이제는 어깨의 힘을 조금 내려놓아도 괜찮아요. 정말 수고 많았어요."
            WalkCourseTheme.FOREST_PINE_TRAIL ->
                "바쁜 일상 속에서 누적 ${cumulativeLabel}이나 스스로를 돌볼 줄 아는 당신은 이미 충분히 잘 해내고 있어요. 숲길을 걷고 나면 머리가 맑아지듯, 그동안 차곡차곡 쌓아온 휴식이 당신의 눈과 마음에 잔잔한 힐링과 여유를 채워주길 바라요. 완벽하지 않아도 괜찮아요, 오늘도 여기까지 오느라 고생 많았어요."
            WalkCourseTheme.STARRY_SEASIDE_PIER ->
                "총 ${cumulativeLabel}이라는 시간 동안 화면 대신 나 자신을 선택해 온 발걸음이 별빛처럼 반짝여요. 파도 소리가 마음을 고요하게 다독여 주듯, 지치고 무거웠던 감정들도 잠시 내려놓고 포근히 숨을 고르는 밤이 되었으면 해요. 오늘 하루도 묵묵히 버텨내느라 정말 고생 많았어요."
            WalkCourseTheme.SNOWY_VILLAGE_PATH ->
                "${safeWalkCount}번의 휴식, 그리고 총 ${cumulativeLabel}의 쉼표가 하얀 눈처럼 포근하게 쌓였네요. 바쁘고 치열한 날들 속에서도 나를 아끼는 이 다정한 습관이 당신을 언제나 다시 일으켜 세워줄 거예요. 따뜻한 차 한 잔 마시듯 마음을 푹 놓고 온전히 힐링해요. 오늘도 정말 고생 많았어요."
        }

        val comfortLetterBody = "$restAccumulationSentence\n\n$comfortAndHealingParagraph"

        val closingLine = when (courseTheme) {
            WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK ->
                "잠시 쉬어간 만큼 남은 시간은 바람처럼 가벼울 거예요. 다음 엽서가 열릴 때까지 차근차근 같이 쉬어가요! 🐾"
            WalkCourseTheme.HAN_RIVER_SUNSET ->
                "노을빛 강바람처럼 기분 좋은 여운이 남길 바라요. 다음 산책 코스에서 또 반갑게 인사할게요. 🐾"
            WalkCourseTheme.FOREST_PINE_TRAIL ->
                "머리가 복잡해질 때면 언제든 저를 불러주세요. 맑은 숲속 바람처럼 곁에서 기다릴게요. 🐾"
            WalkCourseTheme.STARRY_SEASIDE_PIER ->
                "오늘 밤은 마음 편히 푹 쉬어요. 밤바다 등대처럼 늘 당신 편에서 응원하고 있을게요. 🐾"
            WalkCourseTheme.SNOWY_VILLAGE_PATH ->
                "모든 산책 엽서를 함께 완성해 줘서 정말 고마워요. 앞으로도 포근한 휴식을 곁에서 응원할게요. 🐾"
        }

        return WalkPostcardEntry(
            id = id,
            courseTheme = courseTheme,
            date = date,
            deliveredAtMs = deliveredAtMs,
            restDurationSeconds = safeRest,
            dailyTotalRestSeconds = safeDailyTotal,
            cumulativeTotalRestSeconds = safeCumulativeTotal,
            walkCountNumber = safeWalkCount,
            headline = headline,
            walkDiaryNote = walkDiaryNote,
            comfortLetterBody = comfortLetterBody,
            closingLine = closingLine,
            isRead = isRead,
            isPreview = isPreview,
        )
    }
}
