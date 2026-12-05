package com.example.itv.presentation.usage

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.itv.domain.reward.MonthlyChestTier
import com.example.itv.infrastructure.reward.MonthlyChestClaimResult
import com.example.itv.presentation.components.DogChewIcon
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInkShadow
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvTactileButton
import com.example.itv.presentation.components.ItvTactileCard
import com.example.itv.presentation.components.LocalDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class ChestOpeningRequest(
    val tier: MonthlyChestTier,
    val isPreview: Boolean = false,
    val claimResult: MonthlyChestClaimResult? = null
)

private val BronzeBurstColors = arrayOf(
    Color(0xFFFFF1B8),
    Color(0xFFF4AC54),
    Color(0xFFFFDC85),
    Color(0xFFD98338)
)
private val SilverBurstColors = arrayOf(
    Color(0xFFFFFFFF),
    Color(0xFF9AF5FF),
    Color(0xFF42D6F7),
    Color(0xFFDDFCFF)
)
private val GoldBurstColors = arrayOf(
    Color(0xFFFFFFFF),
    Color(0xFFFFF58A),
    Color(0xFFFFD02A),
    Color(0xFFFFA81C),
    Color(0xFFFFFBE0)
)

/**
 * Reusable scratch paths for the puppy face & standing body so every animation frame stays
 * zero-allocation and 60fps smooth.
 */
private class PuppyStageScratch {
    val path1 = Path()
    val path2 = Path()
}

/**
 * 해맑게 도장을 찍어주는 강아지(`DailyStampRitualOverlay`)와 1:1 동일한 크기·얼굴로
 * 열쇠를 입에 물고 달려와 상자 앞에 놓아준 뒤, 열쇠가 뼈다귀 자물쇠 열쇠구멍에 정확히
 * 꽂혀 돌아가며 상자가 활짝 열리고 등급별(동→은→금) 신비한 검은 실루엣과 광채가 피어오르는
 * 월간 보물상자 오픈 연출 오버레이.
 */
