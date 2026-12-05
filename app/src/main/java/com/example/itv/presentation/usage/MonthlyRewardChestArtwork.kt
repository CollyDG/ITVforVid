package com.example.itv.presentation.usage

import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.itv.domain.reward.MonthlyChestTier
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val ChestInkOutline = Color(0xFF2B231E)

internal data class ChestPalette(
    val bodyTop: Color,
    val bodyBottom: Color,
    val lidTop: Color,
    val lidBottom: Color,
    val trimLight: Color,
    val trimMid: Color,
    val trimDark: Color,
    val lockLight: Color,
    val lockDark: Color,
    val gemColor: Color,
    val gemHighlight: Color,
    val glowInner: Color,
    val glowOuter: Color,
    val badgeBg: Color,
    val badgeAccent: Color
)

internal fun paletteForChest(tier: MonthlyChestTier): ChestPalette = when (tier) {
    // 1단계: 나무 상자 (따뜻한 오크 원목 판자 + 무광 검정 무쇠 철띠)
    MonthlyChestTier.BRONZE -> ChestPalette(
        bodyTop = Color(0xFFC6864C),
        bodyBottom = Color(0xFF7D4821),
        lidTop = Color(0xFFDC9E60),
        lidBottom = Color(0xFF935629),
        trimLight = Color(0xFF838C96),
        trimMid = Color(0xFF535B64),
        trimDark = Color(0xFF2E3339),
        lockLight = Color(0xFF969FA8),
        lockDark = Color(0xFF4D555E),
        gemColor = Color(0xFFD69454),
        gemHighlight = Color(0xFFFFE4BC),
        glowInner = Color(0xFFFFE58A),
        glowOuter = Color(0x00FFBE42),
        badgeBg = Color(0xFFF5E6D5),
        badgeAccent = Color(0xFF9B5C28)
    )
    // 2단계: 은 상자 (깊은 미드나잇 스틸 패널 + 밝은 브러시드 은장 프레임 + 사파이어 보석)
    MonthlyChestTier.SILVER -> ChestPalette(
        bodyTop = Color(0xFF3E5B74),
        bodyBottom = Color(0xFF1E3245),
        lidTop = Color(0xFF4F718E),
        lidBottom = Color(0xFF273E54),
        trimLight = Color(0xFFFFFFFF),
        trimMid = Color(0xFFC8D7E4),
        trimDark = Color(0xFF6C8497),
        lockLight = Color(0xFFF9FDFF),
        lockDark = Color(0xFF8AA2B5),
        gemColor = Color(0xFF34D7F5),
        gemHighlight = Color(0xFFD9FCFF),
        glowInner = Color(0xFF8CF2FF),
        glowOuter = Color(0x0032D4EA),
        badgeBg = Color(0xFFE4F0F7),
        badgeAccent = Color(0xFF346B8A)
    )
    // 3단계: 황동 상자 (고급 버건디 마호가니 패널 + 화려한 앤티크 황동/황금 장식 + 루비 보석)
    MonthlyChestTier.GOLD -> ChestPalette(
        bodyTop = Color(0xFF8E223A),
        bodyBottom = Color(0xFF4D0E1F),
        lidTop = Color(0xFFA82C47),
        lidBottom = Color(0xFF611428),
        trimLight = Color(0xFFFFF4A3),
        trimMid = Color(0xFFE0AD2C),
        trimDark = Color(0xFF8B5808),
        lockLight = Color(0xFFFFF299),
        lockDark = Color(0xFFBE8110),
        gemColor = Color(0xFFF04174),
        gemHighlight = Color(0xFFFFD0DF),
        glowInner = Color(0xFFFFF08C),
        glowOuter = Color(0x00FFB72B),
        badgeBg = Color(0xFFFDF0D0),
        badgeAccent = Color(0xFFB57408)
    )
}

/**
 * Static raster cache for non-animated calendar chest & key icons (~6 small entries, <200 KB total).
 * Eliminates ~240 Path/Brush/Stroke allocations per draw frame on the home calendar screen.
 */
private object StaticChestArtworkCache {
    private val cache = LruCache<String, ImageBitmap>(32)
    private val drawScope = CanvasDrawScope()

    fun getOrCreateChest(
        tier: MonthlyChestTier,
        openProgress: Float,
        lockPopProgress: Float,
        dimmed: Boolean,
        widthPx: Int,
        heightPx: Int,
        density: Density,
        layoutDirection: LayoutDirection,
        restUnlockedLockOnGround: Boolean = false
    ): ImageBitmap {
        val openKey = (openProgress * 100f).roundToInt()
        val lockKey = (lockPopProgress * 100f).roundToInt()
        val key = "chest|${tier.name}|$openKey|$lockKey|$dimmed|$restUnlockedLockOnGround|${widthPx}x${heightPx}"
        cache.get(key)?.let { return it }

        val bitmap = ImageBitmap(widthPx, heightPx, ImageBitmapConfig.Argb8888)
        val canvas = ComposeCanvas(bitmap)
        drawScope.draw(
            density = density,
            layoutDirection = layoutDirection,
            canvas = canvas,
            size = Size(widthPx.toFloat(), heightPx.toFloat())
        ) {
            drawMonthlyRewardChest(
                tier = tier,
                openProgress = openProgress,
                lockPopProgress = lockPopProgress,
                glowPhase = 0f,
                dimmed = dimmed,
                restUnlockedLockOnGround = restUnlockedLockOnGround
            )
        }
        cache.put(key, bitmap)
        return bitmap
    }

    fun getOrCreateKey(
        tier: MonthlyChestTier,
        rotationDeg: Float,
        widthPx: Int,
        heightPx: Int,
        density: Density,
        layoutDirection: LayoutDirection
    ): ImageBitmap {
        val rotKey = (rotationDeg * 10f).roundToInt()
        val key = "key|${tier.name}|$rotKey|${widthPx}x${heightPx}"
        cache.get(key)?.let { return it }

        val bitmap = ImageBitmap(widthPx, heightPx, ImageBitmapConfig.Argb8888)
        val canvas = ComposeCanvas(bitmap)
        drawScope.draw(
            density = density,
            layoutDirection = layoutDirection,
            canvas = canvas,
            size = Size(widthPx.toFloat(), heightPx.toFloat())
        ) {
            drawRewardKey(
                tier = tier,
                center = Offset(size.width * 0.5f, size.height * 0.5f),
                length = size.minDimension * 0.86f,
                rotationDeg = rotationDeg,
                alpha = 1f
            )
        }
        cache.put(key, bitmap)
        return bitmap
    }
}

/**
 * 뼈다귀 자물쇠가 달린 월간 보상 보물상자 일러스트 (동/은/금, 닫힘~열림 연속 애니메이션 지원)
 */
@Composable
internal fun MonthlyRewardChestIllustration(
    tier: MonthlyChestTier,
    openProgress: Float,
    modifier: Modifier = Modifier,
    lockPopProgress: Float = 0f,
    glowPhase: Float = 0f,
    dimmed: Boolean = false,
    restUnlockedLockOnGround: Boolean = false
) {
    val clampedOpen = openProgress.coerceIn(0f, 1f)
    val clampedLock = lockPopProgress.coerceIn(0f, 1f)
    val isStaticThumbnail = glowPhase == 0f && (clampedOpen <= 0.001f || clampedOpen >= 0.999f)

    if (isStaticThumbnail) {
        Box(
            modifier = modifier.drawWithCache {
                val wPx = size.width.roundToInt().coerceAtLeast(1)
                val hPx = size.height.roundToInt().coerceAtLeast(1)
                val baked = StaticChestArtworkCache.getOrCreateChest(
                    tier = tier,
                    openProgress = clampedOpen,
                    lockPopProgress = clampedLock,
                    dimmed = dimmed,
                    widthPx = wPx,
                    heightPx = hPx,
                    density = this,
                    layoutDirection = layoutDirection,
                    restUnlockedLockOnGround = restUnlockedLockOnGround
                )
                val dstSize = IntSize(wPx, hPx)
                onDrawBehind {
                    drawImage(image = baked, dstSize = dstSize)
                }
            }
        )
        return
    }

    Canvas(modifier = modifier) {
        drawMonthlyRewardChest(
            tier = tier,
            openProgress = clampedOpen,
            lockPopProgress = clampedLock,
            glowPhase = glowPhase,
            dimmed = dimmed,
            restUnlockedLockOnGround = restUnlockedLockOnGround
        )
    }
}

/**
 * 동/은/금 각각 색과 모양이 다른 열쇠 일러스트 (캘린더 카드 & 강아지 입에 물고 오는 연출 공용)
 */
@Composable
internal fun RewardKeyIllustration(
    tier: MonthlyChestTier,
    modifier: Modifier = Modifier,
    rotationDeg: Float = -18f,
    alpha: Float = 1f
) {
    if (alpha >= 0.999f) {
        Box(
            modifier = modifier.drawWithCache {
                val wPx = size.width.roundToInt().coerceAtLeast(1)
                val hPx = size.height.roundToInt().coerceAtLeast(1)
                val baked = StaticChestArtworkCache.getOrCreateKey(
                    tier = tier,
                    rotationDeg = rotationDeg,
                    widthPx = wPx,
                    heightPx = hPx,
                    density = this,
                    layoutDirection = layoutDirection
                )
                val dstSize = IntSize(wPx, hPx)
                onDrawBehind {
                    drawImage(image = baked, dstSize = dstSize)
                }
            }
        )
        return
    }

    Canvas(modifier = modifier) {
        drawRewardKey(
            tier = tier,
            center = Offset(size.width * 0.5f, size.height * 0.5f),
            length = size.minDimension * 0.86f,
            rotationDeg = rotationDeg,
            alpha = alpha
        )
    }
}

internal data class MysteryLightSpec(
    val silhouetteRadiusFactor: Float,
    val riseHeightFactor: Float,
    val coreColor: Color,
    val midColor: Color,
    val outerColor: Color,
    val rimColor: Color,
    val sparklePrimary: Color,
    val sparkleSecondary: Color,
    val primaryRayCount: Int,
    val secondaryRayCount: Int,
    val rayLengthFactor: Float,
    val rayHalfSpreadRad: Float,
    val rayAlpha: Float,
    val haloRadiusFactor: Float,
    val coronaRadiusFactor: Float,
    val haloAlpha: Float,
    val sparkleCount: Int,
    val moteCount: Int,
    val ringCount: Int
)

internal fun mysteryLightSpecFor(tier: MonthlyChestTier): MysteryLightSpec = when (tier) {
    MonthlyChestTier.BRONZE -> MysteryLightSpec(
        silhouetteRadiusFactor = 0.110f,
        riseHeightFactor = 0.125f,
        coreColor = Color(0xFFFFF3C6),
        midColor = Color(0xFFF2AA52),
        outerColor = Color(0xFFCC722A),
        rimColor = Color(0xFFFFE9A8),
        sparklePrimary = Color(0xFFFFE599),
        sparkleSecondary = Color(0xFFF6B55E),
        primaryRayCount = 6,
        secondaryRayCount = 0,
        rayLengthFactor = 0.30f,
        rayHalfSpreadRad = (9.5 * PI / 180.0).toFloat(),
        rayAlpha = 0.44f,
        haloRadiusFactor = 0.28f,
        coronaRadiusFactor = 0.19f,
        haloAlpha = 0.62f,
        sparkleCount = 4,
        moteCount = 4,
        ringCount = 0
    )
    MonthlyChestTier.SILVER -> MysteryLightSpec(
        silhouetteRadiusFactor = 0.148f,
        riseHeightFactor = 0.175f,
        coreColor = Color(0xFFFFFFFF),
        midColor = Color(0xFFA8F6FF),
        outerColor = Color(0xFF39CEFA),
        rimColor = Color(0xFFE9FEFF),
        sparklePrimary = Color(0xFFFFFFFF),
        sparkleSecondary = Color(0xFF7CF0FF),
        primaryRayCount = 10,
        secondaryRayCount = 5,
        rayLengthFactor = 0.48f,
        rayHalfSpreadRad = (10.5 * PI / 180.0).toFloat(),
        rayAlpha = 0.70f,
        haloRadiusFactor = 0.44f,
        coronaRadiusFactor = 0.27f,
        haloAlpha = 0.80f,
        sparkleCount = 9,
        moteCount = 8,
        ringCount = 1
    )
    MonthlyChestTier.GOLD -> MysteryLightSpec(
        silhouetteRadiusFactor = 0.192f,
        riseHeightFactor = 0.230f,
        coreColor = Color(0xFFFFFFFF),
        midColor = Color(0xFFFFF68F),
        outerColor = Color(0xFFFFB81A),
        rimColor = Color(0xFFFFFFFF),
        sparklePrimary = Color(0xFFFFFFFF),
        sparkleSecondary = Color(0xFFFFE654),
        primaryRayCount = 16,
        secondaryRayCount = 8,
        rayLengthFactor = 0.66f,
        rayHalfSpreadRad = (11.5 * PI / 180.0).toFloat(),
        rayAlpha = 0.92f,
        haloRadiusFactor = 0.60f,
        coronaRadiusFactor = 0.36f,
        haloAlpha = 0.96f,
        sparkleCount = 16,
        moteCount = 14,
        ringCount = 2
    )
}

/**
 * Reusable Path scratch container to keep 60fps chest opening draws free of per-frame Path allocations.
 */
internal class ChestDrawScratch {
    val primaryPath = Path()
    val secondaryPath = Path()
    val rayPath = Path()
    val silhouettePath = Path()
    val sparklePath = Path()
    val shacklePath = Path()
}

private val DefaultChestDrawScratch = ChestDrawScratch()

// Precomputed deterministic angular & radial tables for sparkles & rising light motes (zero per-frame List allocations)
private val SparkleAnglesDeg = floatArrayOf(
    -155f, -125f, -92f, -58f, -25f,
    -172f, -140f, -108f, -74f, -40f, -10f,
    18f, 162f, -118f, -82f, -48f
)
private val SparkleSizeMultipliers = floatArrayOf(
    0.032f, 0.044f, 0.038f, 0.046f, 0.034f,
    0.028f, 0.040f, 0.048f, 0.042f, 0.036f, 0.030f,
    0.026f, 0.026f, 0.052f, 0.046f, 0.040f
)
private val MoteXOffsets = floatArrayOf(
    -0.28f, 0.24f, -0.12f, 0.36f, -0.40f, 0.10f, -0.22f,
    0.30f, -0.04f, 0.44f, -0.46f, 0.18f, -0.34f, 0.02f
)
private val MotePhaseOffsets = floatArrayOf(
    0.05f, 0.31f, 0.58f, 0.82f, 0.17f, 0.44f, 0.71f,
    0.93f, 0.24f, 0.51f, 0.77f, 0.11f, 0.38f, 0.65f
)

