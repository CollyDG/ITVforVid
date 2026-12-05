package com.example.itv.presentation.reward

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.itv.R
import com.example.itv.domain.reward.LevelRewardPolicy
import com.example.itv.domain.reward.LevelUpCelebrationEvent
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvDialogInsetSection
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInkShadow
import com.example.itv.presentation.components.ItvTactileCard
import com.example.itv.presentation.components.LocalDarkTheme
import com.example.itv.presentation.components.PauseSeasonalMotionWhileActive
import com.example.itv.presentation.components.SeasonalSurfaceAccent
import com.example.itv.presentation.components.itvSeasonalSignboardSurface
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val LevelUpInk = Color(0xFF2B231E)

/** 강한 개입(Strong Intervention)과 동일한 정면 질주 스프라이트 시퀀스 */
private val StrongGallopFrames = intArrayOf(
    R.drawable.itv_gallop_front_01,
    R.drawable.itv_gallop_front_02,
    R.drawable.itv_gallop_front_03,
    R.drawable.itv_gallop_front_04,
    R.drawable.itv_gallop_front_05,
    R.drawable.itv_gallop_front_06
)

/** 강한 개입의 앞발을 활짝 들고 점프하는 피니시 자세 */
private val FrontPawsUpJumpSprite = R.drawable.itv_gallop_front_00

private data class FireworkBurstSpec(
    val normX: Float,
    val normY: Float,
    val delayFraction: Float,
    val primaryColor: Color,
    val secondaryColor: Color,
    val rayCount: Int,
    val maxRadiusRatio: Float
)

private val FireworkBursts = listOf(
    FireworkBurstSpec(0.18f, 0.24f, 0.00f, Color(0xFFFFD54F), Color(0xFFFF8F00), 12, 0.25f),
    FireworkBurstSpec(0.82f, 0.22f, 0.03f, Color(0xFFFF6B9D), Color(0xFFFFD0E0), 12, 0.26f),
    FireworkBurstSpec(0.50f, 0.14f, 0.06f, Color(0xFF5EEAD4), Color(0xFF38BDF8), 14, 0.28f),
    FireworkBurstSpec(0.14f, 0.56f, 0.14f, Color(0xFFA78BFA), Color(0xFFFDE047), 10, 0.21f),
    FireworkBurstSpec(0.86f, 0.54f, 0.17f, Color(0xFF4ADE80), Color(0xFFFFF176), 10, 0.21f),
    // 2차 앵콜 폭죽
    FireworkBurstSpec(0.30f, 0.18f, 0.34f, Color(0xFFFFAB40), Color(0xFFFFF59D), 11, 0.23f),
    FireworkBurstSpec(0.72f, 0.20f, 0.38f, Color(0xFF60A5FA), Color(0xFFE0F2FE), 11, 0.23f)
)

private data class ConfettiSpec(
    val startNormX: Float,
    val startNormY: Float,
    val vx: Float,
    val vy: Float,
    val color: Color,
    val spinSpeed: Float,
    val widthDp: Float,
    val heightDp: Float
)

private val ConfettiSpecs = listOf(
    ConfettiSpec(0.46f, 0.38f, -0.38f, -0.44f, Color(0xFFFFD54F), 420f, 7f, 12f),
    ConfettiSpec(0.54f, 0.38f, 0.40f, -0.46f, Color(0xFFFF6B9D), -380f, 7f, 11f),
    ConfettiSpec(0.48f, 0.36f, -0.22f, -0.58f, Color(0xFF4ADE80), 310f, 6f, 11f),
    ConfettiSpec(0.52f, 0.36f, 0.24f, -0.54f, Color(0xFF38BDF8), -340f, 7f, 12f),
    ConfettiSpec(0.44f, 0.40f, -0.50f, -0.32f, Color(0xFFC084FC), 480f, 6f, 10f),
    ConfettiSpec(0.56f, 0.40f, 0.48f, -0.34f, Color(0xFFFFAB40), -460f, 6f, 10f),
    ConfettiSpec(0.50f, 0.34f, -0.08f, -0.62f, Color(0xFFF43F5E), 360f, 7f, 11f),
    ConfettiSpec(0.50f, 0.34f, 0.10f, -0.60f, Color(0xFF2DD4BF), -390f, 7f, 11f),
    ConfettiSpec(0.42f, 0.42f, -0.30f, -0.48f, Color(0xFFFDE047), 290f, 6f, 10f),
    ConfettiSpec(0.58f, 0.42f, 0.32f, -0.45f, Color(0xFF818CF8), -310f, 6f, 10f),
    ConfettiSpec(0.47f, 0.39f, -0.15f, -0.42f, Color(0xFFFB7185), 510f, 6f, 9f),
    ConfettiSpec(0.53f, 0.39f, 0.16f, -0.44f, Color(0xFF34D399), -500f, 6f, 9f)
)

