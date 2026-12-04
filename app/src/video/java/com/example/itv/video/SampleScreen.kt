package com.example.itv.video

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.itv.R
import kotlinx.coroutines.delay

private val stride = intArrayOf(R.drawable.itv_gallop_front_00, R.drawable.itv_gallop_front_01,
    R.drawable.itv_gallop_front_02, R.drawable.itv_gallop_front_03, R.drawable.itv_gallop_front_04,
    R.drawable.itv_gallop_front_05, R.drawable.itv_gallop_front_06)

@Composable
internal fun SampleScreen(scene: Scenario, target: Destination, back: () -> Unit) {
    val outcome = remember(scene) { scene.evaluate() }
    var show by rememberSaveable { mutableStateOf(false) }
    var dismissed by rememberSaveable { mutableStateOf(false) }
    var playing by rememberSaveable { mutableStateOf(true) }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(playing) {
        while (playing) { delay(130); frame = (frame + 1) % stride.size }
    }
    LaunchedEffect(outcome, dismissed) {
        if (!dismissed && outcome.cue != null) { delay(1200); show = true }
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
        listOf(Color(0xFF9BCFC3), Color(0xFFFFE9AC), Color(0xFF83AF78))))) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color(0xFFFFEBAC), size.width * .12f, Offset(size.width * .76f, size.height * .25f))
            drawOval(Color(0xFF8EB799), Offset(-size.width * .7f, size.height * .44f), Size(size.width * 2, size.height))
            drawOval(Color(0xFF729C76), Offset(size.width * .28f, size.height * .48f), Size(size.width * 1.5f, size.height))
            drawOval(Color(0xFF345E50), Offset(-size.width * .5f, size.height * .63f), Size(size.width * 2.2f, size.height))
        }
        Image(painterResource(stride[frame]), "산책하는 ITV 강아지", Modifier.align(Alignment.Center).size(180.dp))
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(target.label, Modifier.weight(1f), color = Pine, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = back) { Text("상황 설정") }
            }
            if (show && !dismissed) {
                val cue = outcome.cue!!
                Surface(onClick = { dismissed = true; show = false },
                    color = Color(0xFFFFFBEC), shape = RoundedCornerShape(20.dp), shadowElevation = 5.dp) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("ITV  ·  촬영용 휴식 제안", color = Pine, fontSize = 13.sp)
                        Text(cue.bubbleContent.headline, color = Pine, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(cue.reason, color = Pine)
                        Text("탭하여 닫기", color = Pine, fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text("촬영용 샘플   /   ${clockText(scene.clock)}", color = Color(0xFFE0F0CE), fontSize = 14.sp)
            Text("강아지의 산책", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 28.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("연속 시청 ${scene.watchMinutes}분", Modifier.weight(1f), color = Color.White)
                OutlinedButton(onClick = { playing = !playing }) {
                    Text(if (playing) "일시 정지" else "재생", color = Color.White)
                }
            }
        }
    }
}
