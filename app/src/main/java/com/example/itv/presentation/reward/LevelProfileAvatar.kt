package com.example.itv.presentation.reward

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.itv.domain.reward.LevelProfileFrame
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.LocalDarkTheme
import com.example.itv.presentation.components.PuppyFaceMascot
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val FrameInkOutline = Color(0xFF2B231E)

internal fun levelFrameAccentColor(frame: LevelProfileFrame, isDark: Boolean): Color = when (frame) {
    LevelProfileFrame.WOOD_CLASSIC -> if (isDark) Color(0xFFD5A06E) else Color(0xFF8B5A2B)
    LevelProfileFrame.SPROUT_WOOD -> if (isDark) Color(0xFF82D68B) else Color(0xFF2F7D3E)
    LevelProfileFrame.WARM_SUNLIGHT -> if (isDark) Color(0xFFFFCA68) else Color(0xFFC26A12)
    LevelProfileFrame.NIGHT_STAR -> if (isDark) Color(0xFF9FB8FF) else Color(0xFF3A4F9E)
    LevelProfileFrame.SILVER_RIBBON -> if (isDark) Color(0xFFB5E3F8) else Color(0xFF2E789E)
    LevelProfileFrame.GOLDEN_LAUREL -> if (isDark) Color(0xFFFFD86A) else Color(0xFFB6780E)
    LevelProfileFrame.ROYAL_CROWN -> if (isDark) Color(0xFFFF8AA8) else Color(0xFFB72B52)
    LevelProfileFrame.AURORA_MASTER -> if (isDark) Color(0xFFA7F3D0) else Color(0xFF6B3EC8)
}

internal fun levelFrameChipBg(frame: LevelProfileFrame, isDark: Boolean): Color = when (frame) {
    LevelProfileFrame.WOOD_CLASSIC -> if (isDark) Color(0xFF2E241C) else Color(0xFFF6ECDD)
    LevelProfileFrame.SPROUT_WOOD -> if (isDark) Color(0xFF1F3323) else Color(0xFFE7F6E8)
    LevelProfileFrame.WARM_SUNLIGHT -> if (isDark) Color(0xFF372916) else Color(0xFFFFF3D8)
    LevelProfileFrame.NIGHT_STAR -> if (isDark) Color(0xFF1D243C) else Color(0xFFE8EDFC)
    LevelProfileFrame.SILVER_RIBBON -> if (isDark) Color(0xFF1C2D38) else Color(0xFFE6F4FA)
    LevelProfileFrame.GOLDEN_LAUREL -> if (isDark) Color(0xFF352B15) else Color(0xFFFFF6D6)
    LevelProfileFrame.ROYAL_CROWN -> if (isDark) Color(0xFF3A1D29) else Color(0xFFFCE8EE)
    LevelProfileFrame.AURORA_MASTER -> if (isDark) Color(0xFF271F3C) else Color(0xFFF0E8FF)
}

/**
 * 레벨별로 해금되는 칭호 배지 (예: "☀️ 단짝 산책 메이트").
 */
@Composable
fun LevelTitleChip(
    emoji: String,
    title: String,
    frame: LevelProfileFrame,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val isDark = LocalDarkTheme.current
    val accent = levelFrameAccentColor(frame, isDark)
    val bg = levelFrameChipBg(frame, isDark)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(if (compact) 1.1.dp else 1.4.dp, accent.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 7.dp else 10.dp,
                vertical = if (compact) 2.5.dp else 4.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 5.dp)
        ) {
            Text(
                text = emoji,
                fontSize = if (compact) 10.sp else 12.sp
            )
            Text(
                text = title,
                fontSize = if (compact) 10.5.sp else 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 임의의 원형 콘텐츠(예: 친구 탭 오늘의 스탬프 얼굴) 위에 레벨별 프로필 테두리(8종)를 씌우는 공용 컨테이너.
 */
@Composable
fun LevelProfileFramedContainer(
    frame: LevelProfileFrame,
    innerBg: Color,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    locked: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = LocalDarkTheme.current
    Box(
        modifier = modifier
            .size(size)
            .alpha(if (locked) 0.56f else 1f),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size * 0.72f)
                .clip(CircleShape)
                .background(innerBg),
            contentAlignment = Alignment.Center
        ) {
            content()
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawLevelProfileFrame(frame = frame)
        }

        if (locked) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size * 0.34f).coerceAtLeast(18.dp))
                    .clip(CircleShape)
                    .background(if (isDark) Color(0xFF1F2722) else Color(0xFFFAF4E8))
                    .padding(1.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isDark) Color(0xFF2D3831) else Color(0xFFECE2D0),
                    border = BorderStroke(1.2.dp, ItvInkBorder),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "🔒",
                            fontSize = (size.value * 0.16f).coerceIn(8f, 13f).sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * 레벨별 프로필 테두리(8종)로 감싼 강아지 프로필 아바타.
 * 동화책 굵은 잉크 선 굵기로 캐릭터·간판과 통일감 있게 렌더링됩니다.
 */
