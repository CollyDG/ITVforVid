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
    val description: String,
    val writing: Boolean = false,
    val calling: Boolean = false
) {
    val bedtimeOffset get() = SleepWakeCyclePolicy.circularMinuteDiff(clock.hour * 60 + clock.minute, 0)
    val shortsMinutes get() = if (target == FilmTarget.SHORTS) watchMinutes else 0
    val reelsMinutes get() = if (target == FilmTarget.REELS) watchMinutes else 0
}

internal val filmingPresets: List<FilmPreset> = buildList {
    val afterDinner = FilmPreset("저녁 먹고 소파에서 릴스를 넘기다 보니 27분", FilmPresetGroup.NORMAL, CharacterIntensity.NORMAL,
        FilmTarget.REELS, LocalTime.of(20, 45), watchMinutes = 27, averageMinutes = 12, returns = 0,
        swipesPerMinute = 8, totalSwipes = 45, lux = 100, brightness = 135,
        description = "저녁 먹고 소파에서 릴스를 넘기다 보니 27분이 지났습니다.")
    val lateNight = FilmPreset("내일 수업인데 침대에서 하나만 더", FilmPresetGroup.STRONG, CharacterIntensity.STRONG,
        FilmTarget.SHORTS, LocalTime.of(0, 45), watchMinutes = 40, averageMinutes = 12, returns = 0,
        swipesPerMinute = 13, totalSwipes = 95, lux = 2, brightness = 160,
        description = "잘 시간을 45분 넘긴 새벽 0시 45분, 침대에서 쇼츠를 40분째 보고 있습니다.")
    val weekend = FilmPreset("주말 오후 소파에서 릴스를 계속 넘기기", FilmPresetGroup.STRONG, CharacterIntensity.STRONG,
        FilmTarget.REELS, LocalTime.of(16, 25), watchMinutes = 38, averageMinutes = 12, returns = 0,
        swipesPerMinute = 9, totalSwipes = 65, lux = 260, brightness = 170,
        description = "주말 오후 소파에서 릴스를 넘기다 보니 38분이 지났습니다.")
    add(FilmPreset("점심 먹고 남은 쉬는 시간에 쇼츠", FilmPresetGroup.GENTLE, CharacterIntensity.GENTLE,
        FilmTarget.SHORTS, LocalTime.of(12, 50), watchMinutes = 18, averageMinutes = 10, returns = 0,
        swipesPerMinute = 4, totalSwipes = 24, lux = 350, brightness = 160,
        description = "점심 먹고 남은 쉬는 시간에 쇼츠를 18분째 보고 있습니다."))
    add(FilmPreset("집에 가는 버스에서 릴스 둘러보기", FilmPresetGroup.GENTLE, CharacterIntensity.GENTLE,
        FilmTarget.REELS, LocalTime.of(18, 40), watchMinutes = 20, averageMinutes = 12, returns = 0,
        swipesPerMinute = 5, totalSwipes = 28, lux = 120, brightness = 125,
        description = "집에 가는 버스에서 릴스를 보다 보니 20분이 지났습니다."))
    add(FilmPreset("취침 알람을 맞춘 뒤 동물 쇼츠", FilmPresetGroup.GENTLE, CharacterIntensity.GENTLE,
        FilmTarget.SHORTS, LocalTime.of(23, 35), watchMinutes = 16, averageMinutes = 12, returns = 0,
        swipesPerMinute = 4, totalSwipes = 20, lux = 3, brightness = 95,
        description = "잠들기 전 불을 끄고 동물 쇼츠를 16분째 보고 있습니다."))
    add(afterDinner)
    add(FilmPreset("도서관 휴식 중 과제 알림을 잠깐 확인하고 다시 쇼츠", FilmPresetGroup.NORMAL, CharacterIntensity.NORMAL,
        FilmTarget.SHORTS, LocalTime.of(15, 30), watchMinutes = 24, averageMinutes = 10, returns = 2,
        swipesPerMinute = 8, totalSwipes = 38, lux = 300, brightness = 165,
        description = "도서관에서 쉬며 쇼츠를 24분 봤고, 최근 10분 동안 과제 알림을 확인한 뒤 두 번 돌아왔습니다."))
    add(FilmPreset("귀가 지하철에서 경기 하이라이트", FilmPresetGroup.NORMAL, CharacterIntensity.NORMAL,
        FilmTarget.SHORTS, LocalTime.of(19, 10), watchMinutes = 25, averageMinutes = 15, returns = 0,
        swipesPerMinute = 7, totalSwipes = 35, lux = 180, brightness = 140,
        description = "지하철에서 경기 하이라이트가 끝난 뒤에도 추천 쇼츠를 계속 봐서 25분이 지났습니다."))
    add(lateNight)
    add(FilmPreset("저녁에 친구와 채팅하며 릴스 주고받기", FilmPresetGroup.STRONG, CharacterIntensity.STRONG,
        FilmTarget.REELS, LocalTime.of(21, 40), watchMinutes = 32, averageMinutes = 10, returns = 2,
        swipesPerMinute = 9, totalSwipes = 55, lux = 100, brightness = 130,
        description = "친구가 보낸 릴스를 열었다가 답장을 마친 뒤에도 계속 봐서 32분이 지났습니다."))
    add(weekend)
    add(FilmPreset("점심 약속에서 친구가 보낸 쇼츠만 확인", FilmPresetGroup.NONE, CharacterIntensity.GENTLE,
        FilmTarget.SHORTS, LocalTime.of(13, 5), watchMinutes = 3, averageMinutes = 12, returns = 0,
        swipesPerMinute = 2, totalSwipes = 4, lux = 350, brightness = 160,
        description = "점심 약속 장소에서 친구가 보낸 쇼츠를 3분간 봤습니다."))
    add(afterDinner.copy(title = "같은 릴스를 보다가 댓글을 쓰는 중", group = FilmPresetGroup.NONE,
        description = "저녁에 소파에서 릴스를 27분 보다가 댓글을 쓰기 시작했습니다.", writing = true))
    add(weekend.copy(title = "주말에 릴스를 보던 중 걸려 온 전화 받기", group = FilmPresetGroup.NONE,
        description = "주말 오후 릴스를 38분 보던 중 전화가 와서 통화 중입니다.", calling = true))
}
