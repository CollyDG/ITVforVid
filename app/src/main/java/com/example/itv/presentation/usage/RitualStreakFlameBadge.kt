package com.example.itv.presentation.usage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.itv.domain.reward.StreakFlameStage
import com.example.itv.domain.reward.StreakProtectionSource
import com.example.itv.domain.reward.StreakRewardConfig
import com.example.itv.presentation.components.drawDogChew
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

internal enum class RitualFlamePhase {
    HIDDEN,
    BURNING,
    BLAZING_UP,
    DYING,
    SHIELD_SAVED,
    EXTINGUISHED
}

private data class RitualFlamePalette(
    val outerDeep: Color,
    val outer: Color,
    val mid: Color,
    val core: Color,
    val glow: Color,
    val accentText: Color,
    val chipBgLight: Color,
    val chipBgDark: Color
)

private data class AmbientEmberSpec(
    val xOffset: Float,
    val speed: Float,
    val phase: Float,
    val radiusDp: Float,
    val drift: Float
)

private fun ritualFlamePaletteFor(days: Int, isDark: Boolean): RitualFlamePalette {
    return when (StreakRewardConfig.flameStageFor(days.coerceAtLeast(1))) {
        StreakFlameStage.CROWN -> RitualFlamePalette(
            outerDeep = Color(0xFF6A1B9A),
            outer = Color(0xFFAB47BC),
            mid = Color(0xFFFFCA28),
            core = Color(0xFFFFFDE7),
            glow = Color(0xFFFFD54F),
            accentText = if (isDark) Color(0xFFFFE082) else Color(0xFF6A1B9A),
            chipBgLight = Color(0xFFF6EEFF),
            chipBgDark = Color(0xFF2E223A)
        )
        StreakFlameStage.BLUE -> RitualFlamePalette(
            outerDeep = Color(0xFF0D47A1),
            outer = Color(0xFF1E88E5),
            mid = Color(0xFF40C4FF),
            core = Color(0xFFE1F5FE),
            glow = Color(0xFF4FC3F7),
            accentText = if (isDark) Color(0xFF81D4FA) else Color(0xFF0D47A1),
            chipBgLight = Color(0xFFEBF7FF),
            chipBgDark = Color(0xFF1B2C3B)
        )
        StreakFlameStage.GOLDEN -> RitualFlamePalette(
            outerDeep = Color(0xFFD84315),
            outer = Color(0xFFFF6D00),
            mid = Color(0xFFFFC800),
            core = Color(0xFFFFFDE7),
            glow = Color(0xFFFFD54F),
            accentText = if (isDark) Color(0xFFFFDF7A) else Color(0xFFB35E00),
            chipBgLight = Color(0xFFFFF7E0),
            chipBgDark = Color(0xFF342A18)
        )
        StreakFlameStage.WARM -> RitualFlamePalette(
            outerDeep = Color(0xFFD50000),
            outer = Color(0xFFFF4B2B),
            mid = Color(0xFFFF9600),
            core = Color(0xFFFFF3B0),
            glow = Color(0xFFFF8A3D),
            accentText = if (isDark) Color(0xFFFFBE82) else Color(0xFFC2410C),
            chipBgLight = Color(0xFFFFF1E6),
            chipBgDark = Color(0xFF34231A)
        )
        else -> RitualFlamePalette(
            outerDeep = Color(0xFFD82E00),
            outer = Color(0xFFFF521B),
            mid = Color(0xFFFF9E00),
            core = Color(0xFFFFF3B0),
            glow = Color(0xFFFF9E44),
            accentText = if (isDark) Color(0xFFFFC48A) else Color(0xFFC2410C),
            chipBgLight = Color(0xFFFFF2E7),
            chipBgDark = Color(0xFF33241B)
        )
    }
}

