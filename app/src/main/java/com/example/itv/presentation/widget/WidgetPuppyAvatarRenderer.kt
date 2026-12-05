package com.example.itv.presentation.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.view.WindowManager
import androidx.core.graphics.createBitmap
import com.example.itv.domain.widget.WidgetBoundaryZone
import com.example.itv.presentation.coaching.HudPuppyFaceRenderer
import com.example.itv.presentation.components.PuppyMood
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Android 17(API 37) RemoteViews 비트맵 메모리 한도(`6 * W * H`)를 엄격히 준수하면서
 * ITV 실제 5단계 강아지 얼굴([HudPuppyFaceRenderer])을 2×2 위젯용 소형 원형 아바타(기본 160×160, ~100KB)로
 * 사전 렌더링 및 캐싱합니다.
 */
internal object WidgetPuppyAvatarRenderer {

    private const val TARGET_AVATAR_PX = 160
    private const val MIN_AVATAR_PX = 96

    private val cache = ConcurrentHashMap<String, Bitmap>()

    /**
     * 시스템 `RemoteViews` 비트맵 총 메모리 한도 추정치(`6 * width * height` bytes).
     */
    fun calculateWidgetMemoryCapBytes(context: Context): Long {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = runCatching {
                context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.bounds
            }.getOrNull()
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                return 6L * bounds.width().toLong() * bounds.height().toLong()
            }
        }
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels.coerceAtLeast(320).toLong()
        val h = dm.heightPixels.coerceAtLeast(480).toLong()
        return 6L * w * h
    }

    /**
     * 5단계 강아지 표정 + 74점 경계선 3단계 경고 링이 적용된 원형 아바타 비트맵을 반환합니다.
     * 한 번 생성되면 메모리에 캐시되어 추가 할당이나 디코딩이 발생하지 않습니다.
     */
    fun getAvatarBitmap(
        context: Context,
        mood: PuppyMood,
        zone: WidgetBoundaryZone,
        isDark: Boolean
    ): Bitmap {
        val ringColor = resolveRingColorInt(zone = zone, isDark = isDark)
        val key = "${mood.name}:${zone.name}:$isDark"
        cache[key]?.let { cached ->
            if (!cached.isRecycled) return cached
        }

        val appCtx = context.applicationContext
        val capBytes = calculateWidgetMemoryCapBytes(appCtx)
        // 단일 위젯 이미지에 배정할 안전한 상한(전체 한도의 1/8 이하로 보수적 제한)
        val safePerImageBytes = (capBytes / 8L).coerceAtLeast(MIN_AVATAR_PX.toLong() * MIN_AVATAR_PX * 4L)
        val maxSideFromCap = sqrt((safePerImageBytes / 4L).toDouble()).toInt().coerceAtLeast(MIN_AVATAR_PX)
        val sidePx = min(TARGET_AVATAR_PX, maxSideFromCap)

        val built = renderCircularAvatar(
            context = appCtx,
            mood = mood,
            ringColorInt = ringColor,
            isDark = isDark,
            sizePx = sidePx
        )
        cache[key] = built
        return built
    }

    private fun resolveRingColorInt(zone: WidgetBoundaryZone, isDark: Boolean): Int = when (zone) {
        WidgetBoundaryZone.FRESH_DAY -> if (isDark) 0xFF4ADE80.toInt() else 0xFF22A06B.toInt()
        WidgetBoundaryZone.RELAXED -> if (isDark) 0xFF4ADE80.toInt() else 0xFF16A34A.toInt()
        WidgetBoundaryZone.CAUTION -> if (isDark) 0xFFFBBF24.toInt() else 0xFFD97706.toInt()
        WidgetBoundaryZone.DANGER -> if (isDark) 0xFFF87171.toInt() else 0xFFDC2626.toInt()
    }

    private fun renderCircularAvatar(
        context: Context,
        mood: PuppyMood,
        ringColorInt: Int,
        isDark: Boolean,
        sizePx: Int
    ): Bitmap {
        val out = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val s = sizePx.toFloat()
        val cx = s / 2f
        val cy = s / 2f
        val outerRingW = (s * 0.055f).coerceAtLeast(5f)
        val innerGap = (s * 0.025f).coerceAtLeast(2.5f)
        val clipR = (s / 2f) - outerRingW - innerGap

        // 1. 부드러운 후광 원 (다크모드에서도 강아지 실루엣이 또렷하게 분리되도록)
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isDark) 0xFF1F2A22.toInt() else 0xFFFFFFFF.toInt()
        }
        canvas.drawCircle(cx, cy, (s / 2f) - outerRingW * 0.45f, haloPaint)

        // 2. 원형 클리핑 후 실제 ITV 5단계 강아지 얼굴 그리기
        val faceBitmap = HudPuppyFaceRenderer.getFaceBitmap(context, mood)
        canvas.save()
        val clipPath = Path().apply { addCircle(cx, cy, clipR, Path.Direction.CW) }
        canvas.clipPath(clipPath)
        val dst = RectF(cx - clipR, cy - clipR, cx + clipR, cy + clipR)
        val src = Rect(0, 0, faceBitmap.width, faceBitmap.height)
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(faceBitmap, src, dst, bmpPaint)
        canvas.restore()

        // 3. 74점 경계선 3단계 상태 테두리 링
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = outerRingW
            color = ringColorInt
        }
        canvas.drawCircle(cx, cy, (s / 2f) - outerRingW / 2f, ringPaint)

        return out
    }
}