/**
 * 레벨업 축하 오버레이 팝업.
 * 1) 캐릭터가 강한 개입처럼 멀리서 정면으로 힘차게 달려옴 (itv_gallop_front_01~06)
 * 2) 도착 직후 앞발을 활짝 들고 힘차게 점프 (itv_gallop_front_00)
 * 3) 점프 순간과 동시에 축하 폭죽 대폭발 + "레벨 업!" 문구 & 위를 향하는 상승 화살표 표시
 * 4) 해금된 칭호·프로필 테두리·개껌 한도·포인트 보너스 공개
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LevelUpCelebrationOverlay(
    event: LevelUpCelebrationEvent,
    onOpenRewardsCatalog: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)

    // 배경 계절 파티클 일시 정지로 60fps 확보
    PauseSeasonalMotionWhileActive()

    var replayKey by remember { mutableIntStateOf(0) }
    val runProgress = remember(replayKey) { Animatable(0f) }
    val crouchProgress = remember(replayKey) { Animatable(0f) }
    val jumpProgress = remember(replayKey) { Animatable(0f) }
    val fireworkProgress = remember(replayKey) { Animatable(0f) }
    val bannerProgress = remember(replayKey) { Animatable(0f) }
    val cardRevealProgress = remember(replayKey) { Animatable(0f) }
    var gallopFrameIdx by remember(replayKey) { mutableIntStateOf(0) }
    var isJumpingPose by remember(replayKey) { mutableStateOf(false) }

    // 정착 후 위쪽 화살표와 반짝임의 은은한 상승 펄스
    val idleTransition = rememberInfiniteTransition(label = "levelup_idle")
    val arrowFloat by idleTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "arrow_float"
    )

    LaunchedEffect(event, replayKey) {
        isJumpingPose = false
        gallopFrameIdx = 0
        runProgress.snapTo(0f)
        crouchProgress.snapTo(0f)
        jumpProgress.snapTo(0f)
        fireworkProgress.snapTo(0f)
        bannerProgress.snapTo(0f)
        cardRevealProgress.snapTo(0f)

        // Phase 1: 강한 개입처럼 멀리서 정면으로 힘차게 달려오기 (~920ms)
        coroutineScope {
            val frameJob = launch {
                while (true) {
                    delay(68L)
                    gallopFrameIdx = (gallopFrameIdx + 1) % StrongGallopFrames.size
                }
            }
            runProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 920, easing = LinearEasing)
            )
            frameJob.cancel()
        }

        // Phase 1.5: 점프 직전 짧은 웅크림 (75ms)
        crouchProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 75, easing = FastOutSlowInEasing)
        )

        // Phase 2: 앞발을 들고 힘차게 점프! + 동시에 축하 폭죽 폭발! + 레벨 업! & 상승 화살표 등장!
        isJumpingPose = true
        coroutineScope {
            launch {
                crouchProgress.animateTo(0f, animationSpec = tween(durationMillis = 60))
            }
            launch {
                jumpProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 640, easing = LinearEasing)
                )
            }
            launch {
                fireworkProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 1650, easing = LinearEasing)
                )
            }
            launch {
                bannerProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.58f, stiffness = 420f)
                )
            }
            launch {
                delay(280L)
                cardRevealProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f)
                )
            }
        }
    }

    val activeSpriteRes = if (isJumpingPose) {
        FrontPawsUpJumpSprite
    } else {
        StrongGallopFrames[gallopFrameIdx % StrongGallopFrames.size]
    }

    val unlockedMilestone = event.primaryUnlockedMilestone
    val displayFrame = unlockedMilestone?.profileFrame
        ?: LevelRewardPolicy.highestMilestoneFor(event.newLevel).profileFrame

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .padding(horizontal = 18.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            // Unclipped container so celebratory fireworks & jumping puppy feel expansive
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                ItvTactileCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    containerColor = ItvCardSurface,
                    borderColor = ItvInkBorder,
                    shadowColor = ItvInkShadow,
                    borderWidth = 2.2.dp,
                    shadowOffsetX = 3.dp,
                    shadowOffsetY = 5.5.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // =========================================================
                        // 1. 상단 "레벨 업!" + 위를 향하는 화살표 배너
                        // =========================================================
                        val bp = bannerProgress.value
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val s = 0.55f + 0.45f * bp
                                    scaleX = s
                                    scaleY = s
                                    alpha = bp.coerceIn(0f, 1f)
                                    translationY = (1f - bp) * 24f
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            ItvTactileCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                containerColor = if (isDark) Color(0xFF1F3326) else Color(0xFFFFF8E1),
                                borderColor = ItvInkBorder,
                                shadowColor = ItvInkShadow,
                                borderWidth = 2.dp,
                                shadowOffsetX = 2.dp,
                                shadowOffsetY = 3.5.dp
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .itvSeasonalSignboardSurface(
                                            accent = SeasonalSurfaceAccent.WIDE_BAR,
                                            cornerRadius = 20.dp
                                        )
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    LevelUpArrowBadge(
                                        size = 30.dp,
                                        floatPhase = arrowFloat
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "LEVEL UP!",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black,
                                            letterSpacing = 1.6.sp,
                                            color = if (isDark) Color(0xFFFFD86A) else Color(0xFFC26A0E),
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = "레벨 업!",
                                            fontSize = 23.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (isDark) Color(0xFF8EF0A4) else ItvGreen,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    LevelUpArrowBadge(
                                        size = 30.dp,
                                        floatPhase = arrowFloat
                                    )
                                }
                            }
                        }

                        // =========================================================
                        // 2. 중앙 무대: 강한 개입처럼 달려오다 앞발 들고 점프! + 동시 폭죽 폭발!
                        // =========================================================
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(214.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            val rp = runProgress.value
                            val cp = crouchProgress.value
                            val jp = jumpProgress.value
                            val fp = fireworkProgress.value

                            // 점프 포물선 + 착지 통통 바운스 + 정착 후 미세한 기쁨 흔들림
                            val jumpArcPx = when {
                                jp <= 0f -> 0f
                                jp < 0.64f -> {
                                    val t = jp / 0.64f
                                    sin(t * PI).toFloat() * 64f
                                }
                                jp < 0.88f -> {
                                    val t = (jp - 0.64f) / 0.24f
                                    sin(t * PI).toFloat() * 14f
                                }
                                else -> 0f
                            }
                            val idleHopDp = if (jp >= 0.98f) arrowFloat * 4f else 0f

                            // Canvas: 바닥 그림자 + 달려올 때 흙먼지 + 상승 화살표 빛줄기 + 축하 폭죽 & 컨페티
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cx = size.width * 0.5f
                                val floorY = size.height * 0.89f

                                // (a) 점프 순간 뒤에서 솟구치는 반투명 황금·민트 상승 화살표 빛기둥
                                if (fp > 0.01f) {
                                    drawRisingCelebrationAuraAndArrows(
                                        cx = cx,
                                        floorY = floorY,
                                        progress = fp,
                                        idlePulse = arrowFloat
                                    )
                                }

                                // (b) 강아지 바닥 그림자 (달려올수록 커지고, 점프할수록 작아짐)
                                val scaleFromRun = 0.26f + 0.74f * rp
                                val heightShrink = (1f - (jumpArcPx / 120f)).coerceIn(0.48f, 1f)
                                val shadowRx = size.width * 0.22f * scaleFromRun * heightShrink
                                val shadowRy = shadowRx * 0.26f
                                val shadowY = size.height * (0.34f + 0.55f * rp)
                                drawOval(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color(0xFF1F1713).copy(alpha = 0.28f * heightShrink),
                                            Color.Transparent
                                        ),
                                        center = Offset(cx, shadowY),
                                        radius = shadowRx.coerceAtLeast(1f)
                                    ),
                                    topLeft = Offset(cx - shadowRx, shadowY - shadowRy),
                                    size = Size(shadowRx * 2f, shadowRy * 2f)
                                )

                                // (c) 달려올 때 발 밑 흙먼지 퍼프 (강한 개입 질주감!)
                                if (rp in 0.08f..0.95f && !isJumpingPose) {
                                    val puffPhase = (rp * 8f) % 1f
                                    val puffAlpha = (1f - puffPhase) * 0.55f
                                    val puffSpread = (18.dp.toPx() + 34.dp.toPx() * puffPhase) * scaleFromRun
                                    val puffR = (7.dp.toPx() + 8.dp.toPx() * puffPhase) * scaleFromRun
                                    val dustColor = if (isDark) {
                                        Color(0xFFD5E2D8).copy(alpha = puffAlpha * 0.55f)
                                    } else {
                                        Color(0xFFE5D7C3).copy(alpha = puffAlpha)
                                    }
                                    drawCircle(dustColor, radius = puffR, center = Offset(cx - puffSpread, shadowY - puffR * 0.35f))
                                    drawCircle(dustColor, radius = puffR * 0.85f, center = Offset(cx + puffSpread, shadowY - puffR * 0.25f))
                                }

                                // (d) 점프와 동시에 터지는 축하 폭죽 + 흩날리는 컨페티
                                if (fp > 0.005f) {
                                    drawLevelUpFireworksAndConfetti(progress = fp)
                                }
                            }

                            // 강아지 캐릭터 본체 (강한 개입 정면 질주 -> 웅크림 -> 앞발 들고 점프!)
                            val runScale = 0.24f + 0.76f * rp
                            val runHopDp = if (!isJumpingPose && rp < 0.99f) {
                                abs(sin(rp * 6.5 * PI)).toFloat() * 7f * runScale
                            } else {
                                0f
                            }
                            val stretchScaleX = when {
                                cp > 0.01f -> 1f + 0.13f * cp
                                jp in 0.01f..0.55f -> 1f - 0.06f * sin((jp / 0.55f) * PI).toFloat()
                                jp in 0.58f..0.72f -> 1f + 0.09f * sin(((jp - 0.58f) / 0.14f) * PI).toFloat()
                                else -> 1f
                            }
                            val stretchScaleY = when {
                                cp > 0.01f -> 1f - 0.14f * cp
                                jp in 0.01f..0.55f -> 1f + 0.08f * sin((jp / 0.55f) * PI).toFloat()
                                jp in 0.58f..0.72f -> 1f - 0.09f * sin(((jp - 0.58f) / 0.14f) * PI).toFloat()
                                else -> 1f
                            }

                            Image(
                                painter = painterResource(activeSpriteRes),
                                contentDescription = "달려와서 앞발을 들고 점프하며 레벨업을 축하하는 강아지",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(164.dp)
                                    .graphicsLayer {
                                        val startOffsetY = -88.dp.toPx()
                                        val travelY = startOffsetY * (1f - rp)
                                        val jumpOffsetY = -(jumpArcPx + runHopDp + idleHopDp).dp.toPx()
                                        val crouchDropY = cp * 8.dp.toPx()
                                        scaleX = runScale * stretchScaleX
                                        scaleY = runScale * stretchScaleY
                                        translationY = travelY + jumpOffsetY + crouchDropY
                                    }
                            )
                        }

                        // =========================================================
                        // 3. Lv.X  ↑  Lv.Y 전환 뱃지 + 해금 보상 공개 카드
                        // =========================================================
                        val cr = cardRevealProgress.value
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    alpha = cr.coerceIn(0f, 1f)
                                    translationY = (1f - cr) * 20f
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Lv.old -> Lv.new 강조 필
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isDark) Color(0xFF192B20) else Color(0xFFEAF7EC),
                                border = BorderStroke(1.6.dp, ItvGreen)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Lv.${event.oldLevel}",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = subInk
                                    )
                                    Text(
                                        text = "▲",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFFE69116)
                                    )
                                    Text(
                                        text = "Lv.${event.newLevel}",
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Black,
                                        color = ItvGreen
                                    )
                                }
                            }

                            // 보상 요약 인셋 카드
                            ItvDialogInsetSection(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(14.dp),
                                verticalSpacing = 10.dp
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (unlockedMilestone != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            LevelProfileAvatar(
                                                frame = displayFrame,
                                                size = 66.dp
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "새 칭호 & 프로필 테두리 해금!",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = levelFrameAccentColor(displayFrame, isDark)
                                                )
                                                LevelTitleChip(
                                                    emoji = unlockedMilestone.titleEmoji,
                                                    title = unlockedMilestone.title,
                                                    frame = displayFrame
                                                )
                                                Text(
                                                    text = "테두리: ${displayFrame.title}",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = textInk
                                                )
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = "꾸준한 디지털 습관으로 한 단계 더 성장했어요!",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = textInk,
                                            textAlign = TextAlign.Center
                                        )
                                    }

                                    // 획득한 보너스 & 패시브 상승 칩
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (isDark) Color(0xFF332915) else Color(0xFFFFF5D8),
                                            border = BorderStroke(1.1.dp, Color(0xFFD99A2E).copy(alpha = 0.65f))
                                        ) {
                                            Text(
                                                text = "🪙 축하 보너스 +${event.levelUpBonusPoints} P",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isDark) Color(0xFFFFD873) else Color(0xFF9C5E08),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                        if (event.didIncreaseDogChewCap) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (isDark) Color(0xFF332316) else Color(0xFFFFEFE0),
                                                border = BorderStroke(1.1.dp, Color(0xFFC27227).copy(alpha = 0.65f))
                                            ) {
                                                Text(
                                                    text = "🦴 개껌 한도 ${event.previousMaxDogChews} → ${event.newMaxDogChews}개 ↑",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (isDark) Color(0xFFF6C07B) else Color(0xFF9B4F10),
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        if (event.didIncreasePointBonus) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (isDark) Color(0xFF1A3122) else Color(0xFFE7F7EB),
                                                border = BorderStroke(1.1.dp, ItvGreen.copy(alpha = 0.6f))
                                            ) {
                                                Text(
                                                    text = "✨ 포인트 보너스 +${event.newPointBonusPercent}% ↑",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (isDark) Color(0xFF8BE29B) else ItvGreen,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 하단 버튼 영역
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (event.isTestPreview) {
                                    OutlinedButton(
                                        onClick = { replayKey++ },
                                        modifier = Modifier.weight(0.85f),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(vertical = 11.dp)
                                    ) {
                                        Text("다시 보기", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                } else if (onOpenRewardsCatalog != null) {
                                    OutlinedButton(
                                        onClick = {
                                            onDismiss()
                                            onOpenRewardsCatalog()
                                        },
                                        modifier = Modifier.weight(0.95f),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(vertical = 11.dp)
                                    ) {
                                        Text("보상 보기", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }

                                Button(
                                    onClick = onDismiss,
                                    modifier = Modifier.weight(1.25f),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = ItvGreen),
                                    contentPadding = PaddingValues(vertical = 11.dp)
                                ) {
                                    Text(
                                        text = if (event.isTestPreview) "미리보기 닫기" else "야호! 확인",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 굵은 동화책 외곽선이 살아있는 위쪽 상승 화살표 배지 (레벨 업 문구 양옆 배치).
 */