/**
 * Exact shared world-space geometry of a monthly reward chest rendered inside [bounds].
 * Both [drawMonthlyRewardChest] and [MonthlyChestOpeningOverlay] consume this single source of
 * truth so the key tip, keyhole slot, padlock shackle, floor plane, and emerging silhouette align
 * with 0.0px error at every resolution and aspect ratio.
 */
internal data class ChestGeometry(
    val bounds: Rect,
    val u: Float,
    val cx: Float,
    val chestLeft: Float,
    val chestRight: Float,
    val chestW: Float,
    val baseTop: Float,
    val baseBottom: Float,
    val baseH: Float,
    val lidH: Float,
    val rimH: Float,
    val lockCenter: Offset,
    val lockWidth: Float,
    val lockHeight: Float,
    val keyholeCenter: Offset,
    val keyholeRadius: Float
)

internal fun computeChestGeometry(bounds: Rect): ChestGeometry {
    val u = minOf(bounds.width, bounds.height)
    val cx = bounds.center.x
    val chestW = u * 0.74f
    val baseH = u * 0.33f
    val lidH = u * 0.24f
    val rimH = baseH * 0.21f
    val chestLeft = cx - chestW * 0.5f
    val baseBottom = bounds.top + bounds.height * 0.89f
    val baseTop = baseBottom - baseH
    val lockCenter = Offset(cx, baseTop + rimH * 1.15f)
    val lockWidth = chestW * 0.305f
    val lockHeight = u * 0.128f
    val keyholeRadius = lockHeight * 0.145f
    val keyholeCenter = Offset(lockCenter.x, lockCenter.y - keyholeRadius * 0.12f)
    return ChestGeometry(
        bounds = bounds,
        u = u,
        cx = cx,
        chestLeft = chestLeft,
        chestRight = chestLeft + chestW,
        chestW = chestW,
        baseTop = baseTop,
        baseBottom = baseBottom,
        baseH = baseH,
        lidH = lidH,
        rimH = rimH,
        lockCenter = lockCenter,
        lockWidth = lockWidth,
        lockHeight = lockHeight,
        keyholeCenter = keyholeCenter,
        keyholeRadius = keyholeRadius
    )
}