@Composable
internal fun RitualStreakFlameBadge(
    phase: RitualFlamePhase,
    displayedDays: Int,
    protectionSource: StreakProtectionSource?,
    isDark: Boolean,
    badgeAlphaProvider: () -> Float,
    flameHealthProvider: () -> Float,
    burstProgressProvider: () -> Float,
    countScaleProvider: () -> Float,
    shieldBlockProgressProvider: () -> Float,
    extinguishSmokeProvider: () -> Float,
    plusOneProgressProvider: () -> Float
) {
    // Continuous frame-synced clock so multi-harmonic burning waves never stutter or loop mechanically
    var timeSeconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var startNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (startNanos == 0L) startNanos = frameNanos
                timeSeconds = (frameNanos - startNanos) / 1_000_000_000f
            }
        }
    }

    // Reusable Path avoids per-frame allocations while drawing layered iconic 🔥 flames
    val reusableFlamePath = remember { Path() }

    // Continuous rising ambient embers framing the burning flame
    val ambientEmbers = remember {
        List(12) { i ->
            val seed = i * 1.618f
            AmbientEmberSpec(
                xOffset = sin(seed * 3.1f) * 0.42f - 0.03f,
                speed = 0.70f + (i % 5) * 0.16f,
                phase = (i * 0.23f) % 1f,
                radiusDp = 1.7f + (i % 3) * 0.85f,
                drift = 0.055f + (i % 4) * 0.02f
            )
        }
    }

    val palette = remember(displayedDays, isDark) { ritualFlamePaletteFor(displayedDays, isDark) }
    val isShielded = phase == RitualFlamePhase.SHIELD_SAVED
    val isDying = phase == RitualFlamePhase.DYING
    val isExtinguished = phase == RitualFlamePhase.EXTINGUISHED
    val isBlazing = phase == RitualFlamePhase.BLAZING_UP

    val shieldAccent = when (protectionSource) {
        StreakProtectionSource.POINTS -> Color(0xFFE09F1F)
        else -> Color(0xFFD68D36)
    }

    val containerBg = when {
        isExtinguished -> if (isDark) Color(0xFF262B28) else Color(0xFFF1F5F9)
        isDying -> if (isDark) Color(0xFF33221F) else Color(0xFFFFF1ED)
        isShielded -> if (isDark) Color(0xFF36291C) else Color(0xFFFFF6E8)
        else -> if (isDark) palette.chipBgDark else palette.chipBgLight
    }
    val borderColor = when {
        isExtinguished -> if (isDark) Color(0xFF475569) else Color(0xFFCBD5E1)
        isDying -> Color(0xFFE5533D).copy(alpha = 0.65f)
        isShielded -> shieldAccent.copy(alpha = 0.85f)
        isBlazing -> palette.outer.copy(alpha = 0.90f)
        else -> palette.outer.copy(alpha = 0.50f)
    }
    val mainNumberColor = when {
        isExtinguished -> if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
        isDying -> if (isDark) Color(0xFFFFA08C) else Color(0xFFB93823)
        isShielded -> if (isDark) Color(0xFFF7CE8A) else Color(0xFF9E5A14)
        else -> palette.accentText
    }
    val subtitleText = when (phase) {
        RitualFlamePhase.BLAZING_UP -> if (displayedDays <= 1) "스트릭 시작!" else "연속 불꽃 +1"
        RitualFlamePhase.DYING -> "꺼지기 직전..."
        RitualFlamePhase.SHIELD_SAVED -> when (protectionSource) {
            StreakProtectionSource.POINTS -> "150P 개껌으로 눈감아줌!"
            else -> "강아지 껌으로 눈감아줌!"
        }
        RitualFlamePhase.EXTINGUISHED -> "불꽃 꺼짐"
        else -> "연속 스트릭"
    }

    Box(
        modifier = Modifier.graphicsLayer {
            alpha = badgeAlphaProvider().coerceIn(0f, 1f)
            val burst = burstProgressProvider()
            val burstBump = if (burst in 0.01f..0.78f) sin(burst / 0.78f * PI).toFloat() * 0.11f else 0f
            scaleX = 1f + burstBump
            scaleY = 1f + burstBump
        },
        contentAlignment = Alignment.CenterStart
    ) {
        // Layer 1: Base pill background & border (sized to match the text Row + reserved flame zone)
        Surface(
            modifier = Modifier.matchParentSize(),
            shape = RoundedCornerShape(18.dp),
            color = containerBg,
            border = BorderStroke(if (isBlazing || isShielded) 1.8.dp else 1.3.dp, borderColor),
            shadowElevation = if (isBlazing || isShielded) 5.dp else 1.dp
        ) {}

        // Layer 2: LARGE UNCLIPPED ICONIC ROUND-BOTTOM 🔥 FLAME WITH LIVELY BURNING MOTION
        // Overflows freely upward & leftward while keeping the text column (start = 86.dp) completely clear!
        Canvas(modifier = Modifier.matchParentSize()) {
            val health = flameHealthProvider().coerceAtLeast(0f)
            val burst = burstProgressProvider().coerceIn(0f, 1f)
            val smokeP = extinguishSmokeProvider().coerceIn(0f, 1f)

            val baseW = 76.dp.toPx()
            val baseH = 90.dp.toPx()
            val nominalCx = 35.dp.toPx()
            val bottomY = size.height * 0.94f

            // 1. Intense burst / re-ignition radial aura halo & 22 energetic rising sparks
            if (burst in 0.01f..0.99f) {
                val haloR = baseW * (0.68f + burst * 0.86f)
                val haloAlpha = (1f - burst) * 0.66f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            (if (isShielded) shieldAccent else palette.glow).copy(alpha = haloAlpha),
                            palette.outer.copy(alpha = haloAlpha * 0.45f),
                            Color.Transparent
                        ),
                        center = Offset(nominalCx, bottomY - baseH * 0.42f),
                        radius = haloR
                    ),
                    radius = haloR,
                    center = Offset(nominalCx, bottomY - baseH * 0.42f)
                )
                for (i in 0 until 22) {
                    val spread = ((i - 10.5f) / 10.5f)
                    val angleRad = (-PI / 2.0) - 0.14 + spread * 1.18
                    val speedMul = 0.82f + (i % 4) * 0.24f
                    val dist = baseH * (0.28f + burst * 1.02f * speedMul)
                    val sx = nominalCx + (cos(angleRad) * dist * 1.02f).toFloat() + sin(burst * 8f + i) * 3.dp.toPx()
                    val sy = (bottomY - baseH * 0.34f) + (sin(angleRad) * dist).toFloat()
                    val sparkR = (3.5f - (i % 3) * 0.72f).dp.toPx() * (1f - burst * 0.66f)
                    val sparkColor = when {
                        isShielded && i % 3 == 0 -> Color(0xFFF3C376)
                        i % 3 == 0 -> palette.core
                        i % 3 == 1 -> palette.mid
                        else -> palette.outer
                    }
                    drawCircle(
                        color = sparkColor.copy(alpha = (1f - burst * 0.90f).coerceIn(0f, 1f)),
                        radius = sparkR.coerceAtLeast(0.6f),
                        center = Offset(sx, sy)
                    )
                }
            }

            // 2. Soft curling smoke wisps during DYING phase (no harsh straight line!)
            if (isDying && health > 0.01f) {
                for (wIdx in 0 until 4) {
                    val wt = ((timeSeconds * 0.95f) + wIdx * 0.25f) % 1f
                    val wx = nominalCx + sin(wt * 5.2f + wIdx) * 5.5.dp.toPx()
                    val wy = bottomY - baseH * (0.22f + wt * 0.78f)
                    val wr = (2.8f + wt * 4.6f).dp.toPx()
                    drawCircle(
                        color = Color(0xFF94A3B8).copy(alpha = ((1f - wt) * 0.46f * (1f - health * 0.45f)).coerceIn(0f, 0.50f)),
                        radius = wr,
                        center = Offset(wx, wy)
                    )
                }
            }

            // 3. LARGE ROUND-BOTTOM ICONIC 🔥 FLAME WITH ANIMATED BURNING LAYERS!
            if (health > 0.015f) {
                val roarIntensity = health.coerceIn(0f, 1.95f)
                val t = timeSeconds * (if (isDying || health < 0.7f) 1.55f else 0.95f + 0.34f * roarIntensity)
                val roarPulse = if (isDying || health < 0.7f) {
                    0.85f + 0.15f * sin(t * 11.5f)
                } else {
                    1f + 0.060f * sin(t * 6.8f) + 0.040f * sin(t * 12.7f)
                }
                val effectiveH = (roarIntensity * roarPulse).coerceIn(0f, 2.02f)

                // Shrink BOTH width and height proportionally down to zero when dying/extinguishing!
                val widthScale = if (health < 1.0f) {
                    health.coerceIn(0f, 1f).pow(0.86f)
                } else {
                    (1.0f + ((roarIntensity - 1.0f).coerceAtLeast(0f)) * 0.30f).coerceIn(1.0f, 1.32f)
                }
                val fireW = baseW * widthScale
                val fireH = baseH * effectiveH

                // Expand extra blaze breadth slightly leftward so the right edge stays strictly clear of text at 86.dp
                val blazeLeftBiasPx = ((fireW - baseW).coerceAtLeast(0f)) * 0.52f
                val cx = nominalCx - blazeLeftBiasPx
                val windPushPx = if (isDying) 3.dp.toPx() * (1f - health.coerceAtMost(1f)) * widthScale else 0f
                // Keep the shrinking bottom anchored slightly above the very edge so it shrinks neatly into its center
                val flameBottomY = bottomY - (1f - widthScale.coerceAtMost(1f)) * baseH * 0.14f

                val swayBoost = if (isDying || isExtinguished) {
                    0.48f
                } else {
                    1.0f + ((roarIntensity - 1f).coerceAtLeast(0f) * 0.32f)
                }

                // 3a. Warm pulsing radiant fire halo behind the rounded 🔥 silhouette
                val glowR = fireW * 0.70f * (0.88f + 0.14f * roarPulse)
                if (glowR > 1f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                palette.glow.copy(alpha = (0.48f * health.coerceAtMost(1.35f)).coerceIn(0f, 0.72f)),
                                palette.outer.copy(alpha = (0.24f * health.coerceAtMost(1.35f)).coerceIn(0f, 0.36f)),
                                Color.Transparent
                            ),
                            center = Offset(cx, flameBottomY - fireH * 0.36f),
                            radius = glowR
                        ),
                        radius = glowR,
                        center = Offset(cx, flameBottomY - fireH * 0.36f)
                    )
                }

                val outerBrush = Brush.verticalGradient(
                    colors = if (isDying || isExtinguished) {
                        listOf(Color(0xFFFF7043), Color(0xFFD84315), Color(0xFF9A2A0A))
                    } else {
                        listOf(palette.mid, palette.outer, palette.outerDeep)
                    },
                    startY = flameBottomY - fireH * 1.05f,
                    endY = flameBottomY
                )
                val midBrush = Brush.verticalGradient(
                    colors = if (isDying || isExtinguished) {
                        listOf(Color(0xFFFFCA68), Color(0xFFFF7043))
                    } else {
                        listOf(palette.core, palette.mid, palette.outer)
                    },
                    startY = flameBottomY - fireH * 0.74f,
                    endY = flameBottomY - fireH * 0.02f
                )
                val coreBrush = Brush.verticalGradient(
                    colors = listOf(Color.White, palette.core, palette.mid),
                    startY = flameBottomY - fireH * 0.46f,
                    endY = flameBottomY - fireH * 0.04f
                )

                // 3b. Outer iconic round-bottom 🔥 silhouette (plump U-bottom + 3 dancing asymmetric tongues)
                drawIconicOuterFlame(
                    path = reusableFlamePath,
                    time = t,
                    centerX = cx + windPushPx,
                    bottomY = flameBottomY,
                    fireW = fireW,
                    fireH = fireH,
                    swayBoost = swayBoost,
                    brush = outerBrush
                )

                // 3c. Detached animated flame licks peeling upward from the burning tips
                if (!isDying && !isExtinguished && health > 0.55f) {
                    val lickCount = if (roarIntensity > 1.12f) 5 else 3
                    drawDetachedFlameLicks(
                        path = reusableFlamePath,
                        count = lickCount,
                        time = t,
                        centerX = cx,
                        baseY = flameBottomY,
                        fireW = fireW,
                        fireH = fireH,
                        color = palette.outer
                    )
                }

                // 3d. Middle vibrant golden-orange round-bottom inner flame (phase-shifted flicker)
                drawIconicMidFlame(
                    path = reusableFlamePath,
                    time = t * 1.18f + 0.9f,
                    centerX = cx + windPushPx * 0.70f,
                    bottomY = flameBottomY - fireH * 0.035f,
                    fireW = fireW * 0.69f,
                    fireH = fireH * 0.70f,
                    swayBoost = swayBoost,
                    brush = midBrush
                )

                // 3e. Inner incandescent yellow-white teardrop core nestled warmly inside the rounded bowl
                if (effectiveH > 0.16f) {
                    drawIconicCoreTeardrop(
                        path = reusableFlamePath,
                        time = t * 1.38f + 2.1f,
                        centerX = cx + windPushPx * 0.40f,
                        bottomY = flameBottomY - fireH * 0.065f,
                        fireW = fireW * 0.41f,
                        fireH = fireH * 0.42f,
                        swayBoost = swayBoost * 0.85f,
                        brush = coreBrush
                    )

                    // Soft luminous round heart glow
                    val heartR = fireW * 0.28f
                    if (heartR > 1f) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.62f),
                                    palette.core.copy(alpha = 0.34f),
                                    Color.Transparent
                                ),
                                center = Offset(cx, flameBottomY - fireH * 0.21f),
                                radius = heartR
                            ),
                            radius = heartR,
                            center = Offset(cx, flameBottomY - fireH * 0.21f),
                            blendMode = BlendMode.Screen
                        )
                    }
                }

                // 3f. Continuous rising ambient sparks & embers so the 🔥 always burns with lively heat
                if (!isDying && !isExtinguished && health > 0.45f) {
                    val sparkCount = if (roarIntensity > 1.12f) ambientEmbers.size else 8
                    for (idx in 0 until sparkCount) {
                        val spark = ambientEmbers[idx]
                        val progress = (timeSeconds * spark.speed * (0.9f + 0.22f * roarIntensity) + spark.phase) % 1f
                        val alpha = sin(progress * PI.toFloat()).coerceIn(0f, 1f) * 0.92f
                        val y = flameBottomY - fireH * (0.28f + progress * 0.82f)
                        val x = cx +
                            fireW * spark.xOffset * (1f - progress * 0.24f) +
                            sin(progress * 9.5f + spark.phase * 12f) * fireW * spark.drift
                        val rPx = spark.radiusDp.dp.toPx() * (1f - progress * 0.58f) * (0.85f + 0.25f * roarIntensity.coerceAtMost(1.5f))
                        drawCircle(
                            color = (if (idx % 2 == 0) palette.core else palette.mid).copy(alpha = alpha),
                            radius = rPx.coerceAtLeast(0.7f),
                            center = Offset(x, y)
                        )
                    }
                }
            } else if (isExtinguished) {
                // Extinguished subtle ash bed + curling grey smoke puff rising up
                drawOval(
                    color = Color(0xFF64748B).copy(alpha = 0.54f),
                    topLeft = Offset(nominalCx - 10.dp.toPx(), bottomY - 5.dp.toPx()),
                    size = Size(20.dp.toPx(), 5.5.dp.toPx())
                )
                if (smokeP in 0.01f..0.99f) {
                    for (i in 0 until 6) {
                        val localP = ((smokeP * 1.25f) - i * 0.09f).coerceIn(0f, 1f)
                        if (localP > 0f) {
                            val sx = nominalCx + sin(localP * 4.8f + i * 1.3f) * 8.dp.toPx()
                            val sy = bottomY - 8.dp.toPx() - localP * baseH * 0.92f
                            val sr = (3.6f + localP * 7.2f).dp.toPx()
                            drawCircle(
                                color = Color(0xFF94A3B8).copy(alpha = ((1f - localP) * 0.60f).coerceIn(0f, 0.62f)),
                                radius = sr,
                                center = Offset(sx, sy)
                            )
                        }
                    }
                }
            }
        }

        // Layer 3: Crisp streak number & label rendered ABOVE the flame layer so numbers/text are NEVER obscured!
        Row(
            modifier = Modifier.padding(start = 86.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.Start) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isExtinguished) "0일" else "${displayedDays}일째",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = mainNumberColor,
                        lineHeight = 22.sp,
                        modifier = Modifier.graphicsLayer {
                            val sc = countScaleProvider()
                            scaleX = sc
                            scaleY = sc
                        }
                    )
                    val p1 = plusOneProgressProvider()
                    if (isBlazing && p1 in 0.01f..0.98f) {
                        val popAlpha = when {
                            p1 < 0.18f -> p1 / 0.18f
                            p1 < 0.72f -> 1f
                            else -> (1f - (p1 - 0.72f) / 0.28f).coerceIn(0f, 1f)
                        }
                        Text(
                            text = "+1",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = palette.outer,
                            modifier = Modifier.graphicsLayer {
                                alpha = popAlpha
                                val popScale = 1f + sin(p1.coerceAtMost(0.5f) * 2f * PI).toFloat() * 0.28f
                                scaleX = popScale
                                scaleY = popScale
                                translationY = -p1 * 16.dp.toPx()
                            }
                        )
                    }
                }
                Text(
                    text = subtitleText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = mainNumberColor.copy(alpha = 0.82f),
                    lineHeight = 13.sp
                )
            }
        }

        // Layer 4: Gentle warm dog-chew crest docking softly beside the re-ignited flame
        // (No aggressive shield-slam barrier; the main dog-chew immersion plays smoothly on the stamp!)
        Canvas(modifier = Modifier.matchParentSize()) {
            val crestP = shieldBlockProgressProvider().coerceIn(0f, 1f)
            if (!isShielded || crestP <= 0.01f) return@Canvas

            val ease = 1f - (1f - crestP) * (1f - crestP) * (1f - crestP)
            val dockCx = 68.dp.toPx()
            val dockCy = size.height * 0.84f
            val currentCy = lerpFloat(dockCy + 8.dp.toPx(), dockCy, ease)
            val dockedRadiusPx = 13.dp.toPx()
            val bounceScale = 0.72f + 0.28f * ease + if (crestP in 0.25f..0.75f) {
                sin(((crestP - 0.25f) / 0.50f) * PI).toFloat() * 0.16f
            } else {
                0f
            }

            // Soft warm honey glow as the crest settles beside the blooming flame
            val glowAlpha = (sin(crestP * PI).toFloat() * 0.42f).coerceIn(0f, 0.42f)
            if (glowAlpha > 0.01f) {
                val glowR = 24.dp.toPx() + crestP * 14.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            shieldAccent.copy(alpha = glowAlpha),
                            Color.Transparent
                        ),
                        center = Offset(dockCx, currentCy),
                        radius = glowR
                    ),
                    radius = glowR,
                    center = Offset(dockCx, currentCy)
                )
            }

            drawDogChew(
                center = Offset(dockCx, currentCy),
                sizePx = dockedRadiusPx * 2.25f * bounceScale,
                rotationDeg = -22f,
                alpha = ease.coerceIn(0f, 1f)
            )
        }
    }
}