@Composable
private fun LevelUpArrowBadge(
    size: Dp,
    floatPhase: Float
) {
    Canvas(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                translationY = -floatPhase * 4.5.dp.toPx()
            }
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val strokeW = (w * 0.085f).coerceIn(1.8.dp.toPx(), 3.2.dp.toPx())

        val arrowPath = Path().apply {
            moveTo(cx, h * 0.08f)
            lineTo(w * 0.90f, h * 0.50f)
            lineTo(w * 0.66f, h * 0.50f)
            lineTo(w * 0.66f, h * 0.92f)
            lineTo(w * 0.34f, h * 0.92f)
            lineTo(w * 0.34f, h * 0.50f)
            lineTo(w * 0.10f, h * 0.50f)
            close()
        }

        drawPath(
            path = arrowPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFFF176), Color(0xFF4ADE80), Color(0xFF22A055)),
                startY = h * 0.08f,
                endY = h * 0.92f
            )
        )
        drawPath(
            path = arrowPath,
            color = LevelUpInk,
            style = Stroke(width = strokeW, join = StrokeJoin.Round, cap = StrokeCap.Round)
        )
    }
}

/**
 * 점프 순간 뒤에서 위로 솟구치는 반짝이는 빛무리 & 상승 화살표 이펙트.
 */