@Composable
internal fun MonthlyChestOpeningOverlay(
    request: ChestOpeningRequest,
    character: StampCharacterSpec,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val palette = remember(request.tier) { paletteForChest(request.tier) }
    val lightSpec = remember(request.tier) { mysteryLightSpecFor(request.tier) }
    val chestScratch = remember { ChestDrawScratch() }
    val puppyScratch = remember { PuppyStageScratch() }

    val gallopFrames by produceState(
        initialValue = StampCharacterBitmapCache.getCachedFrontGallopFrames(character.id).orEmpty(),
        key1 = context,
        key2 = character.id
    ) {
        if (value.isEmpty()) {
            value = withContext(Dispatchers.Default) {
                StampCharacterBitmapCache.preload(context, character)
                StampCharacterBitmapCache.getFrontGallopFrames(context, character)
            }
        }
    }
    val simpleHeadBitmap by produceState(
        initialValue = StampCharacterBitmapCache.getCachedSimpleHead(character.id),
        key1 = context,
        key2 = character.id
    ) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                StampCharacterBitmapCache.preload(context, character)
                StampCharacterBitmapCache.getSimpleHead(context, character)
            }
        }
    }
    val seatedBodySprites by produceState(
        initialValue = StampCharacterBitmapCache.getCachedSeatedBodySprites(character.id),
        key1 = context,
        key2 = character.id
    ) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                StampCharacterBitmapCache.getSeatedBodySprites(context, character)
            }
        }
    }
    // Choreography animatables (all read strictly inside Canvas draw phase for zero recomposition jank)
    val puppyAlpha = remember(request) { Animatable(0f) }
    val runInProgress = remember(request) { Animatable(0f) }          // 0 -> 1: 뒤에서 상자 왼쪽을 돌아 정면 앞으로 달려옴
    val dropNodProgress = remember(request) { Animatable(0f) }        // 0 -> 1 -> 0: 고개를 숙여 열쇠 내려놓기
    val keyDropProgress = remember(request) { Animatable(0f) }        // 0 -> 1: 입에서 상자 앞 바닥으로 열쇠 톡!
    val stepBackProgress = remember(request) { Animatable(0f) }       // 0 -> 1: 상자 왼쪽 옆으로 천천히 뒷걸음질
    val sitProgress = remember(request) { Animatable(0f) }            // 0 -> 1: 상자 옆 바닥에 앞발 짚고 얌전히 착석
    val keyLiftProgress = remember(request) { Animatable(0f) }        // 0 -> 1: 바닥 열쇠가 떠올라 열쇠구멍 정조준
    val keyInsertProgress = remember(request) { Animatable(0f) }      // 0 -> 1: 열쇠 날이 열쇠구멍 안으로 쏙! 삽입
    val keyTurnProgress = remember(request) { Animatable(0f) }        // 0 -> 1: 열쇠 90도 회전(딸깍!)
    val shackleUnlockProgress = remember(request) { Animatable(0f) }  // 0 -> 1: 회전 완료 순간 자물쇠 걸쇠 팝!
    val lockShakePx = remember(request) { Animatable(0f) }            // 자물쇠 미세 진동
    val lockPopProgress = remember(request) { Animatable(0f) }        // 0 -> 1: 풀린 자물쇠 + 열쇠 해제 이탈
    val seamGlow = remember(request) { Animatable(0f) }               // 0 -> 1: 열리기 직전 상자 틈새 빛 새어나옴
    val chestSquash = remember(request) { Animatable(1f) }            // 열리기 직전 쫀득한 스쿼시
    val chestOpenProgress = remember(request) { Animatable(0f) }      // 0 -> 1: 단일 힌지 뚜껑 활짝 열림
    val silhouetteRiseProgress = remember(request) { Animatable(0f) } // 0 -> 1: 상자 속에서 보물 더미 + 빛 상승
    val burstProgress = remember(request) { Animatable(0f) }          // 0 -> 1: 열림 순간 충격파 + 별빛 폭발
    val barkProgress = remember(request) { Animatable(0f) }           // 0 -> 1: 상자 열린 뒤 기쁘게 2번 짖기
    val happyTongueProgress = remember(request) { Animatable(0f) }    // 0 -> 1: 2번 짖은 뒤 혀 내밀며 해맑은 미소!

    var showRewardCard by remember(request) { mutableStateOf(false) }

    // Unclipped full-dialog canvas aligned 0.0px to the card's stage placeholder (just like DailyStampRitualOverlay!)
    var dialogRootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var stageCenterInDialog by remember { mutableStateOf<Offset?>(null) }
    var stageWidthPx by remember { mutableFloatStateOf(0f) }

    // Kept as State<Float> (NOT `by` delegated) so reading `.value` inside Canvas never triggers recomposition!
    val infinite = rememberInfiniteTransition(label = "chest_glow")
    val glowPhaseState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "glow_phase"
    )

    LaunchedEffect(request) {
        // Phase 1: 도장 강아지와 동일한 크기·해맑은 얼굴로 열쇠를 입에 물고 정면 원근감으로 달려옴!
        coroutineScope {
            launch { puppyAlpha.animateTo(1f, animationSpec = tween(durationMillis = 160)) }
            launch {
                runInProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 1050, easing = CubicBezierEasing(0.20f, 0.04f, 0.24f, 1f))
                )
            }
        }
        delay(90)

        // Phase 2: 상자 앞에 멈춰 고개를 숙이고 열쇠를 톡! 내려놓음 (해맑은 혀 내민 미소로 전환!)
        dropNodProgress.animateTo(1f, animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing))
        coroutineScope {
            launch {
                keyDropProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 360, easing = CubicBezierEasing(0.24f, 0.0f, 0.34f, 1.0f))
                )
            }
            launch {
                delay(130)
                dropNodProgress.animateTo(0f, animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
            }
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        delay(90)

        // Phase 3: 강아지가 상자 왼쪽 옆으로 종종걸음으로 천천히 뒷걸음질 친 뒤 바닥에 착석!
        stepBackProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 880, easing = CubicBezierEasing(0.32f, 0.0f, 0.28f, 1.0f))
        )
        sitProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
        )
        delay(80)

        // Phase 4a: 바닥의 열쇠가 떠올라 뼈다귀 자물쇠 열쇠구멍 정중앙을 정확히 조준
        keyLiftProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 420, easing = CubicBezierEasing(0.26f, 0.0f, 0.20f, 1.0f))
        )
        delay(70)

        // Phase 4b: 열쇠 날이 열쇠구멍 안으로 쏙! 삽입 + 자물쇠 미세 반동
        keyInsertProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 280, easing = CubicBezierEasing(0.20f, 0.0f, 0.16f, 1.0f))
        )
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        coroutineScope {
            launch {
                lockShakePx.animateTo(2.8f, tween(45))
                lockShakePx.animateTo(-2.0f, tween(45))
                lockShakePx.animateTo(0f, tween(45))
            }
        }
        delay(110)

        // Phase 4c: 꽂힌 열쇠를 90도 돌려 딸깍! 해제 + 자물쇠 걸쇠가 위로 튕겨 열림!
        coroutineScope {
            launch {
                keyTurnProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 420, easing = CubicBezierEasing(0.30f, 0.0f, 0.20f, 1.0f))
                )
            }
            launch {
                delay(290)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                shackleUnlockProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium)
                )
            }
        }
        delay(100)

        // Phase 4d: 풀린 자물쇠 팝! 이탈 + 상자 틈새 눈부신 빛 + 스쿼시 예비 동작
        coroutineScope {
            launch {
                lockPopProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                )
            }
            launch {
                seamGlow.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                )
            }
            launch {
                lockShakePx.animateTo(-3.5f, tween(50))
                lockShakePx.animateTo(3.2f, tween(50))
                lockShakePx.animateTo(0f, tween(50))
            }
            launch {
                delay(70)
                chestSquash.animateTo(0.87f, animationSpec = tween(durationMillis = 130))
                chestSquash.animateTo(1.06f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                chestSquash.animateTo(1f, animationSpec = tween(durationMillis = 130))
            }
        }

        // Phase 5: 보물상자 활짝 열림 + 보물 공개 + 꼬리 흔들기 + 기쁘게 2번 짖은 뒤 혀 내밀며 해맑은 미소!
        coroutineScope {
            launch {
                chestOpenProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow)
                )
            }
            launch {
                delay(90)
                silhouetteRiseProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow)
                )
            }
            launch {
                burstProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 820, easing = FastOutSlowInEasing)
                )
            }
            launch {
                // 상자 뚜껑이 활짝 열린 직후: 기쁘게 2번 짖고 -> 혀를 내밀며 해맑게 웃기!
                delay(210)
                barkProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 660, easing = LinearEasing)
                )
                happyTongueProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMedium)
                )
            }
        }
        showRewardCard = true
    }

    com.example.itv.presentation.components.PauseSeasonalMotionWhileActive()

    Dialog(
        onDismissRequest = { if (showRewardCard) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = showRewardCard,
            dismissOnClickOutside = showRewardCard
        )
    ) {
        val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
        val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords -> dialogRootCoords = coords }
                .background(Color.Black.copy(alpha = 0.64f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (showRewardCard) onDismiss()
                },
            contentAlignment = Alignment.Center
        ) {
            ItvTactileCard(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .widthIn(max = 396.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {},
                shape = RoundedCornerShape(28.dp),
                containerColor = ItvCardSurface,
                contentColor = textInk,
                borderColor = ItvInkBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 2.2.dp,
                shadowOffsetX = 2.dp,
                shadowOffsetY = 5.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Top Tier Pill
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.badgeBg,
                        border = BorderStroke(1.2.dp, palette.badgeAccent.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = if (request.isPreview) {
                                "${request.tier.title} 미리보기 · ${request.tier.requiredHappyStamps}개 보상"
                            } else {
                                "월간 ${request.tier.requiredHappyStamps}개 달성 · ${request.tier.title}"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.badgeAccent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    // Reserved stage area measured in Dialog coordinates so the unclipped full-size
                    // puppy, chest, key, & rays align with 0.0px error even as the reward card expands!
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .onGloballyPositioned { stageCoords ->
                                val root = dialogRootCoords ?: return@onGloballyPositioned
                                val topLeft = root.localPositionOf(stageCoords, Offset.Zero)
                                stageCenterInDialog = Offset(
                                    x = topLeft.x + stageCoords.size.width * 0.5f,
                                    y = topLeft.y + stageCoords.size.height * 0.5f
                                )
                                stageWidthPx = stageCoords.size.width.toFloat()
                            }
                    )

                    // Reward Breakdown Card (reveals smoothly once chest opens)
                    AnimatedVisibility(
                        visible = showRewardCard,
                        enter = fadeIn(tween(260)) + scaleIn(initialScale = 0.92f, animationSpec = tween(260))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = ItvInsetSurface,
                                border = BorderStroke(1.dp, palette.badgeAccent.copy(alpha = 0.35f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    val result = request.claimResult
                                    val expDisplay = result?.rewardResult?.expGained ?: request.tier.rewardExp
                                    val pointsDisplay = result?.rewardResult?.pointsGained ?: request.tier.rewardPoints
                                    val shieldsDisplay = result?.shieldsGained ?: request.tier.bonusShields
                                    val overflowPts = result?.overflowShieldBonusPoints ?: 0L

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RewardChip(
                                            label = "경험치",
                                            value = "+${expDisplay} EXP",
                                            accent = Color(0xFF2E8B57)
                                        )
                                        RewardChip(
                                            label = "포인트",
                                            value = "+${pointsDisplay} P",
                                            accent = Color(0xFFD9820B)
                                        )
                                        if (shieldsDisplay > 0) {
                                            RewardChip(
                                                label = "강아지 껌",
                                                value = "+${shieldsDisplay}",
                                                accent = Color(0xFFB87324),
                                                leadingIcon = {
                                                    DogChewIcon(modifier = Modifier.size(17.dp))
                                                }
                                            )
                                        }
                                    }

                                    if (overflowPts > 0L) {
                                        Text(
                                            text = "강아지 껌이 최대 보유량이라 +${overflowPts} P로 전환 지급되었어요!",
                                            fontSize = 11.sp,
                                            color = subInk,
                                            textAlign = TextAlign.Center
                                        )
                                    }

                                    if (result?.rewardResult?.didLevelUp == true) {
                                        Text(
                                            text = "🎉 축하해요! Lv.${result.rewardResult.oldLevel} → Lv.${result.rewardResult.newLevel} 레벨업!",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ItvGreen,
                                            textAlign = TextAlign.Center
                                        )
                                    } else if (request.isPreview) {
                                        Text(
                                            text = "미리보기 모드 · 실제 달성 시 위 보상이 지급됩니다",
                                            fontSize = 11.sp,
                                            color = subInk,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }

                            ItvTactileButton(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                containerColor = ItvGreen,
                                contentColor = Color.White,
                                borderColor = ItvInkBorder,
                                shadowColor = ItvInkShadow,
                                borderWidth = 1.8.dp,
                                shadowOffsetX = 1.5.dp,
                                shadowOffsetY = 3.5.dp
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 11.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (request.isPreview) "미리보기 닫기" else "보상 받기 완료!",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    if (!showRewardCard) {
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }

            // =========================================================================
            // FULL-SCREEN UNCLIPPED ANIMATION STAGE (0.0px locked to the card stage!)
            // Allows the cheerful stamp puppy to appear at 100% IDENTICAL size & face to
            // DailyStampRitualOverlay without any shrinking or awkward box clipping!
            // =========================================================================
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stageCenter = stageCenterInDialog ?: Offset(size.width * 0.5f, size.height * 0.45f)
                val stageW = if (stageWidthPx > 0f) stageWidthPx else minOf(size.width - 76.dp.toPx(), 360.dp.toPx())
                val wFactor = (stageW / 320.dp.toPx()).coerceIn(0.84f, 1.08f)
                val glowPhase = glowPhaseState.value

                // 1. Exact shared ChestGeometry (slight right balance leaves a clean diagonal side corridor!)
                val chestSize = minOf(stageW * 0.72f, 236.dp.toPx())
                val chestCenterX = stageCenter.x + 16.dp.toPx() * wFactor
                val chestRect = Rect(
                    left = chestCenterX - chestSize * 0.5f,
                    top = stageCenter.y - chestSize * 0.52f,
                    right = chestCenterX + chestSize * 0.5f,
                    bottom = stageCenter.y + chestSize * 0.48f
                )
                val chestGeo = computeChestGeometry(chestRect)
                val openP = chestOpenProgress.value
                val riseP = silhouetteRiseProgress.value
                val moundPeakH = chestGeo.u * when (request.tier) {
                    MonthlyChestTier.BRONZE -> 0.068f
                    MonthlyChestTier.SILVER -> 0.145f
                    MonthlyChestTier.GOLD -> 0.235f
                }
                val treasureWorldCenter = Offset(
                    x = chestGeo.cx,
                    y = chestGeo.baseTop - moundPeakH * 0.58f * riseP
                )

                // Soft stage ambient radiance behind chest
                val stageGlowR = chestSize * (0.58f + 0.34f * riseP * (lightSpec.haloRadiusFactor / 0.28f).coerceAtMost(1.6f))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            lightSpec.midColor.copy(alpha = ((if (isDark) 0.10f else 0.18f) + 0.18f * riseP).coerceIn(0f, 0.42f)),
                            lightSpec.outerColor.copy(alpha = (0.10f * riseP).coerceIn(0f, 0.18f)),
                            Color.Transparent
                        ),
                        center = Offset(chestGeo.cx, chestGeo.baseTop - chestGeo.u * 0.04f),
                        radius = stageGlowR.coerceAtLeast(1f)
                    ),
                    radius = stageGlowR,
                    center = Offset(chestGeo.cx, chestGeo.baseTop - chestGeo.u * 0.04f)
                )

                // 2. Puppy diagonal approach from BACK-LEFT -> FRONT-RIGHT beside chest, then slow
                //    backward-stepping (뒷걸음질) to beside the chest, sitting still until the chest opens!
                val rp = runInProgress.value
                val nodP = dropNodProgress.value
                val dropP = keyDropProgress.value
                val stepBackP = stepBackProgress.value
                val sitP = sitProgress.value
                val pAlpha = puppyAlpha.value

                // Phase 1: Trots diagonally from far BACK-LEFT (small) -> FRONT-LEFT beside chest (full size)!
                val startX = chestGeo.chestLeft - 92.dp.toPx() * wFactor
                val startY = chestGeo.baseBottom - 126.dp.toPx()
                val arriveX = chestGeo.chestLeft - 8.dp.toPx() * wFactor
                val arriveY = chestGeo.baseBottom + 28.dp.toPx()
                val flankCurveX = -sin(rp * PI.toFloat()) * 16.dp.toPx() * wFactor
                val runFootX = lerpChestFloat(startX, arriveX, rp) + flankCurveX
                val runFootY = lerpChestFloat(startY, arriveY, rp)
                val runScale = lerpChestFloat(0.36f, 0.74f, rp)

                // Phase 3: Slow careful backward-stepping (4 gentle tip-toe steps) to sit beside the chest
                val watchX = chestGeo.chestLeft - 44.dp.toPx() * wFactor
                val watchY = chestGeo.baseBottom + 14.dp.toPx()
                val isSteppingBack = stepBackP in 0.005f..0.995f
                val backStepWave = stepBackP * 4f * PI.toFloat()
                val stepBackBounce = if (isSteppingBack) {
                    abs(sin(backStepWave)) * 4.2.dp.toPx()
                } else {
                    0f
                }
                val backWaddleDeg = if (isSteppingBack) {
                    sin(backStepWave) * 2.8f
                } else {
                    0f
                }

                val puppyFootX = lerpChestFloat(runFootX, watchX, stepBackP) + nodP * 10.dp.toPx()
                val puppyGroundY = lerpChestFloat(runFootY, watchY, stepBackP)
                val pScale = lerpChestFloat(runScale, 0.58f, stepBackP)

                val stepPhase = rp * 7.5f * PI.toFloat()
                val isGalloping = rp < 0.985f
                val runStrideBounce = if (isGalloping && rp > 0.01f) {
                    abs(sin(stepPhase)) * 5.5.dp.toPx() * pScale
                } else {
                    0f
                }
                val puppyFootY = puppyGroundY - runStrideBounce - stepBackBounce

                // Unified sprite body & chibi head proportions; seated posture lifts chest slightly so
                // straight chubby front legs and torso are clearly visible in the exact same line-art style.
                val spriteSizePx = 264.dp.toPx() * pScale
                val unit = 104.dp.toPx() * 0.86f * pScale
                val headW = unit * character.headScaleAtRest
                val headH = headW / character.aspectRatio

                val barkPulse = computeDoubleBarkPulse(barkProgress.value)
                val tongueP = happyTongueProgress.value.coerceIn(0f, 1.12f)
                val barkHeadBobPx = -4.2.dp.toPx() * barkPulse

                val strideBobPx = if (isGalloping) -abs(sin(stepPhase)) * 4.5.dp.toPx() * pScale else 0f
                val standingNeckY = puppyFootY - spriteSizePx * 0.395f
                val standingHeadBottomY = standingNeckY + headH * 0.25f + strideBobPx + nodP * 12.dp.toPx()
                // Keep head locked seamlessly to the exact same sprite neck height when seated (zero vertical jump!)
                val seatedHeadBottomY = (puppyGroundY - spriteSizePx * 0.395f) + headH * 0.25f - 2.dp.toPx() + barkHeadBobPx
                val headBottomY = lerpChestFloat(standingHeadBottomY, seatedHeadBottomY, sitP)
                val headTopY = headBottomY - headH
                val headLeft = puppyFootX - headW * 0.50f
                val headCenter = Offset(puppyFootX, headTopY + headH * 0.50f)

                val keyFullLength = chestGeo.u * 0.37f
                // Full-proportioned key aligned so ONLY the bare smooth middle shaft sits in the puppy's mouth
                // (bow & collars stay completely clear to the right; teeth stay completely clear to the left!)
                val keyInMouthLength = (headW * 0.86f).coerceIn(keyFullLength * 0.84f, keyFullLength * 1.12f)
                val keyStillInMouth = dropP < 0.02f

                val headTiltDeg = when {
                    isGalloping -> sin(stepPhase) * 2.4f + 2.0f
                    nodP > 0.01f -> nodP * 12f
                    isSteppingBack -> backWaddleDeg * 1.15f
                    barkPulse > 0.01f -> 6.5f * barkPulse
                    else -> 0f
                }

                // Exact bare-shaft grip: in drawRewardKey, bare smooth shaft sits at +0.135*L from center;
                // after scaleX = -1f flip, shifting center right by +0.135*L puts the bare shaft dead-center in the mouth!
                val mouthLocalPos = character.landmarks.toCanvasOffset(
                    nx = 0.515f,
                    ny = 0.740f,
                    imgLeft = headLeft,
                    imgTop = headTopY,
                    imgW = headW,
                    imgH = headH
                )
                val keyMouthLocalCenter = Offset(
                    x = mouthLocalPos.x + keyInMouthLength * 0.135f,
                    y = mouthLocalPos.y
                )
                val tiltRad = headTiltDeg * (PI / 180.0)
                val relMx = keyMouthLocalCenter.x - headCenter.x
                val relMy = keyMouthLocalCenter.y - headCenter.y
                val mouthReleaseWorldPos = Offset(
                    x = headCenter.x + (relMx * cos(tiltRad) - relMy * sin(tiltRad)).toFloat(),
                    y = headCenter.y + (relMx * sin(tiltRad) + relMy * cos(tiltRad)).toFloat()
                )

                // =========================================================================
                // CONSISTENT FOREGROUND DEPTH ORDER (ZERO CHEST PENETRATION / Z-POP!)
                //   1. Monthly Treasure Chest (with piled tier treasure inside cavity)
                //   2. Puppy cleanly beside the left side of the chest (slow 뒷걸음질 -> seated still -> tail wag!)
                //   3. Dropped Key -> Lift & Turn Front-On -> Thin Edge-On Insert -> Clockwise 90° Turn!
                //   4. Opening Shimmer & Sparkle Burst over the piled treasure
                // =========================================================================
                val squashY = chestSquash.value
                val squashX = 2f - squashY
                val chestPivot = Offset(chestGeo.cx, chestGeo.baseBottom)
                withTransform({
                    if (abs(squashY - 1f) > 0.001f) {
                        scale(scaleX = squashX, scaleY = squashY, pivot = chestPivot)
                    }
                }) {
                    drawMonthlyRewardChest(
                        tier = request.tier,
                        openProgress = openP,
                        lockPopProgress = lockPopProgress.value,
                        glowPhase = glowPhase,
                        seamGlowAlpha = seamGlow.value,
                        lockShakeOffsetPx = lockShakePx.value,
                        silhouetteRiseProgress = riseP,
                        scratch = chestScratch,
                        bounds = chestRect,
                        shackleUnlockProgress = shackleUnlockProgress.value
                    )
                }

                if (pAlpha > 0.01f) {
                    // Subtle dust puffs trailing behind paws while trotting diagonally in from back-left
                    if (isGalloping && rp in 0.06f..0.94f) {
                        drawRunDustPuffs(
                            footX = puppyFootX,
                            groundY = puppyGroundY,
                            scale = pScale,
                            phase = rp * 7.5f,
                            isDark = isDark
                        )
                    }

                    // Grounded soft contact shadow directly under puppy's floor plane
                    val liftRatio = ((runStrideBounce + stepBackBounce) / 85.dp.toPx()).coerceIn(0f, 0.35f)
                    val seatedShadowBonus = 1f + sitP * 0.14f
                    val shadowCenterX = puppyFootX - sitP * unit * 0.10f
                    val shadowRx = 72.dp.toPx() * pScale * seatedShadowBonus * (1f - liftRatio * 0.55f)
                    val shadowRy = shadowRx * 0.32f
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF2B231E).copy(alpha = 0.22f * pAlpha),
                                Color(0xFF2B231E).copy(alpha = 0.09f * pAlpha),
                                Color.Transparent
                            ),
                            center = Offset(shadowCenterX, puppyGroundY + 3.dp.toPx() * pScale),
                            radius = (shadowRx * 1.08f).coerceAtLeast(1f)
                        ),
                        topLeft = Offset(shadowCenterX - shadowRx, puppyGroundY + 3.dp.toPx() * pScale - shadowRy),
                        size = Size(shadowRx * 2f, shadowRy * 2f)
                    )

                    // BODY RENDERING:
                    // - Running / slow backward-stepping (reverse frames + waddle) / dropping key: unified gallopFrames
                    // - Seated beside chest (`sitP >= 0.05f`): kitbashed SeatedBodySprites built DIRECTLY from
                    //   `itv_gallop_front_06` (100% real artist torso, straight front legs, paws, and fluffy tail!)
                    //   so legs & ink outlines are pixel-for-pixel identical to walk-in; sits completely still
                    //   until the chest opens (`openP > 0.12f`), then wags tail joyfully!
                    val bodyLeft = (puppyFootX - spriteSizePx * 0.50f).roundToInt()
                    val bodyTop = (puppyFootY - spriteSizePx * 0.90f).roundToInt()
                    val dim = spriteSizePx.roundToInt().coerceAtLeast(1)
                    val seatedSprites = seatedBodySprites
                    if (sitP >= 0.05f && seatedSprites != null) {
                        val sitSettle = ((sitP - 0.05f) / 0.95f).coerceIn(0f, 1f)
                        val wagStrength = ((openP - 0.12f) / 0.32f).coerceIn(0f, 1f)
                        val tailWagDeg = if (wagStrength > 0.01f) {
                            sin(glowPhase * 12f * PI.toFloat()) * 24f * wagStrength
                        } else {
                            0f
                        }

                        // 1) Real extracted fluffy cloud tail behind left hip (wags only after chest opens!)
                        val tailPivot = Offset(
                            x = bodyLeft + dim * seatedSprites.tailPivotNx,
                            y = bodyTop + dim * seatedSprites.tailPivotNy
                        )
                        withTransform({
                            if (abs(tailWagDeg) > 0.05f) {
                                rotate(degrees = tailWagDeg, pivot = tailPivot)
                            }
                        }) {
                            drawImage(
                                image = seatedSprites.tail,
                                dstOffset = IntOffset(bodyLeft, bodyTop),
                                dstSize = IntSize(dim, dim),
                                alpha = pAlpha * (0.35f + 0.65f * sitSettle)
                            )
                        }

                        // Crisp wag-motion arcs right outside the tail tip ONLY after chest opens
                        if (wagStrength > 0.15f) {
                            val wagColor = character.outlineColor.copy(
                                alpha = (0.34f * wagStrength * pAlpha).coerceIn(0f, 0.40f)
                            )
                            val wagStroke = Stroke(
                                width = (spriteSizePx * 0.010f).coerceIn(1.3f, 2.2.dp.toPx()),
                                cap = StrokeCap.Round
                            )
                            val wagCenter = Offset(bodyLeft + dim * 0.22f, bodyTop + dim * 0.68f)
                            val rInner = dim * 0.088f
                            val rOuter = dim * 0.128f
                            drawArc(
                                color = wagColor,
                                startAngle = 165f,
                                sweepAngle = 62f,
                                useCenter = false,
                                topLeft = Offset(wagCenter.x - rInner, wagCenter.y - rInner),
                                size = Size(rInner * 2f, rInner * 2f),
                                style = wagStroke
                            )
                            drawArc(
                                color = wagColor.copy(alpha = wagColor.alpha * 0.72f),
                                startAngle = 172f,
                                sweepAngle = 52f,
                                useCenter = false,
                                topLeft = Offset(wagCenter.x - rOuter, wagCenter.y - rOuter),
                                size = Size(rOuter * 2f, rOuter * 2f),
                                style = wagStroke
                            )
                        }

                        // 2) Tucked seated hind haunches + real cropped `06` hind paws smoothly unfolding behind torso
                        val hindPivot = Offset(bodyLeft + dim * 0.50f, bodyTop + dim * 0.88f)
                        val hindScaleX = 0.72f + 0.28f * sitSettle
                        val hindScaleY = 0.84f + 0.16f * sitSettle
                        val hindDropY = (1f - sitSettle) * (-dim * 0.025f)
                        withTransform({
                            translate(left = 0f, top = hindDropY)
                            scale(scaleX = hindScaleX, scaleY = hindScaleY, pivot = hindPivot)
                        }) {
                            drawImage(
                                image = seatedSprites.hindLegs,
                                dstOffset = IntOffset(bodyLeft, bodyTop),
                                dstSize = IntSize(dim, dim),
                                alpha = pAlpha * sitSettle
                            )
                        }

                        // 3) 100% real artist torso + two straight planted front legs from `itv_gallop_front_06`!
                        drawImage(
                            image = seatedSprites.frontBody,
                            dstOffset = IntOffset(bodyLeft, bodyTop),
                            dstSize = IntSize(dim, dim),
                            alpha = pAlpha
                        )
                    } else {
                        val bodyBmp: ImageBitmap? = when {
                            isGalloping && gallopFrames.isNotEmpty() -> {
                                val frameIdx = ((rp * 15f).toInt()).mod(gallopFrames.size)
                                gallopFrames[frameIdx]
                            }
                            isSteppingBack && gallopFrames.isNotEmpty() -> {
                                // Reverse frame order at gentle pace for authentic backward stepping (뒷걸음질)!
                                val revIdx = ((stepBackP * 6.5f).toInt()).mod(gallopFrames.size)
                                gallopFrames[gallopFrames.size - 1 - revIdx]
                            }
                            gallopFrames.isNotEmpty() -> gallopFrames.last()
                            else -> null
                        }
                        bodyBmp?.let { bmp ->
                            withTransform({
                                if (abs(backWaddleDeg) > 0.05f) {
                                    rotate(degrees = backWaddleDeg, pivot = Offset(puppyFootX, puppyFootY))
                                }
                            }) {
                                drawImage(
                                    image = bmp,
                                    dstOffset = IntOffset(bodyLeft, bodyTop),
                                    dstSize = IntSize(dim, dim),
                                    alpha = pAlpha
                                )
                            }
                        }
                    }

                    // Exact stamp-puppy chibi head + cheerful GOLD face + matching mouth gripping key!
                    withTransform({
                        rotate(degrees = headTiltDeg, pivot = headCenter)
                    }) {
                        simpleHeadBitmap?.let { bmp ->
                            drawImage(
                                image = bmp,
                                dstOffset = IntOffset(headLeft.roundToInt(), headTopY.roundToInt()),
                                dstSize = IntSize(
                                    headW.roundToInt().coerceAtLeast(1),
                                    headH.roundToInt().coerceAtLeast(1)
                                ),
                                alpha = pAlpha
                            )
                        }

                        // 1) Behind-key face parts: rosy cheeks, cheerful ^ ^ eyes, and subtle mouth shadow behind the shaft
                        drawStampGoldFaceUpper(
                            character = character,
                            imgLeft = headLeft,
                            imgTop = headTopY,
                            imgW = headW,
                            imgH = headH,
                            isBitingKey = keyStillInMouth,
                            alpha = pAlpha,
                            scratch = puppyScratch
                        )

                        // 2) Full unclipped key clamped by its smooth center shaft (bow protrudes right, teeth protrude left!)
                        if (keyStillInMouth) {
                            val keyBobRot = -4f + if (isGalloping) sin(stepPhase) * 2.5f else nodP * 4f
                            withTransform({
                                scale(scaleX = -1f, scaleY = 1f, pivot = keyMouthLocalCenter)
                            }) {
                                drawRewardKey(
                                    tier = request.tier,
                                    center = keyMouthLocalCenter,
                                    length = keyInMouthLength,
                                    rotationDeg = -keyBobRot,
                                    alpha = pAlpha
                                )
                            }
                        }

                        // 3) Front-of-key face parts:
                        //    - gripping key -> smooth upper lip
                        //    - waiting/sitting -> closed happy smile (no tongue!)
                        //    - chest opened -> joyful 2x bark + sound waves -> bright tongue-out smile!
                        drawStampGoldFaceLowerAndNose(
                            character = character,
                            imgLeft = headLeft,
                            imgTop = headTopY,
                            imgW = headW,
                            imgH = headH,
                            isBitingKey = keyStillInMouth,
                            barkPulse = barkPulse,
                            tongueProgress = tongueP,
                            alpha = pAlpha,
                            scratch = puppyScratch
                        )
                    }
                }

                // 3. Dropped Key -> Lift & Turn Front-On -> Thin Edge-On Insert -> Clockwise 90° Turn!
                val lp = lockPopProgress.value
                if (!keyStillInMouth && lp < 0.94f) {
                    val liftP = keyLiftProgress.value
                    val insertP = keyInsertProgress.value
                    val turnP = keyTurnProgress.value
                    val shakeX = lockShakePx.value
                    val popArcX = lp * chestGeo.u * 0.14f
                    val popArcY = -sin(lp * PI.toFloat()) * chestGeo.u * 0.16f + lp * lp * chestGeo.u * 0.18f
                    val liveKeyhole = Offset(
                        x = chestGeo.keyholeCenter.x + shakeX + popArcX,
                        y = chestGeo.keyholeCenter.y + popArcY
                    )
                    // Lands cleanly in front of chest, 100% clear of the puppy watching on the left!
                    val keyGroundPos = Offset(chestGeo.cx + 22.dp.toPx() * wFactor, chestGeo.baseBottom + 24.dp.toPx())
                    // Pre-insertion hover position slightly forward/below keyhole before pushing straight into lock (-Z)
                    val preInsertPos = Offset(liveKeyhole.x, liveKeyhole.y + 4.dp.toPx())

                    if (liftP < 0.005f) {
                        // Phase 2: Key arcs smoothly from exact rotated mouth position onto the ground in front of chest!
                        val arcY = sin(dropP * PI.toFloat()) * 20.dp.toPx()
                        val bounceY = if (dropP > 0.72f) {
                            sin(((dropP - 0.72f) / 0.28f) * PI.toFloat()) * 5.5.dp.toPx()
                        } else {
                            0f
                        }
                        val kx = lerpChestFloat(mouthReleaseWorldPos.x, keyGroundPos.x, dropP)
                        val ky = lerpChestFloat(mouthReleaseWorldPos.y, keyGroundPos.y, dropP) - arcY - bounceY
                        val kRot = lerpChestFloat(headTiltDeg - 4f, 6f, dropP)
                        val kLen = lerpChestFloat(keyInMouthLength, keyFullLength * 0.90f, dropP)

                        // Ground contact shadow beneath the resting key
                        val shadowAlpha = (0.06f + 0.18f * dropP).coerceIn(0f, 0.24f)
                        drawOval(
                            color = Color(0xFF2B231E).copy(alpha = shadowAlpha),
                            topLeft = Offset(kx - kLen * 0.38f, keyGroundPos.y + 5.dp.toPx()),
                            size = Size(kLen * 0.76f, 7.dp.toPx())
                        )
                        val kCenter = Offset(kx, ky)
                        withTransform({
                            rotate(degrees = kRot, pivot = kCenter)
                            scale(scaleX = -1f, scaleY = 1f, pivot = kCenter)
                        }) {
                            drawRewardKey(
                                tier = request.tier,
                                center = kCenter,
                                length = kLen,
                                rotationDeg = 0f
                            )
                        }
                        if (dropP > 0.74f) {
                            val glintA = sin(((dropP - 0.74f) / 0.26f) * PI.toFloat()).coerceIn(0f, 1f)
                            drawFourPointSparkle(
                                center = Offset(keyGroundPos.x + kLen * 0.20f, keyGroundPos.y - 8.dp.toPx()),
                                radius = 7.dp.toPx(),
                                color = lightSpec.coreColor,
                                alpha = glintA
                            )
                        }
                    } else if (insertP < 0.005f) {
                        // Phase 4a: Key levitates up to front keyhole & turns 3D-inward so only its thin edge faces the viewer!
                        val liftArcX = sin(liftP * PI.toFloat()) * 14.dp.toPx()
                        val liftArcY = -sin(liftP * PI.toFloat()) * 10.dp.toPx()
                        val kx = lerpChestFloat(keyGroundPos.x, preInsertPos.x, liftP) + liftArcX
                        val ky = lerpChestFloat(keyGroundPos.y, preInsertPos.y, liftP) + liftArcY

                        // Fading floor shadow as key lifts into the air
                        val floorShadowA = (0.20f * (1f - liftP)).coerceIn(0f, 0.20f)
                        if (floorShadowA > 0.01f) {
                            drawOval(
                                color = Color(0xFF2B231E).copy(alpha = floorShadowA),
                                topLeft = Offset(keyGroundPos.x - keyFullLength * 0.34f, keyGroundPos.y + 5.dp.toPx()),
                                size = Size(keyFullLength * 0.68f, 6.5.dp.toPx())
                            )
                        }

                        // Soft magical aura around floating key
                        val auraA = (0.34f * sin(liftP * PI.toFloat())).coerceIn(0f, 0.38f)
                        if (auraA > 0.01f) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(lightSpec.midColor.copy(alpha = auraA), Color.Transparent),
                                    center = Offset(kx, ky),
                                    radius = keyFullLength * 0.52f
                                ),
                                radius = keyFullLength * 0.52f,
                                center = Offset(kx, ky)
                            )
                        }

                        // Perspective transition: broadside key turns straight into the chest (-Z), revealing thin edge-on bow!
                        val turnIntoLockT = ((liftP - 0.12f) / 0.66f).coerceIn(0f, 1f)
                        val broadsideAlpha = (1f - ((liftP - 0.56f) / 0.20f).coerceIn(0f, 1f))
                        val edgeOnAlpha = ((liftP - 0.52f) / 0.24f).coerceIn(0f, 1f)

                        if (broadsideAlpha > 0.01f) {
                            val perspScaleX = (cos(turnIntoLockT * PI * 0.5).toFloat()).coerceIn(0.08f, 1f)
                            val kRot = lerpChestFloat(6f, 0f, turnIntoLockT)
                            val kLen = lerpChestFloat(keyFullLength * 0.90f, keyFullLength * 0.96f, liftP)
                            val kCenter = Offset(kx, ky)
                            withTransform({
                                rotate(degrees = kRot, pivot = kCenter)
                                scale(scaleX = -perspScaleX, scaleY = 1f, pivot = kCenter)
                            }) {
                                drawRewardKey(
                                    tier = request.tier,
                                    center = kCenter,
                                    length = kLen,
                                    rotationDeg = 0f,
                                    alpha = broadsideAlpha
                                )
                            }
                        }
                        if (edgeOnAlpha > 0.01f) {
                            drawFrontEdgeOnKey(
                                tier = request.tier,
                                center = Offset(kx, ky),
                                keyLength = keyFullLength,
                                depthScale = lerpChestFloat(1.10f, 1.24f, edgeOnAlpha),
                                rotationDeg = 0f,
                                alpha = edgeOnAlpha
                            )
                        }
                    } else {
                        // Phase 4b -> 4c -> 4d: Front-facing THIN EDGE-ON key pushes straight INTO liveKeyhole (-Z)
                        // and rotates strictly CLOCKWISE 90° (0° vertical | -> +90° horizontal —)!
                        val keyAlpha = (1f - lp * 1.08f).coerceIn(0f, 1f)
                        val insertEase = 1f - (1f - insertP) * (1f - insertP)
                        val keyCenter = Offset(
                            x = liveKeyhole.x,
                            y = lerpChestFloat(preInsertPos.y, liveKeyhole.y, insertEase)
                        )
                        // Perspective shrink as the key pushes straight away from the viewer into the front lock!
                        val depthScale = lerpChestFloat(1.24f, 0.92f, insertEase)
                        // Exact CLOCKWISE 90° rotation around the keyhole center (+90° in Android Canvas = clockwise!)
                        val clockwiseAngleDeg = 90f * turnP + lp * 28f

                        // Crisp clockwise 90° motion arc from 12 o'clock (-90°) clockwise to 3 o'clock (0°)!
                        if (turnP > 0.03f && keyAlpha > 0.02f) {
                            val arcR = chestGeo.lockHeight * 0.94f
                            val arcAlpha = (sin(turnP * PI.toFloat()) * 0.90f * keyAlpha).coerceIn(0f, 1f)
                            drawArc(
                                color = lightSpec.coreColor.copy(alpha = arcAlpha),
                                startAngle = -90f,
                                sweepAngle = 90f * turnP,
                                useCenter = false,
                                topLeft = Offset(liveKeyhole.x - arcR, liveKeyhole.y - arcR),
                                size = Size(arcR * 2f, arcR * 2f),
                                style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }

                        // Soft shadow right at the keyhole collar as the key seats flush into the lock
                        if (insertP > 0.25f) {
                            val collarA = ((insertP - 0.25f) / 0.75f * 0.45f * keyAlpha).coerceIn(0f, 0.45f)
                            drawCircle(
                                color = Color(0xFF1A120E).copy(alpha = collarA),
                                radius = chestGeo.keyholeRadius * 1.35f,
                                center = liveKeyhole
                            )
                        }

                        // Front-view thin metallic edge of the inserted key (never shows flat broadside silhouette!)
                        drawFrontEdgeOnKey(
                            tier = request.tier,
                            center = keyCenter,
                            keyLength = keyFullLength,
                            depthScale = depthScale,
                            rotationDeg = clockwiseAngleDeg,
                            alpha = keyAlpha
                        )

                        // Crisp seating click glint when key pushes home
                        if (insertP > 0.72f && turnP < 0.20f) {
                            val seatGlint = sin(((insertP - 0.72f) / 0.28f) * PI.toFloat()).coerceIn(0f, 1f)
                            drawFourPointSparkle(
                                center = liveKeyhole,
                                radius = 10.dp.toPx(),
                                color = lightSpec.coreColor,
                                alpha = seatGlint
                            )
                        }

                        // Bright unlock sparkles right on the keyhole & popping shackle as clockwise 90° turn completes!
                        if (turnP > 0.55f && keyAlpha > 0.05f) {
                            val clickSpark = sin(((turnP - 0.55f) / 0.45f) * PI.toFloat()).coerceIn(0f, 1f)
                            drawFourPointSparkle(
                                center = Offset(liveKeyhole.x + 11.dp.toPx(), liveKeyhole.y - 16.dp.toPx()),
                                radius = 12.dp.toPx(),
                                color = lightSpec.coreColor,
                                alpha = clickSpark
                            )
                            drawFourPointSparkle(
                                center = Offset(liveKeyhole.x - 12.dp.toPx(), liveKeyhole.y - 10.dp.toPx()),
                                radius = 7.5.dp.toPx(),
                                color = lightSpec.midColor,
                                alpha = clickSpark * 0.92f
                            )
                        }
                    }
                }

                // 4. Tier-Scaled Opening Light Shockwave & Sparkle Burst over the piled treasure!
                val bp = burstProgress.value
                if (bp > 0.01f) {
                    drawTierOpeningBurst(
                        origin = treasureWorldCenter,
                        progress = bp,
                        tier = request.tier,
                        spec = lightSpec,
                        chestSize = chestSize
                    )
                }
            }
        }
    }
}

