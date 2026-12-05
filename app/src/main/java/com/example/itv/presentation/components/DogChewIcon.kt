package com.example.itv.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.sqrt

private val ChewInkOutline = Color(0xFF2B201B)
private val ChewCreamHighlight = Color(0xFFFFF8E6)
private val ChewBiscuitMid = Color(0xFFF3D49C)
private val ChewCaramelBase = Color(0xFFD89F5C)
private val ChewCaramelShadow = Color(0xFFC2823E)
private val ChewCreaseInk = Color(0xFF8B5728)

/**
 * ITV 강아지 그림체(따뜻한 에스프레소 외곽선 + 크림/카라멜 셀 셰이딩)에 맞춘
 * 매듭 강아지 껌(개껌) 일러스트 아이콘.
 */
@Composable
internal fun DogChewIcon(
    modifier: Modifier = Modifier,
    rotationDeg: Float = -26f,
    alpha: Float = 1f
) {
    Canvas(modifier = modifier) {
        drawDogChew(
            center = Offset(size.width * 0.5f, size.height * 0.5f),
            sizePx = size.minDimension * 0.94f,
            rotationDeg = rotationDeg,
            alpha = alpha
        )
    }
}

/**
 * 매듭 강아지 껌(개껌) 벡터 드로잉 헬퍼.
 * 작은 캘린더 배지(13dp)부터 스트릭 구출 연출(64dp+)까지 선명하게 보이도록
 * 양쪽 도톰한 매듭, 가운데 말린 껌 줄기, 구움 음영, 광택 하이라이트를 함께 그립니다.
 */
