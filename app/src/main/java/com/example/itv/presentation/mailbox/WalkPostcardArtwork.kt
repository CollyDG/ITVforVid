package com.example.itv.presentation.mailbox

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.itv.R
import com.example.itv.domain.coaching.WalkCourseTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 엽서 배경 사진과 강아지 스프라이트를 화면 크기(썸네일/목록/상세)에 맞춰 다운샘플링하고
 * 상한(3.5MB)이 고정된 LruCache로 재사용해 앱 메모리 점유를 최소화합니다.
 * - 배경 JPG(알파 없음): RGB_565(픽셀당 2바이트) + inSampleSize 적용
 * - 강아지 PNG(투명 배경): ARGB_8888 + inSampleSize 적용
 */
private object WalkPostcardBitmapCache {
    private const val MAX_CACHE_KB = 3_584 // 최대 3.5MB 상한 고정

    private data class CachedEntry(
        val imageBitmap: ImageBitmap,
        val sizeKb: Int,
    )

    private val cache = object : LruCache<String, CachedEntry>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: CachedEntry): Int = value.sizeKb
    }

    enum class SizeTier(val maxPhotoDimPx: Int, val maxPuppyDimPx: Int) {
        THUMB(maxPhotoDimPx = 280, maxPuppyDimPx = 110),
        CARD(maxPhotoDimPx = 520, maxPuppyDimPx = 200),
        DETAIL(maxPhotoDimPx = 960, maxPuppyDimPx = 220),
    }

    fun getCached(@DrawableRes resId: Int, tier: SizeTier, isOpaquePhoto: Boolean): ImageBitmap? {
        val key = cacheKey(resId, tier, isOpaquePhoto)
        return cache.get(key)?.imageBitmap
    }

    fun decodeAndCache(
        context: Context,
        @DrawableRes resId: Int,
        tier: SizeTier,
        isOpaquePhoto: Boolean,
    ): ImageBitmap? {
        val key = cacheKey(resId, tier, isOpaquePhoto)
        cache.get(key)?.let { return it.imageBitmap }

        val resources = context.applicationContext.resources
        val targetMaxDim = if (isOpaquePhoto) tier.maxPhotoDimPx else tier.maxPuppyDimPx

        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inScaled = false
        }
        BitmapFactory.decodeResource(resources, resId, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sampleSize = calculateInSampleSize(
            srcWidth = bounds.outWidth,
            srcHeight = bounds.outHeight,
            targetMaxDim = targetMaxDim,
        )

        val decodeOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = false
            inScaled = false
            inSampleSize = sampleSize
            inPreferredConfig = if (isOpaquePhoto) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        }

        val bitmap = runCatching {
            BitmapFactory.decodeResource(resources, resId, decodeOpts)
        }.getOrNull() ?: return null

        val sizeKb = (bitmap.allocationByteCount / 1024).coerceAtLeast(1)
        val imageBitmap = bitmap.asImageBitmap()
        cache.put(key, CachedEntry(imageBitmap = imageBitmap, sizeKb = sizeKb))
        return imageBitmap
    }

    private fun cacheKey(@DrawableRes resId: Int, tier: SizeTier, isOpaquePhoto: Boolean): String =
        "${resId}_${tier.name}_${if (isOpaquePhoto) "rgb565" else "argb"}"

    private fun calculateInSampleSize(srcWidth: Int, srcHeight: Int, targetMaxDim: Int): Int {
        var sample = 1
        var maxDim = maxOf(srcWidth, srcHeight)
        while (maxDim / 2 >= targetMaxDim) {
            maxDim /= 2
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }
}

@Composable
private fun rememberDownsampledPostcardBitmap(
    @DrawableRes resId: Int,
    tier: WalkPostcardBitmapCache.SizeTier,
    isOpaquePhoto: Boolean,
): ImageBitmap? {
    val context = LocalContext.current
    val cached = remember(resId, tier, isOpaquePhoto) {
        WalkPostcardBitmapCache.getCached(resId, tier, isOpaquePhoto)
    }
    val bitmap by produceState(initialValue = cached, key1 = resId, key2 = tier, key3 = isOpaquePhoto) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                WalkPostcardBitmapCache.decodeAndCache(context, resId, tier, isOpaquePhoto)
            }
        }
    }
    return bitmap
}

