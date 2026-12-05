package com.example.itv.presentation.navigation
import com.example.itv.domain.goals.HomeGoalRow


import com.example.itv.presentation.usage.SleepEstimationTabContent
import android.content.Intent
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.itv.MainActivity
import com.example.itv.presentation.auth.AccountSettingsScreen
import com.example.itv.presentation.coaching.CoachingMonitorService
import com.example.itv.presentation.coaching.CoachingNotificationChoiceDialog
import com.example.itv.presentation.coaching.CoachingSettingsScreen
import com.example.itv.composition.AuthComposition
import com.example.itv.domain.sleep.BedtimeChoiceOutcome
import com.example.itv.domain.support.FaqCategory
import com.example.itv.presentation.sleep.BedtimeCareController
import com.example.itv.domain.support.SupportTab
import com.example.itv.domain.survey.UserSurveySpec
import com.example.itv.presentation.permissions.PermissionSettingsActivity
import com.example.itv.infrastructure.coaching.CoachingNotificationOfferBus
import com.example.itv.infrastructure.coaching.MailboxNavigationBus
import com.example.itv.infrastructure.coaching.WalkPostcardStore
import com.example.itv.infrastructure.coaching.WeeklyMailboxStore
import com.example.itv.infrastructure.support.SupportFirestoreRepository
import com.example.itv.infrastructure.support.SupportInquiryStore
import com.example.itv.infrastructure.survey.UserSurveyStore
import com.example.itv.infrastructure.theme.UserThemeStore
import com.example.itv.presentation.mailbox.MailboxHeaderIcon
import com.example.itv.presentation.mailbox.WeeklyMailboxDialog
import com.example.itv.presentation.support.AdminSupportCenterScreen
import com.example.itv.presentation.support.SupportCenterScreen
import com.example.itv.presentation.survey.SurveyInvitationPopupDialog
import com.example.itv.presentation.survey.UserExperienceSurveyDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.itv.presentation.home.HomeScreen
import com.example.itv.presentation.components.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import com.example.itv.composition.queryNightReport
import com.example.itv.composition.queryUsageReport
import com.example.itv.composition.sleepConfirmationService
import com.example.itv.domain.equip.EquipCatalog
import com.example.itv.domain.equip.EquipItem
import com.example.itv.domain.equip.EquipSlot
import com.example.itv.domain.records.AmbiguousSleepCheck
import com.example.itv.domain.records.DailyHealthAssessment
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.records.NightReport
import com.example.itv.domain.records.SleepPlausibilityPolicy
import com.example.itv.domain.reward.DailyRestRewardPolicy
import com.example.itv.domain.reward.LevelRewardPolicy
import com.example.itv.domain.reward.StampStreakGrantResult
import com.example.itv.domain.reward.StreakBreakPromptState
import com.example.itv.domain.reward.StreakProtectionSource
import com.example.itv.infrastructure.equip.UserEquipStore
import com.example.itv.infrastructure.guide.AppGuideTutorialPrefs
import com.example.itv.infrastructure.reward.CalendarRewardStore
import com.example.itv.infrastructure.reward.LevelRewardStore
import com.example.itv.infrastructure.reward.StampInkStyleStore
import com.example.itv.infrastructure.reward.UserRewardStore
import com.example.itv.presentation.guide.AppGuideTutorialDialog
import com.example.itv.presentation.reward.LevelProfileAvatar
import com.example.itv.presentation.reward.LevelRewardsDialog
import com.example.itv.presentation.reward.LevelTitleChip
import com.example.itv.presentation.reward.LevelUpCelebrationOverlay
import com.example.itv.infrastructure.sleep.AmbiguousSleepNotificationCoordinator
import com.example.itv.infrastructure.sleep.SleepSelectionNavigationBus
import com.example.itv.infrastructure.social.FriendActivitySharePrefs
import com.example.itv.infrastructure.social.FriendInviteBus
import com.example.itv.infrastructure.social.FriendStreakRepository
import com.example.itv.infrastructure.storage.CalendarHealthLoader
import com.example.itv.infrastructure.storage.CalendarMonthHealthBundle
import com.example.itv.infrastructure.storage.MonthlyUsageArchiveStore
import com.example.itv.presentation.social.FriendTogetherDialog
import com.example.itv.presentation.social.FriendsHeaderIcon
import com.example.itv.presentation.usage.AmbiguousSleepPromptData
import com.example.itv.presentation.usage.DailyHealthStampBadge
import com.example.itv.presentation.usage.DailyStampPrefs
import com.example.itv.presentation.usage.DailyStampRitualOverlay
import com.example.itv.presentation.usage.PendingAmbiguousSleepSelection
import com.example.itv.presentation.usage.PreStampSleepSelectionDialog
import com.example.itv.presentation.usage.StampCharacterBitmapCache
import com.example.itv.presentation.usage.StampInkStyleDialog
import com.example.itv.presentation.usage.StampRitualRequest
import com.example.itv.presentation.usage.StreakMilestoneCelebrationDialog
import com.example.itv.presentation.usage.StreakProtectionConfirmDialog
import com.example.itv.presentation.usage.invalidateSleepTabMemoryCache
import com.example.itv.presentation.usage.stampInkColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private data class MainTab(val id: String, val label: String, val mark: String)
private val tabs = listOf(
    MainTab("home", "홈", "⌂"),
    MainTab("records", "취침", "☾"),
    MainTab("character", "캐릭터", "♧"),
    MainTab("shop", "상점", "✦")
)