/**
 * Draws the outer iconic round-bottom 🔥 fire silhouette (smooth circular bowl base + 3 animated dancing tongues).
 */
private fun DrawScope.drawIconicOuterFlame(
    path: Path,
    time: Float,
    centerX: Float,
    bottomY: Float,
    fireW: Float,
    fireH: Float,
    swayBoost: Float,
    brush: Brush
) {
    val hw = fireW * 0.5f
    if (hw <= 0.6f || fireH <= 0.8f) return

    // Multi-harmonic organic flame waves (upward traveling phase lag between belly, waist, and tips)
    val bellyBreathe = 1f + 0.035f * sin(time * 5.2f)
    val midWave = (sin(time * 5.6f) + 0.45f * sin(time * 9.8f + 0.7f)) * 0.085f * swayBoost
    val mainTipSway = (sin(time * 5.6f - 1.25f) + 0.50f * sin(time * 10.2f - 1.8f)) * 0.14f * swayBoost
    val mainTipLift = (0.065f * sin(time * 6.3f + 0.5f) + 0.035f * cos(time * 11.1f)) * swayBoost

    val leftTipSway = (sin(time * 6.6f + 1.4f) + 0.40f * cos(time * 11.4f)) * 0.10f * swayBoost
    val leftTipLift = (0.075f * sin(time * 7.2f + 2.1f) + 0.035f * sin(time * 12.6f)) * swayBoost

    val rightTipSway = (sin(time * 6.2f + 3.6f) + 0.42f * sin(time * 10.9f + 1.1f)) * 0.095f * swayBoost
    val rightTipLift = (0.070f * cos(time * 6.9f + 0.8f) + 0.035f * sin(time * 12.1f)) * swayBoost

    val mainTipX = -0.04f + mainTipSway
    val mainTipY = 1.00f + mainTipLift
    val leftTipX = -0.64f + leftTipSway
    val leftTipY = 0.66f + leftTipLift
    val rightTipX = 0.60f + rightTipSway
    val rightTipY = 0.68f + rightTipLift

    fun px(nx: Float): Float = centerX + nx * hw
    fun py(ny: Float): Float = bottomY - ny * fireH

    path.reset()
    // Start at the smooth rounded bottom pole (horizontal tangents both ways = zero flatness!)
    path.moveTo(px(0.0f), py(0.0f))

    // 1. Plump round bottom-left bowl up to left cheek
    path.cubicTo(
        px(-0.56f * bellyBreathe), py(0.0f),
        px(-0.99f * bellyBreathe), py(0.15f),
        px(-0.94f * bellyBreathe), py(0.36f)
    )
    // 2. Left cheek sweeping up into the curving left shoulder flame tongue
    path.cubicTo(
        px(-0.92f), py(0.51f),
        px(-0.82f + leftTipSway * 0.45f), py(0.60f + leftTipLift * 0.4f),
        px(leftTipX), py(leftTipY)
    )
    // 3. Soft valley tuck between left tongue and main central spire
    path.cubicTo(
        px(-0.56f + leftTipSway * 0.5f), py(0.56f + leftTipLift * 0.25f),
        px(-0.48f + midWave * 0.4f), py(0.50f),
        px(-0.37f + midWave * 0.55f), py(0.54f)
    )
    // 4. Tall iconic central 🔥 spire curving gracefully to its swaying peak
    path.cubicTo(
        px(-0.32f + midWave), py(0.73f),
        px(-0.18f + mainTipX * 0.65f), py(0.88f + mainTipLift * 0.5f),
        px(mainTipX), py(mainTipY)
    )
    // 5. Right slope of central spire curving down into the right shoulder valley
    path.cubicTo(
        px(0.18f + mainTipX * 0.55f), py(0.84f + mainTipLift * 0.4f),
        px(0.33f + midWave * 0.6f), py(0.68f),
        px(0.37f + midWave * 0.45f), py(0.55f)
    )
    // 6. Right valley lifting into the lively right flame tongue
    path.cubicTo(
        px(0.47f + rightTipSway * 0.35f), py(0.59f),
        px(0.56f + rightTipSway * 0.55f), py(0.63f + rightTipLift * 0.4f),
        px(rightTipX), py(rightTipY)
    )
    // 7. Right tongue curving smoothly down to the plump right cheek
    path.cubicTo(
        px(0.84f + rightTipSway * 0.35f), py(0.58f + rightTipLift * 0.3f),
        px(0.98f * bellyBreathe), py(0.48f),
        px(0.94f * bellyBreathe), py(0.35f)
    )
    // 8. Plump round bottom-right bowl returning seamlessly to the bottom pole
    path.cubicTo(
        px(0.99f * bellyBreathe), py(0.15f),
        px(0.56f * bellyBreathe), py(0.0f),
        px(0.0f), py(0.0f)
    )
    path.close()

    drawPath(path = path, brush = brush)
}