private fun lerpChestFloat(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction

@Composable
private fun RewardChip(
    label: String,
    value: String,
    accent: Color,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (leadingIcon != null) {
                leadingIcon()
            }
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
        }
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (LocalDarkTheme.current) Color(0xFFA6B7A9) else Color(0xFF61564B)
        )
    }
}

private fun DrawScope.drawRunDustPuffs(
    footX: Float,
    groundY: Float,
    scale: Float,
    phase: Float,
    isDark: Boolean
) {
    val puffColor = if (isDark) Color(0xFFD5E0D8) else Color(0xFFB5A798)
    for (i in 0 until 3) {
        val p = (phase + i * 0.33f) % 1f
        val side = if (i % 2 == 0) -1f else 1f
        val px = footX + side * (16f + p * 22f).dp.toPx() * scale
        val py = groundY - p * 15.dp.toPx() * scale
        val r = (4.0f + p * 6.0f).dp.toPx() * scale
        val a = ((1f - p) * 0.28f).coerceIn(0f, 0.30f)
        drawCircle(
            color = puffColor.copy(alpha = a),
            radius = r,
            center = Offset(px, py)
        )
    }
}

/**
 * Draws the front-on THIN EDGE-ON profile of a key inserted straight into a front-facing lock (-Z).
 * Looking straight at the front of the chest, only the slim metallic edge thickness of the key bow
 * and its central cylindrical hub are visible — rotating smoothly clockwise 0° (|) -> +90° (—).
 */
