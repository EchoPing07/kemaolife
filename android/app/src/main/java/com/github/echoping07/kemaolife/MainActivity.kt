package com.github.echoping07.kemaolife

import android.Manifest
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import com.github.echoping07.kemaolife.data.ElectricityNotifier
import com.github.echoping07.kemaolife.data.ThemeSettings
import com.github.echoping07.kemaolife.data.UpdateNotifier
import com.github.echoping07.kemaolife.data.isDarkTheme
import com.github.echoping07.kemaolife.ui.AcademicScreen
import com.github.echoping07.kemaolife.ui.AppBackStackOps
import com.github.echoping07.kemaolife.ui.AppDestination
import com.github.echoping07.kemaolife.ui.AppNavTransitions
import com.github.echoping07.kemaolife.ui.AppOpenGate
import com.github.echoping07.kemaolife.ui.AppState
import com.github.echoping07.kemaolife.ui.AppViewModel
import com.github.echoping07.kemaolife.ui.ClassroomScreen
import com.github.echoping07.kemaolife.ui.DockedNavBar
import com.github.echoping07.kemaolife.ui.DockedNavBarMetrics
import com.github.echoping07.kemaolife.ui.FloatingNavBar
import com.github.echoping07.kemaolife.ui.FloatingNavBarMetrics
import com.github.echoping07.kemaolife.ui.FloatingNavItemData
import com.github.echoping07.kemaolife.ui.GradesScreen
import com.github.echoping07.kemaolife.ui.LibraryScreen
import com.github.echoping07.kemaolife.ui.LocalAnimationsEnabled
import com.github.echoping07.kemaolife.ui.MoreScreen
import com.github.echoping07.kemaolife.ui.PageBottomPadding
import com.github.echoping07.kemaolife.ui.ProbeSheet
import com.github.echoping07.kemaolife.ui.RELEASES_URL
import com.github.echoping07.kemaolife.ui.SettingsChildScreen
import com.github.echoping07.kemaolife.ui.SettingsOverviewScreen
import com.github.echoping07.kemaolife.ui.SettingsPage
import com.github.echoping07.kemaolife.ui.TabIcons
import com.github.echoping07.kemaolife.ui.TenSkillsScreen
import com.github.echoping07.kemaolife.ui.TimetableScreen
import com.github.echoping07.kemaolife.ui.UpdateCheckSheet
import com.github.echoping07.kemaolife.ui.XiaomiPredictiveBackFix
import com.github.echoping07.kemaolife.ui.animationsEnabled
import com.github.echoping07.kemaolife.ui.openExternalLink
import com.github.echoping07.kemaolife.ui.readAnimationsEnabled
import com.github.echoping07.kemaolife.ui.rememberAppBackStack
import com.github.echoping07.kemaolife.ui.theme.KemaolifeTheme