internal fun walkCourseAccentColor(theme: WalkCourseTheme, isDark: Boolean): Color = when (theme) {
    WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK -> if (isDark) Color(0xFFF472B6) else Color(0xFFDB2777)
    WalkCourseTheme.HAN_RIVER_SUNSET -> if (isDark) Color(0xFFFB923C) else Color(0xFFD95B26)
    WalkCourseTheme.FOREST_PINE_TRAIL -> if (isDark) Color(0xFF4ADE80) else Color(0xFF1F7A4C)
    WalkCourseTheme.STARRY_SEASIDE_PIER -> if (isDark) Color(0xFF60A5FA) else Color(0xFF1D4ED8)
    WalkCourseTheme.SNOWY_VILLAGE_PATH -> if (isDark) Color(0xFF93C5FD) else Color(0xFF3B6EA5)
}

@DrawableRes
internal fun walkCoursePhotoRes(theme: WalkCourseTheme): Int = when (theme) {
    WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK -> R.drawable.walk_course_cherry_park
    WalkCourseTheme.HAN_RIVER_SUNSET -> R.drawable.walk_course_han_river_sunset
    WalkCourseTheme.FOREST_PINE_TRAIL -> R.drawable.walk_course_forest_pine_trail
    WalkCourseTheme.STARRY_SEASIDE_PIER -> R.drawable.walk_course_starry_seaside_pier
    WalkCourseTheme.SNOWY_VILLAGE_PATH -> R.drawable.walk_course_snowy_village_path
}

/**
 * 코스 분위기에 어울리는 우리 강아지 캐릭터 포즈 리소스.
 */
@DrawableRes
internal fun walkCoursePuppyPoseRes(theme: WalkCourseTheme): Int = when (theme) {
    WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK -> R.drawable.itv_motion_wave
    WalkCourseTheme.HAN_RIVER_SUNSET -> R.drawable.itv_motion_turn
    WalkCourseTheme.FOREST_PINE_TRAIL -> R.drawable.itv_motion_run_a
    WalkCourseTheme.STARRY_SEASIDE_PIER -> R.drawable.itv_motion_front
    WalkCourseTheme.SNOWY_VILLAGE_PATH -> R.drawable.itv_motion_front_run_a
}

/**
 * 실제 풍경 사진(CC0)과 우리 강아지 캐릭터를 자연스럽게 합성한 사진 엽서 전면.
 * 0fps 정적 렌더링 + 크기별 다운샘플링/RGB_565 LruCache로 메모리 부담 없이 선명한 사진 질감을 유지합니다.
 */
@Composable
internal fun WalkCourseIllustration(
    theme: WalkCourseTheme,
    modifier: Modifier = Modifier,
    showPostageStamp: Boolean = true,
    postmarkLabel: String? = null,
    cornerRadiusDp: Int = 16,
) {
    val shape = RoundedCornerShape(cornerRadiusDp.dp)
    BoxWithConstraints(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF1C2320))
    ) {
        val compactThumbnail = maxHeight < 78.dp
        val sizeTier = when {
            maxHeight < 90.dp -> WalkPostcardBitmapCache.SizeTier.THUMB
            maxHeight < 145.dp -> WalkPostcardBitmapCache.SizeTier.CARD
            else -> WalkPostcardBitmapCache.SizeTier.DETAIL
        }
        val puppySize = when {
            maxHeight < 68.dp -> (maxHeight * 0.66f).coerceIn(28.dp, 42.dp)
            maxHeight < 130.dp -> (maxHeight * 0.60f).coerceIn(52.dp, 70.dp)
            else -> (maxHeight * 0.50f).coerceIn(82.dp, 108.dp)
        }
        val puppyEndPadding = if (compactThumbnail) 4.dp else 14.dp
        val puppyBottomPadding = if (compactThumbnail) 2.dp else 6.dp

        val photoBitmap = rememberDownsampledPostcardBitmap(
            resId = walkCoursePhotoRes(theme),
            tier = sizeTier,
            isOpaquePhoto = true,
        )
        val puppyBitmap = rememberDownsampledPostcardBitmap(
            resId = walkCoursePuppyPoseRes(theme),
            tier = sizeTier,
            isOpaquePhoto = false,
        )

        // 1. 실제 풍경 사진 배경 (RGB_565 다운샘플링 + 백그라운드 디코딩)
        if (photoBitmap != null) {
            Image(
                bitmap = photoBitmap,
                contentDescription = theme.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                walkCourseAccentColor(theme, isDark = true).copy(alpha = 0.35f),
                                Color(0xFF1C2320),
                            )
                        )
                    )
            )
        }

        // 2. 사진 엽서 특유의 은은한 필름 색감 & 하단 가독성 그라데이션
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to themeTopAtmosphereTint(theme),
                            0.48f to Color.Transparent,
                            0.78f to Color(0xFF111613).copy(alpha = 0.20f),
                            1.0f to Color(0xFF0E1310).copy(alpha = 0.48f),
                        )
                    )
                )
        )

        // 3. 실제 우리 강아지 캐릭터 + 지면 접촉 그림자
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = puppyEndPadding, bottom = puppyBottomPadding),
            contentAlignment = Alignment.BottomCenter,
        ) {
            // 발 아래 부드러운 자연 그림자
            Canvas(
                modifier = Modifier
                    .width(puppySize * 0.74f)
                    .height(puppySize * 0.22f)
                    .offset(y = (-puppySize * 0.02f))
            ) {
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF0A0D0B).copy(alpha = 0.52f),
                            Color(0xFF0A0D0B).copy(alpha = 0.20f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = size.width * 0.52f,
                    )
                )
            }

            if (puppyBitmap != null) {
                Image(
                    bitmap = puppyBitmap,
                    contentDescription = "산책 중인 우리 강아지",
                    contentScale = ContentScale.Fit,
                    colorFilter = puppyAmbientColorFilter(theme),
                    modifier = Modifier.size(puppySize),
                )
            }
        }

        // 4. 사진 엽서 안쪽 미세한 필름 테두리 하이라이트
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(Color.Transparent)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    color = Color.White.copy(alpha = 0.16f),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }

        // 5. 좌측 하단 위치 태그 뱃지
        if (postmarkLabel != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFF121714).copy(alpha = 0.72f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.38f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(text = theme.emoji, fontSize = 11.sp)
                    Text(
                        text = postmarkLabel,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        }

        // 6. 우측 상단 빈티지 강아지 발자국 우표 & 소인
        if (showPostageStamp) {
            PostcardPawStamp(
                accent = walkCourseAccentColor(theme, isDark = false),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
            )
        }
    }
}