private fun DrawScope.drawFrontEdgeOnKey(
    tier: MonthlyChestTier,
    center: Offset,
    keyLength: Float,
    depthScale: Float,
    rotationDeg: Float,
    alpha: Float
) {
    val bowH = keyLength * 0.44f * depthScale
    val edgeW = (keyLength * 0.084f * depthScale).coerceAtLeast(3.2.dp.toPx())
    val strokeW = (edgeW * 0.32f).coerceIn(1.3.dp.toPx(), 2.8.dp.toPx())
    val ink = Color(0xFF2B231E).copy(alpha = alpha)

    val (lightCol, midCol, darkCol, gemCol) = when (tier) {
        MonthlyChestTier.BRONZE -> arrayOf(
            Color(0xFFB3BCC4), Color(0xFF6B747E), Color(0xFF393F46), Color(0xFFD9985A)
        )
        MonthlyChestTier.SILVER -> arrayOf(
            Color(0xFFFFFFFF), Color(0xFFC4D6E4), Color(0xFF6B8599), Color(0xFF34D7F5)
        )
        MonthlyChestTier.GOLD -> arrayOf(
            Color(0xFFFFF4A3), Color(0xFFE3AE2C), Color(0xFF945F08), Color(0xFFF04174)
        )
    }

    withTransform({
        translate(left = center.x, top = center.y)
        rotate(degrees = rotationDeg, pivot = Offset.Zero)
    }) {
        // 1) Soft depth drop shadow behind the protruding edge-on key handle
        drawRoundRect(
            color = Color(0xFF1A120E).copy(alpha = 0.26f * alpha),
            topLeft = Offset(-edgeW * 0.5f + 2.dp.toPx(), -bowH * 0.5f + 2.5.dp.toPx()),
            size = Size(edgeW, bowH),
            cornerRadius = CornerRadius(edgeW * 0.5f, edgeW * 0.5f)
        )

        // 2) Subtle central shaft collar hub anchoring straight into the keyhole center
        val hubR = edgeW * 0.68f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(lightCol, midCol, darkCol),
                center = Offset(-hubR * 0.2f, -hubR * 0.2f),
                radius = hubR * 1.4f
            ),
            radius = hubR,
            center = Offset.Zero,
            alpha = alpha
        )
        drawCircle(color = ink, radius = hubR, center = Offset.Zero, style = Stroke(width = strokeW))

        // 3) Thin vertical edge-on profile of the key bow (only metallic thickness visible from front!)
        val edgeBrush = Brush.horizontalGradient(
            colors = listOf(darkCol, lightCol, midCol, darkCol),
            startX = -edgeW * 0.5f,
            endX = edgeW * 0.5f
        )
        drawRoundRect(
            brush = edgeBrush,
            topLeft = Offset(-edgeW * 0.5f, -bowH * 0.5f),
            size = Size(edgeW, bowH),
            cornerRadius = CornerRadius(edgeW * 0.5f, edgeW * 0.5f),
            alpha = alpha
        )

        // 4) Subtle raised tier edge-profile accents (strictly thin edge-on!)
        when (tier) {
            MonthlyChestTier.BRONZE -> {
                // Slightly wider iron knuckle bumps at top & bottom of the bone-ring edge
                val capH = edgeW * 0.72f
                val capW = edgeW * 1.18f
                for (sign in floatArrayOf(-1f, 1f)) {
                    val cy = sign * (bowH * 0.38f)
                    drawRoundRect(
                        brush = edgeBrush,
                        topLeft = Offset(-capW * 0.5f, cy - capH * 0.5f),
                        size = Size(capW, capH),
                        cornerRadius = CornerRadius(capH * 0.5f, capH * 0.5f),
                        alpha = alpha
                    )
                    drawRoundRect(
                        color = ink,
                        topLeft = Offset(-capW * 0.5f, cy - capH * 0.5f),
                        size = Size(capW, capH),
                        cornerRadius = CornerRadius(capH * 0.5f, capH * 0.5f),
                        style = Stroke(width = strokeW * 0.85f)
                    )
                }
            }
            MonthlyChestTier.SILVER, MonthlyChestTier.GOLD -> {
                // Slim jeweled ridge glint right at the center of the metallic edge
                val gemH = bowH * 0.24f
                val gemW = edgeW * 0.62f
                drawRoundRect(
                    color = gemCol.copy(alpha = 0.92f * alpha),
                    topLeft = Offset(-gemW * 0.5f, -gemH * 0.5f),
                    size = Size(gemW, gemH),
                    cornerRadius = CornerRadius(gemW * 0.5f, gemW * 0.5f)
                )
            }
        }

        // Crisp bright metallic specular ridge running along the thin front rim
        drawLine(
            color = Color.White.copy(alpha = 0.78f * alpha),
            start = Offset(-edgeW * 0.14f, -bowH * 0.36f),
            end = Offset(-edgeW * 0.14f, bowH * 0.36f),
            strokeWidth = (edgeW * 0.22f).coerceAtLeast(1.1f),
            cap = StrokeCap.Round
        )

        // Clean ink outline around the thin edge profile
        drawRoundRect(
            color = ink,
            topLeft = Offset(-edgeW * 0.5f, -bowH * 0.5f),
            size = Size(edgeW, bowH),
            cornerRadius = CornerRadius(edgeW * 0.5f, edgeW * 0.5f),
            style = Stroke(width = strokeW)
        )
    }
}