/**
 * Draws the vibrant golden-orange middle round-bottom flame nestled inside the outer 🔥 shell.
 */
private fun DrawScope.drawIconicMidFlame(
    path: Path,
    time: Float,
    centerX: Float,
    bottomY: Float,
    fireW: Float,
    fireH: Float,
    swayBoost: Float,
    brush: Brush
) {
    val hw = fireW * 0.5f
    if (hw <= 0.5f || fireH <= 0.6f) return

    val midWave = (sin(time * 6.4f) + 0.42f * sin(time * 11.2f + 1.2f)) * 0.09f * swayBoost
    val mainTipSway = (sin(time * 6.4f - 1.3f) + 0.48f * cos(time * 11.5f)) * 0.15f * swayBoost
    val mainTipLift = (0.075f * sin(time * 7.4f + 0.4f) + 0.04f * cos(time * 12.8f)) * swayBoost

    val sideTipSway = (sin(time * 7.1f + 2.6f) + 0.35f * sin(time * 12.0f)) * 0.10f * swayBoost
    val sideTipLift = 0.065f * cos(time * 7.8f + 1.7f) * swayBoost

    val mainTipX = 0.03f + mainTipSway
    val mainTipY = 1.00f + mainTipLift
    val leftTipX = -0.52f + sideTipSway
    val leftTipY = 0.62f + sideTipLift

    fun px(nx: Float): Float = centerX + nx * hw
    fun py(ny: Float): Float = bottomY - ny * fireH

    path.reset()
    path.moveTo(px(0.0f), py(0.0f))
    // Smooth rounded bottom-left
    path.cubicTo(
        px(-0.56f), py(0.0f),
        px(-0.96f), py(0.16f),
        px(-0.90f), py(0.38f)
    )
    // Secondary inner left crest
    path.cubicTo(
        px(-0.84f), py(0.52f),
        px(-0.68f + sideTipSway * 0.4f), py(0.58f),
        px(leftTipX), py(leftTipY)
    )
    // Tuck into main inner spire
    path.cubicTo(
        px(-0.44f + sideTipSway * 0.4f), py(0.52f),
        px(-0.36f + midWave * 0.5f), py(0.49f),
        px(-0.28f + midWave * 0.65f), py(0.56f)
    )
    // Main tall inner spire
    path.cubicTo(
        px(-0.20f + midWave), py(0.75f),
        px(-0.08f + mainTipX * 0.65f), py(0.90f + mainTipLift * 0.5f),
        px(mainTipX), py(mainTipY)
    )
    // Smooth curving right side back down into the plump rounded bowl
    path.cubicTo(
        px(0.28f + mainTipX * 0.5f), py(0.84f + mainTipLift * 0.35f),
        px(0.76f + midWave * 0.35f), py(0.62f),
        px(0.90f), py(0.38f)
    )
    path.cubicTo(
        px(0.96f), py(0.16f),
        px(0.56f), py(0.0f),
        px(0.0f), py(0.0f)
    )
    path.close()

    drawPath(path = path, brush = brush)
}

