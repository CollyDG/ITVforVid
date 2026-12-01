package com.example.itv.infrastructure.sleep

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RawRes
import com.example.itv.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * Bundled real-world sleep ASMR recordings (100% Public Domain via PDsounds.org / Wikimedia Commons):
 * - [RAIN]: File:Rain (1).ogg (PDSounds #682, Artist: ezwa, Public Domain)
 * - [FIREPLACE]: File:Dry grass burning in open fireplace.ogg (PDSounds #303, Artist: ezwa, Public Domain)
 * - [WAVE]: File:Water over rocks as tide recedes.ogg (PDSounds #340, Artist: earthcalling, Public Domain)
 * - [NIGHT_AMBIENCE]: File:Country night noise.ogg (PDSounds #561, Artist: hc, Public Domain)
 */
enum class AsmrType(
    val title: String,
    val description: String,
    @param:RawRes val rawResId: Int,
    val baseGain: Float = 0.85f
) {
    RAIN(
        title = "포근한 밤 빗소리",
        description = "창밖에 잔잔하게 내리는 실제 빗소리",
        rawResId = R.raw.asmr_rain,
        baseGain = 0.80f
    ),
    FIREPLACE(
        title = "따스한 벽난로 불소리",
        description = "타닥타닥 타오르는 아늑한 벽난로 소리",
        rawResId = R.raw.asmr_fireplace,
        baseGain = 0.85f
    ),
    WAVE(
        title = "잔잔한 밤바다 물결",
        description = "바위 사이로 부드럽게 흐르는 썰물 파도 소리",
        rawResId = R.raw.asmr_wave,
        baseGain = 0.80f
    ),
    NIGHT_AMBIENCE(
        title = "고요한 시골 밤공기",
        description = "풀벌레와 함께 평온하게 감싸는 밤의 자연 소리",
        rawResId = R.raw.asmr_night,
        baseGain = 0.85f
    )
}

/**
 * Optional sleep auto-stop timer presets.
 */
enum class AsmrSleepTimer(val label: String, val durationMs: Long?) {
    MIN_15("15분", 15L * 60L * 1000L),
    MIN_30("30분", 30L * 60L * 1000L),
    MIN_60("60분", 60L * 60L * 1000L),
    CONTINUOUS("계속", null)
}

/**
 * Pure, deterministic playback gain and timer helpers used by [AsmrAudioPlayer].
 */
object AsmrPlaybackMath {
    const val FADE_IN_MS = 1_500L
    const val FADE_OUT_MS = 15_000L
    const val DEFAULT_CROSSFADE_MS = 1_400L

    /** Smooth sine-eased fade-in gain in [0f, 1f]. */
    fun computeFadeInGain(elapsedMs: Long, fadeInMs: Long = FADE_IN_MS): Float {
        if (fadeInMs <= 0L) return 1f
        val p = (elapsedMs.coerceAtLeast(0L).toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f)
        return sin((p * PI / 2.0)).toFloat().coerceIn(0f, 1f)
    }

    /** Smooth equal-power fade-out gain in [0f, 1f] during the final [fadeOutMs] of the sleep timer. */
    fun computeTimerFadeOutGain(remainingMs: Long?, fadeOutMs: Long = FADE_OUT_MS): Float {
        if (remainingMs == null || fadeOutMs <= 0L) return 1f
        if (remainingMs <= 0L) return 0f
        if (remainingMs >= fadeOutMs) return 1f
        val p = (remainingMs.toFloat() / fadeOutMs.toFloat()).coerceIn(0f, 1f)
        return sin((p * PI / 2.0)).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Equal-power crossfade gains `(outgoingGain, incomingGain)` for normalized progress in [0f, 1f].
     * Preserves constant perceived energy (`out^2 + in^2 ~= 1`) so loop transitions never dip or click.
     */
    fun computeCrossfadeGains(progress: Float): Pair<Float, Float> {
        val p = progress.coerceIn(0f, 1f)
        val angle = p * (PI / 2.0)
        val outgoing = cos(angle).toFloat().coerceIn(0f, 1f)
        val incoming = sin(angle).toFloat().coerceIn(0f, 1f)
        return outgoing to incoming
    }

    /** Bounds crossfade duration safely to at most 25% of track length. */
    fun resolveCrossfadeMs(trackDurationMs: Int, preferredMs: Long = DEFAULT_CROSSFADE_MS): Long {
        if (trackDurationMs <= 2_000) return 0L
        return preferredMs.coerceAtMost(trackDurationMs.toLong() / 4L).coerceAtLeast(300L)
    }

    /** Human-readable Korean timer status for notification and UI display. */
    fun formatRemainingStatus(remainingMs: Long?): String {
        if (remainingMs == null) return "계속 재생 중"
        if (remainingMs <= FADE_OUT_MS) return "곧 부드럽게 종료됩니다"
        val minutes = ceil(remainingMs / 60_000.0).toInt().coerceAtLeast(1)
        return "약 ${minutes}분 뒤 자동 종료"
    }
}

/**
 * Hardware-decoded, seamless dual-MediaPlayer crossfade ASMR player with:
 * - Genuine Public Domain Ogg Vorbis nature recordings (zero CPU synthesis crackling)
 * - Equal-power crossfade looping for click-free continuous playback
 * - Smooth fade-in and sleep-timer auto fade-out (15s)
 * - AudioFocus handling (calls, alarms, media playback)
 * - Swipe-safe notification with explicit [소리 끄기] action button
 */
class AsmrAudioPlayer private constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sessionCounter = AtomicLong(0L)

    private var activePlayer: MediaPlayer? = null
    private var nextPlayer: MediaPlayer? = null
    private var loopJob: Job? = null

    private var audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus: Boolean = false
    private var duckMultiplier: Float = 1f
    private var pausedByFocusLoss: Boolean = false

    private var playbackStartElapsedMs: Long = 0L
    private var timerEndElapsedMs: Long? = null
    private var lastNotifiedStatus: String? = null

    var currentPlayingType: AsmrType? = null
        private set

    var currentSleepTimer: AsmrSleepTimer = AsmrSleepTimer.MIN_30
        private set

    var onPlaybackStateChanged: ((Boolean) -> Unit)? = null

    private val audioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        scope.launch {
            when (focusChange) {
                AudioManager.AUDIOFOCUS_LOSS -> {
                    stop()
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    pausedByFocusLoss = true
                    safePause(activePlayer)
                    safePause(nextPlayer)
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    duckMultiplier = 0.25f
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    duckMultiplier = 1f
                    if (pausedByFocusLoss) {
                        pausedByFocusLoss = false
                        safeStart(activePlayer)
                    }
                }
            }
        }
    }

    fun isPlaying(): Boolean = currentPlayingType != null && loopJob?.isActive == true

    fun remainingTimerMs(): Long? {
        val end = timerEndElapsedMs ?: return null
        return (end - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
    }

    fun play(type: AsmrType, timer: AsmrSleepTimer = currentSleepTimer) {
        stopInternal(notifyCallback = false)

        val sessionId = sessionCounter.incrementAndGet()
        currentPlayingType = type
        currentSleepTimer = timer
        duckMultiplier = 1f
        pausedByFocusLoss = false
        playbackStartElapsedMs = SystemClock.elapsedRealtime()
        timerEndElapsedMs = timer.durationMs?.let { playbackStartElapsedMs + it }
        lastNotifiedStatus = null

        if (!requestAudioFocus()) {
            // Continue gracefully if transient focus denied only when possible, otherwise stop cleanly
            currentPlayingType = null
            timerEndElapsedMs = null
            onPlaybackStateChanged?.invoke(false)
            return
        }

        showNotification(type, remainingTimerMs())
        onPlaybackStateChanged?.invoke(true)

        loopJob = scope.launch {
            val first = withContext(Dispatchers.IO) { createPreparedPlayer(type) }
            if (!isActive || sessionCounter.get() != sessionId || first == null) {
                safeRelease(first)
                if (sessionCounter.get() == sessionId) {
                    stopInternal(notifyCallback = true)
                }
                return@launch
            }

            activePlayer = first
            safeSetVolume(first, 0f)
            if (!safeStart(first)) {
                stopInternal(notifyCallback = true)
                return@launch
            }

            val trackDurationMs = safeDuration(first)
            val crossfadeMs = AsmrPlaybackMath.resolveCrossfadeMs(trackDurationMs)

            // Pre-prepare next player in background for seamless equal-power crossfade
            if (crossfadeMs > 0L) {
                val preloaded = withContext(Dispatchers.IO) { createPreparedPlayer(type) }
                if (!isActive || sessionCounter.get() != sessionId) {
                    safeRelease(preloaded)
                    return@launch
                }
                if (preloaded != null) {
                    nextPlayer = preloaded
                } else {
                    // Fallback to native single-player looping if 2nd decoder slot is unavailable
                    try {
                        first.isLooping = true
                    } catch (_: Exception) {}
                }
            } else {
                try {
                    first.isLooping = true
                } catch (_: Exception) {}
            }

            var isCrossfading = false
            var crossfadeStartElapsedMs = 0L

            while (isActive && sessionCounter.get() == sessionId) {
                val now = SystemClock.elapsedRealtime()
                val remaining = timerEndElapsedMs?.let { (it - now).coerceAtLeast(0L) }
                if (remaining != null && remaining <= 0L) {
                    stopInternal(notifyCallback = true)
                    return@launch
                }

                // Refresh notification text only when displayed minute/status changes
                val statusText = AsmrPlaybackMath.formatRemainingStatus(remaining)
                if (statusText != lastNotifiedStatus) {
                    showNotification(type, remaining)
                }

                val fadeIn = AsmrPlaybackMath.computeFadeInGain(now - playbackStartElapsedMs)
                val fadeOut = AsmrPlaybackMath.computeTimerFadeOutGain(remaining)
                val masterGain = (type.baseGain * fadeIn * fadeOut * duckMultiplier).coerceIn(0f, 1f)

                val current = activePlayer
                if (current == null) {
                    stopInternal(notifyCallback = true)
                    return@launch
                }

                if (!pausedByFocusLoss) {
                    val standby = nextPlayer
                    if (!isCrossfading && crossfadeMs > 0L && standby != null) {
                        val dur = safeDuration(current)
                        val pos = safePosition(current)
                        val timeLeftInTrack = (dur - pos).toLong()
                        if (dur > 0 && timeLeftInTrack in 0L..crossfadeMs) {
                            safeSetVolume(standby, 0f)
                            if (safeStart(standby)) {
                                isCrossfading = true
                                crossfadeStartElapsedMs = now
                            }
                        }
                    }

                    if (isCrossfading && standby != null) {
                        val cfElapsed = (now - crossfadeStartElapsedMs).coerceAtLeast(0L)
                        val progress = (cfElapsed.toFloat() / crossfadeMs.toFloat()).coerceIn(0f, 1f)
                        val (outGain, inGain) = AsmrPlaybackMath.computeCrossfadeGains(progress)
                        safeSetVolume(current, masterGain * outGain)
                        safeSetVolume(standby, masterGain * inGain)

                        if (progress >= 1f) {
                            // Promote incoming player to active and recycle old player
                            safeRelease(current)
                            activePlayer = standby
                            nextPlayer = null
                            isCrossfading = false

                            // Prepare next standby asynchronously without blocking tick loop
                            scope.launch {
                                val fresh = withContext(Dispatchers.IO) { createPreparedPlayer(type) }
                                if (sessionCounter.get() == sessionId && nextPlayer == null && fresh != null) {
                                    nextPlayer = fresh
                                } else {
                                    safeRelease(fresh)
                                }
                            }
                        }
                    } else {
                        safeSetVolume(current, masterGain)
                    }
                }

                delay(TICK_INTERVAL_MS)
            }
        }
    }

    /**
     * Updates the sleep timer live without restarting or interrupting the playing sound.
     */
    fun updateSleepTimer(timer: AsmrSleepTimer) {
        currentSleepTimer = timer
        val playingType = currentPlayingType ?: return
        val now = SystemClock.elapsedRealtime()
        timerEndElapsedMs = timer.durationMs?.let { now + it }
        lastNotifiedStatus = null
        showNotification(playingType, remainingTimerMs())
    }

    fun stop() {
        stopInternal(notifyCallback = true)
    }

    private fun stopInternal(notifyCallback: Boolean) {
        sessionCounter.incrementAndGet()
        loopJob?.cancel()
        loopJob = null

        safeRelease(activePlayer)
        activePlayer = null
        safeRelease(nextPlayer)
        nextPlayer = null

        currentPlayingType = null
        timerEndElapsedMs = null
        lastNotifiedStatus = null
        duckMultiplier = 1f
        pausedByFocusLoss = false

        abandonAudioFocus()
        cancelNotification()
        if (notifyCallback) {
            onPlaybackStateChanged?.invoke(false)
        }
    }

    private fun createPreparedPlayer(type: AsmrType): MediaPlayer? {
        var mp: MediaPlayer? = null
        return try {
            val afd = context.resources.openRawResourceFd(type.rawResId) ?: return null
            afd.use { descriptor ->
                val player = MediaPlayer()
                mp = player
                player.setAudioAttributes(audioAttributes)
                player.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
                player.setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer runtime error for ${type.name}: what=$what extra=$extra")
                    true
                }
                player.prepare()
            }
            mp
        } catch (e: Exception) {
            Log.e(TAG, "Failed to prepare ASMR MediaPlayer for ${type.name}", e)
            safeRelease(mp)
            null
        }
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        return try {
            val result = if (Build.VERSION.SDK_INT >= 26) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(audioAttributes)
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(audioFocusChangeListener)
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
            hasAudioFocus = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
            hasAudioFocus
        } catch (_: Exception) {
            true
        }
    }

    private fun abandonAudioFocus() {
        if (!hasAudioFocus) return
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(audioFocusChangeListener)
            }
        } catch (_: Exception) {
        } finally {
            hasAudioFocus = false
        }
    }

    private fun safeStart(mp: MediaPlayer?): Boolean {
        if (mp == null) return false
        return try {
            if (!mp.isPlaying) mp.start()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun safePause(mp: MediaPlayer?) {
        if (mp == null) return
        try {
            if (mp.isPlaying) mp.pause()
        } catch (_: Exception) {}
    }

    private fun safeSetVolume(mp: MediaPlayer?, volume: Float) {
        if (mp == null) return
        val clamped = volume.coerceIn(0f, 1f)
        try {
            mp.setVolume(clamped, clamped)
        } catch (_: Exception) {}
    }

    private fun safeDuration(mp: MediaPlayer?): Int {
        if (mp == null) return 0
        return try {
            mp.duration
        } catch (_: Exception) {
            0
        }
    }

    private fun safePosition(mp: MediaPlayer?): Int {
        if (mp == null) return 0
        return try {
            mp.currentPosition
        } catch (_: Exception) {
            0
        }
    }

    private fun safeRelease(mp: MediaPlayer?) {
        if (mp == null) return
        try {
            if (mp.isPlaying) mp.stop()
        } catch (_: Exception) {}
        try {
            mp.reset()
        } catch (_: Exception) {}
        try {
            mp.release()
        } catch (_: Exception) {}
    }

    private fun showNotification(type: AsmrType, remainingMs: Long?) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "수면 유도 사운드 (ASMR)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "재생 중인 수면 유도 사운드 제어 알림입니다."
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }

        val stopIntent = Intent(context, AsmrStopReceiver::class.java).apply {
            action = ACTION_STOP_ASMR
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusText = AsmrPlaybackMath.formatRemainingStatus(remainingMs)
        lastNotifiedStatus = statusText

        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }

        // Swipe-safe notification: no contentIntent/deleteIntent so accidental swipes never kill sleep audio.
        val notification = builder
            .setSmallIcon(R.drawable.ic_coaching_notification)
            .setContentTitle("수면 사운드 재생 중 · ${type.title}")
            .setContentText("$statusText · 아래 [소리 끄기] 버튼으로 종료")
            .setOngoing(true)
            .setAutoCancel(false)
            .addAction(
                Notification.Action.Builder(
                    null,
                    "소리 끄기",
                    stopPendingIntent
                ).build()
            )
            .build()

        if (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            try {
                nm.notify(NOTIFICATION_ID, notification)
            } catch (_: Exception) {}
        }
    }

    private fun cancelNotification() {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        try {
            nm.cancel(NOTIFICATION_ID)
        } catch (_: Exception) {}
    }

    companion object {
        private const val TAG = "AsmrAudioPlayer"
        const val CHANNEL_ID = "itv_sleep_sound_v1"
        const val NOTIFICATION_ID = 7104
        const val ACTION_STOP_ASMR = "com.example.itv.ACTION_STOP_ASMR"
        private const val TICK_INTERVAL_MS = 50L

        @Volatile
        private var instance: AsmrAudioPlayer? = null

        fun getInstance(context: Context): AsmrAudioPlayer {
            return instance ?: synchronized(this) {
                instance ?: AsmrAudioPlayer(context.applicationContext).also { instance = it }
            }
        }
    }
}
