package com.example.itv.presentation.jev

import com.example.itv.domain.coaching.CharacterIntensity
import com.example.itv.domain.sleep.SleepWakeCyclePolicy
import java.time.LocalTime

internal enum class FilmPresetGroup(val label: String, val situation: String) {
    GENTLE("약한 개입", "쉬는 시간·이동·취침 전"),
    NORMAL("일반 개입", "이어 보기·재진입"),
    STRONG("강한 개입", "심야·장시간 시청"),
    NONE("미개입", "짧은 시청·댓글·통화")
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
        description = "저녁을 먹고 소파에 앉아 릴스를 켰습니다. 몇 개만 보려고 했는데 추천 영상을 하나씩 넘기다 보니 어느새 27분이 지났습니다.")
    val lateNight = FilmPreset("내일 수업인데 침대에서 하나만 더", FilmPresetGroup.STRONG, CharacterIntensity.STRONG,
        FilmTarget.SHORTS, LocalTime.of(0, 45), watchMinutes = 40, averageMinutes = 12, returns = 0,
        swipesPerMinute = 13, totalSwipes = 95, lux = 2, brightness = 160,
        description = "내일 아침 수업이 있어 자정에 자려고 불을 껐는데, 새벽 0시 45분에도 침대에서 쇼츠를 보고 있습니다. 40분째인 지금은 재미있는 장면을 찾느라 마지막 1분에만 13번을 넘겼습니다.")
    val weekend = FilmPreset("주말 오후 소파에서 릴스를 계속 넘기기", FilmPresetGroup.STRONG, CharacterIntensity.STRONG,
        FilmTarget.REELS, LocalTime.of(16, 25), watchMinutes = 38, averageMinutes = 12, returns = 0,
        swipesPerMinute = 9, totalSwipes = 65, lux = 260, brightness = 170,
        description = "주말 오후 소파에 누워 릴스를 켰습니다. 처음 보고 싶었던 영상은 벌써 끝났는데, 다음에 뭐가 나올지 궁금해 계속 넘기다 보니 38분이 지났습니다.")
    add(FilmPreset("점심 먹고 남은 쉬는 시간에 쇼츠", FilmPresetGroup.GENTLE, CharacterIntensity.GENTLE,
        FilmTarget.SHORTS, LocalTime.of(12, 50), watchMinutes = 18, averageMinutes = 10, returns = 0,
        swipesPerMinute = 4, totalSwipes = 24, lux = 350, brightness = 160,
        description = "점심을 먹고 다음 수업까지 시간이 남아 쇼츠를 켰습니다. 평소에는 10분쯤 보고 폰을 내려놓는데, 오늘은 빈 강의실에서 18분째 보고 있습니다."))
    add(FilmPreset("집에 가는 버스에서 릴스 둘러보기", FilmPresetGroup.GENTLE, CharacterIntensity.GENTLE,
        FilmTarget.REELS, LocalTime.of(18, 40), watchMinutes = 20, averageMinutes = 12, returns = 0,
        swipesPerMinute = 5, totalSwipes = 28, lux = 120, brightness = 125,
        description = "집에 가는 버스에서 자리에 앉아 릴스를 켰습니다. 마음에 드는 영상은 끝까지 보고 다음 영상으로 넘기다 보니, 내릴 정류장을 기다리는 동안 20분이 지났습니다."))
    add(FilmPreset("잠들기 전 알람을 맞추고 쇼츠 보기", FilmPresetGroup.GENTLE, CharacterIntensity.GENTLE,
        FilmTarget.SHORTS, LocalTime.of(23, 35), watchMinutes = 16, averageMinutes = 12, returns = 0,
        swipesPerMinute = 4, totalSwipes = 20, lux = 3, brightness = 95,
        description = "침대에서 내일 아침 알람을 맞추고 불을 끈 뒤, 잠깐 쇼츠를 켰습니다. 16분째 영상을 보고 있는 지금은 밤 11시 35분으로, 평소 잘 시간까지 25분 남았습니다."))
    add(afterDinner)
    add(FilmPreset("도서관 휴식 중 과제 알림을 잠깐 확인하고 다시 쇼츠", FilmPresetGroup.NORMAL, CharacterIntensity.NORMAL,
        FilmTarget.SHORTS, LocalTime.of(15, 30), watchMinutes = 24, averageMinutes = 10, returns = 2,
        swipesPerMinute = 8, totalSwipes = 38, lux = 300, brightness = 165,
        description = "도서관에서 공부하다 잠시 쉬려고 쇼츠를 켜서 지금까지 24분 봤습니다. 최근 10분 동안 과제 알림이 올 때마다 내용을 잠깐 확인하고 보던 쇼츠로 돌아온 게 두 번입니다."))
    add(FilmPreset("집에 가는 지하철에서 평소보다 오래 쇼츠 보기", FilmPresetGroup.NORMAL, CharacterIntensity.NORMAL,
        FilmTarget.SHORTS, LocalTime.of(19, 10), watchMinutes = 25, averageMinutes = 15, returns = 0,
        swipesPerMinute = 7, totalSwipes = 35, lux = 180, brightness = 140,
        description = "집에 가는 지하철에서 몇 정거장만 볼 생각으로 쇼츠를 켰습니다. 평소에는 15분쯤 보고 끄는데, 오늘은 영상을 하나씩 넘기다 보니 25분이 지났습니다."))
    add(lateNight)
    add(FilmPreset("저녁에 친구와 채팅하며 릴스 주고받기", FilmPresetGroup.STRONG, CharacterIntensity.STRONG,
        FilmTarget.REELS, LocalTime.of(21, 40), watchMinutes = 32, averageMinutes = 10, returns = 2,
        swipesPerMinute = 9, totalSwipes = 55, lux = 100, brightness = 130,
        description = "저녁에 친구가 보낸 릴스를 보다가 메시지가 올 때마다 답장하고 다시 돌아왔습니다. 대화가 끝난 뒤에도 추천 영상을 계속 보고 있어서, 릴스를 본 시간은 모두 32분입니다."))
    add(weekend)
    add(FilmPreset("점심 약속에서 친구가 보낸 쇼츠만 확인", FilmPresetGroup.NONE, CharacterIntensity.GENTLE,
        FilmTarget.SHORTS, LocalTime.of(13, 5), watchMinutes = 3, averageMinutes = 12, returns = 0,
        swipesPerMinute = 2, totalSwipes = 4, lux = 350, brightness = 160,
        description = "점심 약속 장소에 조금 먼저 도착해 친구가 보낸 쇼츠 링크를 열었습니다. 친구를 기다리며 그 영상과 관련 영상 몇 개를 본 시간은 모두 3분입니다."))
    add(afterDinner.copy(title = "같은 릴스를 보다가 댓글을 쓰는 중", group = FilmPresetGroup.NONE,
        description = "저녁을 먹고 소파에서 추천 릴스를 넘겨 본 지 27분이 지났습니다. 방금 본 영상에 한마디 남기려고 댓글 창을 열었고, 지금은 글을 입력하는 중입니다.", writing = true))
    add(weekend.copy(title = "주말에 릴스를 보던 중 걸려 온 전화 받기", group = FilmPresetGroup.NONE,
        description = "주말 오후 소파에서 릴스를 38분째 보던 중 전화가 걸려 왔습니다. 스피커폰으로 전화를 받은 뒤 릴스 화면으로 돌아왔고, 통화는 아직 이어지고 있습니다.", calling = true))
}