/**
 * Draws the incandescent yellow-white rounded teardrop heart inside the 🔥 bowl.
 */
private fun DrawScope.drawIconicCoreTeardrop(
    path: Path,
    time: Float,
    centerX: Float,
    bottomY: Float,
    fireW: Float,
    fireH: Float,
    swayBoost: Float,
    brush: Brush
) {
    val hw = fireW * 0.5f
    if (hw <= 0.4f || fireH <= 0.5f) return

    val tipSway = (sin(time * 7.6f) + 0.40f * cos(time * 13.1f)) * 0.14f * swayBoost
    val tipLift = 0.08f * sin(time * 8.4f + 0.9f) * swayBoost
    val tipX = -0.02f + tipSway
    val tipY = 1.00f + tipLift

    fun px(nx: Float): Float = centerX + nx * hw
    fun py(ny: Float): Float = bottomY - ny * fireH

    path.reset()
    path.moveTo(px(0.0f), py(0.0f))
    path.cubicTo(
        px(-0.62f), py(0.0f),
        px(-1.02f), py(0.22f),
        px(-0.88f), py(0.48f)
    )
    path.cubicTo(
        px(-0.74f), py(0.72f),
        px(-0.26f + tipX * 0.6f), py(0.86f + tipLift * 0.4f),
        px(tipX), py(tipY)
    )
    path.cubicTo(
        px(0.28f + tipX * 0.6f), py(0.85f + tipLift * 0.4f),
        px(0.74f), py(0.72f),
        px(0.88f), py(0.48f)
    )
    path.cubicTo(
        px(1.02f), py(0.22f),
        px(0.62f), py(0.0f),
        px(0.0f), py(0.0f)
    )
    path.close()

    drawPath(path = path, brush = brush)
}