internal fun DrawScope.drawMonthlyRewardChest(
    tier: MonthlyChestTier,
    openProgress: Float,
    lockPopProgress: Float = 0f,
    glowPhase: Float = 0f,
    dimmed: Boolean = false,
    seamGlowAlpha: Float = 0f,
    lockShakeOffsetPx: Float = 0f,
    silhouetteRiseProgress: Float = openProgress,
    scratch: ChestDrawScratch = DefaultChestDrawScratch,
    bounds: Rect = Rect(0f, 0f, size.width, size.height),
    shackleUnlockProgress: Float = 0f,
    restUnlockedLockOnGround: Boolean = false
) {
    val palette = paletteForChest(tier)
    val lightSpec = mysteryLightSpecFor(tier)
    val geo = computeChestGeometry(bounds)
    val u = geo.u
    val cx = geo.cx
    val chestW = geo.chestW
    val baseH = geo.baseH
    val lidH = geo.lidH
    val rimH = geo.rimH
    val chestLeft = geo.chestLeft
    val baseBottom = geo.baseBottom
    val baseTop = geo.baseTop
    val strokeW = (u * 0.024f).coerceIn(1.5.dp.toPx(), 4.4.dp.toPx())
    val outerStrokeW = strokeW * 1.04f
    val contentAlpha = if (dimmed) 0.88f else 1f

    val clampedOpen = openProgress.coerceIn(0f, 1f)
    val clampedRise = silhouetteRiseProgress.coerceIn(0f, 1f)
    val clampedShackle = shackleUnlockProgress.coerceIn(0f, 1f)
    val pulse = 0.95f + 0.05f * sin(glowPhase * 2f * PI.toFloat())
    val treasurePeakH = u * when (tier) {
        MonthlyChestTier.BRONZE -> 0.068f
        MonthlyChestTier.SILVER -> 0.145f
        MonthlyChestTier.GOLD -> 0.235f
    }
    val treasureReveal = (clampedOpen * 0.42f + clampedRise * 0.58f).coerceIn(0f, 1f)
    // Radiant focus sits nestled directly inside the piled treasure mound!
    val treasureFocusCenter = Offset(
        x = cx,
        y = baseTop - treasurePeakH * 0.52f * treasureReveal
    )

    // =========================================================================
    // LAYER 1 (DEEPEST BACK): Ground shadow & warm treasure aura behind open chest
    // =========================================================================
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF1F1713).copy(alpha = 0.28f * contentAlpha),
                Color(0xFF1F1713).copy(alpha = 0.10f * contentAlpha),
                Color.Transparent
            ),
            center = Offset(cx, baseBottom + u * 0.015f),
            radius = chestW * 0.62f
        ),
        topLeft = Offset(chestLeft - chestW * 0.10f, baseBottom - u * 0.042f),
        size = Size(chestW * 1.20f, u * 0.125f)
    )

    if (clampedOpen > 0.04f) {
        val lightStrength = (clampedOpen * 0.35f + clampedRise * 0.45f).coerceIn(0f, 0.80f) * contentAlpha
        drawMysteryBackRaysAndHalo(
            spec = lightSpec,
            origin = treasureFocusCenter,
            u = u,
            strength = lightStrength,
            glowPhase = glowPhase,
            pulse = pulse,
            scratch = scratch
        )
    }

    // Shared vertical band width so base box, closed lid, and open lid align 0.0px!
    val bandW = chestW * when (tier) {
        MonthlyChestTier.BRONZE -> 0.095f // 소박한 얇은 무쇠 철띠
        MonthlyChestTier.SILVER -> 0.125f // 두툼한 은장 방어 프레임
        MonthlyChestTier.GOLD -> 0.138f   // 중후한 이중 베벨 황동 장식 프레임
    }

    // =========================================================================
    // LAYER 2 (BEHIND INTERIOR): Single continuous hinged lid — rear-swing phase (open >= 0.28)
    // Anchored 0.0px flush to chestLeft..chestRight with clipped uniform metal framing!
    // =========================================================================
    val lidPivotSplit = 0.28f
    if (clampedOpen >= lidPivotSplit) {
        val backT = ((clampedOpen - lidPivotSplit) / (1f - lidPivotSplit)).coerceIn(0f, 1f)
        val tierDomeFactor = when (tier) {
            MonthlyChestTier.BRONZE -> 0.94f
            MonthlyChestTier.SILVER -> 1.04f
            MonthlyChestTier.GOLD -> 1.18f
        }
        val openLidTop = baseTop - lidH * tierDomeFactor * (0.18f + 1.12f * backT)
        val openLidBottom = baseTop + u * 0.012f
        val topFlareX = chestW * 0.016f * backT
        val archShoulderY = openLidTop + lidH * 0.34f * backT
        val archCtrlY = openLidTop - lidH * 0.16f * backT

        val openLidPath = scratch.primaryPath.apply {
            rewind()
            moveTo(chestLeft, openLidBottom)
            lineTo(chestLeft - topFlareX, archShoulderY)
            quadraticTo(cx, archCtrlY, chestLeft + chestW + topFlareX, archShoulderY)
            lineTo(chestLeft + chestW, openLidBottom)
            close()
        }

        // Everything inside the open lid is strictly clipped to openLidPath so metal trim never skews!
        clipPath(openLidPath) {
            // 1) Outer metallic frame backing
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(palette.trimLight, palette.trimMid, palette.trimDark),
                    startY = openLidTop - lidH * 0.18f,
                    endY = openLidBottom
                ),
                topLeft = Offset(chestLeft - topFlareX - strokeW, openLidTop - lidH * 0.20f),
                size = Size(chestW + topFlareX * 2f + strokeW * 2f, openLidBottom - openLidTop + lidH * 0.22f),
                alpha = contentAlpha
            )

            // 2) Recessed dark interior underside of the swung-back lid bathed in warm treasure reflection
            if (backT > 0.06f) {
                val frameSide = bandW * 0.78f
                val frameTop = (u * 0.036f * backT).coerceAtLeast(strokeW * 1.1f)
                val innerCavity = scratch.secondaryPath.apply {
                    rewind()
                    moveTo(chestLeft + frameSide, openLidBottom)
                    lineTo(chestLeft + frameSide - topFlareX * 0.5f, archShoulderY + frameTop)
                    quadraticTo(
                        cx,
                        archCtrlY + frameTop * 1.45f,
                        chestLeft + chestW - frameSide + topFlareX * 0.5f,
                        archShoulderY + frameTop
                    )
                    lineTo(chestLeft + chestW - frameSide, openLidBottom)
                    close()
                }
                drawPath(
                    path = innerCavity,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF28160E).copy(alpha = 0.94f * contentAlpha),
                            Color(0xFF3E2213).copy(alpha = 0.90f * contentAlpha),
                            lightSpec.midColor.copy(alpha = 0.36f * backT * contentAlpha)
                        ),
                        startY = openLidTop + frameTop,
                        endY = openLidBottom
                    )
                )
                drawPath(
                    path = innerCavity,
                    color = ChestInkOutline.copy(alpha = 0.85f * contentAlpha),
                    style = Stroke(width = strokeW * 0.84f, join = StrokeJoin.Round)
                )
            }
        }

        // Single crisp ink outline around the opened lid (exact alignment with base box!)
        drawPath(
            path = openLidPath,
            color = ChestInkOutline.copy(alpha = contentAlpha),
            style = Stroke(width = outerStrokeW, join = StrokeJoin.Round)
        )

        // Exact apex Y of quadratic Bezier at t=0.5: 0.5 * shoulderY + 0.5 * ctrlY
        val openApexY = 0.5f * archShoulderY + 0.5f * archCtrlY
        if (tier == MonthlyChestTier.GOLD) {
            drawMiniCrown(
                center = Offset(cx, openApexY - u * 0.015f * backT),
                crownW = chestW * 0.34f,
                crownH = u * 0.145f * (0.45f + 0.55f * backT),
                strokeW = strokeW * 0.85f,
                alpha = contentAlpha
            )
        } else if (tier == MonthlyChestTier.SILVER) {
            drawFacetedGem(
                center = Offset(cx, openApexY + u * 0.022f * backT),
                radius = u * 0.032f * (0.5f + 0.5f * backT),
                color = palette.gemColor,
                highlight = palette.gemHighlight,
                strokeW = strokeW * 0.65f,
                alpha = contentAlpha
            )
        }
    }

    // =========================================================================
    // LAYER 3 (INSIDE CHEST CAVITY): Dark hollow interior + Piled Tier Treasure Hoard!
    // Wood (소박하게) < Silver (수북하게) < Gold/Brass (넘칠 듯 산처럼 가득!)
    // =========================================================================
    if (clampedOpen > 0.02f) {
        val mouthOpenFactor = (clampedOpen / 0.35f).coerceIn(0f, 1f)
        drawRoundRect(
            color = Color(0xFF1F120C).copy(alpha = 0.94f * mouthOpenFactor * contentAlpha),
            topLeft = Offset(chestLeft + chestW * 0.045f, baseTop - u * 0.028f * mouthOpenFactor),
            size = Size(chestW * 0.91f, u * 0.082f),
            cornerRadius = CornerRadius(u * 0.028f, u * 0.028f)
        )

        clipRect(
            left = 0f,
            top = 0f,
            right = size.width,
            bottom = baseTop + u * 0.022f
        ) {
            // Soft warm interior glow rising gently behind the piled treasure inside the chest
            val innerGlowR = chestW * when (tier) {
                MonthlyChestTier.BRONZE -> 0.42f
                MonthlyChestTier.SILVER -> 0.56f
                MonthlyChestTier.GOLD -> 0.72f
            }
            val innerGlowA = when (tier) {
                MonthlyChestTier.BRONZE -> 0.36f
                MonthlyChestTier.SILVER -> 0.52f
                MonthlyChestTier.GOLD -> 0.68f
            } * clampedOpen * contentAlpha
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        lightSpec.coreColor.copy(alpha = innerGlowA.coerceIn(0f, 0.85f)),
                        lightSpec.midColor.copy(alpha = (innerGlowA * 0.48f).coerceIn(0f, 0.60f)),
                        Color.Transparent
                    ),
                    center = Offset(cx, baseTop - treasurePeakH * 0.32f),
                    radius = innerGlowR.coerceAtLeast(1f)
                ),
                radius = innerGlowR,
                center = Offset(cx, baseTop - treasurePeakH * 0.32f)
            )

            // Piled treasure mound nestled INSIDE the open chest (grows smoothly in-place!)
            if (treasureReveal > 0.02f) {
                drawPiledTreasureInsideChest(
                    tier = tier,
                    cx = cx,
                    chestW = chestW,
                    baseTop = baseTop,
                    u = u,
                    revealProgress = treasureReveal,
                    strokeW = strokeW,
                    contentAlpha = contentAlpha,
                    scratch = scratch
                )
            }
        }
    }

    // =========================================================================
    // LAYER 3.5 (SILHOUETTE EXTENSIONS): Tier-distinct side rings & flared brass feet!
    // - BRONZE (나무 상자): 없음 (소박한 원목 상자 실루엣)
    // - SILVER (은 상자): 좌우 강철/은 손잡이 링
    // - GOLD (황동 상자): 좌우 황동 장미 손잡이 링 + 하단 양옆 황동 사자발(플레어 받침)
    // =========================================================================
    if (tier == MonthlyChestTier.SILVER || tier == MonthlyChestTier.GOLD) {
        val handleY = baseTop + baseH * 0.50f
        val ringR = u * (if (tier == MonthlyChestTier.GOLD) 0.044f else 0.036f)
        val leftRingCenter = Offset(chestLeft - ringR * 0.35f, handleY)
        val rightRingCenter = Offset(chestLeft + chestW + ringR * 0.35f, handleY)
        val ringOuterW = minOf(strokeW * 1.38f, ringR * 0.78f)
        val ringInnerW = (ringOuterW - strokeW * 0.72f).coerceAtLeast(ringOuterW * 0.36f)
        val ringStroke = Stroke(width = ringOuterW)
        val ringInnerStroke = Stroke(width = ringInnerW)
        listOf(leftRingCenter, rightRingCenter).forEach { rc ->
            drawCircle(color = ChestInkOutline.copy(alpha = contentAlpha), radius = ringR, center = rc, style = ringStroke)
            drawCircle(color = palette.trimLight.copy(alpha = contentAlpha), radius = ringR, center = rc, style = ringInnerStroke)
        }
    }
    if (tier == MonthlyChestTier.GOLD) {
        // Flared ornate antique-brass claw feet extending cleanly below the base corners!
        val footW = chestW * 0.16f
        val footH = u * 0.056f
        val footY = baseBottom - footH * 0.42f
        val leftFoot = scratch.primaryPath.apply {
            rewind()
            moveTo(chestLeft + chestW * 0.03f, footY)
            lineTo(chestLeft - chestW * 0.045f, footY + footH)
            lineTo(chestLeft + footW, footY + footH)
            lineTo(chestLeft + footW * 1.05f, footY)
            close()
        }
        val rightFoot = scratch.secondaryPath.apply {
            rewind()
            moveTo(chestLeft + chestW - chestW * 0.03f, footY)
            lineTo(chestLeft + chestW + chestW * 0.045f, footY + footH)
            lineTo(chestLeft + chestW - footW, footY + footH)
            lineTo(chestLeft + chestW - footW * 1.05f, footY)
            close()
        }
        val footBrush = Brush.verticalGradient(
            colors = listOf(palette.trimLight, palette.trimMid, palette.trimDark),
            startY = footY,
            endY = footY + footH
        )
        drawPath(leftFoot, brush = footBrush, alpha = contentAlpha)
        drawPath(leftFoot, color = ChestInkOutline.copy(alpha = contentAlpha), style = Stroke(strokeW * 0.92f, join = StrokeJoin.Round))
        drawPath(rightFoot, brush = footBrush, alpha = contentAlpha)
        drawPath(rightFoot, color = ChestInkOutline.copy(alpha = contentAlpha), style = Stroke(strokeW * 0.92f, join = StrokeJoin.Round))
    }

    // =========================================================================
    // LAYER 4 (CHEST FRONT BOX): Rich material wall + tier-distinct hardware & trim
    // =========================================================================
    val baseRect = Rect(chestLeft, baseTop, chestLeft + chestW, baseBottom)
    val baseCorner = CornerRadius(
        u * (if (tier == MonthlyChestTier.BRONZE) 0.040f else 0.055f),
        u * (if (tier == MonthlyChestTier.BRONZE) 0.040f else 0.055f)
    )
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(palette.bodyTop, palette.bodyBottom),
            startY = baseTop,
            endY = baseBottom
        ),
        topLeft = baseRect.topLeft,
        size = baseRect.size,
        cornerRadius = baseCorner,
        alpha = contentAlpha
    )

    // Deep ambient occlusion strip right beneath the front lip for crisp 3D depth
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Black.copy(alpha = 0.28f * contentAlpha),
                Color.Transparent
            ),
            startY = baseTop + rimH,
            endY = baseTop + rimH + baseH * 0.24f
        ),
        topLeft = Offset(chestLeft + chestW * 0.06f, baseTop + rimH),
        size = Size(chestW * 0.88f, baseH * 0.24f)
    )

    // Tier-specific front panel craftsmanship!
    when (tier) {
        MonthlyChestTier.BRONZE -> {
            // 나무 상자: 3단 원목 판자 틈 + 판자 위쪽 따뜻한 빛 베벨 + 나뭇결 곡선 & 옹이
            for (i in 1..2) {
                val py = baseTop + rimH + (baseH - rimH) * (i / 3f)
                drawLine(
                    color = Color(0xFF47250E).copy(alpha = 0.62f * contentAlpha),
                    start = Offset(chestLeft + chestW * 0.05f, py),
                    end = Offset(chestLeft + chestW * 0.95f, py),
                    strokeWidth = strokeW * 0.78f
                )
                drawLine(
                    color = Color(0xFFE9B67C).copy(alpha = 0.36f * contentAlpha),
                    start = Offset(chestLeft + chestW * 0.07f, py + strokeW * 0.75f),
                    end = Offset(chestLeft + chestW * 0.93f, py + strokeW * 0.75f),
                    strokeWidth = strokeW * 0.45f
                )
            }
            // Organic wood grain lines on front oak planks
            val grainColor = Color(0xFF5A3114).copy(alpha = 0.26f * contentAlpha)
            val grain1 = scratch.primaryPath.apply {
                rewind()
                moveTo(chestLeft + chestW * 0.16f, baseTop + baseH * 0.44f)
                quadraticTo(chestLeft + chestW * 0.26f, baseTop + baseH * 0.40f, chestLeft + chestW * 0.36f, baseTop + baseH * 0.45f)
            }
            val grain2 = scratch.secondaryPath.apply {
                rewind()
                moveTo(chestLeft + chestW * 0.64f, baseTop + baseH * 0.74f)
                quadraticTo(chestLeft + chestW * 0.75f, baseTop + baseH * 0.70f, chestLeft + chestW * 0.84f, baseTop + baseH * 0.75f)
            }
            drawPath(grain1, color = grainColor, style = Stroke(strokeW * 0.48f, cap = StrokeCap.Round))
            drawPath(grain2, color = grainColor, style = Stroke(strokeW * 0.48f, cap = StrokeCap.Round))
            // Tiny rustic wood knot
            drawOval(
                color = grainColor,
                topLeft = Offset(chestLeft + chestW * 0.22f, baseTop + baseH * 0.69f),
                size = Size(chestW * 0.065f, baseH * 0.085f),
                style = Stroke(strokeW * 0.45f)
            )
        }
        MonthlyChestTier.SILVER -> {
            // 은 상자: 정밀 베벨 철판 패널 + 사선 메탈릭 광택 + 양옆 은빛 문양
            val panelInsetX = chestW * 0.15f
            val panelTop = baseTop + rimH + baseH * 0.08f
            val panelH = baseH * 0.62f
            drawRoundRect(
                color = Color(0xFF7CA4C2).copy(alpha = 0.25f * contentAlpha),
                topLeft = Offset(chestLeft + panelInsetX, panelTop),
                size = Size(chestW - panelInsetX * 2f, panelH),
                cornerRadius = CornerRadius(u * 0.02f, u * 0.02f),
                style = Stroke(width = strokeW * 0.60f)
            )
            // Brushed diagonal silver metallic reflection streak across the steel panel
            val sheenPath = scratch.primaryPath.apply {
                rewind()
                moveTo(chestLeft + chestW * 0.24f, baseBottom - baseH * 0.14f)
                lineTo(chestLeft + chestW * 0.38f, baseTop + rimH)
                lineTo(chestLeft + chestW * 0.46f, baseTop + rimH)
                lineTo(chestLeft + chestW * 0.32f, baseBottom - baseH * 0.14f)
                close()
            }
            drawPath(sheenPath, color = Color.White.copy(alpha = 0.13f * contentAlpha))
            drawTinyPawPrint(
                center = Offset(chestLeft + chestW * 0.24f, baseTop + baseH * 0.62f),
                radius = u * 0.032f,
                color = Color(0xFFA8C6DC).copy(alpha = 0.34f * contentAlpha)
            )
            drawTinyPawPrint(
                center = Offset(chestLeft + chestW * 0.76f, baseTop + baseH * 0.62f),
                radius = u * 0.032f,
                color = Color(0xFFA8C6DC).copy(alpha = 0.34f * contentAlpha)
            )
        }
        MonthlyChestTier.GOLD -> {
            // 황동 상자: 왕실 버건디 패널 위 화려한 양각 황동 필리그리(덩굴 문양) + 사선 황금 광택
            val sheenPath = scratch.rayPath.apply {
                rewind()
                moveTo(chestLeft + chestW * 0.20f, baseBottom - baseH * 0.14f)
                lineTo(chestLeft + chestW * 0.35f, baseTop + rimH)
                lineTo(chestLeft + chestW * 0.44f, baseTop + rimH)
                lineTo(chestLeft + chestW * 0.29f, baseBottom - baseH * 0.14f)
                close()
            }
            drawPath(sheenPath, color = Color(0xFFFFF3B0).copy(alpha = 0.14f * contentAlpha))

            val leftFiligree = scratch.primaryPath.apply {
                rewind()
                moveTo(chestLeft + chestW * 0.17f, baseBottom - baseH * 0.24f)
                cubicTo(
                    chestLeft + chestW * 0.22f, baseTop + baseH * 0.32f,
                    chestLeft + chestW * 0.34f, baseTop + baseH * 0.44f,
                    cx - chestW * 0.13f, baseTop + baseH * 0.66f
                )
            }
            val rightFiligree = scratch.secondaryPath.apply {
                rewind()
                moveTo(chestLeft + chestW * 0.83f, baseBottom - baseH * 0.24f)
                cubicTo(
                    chestLeft + chestW * 0.78f, baseTop + baseH * 0.32f,
                    chestLeft + chestW * 0.66f, baseTop + baseH * 0.44f,
                    cx + chestW * 0.13f, baseTop + baseH * 0.66f
                )
            }
            drawPath(leftFiligree, color = palette.trimDark.copy(alpha = 0.75f * contentAlpha), style = Stroke(width = strokeW * 1.65f, cap = StrokeCap.Round))
            drawPath(rightFiligree, color = palette.trimDark.copy(alpha = 0.75f * contentAlpha), style = Stroke(width = strokeW * 1.65f, cap = StrokeCap.Round))
            drawPath(leftFiligree, color = palette.trimLight.copy(alpha = 0.94f * contentAlpha), style = Stroke(width = strokeW * 0.92f, cap = StrokeCap.Round))
            drawPath(rightFiligree, color = palette.trimLight.copy(alpha = 0.94f * contentAlpha), style = Stroke(width = strokeW * 0.92f, cap = StrokeCap.Round))
        }
    }

    // Metallic rim & vertical corner bands (using shared bandW defined above)
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(palette.trimLight, palette.trimMid, palette.trimDark),
            startY = baseTop,
            endY = baseTop + rimH
        ),
        topLeft = Offset(chestLeft, baseTop),
        size = Size(chestW, rimH),
        cornerRadius = CornerRadius(u * 0.02f, u * 0.02f),
        alpha = contentAlpha
    )
    // Left vertical metal band
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(palette.trimLight, palette.trimMid, palette.trimDark),
            startX = chestLeft,
            endX = chestLeft + bandW
        ),
        topLeft = Offset(chestLeft, baseTop),
        size = Size(bandW, baseH),
        cornerRadius = CornerRadius(u * 0.03f, u * 0.03f),
        alpha = contentAlpha
    )
    // Right vertical metal band
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(palette.trimDark, palette.trimMid, palette.trimLight),
            startX = chestLeft + chestW - bandW,
            endX = chestLeft + chestW
        ),
        topLeft = Offset(chestLeft + chestW - bandW, baseTop),
        size = Size(bandW, baseH),
        cornerRadius = CornerRadius(u * 0.03f, u * 0.03f),
        alpha = contentAlpha
    )
    // Inner metallic crease outlines separating bands from panels
    drawLine(
        color = ChestInkOutline.copy(alpha = 0.82f * contentAlpha),
        start = Offset(chestLeft + bandW, baseTop + rimH),
        end = Offset(chestLeft + bandW, baseBottom),
        strokeWidth = strokeW * 0.78f
    )
    drawLine(
        color = ChestInkOutline.copy(alpha = 0.82f * contentAlpha),
        start = Offset(chestLeft + chestW - bandW, baseTop + rimH),
        end = Offset(chestLeft + chestW - bandW, baseBottom),
        strokeWidth = strokeW * 0.78f
    )

    val bottomTrimH = baseH * (if (tier == MonthlyChestTier.BRONZE) 0.14f else 0.18f)
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(palette.trimLight.copy(alpha = 0.85f), palette.trimMid, palette.trimDark),
            startY = baseBottom - bottomTrimH,
            endY = baseBottom
        ),
        topLeft = Offset(chestLeft, baseBottom - bottomTrimH),
        size = Size(chestW, bottomTrimH),
        cornerRadius = CornerRadius(u * 0.03f, u * 0.03f),
        alpha = contentAlpha
    )

    // Specular edge gleam on Silver & Brass rims!
    if (tier != MonthlyChestTier.BRONZE) {
        drawLine(
            color = Color.White.copy(alpha = (if (tier == MonthlyChestTier.GOLD) 0.72f else 0.82f) * contentAlpha),
            start = Offset(chestLeft + u * 0.025f, baseTop + strokeW * 0.65f),
            end = Offset(chestLeft + chestW - u * 0.025f, baseTop + strokeW * 0.65f),
            strokeWidth = strokeW * 0.55f,
            cap = StrokeCap.Round
        )
    }

    // Tier-distinct corner hardware: iron nails (Wood) vs riveted steel gussets + sapphires (Silver) vs brass medallions + rubies (Brass)
    val leftCornerPos = Offset(chestLeft + bandW * 0.50f, baseBottom - bottomTrimH * 0.54f)
    val rightCornerPos = Offset(chestLeft + chestW - bandW * 0.50f, baseBottom - bottomTrimH * 0.54f)
    val leftMidRivet = Offset(chestLeft + bandW * 0.50f, baseTop + rimH + (baseH - rimH - bottomTrimH) * 0.45f)
    val rightMidRivet = Offset(chestLeft + chestW - bandW * 0.50f, baseTop + rimH + (baseH - rimH - bottomTrimH) * 0.45f)

    when (tier) {
        MonthlyChestTier.BRONZE -> {
            // Simple matte hammered iron nail rivets
            listOf(leftCornerPos, rightCornerPos, leftMidRivet, rightMidRivet).forEach { pos ->
                drawCircle(color = palette.trimLight.copy(alpha = contentAlpha), radius = u * 0.015f, center = pos)
                drawCircle(color = ChestInkOutline.copy(alpha = contentAlpha), radius = u * 0.015f, center = pos, style = Stroke(strokeW * 0.55f))
            }
        }
        MonthlyChestTier.SILVER -> {
            // Polished steel rivets + faceted icy sapphire corner gems
            listOf(leftMidRivet, rightMidRivet).forEach { pos ->
                drawCircle(color = Color.White.copy(alpha = contentAlpha), radius = u * 0.016f, center = pos)
                drawCircle(color = ChestInkOutline.copy(alpha = contentAlpha), radius = u * 0.016f, center = pos, style = Stroke(strokeW * 0.55f))
            }
            drawFacetedGem(leftCornerPos, u * 0.028f, palette.gemColor, palette.gemHighlight, strokeW * 0.65f, contentAlpha)
            drawFacetedGem(rightCornerPos, u * 0.028f, palette.gemColor, palette.gemHighlight, strokeW * 0.65f, contentAlpha)
        }
        MonthlyChestTier.GOLD -> {
            // Ornate beaded brass studs + glowing ruby corner medallions
            listOf(leftMidRivet, rightMidRivet).forEach { pos ->
                drawCircle(color = palette.trimLight.copy(alpha = contentAlpha), radius = u * 0.019f, center = pos)
                drawCircle(color = ChestInkOutline.copy(alpha = contentAlpha), radius = u * 0.019f, center = pos, style = Stroke(strokeW * 0.60f))
            }
            drawFacetedGem(leftCornerPos, u * 0.031f, palette.gemColor, palette.gemHighlight, strokeW * 0.68f, contentAlpha)
            drawFacetedGem(rightCornerPos, u * 0.031f, palette.gemColor, palette.gemHighlight, strokeW * 0.68f, contentAlpha)
        }
    }

    // Crisp outline around base box
    drawRoundRect(
        color = ChestInkOutline.copy(alpha = contentAlpha),
        topLeft = baseRect.topLeft,
        size = baseRect.size,
        cornerRadius = baseCorner,
        style = Stroke(width = outerStrokeW)
    )
    drawLine(
        color = ChestInkOutline.copy(alpha = contentAlpha),
        start = Offset(chestLeft, baseTop + rimH),
        end = Offset(chestLeft + chestW, baseTop + rimH),
        strokeWidth = strokeW * 0.86f
    )

    // Center metallic latch staple mounted directly on the front rim (physically holds the padlock!)
    val stapleW = chestW * (if (tier == MonthlyChestTier.GOLD) 0.16f else 0.135f)
    val stapleH = rimH * 1.22f
    val stapleLeft = cx - stapleW * 0.5f
    val stapleTop = baseTop - rimH * 0.14f
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(palette.trimLight, palette.trimMid, palette.trimDark),
            startY = stapleTop,
            endY = stapleTop + stapleH
        ),
        topLeft = Offset(stapleLeft, stapleTop),
        size = Size(stapleW, stapleH),
        cornerRadius = CornerRadius(u * 0.018f, u * 0.018f),
        alpha = contentAlpha
    )
    drawRoundRect(
        color = ChestInkOutline.copy(alpha = contentAlpha),
        topLeft = Offset(stapleLeft, stapleTop),
        size = Size(stapleW, stapleH),
        cornerRadius = CornerRadius(u * 0.018f, u * 0.018f),
        style = Stroke(width = strokeW * 0.86f)
    )

    // For GOLD (황동 상자) when open: a couple of gleaming coins & a ruby brimming right over the front rim!
    if (tier == MonthlyChestTier.GOLD && clampedOpen >= lidPivotSplit && treasureReveal > 0.25f) {
        val spillAlpha = (((treasureReveal - 0.25f) / 0.75f).coerceIn(0f, 1f)) * contentAlpha
        val spillCoinStroke = (strokeW * 0.48f).coerceIn(1.0.dp.toPx(), 2.2.dp.toPx())
        drawTreasureCoin(
            center = Offset(chestLeft + chestW * 0.22f, baseTop + rimH * 0.12f),
            rx = u * 0.036f,
            ry = u * 0.023f,
            isSilver = false,
            strokeW = spillCoinStroke,
            alpha = spillAlpha
        )
        drawTreasureCoin(
            center = Offset(chestLeft + chestW * 0.78f, baseTop + rimH * 0.10f),
            rx = u * 0.036f,
            ry = u * 0.023f,
            isSilver = false,
            strokeW = spillCoinStroke,
            alpha = spillAlpha
        )
        drawFacetedGem(
            center = Offset(chestLeft + chestW * 0.70f, baseTop + rimH * 0.16f),
            radius = u * 0.026f,
            color = Color(0xFFF03C72),
            highlight = Color(0xFFFFD0DF),
            strokeW = spillCoinStroke,
            alpha = spillAlpha
        )
    }

    // =========================================================================
    // LAYER 5 (SINGLE HINGED LID — FRONT LIFT PHASE): openProgress < 0.28
    // All metal straps, slats, and rim bands are strictly clipped inside lidPath so
    // curved dome edges & vertical bands align 0.0px flush with the base box!
    // =========================================================================
    if (clampedOpen < lidPivotSplit) {
        val liftT = (clampedOpen / lidPivotSplit).coerceIn(0f, 1f)
        val frontLipY = baseTop + u * 0.010f - liftT * u * 0.055f
        val tierDomeScale = when (tier) {
            MonthlyChestTier.BRONZE -> 0.93f
            MonthlyChestTier.SILVER -> 1.02f
            MonthlyChestTier.GOLD -> 1.12f
        }
        val effectiveLidH = lidH * tierDomeScale * (1f - liftT * 0.80f)
        val lidTop = frontLipY - effectiveLidH
        val lidOverhang = chestW * 0.012f
        val lidLeft = chestLeft - lidOverhang
        val lidRight = chestLeft + chestW + lidOverhang
        val shoulderY = lidTop + effectiveLidH * 0.44f
        val archCtrlY = lidTop - effectiveLidH * 0.24f
        val lidApexY = 0.5f * shoulderY + 0.5f * archCtrlY // exact quadratic Bezier apex at t = 0.5

        val lidPath = scratch.primaryPath.apply {
            rewind()
            moveTo(lidLeft, frontLipY)
            lineTo(lidLeft, shoulderY)
            quadraticTo(cx, archCtrlY, lidRight, shoulderY)
            lineTo(lidRight, frontLipY)
            close()
        }

        clipPath(lidPath) {
            // 1) Lid panel fill
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(palette.lidTop, palette.lidBottom),
                    startY = lidApexY,
                    endY = frontLipY
                ),
                topLeft = Offset(lidLeft, lidApexY - strokeW),
                size = Size(lidRight - lidLeft, frontLipY - lidApexY + strokeW * 2f),
                alpha = contentAlpha
            )

            // 2) Tier-distinct lid surface details
            when (tier) {
                MonthlyChestTier.BRONZE -> {
                    val slat1 = scratch.secondaryPath.apply {
                        rewind()
                        moveTo(lidLeft, frontLipY - effectiveLidH * 0.36f)
                        quadraticTo(cx, frontLipY - effectiveLidH * 0.52f, lidRight, frontLipY - effectiveLidH * 0.36f)
                    }
                    drawPath(slat1, color = Color(0xFF47250E).copy(alpha = 0.52f * contentAlpha), style = Stroke(strokeW * 0.70f))
                    val slat2 = scratch.secondaryPath.apply {
                        rewind()
                        moveTo(lidLeft, frontLipY - effectiveLidH * 0.68f)
                        quadraticTo(cx, frontLipY - effectiveLidH * 0.84f, lidRight, frontLipY - effectiveLidH * 0.68f)
                    }
                    drawPath(slat2, color = Color(0xFF47250E).copy(alpha = 0.42f * contentAlpha), style = Stroke(strokeW * 0.62f))
                }
                MonthlyChestTier.SILVER -> {
                    val glossPath = scratch.secondaryPath.apply {
                        rewind()
                        moveTo(chestLeft + chestW * 0.14f, lidApexY + effectiveLidH * 0.22f)
                        quadraticTo(cx, lidApexY + effectiveLidH * 0.02f, chestLeft + chestW * 0.86f, lidApexY + effectiveLidH * 0.22f)
                    }
                    drawPath(glossPath, color = Color.White.copy(alpha = 0.44f * contentAlpha), style = Stroke(width = strokeW * 1.35f, cap = StrokeCap.Round))
                    val centerStrapW = bandW * 0.86f
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(palette.trimDark, palette.trimLight, palette.trimMid, palette.trimDark),
                            startX = cx - centerStrapW * 0.5f,
                            endX = cx + centerStrapW * 0.5f
                        ),
                        topLeft = Offset(cx - centerStrapW * 0.5f, lidApexY - strokeW),
                        size = Size(centerStrapW, frontLipY - lidApexY + strokeW * 2f),
                        alpha = contentAlpha
                    )
                    drawLine(
                        color = ChestInkOutline.copy(alpha = 0.82f * contentAlpha),
                        start = Offset(cx - centerStrapW * 0.5f, lidApexY - strokeW),
                        end = Offset(cx - centerStrapW * 0.5f, frontLipY),
                        strokeWidth = strokeW * 0.76f
                    )
                    drawLine(
                        color = ChestInkOutline.copy(alpha = 0.82f * contentAlpha),
                        start = Offset(cx + centerStrapW * 0.5f, lidApexY - strokeW),
                        end = Offset(cx + centerStrapW * 0.5f, frontLipY),
                        strokeWidth = strokeW * 0.76f
                    )
                }
                MonthlyChestTier.GOLD -> {
                    val glossPath = scratch.secondaryPath.apply {
                        rewind()
                        moveTo(chestLeft + chestW * 0.12f, lidApexY + effectiveLidH * 0.22f)
                        quadraticTo(cx, lidApexY + effectiveLidH * 0.02f, chestLeft + chestW * 0.88f, lidApexY + effectiveLidH * 0.22f)
                    }
                    drawPath(glossPath, color = Color(0xFFFFF7BF).copy(alpha = 0.52f * contentAlpha), style = Stroke(width = strokeW * 1.45f, cap = StrokeCap.Round))
                    val centerStrapW = bandW * 1.00f
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(palette.trimDark, palette.trimLight, palette.trimMid, palette.trimDark),
                            startX = cx - centerStrapW * 0.5f,
                            endX = cx + centerStrapW * 0.5f
                        ),
                        topLeft = Offset(cx - centerStrapW * 0.5f, lidApexY - strokeW),
                        size = Size(centerStrapW, frontLipY - lidApexY + strokeW * 2f),
                        alpha = contentAlpha
                    )
                    drawLine(
                        color = ChestInkOutline.copy(alpha = 0.82f * contentAlpha),
                        start = Offset(cx - centerStrapW * 0.5f, lidApexY - strokeW),
                        end = Offset(cx - centerStrapW * 0.5f, frontLipY),
                        strokeWidth = strokeW * 0.78f
                    )
                    drawLine(
                        color = ChestInkOutline.copy(alpha = 0.82f * contentAlpha),
                        start = Offset(cx + centerStrapW * 0.5f, lidApexY - strokeW),
                        end = Offset(cx + centerStrapW * 0.5f, frontLipY),
                        strokeWidth = strokeW * 0.78f
                    )
                }
            }

            // 3) Lower metallic lip collar along frontLipY (fits 0.0px flush onto the base rim!)
            val lidLipH = (rimH * 0.52f).coerceAtMost(effectiveLidH * 0.34f)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(palette.trimLight, palette.trimMid, palette.trimDark),
                    startY = frontLipY - lidLipH,
                    endY = frontLipY
                ),
                topLeft = Offset(lidLeft, frontLipY - lidLipH),
                size = Size(lidRight - lidLeft, lidLipH),
                alpha = contentAlpha
            )
            drawLine(
                color = ChestInkOutline.copy(alpha = 0.80f * contentAlpha),
                start = Offset(lidLeft, frontLipY - lidLipH),
                end = Offset(lidRight, frontLipY - lidLipH),
                strokeWidth = strokeW * 0.76f
            )

            // 4) Left & Right vertical metal straps — 0.0px flush with base box's bandW and clipped to dome!
            val leftBandRight = chestLeft + bandW
            val rightBandLeft = chestLeft + chestW - bandW
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(palette.trimLight, palette.trimMid, palette.trimDark),
                    startX = lidLeft,
                    endX = leftBandRight
                ),
                topLeft = Offset(lidLeft, lidApexY - strokeW),
                size = Size(leftBandRight - lidLeft, frontLipY - lidApexY + strokeW * 2f),
                alpha = contentAlpha
            )
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(palette.trimDark, palette.trimMid, palette.trimLight),
                    startX = rightBandLeft,
                    endX = lidRight
                ),
                topLeft = Offset(rightBandLeft, lidApexY - strokeW),
                size = Size(lidRight - rightBandLeft, frontLipY - lidApexY + strokeW * 2f),
                alpha = contentAlpha
            )
            // Crisp vertical inner seam lines matching base box's band edges exactly
            drawLine(
                color = ChestInkOutline.copy(alpha = 0.82f * contentAlpha),
                start = Offset(leftBandRight, lidApexY - strokeW),
                end = Offset(leftBandRight, frontLipY),
                strokeWidth = strokeW * 0.78f
            )
            drawLine(
                color = ChestInkOutline.copy(alpha = 0.82f * contentAlpha),
                start = Offset(rightBandLeft, lidApexY - strokeW),
                end = Offset(rightBandLeft, frontLipY),
                strokeWidth = strokeW * 0.78f
            )

            // 5) Upper curved metallic rim highlight hugging the inner top arch of the lid!
            val topArchTrim = scratch.rayPath.apply {
                rewind()
                moveTo(lidLeft, shoulderY)
                quadraticTo(cx, archCtrlY, lidRight, shoulderY)
            }
            drawPath(
                path = topArchTrim,
                color = (if (tier == MonthlyChestTier.BRONZE) palette.trimMid else palette.trimLight).copy(alpha = 0.85f * contentAlpha),
                style = Stroke(width = strokeW * (if (tier == MonthlyChestTier.BRONZE) 1.35f else 1.75f), cap = StrokeCap.Round)
            )

            // 6) Lid strap rivets aligned vertically with base box's rivets!
            val lidRivetY = frontLipY - lidLipH - (frontLipY - lidLipH - shoulderY) * 0.42f
            listOf(
                Offset(chestLeft + bandW * 0.50f, lidRivetY),
                Offset(chestLeft + chestW - bandW * 0.50f, lidRivetY)
            ).forEach { rPos ->
                drawCircle(
                    color = (if (tier == MonthlyChestTier.SILVER) Color.White else palette.trimLight).copy(alpha = contentAlpha),
                    radius = u * 0.014f,
                    center = rPos
                )
                drawCircle(
                    color = ChestInkOutline.copy(alpha = contentAlpha),
                    radius = u * 0.014f,
                    center = rPos,
                    style = Stroke(strokeW * 0.55f)
                )
            }
        }

        // Bold crisp outer ink outline around the lid dome
        drawPath(
            path = lidPath,
            color = ChestInkOutline.copy(alpha = contentAlpha),
            style = Stroke(width = outerStrokeW, join = StrokeJoin.Round)
        )

        // Tier-distinct lid top finial seated flush on the dome arch!
        when (tier) {
            MonthlyChestTier.BRONZE -> Unit // 소박한 민무늬 나무 뚜껑
            MonthlyChestTier.SILVER -> {
                drawFacetedGem(
                    center = Offset(cx, lidApexY + effectiveLidH * 0.24f),
                    radius = u * 0.036f * (1f - liftT * 0.45f),
                    color = palette.gemColor,
                    highlight = palette.gemHighlight,
                    strokeW = strokeW * 0.65f,
                    alpha = contentAlpha
                )
            }
            MonthlyChestTier.GOLD -> {
                drawMiniCrown(
                    center = Offset(cx, lidApexY - effectiveLidH * 0.02f),
                    crownW = chestW * 0.34f,
                    crownH = u * 0.145f * (1f - liftT * 0.58f),
                    strokeW = strokeW * 0.85f,
                    alpha = contentAlpha
                )
                if (!dimmed && liftT < 0.15f) {
                    drawFourPointSparkleFast(
                        path = scratch.sparklePath,
                        center = Offset(chestLeft + chestW * 0.14f, shoulderY - effectiveLidH * 0.08f),
                        radius = u * 0.048f,
                        color = Color(0xFFFFF8C8),
                        alpha = 0.88f * contentAlpha
                    )
                    drawFourPointSparkleFast(
                        path = scratch.sparklePath,
                        center = Offset(chestLeft + chestW * 0.88f, baseTop + rimH * 0.4f),
                        radius = u * 0.036f,
                        color = Color(0xFFFFEE96),
                        alpha = 0.78f * contentAlpha
                    )
                }
            }
        }

        // Radiant light leaking out of the closed/cracking chest seam right before bursting open!
        val seamStrength = maxOf(seamGlowAlpha, liftT * 0.95f).coerceIn(0f, 1f)
        if (seamStrength > 0.01f) {
            val sAlpha = seamStrength * contentAlpha
            val seamGlowR = chestW * 0.56f
            val seamY = (frontLipY + baseTop) * 0.5f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        lightSpec.coreColor.copy(alpha = 0.94f * sAlpha),
                        lightSpec.midColor.copy(alpha = 0.48f * sAlpha),
                        Color.Transparent
                    ),
                    center = Offset(cx, seamY),
                    radius = seamGlowR
                ),
                topLeft = Offset(cx - seamGlowR, seamY - u * 0.06f),
                size = Size(seamGlowR * 2f, u * 0.13f)
            )
            drawLine(
                color = lightSpec.coreColor.copy(alpha = 0.96f * sAlpha),
                start = Offset(chestLeft + chestW * 0.04f, seamY),
                end = Offset(chestLeft + chestW * 0.96f, seamY),
                strokeWidth = strokeW * (1.7f + liftT * 1.4f),
                cap = StrokeCap.Round
            )
        }
    }

    // =========================================================================
    // LAYER 6 (FRONT LATCH): Tier-distinct padlock at exact geo.lockCenter / geo.keyholeCenter!
    // When restUnlockedLockOnGround is true (already-opened chest on home), the unlocked padlock
    // lies tilted on the ground beside the front base of the chest with its shackle popped open.
    // =========================================================================
    if (restUnlockedLockOnGround) {
        val dropCenter = Offset(
            x = cx + chestW * 0.30f,
            y = baseBottom - u * 0.005f
        )
        val dropW = geo.lockWidth * 0.96f
        val dropH = geo.lockHeight * 0.96f
        // Soft ground shadow underneath the fallen padlock
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF1F1713).copy(alpha = 0.32f * contentAlpha),
                    Color(0xFF1F1713).copy(alpha = 0.12f * contentAlpha),
                    Color.Transparent
                ),
                center = Offset(dropCenter.x + u * 0.012f, dropCenter.y + u * 0.048f),
                radius = dropW * 0.72f
            ),
            topLeft = Offset(dropCenter.x - dropW * 0.58f, dropCenter.y + u * 0.016f),
            size = Size(dropW * 1.24f, dropH * 0.62f)
        )
        withTransform({
            rotate(degrees = 56f, pivot = dropCenter)
        }) {
            drawBonePadlock(
                center = dropCenter,
                width = dropW,
                height = dropH,
                shackleLift = u * 0.064f,
                palette = palette,
                tier = tier,
                strokeW = strokeW * 0.84f,
                alpha = contentAlpha,
                scratch = scratch,
                shackleSwungOpen = true
            )
        }
    } else {
        val lockAlpha = ((1f - lockPopProgress * 1.05f) * contentAlpha).coerceIn(0f, 1f)
        if (lockAlpha > 0.02f) {
            val popArcX = lockPopProgress * u * 0.14f
            val popArcY = -sin(lockPopProgress * PI.toFloat()) * u * 0.16f + lockPopProgress * lockPopProgress * u * 0.18f
            val lockCenterX = geo.lockCenter.x + lockShakeOffsetPx + popArcX
            val lockCenterY = geo.lockCenter.y + popArcY
            val lockRot = lockPopProgress * 32f + lockShakeOffsetPx * 0.62f
            val shackleOpenOffset = u * (
                clampedShackle * 0.036f +
                    lockPopProgress * 0.026f +
                    (if (clampedOpen > 0.05f && clampedShackle < 0.01f) 0.026f else 0f)
                )
            withTransform({
                rotate(degrees = lockRot, pivot = Offset(lockCenterX, lockCenterY))
            }) {
                drawBonePadlock(
                    center = Offset(lockCenterX, lockCenterY),
                    width = geo.lockWidth,
                    height = geo.lockHeight,
                    shackleLift = shackleOpenOffset,
                    palette = palette,
                    tier = tier,
                    strokeW = strokeW * 0.88f,
                    alpha = lockAlpha,
                    scratch = scratch
                )
            }
        }
    }

    // =========================================================================
    // LAYER 7 (FOREGROUND GLARE): Subtle treasure sparkles & shimmer right on the piled hoard!
    // =========================================================================
    if (treasureReveal > 0.05f) {
        drawTreasureForegroundSparkles(
            tier = tier,
            spec = lightSpec,
            treasureCenter = treasureFocusCenter,
            mouthY = baseTop,
            chestW = chestW,
            u = u,
            revealProgress = treasureReveal,
            glowPhase = glowPhase,
            pulse = pulse,
            contentAlpha = contentAlpha,
            scratch = scratch
        )
    }
}