private fun DrawScope.drawRisingCelebrationAuraAndArrows(
    cx: Float,
    floorY: Float,
    progress: Float,
    idlePulse: Float
) {
    val burstIn = (progress / 0.18f).coerceIn(0f, 1f)
    val glowRadius = size.minDimension * (0.42f + 0.14f * burstIn)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFFF3A0).copy(alpha = 0.42f * burstIn),
                Color(0xFF6EE7B7).copy(alpha = 0.18f * burstIn),
                Color.Transparent
            ),
            center = Offset(cx, floorY - size.height * 0.36f),
            radius = glowRadius.coerceAtLeast(1f)
        ),
        radius = glowRadius,
        center = Offset(cx, floorY - size.height * 0.36f)
    )

    // 좌우에 위로 떠오르는 반투명 상승 화살표 4개
    val arrowOffsetsX = floatArrayOf(-0.34f, -0.22f, 0.22f, 0.34f)
    val arrowStartY = floatArrayOf(0.76f, 0.64f, 0.62f, 0.78f)
    val arrowSizes = floatArrayOf(18f, 22f, 22f, 18f)
    for (i in arrowOffsetsX.indices) {
        val localT = ((progress * 1.45f) - i * 0.04f).coerceIn(0f, 1f)
        val riseY = (size.height * arrowStartY[i]) - (size.height * 0.30f * localT) - (idlePulse * 6.dp.toPx())
        val ax = cx + size.width * arrowOffsetsX[i]
        val s = arrowSizes[i].dp.toPx() * (0.65f + 0.35f * burstIn)
        val aAlpha = (burstIn * (0.85f - 0.35f * localT)).coerceIn(0f, 0.85f)
        val color = if (i % 2 == 0) Color(0xFFFFD54F) else Color(0xFF4ADE80)
        val p = Path().apply {
            moveTo(ax, riseY - s * 0.55f)
            lineTo(ax + s * 0.48f, riseY)
            lineTo(ax + s * 0.20f, riseY)
            lineTo(ax + s * 0.20f, riseY + s * 0.52f)
            lineTo(ax - s * 0.20f, riseY + s * 0.52f)
            lineTo(ax - s * 0.20f, riseY)
            lineTo(ax - s * 0.48f, riseY)
            close()
        }
        drawPath(p, color = color.copy(alpha = aAlpha))
        drawPath(
            p,
            color = LevelUpInk.copy(alpha = aAlpha * 0.72f),
            style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
        )
    }
}

