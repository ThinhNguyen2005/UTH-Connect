package com.giathinh.uthconnect.presentation.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.model.UtilityModuleId
import com.giathinh.uthconnect.presentation.announcement.AnnouncementDetailDestination
import com.giathinh.uthconnect.presentation.announcement.announcementGraph
import com.giathinh.uthconnect.presentation.attendance.attendanceGraph
import com.giathinh.uthconnect.presentation.auth.AuthRoute
import com.giathinh.uthconnect.presentation.books.navigation.BooksDestination
import com.giathinh.uthconnect.presentation.books.navigation.booksGraph
import com.giathinh.uthconnect.presentation.eventdetail.EventDetailDestination
import com.giathinh.uthconnect.presentation.eventdetail.eventDetailGraph
import com.giathinh.uthconnect.presentation.events.EventsDestination
import com.giathinh.uthconnect.presentation.events.eventsGraph
import com.giathinh.uthconnect.presentation.home.CampusAnnouncementsRoute
import com.giathinh.uthconnect.presentation.home.HomeRoute
import com.giathinh.uthconnect.presentation.housing.HousingDestination
import com.giathinh.uthconnect.presentation.housing.HousingDetailDestination
import com.giathinh.uthconnect.presentation.housing.housingGraph
import com.giathinh.uthconnect.presentation.incidents.IncidentsDestination
import com.giathinh.uthconnect.presentation.incidents.incidentsGraph
import com.giathinh.uthconnect.presentation.lostfound.LostFoundDestination
import com.giathinh.uthconnect.presentation.lostfound.LostFoundDetailDestination
import com.giathinh.uthconnect.presentation.lostfound.lostFoundGraph
import com.giathinh.uthconnect.presentation.notification.NotificationBadgeViewModel
import com.giathinh.uthconnect.presentation.notification.NotificationDestination
import com.giathinh.uthconnect.presentation.notification.notificationGraph
import com.giathinh.uthconnect.presentation.profile.ProfileRoute
import com.giathinh.uthconnect.presentation.publishannouncement.PublishAnnouncementRoute
import com.giathinh.uthconnect.presentation.reels.ReelsRoute
import com.giathinh.uthconnect.presentation.reels.ReelsWarmupViewModel
import com.giathinh.uthconnect.presentation.rideshare.CreateRidePostDestination
import com.giathinh.uthconnect.presentation.rideshare.MyRideActivityDestination
import com.giathinh.uthconnect.presentation.rideshare.RideAlerts
import com.giathinh.uthconnect.presentation.rideshare.RideMatchDestination
import com.giathinh.uthconnect.presentation.rideshare.RideShareDestination
import com.giathinh.uthconnect.presentation.rideshare.RideTrackingDestination
import com.giathinh.uthconnect.presentation.rideshare.rideShareGraph
import com.giathinh.uthconnect.presentation.scanner.ScannerDestination
import com.giathinh.uthconnect.presentation.scanner.scannerGraph
import com.giathinh.uthconnect.presentation.schedule.ScheduleRoute
import com.giathinh.uthconnect.presentation.studentassistant.StudentAssistantDestination
import com.giathinh.uthconnect.presentation.studentassistant.StudentAssistantFloatingBubble
import com.giathinh.uthconnect.presentation.studentassistant.rememberAssistantBubblePlacement
import com.giathinh.uthconnect.presentation.studentassistant.studentAssistantScreen
import com.giathinh.uthconnect.presentation.tickets.TicketQrDestination
import com.giathinh.uthconnect.presentation.tickets.TicketsDestination
import com.giathinh.uthconnect.presentation.tickets.ticketsGraph
import com.giathinh.uthconnect.presentation.utilities.SettingsRoute
import com.giathinh.uthconnect.presentation.utilities.UtilitiesRoute
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * Cửa vào app: các tab chỉ mở sau khi xác thực demo.
 *
 * Phần đăng nhập nằm trong [AuthRoute] và phần đã đăng nhập nằm trong [SignedInUthApp], nên
 * khung điều hướng không phải biết gì về form đăng nhập, và ngược lại.
 */