private fun DrawScope.drawMysteryBackRaysAndHalo(
    spec: MysteryLightSpec,
    origin: Offset,
    u: Float,
    strength: Float,
    glowPhase: Float,
    pulse: Float,
    scratch: ChestDrawScratch
) {
    // 1) Wide soft outer bloom halo
    val haloR = u * spec.haloRadiusFactor * (0.65f + 0.35f * strength) * pulse
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                spec.coreColor.copy(alpha = (spec.haloAlpha * strength).coerceIn(0f, 1f)),
                spec.midColor.copy(alpha = (spec.haloAlpha * 0.56f * strength).coerceIn(0f, 1f)),
                spec.outerColor.copy(alpha = (spec.haloAlpha * 0.22f * strength).coerceIn(0f, 1f)),
                Color.Transparent
            ),
            center = origin,
            radius = haloR.coerceAtLeast(1f)
        ),
        radius = haloR,
        center = origin
    )

    // 2) Primary volumetric rotating god-rays radiating outward from the mystery silhouette!
    val primaryLen = u * spec.rayLengthFactor * (0.45f + 0.55f * strength) * pulse
    val baseRot = glowPhase * 2f * PI.toFloat() * 0.25f
    val rayStep = (2.0 * PI / spec.primaryRayCount).toFloat()
    val rayBrush = Brush.radialGradient(
        colors = listOf(
            spec.coreColor.copy(alpha = (spec.rayAlpha * strength).coerceIn(0f, 1f)),
            spec.midColor.copy(alpha = (spec.rayAlpha * 0.52f * strength).coerceIn(0f, 1f)),
            spec.outerColor.copy(alpha = (spec.rayAlpha * 0.12f * strength).coerceIn(0f, 1f)),
            Color.Transparent
        ),
        center = origin,
        radius = primaryLen.coerceAtLeast(1f)
    )

    val rayPath = scratch.rayPath
    for (i in 0 until spec.primaryRayCount) {
        val angle = baseRot + i * rayStep
        val lengthMod = if (i % 2 == 0) 1.0f else 0.78f
        val rLen = primaryLen * lengthMod
        val spread = spec.rayHalfSpreadRad * (if (i % 2 == 0) 1.0f else 0.72f)
        val a1 = angle - spread
        val a2 = angle + spread
        val innerR = u * spec.silhouetteRadiusFactor * 0.42f
        rayPath.rewind()
        rayPath.moveTo(origin.x + cos(a1) * innerR, origin.y + sin(a1) * innerR)
        rayPath.lineTo(origin.x + cos(a1) * rLen, origin.y + sin(a1) * rLen)
        rayPath.lineTo(origin.x + cos(a2) * rLen, origin.y + sin(a2) * rLen)
        rayPath.lineTo(origin.x + cos(a2) * innerR, origin.y + sin(a2) * innerR)
        rayPath.close()
        drawPath(path = rayPath, brush = rayBrush)
    }

    // 3) Counter-rotating sharp secondary starlight rays for Silver & Gold!
    if (spec.secondaryRayCount > 0) {
        val secLen = primaryLen * 1.16f
        val secRot = -glowPhase * 2f * PI.toFloat() * 0.18f + 0.32f
        val secStep = (2.0 * PI / spec.secondaryRayCount).toFloat()
        val secBrush = Brush.radialGradient(
            colors = listOf(
                spec.coreColor.copy(alpha = (spec.rayAlpha * 0.72f * strength).coerceIn(0f, 1f)),
                spec.midColor.copy(alpha = (spec.rayAlpha * 0.28f * strength).coerceIn(0f, 1f)),
                Color.Transparent
            ),
            center = origin,
            radius = secLen.coerceAtLeast(1f)
        )
        val secSpread = spec.rayHalfSpreadRad * 0.48f
        for (i in 0 until spec.secondaryRayCount) {
            val angle = secRot + i * secStep
            val a1 = angle - secSpread
            val a2 = angle + secSpread
            rayPath.rewind()
            rayPath.moveTo(origin.x, origin.y)
            rayPath.lineTo(origin.x + cos(a1) * secLen, origin.y + sin(a1) * secLen)
            rayPath.lineTo(origin.x + cos(a2) * secLen, origin.y + sin(a2) * secLen)
            rayPath.close()
            drawPath(path = rayPath, brush = secBrush)
        }
    }
}