/** 单 Activity + Jetpack Navigation 3 返回栈；顶层四 Tab 与二级页共享整屏边到边与预测性返回。 */
class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()
    private val requestedTab = mutableStateOf<String?>(null)
    private val requestedOpenUpdate = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleNotificationIntent(intent)
        enableEdgeToEdge()
        // 小米 / 澎湃把只属于三键导航的白色对比度遮罩也画到手势提示线区域，
        // 无论悬浮底栏还是贴底导航栏都必须关掉遮罩，才能让页面内容或底栏色干净透出到底边（小米开发者平台 pId=1629）。
        // enableEdgeToEdge() 内部会把该开关置为 true，因此必须放在它之后。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent {
            val theme by viewModel.themeSettings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val dark = isDarkTheme(theme.themeMode, systemDark)
            // 按解析后的实际深浅色实时同步状态栏与导航栏图标外观，避免强制浅/深色时图标与底色同色；
            // enableEdgeToEdge 内部会重置对比度遮罩，必须在之后再次关闭 isNavigationBarContrastEnforced。
            DisposableEffect(dark) {
                val barStyle = if (dark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
                onDispose {}
            }
            // 仅在初始化与回到前台时读一次系统动画缩放，避免每次组合 / 滚动反复触发 Settings Binder IPC。
            var animationsEnabled by remember { mutableStateOf(readAnimationsEnabled(this@MainActivity)) }
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer =
                    LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            animationsEnabled = readAnimationsEnabled(this@MainActivity)
                        }
                    }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            CompositionLocalProvider(LocalAnimationsEnabled provides animationsEnabled) {
                KemaolifeTheme(
                    settings = theme,
                    darkTheme = systemDark,
                ) {
                    XiaomiPredictiveBackFix {
                        AppRoot(
                            viewModel = viewModel,
                            theme = theme,
                            requestedTab = requestedTab.value,
                            onConsumeRequestedTab = { requestedTab.value = null },
                            requestedOpenUpdate = requestedOpenUpdate.value,
                            onConsumeRequestedOpenUpdate = { requestedOpenUpdate.value = false },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val target = intent.getStringExtra(ElectricityNotifier.EXTRA_OPEN_TAB)
        if (target != null) {
            requestedTab.value = target
            intent.removeExtra(ElectricityNotifier.EXTRA_OPEN_TAB)
        }
        if (intent.getBooleanExtra(UpdateNotifier.EXTRA_OPEN_UPDATE, false)) {
            requestedOpenUpdate.value = true
            intent.removeExtra(UpdateNotifier.EXTRA_OPEN_UPDATE)
        }
    }

    companion object {
        const val TAB_TIMETABLE = "timetable"
    }
}

private enum class Tab { TIMETABLE, MORE, ACADEMIC, SETTINGS }

@Composable
private fun AppRoot(
    viewModel: AppViewModel,
    theme: ThemeSettings,
    requestedTab: String?,
    onConsumeRequestedTab: () -> Unit,
    requestedOpenUpdate: Boolean,
    onConsumeRequestedOpenUpdate: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.TIMETABLE) }
    val backStack = rememberAppBackStack()
    val snackbar = remember { SnackbarHostState() }
    val motionEnabled = animationsEnabled()
    val context = LocalContext.current

    // 点开低电费系统通知或桌面课表小组件：回到主容器并定位到对应 tab。
    LaunchedEffect(requestedTab) {
        val targetTab = when (requestedTab) {
            ElectricityNotifier.TAB_MORE -> Tab.MORE
            MainActivity.TAB_TIMETABLE -> Tab.TIMETABLE
            else -> null
        }
        if (targetTab != null) {
            while (backStack.size > 1) {
                AppBackStackOps.pop(backStack)
            }
            tab = targetTab
            onConsumeRequestedTab()
        }
    }

    // 点开新版本系统通知：直接在当前页面之上弹出更新弹层（优先用本地缓存秒开）。
    LaunchedEffect(requestedOpenUpdate) {
        if (requestedOpenUpdate) {
            viewModel.openUpdateCheck(useCacheFirst = true)
            onConsumeRequestedOpenUpdate()
        }
    }

    // 默认开启低电费通知与自动检查更新：Android 13+ 首次自动申请一次 POST_NOTIFICATIONS，避免反复打扰。
    val notificationPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) viewModel.onNotificationPermissionGranted()
        }
    LaunchedEffect(state.electricityAlertEnabled, state.autoUpdateCheckEnabled) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            (state.electricityAlertEnabled || state.autoUpdateCheckEnabled) &&
            !ElectricityNotifier.hasPermission(context) &&
            viewModel.shouldRequestNotificationPermissionOnLaunch()
        ) {
            viewModel.markNotificationPermissionAsked()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // 回到前台也算「每次打开」：首帧缓存由 ViewModel 构造函数同步给出，
    // 这里只负责触发那一轮无条件联网。注册 observer 时 Activity 可能已处于 RESUMED，
    // Lifecycle 会补发一次没有 ON_STOP 前缀的 ON_RESUME —— 它不是真实打开，
    // 更不能让自动查询撞上 Bridge 的未初始化拦截。Gate 用 remember 跨重组存活。
    val lifecycleOwner = LocalLifecycleOwner.current
    val gate = remember { AppOpenGate() }
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_STOP -> {
                        gate.onStop()
                    }

                    Lifecycle.Event.ON_RESUME -> {
                        if (gate.onResume()) {
                            viewModel.onAppOpened()
                        }
                        viewModel.onActivityResumedForUpdate()
                    }

                    else -> {
                        Unit
                    }
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.error) {
        state.error?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeError()
        }
    }

    // 设置页三个功能域详情页的「测试」都进同一个底部面板，避免各写一套展示。
    state.probe?.let { probe ->
        ProbeSheet(
            state = probe,
            onClose = viewModel::closeProbe,
            onRetry = { viewModel.runProbe(probe.target) },
        )
    }

    // 版本更新底部弹层：关于页手动检查与系统更新通知点击共用同一入口。
    state.updateCheck?.let { sheet ->
        UpdateCheckSheet(
            state = sheet,
            onDismiss = viewModel::closeUpdateCheck,
            onRetryCheck = { viewModel.openUpdateCheck(useCacheFirst = false) },
            onDownload = viewModel::startUpdateDownload,
            onInstall = viewModel::installDownloadedUpdate,
            onOpenReleases = { openExternalLink(context, RELEASES_URL) },
        )
    }

    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val navScrollClearance = FloatingNavBarMetrics.scrollClearance(theme.showBottomBarLabels) + navBottomInset
    val isOnHome = backStack.lastOrNull() == AppDestination.Home
    val snackbarBottomPadding =
        when {
            !isOnHome -> 16.dp
            theme.floatingBottomBar -> FloatingNavBarMetrics.reservedHeight(theme.showBottomBarLabels) + 8.dp
            else -> DockedNavBarMetrics.contentHeight(theme.showBottomBarLabels) + 8.dp
        }
    val onSelectTab: (Tab) -> Unit =
        remember(viewModel) {
            { next ->
                tab = next
                if (next == Tab.TIMETABLE) {
                    // 切回课表时按最小间隔补一次同步（打开 App 本身是特殊自动，不受限）。
                    viewModel.maybeAutoSync()
                }
            }
        }
    val onOpenSettings: (SettingsPage) -> Unit =
        remember(backStack) {
            { page -> AppBackStackOps.push(backStack, AppDestination.Settings(page)) }
        }
    val onOpenGrades: () -> Unit =
        remember(backStack) {
            { AppBackStackOps.push(backStack, AppDestination.Grades) }
        }
    val onOpenClassroom: () -> Unit =
        remember(backStack) {
            { AppBackStackOps.push(backStack, AppDestination.Classroom) }
        }
    val onOpenTenSkills: () -> Unit =
        remember(backStack) {
            { AppBackStackOps.push(backStack, AppDestination.TenSkills) }
        }
    val onOpenLibrary: () -> Unit =
        remember(backStack) {
            { AppBackStackOps.push(backStack, AppDestination.Library) }
        }
    val onBack: () -> Unit =
        remember(backStack) {
            { AppBackStackOps.pop(backStack) }
        }

    Scaffold(
        // 状态栏与导航栏 inset 由各页面自身消费，确保 NavDisplay 整屏转场与预测性返回不出现顶部横切线。
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbar,
                modifier =
                    Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                        .padding(bottom = snackbarBottomPadding),
            )
        },
    ) { _ ->
        // 外层铺底色：页面滑入滑出转场露出边缘时与主题底色一致，避免闪黑或闪白。
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface),
        ) {
            NavDisplay(
                backStack = backStack,
                onBack = onBack,
                transitionSpec = {
                    AppNavTransitions.forward(
                        initialKey = initialState.key,
                        targetKey = targetState.key,
                        motionEnabled = motionEnabled,
                    )
                },
                popTransitionSpec = {
                    AppNavTransitions.pop(
                        initialKey = initialState.key,
                        targetKey = targetState.key,
                        motionEnabled = motionEnabled,
                    )
                },
                predictivePopTransitionSpec = { _ ->
                    AppNavTransitions.predictivePop(
                        initialKey = initialState.key,
                        targetKey = targetState.key,
                        motionEnabled = motionEnabled,
                    )
                },
                entryProvider = { destination ->
                    NavEntry(key = destination, contentKey = destination.routeId) { key ->
                        when (key) {
                            AppDestination.Home -> {
                                HomeShell(
                                    tab = tab,
                                    theme = theme,
                                    state = state,
                                    viewModel = viewModel,
                                    navScrollClearance = navScrollClearance,
                                    motionEnabled = motionEnabled,
                                    onSelectTab = onSelectTab,
                                    onOpenGrades = onOpenGrades,
                                    onOpenClassroom = onOpenClassroom,
                                    onOpenTenSkills = onOpenTenSkills,
                                    onOpenLibrary = onOpenLibrary,
                                    onOpenSettings = onOpenSettings,
                                )
                            }

                            AppDestination.Grades -> {
                                GradesScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    onBack = onBack,
                                    onOpenEducationSettings = { onOpenSettings(SettingsPage.EDUCATION) },
                                )
                            }

                            AppDestination.Classroom -> {
                                ClassroomScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    onBack = onBack,
                                    onOpenEducationSettings = { onOpenSettings(SettingsPage.EDUCATION) },
                                )
                            }

                            AppDestination.TenSkills -> {
                                TenSkillsScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    onBack = onBack,
                                    onOpenEducationSettings = { onOpenSettings(SettingsPage.EDUCATION) },
                                )
                            }

                            AppDestination.Library -> {
                                LibraryScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    onBack = onBack,
                                    onOpenLibrarySettings = { onOpenSettings(SettingsPage.LIBRARY) },
                                )
                            }

                            is AppDestination.Settings -> {
                                SettingsChildScreen(
                                    page = key.page,
                                    state = state,
                                    viewModel = viewModel,
                                    onBack = onBack,
                                )
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            // 关闭「预测性返回手势」时由后注册的 BackHandler 接管系统返回：
            // 侧滑过程中不驱动 NavDisplay 跟手预览，松手确认后仍走常规 popTransitionSpec 退场。
            BackHandler(enabled = !theme.predictiveBackEnabled && backStack.size > 1) {
                onBack()
            }
        }
    }
}