/**
 * Exact 1:1 cheerful GOLD face from `DailyStampRitualOverlay.drawPuppyLiveExpression` (upper layer
 * drawn BEHIND the key shaft): rosy cheeks, joyful arched eyes (^ ^), and subtle mouth cavity when biting.
 */
private fun DrawScope.drawStampGoldFaceUpper(
    character: StampCharacterSpec,
    imgLeft: Float,
    imgTop: Float,
    imgW: Float,
    imgH: Float,
    isBitingKey: Boolean,
    alpha: Float,
    scratch: PuppyStageScratch
) {
    fun pt(nx: Float, ny: Float): Offset =
        character.landmarks.toCanvasOffset(nx, ny, imgLeft, imgTop, imgW, imgH)

    val outline = character.outlineColor.copy(alpha = alpha)
    val lineW = (imgW * 0.028f).coerceAtLeast(2.4f)
    val stroke = Stroke(width = lineW, cap = StrokeCap.Round, join = StrokeJoin.Round)

    // Rosy cheerful cheeks (exact GOLD stamp coordinates & color!)
    val blushColor = Color(0xFFFF9DB2).copy(alpha = 0.42f * alpha)
    val lBlush = pt(0.325f, 0.595f)
    val rBlush = pt(0.705f, 0.595f)
    drawOval(blushColor, topLeft = Offset(lBlush.x - imgW * 0.045f, lBlush.y - imgH * 0.024f), size = Size(imgW * 0.09f, imgH * 0.048f))
    drawOval(blushColor, topLeft = Offset(rBlush.x - imgW * 0.045f, rBlush.y - imgH * 0.024f), size = Size(imgW * 0.09f, imgH * 0.048f))

    // Exact cheerful arched smiling eyes (^ ^)
    val l0 = pt(0.355f, 0.535f)
    val lc = pt(0.405f, 0.445f)
    val l1 = pt(0.455f, 0.535f)
    scratch.path1.apply {
        rewind()
        moveTo(l0.x, l0.y)
        quadraticTo(lc.x, lc.y, l1.x, l1.y)
    }
    drawPath(scratch.path1, color = outline, style = stroke)

    val r0 = pt(0.575f, 0.535f)
    val rc = pt(0.625f, 0.445f)
    val r1 = pt(0.675f, 0.535f)
    scratch.path2.apply {
        rewind()
        moveTo(r0.x, r0.y)
        quadraticTo(rc.x, rc.y, r1.x, r1.y)
    }
    drawPath(scratch.path2, color = outline, style = stroke)

    // When holding the key in its mouth, draw a compact soft mouth opening right behind the bare center shaft
    if (isBitingKey) {
        val mc = pt(0.515f, 0.746f)
        val mw = imgW * 0.088f
        val mh = imgH * 0.046f
        drawOval(
            color = Color(0xFF8C3B4E).copy(alpha = 0.62f * alpha),
            topLeft = Offset(mc.x - mw * 0.5f, mc.y - mh * 0.5f),
            size = Size(mw, mh)
        )
    }
}