/**
 * Renders a layered, gleaming treasure hoard piled INSIDE the open chest cavity.
 * Volume, height, coin density, and jewel richness escalate unmistakably:
 *   - BRONZE (나무 상자): cozy modest pile nestled low inside the mouth
 *   - SILVER (은 상자): generous medium-high heap of gold & silver coins + sapphire jewels
 *   - GOLD (황동 상자): towering overflowing royal treasure mountain brimming edge-to-edge!
 */
private fun DrawScope.drawPiledTreasureInsideChest(
    tier: MonthlyChestTier,
    cx: Float,
    chestW: Float,
    baseTop: Float,
    u: Float,
    revealProgress: Float,
    strokeW: Float,
    contentAlpha: Float,
    scratch: ChestDrawScratch
) {
    val ease = 1f - (1f - revealProgress) * (1f - revealProgress)
    val moundScaleY = (0.35f + 0.65f * ease).coerceIn(0.2f, 1.04f)
    val alpha = (revealProgress * 1.4f).coerceIn(0f, 1f) * contentAlpha
    val coinStroke = (strokeW * 0.48f).coerceIn(1.0.dp.toPx(), 2.2.dp.toPx())

    // 1) Rich base mound silhouette (gives dense volume behind every individually drawn coin & gem!)
    val moundHalfW = chestW * when (tier) {
        MonthlyChestTier.BRONZE -> 0.36f
        MonthlyChestTier.SILVER -> 0.43f
        MonthlyChestTier.GOLD -> 0.47f
    }
    val peakH = u * when (tier) {
        MonthlyChestTier.BRONZE -> 0.068f
        MonthlyChestTier.SILVER -> 0.145f
        MonthlyChestTier.GOLD -> 0.235f
    } * moundScaleY
    val moundBottomY = baseTop + u * 0.032f

    val moundPath = scratch.silhouettePath.apply {
        rewind()
        moveTo(cx - moundHalfW, moundBottomY)
        cubicTo(
            cx - moundHalfW * 0.92f, baseTop - peakH * 0.62f,
            cx - moundHalfW * 0.44f, baseTop - peakH * 1.06f,
            cx, baseTop - peakH
        )
        cubicTo(
            cx + moundHalfW * 0.44f, baseTop - peakH * 1.06f,
            cx + moundHalfW * 0.92f, baseTop - peakH * 0.62f,
            cx + moundHalfW, moundBottomY
        )
        close()
    }
    val moundColors = when (tier) {
        MonthlyChestTier.BRONZE -> listOf(Color(0xFFF3C65D), Color(0xFFD08D2B), Color(0xFF7D4912))
        MonthlyChestTier.SILVER -> listOf(Color(0xFFFFEE96), Color(0xFFE4B438), Color(0xFF8B6215))
        MonthlyChestTier.GOLD -> listOf(Color(0xFFFFF8B8), Color(0xFFFFC92C), Color(0xFFA66408))
    }
    drawPath(
        path = moundPath,
        brush = Brush.verticalGradient(
            colors = moundColors,
            startY = baseTop - peakH,
            endY = moundBottomY
        ),
        alpha = alpha
    )
    drawPath(
        path = moundPath,
        color = ChestInkOutline.copy(alpha = 0.72f * alpha),
        style = Stroke(width = coinStroke * 1.15f, join = StrokeJoin.Round)
    )

    val coinRx = u * 0.039f
    val coinRy = u * 0.024f

    fun coinAt(nx: Float, nh: Float, isSilver: Boolean = false, scale: Float = 1f) {
        drawTreasureCoin(
            center = Offset(cx + nx * chestW, baseTop - nh * peakH),
            rx = coinRx * scale,
            ry = coinRy * scale,
            isSilver = isSilver,
            strokeW = coinStroke,
            alpha = alpha
        )
    }

    when (tier) {
        MonthlyChestTier.BRONZE -> {
            // Back/upper cozy layer (4 coins)
            coinAt(-0.18f, 0.56f, scale = 0.90f)
            coinAt(-0.06f, 0.76f, scale = 0.94f)
            coinAt(0.08f, 0.74f, scale = 0.94f)
            coinAt(0.19f, 0.52f, scale = 0.90f)
            // Front rim-level layer (5 coins)
            coinAt(-0.26f, 0.16f, scale = 0.96f)
            coinAt(-0.13f, 0.24f, scale = 1.00f)
            coinAt(0.00f, 0.28f, scale = 1.02f)
            coinAt(0.14f, 0.22f, scale = 1.00f)
            coinAt(0.26f, 0.14f, scale = 0.96f)
            // 2 warm honey/amber gems + 1 cute golden bone medallion nestled in the center
            drawFacetedGem(
                center = Offset(cx - chestW * 0.16f, baseTop - peakH * 0.42f),
                radius = u * 0.025f,
                color = Color(0xFFE6842A),
                highlight = Color(0xFFFFE5B4),
                strokeW = coinStroke,
                alpha = alpha
            )
            drawFacetedGem(
                center = Offset(cx + chestW * 0.17f, baseTop - peakH * 0.36f),
                radius = u * 0.024f,
                color = Color(0xFFD96432),
                highlight = Color(0xFFFFD6C2),
                strokeW = coinStroke,
                alpha = alpha
            )
            drawTreasureBoneToken(
                center = Offset(cx, baseTop - peakH * 0.58f),
                width = u * 0.072f,
                rotationDeg = -10f,
                isSilver = false,
                strokeW = coinStroke,
                alpha = alpha
            )
        }

        MonthlyChestTier.SILVER -> {
            // Top crest layer (4 coins)
            coinAt(-0.14f, 0.84f, isSilver = true, scale = 0.90f)
            coinAt(-0.02f, 0.94f, isSilver = false, scale = 0.94f)
            coinAt(0.10f, 0.86f, isSilver = true, scale = 0.90f)
            coinAt(0.21f, 0.68f, isSilver = false, scale = 0.90f)
            // Mid heaped layer (7 coins alternating gleaming gold & polished silver)
            coinAt(-0.28f, 0.50f, isSilver = false, scale = 0.94f)
            coinAt(-0.18f, 0.58f, isSilver = false, scale = 0.98f)
            coinAt(-0.07f, 0.64f, isSilver = true, scale = 0.98f)
            coinAt(0.05f, 0.62f, isSilver = false, scale = 1.00f)
            coinAt(0.16f, 0.54f, isSilver = true, scale = 0.96f)
            coinAt(0.28f, 0.44f, isSilver = false, scale = 0.94f)
            coinAt(-0.24f, 0.70f, isSilver = true, scale = 0.88f)
            // Front heaped layer (7 coins)
            coinAt(-0.34f, 0.16f, isSilver = true, scale = 0.96f)
            coinAt(-0.22f, 0.24f, isSilver = false, scale = 1.02f)
            coinAt(-0.10f, 0.28f, isSilver = false, scale = 1.04f)
            coinAt(0.02f, 0.26f, isSilver = true, scale = 1.04f)
            coinAt(0.14f, 0.28f, isSilver = false, scale = 1.02f)
            coinAt(0.25f, 0.22f, isSilver = true, scale = 0.98f)
            coinAt(0.35f, 0.14f, isSilver = false, scale = 0.94f)
            // 5 vivid faceted jewels (sapphire, turquoise, crystal, rose) nestled throughout the heap
            drawFacetedGem(Offset(cx - chestW * 0.20f, baseTop - peakH * 0.46f), u * 0.030f, Color(0xFF2ECDF2), Color(0xFFE0FDFF), coinStroke, alpha)
            drawFacetedGem(Offset(cx + chestW * 0.19f, baseTop - peakH * 0.48f), u * 0.032f, Color(0xFF2896F0), Color(0xFFD6F1FF), coinStroke, alpha)
            drawFacetedGem(Offset(cx - chestW * 0.03f, baseTop - peakH * 0.82f), u * 0.034f, Color(0xFF39DDF7), Color(0xFFFFFFFF), coinStroke, alpha)
            drawFacetedGem(Offset(cx + chestW * 0.28f, baseTop - peakH * 0.26f), u * 0.025f, Color(0xFFEC5A9A), Color(0xFFFFD8E8), coinStroke, alpha)
            drawFacetedGem(Offset(cx - chestW * 0.29f, baseTop - peakH * 0.28f), u * 0.025f, Color(0xFF56C9FF), Color(0xFFE8F9FF), coinStroke, alpha)
            // Gleaming silver-gold bone medallion nestled prominently on the front slope
            drawTreasureBoneToken(
                center = Offset(cx + chestW * 0.04f, baseTop - peakH * 0.44f),
                width = u * 0.082f,
                rotationDeg = 8f,
                isSilver = true,
                strokeW = coinStroke,
                alpha = alpha
            )
        }

        MonthlyChestTier.GOLD -> {
            // Tier 4 Peak mountain (5 coins right up to the overflowing summit!)
            coinAt(-0.15f, 0.88f, scale = 0.92f)
            coinAt(-0.05f, 0.98f, scale = 0.96f)
            coinAt(0.06f, 0.96f, scale = 0.96f)
            coinAt(0.16f, 0.86f, scale = 0.92f)
            coinAt(0.00f, 0.84f, scale = 1.00f)
            // Tier 3 Upper slope (7 coins)
            coinAt(-0.28f, 0.66f, scale = 0.94f)
            coinAt(-0.19f, 0.72f, scale = 0.98f)
            coinAt(-0.09f, 0.74f, scale = 1.00f)
            coinAt(0.02f, 0.72f, scale = 1.00f)
            coinAt(0.12f, 0.74f, scale = 0.98f)
            coinAt(0.22f, 0.68f, scale = 0.96f)
            coinAt(0.30f, 0.60f, scale = 0.92f)
            // Tier 2 Mid overflowing slope (8 coins)
            coinAt(-0.36f, 0.40f, scale = 0.96f)
            coinAt(-0.26f, 0.48f, scale = 1.02f)
            coinAt(-0.15f, 0.52f, scale = 1.04f)
            coinAt(-0.04f, 0.50f, scale = 1.04f)
            coinAt(0.07f, 0.52f, scale = 1.04f)
            coinAt(0.18f, 0.48f, scale = 1.02f)
            coinAt(0.28f, 0.44f, scale = 0.98f)
            coinAt(0.37f, 0.36f, scale = 0.94f)
            // Tier 1 Front brimming edge-to-edge layer (8 coins)
            coinAt(-0.40f, 0.14f, scale = 0.96f)
            coinAt(-0.30f, 0.22f, scale = 1.04f)
            coinAt(-0.19f, 0.26f, scale = 1.06f)
            coinAt(-0.07f, 0.24f, scale = 1.06f)
            coinAt(0.05f, 0.26f, scale = 1.06f)
            coinAt(0.17f, 0.24f, scale = 1.04f)
            coinAt(0.29f, 0.20f, scale = 1.02f)
            coinAt(0.40f, 0.14f, scale = 0.96f)

            // Graceful royal pearl necklace draped across the golden mountain slope!
            for (i in 0..7) {
                val t = i / 7f
                val px = cx + (-0.28f + 0.56f * t) * chestW
                val dip = sin(t * PI.toFloat()) * peakH * 0.24f
                val py = baseTop - peakH * 0.58f + dip
                drawCircle(color = Color(0xFFFFFAF0).copy(alpha = alpha), radius = u * 0.014f, center = Offset(px, py))
                drawCircle(color = ChestInkOutline.copy(alpha = 0.72f * alpha), radius = u * 0.014f, center = Offset(px, py), style = Stroke(coinStroke * 0.75f))
            }

            // 9 rich royal jewels (rubies, emeralds, sapphires, amethysts, diamond) studded across the mountain!
            drawFacetedGem(Offset(cx - chestW * 0.24f, baseTop - peakH * 0.56f), u * 0.034f, Color(0xFFF03C72), Color(0xFFFFD6E4), coinStroke, alpha)
            drawFacetedGem(Offset(cx + chestW * 0.23f, baseTop - peakH * 0.58f), u * 0.035f, Color(0xFF28C97E), Color(0xFFD2FFE9), coinStroke, alpha)
            drawFacetedGem(Offset(cx - chestW * 0.09f, baseTop - peakH * 0.76f), u * 0.036f, Color(0xFF33B8FF), Color(0xFFE0F7FF), coinStroke, alpha)
            drawFacetedGem(Offset(cx + chestW * 0.10f, baseTop - peakH * 0.78f), u * 0.034f, Color(0xFFA855F7), Color(0xFFF3E2FF), coinStroke, alpha)
            drawFacetedGem(Offset(cx - chestW * 0.33f, baseTop - peakH * 0.28f), u * 0.028f, Color(0xFF28C97E), Color(0xFFD2FFE9), coinStroke, alpha)
            drawFacetedGem(Offset(cx + chestW * 0.32f, baseTop - peakH * 0.30f), u * 0.028f, Color(0xFFF03C72), Color(0xFFFFD6E4), coinStroke, alpha)
            drawFacetedGem(Offset(cx - chestW * 0.14f, baseTop - peakH * 0.30f), u * 0.030f, Color(0xFFFFB72B), Color(0xFFFFF8C8), coinStroke, alpha)
            drawFacetedGem(Offset(cx + chestW * 0.13f, baseTop - peakH * 0.32f), u * 0.030f, Color(0xFF33B8FF), Color(0xFFE0F7FF), coinStroke, alpha)
            drawFacetedGem(Offset(cx, baseTop - peakH * 0.96f), u * 0.042f, Color(0xFFF03C72), Color(0xFFFFFFFF), coinStroke, alpha)

            // Golden royal bone relic nestled prominently on the front treasure slope!
            drawTreasureBoneToken(
                center = Offset(cx - chestW * 0.01f, baseTop - peakH * 0.42f),
                width = u * 0.090f,
                rotationDeg = -7f,
                isSilver = false,
                strokeW = coinStroke,
                alpha = alpha
            )
        }
    }
}