/**
 * 점프와 동시에 터지는 다중 축하 폭죽(방사형 불꽃 + 꼬리 스파크 + 컨페티 리본).
 */
private fun DrawScope.drawLevelUpFireworksAndConfetti(progress: Float) {
    val minDim = size.minDimension

    // 1) 다중 원형 폭죽 버스트
    FireworkBursts.forEach { burst ->
        val local = ((progress - burst.delayFraction) / 0.56f).coerceIn(0f, 1f)
        if (local <= 0f || local >= 1f) return@forEach

        val easeOut = 1f - (1f - local) * (1f - local) * (1f - local)
        val fadeAlpha = when {
            local < 0.14f -> local / 0.14f
            local < 0.65f -> 1f
            else -> ((1f - local) / 0.35f).coerceIn(0f, 1f)
        }
        val origin = Offset(size.width * burst.normX, size.height * burst.normY)
        val maxR = minDim * burst.maxRadiusRatio

        // 중심 폭발 플래시 링
        if (local < 0.35f) {
            val ringT = local / 0.35f
            drawCircle(
                color = burst.primaryColor.copy(alpha = (1f - ringT) * 0.65f),
                radius = maxR * 0.55f * ringT,
                center = origin,
                style = Stroke(width = (4.dp.toPx() * (1f - ringT)).coerceAtLeast(1f))
            )
        }

        // 방사형 폭죽 불꽃 줄기 + 끝부분 별빛 점
        for (i in 0 until burst.rayCount) {
            val angle = (i.toFloat() / burst.rayCount.toFloat()) * 2f * PI.toFloat() + (burst.delayFraction * 4f)
            val lenFactor = if (i % 2 == 0) 1f else 0.72f
            val tipDist = maxR * easeOut * lenFactor
            val tailDist = maxR * (easeOut - 0.30f).coerceAtLeast(0f) * lenFactor
            val gravityDrop = local * local * 18.dp.toPx()

            val startPt = Offset(
                origin.x + cos(angle) * tailDist,
                origin.y + sin(angle) * tailDist + gravityDrop * 0.5f
            )
            val endPt = Offset(
                origin.x + cos(angle) * tipDist,
                origin.y + sin(angle) * tipDist + gravityDrop
            )
            val sparkColor = if (i % 2 == 0) burst.primaryColor else burst.secondaryColor

            drawLine(
                color = LevelUpInk.copy(alpha = fadeAlpha * 0.45f),
                start = startPt,
                end = endPt,
                strokeWidth = 4.6.dp.toPx() * (1f - local * 0.35f),
                cap = StrokeCap.Round
            )
            drawLine(
                color = sparkColor.copy(alpha = fadeAlpha),
                start = startPt,
                end = endPt,
                strokeWidth = 3.0.dp.toPx() * (1f - local * 0.35f),
                cap = StrokeCap.Round
            )

            // 끝부분 반짝임 점
            val dotR = (3.4.dp.toPx() * (1f - local * 0.45f)).coerceAtLeast(1.2.dp.toPx())
            drawCircle(
                color = Color.White.copy(alpha = fadeAlpha * 0.95f),
                radius = dotR,
                center = endPt
            )
        }
    }

    // 2) 폭죽과 함께 퍼지며 떨어지는 컬러 컨페티 리본
    val confT = progress.coerceIn(0f, 1f)
    val confAlpha = if (confT < 0.74f) 1f else ((1f - confT) / 0.26f).coerceIn(0f, 1f)
    if (confAlpha > 0.02f) {
        ConfettiSpecs.forEach { c ->
            val x = size.width * c.startNormX + size.width * c.vx * confT
            val y = size.height * c.startNormY + size.height * c.vy * confT + size.height * 0.62f * confT * confT
            val rot = c.spinSpeed * confT
            val rw = c.widthDp.dp.toPx()
            val rh = c.heightDp.dp.toPx() * (0.45f + 0.55f * abs(cos(confT * 8f + c.spinSpeed * 0.01f)))
            withTransform({
                translate(left = x, top = y)
                rotate(degrees = rot, pivot = Offset.Zero)
            }) {
                drawRect(
                    color = c.color.copy(alpha = confAlpha),
                    topLeft = Offset(-rw * 0.5f, -rh * 0.5f),
                    size = Size(rw, rh)
                )
                drawRect(
                    color = LevelUpInk.copy(alpha = confAlpha * 0.55f),
                    topLeft = Offset(-rw * 0.5f, -rh * 0.5f),
                    size = Size(rw, rh),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }
    }
}