/**
 * Two crisp rhythmic celebratory barks over [progress] in 0f..1f:
 * - Bark 1: 0.00..0.44
 * - Pause:  0.44..0.52
 * - Bark 2: 0.52..0.96
 */
private fun computeDoubleBarkPulse(progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    return when {
        p in 0.001f..0.44f -> sin(((p / 0.44f) * PI)).toFloat().coerceIn(0f, 1f)
        p in 0.52f..0.96f -> sin((((p - 0.52f) / 0.44f) * PI)).toFloat().coerceIn(0f, 1f)
        else -> 0f
    }
}

/**
 * Exact 1:1 cheerful face (lower/front layer drawn IN FRONT OF the key shaft):
 * - When biting key: ONLY the narrow center of the bare key shaft (`nx = 0.462..0.568`) is tucked
 *   behind the character's smooth white upper lip (`mL -> mC -> mR`).
 * - After dropping key & sitting beside chest: warm closed `'w'` smile (NO tongue yet!).
 * - Right after chest opens (`barkPulse > 0.06f`): joyful rounded barking mouth + comic bark arcs (2x).
 * - After 2nd bark (`tongueProgress > 0.02f`): bright GOLD smile with playful pink tongue popping out!
 */
private fun DrawScope.drawStampGoldFaceLowerAndNose(
    character: StampCharacterSpec,
    imgLeft: Float,
    imgTop: Float,
    imgW: Float,
    imgH: Float,
    isBitingKey: Boolean,
    barkPulse: Float,
    tongueProgress: Float,
    alpha: Float,
    scratch: PuppyStageScratch
) {
    fun pt(nx: Float, ny: Float): Offset =
        character.landmarks.toCanvasOffset(nx, ny, imgLeft, imgTop, imgW, imgH)

    val outline = character.outlineColor.copy(alpha = alpha)
    val fur = character.furColor.copy(alpha = alpha)
    val thinW = (imgW * 0.022f).coerceAtLeast(1.9f)
    val thinStroke = Stroke(width = thinW, cap = StrokeCap.Round, join = StrokeJoin.Round)

    when {
        isBitingKey -> {
            // Tight white upper-lip mask strictly spanning the bare middle shaft (`nx = 0.462..0.568`)
            // so ZERO pixels of the key's bow, collar, or teeth are ever clipped!
            val mL = pt(0.456f, 0.696f)
            val mC = pt(0.515f, 0.736f)
            val mR = pt(0.574f, 0.696f)
            val topL = pt(0.464f, 0.674f)
            val topR = pt(0.566f, 0.674f)

            val upperMuzzleWhite = scratch.path1.apply {
                rewind()
                moveTo(mL.x, mL.y)
                lineTo(topL.x, topL.y)
                lineTo(topR.x, topR.y)
                lineTo(mR.x, mR.y)
                quadraticTo(mC.x, mC.y, mL.x, mL.y)
                close()
            }
            drawPath(upperMuzzleWhite, color = fur)

            // Character's clean smooth upper smile lip resting right along the top edge of the gripped bare shaft
            val mouthTop = scratch.path2.apply {
                rewind()
                moveTo(mL.x, mL.y)
                quadraticTo(mC.x, mC.y, mR.x, mR.y)
            }
            drawPath(mouthTop, color = outline, style = thinStroke)
        }

        barkPulse > 0.06f -> {
            // Joyful rounded "멍!" bark mouth (warm berry cavity + cute tiny pink inner tongue peek)
            val openW = imgW * (0.115f + 0.055f * barkPulse)
            val openH = imgH * (0.068f + 0.115f * barkPulse)
            val mc = pt(0.515f, 0.732f + 0.012f * barkPulse)
            val mouthTopLeft = Offset(mc.x - openW * 0.5f, mc.y - openH * 0.5f)
            drawOval(
                color = Color(0xFF9E3B55).copy(alpha = alpha),
                topLeft = mouthTopLeft,
                size = Size(openW, openH)
            )
            // Soft pink inner tongue curve at bottom of joyful open bark mouth
            val innerTongueW = openW * 0.62f
            val innerTongueH = openH * 0.42f
            drawOval(
                color = Color(0xFFFF88AB).copy(alpha = alpha),
                topLeft = Offset(mc.x - innerTongueW * 0.5f, mc.y + openH * 0.08f),
                size = Size(innerTongueW, innerTongueH)
            )
            drawOval(
                color = outline,
                topLeft = mouthTopLeft,
                size = Size(openW, openH),
                style = thinStroke
            )

            // Crisp celebratory bark sound-wave arcs radiating toward the chest!
            val waveOrigin = pt(0.84f, 0.58f)
            for (i in 0 until 2) {
                val r = imgW * (0.070f + i * 0.062f + barkPulse * 0.045f)
                val waveAlpha = (barkPulse * (0.92f - i * 0.24f) * alpha).coerceIn(0f, 1f)
                drawArc(
                    color = outline.copy(alpha = waveAlpha),
                    startAngle = -42f,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = Offset(waveOrigin.x - r, waveOrigin.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = thinW * 0.92f, cap = StrokeCap.Round)
                )
            }
        }

        tongueProgress > 0.02f -> {
            // Bright GOLD stamp smile with playful pink tongue smoothly popping out after the 2nd bark!
            val tScale = tongueProgress.coerceIn(0f, 1.12f)
            val tL = pt(0.465f, 0.700f)
            val tLB = pt(0.465f, 0.700f + 0.085f * tScale)
            val cL = pt(0.465f, 0.700f + 0.158f * tScale)
            val cR = pt(0.565f, 0.700f + 0.158f * tScale)
            val tRB = pt(0.565f, 0.700f + 0.085f * tScale)
            val tR = pt(0.565f, 0.700f)
            val tongue = scratch.path1.apply {
                rewind()
                moveTo(tL.x, tL.y)
                lineTo(tLB.x, tLB.y)
                cubicTo(cL.x, cL.y, cR.x, cR.y, tRB.x, tRB.y)
                lineTo(tR.x, tR.y)
                close()
            }
            drawPath(tongue, color = Color(0xFFFF7FA3).copy(alpha = alpha))
            drawPath(tongue, color = outline, style = thinStroke)
            if (tScale > 0.28f) {
                drawLine(
                    outline,
                    pt(0.515f, 0.715f),
                    pt(0.515f, 0.715f + 0.075f * tScale),
                    thinW * 0.72f,
                    StrokeCap.Round
                )
            }

            val mL = pt(0.415f, 0.675f)
            val mC = pt(0.515f, 0.725f)
            val mR = pt(0.615f, 0.675f)
            val mouthTop = scratch.path2.apply {
                rewind()
                moveTo(mL.x, mL.y)
                quadraticTo(mC.x, mC.y, mR.x, mR.y)
            }
            drawPath(mouthTop, color = outline, style = thinStroke)
        }

        else -> {
            // Warm smiling puppy mouth WITHOUT tongue while handing over the key & sitting beside the chest!
            val p0 = pt(0.422f, 0.692f)
            val c1 = pt(0.468f, 0.752f)
            val mid = pt(0.515f, 0.686f)
            val c2 = pt(0.562f, 0.752f)
            val p1 = pt(0.608f, 0.692f)
            val closedSmile = scratch.path2.apply {
                rewind()
                moveTo(p0.x, p0.y)
                quadraticTo(c1.x, c1.y, mid.x, mid.y)
                quadraticTo(c2.x, c2.y, p1.x, p1.y)
            }
            drawPath(closedSmile, color = outline, style = thinStroke)
        }
    }

    // Exact glossy dark puppy nose at (0.515, 0.612)
    val noseCenter = pt(0.515f, 0.612f)
    drawOval(
        color = outline,
        topLeft = Offset(noseCenter.x - imgW * 0.036f, noseCenter.y - imgH * 0.026f),
        size = Size(imgW * 0.072f, imgH * 0.052f)
    )
    drawOval(
        color = Color.White.copy(alpha = 0.55f * alpha),
        topLeft = Offset(noseCenter.x - imgW * 0.018f, noseCenter.y - imgH * 0.016f),
        size = Size(imgW * 0.018f, imgH * 0.011f)
    )
}