private fun DrawScope.drawTreasureCoin(
    center: Offset,
    rx: Float,
    ry: Float,
    isSilver: Boolean,
    strokeW: Float,
    alpha: Float
) {
    val edgeCol = if (isSilver) Color(0xFF7B95AA) else Color(0xFFB5720A)
    val topLight = if (isSilver) Color(0xFFFFFFFF) else Color(0xFFFFF6A8)
    val topMid = if (isSilver) Color(0xFFD7E6F2) else Color(0xFFFFCB32)
    val topDark = if (isSilver) Color(0xFF9AB4C8) else Color(0xFFD88F12)
    val thickness = ry * 0.48f

    // Coin lower cylindrical thickness
    drawOval(
        color = edgeCol.copy(alpha = alpha),
        topLeft = Offset(center.x - rx, center.y - ry + thickness),
        size = Size(rx * 2f, ry * 2f)
    )
    drawOval(
        color = ChestInkOutline.copy(alpha = 0.85f * alpha),
        topLeft = Offset(center.x - rx, center.y - ry + thickness),
        size = Size(rx * 2f, ry * 2f),
        style = Stroke(width = strokeW)
    )
    // Coin gleaming top face
    drawOval(
        brush = Brush.linearGradient(
            colors = listOf(topLight, topMid, topDark),
            start = Offset(center.x - rx, center.y - ry),
            end = Offset(center.x + rx, center.y + ry)
        ),
        topLeft = Offset(center.x - rx, center.y - ry),
        size = Size(rx * 2f, ry * 2f),
        alpha = alpha
    )
    // Inner stamped rim shine
    drawOval(
        color = topLight.copy(alpha = 0.65f * alpha),
        topLeft = Offset(center.x - rx * 0.62f, center.y - ry * 0.56f),
        size = Size(rx * 1.24f, ry * 1.12f),
        style = Stroke(width = strokeW * 0.65f)
    )
    drawOval(
        color = ChestInkOutline.copy(alpha = 0.88f * alpha),
        topLeft = Offset(center.x - rx, center.y - ry),
        size = Size(rx * 2f, ry * 2f),
        style = Stroke(width = strokeW)
    )
}

private fun DrawScope.drawTreasureBoneToken(
    center: Offset,
    width: Float,
    rotationDeg: Float,
    isSilver: Boolean,
    strokeW: Float,
    alpha: Float
) {
    val light = if (isSilver) Color(0xFFFFFFFF) else Color(0xFFFFF7B2)
    val dark = if (isSilver) Color(0xFF9CB4C7) else Color(0xFFD99014)
    val barHalfW = width * 0.34f
    val barHalfH = width * 0.14f
    val knobR = width * 0.17f
    val outline = ChestInkOutline.copy(alpha = 0.88f * alpha)
    withTransform({
        rotate(degrees = rotationDeg, pivot = center)
    }) {
        val k1 = Offset(center.x - barHalfW, center.y - knobR * 0.58f)
        val k2 = Offset(center.x - barHalfW, center.y + knobR * 0.58f)
        val k3 = Offset(center.x + barHalfW, center.y - knobR * 0.58f)
        val k4 = Offset(center.x + barHalfW, center.y + knobR * 0.58f)
        val oR = knobR + strokeW * 0.85f
        drawCircle(outline, oR, k1)
        drawCircle(outline, oR, k2)
        drawCircle(outline, oR, k3)
        drawCircle(outline, oR, k4)
        drawRoundRect(
            color = outline,
            topLeft = Offset(center.x - barHalfW - strokeW * 0.3f, center.y - barHalfH - strokeW * 0.85f),
            size = Size((barHalfW + strokeW * 0.3f) * 2f, (barHalfH + strokeW * 0.85f) * 2f),
            cornerRadius = CornerRadius(barHalfH, barHalfH)
        )
        val fill = Brush.verticalGradient(listOf(light, dark), center.y - knobR * 1.5f, center.y + knobR * 1.5f)
        drawCircle(fill, knobR, k1, alpha = alpha)
        drawCircle(fill, knobR, k2, alpha = alpha)
        drawCircle(fill, knobR, k3, alpha = alpha)
        drawCircle(fill, knobR, k4, alpha = alpha)
        drawRoundRect(
            brush = fill,
            topLeft = Offset(center.x - barHalfW, center.y - barHalfH),
            size = Size(barHalfW * 2f, barHalfH * 2f),
            cornerRadius = CornerRadius(barHalfH, barHalfH),
            alpha = alpha
        )
    }
}

