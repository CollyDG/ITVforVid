package com.example.itv.presentation.character

import android.content.res.Resources
import android.graphics.*
import android.graphics.drawable.Drawable
import com.example.itv.domain.customization.BubbleDecorPattern
import com.example.itv.domain.customization.CoachingBubbleStyle

/**
 * Speech bubble with rounded corners and tail circles, matching the puppy artwork.
 * Supports equipped [CoachingBubbleStyle] palettes & rich illustrated background motifs while
 * keeping [CoachingBubbleStyle.WARM_CREAM] 100% identical to the classic cream bubble.
 */
class PuppyBubbleDrawable(
    initialStyle: CoachingBubbleStyle = CoachingBubbleStyle.DEFAULT
) : Drawable() {
    enum class TailSide { BOTTOM, TOP, RIGHT }

    private var targetFraction = 0.5f
    private var tailSide = TailSide.BOTTOM
    private var bubbleStyle: CoachingBubbleStyle = initialStyle

    fun setStyle(style: CoachingBubbleStyle) {
        if (bubbleStyle == style) return
        bubbleStyle = style
        applyStyleToPaints()
        invalidateSelf()
    }

    fun getStyle(): CoachingBubbleStyle = bubbleStyle

    fun pointToward(fraction: Float, belowBubble: Boolean) {
        val clamped = fraction.coerceIn(0.12f, 0.88f)
        val nextSide = if (belowBubble) TailSide.BOTTOM else TailSide.TOP
        if (kotlin.math.abs(targetFraction - clamped) < 0.004f && tailSide == nextSide) return
        targetFraction = clamped
        tailSide = nextSide
        invalidateSelf()
    }

    fun pointTowardRight(verticalFraction: Float) {
        val clamped = verticalFraction.coerceIn(0.18f, 0.82f)
        if (kotlin.math.abs(targetFraction - clamped) < 0.004f && tailSide == TailSide.RIGHT) return
        targetFraction = clamped
        tailSide = TailSide.RIGHT
        invalidateSelf()
    }

    private val density = Resources.getSystem().displayMetrics.density

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val tailFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }
    private val decorPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clipPath = Path()

    init {
        applyStyleToPaints()
    }

    private fun applyStyleToPaints() {
        fillPaint.color = bubbleStyle.fillColorArgb
        fillPaint.shader = null
        tailFillPaint.color = bubbleStyle.fillSecondaryColorArgb
        strokePaint.color = bubbleStyle.strokeColorArgb
        strokePaint.strokeWidth = when (bubbleStyle.decorPattern) {
            BubbleDecorPattern.GOLD_LETTER_SEAL -> 2.7f * density
            else -> 2.5f * density
        }
    }

    override fun draw(c: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 0f || h <= 0f) return

        val tailSpace = 14f * density
        val strokeW = strokePaint.strokeWidth
        val halfStroke = strokeW / 2f

        val bodyTop = when (tailSide) {
            TailSide.TOP -> tailSpace + halfStroke + 1f
            TailSide.BOTTOM, TailSide.RIGHT -> halfStroke + 1f
        }
        val bodyBottom = when (tailSide) {
            TailSide.BOTTOM -> h - tailSpace - halfStroke - 1f
            TailSide.TOP, TailSide.RIGHT -> h - halfStroke - 1f
        }
        val bodyLeft = halfStroke + 1f
        val bodyRight = when (tailSide) {
            TailSide.RIGHT -> w - tailSpace - halfStroke - 1f
            TailSide.BOTTOM, TailSide.TOP -> w - halfStroke - 1f
        }

        if (bodyBottom <= bodyTop || bodyRight <= bodyLeft) return

        val rect = RectF(bodyLeft, bodyTop, bodyRight, bodyBottom)
        val cornerRadius = when (bubbleStyle.decorPattern) {
            BubbleDecorPattern.POSTIT_TAPE -> 13f * density
            BubbleDecorPattern.DOUBLE_CLOUD -> 24f * density
            else -> 20f * density
        }

        // 1. 말풍선 본체 채우기
        if (bubbleStyle.fillColorArgb != bubbleStyle.fillSecondaryColorArgb) {
            fillPaint.shader = LinearGradient(
                0f, bodyTop, 0f, bodyBottom,
                bubbleStyle.fillColorArgb,
                bubbleStyle.fillSecondaryColorArgb,
                Shader.TileMode.CLAMP
            )
        } else {
            fillPaint.shader = null
            fillPaint.color = bubbleStyle.fillColorArgb
        }
        c.drawRoundRect(rect, cornerRadius, cornerRadius, fillPaint)

        // 1-b. 스타일별 배경 일러스트 & 장식 (본체 내부로 클리핑)
        if (bubbleStyle.decorPattern != BubbleDecorPattern.NONE) {
            drawDecorPattern(c, rect, cornerRadius)
        }

        // 1-c. 외곽 테두리
        c.drawRoundRect(rect, cornerRadius, cornerRadius, strokePaint)

        // 2. 강아지를 향하는 꼬리 원 (Tail Circles)
        val bigR = 5.5f * density
        val smallR = 3.2f * density

        if (tailSide == TailSide.RIGHT) {
            val minTailY = (bodyTop + cornerRadius + 4f).coerceAtMost((bodyTop + bodyBottom) * 0.5f)
            val maxTailY = (bodyBottom - cornerRadius - 4f).coerceAtLeast(minTailY)
            val tailY = (targetFraction * h).coerceIn(minTailY, maxTailY)
            val bigX = bodyRight + 4.5f * density
            val smallX = w - 3.5f * density
            val smallYOffset = when {
                targetFraction > 0.55f -> 2.5f * density
                targetFraction < 0.45f -> -2.5f * density
                else -> 0f
            }
            val smallY = (tailY + smallYOffset).coerceIn(smallR + halfStroke, h - smallR - halfStroke)

            c.drawCircle(bigX, tailY, bigR, tailFillPaint)
            c.drawCircle(bigX, tailY, bigR, strokePaint)
            c.drawCircle(smallX, smallY, smallR, tailFillPaint)
            c.drawCircle(smallX, smallY, smallR, strokePaint)
        } else {
            val minTailX = (bodyLeft + cornerRadius + 4f).coerceAtMost((bodyLeft + bodyRight) * 0.5f)
            val maxTailX = (bodyRight - cornerRadius - 4f).coerceAtLeast(minTailX)
            val tailX = (targetFraction * w).coerceIn(minTailX, maxTailX)
            val (bigY, smallY) = if (tailSide == TailSide.BOTTOM) {
                Pair(bodyBottom + 4.5f * density, h - 3.5f * density)
            } else {
                Pair(bodyTop - 4.5f * density, 3.5f * density)
            }

            c.drawCircle(tailX, bigY, bigR, tailFillPaint)
            c.drawCircle(tailX, bigY, bigR, strokePaint)

            val smallXOffset = when {
                targetFraction > 0.55f -> 2.5f * density
                targetFraction < 0.45f -> -2.5f * density
                else -> 0f
            }
            val smallX = (tailX + smallXOffset).coerceIn(smallR + halfStroke, w - smallR - halfStroke)
            c.drawCircle(smallX, smallY, smallR, tailFillPaint)
            c.drawCircle(smallX, smallY, smallR, strokePaint)
        }
    }

    private fun drawDecorPattern(c: Canvas, rect: RectF, cornerRadius: Float) {
        c.save()
        clipPath.reset()
        clipPath.addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW)
        c.clipPath(clipPath)

        when (bubbleStyle.decorPattern) {
            BubbleDecorPattern.NONE -> Unit

            BubbleDecorPattern.POSTIT_TAPE -> {
                // 1. 상단 반투명 마스킹 테이프 + 사선 줄무늬
                decorPaint.reset()
                decorPaint.isAntiAlias = true
                decorPaint.style = Paint.Style.FILL
                decorPaint.color = withAlpha(bubbleStyle.accentColorArgb, 130)
                val tapeW = (rect.width() * 0.30f).coerceIn(38f * density, 68f * density)
                val tapeH = 9.5f * density
                val tapeLeft = rect.centerX() - tapeW / 2f
                val tapeRect = RectF(tapeLeft, rect.top, tapeLeft + tapeW, rect.top + tapeH)
                c.drawRoundRect(tapeRect, 3f * density, 3f * density, decorPaint)

                // 2. 메모지 가로 줄무늬
                decorPaint.style = Paint.Style.STROKE
                decorPaint.strokeWidth = 1f * density
                decorPaint.color = withAlpha(bubbleStyle.strokeColorArgb, 42)
                val lineStep = 17f * density
                var y = rect.top + 19f * density
                while (y < rect.bottom - 7f * density) {
                    c.drawLine(rect.left + 12f * density, y, rect.right - 12f * density, y, decorPaint)
                    y += lineStep
                }

                // 3. 우하단 귀퉁이 접힌 포스트잇 삼각형
                val fold = 15f * density
                val foldPath = Path().apply {
                    moveTo(rect.right - fold, rect.bottom)
                    lineTo(rect.right, rect.bottom - fold)
                    lineTo(rect.right - fold, rect.bottom - fold)
                    close()
                }
                decorPaint.style = Paint.Style.FILL
                decorPaint.color = withAlpha(bubbleStyle.accentColorArgb, 135)
                c.drawPath(foldPath, decorPaint)
                decorPaint.style = Paint.Style.STROKE
                decorPaint.strokeWidth = 1.1f * density
                decorPaint.color = withAlpha(bubbleStyle.strokeColorArgb, 110)
                c.drawPath(foldPath, decorPaint)
            }

            BubbleDecorPattern.MANUSCRIPT_GRID -> {
                // 1. 원고지 모눈 격자
                decorPaint.reset()
                decorPaint.isAntiAlias = true
                decorPaint.style = Paint.Style.STROKE
                decorPaint.strokeWidth = 0.85f * density
                decorPaint.color = withAlpha(bubbleStyle.accentColorArgb, 44)
                val step = 14f * density
                var x = rect.left + step
                while (x < rect.right) {
                    c.drawLine(x, rect.top, x, rect.bottom, decorPaint)
                    x += step
                }
                var y = rect.top + step
                while (y < rect.bottom) {
                    c.drawLine(rect.left, y, rect.right, y, decorPaint)
                    y += step
                }

                // 2. 원고지 좌측 이중 가이드선
                decorPaint.strokeWidth = 1.2f * density
                decorPaint.color = withAlpha(bubbleStyle.strokeColorArgb, 85)
                c.drawLine(rect.left + 11f * density, rect.top + 6f * density, rect.left + 11f * density, rect.bottom - 6f * density, decorPaint)
                decorPaint.strokeWidth = 0.8f * density
                c.drawLine(rect.left + 13.5f * density, rect.top + 6f * density, rect.left + 13.5f * density, rect.bottom - 6f * density, decorPaint)

                // 3. 우상단 미니 원고지 번호 프레임
                val tagRect = RectF(rect.right - 22f * density, rect.top + 6f * density, rect.right - 8f * density, rect.top + 14f * density)
                decorPaint.style = Paint.Style.STROKE
                decorPaint.strokeWidth = 1f * density
                c.drawRect(tagRect, decorPaint)
            }

            BubbleDecorPattern.DOUBLE_CLOUD -> {
                // 1. 파스텔 무지개 아치 (좌상단 은은한 하늘 무지개)
                decorPaint.reset()
                decorPaint.isAntiAlias = true
                decorPaint.style = Paint.Style.STROKE
                val rainbowRect = RectF(rect.left - 12f * density, rect.top + 4f * density, rect.left + 44f * density, rect.top + 60f * density)
                decorPaint.strokeWidth = 2.6f * density
                decorPaint.color = withAlpha(0xFFFFB5C5.toInt(), 115)
                c.drawArc(rainbowRect, 200f, 110f, false, decorPaint)
                rainbowRect.inset(3.2f * density, 3.2f * density)
                decorPaint.color = withAlpha(0xFFFFE599.toInt(), 120)
                c.drawArc(rainbowRect, 200f, 110f, false, decorPaint)
                rainbowRect.inset(3.2f * density, 3.2f * density)
                decorPaint.color = withAlpha(0xFFA8E6CF.toInt(), 120)
                c.drawArc(rainbowRect, 200f, 110f, false, decorPaint)

                // 2. 하단 몽글몽글 구름 언덕 실루엣 (좌·중·우 풍성한 흰 구름층)
                decorPaint.style = Paint.Style.FILL
                decorPaint.color = withAlpha(0xFFFFFFFF.toInt(), 215)
                val baseY = rect.bottom + 3f * density
                c.drawCircle(rect.left + 14f * density, baseY - 6f * density, 15f * density, decorPaint)
                c.drawCircle(rect.left + 32f * density, baseY - 4f * density, 12f * density, decorPaint)
                c.drawCircle(rect.centerX(), baseY - 2f * density, 11f * density, decorPaint)
                c.drawCircle(rect.right - 34f * density, baseY - 4f * density, 12.5f * density, decorPaint)
                c.drawCircle(rect.right - 14f * density, baseY - 7f * density, 16f * density, decorPaint)

                // 3. 우상단 떠다니는 미니 구름 + 햇살 반짝임
                decorPaint.color = withAlpha(0xFFFFFFFF.toInt(), 195)
                val cx = rect.right - 22f * density
                val cy = rect.top + 13f * density
                c.drawCircle(cx - 5f * density, cy + 1f * density, 5.2f * density, decorPaint)
                c.drawCircle(cx, cy - 1.5f * density, 6.2f * density, decorPaint)
                c.drawCircle(cx + 5.5f * density, cy + 1f * density, 4.8f * density, decorPaint)

                decorPaint.color = withAlpha(bubbleStyle.accentColorArgb, 130)
                drawFourPointStar(c, rect.right - 38f * density, rect.top + 12f * density, 3.2f * density, decorPaint)
                drawFourPointStar(c, rect.left + 20f * density, rect.bottom - 18f * density, 2.8f * density, decorPaint)
            }

            BubbleDecorPattern.DASHED_POSTCARD -> {
                // 1. 상단 & 하단 빈티지 에어메일 사선 스트라이프 밴드
                decorPaint.reset()
                decorPaint.isAntiAlias = true
                decorPaint.style = Paint.Style.FILL
                val stripeH = 5.5f * density
                val stripeW = 9f * density
                val coral = withAlpha(0xFFE07A68.toInt(), 145)
                val mint = withAlpha(bubbleStyle.accentColorArgb, 155)
                var sx = rect.left - stripeW
                var idx = 0
                while (sx < rect.right + stripeW) {
                    decorPaint.color = if (idx % 2 == 0) mint else coral
                    val topRibbon = Path().apply {
                        moveTo(sx, rect.top)
                        lineTo(sx + stripeW * 0.65f, rect.top)
                        lineTo(sx + stripeW * 0.35f, rect.top + stripeH)
                        lineTo(sx - stripeW * 0.3f, rect.top + stripeH)
                        close()
                    }
                    c.drawPath(topRibbon, decorPaint)
                    val botRibbon = Path().apply {
                        moveTo(sx, rect.bottom - stripeH)
                        lineTo(sx + stripeW * 0.65f, rect.bottom - stripeH)
                        lineTo(sx + stripeW * 0.35f, rect.bottom)
                        lineTo(sx - stripeW * 0.3f, rect.bottom)
                        close()
                    }
                    c.drawPath(botRibbon, decorPaint)
                    sx += stripeW
                    idx++
                }

                // 2. 우상단 미니 우표 프레임 + 물결 소인선
                val stampRect = RectF(rect.right - 22f * density, rect.top + 9f * density, rect.right - 8f * density, rect.top + 25f * density)
                decorPaint.style = Paint.Style.FILL
                decorPaint.color = withAlpha(0xFFFFFFFF.toInt(), 185)
                c.drawRoundRect(stampRect, 2f * density, 2f * density, decorPaint)
                decorPaint.style = Paint.Style.STROKE
                decorPaint.strokeWidth = 1.1f * density
                decorPaint.color = withAlpha(bubbleStyle.strokeColorArgb, 130)
                decorPaint.pathEffect = DashPathEffect(floatArrayOf(2.4f * density, 1.8f * density), 0f)
                c.drawRoundRect(stampRect, 2f * density, 2f * density, decorPaint)
                decorPaint.pathEffect = null

                // 우표 옆 소인 원 + 물결선
                decorPaint.strokeWidth = 0.95f * density
                decorPaint.color = withAlpha(bubbleStyle.strokeColorArgb, 82)
                c.drawCircle(stampRect.left - 7f * density, stampRect.centerY(), 5.5f * density, decorPaint)
                for (waveIdx in -1..1) {
                    val wy = stampRect.centerY() + waveIdx * 2.8f * density
                    c.drawLine(stampRect.left - 24f * density, wy, stampRect.left - 13f * density, wy, decorPaint)
                }

                // 3. 좌하단 은은한 점선 엽서 주소선
                decorPaint.color = withAlpha(bubbleStyle.accentColorArgb, 90)
                c.drawLine(rect.left + 12f * density, rect.bottom - 11f * density, rect.left + 44f * density, rect.bottom - 11f * density, decorPaint)
            }

            BubbleDecorPattern.NIGHT_STARS -> {
                // 1. 은하수 대각선 성운 빛결
                decorPaint.reset()
                decorPaint.isAntiAlias = true
                decorPaint.style = Paint.Style.STROKE
                decorPaint.strokeWidth = 14f * density
                decorPaint.color = withAlpha(0xFF536BB0.toInt(), 62)
                val milkyWay = Path().apply {
                    moveTo(rect.left - 8f * density, rect.bottom - 6f * density)
                    quadTo(rect.centerX(), rect.centerY() - 6f * density, rect.right + 8f * density, rect.top + 8f * density)
                }
                c.drawPath(milkyWay, decorPaint)

                // 2. 좌상단 황금 초승달
                decorPaint.style = Paint.Style.FILL
                val mx = rect.left + 18f * density
                val my = rect.top + 16f * density
                val mr = 6.2f * density
                val moon = Path().apply { addCircle(mx, my, mr, Path.Direction.CW) }
                val cut = Path().apply { addCircle(mx + mr * 0.45f, my - mr * 0.2f, mr * 0.86f, Path.Direction.CW) }
                moon.op(cut, Path.Op.DIFFERENCE)
                decorPaint.color = withAlpha(bubbleStyle.accentColorArgb, 215)
                c.drawPath(moon, decorPaint)

                // 3. 우상단 별자리 점선 + 4각 반짝임 별들
                val s1 = PointF(rect.right - 34f * density, rect.top + 12f * density)
                val s2 = PointF(rect.right - 22f * density, rect.top + 20f * density)
                val s3 = PointF(rect.right - 13f * density, rect.top + 13f * density)
                decorPaint.style = Paint.Style.STROKE
                decorPaint.strokeWidth = 0.85f * density
                decorPaint.color = withAlpha(bubbleStyle.accentColorArgb, 110)
                c.drawLine(s1.x, s1.y, s2.x, s2.y, decorPaint)
                c.drawLine(s2.x, s2.y, s3.x, s3.y, decorPaint)

                decorPaint.style = Paint.Style.FILL
                decorPaint.color = withAlpha(bubbleStyle.accentColorArgb, 220)
                drawFourPointStar(c, s1.x, s1.y, 3.2f * density, decorPaint)
                drawFourPointStar(c, s2.x, s2.y, 4.4f * density, decorPaint)
                drawFourPointStar(c, s3.x, s3.y, 3.0f * density, decorPaint)
                drawFourPointStar(c, rect.left + 26f * density, rect.bottom - 13f * density, 3.4f * density, decorPaint)
                decorPaint.color = withAlpha(bubbleStyle.accentColorArgb, 140)
                c.drawCircle(rect.right - 28f * density, rect.bottom - 12f * density, 2.0f * density, decorPaint)
                c.drawCircle(rect.left + 38f * density, rect.top + 11f * density, 1.5f * density, decorPaint)
            }

            BubbleDecorPattern.GOLD_LETTER_SEAL -> {
                // 1. 실크 양피지 대각선 금빛 쉬머 광택
                decorPaint.reset()
                decorPaint.isAntiAlias = true
                decorPaint.style = Paint.Style.FILL
                val shimmerPath = Path().apply {
                    moveTo(rect.left + rect.width() * 0.14f, rect.top)
                    lineTo(rect.left + rect.width() * 0.34f, rect.top)
                    lineTo(rect.left + rect.width() * 0.16f, rect.bottom)
                    lineTo(rect.left - rect.width() * 0.04f, rect.bottom)
                    close()
                }
                decorPaint.color = withAlpha(0xFFFFFFFF.toInt(), 125)
                c.drawPath(shimmerPath, decorPaint)

                // 2. 안쪽 이중 금박 프레임
                val inset = 5.2f * density
                val inner = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
                decorPaint.style = Paint.Style.STROKE
                decorPaint.strokeWidth = 1.2f * density
                decorPaint.color = withAlpha(bubbleStyle.accentColorArgb, 190)
                c.drawRoundRect(inner, (cornerRadius - inset).coerceAtLeast(8f), (cornerRadius - inset).coerceAtLeast(8f), decorPaint)

                // 3. 네 귀퉁이 클래식 금박 필리그리 코너 장식
                val cInset = 8.5f * density
                val arm = 10f * density
                decorPaint.strokeWidth = 1.5f * density
                decorPaint.color = withAlpha(bubbleStyle.strokeColorArgb, 185)
                // 좌상
                c.drawLine(rect.left + cInset, rect.top + cInset, rect.left + cInset + arm, rect.top + cInset, decorPaint)
                c.drawLine(rect.left + cInset, rect.top + cInset, rect.left + cInset, rect.top + cInset + arm, decorPaint)
                // 우상
                c.drawLine(rect.right - cInset, rect.top + cInset, rect.right - cInset - arm, rect.top + cInset, decorPaint)
                c.drawLine(rect.right - cInset, rect.top + cInset, rect.right - cInset, rect.top + cInset + arm, decorPaint)
                // 좌하
                c.drawLine(rect.left + cInset, rect.bottom - cInset, rect.left + cInset + arm, rect.bottom - cInset, decorPaint)
                c.drawLine(rect.left + cInset, rect.bottom - cInset, rect.left + cInset, rect.bottom - cInset - arm, decorPaint)
                // 우하
                c.drawLine(rect.right - cInset, rect.bottom - cInset, rect.right - cInset - arm, rect.bottom - cInset, decorPaint)
                c.drawLine(rect.right - cInset, rect.bottom - cInset, rect.right - cInset, rect.bottom - cInset - arm, decorPaint)

                // 4. 상단 중앙 금박 크라운/다이아 장식 + 좌우 반짝임 별
                decorPaint.style = Paint.Style.FILL
                decorPaint.color = withAlpha(bubbleStyle.strokeColorArgb, 225)
                drawFourPointStar(c, rect.centerX(), rect.top + inset, 4.6f * density, decorPaint)
                drawFourPointStar(c, rect.centerX() - 14f * density, rect.top + inset + 2f * density, 2.5f * density, decorPaint)
                drawFourPointStar(c, rect.centerX() + 14f * density, rect.top + inset + 2f * density, 2.5f * density, decorPaint)

                // 5. 우하단 미니 왁스 실링 엠블럼
                val sealX = rect.right - 15f * density
                val sealY = rect.bottom - 14f * density
                decorPaint.color = withAlpha(0xFFB83A3A.toInt(), 185)
                c.drawCircle(sealX, sealY, 5.5f * density, decorPaint)
                decorPaint.style = Paint.Style.STROKE
                decorPaint.strokeWidth = 1f * density
                decorPaint.color = withAlpha(0xFFFFE59E.toInt(), 210)
                c.drawCircle(sealX, sealY, 3.6f * density, decorPaint)
            }
        }

        c.restore()
    }

    private fun drawFourPointStar(c: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        val inner = r * 0.34f
        val starPath = Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx + inner, cy - inner)
            lineTo(cx + r, cy)
            lineTo(cx + inner, cy + inner)
            lineTo(cx, cy + r)
            lineTo(cx - inner, cy + inner)
            lineTo(cx - r, cy)
            lineTo(cx - inner, cy - inner)
            close()
        }
        c.drawPath(starPath, paint)
    }

    private fun withAlpha(argb: Int, alpha: Int): Int =
        (argb and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

    override fun getPadding(padding: Rect): Boolean {
        val hPad = (24f * density).toInt()
        val tailPad = (14f * density).toInt()
        val vPad = (16f * density).toInt()
        when (tailSide) {
            TailSide.BOTTOM -> padding.set(hPad, vPad, hPad, vPad + tailPad)
            TailSide.TOP -> padding.set(hPad, vPad + tailPad, hPad, vPad)
            TailSide.RIGHT -> padding.set(hPad, vPad, hPad + tailPad, vPad)
        }
        return true
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        tailFillPaint.alpha = alpha
        strokePaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(filter: ColorFilter?) {
        fillPaint.colorFilter = filter
        tailFillPaint.colorFilter = filter
        strokePaint.colorFilter = filter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
