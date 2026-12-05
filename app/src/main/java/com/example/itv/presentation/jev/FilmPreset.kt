package com.example.itv.presentation.jev

import com.example.itv.domain.coaching.CharacterIntensity
import com.example.itv.domain.sleep.SleepWakeCyclePolicy
import java.time.LocalTime

internal enum class FilmPresetGroup(val label: String) {
    GENTLE("약한 개입"), NORMAL("일반 개입"), STRONG("강한 개입"), NONE("미개입")
}

internal data class FilmPreset(
    val title: String,
    val group: FilmPresetGroup,
    val intensity: CharacterIntensity,
    val target: FilmTarget,
    val clock: LocalTime,
    val watchMinutes: Int,
    val averageMinutes: Int,
    val returns: Int,
    val swipesPerMinute: Int,
    val totalSwipes: Int,
    val lux: Int,
    val brightness: Int,
    val writing: Boolean = false,
    val calling: Boolean = false
) {
    val bedtimeOffset get() = SleepWakeCyclePolicy.circularMinuteDiff(clock.hour * 60 + clock.minute, 0)
    val shortsMinutes get() = if (target == FilmTarget.SHORTS) watchMinutes else 0
    val reelsMinutes get() = if (target == FilmTarget.REELS) watchMinutes else 0
}

internal val filmingPresets: List<FilmPreset> = buildList {
    val afterDinner = FilmPreset("설거지 전 소파에서 릴스", FilmPresetGroup.NORMAL, CharacterIntensity.NORMAL,
        FilmTarget.REELS, LocalTime.of(20, 45), watchMinutes = 27, averageMinutes = 12, returns = 0,
        swipesPerMinute = 8, totalSwipes = 45, lux = 100, brightness = 135)
    val lateNight = FilmPreset("내일 수업인데 침대에서 하나만 더", FilmPresetGroup.STRONG, CharacterIntensity.STRONG,
        FilmTarget.SHORTS, LocalTime.of(0, 45), watchMinutes = 40, averageMinutes = 12, returns = 0,
        swipesPerMinute = 13, totalSwipes = 95, lux = 2, brightness = 160)
    add(FilmPreset("학식 먹고 친구를 기다리는 점심시간", FilmPresetGroup.GENTLE, CharacterIntensity.GENTLE,
        FilmTarget.SHORTS, LocalTime.of(12, 50), watchMinutes = 18, averageMinutes = 10, returns = 0,
        swipesPerMinute = 4, totalSwipes = 24, lux = 350, brightness = 160))
    add(FilmPreset("퇴근 버스에서 주말 식당 찾기", FilmPresetGroup.GENTLE, CharacterIntensity.GENTLE,
        FilmTarget.REELS, LocalTime.of(18, 40), watchMinutes = 20, averageMinutes = 12, returns = 0,
        swipesPerMinute = 5, totalSwipes = 28, lux = 120, brightness = 125))
    add(FilmPreset("취침 알람을 맞춘 뒤 동물 쇼츠", FilmPresetGroup.GENTLE, CharacterIntensity.GENTLE,
        FilmTarget.SHORTS, LocalTime.of(23, 35), watchMinutes = 16, averageMinutes = 12, returns = 0,
        swipesPerMinute = 4, totalSwipes = 20, lux = 3, brightness = 95))
    add(afterDinner)
    add(FilmPreset("도서관 과제 중 쇼츠에 재진입", FilmPresetGroup.NORMAL, CharacterIntensity.NORMAL,
        FilmTarget.SHORTS, LocalTime.of(15, 30), watchMinutes = 24, averageMinutes = 10, returns = 2,
        swipesPerMinute = 8, totalSwipes = 38, lux = 300, brightness = 165))
    add(FilmPreset("귀가 지하철에서 경기 하이라이트", FilmPresetGroup.NORMAL, CharacterIntensity.NORMAL,
        FilmTarget.SHORTS, LocalTime.of(19, 10), watchMinutes = 25, averageMinutes = 15, returns = 0,
        swipesPerMinute = 7, totalSwipes = 35, lux = 180, brightness = 140))
    add(lateNight)
    add(FilmPreset("여행 전날 단체 채팅방 릴스에 재진입", FilmPresetGroup.STRONG, CharacterIntensity.STRONG,
        FilmTarget.REELS, LocalTime.of(0, 20), watchMinutes = 35, averageMinutes = 10, returns = 3,
        swipesPerMinute = 12, totalSwipes = 78, lux = 3, brightness = 110))
    add(FilmPreset("주말 외출 전 코디를 찾다가 50분", FilmPresetGroup.STRONG, CharacterIntensity.STRONG,
        FilmTarget.REELS, LocalTime.of(16, 25), watchMinutes = 50, averageMinutes = 12, returns = 0,
        swipesPerMinute = 14, totalSwipes = 115, lux = 260, brightness = 170))
    add(FilmPreset("점심 약속에서 친구가 보낸 쇼츠만 확인", FilmPresetGroup.NONE, CharacterIntensity.GENTLE,
        FilmTarget.SHORTS, LocalTime.of(13, 5), watchMinutes = 3, averageMinutes = 12, returns = 0,
        swipesPerMinute = 2, totalSwipes = 4, lux = 350, brightness = 160))
    add(afterDinner.copy(title = "같은 저녁 릴스에 레시피 댓글 작성", group = FilmPresetGroup.NONE, writing = true))
    add(lateNight.copy(title = "같은 심야 쇼츠를 보며 가족과 통화", group = FilmPresetGroup.NONE, calling = true))
}