private fun DrawScope.drawTreasureForegroundSparkles(
    tier: MonthlyChestTier,
    spec: MysteryLightSpec,
    treasureCenter: Offset,
    mouthY: Float,
    chestW: Float,
    u: Float,
    revealProgress: Float,
    glowPhase: Float,
    pulse: Float,
    contentAlpha: Float,
    scratch: ChestDrawScratch
) {
    val fxAlpha = (revealProgress * contentAlpha).coerceIn(0f, 1f)

    // 1) Soft warm rim sheen over the chest opening
    val spillR = chestW * 0.48f * pulse
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                spec.coreColor.copy(alpha = (0.34f * fxAlpha).coerceIn(0f, 1f)),
                spec.midColor.copy(alpha = (0.16f * fxAlpha).coerceIn(0f, 1f)),
                Color.Transparent
            ),
            center = Offset(treasureCenter.x, mouthY),
            radius = spillR.coerceAtLeast(1f)
        ),
        topLeft = Offset(treasureCenter.x - spillR, mouthY - u * 0.06f),
        size = Size(spillR * 2f, u * 0.12f)
    )

    // 2) Gentle floating shimmer motes drifting softly off the piled coins
    val moteTotal = when (tier) {
        MonthlyChestTier.BRONZE -> 3
        MonthlyChestTier.SILVER -> 6
        MonthlyChestTier.GOLD -> 10
    }.coerceAtMost(MoteXOffsets.size)
    val driftHeight = u * when (tier) {
        MonthlyChestTier.BRONZE -> 0.16f
        MonthlyChestTier.SILVER -> 0.24f
        MonthlyChestTier.GOLD -> 0.34f
    }
    for (i in 0 until moteTotal) {
        val p = (glowPhase + MotePhaseOffsets[i]) % 1f
        val mx = treasureCenter.x + MoteXOffsets[i] * chestW * 0.82f
        val my = mouthY - u * 0.03f - p * driftHeight
        val mAlpha = (sin(p * PI.toFloat()) * 0.78f * fxAlpha).coerceIn(0f, 1f)
        val mRadius = u * (0.009f + (i % 3) * 0.004f) * (1f - p * 0.35f)
        if (mAlpha > 0.02f) {
            drawCircle(
                color = (if (i % 2 == 0) spec.sparklePrimary else spec.sparkleSecondary).copy(alpha = mAlpha),
                radius = mRadius,
                center = Offset(mx, my)
            )
        }
    }

    // 3) Crisp twinkling 4-point star sparkles resting right across the piled coins & jewels!
    val sparkleTotal = when (tier) {
        MonthlyChestTier.BRONZE -> 4
        MonthlyChestTier.SILVER -> 8
        MonthlyChestTier.GOLD -> 13
    }.coerceAtMost(SparkleAnglesDeg.size)
    val spreadX = chestW * when (tier) {
        MonthlyChestTier.BRONZE -> 0.34f
        MonthlyChestTier.SILVER -> 0.42f
        MonthlyChestTier.GOLD -> 0.47f
    }
    val spreadY = u * when (tier) {
        MonthlyChestTier.BRONZE -> 0.075f
        MonthlyChestTier.SILVER -> 0.145f
        MonthlyChestTier.GOLD -> 0.225f
    }
    for (i in 0 until sparkleTotal) {
        val twinkle = 0.32f + 0.68f * abs(sin((glowPhase * 2f * PI + i * 1.07).toFloat()))
        val angleRad = SparkleAnglesDeg[i] * (PI / 180.0)
        val sx = treasureCenter.x + (cos(angleRad) * spreadX * (0.55f + 0.45f * ((i * 29) % 10) / 10f)).toFloat()
        val sy = mouthY - abs(sin(angleRad)).toFloat() * spreadY - u * 0.012f
        val sr = u * SparkleSizeMultipliers[i] * (0.58f + 0.48f * twinkle)
        val col = if (i % 2 == 0) spec.sparklePrimary else spec.sparkleSecondary
        drawFourPointSparkleFast(
            path = scratch.sparklePath,
            center = Offset(sx, sy),
            radius = sr,
            color = col,
            alpha = (twinkle * fxAlpha).coerceIn(0f, 1f)
        )
    }
}

private fun DrawScope.drawFourPointSparkleFast(
    path: Path,
    center: Offset,
    radius: Float,
    color: Color,
    alpha: Float
) {
    path.rewind()
    path.moveTo(center.x, center.y - radius)
    path.quadraticTo(center.x, center.y, center.x + radius, center.y)
    path.quadraticTo(center.x, center.y, center.x, center.y + radius)
    path.quadraticTo(center.x, center.y, center.x - radius, center.y)
    path.quadraticTo(center.x, center.y, center.x, center.y - radius)
    path.close()
    drawPath(path, color = color.copy(alpha = alpha))
}

private fun DrawScope.drawBonePadlock(
    center: Offset,
    width: Float,
    height: Float,
    shackleLift: Float,
    palette: ChestPalette,
    tier: MonthlyChestTier,
    strokeW: Float,
    alpha: Float,
    scratch: ChestDrawScratch,
    shackleSwungOpen: Boolean = false
) {
    val isSilver = tier == MonthlyChestTier.SILVER
    val isRoyalBrass = tier == MonthlyChestTier.GOLD
    val shackleW = width * 0.44f
    val shackleH = height * 0.95f
    val shackleTop = center.y - height * 0.45f - shackleH * 0.72f - shackleLift

    // Padlock shackle arch (swings visibly open off the right post when unlocked on the ground)
    val rightLegEndY = if (shackleSwungOpen) {
        center.y - height * 0.56f - shackleLift * 0.35f
    } else {
        center.y - height * 0.20f - shackleLift * 0.6f
    }
    val shacklePath = scratch.shacklePath.apply {
        rewind()
        moveTo(center.x - shackleW * 0.5f, center.y - height * 0.20f)
        lineTo(center.x - shackleW * 0.5f, shackleTop + shackleW * 0.5f)
        arcTo(
            rect = Rect(center.x - shackleW * 0.5f, shackleTop, center.x + shackleW * 0.5f, shackleTop + shackleW),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 180f,
            forceMoveTo = false
        )
        lineTo(center.x + shackleW * 0.5f, rightLegEndY)
    }
    val shackleOuterW = minOf(strokeW * 2.15f, shackleW * 0.38f)
    val shackleInnerW = (shackleOuterW - strokeW * 0.90f).coerceAtLeast(shackleOuterW * 0.36f)
    if (shackleSwungOpen) {
        val hingePivot = Offset(center.x - shackleW * 0.5f, center.y - height * 0.28f)
        withTransform({
            rotate(degrees = -24f, pivot = hingePivot)
        }) {
            drawPath(shacklePath, color = ChestInkOutline.copy(alpha = alpha), style = Stroke(width = shackleOuterW, cap = StrokeCap.Round))
            drawPath(shacklePath, color = palette.trimLight.copy(alpha = alpha), style = Stroke(width = shackleInnerW, cap = StrokeCap.Round))
        }
    } else {
        drawPath(shacklePath, color = ChestInkOutline.copy(alpha = alpha), style = Stroke(width = shackleOuterW, cap = StrokeCap.Round))
        drawPath(shacklePath, color = palette.trimLight.copy(alpha = alpha), style = Stroke(width = shackleInnerW, cap = StrokeCap.Round))
    }

    val outlineCol = ChestInkOutline.copy(alpha = alpha)

    // Tier-distinct lock backing escutcheon (Silver: shield plate, Brass: ornate crested medallion)
    if (isSilver) {
        val shieldW = width * 0.54f
        val shieldTop = center.y - height * 0.52f
        val shieldBottom = center.y + height * 0.66f
        val shieldPlate = scratch.secondaryPath.apply {
            rewind()
            moveTo(center.x - shieldW * 0.5f, shieldTop)
            lineTo(center.x + shieldW * 0.5f, shieldTop)
            lineTo(center.x + shieldW * 0.5f, center.y + height * 0.20f)
            lineTo(center.x, shieldBottom)
            lineTo(center.x - shieldW * 0.5f, center.y + height * 0.20f)
            close()
        }
        drawPath(
            shieldPlate,
            brush = Brush.verticalGradient(listOf(palette.trimLight, palette.trimDark), shieldTop, shieldBottom),
            alpha = alpha
        )
        drawPath(shieldPlate, color = outlineCol, style = Stroke(width = strokeW * 0.85f, join = StrokeJoin.Round))
    } else if (isRoyalBrass) {
        val crestR = height * 0.68f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.trimLight, palette.trimMid, palette.trimDark),
                center = center,
                radius = crestR
            ),
            radius = crestR,
            center = center,
            alpha = alpha
        )
        drawCircle(color = outlineCol, radius = crestR, center = center, style = Stroke(width = strokeW * 0.85f))
    }

    // Cute Dog-Bone Lock Body
    val knobR = height * 0.44f
    val barHalfW = width * 0.34f
    val barHalfH = height * 0.32f
    val k1 = Offset(center.x - barHalfW, center.y - knobR * 0.48f)
    val k2 = Offset(center.x - barHalfW, center.y + knobR * 0.48f)
    val k3 = Offset(center.x + barHalfW, center.y - knobR * 0.48f)
    val k4 = Offset(center.x + barHalfW, center.y + knobR * 0.48f)

    val outlineR = knobR + strokeW * 0.9f
    drawCircle(color = outlineCol, radius = outlineR, center = k1)
    drawCircle(color = outlineCol, radius = outlineR, center = k2)
    drawCircle(color = outlineCol, radius = outlineR, center = k3)
    drawCircle(color = outlineCol, radius = outlineR, center = k4)
    drawRoundRect(
        color = outlineCol,
        topLeft = Offset(center.x - barHalfW - strokeW * 0.4f, center.y - barHalfH - strokeW * 0.9f),
        size = Size((barHalfW + strokeW * 0.4f) * 2f, (barHalfH + strokeW * 0.9f) * 2f),
        cornerRadius = CornerRadius(barHalfH, barHalfH)
    )

    val fillBrush = Brush.verticalGradient(
        colors = listOf(palette.lockLight, palette.lockDark),
        startY = center.y - height * 0.6f,
        endY = center.y + height * 0.6f
    )
    drawCircle(brush = fillBrush, radius = knobR, center = k1, alpha = alpha)
    drawCircle(brush = fillBrush, radius = knobR, center = k2, alpha = alpha)
    drawCircle(brush = fillBrush, radius = knobR, center = k3, alpha = alpha)
    drawCircle(brush = fillBrush, radius = knobR, center = k4, alpha = alpha)
    drawRoundRect(
        brush = fillBrush,
        topLeft = Offset(center.x - barHalfW, center.y - barHalfH),
        size = Size(barHalfW * 2f, barHalfH * 2f),
        cornerRadius = CornerRadius(barHalfH * 0.8f, barHalfH * 0.8f),
        alpha = alpha
    )

    // Jewel halo ring around keyhole for Silver (sapphire trim) and Brass (ruby halo)
    if (isRoyalBrass) {
        drawCircle(
            color = palette.gemColor.copy(alpha = alpha),
            radius = height * 0.29f,
            center = center
        )
        drawCircle(
            color = outlineCol,
            radius = height * 0.29f,
            center = center,
            style = Stroke(width = strokeW * 0.55f)
        )
    } else if (isSilver) {
        drawCircle(
            color = palette.gemColor.copy(alpha = 0.72f * alpha),
            radius = height * 0.24f,
            center = center,
            style = Stroke(width = strokeW * 0.62f)
        )
    }

    // Center Keyhole (crisp metallic recess + clear dark slot aligned 0.0px to geo.keyholeCenter!)
    val khR = height * (if (isRoyalBrass) 0.132f else 0.150f)
    val khCircleCenter = Offset(center.x, center.y - khR * 0.36f)
    drawCircle(
        color = palette.trimLight.copy(alpha = 0.65f * alpha),
        radius = khR * 1.24f,
        center = khCircleCenter
    )
    drawCircle(color = outlineCol, radius = khR, center = khCircleCenter)
    val khSlot = scratch.primaryPath.apply {
        rewind()
        moveTo(center.x - khR * 0.56f, center.y - khR * 0.05f)
        lineTo(center.x + khR * 0.56f, center.y - khR * 0.05f)
        lineTo(center.x + khR * 0.88f, center.y + khR * 1.48f)
        lineTo(center.x - khR * 0.88f, center.y + khR * 1.48f)
        close()
    }
    drawPath(khSlot, color = outlineCol)
}

/**
 * 나무(무쇠) / 은 / 황동 상자에 어울리는 각기 다른 색과 모양의 열쇠를 그립니다.
 * - BRONZE(나무 상자): 단단한 무쇠·원목 톤 + 뼈다귀 고리 손잡이 + 사각 2날
 * - SILVER(은 상자): 차가운 브러시드 은/사파이어 톤 + 4각 별 다이아 보석 손잡이 + 3단 계단형 날
 * - GOLD(황동 상자): 화려한 앤티크 황동/루비 톤 + 날개 왕관 손잡이 + 3갈래 왕실 문양 날
 */