private fun DrawScope.drawTierOpeningBurst(
    origin: Offset,
    progress: Float,
    tier: MonthlyChestTier,
    spec: MysteryLightSpec,
    chestSize: Float
) {
    val colors = when (tier) {
        MonthlyChestTier.BRONZE -> BronzeBurstColors
        MonthlyChestTier.SILVER -> SilverBurstColors
        MonthlyChestTier.GOLD -> GoldBurstColors
    }
    val ringCount = when (tier) {
        MonthlyChestTier.BRONZE -> 1
        MonthlyChestTier.SILVER -> 2
        MonthlyChestTier.GOLD -> 3
    }
    val maxDist = chestSize * when (tier) {
        MonthlyChestTier.BRONZE -> 0.50f
        MonthlyChestTier.SILVER -> 0.68f
        MonthlyChestTier.GOLD -> 0.88f
    }

    // Expanding luminous shockwave rings
    for (rIdx in 0 until ringCount) {
        val rp = ((progress - rIdx * 0.11f) / (1f - rIdx * 0.11f)).coerceIn(0f, 1f)
        if (rp <= 0.01f) continue
        val ringR = maxDist * (0.20f + 0.88f * rp)
        val ringAlpha = ((1f - rp) * (0.72f - rIdx * 0.14f)).coerceIn(0f, 1f)
        val ringCol = if (rIdx == 0) spec.coreColor else spec.midColor
        drawCircle(
            color = ringCol.copy(alpha = ringAlpha),
            radius = ringR,
            center = origin,
            style = Stroke(width = (5.5f - rIdx * 1.1f).dp.toPx() * (1f - rp * 0.65f))
        )
    }

    // Radiating tier-colored sparkles & light motes
    val alpha = (1f - progress * 0.78f).coerceIn(0f, 1f)
    val count = when (tier) {
        MonthlyChestTier.BRONZE -> 8
        MonthlyChestTier.SILVER -> 14
        MonthlyChestTier.GOLD -> 20
    }
    for (i in 0 until count) {
        val angle = (-175.0 + (170.0 / (count - 1).coerceAtLeast(1)) * i) * PI / 180.0
        val dist = maxDist * (0.42f + 0.58f * ((i * 37) % 10) / 10f) * progress
        val px = origin.x + (cos(angle) * dist).toFloat()
        val py = origin.y + (sin(angle) * dist).toFloat() + progress * progress * 14.dp.toPx()
        val c = colors[i % colors.size]
        if (i % 2 == 0) {
            drawFourPointSparkle(
                center = Offset(px, py),
                radius = (5.5f + (i % 3) * 2.2f).dp.toPx() * (1f - progress * 0.30f),
                color = c,
                alpha = alpha
            )
        } else {
            drawCircle(
                color = c.copy(alpha = alpha),
                radius = (2.8f + (i % 2) * 1.6f).dp.toPx() * (1f - progress * 0.25f),
                center = Offset(px, py)
            )
        }
    }
}