@Composable
fun UthApp(
    analyticsTracker: AnalyticsTracker,
    studentAssistantEnabled: Boolean = false,
    pushNotificationId: String? = null,
    onAuthRestoringChanged: (Boolean) -> Unit = {},
    showAuthRestoringIndicator: Boolean = true,
    onPushNavigationHandled: (String) -> Unit = {},
) {
    val screenReporter = remember(analyticsTracker) {
        AnalyticsScreenReporter(analyticsTracker::trackScreen)
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    LaunchedEffect(screenReporter, lifecycleState) {
        if (lifecycleState == Lifecycle.State.RESUMED) {
            withFrameNanos { }
            screenReporter.onResumed()
        } else {
            screenReporter.onPaused()
        }
    }
    val reelsVisible = remember { mutableStateOf(false) }
    AuthRoute(
        backgroundPaused = reelsVisible.value,
        onScreen = screenReporter::report,
        onRestoringChanged = onAuthRestoringChanged,
        showRestoringIndicator = showAuthRestoringIndicator,
        signedInContent = {
            SignedInUthApp(
                onReelsVisibility = { reelsVisible.value = it },
                screenReporter = screenReporter,
                studentAssistantEnabled = studentAssistantEnabled,
                pushNotificationId = pushNotificationId,
                onPushNavigationHandled = onPushNavigationHandled,
            )
        },
    )
}

/**
 * Khung điều hướng tổng: [UthBottomBar] + [NavHost] cho 5 tab cấp 1 và các graph con.
 *
 * Trạng thái tab đang chọn lấy từ `currentBackStackEntry`, không nhân bản sang
 * biến riêng — tránh lệch khi quay lại bằng nút hệ thống.
 *
 * `selectedDestination == null` = đang ở màn hình con (ví dụ Chi tiết thông báo): thanh tab bị
 * ẩn, vì màn hình con có thanh trên riêng và không có tab nào đang được chọn.
 *
 * File không còn giữ vai trò DI: trước đây nó cấp `AppContainer` cho cả cây,
 * nay Hilt lo việc đó qua `@AndroidEntryPoint` trên `MainActivity`.
 */
@Composable
private fun SignedInUthApp(
    onReelsVisibility: (Boolean) -> Unit,
    screenReporter: AnalyticsScreenReporter,
    studentAssistantEnabled: Boolean = false,
    navController: NavHostController = rememberNavController(),
    pushNotificationId: String? = null,
    onPushNavigationHandled: (String) -> Unit = {},
) {
    val badgeViewModel: NotificationBadgeViewModel = hiltViewModel()
    val reelsWarmupViewModel: ReelsWarmupViewModel = hiltViewModel()
    val unreadNotificationCount by badgeViewModel.unreadCount.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val hostLifecycleState by lifecycle.currentStateAsState()
    val isHostResumed = hostLifecycleState == Lifecycle.State.RESUMED
    val badgeUserId by badgeViewModel.userIds.collectAsStateWithLifecycle()
    badgeUserId?.let { RideAlerts(it, navController) }
    LaunchedEffect(reelsWarmupViewModel, badgeUserId) {
        reelsWarmupViewModel.warmUpIfNeeded(badgeUserId)
    }
    LaunchedEffect(badgeViewModel, badgeUserId, lifecycle) {
        badgeViewModel.onSignedInUserChanged()
        badgeUserId?.let { activeUserId ->
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                badgeViewModel.observeUnreadCount(activeUserId)
            }
        }
    }
    DisposableEffect(badgeViewModel, reelsWarmupViewModel) {
        onDispose {
            badgeViewModel.onSignedInSessionEnded()
            reelsWarmupViewModel.onSignedInSessionEnded()
        }
    }
    DisposableEffect(navController) {
        val listener = NavController.OnDestinationChangedListener { _, destination, _ ->
            destination.rootAnalyticsScreen()?.let(screenReporter::report)
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose {
            navController.removeOnDestinationChangedListener(listener)
        }
    }

    LaunchedEffect(pushNotificationId) {
        pushNotificationId?.let { id ->
            navController.navigate(NotificationDestination(notificationId = id))
            onPushNavigationHandled(id)
        }
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val selectedDestination = UthDestination.from(backStackEntry?.destination)
    val drawsEdgeToEdgeHeader = backStackEntry?.destination?.let { destination ->
        destination.hasRoute<HousingDestination>() ||
            destination.hasRoute<HousingDetailDestination>() ||
            destination.hasRoute<BooksDestination>() ||
            destination.hasRoute<IncidentsDestination>() ||
            destination.hasRoute<LostFoundDestination>() ||
            destination.hasRoute<LostFoundDetailDestination>() ||
            destination.hasRoute<EventsDestination>() ||
            destination.hasRoute<EventDetailDestination>() ||
            destination.hasRoute<TicketsDestination>() ||
            destination.hasRoute<TicketQrDestination>() ||
            destination.hasRoute<ScheduleDestination>() ||
            destination.hasRoute<NotificationDestination>() ||
            destination.hasRoute<SettingsDestination>() ||
            destination.hasRoute<UtilitiesDestination>() ||
            destination.hasRoute<ProfileDestination>() ||
            destination.hasRoute<StudentAssistantDestination>() ||
            destination.hasRoute<RideShareDestination>() ||
            destination.hasRoute<CreateRidePostDestination>() ||
            destination.hasRoute<RideTrackingDestination>() ||
            destination.hasRoute<RideMatchDestination>() ||
            destination.hasRoute<MyRideActivityDestination>()
    } == true
    val showBottomBar = selectedDestination != null && selectedDestination != UthDestination.SCANNER
    val largeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
    val useFrostedOverlay = showBottomBar && !largeText
    val isImmersiveReels = selectedDestination == UthDestination.REELS
    DisposableEffect(isImmersiveReels) {
        onReelsVisibility(isImmersiveReels)
        onDispose { onReelsVisibility(false) }
    }
    val systemBarBackdrop = animateColorAsState(
        targetValue = if (isImmersiveReels) Color.Black else Color.Transparent,
        animationSpec = tween(UthDimens.Motion.RouteFadeMillis),
        label = "ReelsSystemBarBackdrop",
    )
    var assistantBubblePlacement by rememberAssistantBubblePlacement()
    val showAssistantBubble = studentAssistantEnabled && showBottomBar && !isImmersiveReels
    val openStudentAssistant: () -> Unit = {
        if (studentAssistantEnabled) {
            navController.navigate(StudentAssistantDestination) { launchSingleTop = true }
        }
    }
    // Hardware-accelerated WebView video renders black inside GraphicsLayer.record,
    // so bypass backdrop recording while Reels is active.
    val view = LocalView.current
    val recordBackdrop = useFrostedOverlay && !isImmersiveReels &&
        view.isHardwareAccelerated && !LocalInspectionMode.current
    val isLightTheme = UthTheme.extendedColors.isLight
    DisposableEffect(view, isImmersiveReels, isLightTheme) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val useLightSystemBars = isLightTheme && !isImmersiveReels
        if (controller != null) {
            controller.isAppearanceLightStatusBars = useLightSystemBars
            controller.isAppearanceLightNavigationBars = useLightSystemBars
        }
        onDispose {
            if (isImmersiveReels && controller != null) {
                controller.isAppearanceLightStatusBars = isLightTheme
                controller.isAppearanceLightNavigationBars = isLightTheme
            }
        }
    }
    val backdropLayer = rememberLayerBackdrop()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomBarContentPadding = if (useFrostedOverlay) {
        UthDimens.Size.BottomBarGlassClearance + navBarBottom
    } else {
        0.dp
    }
    val assistantBubbleBottomClearance = if (useFrostedOverlay) {
        UthDimens.Size.BottomBarGlassHeight + UthDimens.Size.BottomBarGlassBottomMargin + navBarBottom
    } else {
        navBarBottom
    }

    val navigateToTab: (UthDestination) -> Unit = remember(navController) {
        { destination ->
            val liveTab = UthDestination.from(navController.currentDestination)
            if (destination == UthDestination.SCANNER) {
                navController.navigate(ScannerDestination) { launchSingleTop = true }
            } else if (destination != liveTab) {
                navController.navigate(destination.route) {
                    // Tab cấp 1: lưu/trả trạng thái riêng từng tab, không xếp chồng bản sao.
                    popUpTo(UthDestination.start.route) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
    }

    val navHostSlot = remember(navController, screenReporter, badgeViewModel, navigateToTab) {
        movableContentOf<NavHostSlotParams> { params ->
            UthNavHost(
                navController = navController,
                screenReporter = screenReporter,
                unreadNotificationCount = params.unreadCount,
                isReelsSelected = params.reelsSelected,
                isHostResumed = params.hostResumed,
                onHomeResumed = badgeViewModel::refresh,
                onNavigateToTab = navigateToTab,
                studentAssistantEnabled = params.studentAssistantEnabled,
                modifier = params.modifier,
            )
        }
    }
    CompositionLocalProvider(
        LocalUthBottomBarPadding provides bottomBarContentPadding,
        LocalContentColor provides MaterialTheme.colorScheme.onBackground,
    ) {
        if (showBottomBar && largeText) {
            val scaffoldInsets = if (drawsEdgeToEdgeHeader) {
                WindowInsets(0)
            } else {
                ScaffoldDefaults.contentWindowInsets
            }
            Scaffold(
                modifier = Modifier.drawBehind { drawRect(systemBarBackdrop.value) },
                containerColor = Color.Transparent,
                contentWindowInsets = scaffoldInsets,
                bottomBar = {
                    val renderBottomBar: @Composable () -> Unit = {
                        UthFrostedBottomBar(
                            selected = selectedDestination,
                            onSelect = navigateToTab,
                        )
                    }
                    renderBottomBar()
                },
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize()) {
                    navHostSlot(
                        NavHostSlotParams(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .consumeWindowInsets(innerPadding),
                            unreadCount = unreadNotificationCount,
                            reelsSelected = isImmersiveReels,
                            hostResumed = isHostResumed,
                            studentAssistantEnabled = studentAssistantEnabled,
                        ),
                    )
                    if (showAssistantBubble) {
                        StudentAssistantFloatingBubble(
                            placement = assistantBubblePlacement,
                            onPlacementChange = { assistantBubblePlacement = it },
                            onClick = openStudentAssistant,
                            bottomClearance = innerPadding.calculateBottomPadding(),
                        )
                    }
                }
            }
        } else {
            val contentModifier = when {
                drawsEdgeToEdgeHeader -> Modifier.fillMaxSize()
                useFrostedOverlay -> Modifier.fillMaxSize().statusBarsPadding()
                else -> Modifier.fillMaxSize().systemBarsPadding()
            }
            Box(
                modifier = Modifier.fillMaxSize().drawBehind { drawRect(systemBarBackdrop.value) },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (recordBackdrop) {
                                Modifier.layerBackdrop(backdropLayer)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    navHostSlot(
                        NavHostSlotParams(
                            modifier = contentModifier,
                            unreadCount = unreadNotificationCount,
                            reelsSelected = isImmersiveReels,
                            hostResumed = isHostResumed,
                            studentAssistantEnabled = studentAssistantEnabled,
                        ),
                    )
                }

                if (useFrostedOverlay) {
                    val dockModifier = Modifier.align(Alignment.BottomCenter)
                    UthFrostedBottomBar(
                        selected = selectedDestination,
                        onSelect = navigateToTab,
                        backdrop = if (recordBackdrop) backdropLayer else null,
                        modifier = dockModifier,
                    )
                }

                if (showAssistantBubble) {
                    StudentAssistantFloatingBubble(
                        placement = assistantBubblePlacement,
                        onPlacementChange = { assistantBubblePlacement = it },
                        onClick = openStudentAssistant,
                        bottomClearance = assistantBubbleBottomClearance,
                    )
                }
            }
        }
    }
}

@Composable
private fun UthNavHost(
    navController: NavHostController,
    screenReporter: AnalyticsScreenReporter,
    unreadNotificationCount: Int,
    isReelsSelected: Boolean,
    isHostResumed: Boolean,
    onHomeResumed: () -> Unit,
    onNavigateToTab: (UthDestination) -> Unit,
    studentAssistantEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = UthDestination.start.route,
        modifier = modifier,
        enterTransition = uthNavEnterTransition(),
        exitTransition = uthNavExitTransition(),
        popEnterTransition = uthNavPopEnterTransition(),
        popExitTransition = uthNavPopExitTransition(),
    ) {
        // Route type-safe: mỗi tab là một @Serializable object (xem UthDestination.kt).
        // Tab nào có state holder thì gọi `<Module>Route()` (nối ViewModel với Screen);
        // ba tab còn lại chưa có dữ liệu nên đang gọi thẳng Screen stateless.
        // Screen không được tự cầm repository (README mục 5.2); ViewModel do Hilt cung cấp.
        composable<HomeDestination> {
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME, onEvent = onHomeResumed)
            HomeRoute(
                onTrack = { navController.navigate(RideTrackingDestination(it)) },
                unreadNotificationCount = unreadNotificationCount,
                onOpenAnnouncement = { announcementId ->
                    navController.navigate(AnnouncementDetailDestination(announcementId))
                },
                onOpenArchive = { navController.navigate(CampusAnnouncementsDestination) { launchSingleTop = true } },
                onOpenNotifications = {
                    navController.navigate(NotificationDestination()) { launchSingleTop = true }
                },
                onOpenEvent = { eventId ->
                    navController.navigate(EventDetailDestination(eventId))
                },
                onOpenAllEvents = {
                    navController.navigate(EventsDestination)
                },
                onOpenHousingDetail = { listingId ->
                    navController.navigate(HousingDetailDestination(listingId = listingId))
                },
                onOpenAllHousing = {
                    navController.navigate(HousingDestination)
                },
                onOpenBookDetail = {
                    navController.navigate(BooksDestination)
                },
                onOpenAllBooks = {
                    navController.navigate(BooksDestination)
                },
                onOpenLostFoundDetail = { listingId ->
                    navController.navigate(LostFoundDetailDestination(listingId = listingId))
                },
                onOpenAllLostFound = {
                    navController.navigate(LostFoundDestination)
                },
                onOpenAllUtilities = {
                    onNavigateToTab(UthDestination.UTILITIES)
                },
                onOpenTickets = {
                    navController.navigate(TicketsDestination)
                },
                onOpenScanner = {
                    navController.navigate(ScannerDestination) { launchSingleTop = true }
                },
                onOpenPublishAnnouncement = {
                    navController.navigate(PublishAnnouncementDestination)
                },
            )
        }
        composable<ReelsDestination> {
            ReelsRoute(
                isTabActive = isReelsSelected,
                isHostResumed = isHostResumed,
            )
        }
        composable<ScheduleDestination> {
            ScheduleRoute(
                onOpenEventDetail = { eventId -> navController.navigate(EventDetailDestination(eventId)) },
                onBack = { navController.popBackStack() },
            )
        }
        composable<UtilitiesDestination> {
            UtilitiesRoute(
                onScreen = screenReporter::report,
                onNavigateToTickets = { navController.navigate(TicketsDestination) },
                onNavigateToSchedule = { navController.navigate(ScheduleDestination) },
                onOpenModule = { module ->
                    when (module) {
                        UtilityModuleId.LOST_FOUND -> navController.navigate(LostFoundDestination)

                        UtilityModuleId.EVENTS -> navController.navigate(EventsDestination)

                        UtilityModuleId.BOOKS -> navController.navigate(BooksDestination)

                        UtilityModuleId.HOUSING -> navController.navigate(HousingDestination)

                        UtilityModuleId.PUBLISH_ANNOUNCEMENT -> navController.navigate(PublishAnnouncementDestination)

                        UtilityModuleId.INCIDENTS -> navController.navigate(IncidentsDestination)

                        UtilityModuleId.RIDE_SHARE -> navController.navigate(RideShareDestination())

                        // Module chưa có graph riêng thì ở lại lưới Tiện ích với badge giai đoạn;
                        // graph của nó do branch feature của module đó thêm (docs/GIT_WORKFLOW.md mục 4).
                        else -> Unit
                    }
                },
            )
        }
        studentAssistantScreen(navController, studentAssistantEnabled)
        composable<SettingsDestination> {
            SettingsRoute(onBack = { navController.popBackStack() })
        }
        composable<PublishAnnouncementDestination> {
            PublishAnnouncementRoute(onBack = { navController.popBackStack() })
        }
        composable<ProfileDestination> {
            // Vé chuyển từ tab đáy vào tab Cá nhân (docs/Design.md mục 8.2).
            ProfileRoute(onOpenTickets = { navController.navigate(TicketsDestination) })
        }
        attendanceGraph(navController)
        ticketsGraph(navController)
        scannerGraph(navController)
        eventsGraph(navController)
        eventDetailGraph(navController)

        notificationGraph(navController)
        composable<CampusAnnouncementsDestination> { entry ->
            CampusAnnouncementsRoute(
                onOpen = { navController.navigate(AnnouncementDetailDestination(it)) },
                onBack = { navController.popBackStack() },
                results = entry.savedStateHandle,
            )
        }
        announcementGraph(navController)
        lostFoundGraph(navController)
        booksGraph(navController)
        housingGraph(navController)
        incidentsGraph(navController)
        rideShareGraph(
            navController = navController,
            onNavigateToVerification = { navController.navigate(ProfileDestination) },
        )
    }
}

private data class NavHostSlotParams(
    val modifier: Modifier,
    val unreadCount: Int,
    val reelsSelected: Boolean,
    val hostResumed: Boolean,
    val studentAssistantEnabled: Boolean,
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