internal fun DrawScope.drawRewardKey(
    tier: MonthlyChestTier,
    center: Offset,
    length: Float,
    rotationDeg: Float = 0f,
    alpha: Float = 1f
) {
    val strokeW = (length * 0.042f).coerceIn(1.2.dp.toPx(), 3.4.dp.toPx())
    val toothCornerR = CornerRadius(length * 0.018f, length * 0.018f)
    val leftX = center.x - length * 0.46f
    val rightX = center.x + length * 0.46f
    val bowCenterX = leftX + length * 0.21f
    val shaftStartX = bowCenterX + length * 0.14f
    val shaftThickness = length * 0.115f

    val (lightCol, midCol, darkCol, gemCol, gemHi) = when (tier) {
        MonthlyChestTier.BRONZE -> KeyColors(
            Color(0xFFB3BCC4), Color(0xFF6B747E), Color(0xFF393F46),
            Color(0xFFD9985A), Color(0xFFFFE5C2)
        )
        MonthlyChestTier.SILVER -> KeyColors(
            Color(0xFFFFFFFF), Color(0xFFC4D6E4), Color(0xFF6B8599),
            Color(0xFF34D7F5), Color(0xFFD9FCFF)
        )
        MonthlyChestTier.GOLD -> KeyColors(
            Color(0xFFFFF4A3), Color(0xFFE3AE2C), Color(0xFF945F08),
            Color(0xFFF04174), Color(0xFFFFD0DF)
        )
    }

    val metalBrush = Brush.verticalGradient(
        colors = listOf(lightCol, midCol, darkCol),
        startY = center.y - length * 0.26f,
        endY = center.y + length * 0.26f
    )

    withTransform({
        rotate(degrees = rotationDeg, pivot = center)
    }) {
        // 1. Key Shaft (몸통)
        drawRoundRect(
            brush = metalBrush,
            topLeft = Offset(shaftStartX, center.y - shaftThickness * 0.5f),
            size = Size(rightX - shaftStartX, shaftThickness),
            cornerRadius = CornerRadius(shaftThickness * 0.5f, shaftThickness * 0.5f),
            alpha = alpha
        )
        drawRoundRect(
            color = ChestInkOutline.copy(alpha = alpha),
            topLeft = Offset(shaftStartX, center.y - shaftThickness * 0.5f),
            size = Size(rightX - shaftStartX, shaftThickness),
            cornerRadius = CornerRadius(shaftThickness * 0.5f, shaftThickness * 0.5f),
            style = Stroke(width = strokeW)
        )

        // 2. Tier-Specific Key Teeth (열쇠 날 모양)
        val teethStartX = rightX - length * 0.27f
        val teethBaseY = center.y + shaftThickness * 0.35f
        when (tier) {
            MonthlyChestTier.BRONZE -> {
                // Classic sturdy 2-block teeth
                val t1 = Rect(teethStartX, teethBaseY, teethStartX + length * 0.085f, teethBaseY + length * 0.145f)
                val t2 = Rect(teethStartX + length * 0.125f, teethBaseY, teethStartX + length * 0.215f, teethBaseY + length * 0.185f)
                listOf(t1, t2).forEach { r ->
                    drawRoundRect(brush = metalBrush, topLeft = r.topLeft, size = r.size, cornerRadius = toothCornerR, alpha = alpha)
                    drawRoundRect(color = ChestInkOutline.copy(alpha = alpha), topLeft = r.topLeft, size = r.size, cornerRadius = toothCornerR, style = Stroke(strokeW))
                }
            }
            MonthlyChestTier.SILVER -> {
                // Sleek collar ring + 3 stepped silver teeth
                val collarX = shaftStartX + length * 0.08f
                drawRoundRect(
                    brush = metalBrush,
                    topLeft = Offset(collarX, center.y - shaftThickness * 0.85f),
                    size = Size(length * 0.055f, shaftThickness * 1.70f),
                    cornerRadius = toothCornerR,
                    alpha = alpha
                )
                drawRoundRect(
                    color = ChestInkOutline.copy(alpha = alpha),
                    topLeft = Offset(collarX, center.y - shaftThickness * 0.85f),
                    size = Size(length * 0.055f, shaftThickness * 1.70f),
                    cornerRadius = toothCornerR,
                    style = Stroke(strokeW * 0.9f)
                )
                val toothPath = Path().apply {
                    moveTo(teethStartX - length * 0.02f, teethBaseY)
                    lineTo(teethStartX - length * 0.02f, teethBaseY + length * 0.18f)
                    lineTo(teethStartX + length * 0.05f, teethBaseY + length * 0.18f)
                    lineTo(teethStartX + length * 0.05f, teethBaseY + length * 0.10f)
                    lineTo(teethStartX + length * 0.11f, teethBaseY + length * 0.10f)
                    lineTo(teethStartX + length * 0.11f, teethBaseY + length * 0.20f)
                    lineTo(teethStartX + length * 0.18f, teethBaseY + length * 0.20f)
                    lineTo(teethStartX + length * 0.18f, teethBaseY + length * 0.13f)
                    lineTo(teethStartX + length * 0.24f, teethBaseY + length * 0.13f)
                    lineTo(teethStartX + length * 0.24f, teethBaseY)
                    close()
                }
                drawPath(toothPath, brush = metalBrush, alpha = alpha)
                drawPath(toothPath, color = ChestInkOutline.copy(alpha = alpha), style = Stroke(strokeW, join = StrokeJoin.Round))
            }
            MonthlyChestTier.GOLD -> {
                // Double ornate scepter collars + royal 3-prong fleur teeth
                for (i in 0..1) {
                    val cxCol = shaftStartX + length * (0.06f + i * 0.075f)
                    drawRoundRect(
                        brush = metalBrush,
                        topLeft = Offset(cxCol, center.y - shaftThickness * 0.95f),
                        size = Size(length * 0.045f, shaftThickness * 1.90f),
                        cornerRadius = toothCornerR,
                        alpha = alpha
                    )
                    drawRoundRect(
                        color = ChestInkOutline.copy(alpha = alpha),
                        topLeft = Offset(cxCol, center.y - shaftThickness * 0.95f),
                        size = Size(length * 0.045f, shaftThickness * 1.90f),
                        cornerRadius = toothCornerR,
                        style = Stroke(strokeW * 0.85f)
                    )
                }
                val royalTeeth = Path().apply {
                    moveTo(teethStartX - length * 0.02f, teethBaseY)
                    lineTo(teethStartX - length * 0.02f, teethBaseY + length * 0.17f)
                    lineTo(teethStartX + length * 0.04f, teethBaseY + length * 0.21f)
                    lineTo(teethStartX + length * 0.08f, teethBaseY + length * 0.11f)
                    lineTo(teethStartX + length * 0.12f, teethBaseY + length * 0.23f)
                    lineTo(teethStartX + length * 0.16f, teethBaseY + length * 0.11f)
                    lineTo(teethStartX + length * 0.20f, teethBaseY + length * 0.20f)
                    lineTo(teethStartX + length * 0.25f, teethBaseY + length * 0.15f)
                    lineTo(teethStartX + length * 0.25f, teethBaseY)
                    close()
                }
                drawPath(royalTeeth, brush = metalBrush, alpha = alpha)
                drawPath(royalTeeth, color = ChestInkOutline.copy(alpha = alpha), style = Stroke(strokeW, join = StrokeJoin.Round))
            }
        }

        // 3. Tier-Specific Key Bow (열쇠 손잡이 모양 — 각 등급별 완전 차별화!)
        val bowCenter = Offset(bowCenterX, center.y)
        when (tier) {
            MonthlyChestTier.BRONZE -> {
                // Cute vertical Dog-Bone Ring Bow!
                val knobR = length * 0.10f
                val dx = length * 0.08f
                val dy = length * 0.145f
                val knobs = listOf(
                    Offset(bowCenter.x - dx, bowCenter.y - dy),
                    Offset(bowCenter.x + dx, bowCenter.y - dy),
                    Offset(bowCenter.x - dx, bowCenter.y + dy),
                    Offset(bowCenter.x + dx, bowCenter.y + dy)
                )
                knobs.forEach { k -> drawCircle(color = ChestInkOutline.copy(alpha = alpha), radius = knobR + strokeW * 0.9f, center = k) }
                drawCircle(color = ChestInkOutline.copy(alpha = alpha), radius = length * 0.18f + strokeW * 0.9f, center = bowCenter)
                knobs.forEach { k -> drawCircle(brush = metalBrush, radius = knobR, center = k, alpha = alpha) }
                drawCircle(brush = metalBrush, radius = length * 0.18f, center = bowCenter, alpha = alpha)
                // Inner cutout hole
                drawCircle(color = Color(0xFF4B2B17).copy(alpha = 0.28f * alpha), radius = length * 0.085f, center = bowCenter)
                drawCircle(color = ChestInkOutline.copy(alpha = alpha), radius = length * 0.085f, center = bowCenter, style = Stroke(strokeW * 0.85f))
            }
            MonthlyChestTier.SILVER -> {
                // 4-Pointed Diamond Star Bow with Cyan Center Gem!
                val outerR = length * 0.26f
                val innerR = length * 0.135f
                val starPath = Path().apply {
                    for (i in 0 until 8) {
                        val r = if (i % 2 == 0) outerR else innerR
                        val angle = (i * 45.0) * PI / 180.0
                        val px = bowCenter.x + (cos(angle) * r).toFloat()
                        val py = bowCenter.y + (sin(angle) * r).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                drawPath(starPath, brush = metalBrush, alpha = alpha)
                drawPath(starPath, color = ChestInkOutline.copy(alpha = alpha), style = Stroke(strokeW, join = StrokeJoin.Round))
                drawFacetedGem(
                    center = bowCenter,
                    radius = length * 0.095f,
                    color = gemCol,
                    highlight = gemHi,
                    strokeW = strokeW * 0.78f,
                    alpha = alpha
                )
            }
            MonthlyChestTier.GOLD -> {
                // Royal Crown-Winged Bow with Ruby Centerpiece!
                val r = length * 0.20f
                // Winged ornate heart/crest loop
                val crestPath = Path().apply {
                    moveTo(bowCenter.x - r * 1.15f, bowCenter.y - r * 0.95f)
                    lineTo(bowCenter.x - r * 0.45f, bowCenter.y - r * 0.45f)
                    lineTo(bowCenter.x, bowCenter.y - r * 1.30f)
                    lineTo(bowCenter.x + r * 0.45f, bowCenter.y - r * 0.45f)
                    lineTo(bowCenter.x + r * 1.15f, bowCenter.y - r * 0.95f)
                    lineTo(bowCenter.x + r * 0.95f, bowCenter.y + r * 0.65f)
                    quadraticTo(bowCenter.x, bowCenter.y + r * 1.25f, bowCenter.x - r * 0.95f, bowCenter.y + r * 0.65f)
                    close()
                }
                drawPath(crestPath, brush = metalBrush, alpha = alpha)
                drawPath(crestPath, color = ChestInkOutline.copy(alpha = alpha), style = Stroke(strokeW, join = StrokeJoin.Round))
                // Crown tip pearls
                listOf(
                    Offset(bowCenter.x - r * 1.15f, bowCenter.y - r * 0.95f),
                    Offset(bowCenter.x, bowCenter.y - r * 1.30f),
                    Offset(bowCenter.x + r * 1.15f, bowCenter.y - r * 0.95f)
                ).forEach { tip ->
                    drawCircle(color = lightCol.copy(alpha = alpha), radius = length * 0.042f, center = tip)
                    drawCircle(color = ChestInkOutline.copy(alpha = alpha), radius = length * 0.042f, center = tip, style = Stroke(strokeW * 0.7f))
                }
                // Ruby center gem
                drawFacetedGem(
                    center = Offset(bowCenter.x, bowCenter.y + r * 0.12f),
                    radius = length * 0.095f,
                    color = gemCol,
                    highlight = gemHi,
                    strokeW = strokeW * 0.78f,
                    alpha = alpha
                )
            }
        }
    }
}

private data class KeyColors(
    val light: Color,
    val mid: Color,
    val dark: Color,
    val gem: Color,
    val gemHighlight: Color
)

private fun DrawScope.drawMiniCrown(
    center: Offset,
    crownW: Float,
    crownH: Float,
    strokeW: Float,
    alpha: Float
) {
    val left = center.x - crownW * 0.5f
    val right = center.x + crownW * 0.5f
    val bottom = center.y + crownH * 0.35f
    val top = center.y - crownH * 0.65f
    val path = Path().apply {
        moveTo(left + crownW * 0.08f, bottom)
        lineTo(left, top + crownH * 0.28f)
        lineTo(left + crownW * 0.28f, top + crownH * 0.56f)
        lineTo(center.x, top)
        lineTo(right - crownW * 0.28f, top + crownH * 0.56f)
        lineTo(right, top + crownH * 0.28f)
        lineTo(right - crownW * 0.08f, bottom)
        close()
    }
    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFFFFF28C), Color(0xFFF6BE2E), Color(0xFFC88008)),
            startY = top,
            endY = bottom
        ),
        alpha = alpha
    )
    drawPath(path, color = ChestInkOutline.copy(alpha = alpha), style = Stroke(width = strokeW, join = StrokeJoin.Round))
    // Pink centerpiece jewel on the crown
    drawFacetedGem(
        center = Offset(center.x, bottom - crownH * 0.26f),
        radius = crownH * 0.20f,
        color = Color(0xFFF0518D),
        highlight = Color(0xFFFFC7DD),
        strokeW = strokeW * 0.6f,
        alpha = alpha
    )
}

private fun DrawScope.drawFacetedGem(
    center: Offset,
    radius: Float,
    color: Color,
    highlight: Color,
    strokeW: Float,
    alpha: Float
) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + radius * 0.86f, center.y)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - radius * 0.86f, center.y)
        close()
    }
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            colors = listOf(highlight, color),
            start = Offset(center.x - radius * 0.5f, center.y - radius),
            end = Offset(center.x + radius * 0.5f, center.y + radius)
        ),
        alpha = alpha
    )
    drawPath(path, color = ChestInkOutline.copy(alpha = alpha), style = Stroke(width = strokeW, join = StrokeJoin.Round))
}

private fun DrawScope.drawTinyPawPrint(center: Offset, radius: Float, color: Color) {
    drawOval(
        color = color,
        topLeft = Offset(center.x - radius * 0.55f, center.y - radius * 0.25f),
        size = Size(radius * 1.1f, radius * 0.85f)
    )
    listOf(
        Offset(-0.62f, -0.58f),
        Offset(-0.20f, -0.82f),
        Offset(0.22f, -0.82f),
        Offset(0.62f, -0.58f)
    ).forEach { (dx, dy) ->
        drawCircle(
            color = color,
            radius = radius * 0.24f,
            center = Offset(center.x + dx * radius, center.y + dy * radius)
        )
    }
}

internal fun DrawScope.drawFourPointSparkle(
    center: Offset,
    radius: Float,
    color: Color,
    alpha: Float = 1f
) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color = color.copy(alpha = alpha))
}