@Composable
fun ItvMainScreen(
    goals: Flow<List<HomeGoalRow>>,
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    onOpenGoals: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTab = selectedTab.takeIf { id -> tabs.any { it.id == id } } ?: "home"
    val rootContext = LocalContext.current
    val dailyPhoneGoalSeconds by remember(goals) {
        goals.map { rows ->
            rows.firstOrNull { it.goalType == "DAILY_PHONE_USAGE" && it.enabled }?.dailyLimitSeconds
        }.distinctUntilChanged()
    }.collectAsState(initial = null)
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = settingsOpen) { settingsOpen = false }
    var mailboxOpen by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = mailboxOpen) { mailboxOpen = false }
    var friendsOpen by rememberSaveable { mutableStateOf(false) }
    var friendsInitialTab by rememberSaveable { mutableIntStateOf(0) }
    var friendsPrefilledCode by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = friendsOpen) {
        friendsOpen = false
        friendsPrefilledCode = null
    }
    var showAccountSettings by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showAccountSettings) { showAccountSettings = false }
    var showCoachingSettings by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showCoachingSettings) { showCoachingSettings = false }
    var showSupportCenter by rememberSaveable { mutableStateOf(false) }
    var supportInitialTab by rememberSaveable { mutableStateOf(SupportTab.FAQ) }
    var supportInitialFaqCategory by rememberSaveable { mutableStateOf(FaqCategory.ALL) }
    BackHandler(enabled = showSupportCenter) { showSupportCenter = false }
    var showAdminSupportCenter by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showAdminSupportCenter) { showAdminSupportCenter = false }
    var showSurveyDialog by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showSurveyDialog) { showSurveyDialog = false }
    var showSurveyInvitePopup by rememberSaveable { mutableStateOf(false) }
    var surveyInviteCheckedThisSession by rememberSaveable { mutableStateOf(false) }
    var showCoachingChoiceDialog by rememberSaveable { mutableStateOf(false) }
    var showLevelRewardsDialog by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showLevelRewardsDialog) { showLevelRewardsDialog = false }
    var showAppGuideDialog by rememberSaveable { mutableStateOf(false) }
    var appGuideInitialPage by rememberSaveable { mutableIntStateOf(0) }
    var appGuideIsReplay by rememberSaveable { mutableStateOf(false) }
    var appGuideAutoCheckedThisSession by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showAppGuideDialog) { showAppGuideDialog = false }
    var showHomeWidgetDialog by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showHomeWidgetDialog) { showHomeWidgetDialog = false }
    var appShopInitialTab by rememberSaveable { mutableIntStateOf(0) }
    var appShopTabVersion by rememberSaveable { mutableIntStateOf(0) }
    fun navigateToShopTab(subTab: Int = 0) {
        appShopInitialTab = subTab
        appShopTabVersion++
        onSelectTab("shop")
    }
    val pendingLevelUp by LevelRewardStore.pendingLevelUp.collectAsState()
    var showCoaching by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = !settingsOpen && !mailboxOpen && !friendsOpen && !showAccountSettings && !showCoachingSettings && !showSupportCenter && !showAdminSupportCenter && !showSurveyDialog && !showSurveyInvitePopup && !showCoachingChoiceDialog && !showLevelRewardsDialog && !showAppGuideDialog && !showHomeWidgetDialog && pendingLevelUp == null && (activeTab != "home" || showCoaching)) {
        if (showCoaching) showCoaching = false else onSelectTab("home")
    }
    // Deferred lightweight sync for Customer Center replies, admin flag, and UX Survey state (keeps cold start at 0 extra work)
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(2_000L)
        SupportInquiryStore.refreshFromCloud(rootContext)
        UserSurveyStore.load(rootContext)
        if (!surveyInviteCheckedThisSession) {
            surveyInviteCheckedThisSession = true
            kotlinx.coroutines.delay(600L)
            val anyModalOpen = settingsOpen || mailboxOpen || friendsOpen || showAccountSettings ||
                showCoachingSettings || showSupportCenter || showAdminSupportCenter ||
                showSurveyDialog || showCoachingChoiceDialog || showAppGuideDialog
            if (!anyModalOpen && UserSurveyStore.shouldShowInvitationPopup(rootContext)) {
                showSurveyInvitePopup = true
            }
        }
    }
    // Isolate notification-tap navigation buses into leaf composables so ItvMainScreen itself
    // does not recompose when MailboxNavigationBus or CoachingNotificationOfferBus emits.
    MailboxNavigationEffect(
        onOpenMailbox = {
            settingsOpen = false
            friendsOpen = false
            showAccountSettings = false
            showCoachingSettings = false
            showSupportCenter = false
            showAdminSupportCenter = false
            showSurveyDialog = false
            showSurveyInvitePopup = false
            showCoachingChoiceDialog = false
            showAppGuideDialog = false
            showCoaching = false
            onSelectTab("home")
            mailboxOpen = true
        }
    )
    CoachingChoiceNavigationEffect(
        onOpenChoiceSheet = {
            settingsOpen = false
            mailboxOpen = false
            friendsOpen = false
            showAccountSettings = false
            showCoachingSettings = false
            showSupportCenter = false
            showAdminSupportCenter = false
            showSurveyInvitePopup = false
            showAppGuideDialog = false
            showCoaching = false
            showCoachingChoiceDialog = true
            CoachingMonitorService.notifyNotificationChoiceSheetOpened(rootContext)
        }
    )

    // 딥링크 초대 코드 유입 시 홈 탭의 '친구' 다이얼로그를 바로 표시 (게스트는 소셜 계정 연동으로 안내)
    FriendInviteNavigationEffect(
        onOpenFriendsWithCode = { code ->
            settingsOpen = false
            mailboxOpen = false
            showAccountSettings = false
            showCoachingSettings = false
            showSupportCenter = false
            showAdminSupportCenter = false
            showSurveyDialog = false
            showSurveyInvitePopup = false
            showCoachingChoiceDialog = false
            showAppGuideDialog = false
            showCoaching = false
            onSelectTab("home")
            friendsPrefilledCode = code
            friendsInitialTab = 1
            friendsOpen = true
        },
        onPromptSignInForCode = { code ->
            Toast.makeText(
                rootContext,
                "소셜 로그인 후 친구 코드($code)를 입력해 함께 스트릭을 시작해 보세요!",
                Toast.LENGTH_LONG
            ).show()
            settingsOpen = false
            mailboxOpen = false
            friendsOpen = false
            showAccountSettings = true
        }
    )

    // Full-screen "도장 쾅!" stamp ritual state & once-per-day morning auto-launch for yesterday
    var activeStampRitual by remember { mutableStateOf<StampRitualRequest?>(null) }
    var activeRitualStreakGrant by remember { mutableStateOf<StampStreakGrantResult?>(null) }
    var pendingMilestoneCelebration by remember { mutableStateOf<StampStreakGrantResult?>(null) }
    var milestoneInkDialogStreak by remember { mutableStateOf<Int?>(null) }

    fun enrichRitualWithStreakContext(ritual: StampRitualRequest): StampRitualRequest {
        if (ritual.isTestPreview) return ritual
        val cachedAssessments = CalendarHealthLoader.getCachedMonth(
            viewMonth = YearMonth.from(ritual.date),
            today = LocalDate.now(),
            stampedDates = DailyStampPrefs.getStampedDates(rootContext)
        )?.assessments.orEmpty()
        val priorStreak = if (ritual.priorStreak > 0) {
            ritual.priorStreak
        } else {
            CalendarRewardStore.evaluatePriorStreakForDate(
                context = rootContext,
                date = ritual.date,
                extraAssessments = cachedAssessments
            )
        }
        val isAlreadyProtected = ritual.isDateAlreadyProtected ||
            (ritual.date in CalendarRewardStore.getSnapshot(rootContext).protectedDates)
        val breakPrompt = if (!ritual.isReplay && ritual.streakBreakPrompt == null) {
            CalendarRewardStore.evaluateStreakBreakForStamp(
                context = rootContext,
                date = ritual.date,
                tier = ritual.tier,
                extraAssessments = cachedAssessments
            )
        } else {
            ritual.streakBreakPrompt
        }
        return ritual.copy(
            priorStreak = priorStreak,
            streakBreakPrompt = breakPrompt,
            isDateAlreadyProtected = isAlreadyProtected
        )
    }
    var pendingAmbiguousSleep by remember { mutableStateOf<PendingAmbiguousSleepSelection?>(null) }
    var savingAmbiguousSleep by remember { mutableStateOf(false) }
    var ambiguousSleepError by remember { mutableStateOf<String?>(null) }
    var ambiguousAutoDismissedWakeDate by remember { mutableStateOf<LocalDate?>(null) }
    var calendarFocusDate by remember { mutableStateOf<LocalDate?>(null) }
    var calendarFocusVersion by remember { mutableIntStateOf(0) }
    var stampRefreshVersion by remember { mutableIntStateOf(0) }
    var calendarReloadVersion by remember { mutableIntStateOf(0) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var morningCheckTick by remember { mutableIntStateOf(0) }
    var checkingMorningRitual by remember { mutableStateOf(false) }
    val stampScope = rememberCoroutineScope()

    SleepSelectionNavigationEffect(
        onOpenSleepSelection = { wakeDateIso ->
            settingsOpen = false
            mailboxOpen = false
            friendsOpen = false
            showAccountSettings = false
            showCoachingSettings = false
            showSupportCenter = false
            showAdminSupportCenter = false
            showSurveyDialog = false
            showSurveyInvitePopup = false
            showCoachingChoiceDialog = false
            showCoaching = false
            onSelectTab("records")
            stampScope.launch {
                val wakeDate = runCatching { LocalDate.parse(wakeDateIso) }.getOrNull() ?: return@launch
                val loaded = withContext(Dispatchers.IO) {
                    val existing = runCatching {
                        sleepConfirmationService(rootContext).readDates(listOf(wakeDate.toString()))[wakeDate.toString()]
                    }.getOrNull()
                    if (existing != null) return@withContext null

                    val rawNight = queryNightReport(rootContext, 7, finalizeActiveWake = true)
                    val boundaryMs = com.example.itv.infrastructure.storage.AccountDataBoundaryStore
                        .getFreshStartEpochMs(rootContext)
                    val nightRep = com.example.itv.infrastructure.storage.AccountDataBoundaryStore
                        .filterNightReport(rawNight, boundaryMs) ?: return@withContext null
                    val zone = nightRep.zone
                    val dayCandidates = nightRep.candidates.filter { it.wakeDate == wakeDate && it.end != null }
                    if (dayCandidates.size < 2) return@withContext null

                    val allArchived = MonthlyUsageArchiveStore.getAllDailyRecords(rootContext)
                    val parsedArchived = allArchived.values.mapNotNull { rec ->
                        val bed = rec.bedtimeMinute ?: return@mapNotNull null
                        val wake = rec.wakeupMinute ?: return@mapNotNull null
                        val d = runCatching { LocalDate.parse(rec.date) }.getOrNull() ?: return@mapNotNull null
                        com.example.itv.domain.records.ArchivedSleepRecord(
                            wakeDate = d,
                            bedtimeMinute = bed,
                            wakeupMinute = wake
                        )
                    }
                    val todayLocal = LocalDate.now(zone)
                    val dateKeys = (
                        (0L..30L).map { todayLocal.minusDays(it).toString() } +
                            allArchived.keys +
                            nightRep.candidates.map { it.wakeDate.toString() }
                        ).distinct()
                    val confirmations = sleepConfirmationService(rootContext).readDates(dateKeys)
                    val merged = com.example.itv.domain.records.CalendarDayCyclePolicy.mergeArchivedSleepData(
                        liveSegments = nightRep.segments,
                        liveCandidates = nightRep.candidates,
                        archivedRecords = parsedArchived,
                        confirmations = confirmations,
                        zone = zone
                    )
                    val weeklyProfile = com.example.itv.domain.records.SleepSummaryPolicy.estimateWeeklySleepProfile(
                        confirmations = confirmations,
                        candidates = merged.candidates,
                        zone = zone
                    )
                    val ref = SleepPlausibilityPolicy.referenceForWakeDate(wakeDate, weeklyProfile)
                    val check = SleepPlausibilityPolicy.evaluateAmbiguity(dayCandidates, zone, ref)
                    if (check.rankedCandidates.isEmpty()) return@withContext null

                    PendingAmbiguousSleepSelection(
                        nightDate = wakeDate.minusDays(1),
                        wakeDate = wakeDate,
                        zone = zone,
                        rankedCandidates = check.rankedCandidates,
                        hasPersonalProfile = ref != null,
                        isMorningAuto = false,
                        selectedCharacter = DailyStampPrefs.getSelectedCharacter(rootContext),
                        sourceCellBounds = null,
                        isSleepOnlyConfirm = true
                    )
                }
                if (loaded != null) {
                    ambiguousSleepError = null
                    pendingAmbiguousSleep = loaded
                } else {
                    Toast.makeText(rootContext, "이미 수면 시간이 반영된 날짜예요.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    )

    // Root coordinates + single calendar grid bounds resolver (0 per-cell callbacks & 0 map churn during scroll!)
    val overlayRootCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val calendarCellBoundsResolverRef = remember { arrayOfNulls<(LocalDate) -> Rect?>(1) }
    val homeListState = androidx.compose.foundation.lazy.rememberLazyListState()
    var sleepTabRefreshVersion by remember { mutableIntStateOf(0) }
    fun LayoutCoordinates?.liveBounds(): Rect? =
        this?.takeIf { it.isAttached }?.boundsInRoot()?.takeUnless { it.isEmpty }
    fun resolveCalendarCellBounds(date: LocalDate): Rect? = calendarCellBoundsResolverRef[0]?.invoke(date)

    suspend fun detectAmbiguousSleepForWakeDate(
        wakeDate: LocalDate,
        bundle: CalendarMonthHealthBundle?,
        fallbackNightRep: NightReport?
    ): Pair<AmbiguousSleepCheck, Boolean>? = withContext(Dispatchers.IO) {
        val existingConf = runCatching {
            sleepConfirmationService(rootContext).readDates(listOf(wakeDate.toString()))[wakeDate.toString()]
        }.getOrNull()
        if (existingConf != null) return@withContext null

        val nightRep = bundle?.nightReport ?: fallbackNightRep ?: return@withContext null
        val zone = nightRep.zone
        val dayCandidates = nightRep.candidates.filter { it.wakeDate == wakeDate && it.end != null }
        if (dayCandidates.size < 2) return@withContext null

        val ref = SleepPlausibilityPolicy.referenceForWakeDate(wakeDate, bundle?.weeklySleepProfile)
        val check = SleepPlausibilityPolicy.evaluateAmbiguity(dayCandidates, zone, ref)
        if (check.isAmbiguous) check to (ref != null) else null
    }

    suspend fun focusYesterdayAndLaunchStamp(
        yesterday: LocalDate,
        today: LocalDate,
        assessment: DailyHealthAssessment,
        selectedChar: com.example.itv.presentation.usage.StampCharacterSpec,
        isMorningAuto: Boolean,
        fallbackBounds: Rect? = null
    ) {
        val preloadJob = stampScope.launch(Dispatchers.Default) {
            StampCharacterBitmapCache.preload(rootContext, selectedChar)
        }
        settingsOpen = false
        friendsOpen = false
        showAccountSettings = false
        showCoachingSettings = false
        showCoaching = false
        calendarFocusDate = yesterday
        calendarFocusVersion++
        calendarReloadVersion++
        onSelectTab("home")

        var cellBounds: Rect? = fallbackBounds
        var waitedMs = 0
        while (waitedMs < 4500) {
            val candidate = resolveCalendarCellBounds(yesterday)
            val root = overlayRootCoordsRef[0].liveBounds()
            if (candidate != null &&
                (root == null || (candidate.bottom > root.top && candidate.top < root.bottom))
            ) {
                cellBounds = candidate
                break
            }
            delay(30)
            waitedMs += 30
        }
        preloadJob.join()
        delay(380)

        if (activeStampRitual == null && (!isMorningAuto || !DailyStampPrefs.hasAutoRitualShownForToday(rootContext, today))) {
            if (isMorningAuto) {
                DailyStampPrefs.markAutoRitualShownForToday(rootContext, today)
            }
            val latestBounds = resolveCalendarCellBounds(yesterday) ?: cellBounds
            activeStampRitual = enrichRitualWithStreakContext(
                StampRitualRequest(
                    date = yesterday,
                    tier = assessment.tier,
                    score = assessment.score,
                    headline = assessment.headline,
                    isMorningAuto = isMorningAuto,
                    isTestPreview = false,
                    character = selectedChar,
                    sourceCellBounds = latestBounds
                )
            )
        }
    }

    // Trigger morning stamp check & day sync only when needed (avoid full-tree recomposition on every resume)
    val rootLifecycleOwner = LocalLifecycleOwner.current
    val lastResumedDateRef = remember { arrayOfNulls<LocalDate>(1) }
    DisposableEffect(rootLifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val today = LocalDate.now()
                if (lastResumedDateRef[0] != today) {
                    lastResumedDateRef[0] = today
                    resumeTick++
                }
                if (!DailyStampPrefs.hasAutoRitualShownForToday(rootContext, today)) {
                    morningCheckTick++
                }
            }
        }
        rootLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { rootLifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // If the user confirms sleep in another tab and returns to Home, re-check once without cancelling an active check
    LaunchedEffect(activeTab) {
        if (activeTab == "home" && resumeTick > 0 && !checkingMorningRitual && activeStampRitual == null && pendingAmbiguousSleep == null) {
            if (!DailyStampPrefs.hasAutoRitualShownForToday(rootContext, LocalDate.now())) {
                morningCheckTick++
            }
        }
    }

    // Load mailbox letters & walk postcards off the main thread on first start
    LaunchedEffect(Unit) {
        runCatching { WeeklyMailboxStore.loadIfNeeded(rootContext) }
        runCatching { WalkPostcardStore.loadIfNeeded(rootContext) }
    }

    // Delayed low-priority background backfill of recent 24-hour usage distributions + Monday weekly letter check (0 UI impact)
    LaunchedEffect(resumeTick) {
        if (resumeTick == 0) return@LaunchedEffect
        delay(1800L)
        runCatching {
            MonthlyUsageArchiveStore.backfillRecentHourlyIfNeeded(rootContext)
        }
        runCatching {
            WeeklyMailboxStore.ensureMondayLettersDelivered(rootContext)
        }
    }

    LaunchedEffect(morningCheckTick) {
        if (morningCheckTick == 0) return@LaunchedEffect
        if (activeStampRitual != null || pendingAmbiguousSleep != null) return@LaunchedEffect

        val today = LocalDate.now()
        if (DailyStampPrefs.hasAutoRitualShownForToday(rootContext, today)) return@LaunchedEffect
        val yesterday = today.minusDays(1)
        if (DailyStampPrefs.isDateStamped(rootContext, yesterday)) {
            DailyStampPrefs.markAutoRitualShownForToday(rootContext, today)
            return@LaunchedEffect
        }

        checkingMorningRitual = true
        try {
            val selectedChar = DailyStampPrefs.getSelectedCharacter(rootContext)

            data class MorningCheckOutcome(
                val assessment: DailyHealthAssessment?,
                val bundle: CalendarMonthHealthBundle?,
                val nightRep: NightReport?,
                val ambiguity: Pair<AmbiguousSleepCheck, Boolean>?
            )

            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    val todayRep = runCatching { rootContext.queryUsageReport(1, today) }.getOrNull()
                    val periodRep = runCatching { rootContext.queryUsageReport(7) }.getOrNull()
                    val nightRep = runCatching {
                        queryNightReport(rootContext, 45, finalizeActiveWake = true)
                    }.getOrNull()
                    runCatching {
                        MonthlyUsageArchiveStore.syncDailySnapshot(
                            context = rootContext,
                            todayUsageReport = todayRep,
                            periodUsageReport = periodRep,
                            nightReport = nightRep,
                            minIntervalMs = 60_000L
                        )
                    }
                    val bundle = CalendarHealthLoader.loadMonth(
                        context = rootContext,
                        viewMonth = YearMonth.from(yesterday),
                        todayReport = if (YearMonth.from(yesterday) == YearMonth.from(today)) todayRep else null,
                        existingNightReport = nightRep
                    )
                    runCatching {
                        CalendarRewardStore.syncWithAssessments(
                            context = rootContext,
                            assessments = bundle.assessments,
                            today = today
                        )
                    }
                    val assessment = bundle.assessments[yesterday]
                    val isFinalizedYesterday = assessment != null &&
                        assessment.tier != DailyHealthTier.NO_DATA &&
                        assessment.tier != DailyHealthTier.IN_PROGRESS

                    // 실제 수면이 확정된 경우에만 취침 시간대 상태를 기상 초기화 (조기 비사용 구간 보류 시 오작동 방지)
                    if (isFinalizedYesterday) {
                        val resolvedSeg = bundle.facts[yesterday]?.matchedNightSegment
                        if (resolvedSeg != null && resolvedSeg.end != null) {
                            com.example.itv.infrastructure.observation.LightAndBrightnessTracker
                                .getInstance(rootContext)
                                .onWakeUpFromSleep(resolvedSeg.start, resolvedSeg.end, source = "MORNING_CHECK")
                        }
                    }

                    val ambiguity = if (isFinalizedYesterday) {
                        detectAmbiguousSleepForWakeDate(today, bundle, nightRep)
                    } else {
                        null
                    }
                    MorningCheckOutcome(assessment, bundle, nightRep, ambiguity)
                }
            }.getOrNull()

            val assessment = outcome?.assessment
            if (assessment != null &&
                assessment.tier != DailyHealthTier.NO_DATA &&
                assessment.tier != DailyHealthTier.IN_PROGRESS
            ) {
                val ambiguityPair = outcome.ambiguity
                if (ambiguityPair != null && ambiguityPair.first.isAmbiguous) {
                    if (ambiguousAutoDismissedWakeDate != today &&
                        pendingAmbiguousSleep == null &&
                        activeStampRitual == null
                    ) {
                        settingsOpen = false
                        friendsOpen = false
                        showAccountSettings = false
                        showCoachingSettings = false
                        showCoaching = false
                        calendarFocusDate = yesterday
                        calendarFocusVersion++
                        onSelectTab("home")
                        ambiguousSleepError = null
                        pendingAmbiguousSleep = PendingAmbiguousSleepSelection(
                            nightDate = yesterday,
                            wakeDate = today,
                            zone = outcome.nightRep?.zone ?: ZoneId.systemDefault(),
                            rankedCandidates = ambiguityPair.first.rankedCandidates,
                            hasPersonalProfile = ambiguityPair.second,
                            isMorningAuto = true,
                            selectedCharacter = selectedChar,
                            sourceCellBounds = resolveCalendarCellBounds(yesterday)
                        )
                    }
                } else {
                    CalendarHealthLoader.clearCache()
                    focusYesterdayAndLaunchStamp(
                        yesterday = yesterday,
                        today = today,
                        assessment = assessment,
                        selectedChar = selectedChar,
                        isMorningAuto = true
                    )
                }
            }
        } finally {
            checkingMorningRitual = false
        }
    }

    // 첫 실행 시 1회만 이용 가이드(튜토리얼) 자동 노출 — 1회 이상 본 사용자는 재실행 시 자동 노출하지 않음
    LaunchedEffect(
        checkingMorningRitual,
        activeStampRitual,
        pendingAmbiguousSleep,
        pendingMilestoneCelebration,
        pendingLevelUp
    ) {
        if (appGuideAutoCheckedThisSession) return@LaunchedEffect
        if (!AppGuideTutorialPrefs.shouldAutoShowOnLaunch(rootContext)) {
            appGuideAutoCheckedThisSession = true
            return@LaunchedEffect
        }
        if (checkingMorningRitual ||
            activeStampRitual != null ||
            pendingAmbiguousSleep != null ||
            pendingMilestoneCelebration != null ||
            pendingLevelUp != null
        ) {
            return@LaunchedEffect
        }
        delay(550L)
        val hasBlockingOverlay = settingsOpen || mailboxOpen || friendsOpen ||
            showAccountSettings || showCoachingSettings || showSupportCenter ||
            showAdminSupportCenter || showSurveyDialog || showSurveyInvitePopup ||
            showCoachingChoiceDialog || showLevelRewardsDialog || showAppGuideDialog ||
            activeStampRitual != null || pendingAmbiguousSleep != null ||
            pendingMilestoneCelebration != null
        if (!hasBlockingOverlay && AppGuideTutorialPrefs.shouldAutoShowOnLaunch(rootContext)) {
            appGuideAutoCheckedThisSession = true
            AppGuideTutorialPrefs.markSeen(rootContext)
            appGuideInitialPage = 0
            appGuideIsReplay = false
            showAppGuideDialog = true
        }
    }

    // 드로어·설정·다이얼로그·도장 의식 오버레이 표시 중에만 계절 파티클을 0fps로 정지해 CPU/GPU 부하 차단
    val seasonalAnimController = remember { SeasonalAnimationController() }
    val seasonMode = UserThemeStore.rememberSeasonMode()
    val hasActiveSeasonalMotion = remember(seasonMode) {
        UserThemeStore.resolveActiveSeason(seasonMode) != com.example.itv.infrastructure.theme.SeasonThemeMode.OFF
    }
    val shouldPauseSeasonal = settingsOpen || mailboxOpen || friendsOpen || showAccountSettings || showCoachingSettings || showSupportCenter || showAdminSupportCenter || showSurveyDialog || showSurveyInvitePopup || showCoachingChoiceDialog || showLevelRewardsDialog || showAppGuideDialog || activeStampRitual != null || pendingAmbiguousSleep != null || pendingMilestoneCelebration != null || pendingLevelUp != null
    LaunchedEffect(shouldPauseSeasonal) {
        seasonalAnimController.overlayPaused = shouldPauseSeasonal
    }
    SeasonalClockDriver(
        controller = seasonalAnimController,
        active = hasActiveSeasonalMotion,
        frameIntervalMs = 16L
    )

    // Outer MainActivity Scaffold already handles system bar insets.
    CompositionLocalProvider(LocalSeasonalAnimationController provides seasonalAnimController) {
    ItvSeasonalBackground(
        modifier = modifier
            .fillMaxSize()
            .onPlaced { overlayRootCoordsRef[0] = it },
        seasonMode = seasonMode
    ) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (activeTab == "home") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isDark = LocalDarkTheme.current
                    val context = LocalContext.current
                    HomeMailboxTopBarButton(
                        onClick = { mailboxOpen = true }
                    )

                    // 홈 화면 중앙: 실시간 플로팅 HUD 버튼 (접근성 + 다른 앱 위에 표시 둘 다 켜져야 활성화)
                    var hasHudPermissions by remember {
                        mutableStateOf(
                            com.example.itv.presentation.coaching.LongformDiagnosticHud.hasRequiredPermissions(context)
                        )
                    }
                    var isHudShowing by remember {
                        mutableStateOf(
                            com.example.itv.presentation.coaching.LongformDiagnosticHud.isShowing && hasHudPermissions
                        )
                    }
                    val lifecycleOwner = LocalLifecycleOwner.current
                    DisposableEffect(lifecycleOwner) {
                        val observer = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_RESUME) {
                                com.example.itv.presentation.coaching.LongformDiagnosticHud.hideIfPermissionsRevoked(context)
                                hasHudPermissions = com.example.itv.presentation.coaching.LongformDiagnosticHud.hasRequiredPermissions(context)
                                isHudShowing = com.example.itv.presentation.coaching.LongformDiagnosticHud.isShowing
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                    }

                    val hudDisabledBg = if (isDark) Color(0xFF111613) else Color(0xFFD7D0C5)
                    val hudDisabledContent = if (isDark) Color(0xFF54635A) else Color(0xFF7A6F62)
                    val hudDisabledBorder = if (isDark) Color(0xFF222D26) else Color(0xFFA99E8E)

                    ItvTactileButton(
                        onClick = {
                            if (!hasHudPermissions) return@ItvTactileButton
                            if (isHudShowing) {
                                com.example.itv.presentation.coaching.LongformDiagnosticHud.hide()
                                isHudShowing = false
                            } else {
                                val success = com.example.itv.presentation.coaching.LongformDiagnosticHud.show(context)
                                if (success) {
                                    isHudShowing = true
                                    Toast.makeText(context, "실시간 플로팅 HUD가 활성화되었습니다.", Toast.LENGTH_SHORT).show()
                                } else {
                                    hasHudPermissions = com.example.itv.presentation.coaching.LongformDiagnosticHud.hasRequiredPermissions(context)
                                }
                            }
                        },
                        enabled = hasHudPermissions,
                        modifier = Modifier.size(60.dp),
                        shape = RoundedCornerShape(16.dp),
                        containerColor = when {
                            !hasHudPermissions -> hudDisabledBg
                            isHudShowing -> MaterialTheme.colorScheme.primaryContainer
                            else -> ItvCardSurface
                        },
                        contentColor = when {
                            !hasHudPermissions -> hudDisabledContent
                            isHudShowing -> ItvGreen
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        borderColor = when {
                            !hasHudPermissions -> hudDisabledBorder
                            isHudShowing -> ItvGreen
                            else -> ItvInkBorder
                        },
                        shadowColor = when {
                            !hasHudPermissions -> Color.Transparent
                            isHudShowing -> ItvGreen
                            else -> ItvInkShadow
                        },
                        borderWidth = if (!hasHudPermissions) 1.4.dp else 1.7.dp,
                        shadowOffsetX = 1.5.dp,
                        shadowOffsetY = 3.dp
                    ) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .then(
                                    if (hasHudPermissions && !isHudShowing) {
                                        Modifier.itvSeasonalSignboardSurface(
                                            accent = SeasonalSurfaceAccent.SUBTLE_TILE,
                                            cornerRadius = 16.dp
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .alpha(if (hasHudPermissions) 1f else 0.42f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            PuppyFaceMascot(Modifier.size(25.dp))
                            Spacer(Modifier.height(1.dp))
                            Text(
                                when {
                                    !hasHudPermissions -> "HUD"
                                    isHudShowing -> "HUD ON"
                                    else -> "HUD"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    !hasHudPermissions -> hudDisabledContent
                                    isHudShowing -> ItvGreen
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    // 홈 상단 바: HUD와 설정 사이의 '친구' 탭 버튼 (함께 스트릭 + 응원 + 요청 뱃지)
                    HomeFriendsTopBarButton(
                        onClick = {
                            friendsPrefilledCode = null
                            friendsInitialTab = 0
                            friendsOpen = true
                        }
                    )

                    ItvTactileButton(
                        onClick = { settingsOpen = true },
                        modifier = Modifier.size(60.dp),
                        shape = RoundedCornerShape(16.dp),
                        containerColor = ItvCardSurface,
                        contentColor = ItvGreen,
                        borderColor = ItvInkBorder,
                        shadowColor = ItvInkShadow,
                        borderWidth = 1.7.dp,
                        shadowOffsetX = 1.5.dp,
                        shadowOffsetY = 3.dp
                    ) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .itvSeasonalSignboardSurface(
                                    accent = SeasonalSurfaceAccent.SUBTLE_TILE,
                                    cornerRadius = 16.dp
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("⚙", style = MaterialTheme.typography.titleLarge,
                                color = ItvGreen)
                            Text("설정", style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold, color = ItvGreen)
                        }
                    }
                }
            }
        },
        bottomBar = {
            val isDark = LocalDarkTheme.current
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 6.dp)
            ) {
                ItvTactileCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    containerColor = if (isDark) Color(0xFF151E19) else Color.White,
                    borderColor = ItvInkBorder,
                    shadowColor = ItvInkShadow,
                    borderWidth = 2.dp,
                    shadowOffsetX = 2.dp,
                    shadowOffsetY = 3.5.dp
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .itvSeasonalSignboardSurface(
                                accent = SeasonalSurfaceAccent.WIDE_BAR,
                                cornerRadius = 24.dp
                            )
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        tabs.forEach { tab ->
                            val selected = activeTab == tab.id
                            val contentTint = if (selected) ItvGreen else MaterialTheme.colorScheme.onSurfaceVariant
                            ItvTactileButton(
                                onClick = {
                                    showCoaching = false
                                    onSelectTab(tab.id)
                                },
                                modifier = Modifier.weight(1f),
                                role = Role.Tab,
                                shape = RoundedCornerShape(16.dp),
                                containerColor = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    Color.Transparent
                                },
                                borderColor = if (selected) ItvInkBorder else Color.Transparent,
                                shadowColor = if (selected) ItvInkShadow else Color.Transparent,
                                borderWidth = if (selected) 1.6.dp else 0.dp,
                                // Keep identical shadow padding on all tabs so icon & label baselines never shift vertically
                                shadowOffsetX = 1.dp,
                                shadowOffsetY = 2.dp
                            ) {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 2.dp, vertical = 5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.size(26.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        when (tab.id) {
                                            "records" -> SleepTabIcon(contentTint)
                                            "character" -> PuppyFaceMascot(Modifier.size(26.dp))
                                            "shop" -> ShopTabIcon(contentTint)
                                            else -> HomeTabIcon(contentTint)
                                        }
                                    }
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = contentTint
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        // Lazy keep-alive tab host:
        // - Cold start only composes "home" (zero startup/memory overhead).
        // - Once a tab is visited, its remembered data stays warm across switches (no 150-800ms reload stutter).
        // - Inactive tabs are neither measured nor placed (0 GPU draw, 0 touch interception, 0 semantics cost).
        val visitedTabs = remember { LinkedHashSet<String>().apply { add("home") } }
        visitedTabs.add(activeTab)
        KeepAliveTabHost(
            activeKey = activeTab,
            orderedKeys = visitedTabs.toList(),
            modifier = Modifier.fillMaxSize().padding(padding)
        ) { tabKey ->
            when (tabKey) {
                "home" -> HomeScreen(
                    initialSelectedDate = calendarFocusDate,
                    focusRequestVersion = calendarFocusVersion,
                    stampRefreshVersion = stampRefreshVersion,
                    calendarReloadVersion = calendarReloadVersion,
                    daySyncTick = resumeTick,
                    activeRitualDate = activeStampRitual?.date,
                    listState = homeListState,
                    onCalendarCellBoundsResolverChanged = { resolver ->
                        calendarCellBoundsResolverRef[0] = resolver
                    },
                    onLaunchStampRitual = { ritual ->
                        val resolvedBounds = ritual.sourceCellBounds ?: resolveCalendarCellBounds(ritual.date)
                        val today = LocalDate.now()
                        val yesterday = today.minusDays(1)
                        val shouldCheckAmbiguity = !ritual.isTestPreview &&
                            ritual.date == yesterday &&
                            !DailyStampPrefs.isDateStamped(rootContext, yesterday)
                        if (!shouldCheckAmbiguity) {
                            activeStampRitual = enrichRitualWithStreakContext(
                                ritual.copy(sourceCellBounds = resolvedBounds)
                            )
                        } else if (pendingAmbiguousSleep == null && activeStampRitual == null) {
                            stampScope.launch {
                                val cachedBundle = CalendarHealthLoader.getCachedMonth(
                                    viewMonth = YearMonth.from(yesterday),
                                    today = today,
                                    stampedDates = DailyStampPrefs.getStampedDates(rootContext)
                                )
                                val fallbackNightRep = if (cachedBundle?.nightReport == null) {
                                    withContext(Dispatchers.IO) {
                                        runCatching {
                                            queryNightReport(rootContext, 45, finalizeActiveWake = true)
                                        }.getOrNull()
                                    }
                                } else {
                                    cachedBundle.nightReport
                                }
                                val ambiguityPair = detectAmbiguousSleepForWakeDate(
                                    wakeDate = today,
                                    bundle = cachedBundle,
                                    fallbackNightRep = fallbackNightRep
                                )
                                if (ambiguityPair != null && ambiguityPair.first.isAmbiguous) {
                                    ambiguousSleepError = null
                                    pendingAmbiguousSleep = PendingAmbiguousSleepSelection(
                                        nightDate = yesterday,
                                        wakeDate = today,
                                        zone = fallbackNightRep?.zone ?: ZoneId.systemDefault(),
                                        rankedCandidates = ambiguityPair.first.rankedCandidates,
                                        hasPersonalProfile = ambiguityPair.second,
                                        isMorningAuto = false,
                                        selectedCharacter = ritual.character,
                                        sourceCellBounds = resolvedBounds
                                    )
                                } else {
                                    activeStampRitual = enrichRitualWithStreakContext(
                                        ritual.copy(sourceCellBounds = resolvedBounds)
                                    )
                                }
                            }
                        }
                    }
                )
                "records" -> SleepTabScreen(
                    isActive = activeTab == "records",
                    refreshTrigger = sleepTabRefreshVersion,
                    onOpenAmbiguousSleep = { prompt ->
                        ambiguousSleepError = null
                        pendingAmbiguousSleep = PendingAmbiguousSleepSelection(
                            nightDate = prompt.nightDate,
                            wakeDate = prompt.wakeDate,
                            zone = prompt.zone,
                            rankedCandidates = prompt.rankedCandidates,
                            hasPersonalProfile = prompt.hasPersonalProfile,
                            isMorningAuto = false,
                            selectedCharacter = DailyStampPrefs.getSelectedCharacter(rootContext),
                            sourceCellBounds = null,
                            isSleepOnlyConfirm = true
                        )
                    },
                    onSleepDataChanged = {
                        CalendarHealthLoader.clearCache()
                        calendarReloadVersion++
                    }
                )
                "character" -> CharacterScreen(
                    isActive = activeTab == "character",
                    calendarReloadVersion = calendarReloadVersion,
                    stampRefreshVersion = stampRefreshVersion,
                    daySyncTick = resumeTick,
                    onOpenLevelRewards = { showLevelRewardsDialog = true },
                    onOpenAppShop = { tab ->
                        showCoaching = false
                        navigateToShopTab(tab)
                    }
                )
                "shop" -> com.example.itv.presentation.shop.AppCustomizationShopScreen(
                    initialTab = appShopInitialTab,
                    tabRequestVersion = appShopTabVersion,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
    // Piece 3: Subtle touch-passthrough foreground snow / petals / autumn leaves / summer sun glints
    ItvSeasonalForegroundOverlay(
        modifier = Modifier.fillMaxSize(),
        seasonMode = seasonMode
    )
    HomeSettingsDrawer(
        open = settingsOpen,
        onClose = { settingsOpen = false },
        onOpenGoals = onOpenGoals,
        onOpenAccountSettings = { showAccountSettings = true },
        onOpenCoachingSettings = { showCoachingSettings = true },
        onOpenHomeWidgetGuide = { showHomeWidgetDialog = true },
        onOpenAppGuide = {
            appGuideInitialPage = 0
            appGuideIsReplay = true
            showAppGuideDialog = true
        },
        onOpenSupportCenter = {
            supportInitialTab = SupportTab.FAQ
            supportInitialFaqCategory = FaqCategory.ALL
            showSupportCenter = true
        },
        onOpenAdminSupportCenter = { showAdminSupportCenter = true }
    )

    if (mailboxOpen) {
        WeeklyMailboxDialogHost(
            onOpenSupportCenter = { tab ->
                mailboxOpen = false
                supportInitialTab = tab
                supportInitialFaqCategory = FaqCategory.ALL
                showSupportCenter = true
            },
            onOpenSurvey = {
                mailboxOpen = false
                showSurveyDialog = true
            },
            onDismiss = { mailboxOpen = false }
        )
    }

    // 백그라운드 경량 동기화로 상단 '친구' 버튼 배지(받은 요청·오늘 응원)를 최신 상태로 유지
    FriendBadgeAutoSyncEffect(syncTriggerVersion = stampRefreshVersion + calendarReloadVersion)

    if (friendsOpen) {
        FriendTogetherDialogHost(
            initialTab = friendsInitialTab,
            prefilledInviteCode = friendsPrefilledCode,
            onOpenAccountSettings = {
                friendsOpen = false
                friendsPrefilledCode = null
                showAccountSettings = true
            },
            onDismiss = {
                friendsOpen = false
                friendsPrefilledCode = null
            }
        )
    }

    if (showSurveyInvitePopup && !showSurveyDialog && !showCoachingChoiceDialog && !showAppGuideDialog && activeStampRitual == null && pendingMilestoneCelebration == null) {
        val popupScope = rememberCoroutineScope()
        SurveyInvitationPopupDialog(
            onParticipateNow = {
                showSurveyInvitePopup = false
                UserSurveyStore.markNoticeRead(rootContext)
                showSurveyDialog = true
            },
            onLaterInMailbox = {
                showSurveyInvitePopup = false
                UserSurveyStore.snoozePopup(rootContext)
                Toast.makeText(
                    rootContext,
                    "나중에 우편함 [공지] 탭에서 언제든 참여하실 수 있어요!",
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onSkip = {
                showSurveyInvitePopup = false
                popupScope.launch {
                    UserSurveyStore.skipSurvey(rootContext)
                }
            },
        )
    }

    if (showSurveyDialog) {
        UserExperienceSurveyDialog(
            onDismiss = { showSurveyDialog = false }
        )
    }

    if (showCoachingChoiceDialog) {
        CoachingNotificationChoiceDialogHost(
            onDismiss = { showCoachingChoiceDialog = false }
        )
    }

    if (showCoachingSettings) {
        CoachingSettingsScreen(
            onNavigateBack = { showCoachingSettings = false }
        )
    }

    if (showSupportCenter) {
        SupportCenterScreen(
            onNavigateBack = { showSupportCenter = false },
            initialTab = supportInitialTab,
            initialFaqCategory = supportInitialFaqCategory
        )
    }

    if (showAdminSupportCenter) {
        AdminSupportCenterScreen(
            onNavigateBack = { showAdminSupportCenter = false }
        )
    }

    if (showAccountSettings) {
        val context = LocalContext.current
        val coroutineScope = rememberCoroutineScope()
        AccountSettingsScreen(
            onNavigateBack = { showAccountSettings = false },
            onAccountDeleted = {
                showAccountSettings = false
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    putExtra(MainActivity.EXTRA_FORCE_ONBOARDING, true)
                }
                context.startActivity(intent)
            },
            onSignedOut = {
                showAccountSettings = false
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                context.startActivity(intent)
            },
            onAccountLinked = {
                showAccountSettings = false
                settingsOpen = false
                stampRefreshVersion++
                calendarReloadVersion++
                onSelectTab("home")
            },
            onGoogleSignInRequested = { callback ->
                coroutineScope.launch {
                    try {
                        val client = AuthComposition.googleAuthClient(context)
                        val tokenRes = client.getGoogleIdToken()
                        tokenRes.onSuccess { callback(it) }
                            .onFailure { android.widget.Toast.makeText(context, "Google 인증: ${it.message}", android.widget.Toast.LENGTH_SHORT).show() }
                    } catch (e: Exception) {
                        android.widget.Toast.makeText(context, "Google 인증 오류: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    // Pre-stamp ambiguous sleep chooser: shown before "도장 쾅!" when yesterday has 2+ competing sleep segments
    pendingAmbiguousSleep?.let { pending ->
        PreStampSleepSelectionDialog(
            pending = pending,
            saving = savingAmbiguousSleep,
            errorMessage = ambiguousSleepError,
            onConfirmSleep = { confirmation ->
                if (savingAmbiguousSleep) return@PreStampSleepSelectionDialog
                savingAmbiguousSleep = true
                ambiguousSleepError = null
                stampScope.launch {
                    val result = runCatching {
                        withContext(Dispatchers.IO) {
                            val service = sleepConfirmationService(rootContext)
                            service.save(confirmation)
                            val err = service.state.value.error
                            if (err != null) error(err)

                            MonthlyUsageArchiveStore.applySleepConfirmation(
                                context = rootContext,
                                confirmation = confirmation,
                                zone = pending.zone
                            )
                            CalendarHealthLoader.clearCache()
                            invalidateSleepTabMemoryCache()
                            AmbiguousSleepNotificationCoordinator.markResolvedAndCancelTray(
                                rootContext,
                                pending.wakeDate.toString()
                            )

                            if (confirmation.choice == "SLEEP" &&
                                confirmation.startMs != null &&
                                confirmation.endMs != null
                            ) {
                                com.example.itv.infrastructure.observation.LightAndBrightnessTracker
                                    .getInstance(rootContext)
                                    .onWakeUpFromSleep(
                                        confirmation.startMs,
                                        confirmation.endMs,
                                        source = if (pending.isSleepOnlyConfirm) "AMBIGUOUS_SLEEP_CONFIRM" else "PRE_STAMP_CONFIRM"
                                    )
                            }

                            val todayRep = if (YearMonth.from(pending.nightDate) == YearMonth.from(pending.wakeDate)) {
                                runCatching { rootContext.queryUsageReport(1, pending.wakeDate) }.getOrNull()
                            } else {
                                null
                            }
                            val nightRep = runCatching {
                                queryNightReport(rootContext, 45, finalizeActiveWake = true)
                            }.getOrNull()
                            val refreshedBundle = CalendarHealthLoader.loadMonth(
                                context = rootContext,
                                viewMonth = YearMonth.from(pending.nightDate),
                                todayReport = todayRep,
                                existingNightReport = nightRep,
                                forceRefresh = true
                            )
                            runCatching {
                                CalendarRewardStore.syncWithAssessments(
                                    context = rootContext,
                                    assessments = refreshedBundle.assessments,
                                    today = pending.wakeDate
                                )
                            }
                            refreshedBundle.assessments[pending.nightDate]
                        }
                    }
                    result.onSuccess { updatedAssessment ->
                        savingAmbiguousSleep = false
                        pendingAmbiguousSleep = null
                        calendarReloadVersion++
                        sleepTabRefreshVersion++
                        if (pending.isSleepOnlyConfirm) {
                            Toast.makeText(rootContext, "수면 시간이 저장되었어요.", Toast.LENGTH_SHORT).show()
                        } else if (updatedAssessment != null &&
                            updatedAssessment.tier != DailyHealthTier.NO_DATA &&
                            updatedAssessment.tier != DailyHealthTier.IN_PROGRESS
                        ) {
                            focusYesterdayAndLaunchStamp(
                                yesterday = pending.nightDate,
                                today = pending.wakeDate,
                                assessment = updatedAssessment,
                                selectedChar = pending.selectedCharacter,
                                isMorningAuto = pending.isMorningAuto,
                                fallbackBounds = pending.sourceCellBounds
                            )
                        }
                    }.onFailure { e ->
                        savingAmbiguousSleep = false
                        ambiguousSleepError = e.message ?: "수면 시간을 저장하지 못했습니다."
                    }
                }
            },
            onDismissLater = {
                if (!savingAmbiguousSleep) {
                    if (pending.isMorningAuto) {
                        ambiguousAutoDismissedWakeDate = pending.wakeDate
                    }
                    pendingAmbiguousSleep = null
                    ambiguousSleepError = null
                }
            }
        )
    }

    // Full-screen cinematic stamp ritual overlay (above Scaffold & bottom navigation bar)
    activeStampRitual?.let { ritual ->
        val friendSyncNotified = remember(ritual) { mutableStateOf(false) }
        fun commitRitualStampIfNeeded(): StampStreakGrantResult? {
            if (!ritual.isTestPreview) {
                val today = LocalDate.now()
                val stampedDatesBeforeMark = DailyStampPrefs.getStampedDates(rootContext)
                DailyStampPrefs.markDateStamped(rootContext, ritual.date)
                stampRefreshVersion++
                if (!ritual.isReplay) {
                    val cachedBundle = CalendarHealthLoader.getCachedMonth(
                        viewMonth = YearMonth.from(ritual.date),
                        today = today,
                        stampedDates = stampedDatesBeforeMark
                    ) ?: CalendarHealthLoader.getCachedMonth(
                        viewMonth = YearMonth.from(ritual.date),
                        today = today,
                        stampedDates = DailyStampPrefs.getStampedDates(rootContext)
                    )
                    val actualPhoneSeconds = cachedBundle?.facts?.get(ritual.date)?.totalPhoneMs?.div(1000L)

                    CalendarRewardStore.recordFinalizedStampTier(
                        context = rootContext,
                        date = ritual.date,
                        tier = ritual.tier,
                        today = today
                    )
                    val granted = CalendarRewardStore.grantMorningStampStreakRewards(
                        context = rootContext,
                        date = ritual.date,
                        tier = ritual.tier,
                        today = today,
                        actualPhoneSeconds = actualPhoneSeconds,
                        dailyGoalSeconds = dailyPhoneGoalSeconds
                    )
                    if (granted != null) {
                        activeRitualStreakGrant = granted
                        if (granted.autonomousWalksGranted > 0) {
                            val targetWalks = DailyRestRewardPolicy.targetDailyWalksForStamp(ritual.tier)
                            val creditedRestSeconds = granted.creditedAutonomousRestSeconds
                            stampScope.launch(Dispatchers.IO) {
                                WalkPostcardStore.recordAutonomousWalksAndDeliverPostcard(
                                    context = rootContext,
                                    date = ritual.date,
                                    targetDailyTotalWalks = targetWalks,
                                    totalRestSecondsDelta = creditedRestSeconds
                                )
                            }
                        }
                    }
                    if (!friendSyncNotified.value) {
                        friendSyncNotified.value = true
                        stampScope.launch {
                            FriendStreakRepository.notifyMorningStamp(
                                context = rootContext,
                                currentUser = com.example.itv.composition.AuthComposition.authRepository.currentUser.value,
                                date = ritual.date,
                                tier = ritual.tier
                            )
                        }
                    }
                }
            }
            return activeRitualStreakGrant
        }

        fun closeRitualOverlay() {
            val grant = commitRitualStampIfNeeded()
            activeStampRitual = null
            activeRitualStreakGrant = null
            if (grant != null && grant.unlockedMilestones.isNotEmpty()) {
                pendingMilestoneCelebration = grant
            }
        }

        DailyStampRitualOverlay(
            request = ritual,
            overlayRootBounds = overlayRootCoordsRef[0].liveBounds(),
            resolveCellBounds = { date -> resolveCalendarCellBounds(date) },
            streakGrantResult = activeRitualStreakGrant,
            onStampCommitted = {
                commitRitualStampIfNeeded()
            },
            onResolveStreakProtection = { prompt, confirmProtect ->
                if (!confirmProtect) {
                    null
                } else {
                    val applied = CalendarRewardStore.applyManualStreakProtection(
                        context = rootContext,
                        date = prompt.date
                    )
                    if (applied != null) {
                        stampRefreshVersion++
                        calendarReloadVersion++
                        val feedback = when (applied) {
                            StreakProtectionSource.SHIELD ->
                                "강아지 껌 1개를 건네서 ${prompt.priorStreak}일 연속 스트릭을 이어갔어요!"
                            StreakProtectionSource.POINTS ->
                                "🪙 ${prompt.pointCost} P로 강아지 껌을 건네서 ${prompt.priorStreak}일 연속 스트릭을 이어갔어요!"
                        }
                        android.widget.Toast.makeText(
                            rootContext,
                            feedback,
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                        stampScope.launch {
                            FriendStreakRepository.notifyMorningStamp(
                                context = rootContext,
                                currentUser = com.example.itv.composition.AuthComposition.authRepository.currentUser.value,
                                date = prompt.date,
                                tier = prompt.tier
                            )
                        }
                    } else {
                        android.widget.Toast.makeText(
                            rootContext,
                            "보유한 강아지 껌 또는 포인트가 부족해 이어갈 수 없었어요.",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                    applied
                }
            },
            onFinished = {
                closeRitualOverlay()
            }
        )
    }

    pendingMilestoneCelebration?.let { grant ->
        StreakMilestoneCelebrationDialog(
            grant = grant,
            onOpenInkStyles = {
                val streak = maxOf(grant.resultingStreak, CalendarRewardStore.getSnapshot(rootContext).bestStreak)
                pendingMilestoneCelebration = null
                milestoneInkDialogStreak = streak
            },
            onDismiss = { pendingMilestoneCelebration = null }
        )
    }

    milestoneInkDialogStreak?.let { highestStreak ->
        val inkFlow by StampInkStyleStore.state.collectAsState()
        val inkState = inkFlow ?: remember(rootContext, highestStreak) {
            StampInkStyleStore.getState(rootContext, highestStreak)
        }
        val selectedCharacter = remember(rootContext) { DailyStampPrefs.getSelectedCharacter(rootContext) }
        StampInkStyleDialog(
            highestStreak = highestStreak,
            selectedStyle = inkState.selectedStyle,
            unlockedStyleIds = inkState.unlockedStyleIds,
            isTestPreview = false,
            character = selectedCharacter,
            onSelectStyle = { style ->
                val applied = StampInkStyleStore.selectStyle(rootContext, style, highestStreak)
                if (applied) {
                    android.widget.Toast.makeText(
                        rootContext,
                        "${style.emoji} '${style.title}'가 적용되었어요!",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismiss = { milestoneInkDialogStreak = null }
        )
    }

    if (showLevelRewardsDialog) {
        val rewardFlow by UserRewardStore.rewardState.collectAsState()
        val currentUserReward = rewardFlow ?: remember(rootContext) { UserRewardStore.getReward(rootContext) }
        val customFlow by LevelRewardStore.customization.collectAsState()
        val custom = customFlow ?: remember(rootContext) { LevelRewardStore.getCustomization(rootContext) }
        val perks = remember(currentUserReward.currentLevel, custom) {
            LevelRewardPolicy.buildPerks(
                level = currentUserReward.currentLevel,
                selectedTitleLevel = custom.selectedTitleLevel,
                selectedFrameId = custom.selectedFrameId
            )
        }
        LevelRewardsDialog(
            userReward = currentUserReward,
            equippedTitleLevel = perks.equippedTitleMilestone.requiredLevel,
            equippedFrame = perks.equippedFrame,
            isTestPreview = false,
            onSelectTitle = { requiredLevel ->
                if (LevelRewardStore.selectTitle(rootContext, requiredLevel, currentUserReward.currentLevel)) {
                    val m = LevelRewardPolicy.MILESTONES.firstOrNull { it.requiredLevel == requiredLevel }
                    Toast.makeText(
                        rootContext,
                        "${m?.titleEmoji.orEmpty()} '${m?.title.orEmpty()}' 칭호를 장착했어요!",
                        Toast.LENGTH_SHORT
                    ).show()
                    stampScope.launch {
                        runCatching {
                            FriendStreakRepository.syncFromLocalStores(
                                context = rootContext,
                                currentUser = AuthComposition.authRepository.currentUser.value,
                                forceRefresh = true
                            )
                        }
                    }
                }
            },
            onSelectFrame = { frame ->
                if (LevelRewardStore.selectProfileFrame(rootContext, frame, currentUserReward.currentLevel)) {
                    Toast.makeText(
                        rootContext,
                        "${frame.emoji} '${frame.title}' 테두리를 장착했어요!",
                        Toast.LENGTH_SHORT
                    ).show()
                    stampScope.launch {
                        runCatching {
                            FriendStreakRepository.syncFromLocalStores(
                                context = rootContext,
                                currentUser = AuthComposition.authRepository.currentUser.value,
                                forceRefresh = true
                            )
                        }
                    }
                }
            },
            onOpenRewardGuide = {
                showLevelRewardsDialog = false
                appGuideInitialPage = 1
                appGuideIsReplay = true
                showAppGuideDialog = true
            },
            onDismiss = { showLevelRewardsDialog = false }
        )
    }

    if (showAppGuideDialog) {
        AppGuideTutorialDialog(
            initialPage = appGuideInitialPage,
            isReplay = appGuideIsReplay,
            onDismiss = {
                AppGuideTutorialPrefs.markSeen(rootContext)
                showAppGuideDialog = false
            }
        )
    }

    if (showHomeWidgetDialog) {
        com.example.itv.presentation.widget.HomeWidgetGuideDialog(
            onDismiss = { showHomeWidgetDialog = false }
        )
    }

    val activeLevelUp = pendingLevelUp
    if (
        activeLevelUp != null &&
        activeStampRitual == null &&
        pendingMilestoneCelebration == null &&
        pendingAmbiguousSleep == null &&
        milestoneInkDialogStreak == null &&
        !showLevelRewardsDialog &&
        !showAppGuideDialog
    ) {
        LevelUpCelebrationOverlay(
            event = activeLevelUp,
            onOpenRewardsCatalog = {
                LevelRewardStore.consumePendingLevelUp()
                showLevelRewardsDialog = true
            },
            onDismiss = {
                LevelRewardStore.consumePendingLevelUp()
            }
        )
    }
    }
    }
}

@Composable
private fun SleepTabScreen(
    isActive: Boolean,
    refreshTrigger: Int,
    onOpenAmbiguousSleep: (AmbiguousSleepPromptData) -> Unit,
    onSleepDataChanged: () -> Unit
) {
    SleepEstimationTabContent(
        isTabActive = isActive,
        refreshTrigger = refreshTrigger,
        onOpenAmbiguousSleep = onOpenAmbiguousSleep,
        onSleepDataChanged = onSleepDataChanged
    )
}

internal fun DailyHealthTier?.toPuppyMoodOrNull(): PuppyMood? = when (this) {
    DailyHealthTier.GOLD -> PuppyMood.BRIGHT
    DailyHealthTier.SILVER -> PuppyMood.SMILE
    DailyHealthTier.BRONZE -> PuppyMood.SAD
    DailyHealthTier.WARNING -> PuppyMood.ANGRY
    DailyHealthTier.CRITICAL -> PuppyMood.SICK
    else -> null
}

internal fun PuppyMood.toHealthTier(): DailyHealthTier = when (this) {
    PuppyMood.BRIGHT -> DailyHealthTier.GOLD
    PuppyMood.SMILE -> DailyHealthTier.SILVER
    PuppyMood.SAD -> DailyHealthTier.BRONZE
    PuppyMood.ANGRY -> DailyHealthTier.WARNING
    PuppyMood.SICK -> DailyHealthTier.CRITICAL
}

@Composable
private fun KeepAliveTabHost(
    activeKey: String,
    orderedKeys: List<String>,
    modifier: Modifier = Modifier,
    content: @Composable (String) -> Unit
) {
    val activeIndex = orderedKeys.indexOf(activeKey)
    Layout(
        modifier = modifier,
        content = {
            orderedKeys.forEach { tabKey ->
                key(tabKey) {
                    Box(Modifier.fillMaxSize()) {
                        content(tabKey)
                    }
                }
            }
        }
    ) { measurables, constraints ->
        val activePlaceable = if (activeIndex in measurables.indices) {
            measurables[activeIndex].measure(constraints)
        } else {
            null
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            activePlaceable?.place(0, 0)
        }
    }
}

@Composable
private fun CharacterScreen(
    isActive: Boolean,
    calendarReloadVersion: Int,
    stampRefreshVersion: Int,
    daySyncTick: Int,
    onOpenLevelRewards: () -> Unit,
    onOpenAppShop: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val rewardFlow = remember { UserRewardStore.rewardState }
    val currentReward by rewardFlow.collectAsState()
    val userReward = currentReward ?: remember { UserRewardStore.getReward(context) }

    val levelCustomFlow = remember { LevelRewardStore.customization }
    val currentLevelCustom by levelCustomFlow.collectAsState()
    val levelCustom = currentLevelCustom ?: remember { LevelRewardStore.getCustomization(context) }
    val levelPerks = remember(userReward.currentLevel, levelCustom) {
        LevelRewardPolicy.buildPerks(
            level = userReward.currentLevel,
            selectedTitleLevel = levelCustom.selectedTitleLevel,
            selectedFrameId = levelCustom.selectedFrameId
        )
    }

    val calendarRewardState by CalendarRewardStore.state.collectAsState()
    val calendarSnapshot = calendarRewardState ?: remember { CalendarRewardStore.getSnapshot(context) }
    val isPlusActive = com.example.itv.infrastructure.subscription.SubscriptionEntitlementStore.rememberIsPlusActive()
    var showCompanionPlusDialog by remember { mutableStateOf(false) }

    // 어제 캘린더 등급을 불러와 캐릭터의 기본 표정으로 연동
    val initialYesterdayTier = remember {
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val stampedDates = DailyStampPrefs.getStampedDates(context)
        CalendarHealthLoader.getCachedMonth(
            viewMonth = YearMonth.from(yesterday),
            today = today,
            stampedDates = stampedDates
        )?.assessments?.get(yesterday)?.tier
    }
    var yesterdayTier by remember { mutableStateOf(initialYesterdayTier) }

    LaunchedEffect(calendarReloadVersion, stampRefreshVersion, daySyncTick) {
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val yesterdayMonth = YearMonth.from(yesterday)
        val stampedDates = DailyStampPrefs.getStampedDates(context)
        val cached = CalendarHealthLoader.getCachedMonth(
            viewMonth = yesterdayMonth,
            today = today,
            stampedDates = stampedDates
        )?.takeUnless { it.assessments[yesterday]?.tier == DailyHealthTier.IN_PROGRESS }
        val resolvedTier = cached?.assessments?.get(yesterday)?.tier ?: runCatching {
            withContext(Dispatchers.IO) {
                val todayRep = if (yesterdayMonth == YearMonth.from(today)) {
                    runCatching { context.queryUsageReport(1, today) }.getOrNull()
                } else {
                    null
                }
                val nightRep = runCatching { queryNightReport(context, 45, finalizeActiveWake = true) }.getOrNull()
                CalendarHealthLoader.loadMonth(
                    context = context,
                    viewMonth = yesterdayMonth,
                    todayReport = todayRep,
                    existingNightReport = nightRep,
                    stampedDates = stampedDates
                ).assessments[yesterday]?.tier
            }
        }.getOrNull()
        yesterdayTier = resolvedTier
    }

    val yesterdayMood = yesterdayTier.toPuppyMoodOrNull()
    var previewMoodName by rememberSaveable { mutableStateOf<String?>(null) }
    var moodReplayKey by remember { mutableIntStateOf(0) }
    val previewMood = previewMoodName?.let { name -> PuppyMood.entries.firstOrNull { it.name == name } }
    val activeMood = previewMood ?: yesterdayMood ?: PuppyMood.SMILE

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // 상단: 동반자 캐릭터 무대(코디 칸 제거로 넓고 깔끔하게), 5단계 표정 선택 바, 레벨/경험치 카드
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 8.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                // 계절 배경 나무·언덕 무대
                if (isActive) {
                    ItvCharacterSeasonalStageBackdrop(modifier = Modifier.fillMaxSize())
                }

                // 중앙 캐릭터 무대 (터치하면 현재 표정 모션 다시 재생)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(0.74f)
                        .fillMaxHeight(0.92f)
                        .padding(bottom = 4.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    EquippedPuppyMascot(
                        equippedItems = emptyMap(),
                        mood = activeMood,
                        replayKey = moodReplayKey,
                        showGroundShadow = true,
                        animateMood = isActive,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                moodReplayKey++
                            }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // 캐릭터와 경험치 사이: 5가지 표정 선택 바 (어제 캘린더 표정 표시 + 표정별 4초 모션 확인)
            PuppyMoodSelectorBar(
                selectedMood = activeMood,
                yesterdayMood = yesterdayMood,
                onSelectMood = { selected ->
                    previewMoodName = if (selected == yesterdayMood) null else selected.name
                    moodReplayKey++
                }
            )

            Spacer(Modifier.height(8.dp))

            // 캐릭터 레벨 및 경험치 게이지 (클릭 시 레벨별 칭호·프로필 테두리·보상 창 열기)
            val isDarkExp = LocalDarkTheme.current
            ItvTactileCard(
                shape = RoundedCornerShape(18.dp),
                containerColor = ItvCardSurface,
                borderColor = ItvInkBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 1.8.dp,
                shadowOffsetX = 1.5.dp,
                shadowOffsetY = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clickable(onClick = onOpenLevelRewards)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .itvSeasonalSignboardSurface(
                            accent = SeasonalSurfaceAccent.WIDE_BAR,
                            cornerRadius = 18.dp
                        )
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LevelProfileAvatar(
                        frame = levelPerks.equippedFrame,
                        size = 46.dp
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ItvGreen
                                ) {
                                    Text(
                                        text = "Lv.${userReward.currentLevel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                LevelTitleChip(
                                    emoji = levelPerks.equippedTitleMilestone.titleEmoji,
                                    title = levelPerks.equippedTitleMilestone.title,
                                    frame = levelPerks.equippedFrame,
                                    compact = true
                                )
                            }
                            Text(
                                text = "보상 ›",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ItvGreen
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "개껌 ${calendarSnapshot.streakShieldCount}/${levelPerks.maxDogChews}개 · 포인트 +${levelPerks.pointBonusPercent}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${userReward.currentLevelExp}/${userReward.nextLevelExpRequired} EXP",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = ItvGreen
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { userReward.progressPercent },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = ItvGreen,
                            trackColor = if (isDarkExp) Color(0xFF111814) else Color(0xFFE5DED2)
                        )
                    }
                }
            }
        }

        // 하단: 추후 추가될 동반자 캐릭터 슬롯 시트 (기존 코디 보관함 대체)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(238.dp),
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(2.dp, ItvInkBorder),
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // 헤더: 동반자 캐릭터 슬롯 + 보유 포인트 상점 바로가기
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "🐾 동반자 캐릭터",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = ItvGreen
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = ItvMint,
                            border = BorderStroke(1.dp, ItvLine)
                        ) {
                            Text(
                                text = "1 / 4",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ItvGreen,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = { onOpenAppShop(0) },
                        shape = RoundedCornerShape(12.dp),
                        color = ItvMint.copy(alpha = 0.7f),
                        border = BorderStroke(1.2.dp, ItvGreen)
                    ) {
                        Text(
                            text = "🪙 ${userReward.currentPoints} P · 상점 ▸",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ItvGreen,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                HorizontalDivider(color = ItvLine.copy(alpha = 0.6f))

                // 2 x 2 동반자 캐릭터 슬롯 (기본 강아지 + 추후 ITV Plus로 확장될 캐릭터 슬롯)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompanionCharacterSlotCard(
                            name = "다정한 강아지",
                            subtitle = "기본 파트너",
                            badgeText = "함께하는 중",
                            isEquipped = true,
                            isLocked = false,
                            emoji = null,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            onClick = {
                                moodReplayKey++
                            }
                        )
                        CompanionCharacterSlotCard(
                            name = "나른한 고양이",
                            subtitle = "ITV Plus 예정",
                            badgeText = "준비 중",
                            isEquipped = false,
                            isLocked = true,
                            emoji = "🐱",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            onClick = { showCompanionPlusDialog = true }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompanionCharacterSlotCard(
                            name = "숲속 여우",
                            subtitle = "ITV Plus 예정",
                            badgeText = "준비 중",
                            isEquipped = false,
                            isLocked = true,
                            emoji = "🦊",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            onClick = { showCompanionPlusDialog = true }
                        )
                        CompanionCharacterSlotCard(
                            name = "달빛 토끼",
                            subtitle = "ITV Plus 예정",
                            badgeText = "준비 중",
                            isEquipped = false,
                            isLocked = true,
                            emoji = "🐰",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            onClick = { showCompanionPlusDialog = true }
                        )
                    }
                    Text(
                        text = if (isPlusActive) {
                            "✦ ITV Plus 활성 중 · 새 동반자 캐릭터가 추가되면 바로 함께할 수 있어요!"
                        } else {
                            "앞으로 새로운 동반자 캐릭터들이 이곳 슬롯에 차근차근 추가될 예정이에요!"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (showCompanionPlusDialog) {
        com.example.itv.presentation.shop.ItvPlusBenefitsDialog(
            isPlusActive = isPlusActive,
            onDismiss = { showCompanionPlusDialog = false }
        )
    }
}

@Composable
private fun CompanionCharacterSlotCard(
    name: String,
    subtitle: String,
    badgeText: String,
    isEquipped: Boolean,
    isLocked: Boolean,
    emoji: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(15.dp),
        color = if (isEquipped) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else ItvInsetSurface,
        border = BorderStroke(
            width = if (isEquipped) 2.dp else 1.2.dp,
            color = if (isEquipped) ItvGreen else ItvLine
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (isEquipped) ItvCardSurface else MaterialTheme.colorScheme.surface)
                    .border(
                        width = 1.2.dp,
                        color = if (isEquipped) ItvGreen else ItvLine,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (emoji == null) {
                    PuppyFaceMascot(modifier = Modifier.size(30.dp))
                } else {
                    Text(
                        text = emoji,
                        fontSize = 18.sp,
                        modifier = Modifier.alpha(if (isLocked) 0.55f else 1f)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = name,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isLocked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isEquipped) ItvGreen else ItvCardSurface,
                        border = if (isEquipped) null else BorderStroke(0.8.dp, ItvLine)
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isEquipped) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    if (!isEquipped) {
                        Text(
                            text = subtitle,
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PuppyMoodSelectorBar(
    selectedMood: PuppyMood,
    yesterdayMood: PuppyMood?,
    onSelectMood: (PuppyMood) -> Unit
) {
    val isDark = LocalDarkTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PuppyMood.entries.forEach { mood ->
            val tier = mood.toHealthTier()
            val accent = stampInkColor(tier)
            val isSelected = mood == selectedMood
            val isYesterday = mood == yesterdayMood
            val surfaceBase = ItvCardSurface
            val bgColor = if (isSelected) {
                accent.copy(alpha = if (isDark) 0.24f else 0.14f).compositeOver(surfaceBase)
            } else {
                surfaceBase
            }
            val borderColor = when {
                isSelected -> accent
                isYesterday -> accent
                else -> ItvInkBorder
            }

            ItvTactileButton(
                onClick = { onSelectMood(mood) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                containerColor = bgColor,
                borderColor = borderColor,
                shadowColor = if (isSelected) accent else ItvInkShadow,
                borderWidth = if (isSelected) 1.8.dp else 1.3.dp,
                shadowOffsetX = 1.dp,
                shadowOffsetY = if (isSelected) 3.dp else 2.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (!isSelected) {
                                Modifier.itvSeasonalSignboardSurface(
                                    accent = SeasonalSurfaceAccent.COMPACT_PILL,
                                    cornerRadius = 14.dp
                                )
                            } else {
                                Modifier
                            }
                        )
                        .padding(vertical = 5.dp, horizontal = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        DailyHealthStampBadge(
                            tier = tier,
                            size = 22.dp
                        )
                        Text(
                            text = mood.label,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (isYesterday) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accent,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(end = 3.dp)
                        ) {
                            Text(
                                text = "어제",
                                fontSize = 7.sp,
                                lineHeight = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopTabIcon(color: Color) {
    Spacer(
        modifier = Modifier
            .size(26.dp)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val strokeWidth = 1.8.dp.toPx()
                val strokeStyle = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = strokeWidth,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round
                )
                // 상점 차양(어닝) + 본체 외곽선
                val awningPath = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.14f, h * 0.42f)
                    lineTo(w * 0.22f, h * 0.20f)
                    lineTo(w * 0.78f, h * 0.20f)
                    lineTo(w * 0.86f, h * 0.42f)
                    close()
                }
                val bodyPath = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.22f, h * 0.42f)
                    lineTo(w * 0.22f, h * 0.82f)
                    quadraticTo(w * 0.22f, h * 0.85f, w * 0.26f, h * 0.85f)
                    lineTo(w * 0.74f, h * 0.85f)
                    quadraticTo(w * 0.78f, h * 0.85f, w * 0.78f, h * 0.82f)
                    lineTo(w * 0.78f, h * 0.42f)
                }
                val windowPath = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.40f, h * 0.85f)
                    lineTo(w * 0.40f, h * 0.62f)
                    lineTo(w * 0.60f, h * 0.62f)
                    lineTo(w * 0.60f, h * 0.85f)
                }
                onDrawBehind {
                    drawPath(path = awningPath, color = color, style = strokeStyle)
                    drawPath(path = bodyPath, color = color, style = strokeStyle)
                    drawPath(path = windowPath, color = color, style = strokeStyle)
                    drawLine(
                        color = color,
                        start = Offset(w * 0.41f, h * 0.20f),
                        end = Offset(w * 0.38f, h * 0.42f),
                        strokeWidth = strokeWidth * 0.85f
                    )
                    drawLine(
                        color = color,
                        start = Offset(w * 0.59f, h * 0.20f),
                        end = Offset(w * 0.62f, h * 0.42f),
                        strokeWidth = strokeWidth * 0.85f
                    )
                }
            }
    )
}

@Composable
private fun HomeTabIcon(color: Color) {
    Spacer(
        modifier = Modifier
            .size(26.dp)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val strokeWidth = 1.8.dp.toPx()
                val strokeStyle = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = strokeWidth,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round
                )
                val roofPath = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.14f, h * 0.48f)
                    lineTo(w * 0.50f, h * 0.16f)
                    lineTo(w * 0.86f, h * 0.48f)
                }
                val houseBodyPath = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.24f, h * 0.43f)
                    lineTo(w * 0.24f, h * 0.82f)
                    quadraticTo(w * 0.24f, h * 0.85f, w * 0.28f, h * 0.85f)
                    lineTo(w * 0.72f, h * 0.85f)
                    quadraticTo(w * 0.76f, h * 0.85f, w * 0.76f, h * 0.82f)
                    lineTo(w * 0.76f, h * 0.43f)
                }
                val doorPath = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.42f, h * 0.85f)
                    lineTo(w * 0.42f, h * 0.63f)
                    quadraticTo(w * 0.50f, h * 0.57f, w * 0.58f, h * 0.63f)
                    lineTo(w * 0.58f, h * 0.85f)
                }
                onDrawBehind {
                    drawPath(path = roofPath, color = color, style = strokeStyle)
                    drawPath(path = houseBodyPath, color = color, style = strokeStyle)
                    drawPath(path = doorPath, color = color, style = strokeStyle)
                }
            }
    )
}

@Composable
private fun SleepTabIcon(color: Color) {
    Spacer(
        modifier = Modifier
            .size(26.dp)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val strokeWidth = 1.8.dp.toPx()
                val moonPath = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.56f, h * 0.15f)
                    cubicTo(
                        w * 0.24f, h * 0.18f,
                        w * 0.13f, h * 0.53f,
                        w * 0.34f, h * 0.75f
                    )
                    cubicTo(
                        w * 0.52f, h * 0.91f,
                        w * 0.81f, h * 0.83f,
                        w * 0.85f, h * 0.62f
                    )
                    cubicTo(
                        w * 0.65f, h * 0.68f,
                        w * 0.44f, h * 0.54f,
                        w * 0.46f, h * 0.33f
                    )
                    cubicTo(
                        w * 0.47f, h * 0.25f,
                        w * 0.51f, h * 0.19f,
                        w * 0.56f, h * 0.15f
                    )
                    close()
                }
                val strokeStyle = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = strokeWidth,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round
                )
                val s1x = w * 0.75f
                val s1y = h * 0.26f
                val s1r = w * 0.08f
                val star1HStart = Offset(s1x - s1r, s1y)
                val star1HEnd = Offset(s1x + s1r, s1y)
                val star1VStart = Offset(s1x, s1y - s1r)
                val star1VEnd = Offset(s1x, s1y + s1r)
                val star2Center = Offset(w * 0.67f, h * 0.43f)
                onDrawBehind {
                    drawPath(path = moonPath, color = color, style = strokeStyle)
                    drawLine(color, star1HStart, star1HEnd, strokeWidth * 0.85f)
                    drawLine(color, star1VStart, star1VEnd, strokeWidth * 0.85f)
                    drawCircle(color, radius = strokeWidth * 0.65f, center = star2Center)
                }
            }
    )
}


@Composable
private fun HomeSettingsDrawer(
    open: Boolean,
    onClose: () -> Unit,
    onOpenGoals: () -> Unit,
    onOpenAccountSettings: () -> Unit,
    onOpenCoachingSettings: () -> Unit,
    onOpenHomeWidgetGuide: () -> Unit,
    onOpenAppGuide: () -> Unit,
    onOpenSupportCenter: () -> Unit,
    onOpenAdminSupportCenter: () -> Unit
) {
    // Unmount the drawer & BoxWithConstraints completely once closed (zero idle subcomposition cost)
    val visibleState = remember { MutableTransitionState(open) }
    visibleState.targetState = open
    if (!visibleState.currentState && !visibleState.targetState) return

    val context = LocalContext.current
    val development = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    val appVersion = remember(context) { SupportInquiryStore.resolveAppVersionName(context) }
    val supportInquiries by SupportInquiryStore.inquiries.collectAsState()
    val unreadReplyCount = remember(supportInquiries) { supportInquiries.count { it.hasUnreadReply } }
    val isSupportAdmin by SupportInquiryStore.isAdmin.collectAsState()
    val hasHomeWidget = remember(open) {
        com.example.itv.infrastructure.widget.ItvWidgetUpdater.hasActiveWidgets(context)
    }

    LaunchedEffect(open) {
        if (open) {
            SupportInquiryStore.refreshAdminFlag()
        }
    }

    AnimatedVisibility(visibleState = visibleState, enter = fadeIn(tween(240)), exit = fadeOut(tween(240))) {
        Surface(Modifier.fillMaxSize().clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose
        ), color = Color.Black.copy(alpha = 0.18f)) {}
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        val panelWidth = minOf(maxWidth * 0.84f, 340.dp)
        AnimatedVisibility(visibleState = visibleState,
            enter = slideInHorizontally(tween(280)) { it },
            exit = slideOutHorizontally(tween(240)) { it }) {
            Surface(Modifier.width(panelWidth).fillMaxHeight(),
                shape = RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp),
                color = MaterialTheme.colorScheme.background, border = BorderStroke(2.dp, ItvInkBorder), shadowElevation = 8.dp) {
                Column(Modifier.fillMaxSize().clickable(
                    interactionSource = remember { MutableInteractionSource() }, indication = null
                ) {}.verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("설정", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold, color = ItvGreen)
                        TextButton(onClick = onClose) { Text("닫기", color = ItvGreen, fontWeight = FontWeight.Bold) }
                    }
                    HorizontalDivider(thickness = 1.5.dp, color = ItvInkBorder.copy(alpha = 0.35f))
                    DrawerSettingItem("계정 관리", "로그인 상태 확인, 소셜 연동, 계정 삭제") {
                        onClose()
                        onOpenAccountSettings()
                    }
                    DrawerSettingItem("코칭 설정", "개입 방식, 캐릭터 말투, 취침 케어 설정") {
                        onClose()
                        onOpenCoachingSettings()
                    }
                    val isDarkThemeActive = LocalDarkTheme.current
                    DrawerSettingItem(
                        if (isDarkThemeActive) "화면 테마: 다크 모드 (☀️)" else "화면 테마: 라이트 모드 (🌙)",
                        if (isDarkThemeActive) "현재 어두운 화면 사용 중 · 탭하여 라이트 모드로 전환" else "현재 밝은 화면 사용 중 · 탭하여 다크 모드로 전환"
                    ) {
                        UserThemeStore.toggleDarkMode(context)
                    }
                    DrawerSettingItem(
                        title = "🐾 홈 화면 위젯",
                        detail = "2×2 강아지 5단계 표정·스트릭 위젯 안내 및 바로 추가",
                        badgeText = if (hasHomeWidget) "사용 중" else "추천"
                    ) {
                        onClose()
                        onOpenHomeWidgetGuide()
                    }
                    if (com.example.itv.infrastructure.jev.JevFeature.available()) DrawerSettingItem("Jev 공동 테스트", "임계값·수동 요청·판단 기록·평가") {
                        onClose()
                        context.startActivity(Intent(context, com.example.itv.presentation.jev.JevTestActivity::class.java))
                    }
                    if (development || com.example.itv.infrastructure.jev.JevFeature.available()) {
                        DrawerSettingItem("초기 화면(온보딩) 테스트", "권한 안내 및 로그인 창 다시 확인 (기록 유지)") {
                            onClose()
                            val intent = Intent(context, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                putExtra(MainActivity.EXTRA_FORCE_ONBOARDING, true)
                            }
                            context.startActivity(intent)
                        }
                    }
                    DrawerSettingItem("목표 설정", "사용시간·취침·휴식 목표") { onClose(); onOpenGoals() }
                    DrawerSettingItem("권한", "수집 동의·접근성 및 필요한 권한 확인") {
                        onClose()
                        context.startActivity(Intent(context, PermissionSettingsActivity::class.java).putExtra("initial_page", 1).putExtra("permissions_only", true))
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(top = 4.dp),
                        thickness = 1.2.dp,
                        color = ItvInkBorder.copy(alpha = 0.28f)
                    )
                    Text(
                        text = "지원 및 안내",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    DrawerSettingItem(
                        title = "이용 가이드",
                        detail = "휴식 미션·자율 조절 보상·도장 안내 다시 보기"
                    ) {
                        onClose()
                        onOpenAppGuide()
                    }
                    DrawerSettingItem(
                        title = "고객센터",
                        detail = "자주 묻는 질문(FAQ) · 1:1 문의 · 내 문의 내역",
                        badgeText = if (unreadReplyCount > 0) "답변 $unreadReplyCount" else null
                    ) {
                        onClose()
                        onOpenSupportCenter()
                    }
                    if (isSupportAdmin) {
                        DrawerSettingItem(
                            title = "관리자 고객센터",
                            detail = "접수된 1:1 문의 조회 및 답변 관리",
                            badgeText = "ADMIN"
                        ) {
                            onClose()
                            onOpenAdminSupportCenter()
                        }
                    }
                    if (development && !isSupportAdmin) {
                        val currentUid = SupportFirestoreRepository.currentFirebaseUid()
                        if (!currentUid.isNullOrBlank()) {
                            TextButton(
                                onClick = {
                                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("Firebase UID", currentUid))
                                    Toast.makeText(context, "관리자 등록용 UID 복사됨: ${currentUid.take(12)}…", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "DEV · 관리자 등록용 UID 복사 (${currentUid.take(8)}…)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Text(
                        text = "ITV v$appVersion",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 6.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerSettingItem(
    title: String,
    detail: String,
    badgeText: String? = null,
    onClick: () -> Unit
) {
    ItvTactileButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        containerColor = ItvCardSurface,
        borderColor = ItvInkBorder,
        shadowColor = ItvInkShadow,
        borderWidth = 1.6.dp,
        shadowOffsetX = 1.5.dp,
        shadowOffsetY = 3.dp
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ItvGreen)
                    if (badgeText != null) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (badgeText == "ADMIN") ItvGreen else Color(0xFFC8433A)
                        ) {
                            Text(
                                text = badgeText,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }
                }
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = ItvGreen)
        }
    }
}

@Composable
private fun MailboxNavigationEffect(
    onOpenMailbox: () -> Unit,
) {
    val latestOnOpen by rememberUpdatedState(onOpenMailbox)
    val openMailboxNonce by MailboxNavigationBus.openMailboxNonce.collectAsState()
    LaunchedEffect(openMailboxNonce) {
        if (MailboxNavigationBus.consumeOpenMailboxRequest(openMailboxNonce)) {
            latestOnOpen()
        }
    }
}

@Composable
private fun CoachingChoiceNavigationEffect(
    onOpenChoiceSheet: () -> Unit,
) {
    val latestOnOpen by rememberUpdatedState(onOpenChoiceSheet)
    val openNonce by CoachingNotificationOfferBus.openChoiceSheetNonce.collectAsState()
    LaunchedEffect(openNonce) {
        if (CoachingNotificationOfferBus.consumeOpenChoiceSheetRequest(openNonce)) {
            latestOnOpen()
        }
    }
}

@Composable
private fun SleepSelectionNavigationEffect(
    onOpenSleepSelection: (String) -> Unit,
) {
    val latestOnOpen by rememberUpdatedState(onOpenSleepSelection)
    val req by SleepSelectionNavigationBus.request.collectAsState()
    LaunchedEffect(req.nonce) {
        val dateIso = req.wakeDateIso ?: return@LaunchedEffect
        if (SleepSelectionNavigationBus.consumeRequest(req.nonce)) {
            latestOnOpen(dateIso)
        }
    }
}

@Composable
private fun CoachingNotificationChoiceDialogHost(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val pendingOffer by CoachingNotificationOfferBus.pendingOffer.collectAsState()
    var choiceHandled by remember { mutableStateOf(false) }
    val offer = pendingOffer
    if (offer == null) {
        LaunchedEffect(choiceHandled) {
            if (!choiceHandled) {
                Toast.makeText(context, "이미 종료되었거나 만료된 알림 코칭이에요.", Toast.LENGTH_SHORT).show()
            }
            onDismiss()
        }
        return
    }
    if (offer.isBedtimeCare) {
        val bedtimeController = remember(context) { BedtimeCareController.getInstance(context) }
        var outcomeSubmitted by remember(offer.offerId) { mutableStateOf(false) }

        fun finishBedtimeOutcome(outcome: BedtimeChoiceOutcome) {
            if (outcomeSubmitted) return
            outcomeSubmitted = true
            choiceHandled = true
            CoachingMonitorService.submitBedtimeCareOutcome(context, offer.offerId, outcome)
        }

        DisposableEffect(offer.offerId) {
            onDispose {
                if (!outcomeSubmitted) {
                    bedtimeController.dismissCurrentDialog()
                    finishBedtimeOutcome(BedtimeChoiceOutcome.DISMISSED)
                }
            }
        }

        Dialog(
            onDismissRequest = {
                bedtimeController.dismissCurrentDialog()
                finishBedtimeOutcome(BedtimeChoiceOutcome.DISMISSED)
                onDismiss()
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnBackPress = true,
                dismissOnClickOutside = false,
            ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewCtx ->
                        FrameLayout(viewCtx).also { host ->
                            host.post {
                                if (!outcomeSubmitted && host.isAttachedToWindow) {
                                    bedtimeController.showBedtimeCareDialog(
                                        containerHost = host,
                                        bedtimePassedMinutes = offer.bedtimePassedMinutes,
                                        continuousMinutes = offer.continuousMinutes,
                                        jevProbabilityDiff = offer.jevProbabilityDiff,
                                        onOutcome = { outcome ->
                                            finishBedtimeOutcome(outcome)
                                        },
                                        onChoiceDone = {
                                            onDismiss()
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        }
        return
    }
    CoachingNotificationChoiceDialog(
        offer = offer,
        onSelectChoice = { choice ->
            choiceHandled = true
            CoachingMonitorService.submitNotificationChoice(context, offer.offerId, choice)
            val toastText = when (choice) {
                "쉬기" -> {
                    val restSec = offer.remainingRestSeconds?.takeIf { it > 0L } ?: offer.requiredRestSeconds
                    val guide = if (offer.recommendation.isFacedownRequired) {
                        "휴식 미션 시작! ${offer.prepareSeconds}초 안에 스마트폰을 엎어 화면을 끄고 ${restSec}초 쉬어주세요 🐾"
                    } else {
                        "휴식 미션 시작! ${offer.prepareSeconds}초 안에 화면을 끄고 ${restSec}초 쉬어주세요 🐾"
                    }
                    guide
                }
                "나중에" -> "알겠어요! 잠시 뒤에 다시 한 번 알려드릴게요."
                "계속하기" -> "이번 세션은 방해하지 않을게요. 눈이 피곤하면 잠깐 쉬어주세요."
                else -> null
            }
            if (toastText != null) {
                Toast.makeText(context, toastText, Toast.LENGTH_LONG).show()
            }
            onDismiss()
        },
    )
}

@Composable
private fun HomeMailboxTopBarButton(
    onClick: () -> Unit,
) {
    val isDark = LocalDarkTheme.current
    val letters by WeeklyMailboxStore.letters.collectAsState()
    val walkPostcards by WalkPostcardStore.postcards.collectAsState()
    val surveyState by UserSurveyStore.state.collectAsState()
    val unreadCount = remember(letters, walkPostcards, surveyState.hasUnreadNotice) {
        letters.count { !it.isRead } +
            walkPostcards.count { !it.isRead } +
            if (surveyState.hasUnreadNotice) 1 else 0
    }

    Box(modifier = Modifier.size(60.dp)) {
        ItvTactileButton(
            onClick = onClick,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(16.dp),
            containerColor = ItvCardSurface,
            contentColor = ItvGreen,
            borderColor = if (unreadCount > 0) Color(0xFFC8433A) else ItvInkBorder,
            shadowColor = ItvInkShadow,
            borderWidth = 1.7.dp,
            shadowOffsetX = 1.5.dp,
            shadowOffsetY = 3.dp,
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .itvSeasonalSignboardSurface(
                        accent = SeasonalSurfaceAccent.SUBTLE_TILE,
                        cornerRadius = 16.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                MailboxHeaderIcon(
                    hasUnread = unreadCount > 0,
                    modifier = Modifier.size(30.dp),
                )
                Text(
                    "우편함",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (unreadCount > 0) {
                        if (isDark) Color(0xFFFF8A80) else Color(0xFFB7362D)
                    } else {
                        ItvGreen
                    },
                )
            }
        }
        if (unreadCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .size(20.dp)
                    .background(Color(0xFFC8433A), CircleShape)
                    .border(1.5.dp, ItvInkBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (unreadCount > 9) "9+" else unreadCount.toString(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun WeeklyMailboxDialogHost(
    onOpenSupportCenter: (SupportTab) -> Unit,
    onOpenSurvey: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val letters by WeeklyMailboxStore.letters.collectAsState()
    val walkPostcards by WalkPostcardStore.postcards.collectAsState()
    val totalWalkCount by WalkPostcardStore.totalWalkCount.collectAsState()
    val totalRestSeconds by WalkPostcardStore.totalRestSeconds.collectAsState()
    val surveyState by UserSurveyStore.state.collectAsState()
    LaunchedEffect(Unit) {
        UserSurveyStore.load(context)
        WalkPostcardStore.loadIfNeeded(context)
    }
    val notices = remember(surveyState) {
        listOf(UserSurveyStore.buildMailboxSurveyNotice(surveyState))
    }
    WeeklyMailboxDialog(
        letters = letters,
        notices = notices,
        walkPostcards = walkPostcards,
        totalWalkCount = totalWalkCount,
        totalRestSecondsForWalk = totalRestSeconds,
        onMarkAsRead = { letterId ->
            scope.launch {
                WeeklyMailboxStore.markAsRead(context, letterId)
            }
        },
        onMarkPostcardAsRead = { postcardId ->
            scope.launch {
                WalkPostcardStore.markAsRead(context, postcardId)
            }
        },
        onMarkNoticeAsRead = { noticeId ->
            if (noticeId == UserSurveySpec.NOTICE_ID) {
                UserSurveyStore.markNoticeRead(context)
            }
        },
        onNoticeAction = { notice ->
            if (notice.actionKey == "OPEN_SURVEY") {
                UserSurveyStore.markNoticeRead(context)
                onOpenSurvey()
            }
        },
        onOpenSupportCenter = onOpenSupportCenter,
        onDismiss = onDismiss,
    )
}

@Composable
private fun HomeFriendsTopBarButton(
    onClick: () -> Unit,
) {
    val isDark = LocalDarkTheme.current
    val socialState by FriendStreakRepository.state.collectAsState()
    val incomingCount = socialState.incomingRequests.size
    val receivedCheerCount = remember(socialState.friends) {
        socialState.friends.count { it.receivedNudgeToday != null }
    }
    val hasIncoming = incomingCount > 0
    val hasCheerOnly = !hasIncoming && receivedCheerCount > 0

    Box(modifier = Modifier.size(60.dp)) {
        ItvTactileButton(
            onClick = onClick,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(16.dp),
            containerColor = ItvCardSurface,
            contentColor = ItvGreen,
            borderColor = when {
                hasIncoming -> Color(0xFFC8433A)
                hasCheerOnly -> Color(0xFFE07A2F)
                else -> ItvInkBorder
            },
            shadowColor = ItvInkShadow,
            borderWidth = 1.7.dp,
            shadowOffsetX = 1.5.dp,
            shadowOffsetY = 3.dp,
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .itvSeasonalSignboardSurface(
                        accent = SeasonalSurfaceAccent.SUBTLE_TILE,
                        cornerRadius = 16.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val iconTint = when {
                    hasIncoming -> if (isDark) Color(0xFFFF8A80) else Color(0xFFB7362D)
                    hasCheerOnly -> if (isDark) Color(0xFFFFB870) else Color(0xFFC45B0E)
                    else -> ItvGreen
                }
                FriendsHeaderIcon(
                    tint = iconTint,
                    hasAlert = hasIncoming || hasCheerOnly,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    "친구",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = iconTint,
                )
            }
        }
        if (hasIncoming) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .size(20.dp)
                    .background(Color(0xFFC8433A), CircleShape)
                    .border(1.5.dp, ItvInkBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (incomingCount > 9) "9+" else incomingCount.toString(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        } else if (hasCheerOnly) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .size(20.dp)
                    .background(Color(0xFFE07A2F), CircleShape)
                    .border(1.5.dp, ItvInkBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "💌",
                    fontSize = 10.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun FriendInviteNavigationEffect(
    onOpenFriendsWithCode: (String) -> Unit,
    onPromptSignInForCode: (String) -> Unit,
) {
    val pendingCode by FriendInviteBus.pendingCode.collectAsState()
    val currentUser by AuthComposition.authRepository.currentUser.collectAsState()
    LaunchedEffect(pendingCode, currentUser?.uid, currentUser?.isAnonymous) {
        val code = pendingCode ?: return@LaunchedEffect
        FriendInviteBus.consume()
        if (currentUser != null && !currentUser!!.isAnonymous) {
            onOpenFriendsWithCode(code)
        } else {
            onPromptSignInForCode(code)
        }
    }
}

@Composable
private fun FriendBadgeAutoSyncEffect(
    syncTriggerVersion: Int,
) {
    val context = LocalContext.current
    val currentUser by AuthComposition.authRepository.currentUser.collectAsState()
    LaunchedEffect(currentUser?.uid, currentUser?.isAnonymous, syncTriggerVersion) {
        val user = currentUser
        if (user == null || user.isAnonymous) {
            FriendStreakRepository.reset()
            return@LaunchedEffect
        }
        if (!FriendActivitySharePrefs.shouldAutoSyncOnAppStart(context, user.uid)) {
            return@LaunchedEffect
        }
        delay(2_200L)
        FriendStreakRepository.syncFromLocalStores(
            context = context,
            currentUser = user,
            forceRefresh = false
        )
    }
}

@Composable
private fun FriendTogetherDialogHost(
    initialTab: Int,
    prefilledInviteCode: String?,
    onOpenAccountSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUser by AuthComposition.authRepository.currentUser.collectAsState()
    val socialState by FriendStreakRepository.state.collectAsState()
    FriendTogetherDialog(
        socialState = socialState,
        currentUser = currentUser,
        initialTab = initialTab,
        prefilledInviteCode = prefilledInviteCode,
        onOpenAccountSettings = onOpenAccountSettings,
        onRefresh = {
            scope.launch {
                FriendStreakRepository.syncFromLocalStores(
                    context = context,
                    currentUser = currentUser,
                    forceRefresh = true
                )
            }
        },
        onDismiss = onDismiss,
    )
}