private fun themeTopAtmosphereTint(theme: WalkCourseTheme): Color = when (theme) {
    WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK -> Color(0xFFFFD6E8).copy(alpha = 0.12f)
    WalkCourseTheme.HAN_RIVER_SUNSET -> Color(0xFFFF9B54).copy(alpha = 0.14f)
    WalkCourseTheme.FOREST_PINE_TRAIL -> Color(0xFF1F4E35).copy(alpha = 0.10f)
    WalkCourseTheme.STARRY_SEASIDE_PIER -> Color(0xFF0C1A36).copy(alpha = 0.14f)
    WalkCourseTheme.SNOWY_VILLAGE_PATH -> Color(0xFFDCEBFF).copy(alpha = 0.10f)
}

/**
 * 배경 시간대(노을·밤바다·눈길)에 맞춰 캐릭터 밝기·색온도를 은은하게 조화시킵니다.
 */
private fun puppyAmbientColorFilter(theme: WalkCourseTheme): ColorFilter? = when (theme) {
    WalkCourseTheme.HAN_RIVER_SUNSET -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                1.04f, 0f, 0f, 0f, 6f,
                0f, 0.99f, 0f, 0f, 1f,
                0f, 0f, 0.92f, 0f, -4f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    )
    WalkCourseTheme.STARRY_SEASIDE_PIER -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.86f, 0f, 0f, 0f, -4f,
                0f, 0.90f, 0f, 0f, 0f,
                0f, 0f, 1.03f, 0f, 8f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    )
    WalkCourseTheme.SNOWY_VILLAGE_PATH -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.98f, 0f, 0f, 0f, 2f,
                0f, 1.00f, 0f, 0f, 3f,
                0f, 0f, 1.04f, 0f, 6f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    )
    WalkCourseTheme.NEIGHBORHOOD_CHERRY_PARK,
    WalkCourseTheme.FOREST_PINE_TRAIL -> null
}

@Composable
private fun PostcardPawStamp(
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // 우편 소인 물결
        Canvas(modifier = Modifier.size(46.dp)) {
            val ink = Color.White.copy(alpha = 0.72f)
            val stroke = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(
                color = ink,
                radius = size.minDimension * 0.42f,
                center = Offset(size.width * 0.16f, size.height * 0.65f),
                style = Stroke(
                    width = 1.1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f), 0f),
                ),
            )
            for (i in 0..2) {
                val y = size.height * (0.48f + i * 0.13f)
                drawLine(ink, Offset(0f, y), Offset(size.width * 0.35f, y), stroke.width)
            }
        }
        Surface(
            modifier = Modifier.size(34.dp),
            shape = RoundedCornerShape(6.dp),
            color = Color(0xFFFFFBF2).copy(alpha = 0.96f),
            border = BorderStroke(1.3.dp, accent.copy(alpha = 0.88f)),
            shadowElevation = 3.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("🐾", fontSize = 13.sp, lineHeight = 14.sp)
                Text(
                    text = "WALK",
                    fontSize = 6.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent,
                    lineHeight = 7.sp,
                )
            }
        }
    }
}
