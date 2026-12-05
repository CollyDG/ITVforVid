package com.example.itv.presentation.jev

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal data class FilmSceneValues(
    val minutes: CategoryMinutesInput,
    val lux: Int = 35,
    val brightness: Int = 120,
    val bedtimeOffset: Int = -180,
    val average: Int = 0,
    val swipesPerMinute: Int = 0,
    val swipes: Int = 0,
    val reentries: Int = 0,
    val longformChain: Int = 0
) {
    fun summary(): String = buildList {
        add(minutes.activeCategories().joinToString(" · ") { "${it.label} ${minutes.minutesOf(it)}분" })
        val time = if (bedtimeOffset < 0) "취침 ${-bedtimeOffset}분 전" else "취침 ${bedtimeOffset}분 후"
        add("$time · 주변 ${lux}lx · 화면 밝기 $brightness")
        if (average > 0) add("평소 세션 ${average}분")
        if (swipesPerMinute > 0) add("최근 1분 스와이프 ${swipesPerMinute}회")
        if (swipes > 0) add("누적 스와이프 ${swipes}회")
        if (reentries > 0) add("최근 10분 재진입 ${reentries}회")
        if (longformChain > 0) add("롱폼 연속 ${longformChain}편")
    }.joinToString("\n")
}

internal data class FilmScene(val title: String, val description: String, val values: FilmSceneValues)

internal object FilmSceneCatalog {
    private val lunch = FilmSceneValues(CategoryMinutesInput(youtubeShorts = 20), lux = 150, brightness = 130)
    private val commute = FilmSceneValues(CategoryMinutesInput(instaReels = 22), swipesPerMinute = 15, swipes = 60)
    private val study = FilmSceneValues(CategoryMinutesInput(youtubeShorts = 20), reentries = 3)
    private val cafe = FilmSceneValues(CategoryMinutesInput(youtubeShorts = 10, feedSns = 20, webGeneral = 15),
        lux = 18, brightness = 140, bedtimeOffset = 15, swipesPerMinute = 13)
    private val sofa = FilmSceneValues(CategoryMinutesInput(youtubeLongform = 36),
        lux = 12, brightness = 130, bedtimeOffset = -30, longformChain = 3)

    val groups = listOf(
        "약한 사전 안내" to listOf(
            FilmScene("불 꺼진 거실", "저녁에 거실 불을 끄고 밝은 화면으로 릴스를 넘깁니다.",
                FilmSceneValues(CategoryMinutesInput(instaReels = 3), lux = 2, brightness = 210)),
            FilmScene("화면을 낮춘 쇼츠", "같은 거실에서 화면 밝기를 낮추고 쇼츠를 더 오래 봅니다.",
                FilmSceneValues(CategoryMinutesInput(youtubeShorts = 6), lux = 2, brightness = 60)),
            FilmScene("잠들기 전 독서등", "잠들기 30분 전, 독서등을 켠 채 침대에서 릴스를 봅니다.",
                FilmSceneValues(CategoryMinutesInput(instaReels = 5), brightness = 130, bedtimeOffset = -30)),
            FilmScene("취침 후 한 편 더", "잠들 시간이 지났는데도 불 켜진 방에서 쇼츠를 한 편 더 넘깁니다.",
                FilmSceneValues(CategoryMinutesInput(youtubeShorts = 4), lux = 150, brightness = 130, bedtimeOffset = 15)),
            FilmScene("한밤중 침대", "불 꺼진 침대에서 평소보다 오래 릴스를 보고 있습니다.",
                FilmSceneValues(CategoryMinutesInput(instaReels = 22), lux = 3, brightness = 80,
                    bedtimeOffset = 35, average = 15, swipes = 28))
        ),
        "일반 휴식 제안" to listOf(
            FilmScene("점심시간 쇼츠", "점심을 먹으며 쇼츠 하나만 보려다 20분째 넘기고 있습니다.", lunch),
            FilmScene("퇴근길 릴스", "퇴근길 지하철에서 릴스를 빠르게 넘깁니다. 최근 1분 동안 15번 스와이프했습니다.", commute),
            FilmScene("공부 중 재진입", "공부하다가 쇼츠를 닫지만 몇 분 뒤 다시 엽니다. 최근 10분 동안 세 번 돌아왔습니다.", study),
            FilmScene("카페에서 앱 전환", "친구를 기다리며 웹 검색과 피드를 오가다가 쇼츠까지 이어 봅니다.", cafe),
            FilmScene("소파에서 예능", "소파에서 예능 세 편을 36분간 이어 봅니다. 촬영 버튼을 누르면 이 시청 기록을 갖고 쇼츠나 릴스로 넘어갑니다.", sofa)
        ),
        "강한 휴식 제안" to listOf(
            FilmScene("점심시간에 두 번 미룸", "쇼츠를 계속 보며 앞선 일반 휴식 제안 두 번에 모두 ‘나중에’를 누르는 장면입니다.", lunch),
            FilmScene("퇴근길에 두 번 무응답", "버스에서 릴스를 넘기며 앞선 일반 제안 두 번 모두 응답 시간이 지나도록 둡니다.", commute),
            FilmScene("공부 중 미룸·무응답", "첫 일반 제안은 ‘나중에’로 미루고 두 번째에는 응답하지 않은 뒤 다시 쇼츠를 엽니다.", study),
            FilmScene("앱을 옮기며 두 번 미룸", "웹과 피드를 오가며 일반 제안을 두 번 미룬 뒤 쇼츠로 돌아옵니다.", cafe),
            FilmScene("예능을 보며 무응답·미룸", "예능을 보던 중 첫 일반 제안에는 응답하지 않고 두 번째에는 ‘나중에’를 누릅니다. 다음 컷은 쇼츠나 릴스로 이어집니다.", sofa)
        )
    )
}

@Composable
internal fun FilmScenePresets(onApply: (FilmSceneValues) -> Unit) {
    var openedTitle by rememberSaveable { mutableStateOf<String?>(null) }
    TestSection("촬영 상황 프리셋") {
        FilmSceneCatalog.groups.forEach { (group, scenes) ->
            Text(group, style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                scenes.forEach { scene ->
                    AssistChip(onClick = { openedTitle = scene.title }, label = { Text(scene.title) })
                }
            }
        }
    }
    FilmSceneCatalog.groups.forEach { (group, scenes) ->
        val scene = scenes.firstOrNull { it.title == openedTitle } ?: return@forEach
        AlertDialog(
            onDismissRequest = { openedTitle = null },
            title = { Text(scene.title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(scene.description)
                    Text(scene.values.summary(), style = MaterialTheme.typography.bodyMedium)
                    if (group == "강한 휴식 제안") {
                        Text("앞선 일반 제안 두 번에 ‘나중에’를 누르거나 응답 시간이 지나도록 둔 뒤, 다음 제안이 기준을 넘으면 강한 개입이 표시됩니다.")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { onApply(scene.values); openedTitle = null }) { Text("이 상황 적용") } },
            dismissButton = { TextButton(onClick = { openedTitle = null }) { Text("닫기") } }
        )
    }
}
