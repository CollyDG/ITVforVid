package com.example.itv.domain.coaching

/**
 * 개입 확률/기준을 넘겼지만 몰입 활동 때문에 즉시 팝업을 띄우지 못하고 대기 중인 활동 유형.
 */
enum class DeferredImmersionKind(val label: String) {
    GAME_OR_MEDIA("게임/영상 몰입"),
    LONGFORM("유튜브 롱폼 시청"),
    SHORTFORM("숏폼/스토리 시청"),
    LANDSCAPE("가로 전체화면 몰입")
}

data class DeferredImmersionBannerDecision(
    val kind: DeferredImmersionKind,
    val waitedMs: Long,
    val message: String,
    val occurrenceIndex: Int
)

/**
 * 주간·야간 구분 없이 개입 기준(Jev 확률 초과 또는 규칙 사용량 도달)을 넘겼지만
 * 게임·영상·숏폼·가로 전체화면 등 몰입 중이라 즉시 개입 팝업을 띄우지 못하고 일정 시간 이상 대기할 때,
 * 화면과 터치를 전혀 방해하지 않는 최상단 비침해 배너 표시 시점을 판단하는 순수 도메인 정책입니다.
 */
object DeferredImmersionBannerPolicy {
    /** 정규 모드에서 몰입 대기 후 첫 비침해 배너가 뜨기까지의 연속 대기 시간 (3분) */
    const val WAIT_THRESHOLD_MS: Long = 3 * 60 * 1000L

    /** 테스트 모드에서 몰입 대기 후 첫 비침해 배너가 뜨기까지의 연속 대기 시간 (15초) */
    const val TEST_WAIT_THRESHOLD_MS: Long = 15_000L

    /** 정규 모드에서 동일 몰입 대기 중 비침해 배너 재표시 최소 쿨타임 (10분) */
    const val REPEAT_COOLDOWN_MS: Long = 10 * 60 * 1000L

    /** 테스트 모드에서 동일 몰입 대기 중 비침해 배너 재표시 최소 쿨타임 (30초) */
    const val TEST_REPEAT_COOLDOWN_MS: Long = 30_000L

    fun waitThresholdMs(isTestMode: Boolean): Long =
        if (isTestMode) TEST_WAIT_THRESHOLD_MS else WAIT_THRESHOLD_MS

    fun repeatCooldownMs(isTestMode: Boolean): Long =
        if (isTestMode) TEST_REPEAT_COOLDOWN_MS else REPEAT_COOLDOWN_MS

    fun buildBannerMessage(kind: DeferredImmersionKind): String = when (kind) {
        DeferredImmersionKind.GAME_OR_MEDIA ->
            "쉬어갈 시간이에요 · 이번 판 끝나면 잠깐 쉬어볼까요?"
        DeferredImmersionKind.LONGFORM ->
            "쉬어갈 시간이에요 · 이 영상 끝나면 잠깐 쉬어볼까요?"
        DeferredImmersionKind.SHORTFORM ->
            "쉬어갈 시간이에요 · 잠깐 멈추고 눈을 쉬어볼까요?"
        DeferredImmersionKind.LANDSCAPE ->
            "쉬어갈 시간이에요 · 화면 전환되면 잠깐 쉬어볼까요?"
    }
}

/**
 * 개입 대기(몰입 유예) 연속 시간과 배너 쿨타임을 추적하는 상태 머신.
 * 주간/야간 여부와 무관하게 순수 시간·상태만으로 결정합니다.
 */
class DeferredImmersionBannerTracker {
    var waitingSinceElapsedMs: Long? = null
        private set
    var lastBannerShownAtElapsedMs: Long? = null
        private set
    var shownCountInEpisode: Int = 0
        private set

    fun evaluateTick(
        nowElapsedMs: Long,
        isInterventionPending: Boolean,
        immersionKind: DeferredImmersionKind?,
        isTestMode: Boolean,
        isAnotherBannerShowing: Boolean = false
    ): DeferredImmersionBannerDecision? {
        if (!isInterventionPending) {
            resetWaitingEpisode()
            return null
        }

        if (immersionKind == null) {
            // 몰입 상태를 벗어난 경우(예: 로비 복귀, 타 앱 전환, 입력 중) 연속 몰입 대기 타이머를 초기화
            waitingSinceElapsedMs = null
            return null
        }

        val waitStart = waitingSinceElapsedMs ?: nowElapsedMs.also { waitingSinceElapsedMs = it }
        val waitedMs = (nowElapsedMs - waitStart).coerceAtLeast(0L)
        if (isAnotherBannerShowing) return null

        val waitThreshold = DeferredImmersionBannerPolicy.waitThresholdMs(isTestMode)
        if (waitedMs < waitThreshold) return null

        val lastShown = lastBannerShownAtElapsedMs
        val repeatCooldown = DeferredImmersionBannerPolicy.repeatCooldownMs(isTestMode)
        if (lastShown != null && (nowElapsedMs - lastShown) < repeatCooldown) {
            return null
        }

        lastBannerShownAtElapsedMs = nowElapsedMs
        shownCountInEpisode += 1
        return DeferredImmersionBannerDecision(
            kind = immersionKind,
            waitedMs = waitedMs,
            message = DeferredImmersionBannerPolicy.buildBannerMessage(immersionKind),
            occurrenceIndex = shownCountInEpisode
        )
    }

    /**
     * 야간 연속 사용 예산 배너 등 다른 비침해 배너가 방금 표시된 경우
     * 직후 중복 배너가 연속으로 뜨지 않도록 쿨타임 기준 시각을 동기화합니다.
     */
    fun recordExternalBannerShown(nowElapsedMs: Long) {
        lastBannerShownAtElapsedMs = nowElapsedMs
    }

    /** 실제 개입이 표시되었거나 대기 조건이 해소되었을 때 현재 대기 회차만 초기화 */
    fun resetWaitingEpisode() {
        waitingSinceElapsedMs = null
        shownCountInEpisode = 0
    }

    /** 세션 초기화·자연 휴식 완료·서비스 종료 시 쿨타임까지 완전히 초기화 */
    fun resetAll() {
        waitingSinceElapsedMs = null
        lastBannerShownAtElapsedMs = null
        shownCountInEpisode = 0
    }
}