@Composable
fun LevelProfileAvatar(
    frame: LevelProfileFrame,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    locked: Boolean = false
) {
    val isDark = LocalDarkTheme.current
    val innerBg = when (frame) {
        LevelProfileFrame.NIGHT_STAR -> if (isDark) Color(0xFF1D2440) else Color(0xFFEEF2FF)
        LevelProfileFrame.ROYAL_CROWN -> if (isDark) Color(0xFF331B26) else Color(0xFFFFF4F6)
        LevelProfileFrame.AURORA_MASTER -> if (isDark) Color(0xFF1D2838) else Color(0xFFF3EEFF)
        else -> if (isDark) Color(0xFF1B241E) else Color(0xFFFFFBF3)
    }

    LevelProfileFramedContainer(
        frame = frame,
        innerBg = innerBg,
        modifier = modifier,
        size = size,
        locked = locked
    ) {
        PuppyFaceMascot(modifier = Modifier.size(size * 0.62f))
    }
}

private fun DrawScope.drawLevelProfileFrame(frame: LevelProfileFrame) {
    val u = size.minDimension
    val center = Offset(size.width * 0.5f, size.height * 0.5f)
    val ringR = u * 0.39f
    val ringThick = (u * 0.095f).coerceIn(3.2.dp.toPx(), 7.5.dp.toPx())
    val inkW = (u * 0.028f).coerceIn(1.3.dp.toPx(), 2.8.dp.toPx())

    val ringBrush: Brush = when (frame) {
        LevelProfileFrame.WOOD_CLASSIC -> Brush.linearGradient(
            listOf(Color(0xFFD8A068), Color(0xFFB5743E), Color(0xFF7A4820))
        )
        LevelProfileFrame.SPROUT_WOOD -> Brush.linearGradient(
            listOf(Color(0xFFCFA06A), Color(0xFF9F6A38), Color(0xFF6B8E4E))
        )
        LevelProfileFrame.WARM_SUNLIGHT -> Brush.sweepGradient(
            listOf(Color(0xFFFFE07A), Color(0xFFF5A631), Color(0xFFFFD15C), Color(0xFFE07D1E), Color(0xFFFFE07A)),
            center = center
        )
        LevelProfileFrame.NIGHT_STAR -> Brush.linearGradient(
            listOf(Color(0xFF475BA8), Color(0xFF29346B), Color(0xFF1C234B))
        )
        LevelProfileFrame.SILVER_RIBBON -> Brush.linearGradient(
            listOf(Color(0xFFFFFFFF), Color(0xFFC5D8E8), Color(0xFF7B9AB2))
        )
        LevelProfileFrame.GOLDEN_LAUREL -> Brush.linearGradient(
            listOf(Color(0xFFFFF39C), Color(0xFFE6AE2E), Color(0xFF9B640A))
        )
        LevelProfileFrame.ROYAL_CROWN -> Brush.linearGradient(
            listOf(Color(0xFFFFF09C), Color(0xFFD9981E), Color(0xFFB82B54), Color(0xFFFFD86B))
        )
        LevelProfileFrame.AURORA_MASTER -> Brush.sweepGradient(
            listOf(
                Color(0xFF5EEAD4),
                Color(0xFF60A5FA),
                Color(0xFFC084FC),
                Color(0xFFF472B6),
                Color(0xFFFDE047),
                Color(0xFF5EEAD4)
            ),
            center = center
        )
    }

    // Outer perimeter decorations BEHIND ring
    when (frame) {
        LevelProfileFrame.WARM_SUNLIGHT -> {
            // Soft golden sun petals around the perimeter
            val rayCount = 12
            for (i in 0 until rayCount) {
                val deg = i * (360f / rayCount)
                val rad = deg * (PI / 180.0)
                val tipDist = ringR + ringThick * 0.92f
                val baseDist = ringR + ringThick * 0.25f
                val halfSpread = 0.14
                val p = Path().apply {
                    moveTo(
                        center.x + (cos(rad - halfSpread) * baseDist).toFloat(),
                        center.y + (sin(rad - halfSpread) * baseDist).toFloat()
                    )
                    lineTo(
                        center.x + (cos(rad) * tipDist).toFloat(),
                        center.y + (sin(rad) * tipDist).toFloat()
                    )
                    lineTo(
                        center.x + (cos(rad + halfSpread) * baseDist).toFloat(),
                        center.y + (sin(rad + halfSpread) * baseDist).toFloat()
                    )
                    close()
                }
                drawPath(p, color = if (i % 2 == 0) Color(0xFFFFD458) else Color(0xFFF5A032))
                drawPath(p, color = FrameInkOutline, style = Stroke(width = inkW * 0.72f, join = StrokeJoin.Round))
            }
        }
        LevelProfileFrame.AURORA_MASTER -> {
            // Soft pastel aurora glow halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF818CF8).copy(alpha = 0.34f),
                        Color(0xFF34D399).copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = u * 0.50f
                ),
                radius = u * 0.50f,
                center = center
            )
        }
        else -> Unit
    }

    // Main circular frame: dark ink casing + rich fill ring + inner ink border
    drawCircle(
        color = FrameInkOutline,
        radius = ringR,
        center = center,
        style = Stroke(width = ringThick + inkW * 1.9f)
    )
    drawCircle(
        brush = ringBrush,
        radius = ringR,
        center = center,
        style = Stroke(width = ringThick)
    )
    // Specular highlight arc along upper-left rim
    drawArc(
        color = Color.White.copy(alpha = 0.48f),
        startAngle = 205f,
        sweepAngle = 72f,
        useCenter = false,
        topLeft = Offset(center.x - ringR, center.y - ringR),
        size = Size(ringR * 2f, ringR * 2f),
        style = Stroke(width = ringThick * 0.28f, cap = StrokeCap.Round)
    )

    // Foreground tier crest & ornaments
    when (frame) {
        LevelProfileFrame.WOOD_CLASSIC -> {
            // Two subtle brass nails at left/right sides of the wooden ring
            for (side in floatArrayOf(-1f, 1f)) {
                val nailPos = Offset(center.x + side * ringR, center.y)
                drawCircle(color = Color(0xFFE8C187), radius = ringThick * 0.28f, center = nailPos)
                drawCircle(color = FrameInkOutline, radius = ringThick * 0.28f, center = nailPos, style = Stroke(inkW * 0.65f))
            }
        }
        LevelProfileFrame.SPROUT_WOOD -> {
            // Cute green twin-leaf sprout perched on top-right of the wood frame
            val base = Offset(center.x + ringR * 0.58f, center.y - ringR * 0.78f)
            drawLine(
                color = FrameInkOutline,
                start = Offset(base.x - u * 0.02f, base.y + u * 0.05f),
                end = base,
                strokeWidth = inkW * 1.35f,
                cap = StrokeCap.Round
            )
            drawLeaf(
                anchor = base,
                angleDeg = -45f,
                len = u * 0.16f,
                wid = u * 0.09f,
                fill = Color(0xFF66C868),
                inkW = inkW * 0.85f
            )
            drawLeaf(
                anchor = base,
                angleDeg = -130f,
                len = u * 0.13f,
                wid = u * 0.075f,
                fill = Color(0xFF8BE27B),
                inkW = inkW * 0.85f
            )
        }
        LevelProfileFrame.WARM_SUNLIGHT -> {
            // Small cheerful highlight sparkle on top-right
            drawFourPointStar(
                center = Offset(center.x + ringR * 0.72f, center.y - ringR * 0.72f),
                radius = u * 0.095f,
                color = Color(0xFFFFF8C2),
                inkW = inkW * 0.72f
            )
        }
        LevelProfileFrame.NIGHT_STAR -> {
            // Golden crescent moon perched at top-left + twinkling stars
            val moonCenter = Offset(center.x - ringR * 0.66f, center.y - ringR * 0.68f)
            val moonR = u * 0.10f
            drawCircle(color = FrameInkOutline, radius = moonR + inkW * 0.85f, center = moonCenter)
            drawCircle(color = Color(0xFFFFE57F), radius = moonR, center = moonCenter)
            drawCircle(
                color = Color(0xFF2B3873),
                radius = moonR * 0.76f,
                center = Offset(moonCenter.x + moonR * 0.42f, moonCenter.y - moonR * 0.22f)
            )
            drawFourPointStar(
                center = Offset(center.x + ringR * 0.72f, center.y - ringR * 0.62f),
                radius = u * 0.088f,
                color = Color(0xFFFFF3A0),
                inkW = inkW * 0.70f
            )
            drawFourPointStar(
                center = Offset(center.x + ringR * 0.88f, center.y + ringR * 0.28f),
                radius = u * 0.058f,
                color = Color(0xFFC7E0FF),
                inkW = inkW * 0.60f
            )
        }
        LevelProfileFrame.SILVER_RIBBON -> {
            // Cute pastel-sky bow ribbon at top center
            val bowCenter = Offset(center.x, center.y - ringR * 0.96f)
            val wingW = u * 0.15f
            val wingH = u * 0.105f
            for (side in floatArrayOf(-1f, 1f)) {
                val bowPath = Path().apply {
                    moveTo(bowCenter.x, bowCenter.y)
                    cubicTo(
                        bowCenter.x + side * wingW * 0.6f, bowCenter.y - wingH * 1.15f,
                        bowCenter.x + side * wingW * 1.35f, bowCenter.y - wingH * 0.45f,
                        bowCenter.x + side * wingW, bowCenter.y + wingH * 0.55f
                    )
                    quadraticTo(
                        bowCenter.x + side * wingW * 0.45f, bowCenter.y + wingH * 0.75f,
                        bowCenter.x, bowCenter.y
                    )
                    close()
                }
                drawPath(bowPath, color = Color(0xFF7AD2F6))
                drawPath(bowPath, color = FrameInkOutline, style = Stroke(width = inkW * 0.85f, join = StrokeJoin.Round))
            }
            drawCircle(color = Color(0xFFDDF5FF), radius = u * 0.052f, center = bowCenter)
            drawCircle(color = FrameInkOutline, radius = u * 0.052f, center = bowCenter, style = Stroke(width = inkW * 0.85f))
        }
        LevelProfileFrame.GOLDEN_LAUREL -> {
            // Left & right golden laurel leaves climbing the lower-to-mid arc
            val anglesLeft = floatArrayOf(128f, 152f, 176f, 200f)
            val anglesRight = floatArrayOf(52f, 28f, 4f, -20f)
            anglesLeft.forEach { deg ->
                val rad = deg * (PI / 180.0)
                val p = Offset(center.x + (cos(rad) * ringR).toFloat(), center.y + (sin(rad) * ringR).toFloat())
                drawLeaf(p, angleDeg = deg - 55f, len = u * 0.125f, wid = u * 0.068f, fill = Color(0xFFFFDA66), inkW = inkW * 0.78f)
            }
            anglesRight.forEach { deg ->
                val rad = deg * (PI / 180.0)
                val p = Offset(center.x + (cos(rad) * ringR).toFloat(), center.y + (sin(rad) * ringR).toFloat())
                drawLeaf(p, angleDeg = deg + 55f, len = u * 0.125f, wid = u * 0.068f, fill = Color(0xFFFFDA66), inkW = inkW * 0.78f)
            }
            // Top laurel star emblem
            drawFourPointStar(
                center = Offset(center.x, center.y - ringR),
                radius = u * 0.088f,
                color = Color(0xFFFFF29C),
                inkW = inkW * 0.78f
            )
        }
        LevelProfileFrame.ROYAL_CROWN -> {
            // Mini golden ruby crown seated on top of the frame
            val crownW = u * 0.34f
            val crownH = u * 0.18f
            val bottomY = center.y - ringR + ringThick * 0.18f
            val topY = bottomY - crownH
            val left = center.x - crownW * 0.5f
            val right = center.x + crownW * 0.5f
            val crownPath = Path().apply {
                moveTo(left + crownW * 0.10f, bottomY)
                lineTo(left, topY + crownH * 0.28f)
                lineTo(left + crownW * 0.28f, topY + crownH * 0.58f)
                lineTo(center.x, topY)
                lineTo(right - crownW * 0.28f, topY + crownH * 0.58f)
                lineTo(right, topY + crownH * 0.28f)
                lineTo(right - crownW * 0.10f, bottomY)
                close()
            }
            drawPath(
                crownPath,
                brush = Brush.verticalGradient(listOf(Color(0xFFFFF28C), Color(0xFFF3B52A), Color(0xFFC57B0C)), topY, bottomY)
            )
            drawPath(crownPath, color = FrameInkOutline, style = Stroke(width = inkW * 0.92f, join = StrokeJoin.Round))
            // Ruby gem on crown center
            drawCircle(color = Color(0xFFF03C74), radius = u * 0.036f, center = Offset(center.x, bottomY - crownH * 0.30f))
            drawCircle(color = FrameInkOutline, radius = u * 0.036f, center = Offset(center.x, bottomY - crownH * 0.30f), style = Stroke(inkW * 0.6f))
        }
        LevelProfileFrame.AURORA_MASTER -> {
            // Prismatic diamond star crown + twin orbiting aurora sparkles
            drawFourPointStar(
                center = Offset(center.x, center.y - ringR * 1.02f),
                radius = u * 0.115f,
                color = Color(0xFFFFF6A8),
                inkW = inkW * 0.85f
            )
            drawFourPointStar(
                center = Offset(center.x - ringR * 0.78f, center.y - ringR * 0.62f),
                radius = u * 0.072f,
                color = Color(0xFF7CF4DF),
                inkW = inkW * 0.70f
            )
            drawFourPointStar(
                center = Offset(center.x + ringR * 0.78f, center.y - ringR * 0.62f),
                radius = u * 0.072f,
                color = Color(0xFFF49BFF),
                inkW = inkW * 0.70f
            )
            drawFourPointStar(
                center = Offset(center.x, center.y + ringR * 1.02f),
                radius = u * 0.068f,
                color = Color(0xFF93C5FD),
                inkW = inkW * 0.68f
            )
        }
    }
}

private fun DrawScope.drawLeaf(
    anchor: Offset,
    angleDeg: Float,
    len: Float,
    wid: Float,
    fill: Color,
    inkW: Float
) {
    withTransform({
        translate(left = anchor.x, top = anchor.y)
        rotate(degrees = angleDeg, pivot = Offset.Zero)
    }) {
        val leafPath = Path().apply {
            moveTo(0f, 0f)
            quadraticTo(len * 0.45f, -wid, len, 0f)
            quadraticTo(len * 0.45f, wid, 0f, 0f)
            close()
        }
        drawPath(leafPath, color = fill)
        drawPath(leafPath, color = FrameInkOutline, style = Stroke(width = inkW, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawFourPointStar(
    center: Offset,
    radius: Float,
    color: Color,
    inkW: Float
) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color = color)
    drawPath(path, color = FrameInkOutline, style = Stroke(width = inkW, join = StrokeJoin.Round))
}