@Composable
private fun HomeShell(
    tab: Tab,
    theme: ThemeSettings,
    state: AppState,
    viewModel: AppViewModel,
    navScrollClearance: Dp,
    motionEnabled: Boolean,
    onSelectTab: (Tab) -> Unit,
    onOpenGrades: () -> Unit,
    onOpenClassroom: () -> Unit,
    onOpenTenSkills: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSettings: (SettingsPage) -> Unit,
) {
    val timetableLabel = stringResource(R.string.tab_timetable)
    val moreLabel = stringResource(R.string.tab_more)
    val academicLabel = stringResource(R.string.tab_academic)
    val settingsLabel = stringResource(R.string.tab_settings)
    val navItems =
        remember(tab, timetableLabel, moreLabel, academicLabel, settingsLabel, onSelectTab) {
            listOf(
                FloatingNavItemData(
                    label = timetableLabel,
                    icon = TabIcons.Timetable,
                    selectedIcon = TabIcons.TimetableFilled,
                    selected = tab == Tab.TIMETABLE,
                    onClick = { onSelectTab(Tab.TIMETABLE) },
                ),
                FloatingNavItemData(
                    label = moreLabel,
                    icon = TabIcons.More,
                    selectedIcon = TabIcons.MoreFilled,
                    selected = tab == Tab.MORE,
                    onClick = { onSelectTab(Tab.MORE) },
                ),
                FloatingNavItemData(
                    label = academicLabel,
                    icon = TabIcons.Services,
                    selectedIcon = TabIcons.ServicesFilled,
                    selected = tab == Tab.ACADEMIC,
                    onClick = { onSelectTab(Tab.ACADEMIC) },
                ),
                FloatingNavItemData(
                    label = settingsLabel,
                    icon = TabIcons.Settings,
                    selectedIcon = TabIcons.SettingsFilled,
                    selected = tab == Tab.SETTINGS,
                    onClick = { onSelectTab(Tab.SETTINGS) },
                ),
            )
        }
    val onGoSettings = remember(onSelectTab) { { onSelectTab(Tab.SETTINGS) } }
    // 悬浮模式下内容滚至底栏后方，需要留出底栏与手势区高度；贴底模式下底栏独立占位，内容区按常规留白即可。
    val timetableBottomPadding = if (theme.floatingBottomBar) navScrollClearance else 16.dp
    val pageBottomPadding = if (theme.floatingBottomBar) navScrollClearance else PageBottomPadding

    // 保持内容区在组合树中的位置恒定，切换底栏形态时不重建各 Tab 及其滚动状态。
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
            ) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                        if (motionEnabled) {
                            // 平级 tab 要立刻响应：新旧页面同时进退，不等待淡出，也不叠加缩放。
                            (
                                fadeIn(tween(160)) +
                                    slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { direction * it / 18 }
                            ) togetherWith
                                (
                                    fadeOut(tween(160)) +
                                        slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { -direction * it / 28 }
                                )
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    label = "tabTransition",
                ) { currentTab ->
                    when (currentTab) {
                        Tab.TIMETABLE -> {
                            TimetableScreen(
                                state = state,
                                viewModel = viewModel,
                                bottomContentPadding = timetableBottomPadding,
                            )
                        }

                        Tab.MORE -> {
                            MoreScreen(
                                state = state,
                                viewModel = viewModel,
                                onGoSettings = onGoSettings,
                                bottomContentPadding = pageBottomPadding,
                            )
                        }

                        Tab.ACADEMIC -> {
                            AcademicScreen(
                                state = state,
                                viewModel = viewModel,
                                onOpenGrades = onOpenGrades,
                                onOpenClassroom = onOpenClassroom,
                                onOpenTenSkills = onOpenTenSkills,
                                onOpenLibrary = onOpenLibrary,
                                bottomContentPadding = pageBottomPadding,
                            )
                        }

                        Tab.SETTINGS -> {
                            SettingsOverviewScreen(
                                state = state,
                                viewModel = viewModel,
                                rootBottomPadding = pageBottomPadding,
                                onOpen = onOpenSettings,
                            )
                        }
                    }
                }
            }

            if (!theme.floatingBottomBar) {
                DockedNavBar(
                    items = navItems,
                    showLabels = theme.showBottomBarLabels,
                    motionEnabled = motionEnabled,
                )
            }
        }

        if (theme.floatingBottomBar) {
            FloatingNavBar(
                items = navItems,
                showLabels = theme.showBottomBarLabels,
                motionEnabled = motionEnabled,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