internal fun DrawScope.drawDogChew(
    center: Offset,
    sizePx: Float,
    rotationDeg: Float = -26f,
    alpha: Float = 1f
) {
    if (sizePx <= 1f || alpha <= 0.01f) return

    val u = sizePx
    val outlineW = (u * 0.072f).coerceIn(1.1f, 3.8f)
    val shaftHalfW = u * 0.255f
    val shaftHalfH = u * 0.145f
    val knobR = u * 0.168f
    val knobOffsetX = shaftHalfW + knobR * 0.36f
    val knobOffsetY = knobR * 0.66f

    val outlineColor = ChewInkOutline.copy(alpha = alpha)
    val creaseColor = ChewCreaseInk.copy(alpha = alpha * 0.82f)

    withTransform({
        rotate(degrees = rotationDeg, pivot = center)
    }) {
        val kTopLeft = Offset(center.x - knobOffsetX, center.y - knobOffsetY)
        val kBotLeft = Offset(center.x - knobOffsetX, center.y + knobOffsetY)
        val kTopRight = Offset(center.x + knobOffsetX, center.y - knobOffsetY)
        val kBotRight = Offset(center.x + knobOffsetX, center.y + knobOffsetY)

        // 1) Espresso ink outer silhouette (matches ITV puppy mascot's warm dark linework)
        val outerKnobR = knobR + outlineW
        drawCircle(color = outlineColor, radius = outerKnobR, center = kTopLeft)
        drawCircle(color = outlineColor, radius = outerKnobR, center = kBotLeft)
        drawCircle(color = outlineColor, radius = outerKnobR, center = kTopRight)
        drawCircle(color = outlineColor, radius = outerKnobR, center = kBotRight)
        drawRoundRect(
            color = outlineColor,
            topLeft = Offset(center.x - shaftHalfW - outlineW * 0.6f, center.y - shaftHalfH - outlineW),
            size = Size((shaftHalfW + outlineW * 0.6f) * 2f, (shaftHalfH + outlineW) * 2f),
            cornerRadius = CornerRadius(shaftHalfH + outlineW, shaftHalfH + outlineW)
        )

        // 2) Warm creamy milk-biscuit rawhide gradient fill
        val bodyBrush = Brush.verticalGradient(
            colors = listOf(
                ChewCreamHighlight,
                ChewBiscuitMid,
                ChewCaramelBase
            ),
            startY = center.y - knobOffsetY - knobR,
            endY = center.y + knobOffsetY + knobR
        )
        drawCircle(brush = bodyBrush, radius = knobR, center = kTopLeft, alpha = alpha)
        drawCircle(brush = bodyBrush, radius = knobR, center = kBotLeft, alpha = alpha)
        drawCircle(brush = bodyBrush, radius = knobR, center = kTopRight, alpha = alpha)
        drawCircle(brush = bodyBrush, radius = knobR, center = kBotRight, alpha = alpha)
        drawRoundRect(
            brush = bodyBrush,
            topLeft = Offset(center.x - shaftHalfW, center.y - shaftHalfH),
            size = Size(shaftHalfW * 2f, shaftHalfH * 2f),
            cornerRadius = CornerRadius(shaftHalfH * 0.85f, shaftHalfH * 0.85f),
            alpha = alpha
        )

        // 3) Soft caramel cel-shadow along bottom edge of shaft & lower knot lobes
        val shadowAlpha = alpha * 0.42f
        drawRoundRect(
            color = ChewCaramelShadow.copy(alpha = shadowAlpha),
            topLeft = Offset(center.x - shaftHalfW * 0.92f, center.y + shaftHalfH * 0.22f),
            size = Size(shaftHalfW * 1.84f, shaftHalfH * 0.68f),
            cornerRadius = CornerRadius(shaftHalfH * 0.5f, shaftHalfH * 0.5f)
        )
        drawCircle(
            color = ChewCaramelShadow.copy(alpha = shadowAlpha * 0.72f),
            radius = knobR * 0.62f,
            center = Offset(kBotLeft.x, kBotLeft.y + knobR * 0.22f)
        )
        drawCircle(
            color = ChewCaramelShadow.copy(alpha = shadowAlpha * 0.72f),
            radius = knobR * 0.62f,
            center = Offset(kBotRight.x, kBotRight.y + knobR * 0.22f)
        )

        // 4) Knotted rawhide wrap folds on left & right necks + rolled chew twist seams
        val detailStrokeW = (u * 0.042f).coerceIn(0.85f, 2.3f)
        if (u >= 12f) {
            // Left knot neck wrap curve
            val leftWrap = Path().apply {
                moveTo(center.x - shaftHalfW * 0.80f, center.y - shaftHalfH * 0.82f)
                quadraticTo(
                    center.x - shaftHalfW * 0.62f,
                    center.y,
                    center.x - shaftHalfW * 0.80f,
                    center.y + shaftHalfH * 0.82f
                )
            }
            drawPath(
                path = leftWrap,
                color = creaseColor,
                style = Stroke(width = detailStrokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Right knot neck wrap curve
            val rightWrap = Path().apply {
                moveTo(center.x + shaftHalfW * 0.80f, center.y - shaftHalfH * 0.82f)
                quadraticTo(
                    center.x + shaftHalfW * 0.62f,
                    center.y,
                    center.x + shaftHalfW * 0.80f,
                    center.y + shaftHalfH * 0.82f
                )
            }
            drawPath(
                path = rightWrap,
                color = creaseColor,
                style = Stroke(width = detailStrokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Rolled rawhide diagonal seam lines on center bar (signals "dog chew" vs plain bone)
            if (u >= 20f) {
                val seamStrokeW = (detailStrokeW * 0.85f).coerceAtLeast(0.8f)
                drawLine(
                    color = creaseColor.copy(alpha = alpha * 0.56f),
                    start = Offset(center.x - shaftHalfW * 0.24f, center.y - shaftHalfH * 0.62f),
                    end = Offset(center.x - shaftHalfW * 0.02f, center.y + shaftHalfH * 0.58f),
                    strokeWidth = seamStrokeW,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = creaseColor.copy(alpha = alpha * 0.56f),
                    start = Offset(center.x + shaftHalfW * 0.08f, center.y - shaftHalfH * 0.62f),
                    end = Offset(center.x + shaftHalfW * 0.30f, center.y + shaftHalfH * 0.58f),
                    strokeWidth = seamStrokeW,
                    cap = StrokeCap.Round
                )
            }

            // Tiny inner dimples inside top knots for plush storybook volume
            drawArc(
                color = creaseColor.copy(alpha = alpha * 0.48f),
                startAngle = 15f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(kTopLeft.x - knobR * 0.52f, kTopLeft.y - knobR * 0.52f),
                size = Size(knobR * 1.04f, knobR * 1.04f),
                style = Stroke(width = detailStrokeW * 0.78f, cap = StrokeCap.Round)
            )
            drawArc(
                color = creaseColor.copy(alpha = alpha * 0.48f),
                startAngle = 95f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(kTopRight.x - knobR * 0.52f, kTopRight.y - knobR * 0.52f),
                size = Size(knobR * 1.04f, knobR * 1.04f),
                style = Stroke(width = detailStrokeW * 0.78f, cap = StrokeCap.Round)
            )
        }

        // 5) Crisp glossy highlights along upper shaft & upper knots
        val glossAlpha = alpha * 0.76f
        drawRoundRect(
            color = Color.White.copy(alpha = glossAlpha),
            topLeft = Offset(center.x - shaftHalfW * 0.52f, center.y - shaftHalfH * 0.66f),
            size = Size(shaftHalfW * 0.96f, shaftHalfH * 0.34f),
            cornerRadius = CornerRadius(shaftHalfH * 0.2f, shaftHalfH * 0.2f)
        )
        drawCircle(
            color = Color.White.copy(alpha = glossAlpha * 0.92f),
            radius = (knobR * 0.26f).coerceAtLeast(1f),
            center = Offset(kTopLeft.x - knobR * 0.26f, kTopLeft.y - knobR * 0.28f)
        )
        drawCircle(
            color = Color.White.copy(alpha = glossAlpha * 0.80f),
            radius = (knobR * 0.22f).coerceAtLeast(0.9f),
            center = Offset(kTopRight.x - knobR * 0.24f, kTopRight.y - knobR * 0.28f)
        )
    }
}

/**
 * [drawDogChew]와 정확히 1:1로 일치하는 단일 외곽선(단색 고무 도장용) Path를 생성합니다.
 * 물에 빠져드는 물방울처럼 닿는 면부터 단색 스탬프화될 때 경계가 픽셀 단위로 매끄럽게 이어지도록
 * 4개 매듭 원호와 중앙 줄기 접점을 해석적으로 연결해 내부 겹침선 없이 깔끔하게 그립니다.
 */
private fun buildDogChewSilhouettePath(
    center: Offset,
    shaftHalfH: Float,
    knobR: Float,
    knobOffsetX: Float,
    knobOffsetY: Float
): Path {
    fun deg(rad: Double): Float = (rad * 180.0 / PI).toFloat()
    fun cwSweep(startDeg: Float, endDeg: Float): Float = ((endDeg - startDeg) % 360f + 360f) % 360f

    val dyJoin = knobOffsetY - shaftHalfH // negative: top shaft is slightly above top knob center
    val dxJoin = sqrt((knobR * knobR - dyJoin * dyJoin).coerceAtLeast(0f))
    val dxCleft = sqrt((knobR * knobR - knobOffsetY * knobOffsetY).coerceAtLeast(0f))

    val kTR = Offset(center.x + knobOffsetX, center.y - knobOffsetY)
    val kBR = Offset(center.x + knobOffsetX, center.y + knobOffsetY)
    val kBL = Offset(center.x - knobOffsetX, center.y + knobOffsetY)
    val kTL = Offset(center.x - knobOffsetX, center.y - knobOffsetY)

    val trRect = Rect(kTR.x - knobR, kTR.y - knobR, kTR.x + knobR, kTR.y + knobR)
    val brRect = Rect(kBR.x - knobR, kBR.y - knobR, kBR.x + knobR, kBR.y + knobR)
    val blRect = Rect(kBL.x - knobR, kBL.y - knobR, kBL.x + knobR, kBL.y + knobR)
    val tlRect = Rect(kTL.x - knobR, kTL.y - knobR, kTL.x + knobR, kTL.y + knobR)

    val trStart = deg(atan2(dyJoin.toDouble(), (-dxJoin).toDouble()))
    val trEnd = deg(atan2(knobOffsetY.toDouble(), dxCleft.toDouble()))

    val brStart = deg(atan2((-knobOffsetY).toDouble(), dxCleft.toDouble()))
    val brEnd = deg(atan2((-dyJoin).toDouble(), (-dxJoin).toDouble()))

    val blStart = deg(atan2((-dyJoin).toDouble(), dxJoin.toDouble()))
    val blEnd = deg(atan2((-knobOffsetY).toDouble(), (-dxCleft).toDouble()))

    val tlStart = deg(atan2(knobOffsetY.toDouble(), (-dxCleft).toDouble()))
    val tlEnd = deg(atan2(dyJoin.toDouble(), dxJoin.toDouble()))

    val topStartX = center.x - knobOffsetX + dxJoin
    val topEndX = center.x + knobOffsetX - dxJoin
    val topY = center.y - shaftHalfH

    return Path().apply {
        moveTo(topStartX, topY)
        lineTo(topEndX, topY)
        arcTo(trRect, trStart, cwSweep(trStart, trEnd), forceMoveTo = false)
        arcTo(brRect, brStart, cwSweep(brStart, brEnd), forceMoveTo = false)
        arcTo(blRect, blStart, cwSweep(blStart, blEnd), forceMoveTo = false)
        arcTo(tlRect, tlStart, cwSweep(tlStart, tlEnd), forceMoveTo = false)
        close()
    }
}

/**
 * 단색 잉크 고무 도장 스타일의 매듭 강아지 껌 드로잉 헬퍼.
 * [drawDogChew]와 동일한 비율/회전으로 그려져, 개껌이 종이에 닿으며 물방울처럼
 * 스탬프 잉크로 스며드는 전환(clipRect)에서 자연스럽게 이어집니다.
 */
internal fun DrawScope.drawDogChewStamp(
    center: Offset,
    sizePx: Float,
    inkColor: Color,
    rotationDeg: Float = -26f,
    alpha: Float = 1f,
    strokeWidthPx: Float? = null
) {
    if (sizePx <= 1f || alpha <= 0.01f) return

    val u = sizePx
    // Match the bold monochrome rubber-stamp outline weight of DailyHealthStampBadge (no tiny px cap!)
    val outlineW = (strokeWidthPx ?: (u * 0.112f)).coerceAtLeast(2.0f)
    val shaftHalfW = u * 0.255f
    val shaftHalfH = u * 0.145f
    val knobR = u * 0.168f
    val knobOffsetX = shaftHalfW + knobR * 0.36f
    val knobOffsetY = knobR * 0.66f

    val strokeColor = inkColor.copy(alpha = alpha)
    val detailColor = inkColor.copy(alpha = alpha * 0.88f)
    val washColor = inkColor.copy(alpha = alpha * 0.11f)

    withTransform({
        rotate(degrees = rotationDeg, pivot = center)
    }) {
        val silhouette = buildDogChewSilhouettePath(
            center = center,
            shaftHalfH = shaftHalfH,
            knobR = knobR,
            knobOffsetX = knobOffsetX,
            knobOffsetY = knobOffsetY
        )

        // Subtle rubber-stamp ink wash inside silhouette + bold monochrome stamp outline
        drawPath(path = silhouette, color = washColor)
        drawPath(
            path = silhouette,
            color = strokeColor,
            style = Stroke(width = outlineW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Matching knotted rawhide folds & rolled chew twist seams in matching rubber-stamp weight
        val detailStrokeW = (outlineW * 0.62f).coerceAtLeast(1.4f)
        if (u >= 12f) {
            val leftWrap = Path().apply {
                moveTo(center.x - shaftHalfW * 0.80f, center.y - shaftHalfH * 0.80f)
                quadraticTo(
                    center.x - shaftHalfW * 0.62f,
                    center.y,
                    center.x - shaftHalfW * 0.80f,
                    center.y + shaftHalfH * 0.80f
                )
            }
            drawPath(
                path = leftWrap,
                color = detailColor,
                style = Stroke(width = detailStrokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            val rightWrap = Path().apply {
                moveTo(center.x + shaftHalfW * 0.80f, center.y - shaftHalfH * 0.80f)
                quadraticTo(
                    center.x + shaftHalfW * 0.62f,
                    center.y,
                    center.x + shaftHalfW * 0.80f,
                    center.y + shaftHalfH * 0.80f
                )
            }
            drawPath(
                path = rightWrap,
                color = detailColor,
                style = Stroke(width = detailStrokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            if (u >= 20f) {
                val seamStrokeW = (detailStrokeW * 0.78f).coerceAtLeast(1.1f)
                drawLine(
                    color = detailColor.copy(alpha = alpha * 0.78f),
                    start = Offset(center.x - shaftHalfW * 0.24f, center.y - shaftHalfH * 0.56f),
                    end = Offset(center.x - shaftHalfW * 0.02f, center.y + shaftHalfH * 0.52f),
                    strokeWidth = seamStrokeW,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = detailColor.copy(alpha = alpha * 0.78f),
                    start = Offset(center.x + shaftHalfW * 0.08f, center.y - shaftHalfH * 0.56f),
                    end = Offset(center.x + shaftHalfW * 0.30f, center.y + shaftHalfH * 0.52f),
                    strokeWidth = seamStrokeW,
                    cap = StrokeCap.Round
                )
            }

            val kTopLeft = Offset(center.x - knobOffsetX, center.y - knobOffsetY)
            val kTopRight = Offset(center.x + knobOffsetX, center.y - knobOffsetY)
            drawArc(
                color = detailColor.copy(alpha = alpha * 0.65f),
                startAngle = 15f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(kTopLeft.x - knobR * 0.44f, kTopLeft.y - knobR * 0.44f),
                size = Size(knobR * 0.88f, knobR * 0.88f),
                style = Stroke(width = detailStrokeW * 0.68f, cap = StrokeCap.Round)
            )
            drawArc(
                color = detailColor.copy(alpha = alpha * 0.65f),
                startAngle = 95f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(kTopRight.x - knobR * 0.44f, kTopRight.y - knobR * 0.44f),
                size = Size(knobR * 0.88f, knobR * 0.88f),
                style = Stroke(width = detailStrokeW * 0.68f, cap = StrokeCap.Round)
            )
        }
    }
}