private fun DrawScope.drawDetachedFlameLicks(
    path: Path,
    count: Int,
    time: Float,
    centerX: Float,
    baseY: Float,
    fireW: Float,
    fireH: Float,
    color: Color
) {
    repeat(count) { i ->
        val speed = 1.25f + i * 0.26f
        val progress = (time * speed * 0.46f + i * (1f / count.coerceAtLeast(1))) % 1f
        val alpha = (sin(progress * PI.toFloat()) * 0.92f).coerceIn(0f, 1f)
        val scale = (1f - progress * 0.72f).coerceAtLeast(0.18f)

        val x = centerX + sin(i * 2.15f + time * 2.5f) * fireW * 0.28f - fireW * 0.03f
        val y = baseY - fireH * (0.68f + progress * 0.36f)
        val lickW = fireW * 0.095f * scale
        val lickH = fireH * 0.14f * scale
        val curl = sin(time * 6.8f + i * 2.1f) * lickW * 0.85f

        path.reset()
        path.moveTo(x, y + lickH * 0.4f)
        path.cubicTo(
            x - lickW, y + lickH * 0.1f,
            x - lickW * 0.6f + curl * 0.5f, y - lickH * 0.3f,
            x + curl, y - lickH
        )
        path.cubicTo(
            x + lickW * 0.6f + curl * 0.5f, y - lickH * 0.3f,
            x + lickW, y + lickH * 0.1f,
            x, y + lickH * 0.4f
        )
        path.close()

        drawPath(
            path = path,
            color = color.copy(alpha = alpha)
        )
    }
}
