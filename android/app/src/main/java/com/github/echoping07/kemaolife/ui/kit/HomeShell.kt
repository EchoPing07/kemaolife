package com.github.echoping07.kemaolife.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.data.BottomBarStyle
import com.github.echoping07.kemaolife.data.ThemeSettings
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.BottomBarMetrics
import com.github.echoping07.kemaolife.ui.DockedNavBar
import com.github.echoping07.kemaolife.ui.FloatingNavBar
import com.github.echoping07.kemaolife.ui.FloatingNavItemData
import com.github.echoping07.kemaolife.ui.PageBottomPadding
import com.github.echoping07.kemaolife.ui.theme.LocalMiuixBlurActive
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import com.github.echoping07.kemaolife.ui.theme.M3EChromeTheme
import com.github.echoping07.kemaolife.ui.theme.MiuixChromeTheme
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.LocalNavigationBarDisplayMode
import top.yukonga.miuix.kmp.basic.NavigationBar as MiuixNavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarDisplayMode
import top.yukonga.miuix.kmp.basic.NavigationBarItem as MiuixNavigationBarItem
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 复点当前已选中 Tab 时分发的回顶事件，各 Tab 页面通过 [LocalTabReselectEvent] 订阅。 */
@Immutable
internal data class TabReselectEvent(
    val tabIndex: Int = -1,
    val sequence: Long = 0L,
)

/** 顶层 4 Tab 复点回顶事件分发通道。 */
internal val LocalTabReselectEvent = compositionLocalOf { TabReselectEvent() }

/**
 * 顶层四 Tab 主壳（`HomeShell`）：
 * - 单一稳定 `Scaffold` 宿主：`HorizontalPager(userScrollEnabled = false, overscrollEffect = null)` +
 *   `SaveableStateHolder` 保持各 Tab 滚动状态、避免冷启动预触发非当前 Tab 副作用，并防止与课表周翻页冲突；
 * - 复点当前 Tab 分发 [TabReselectEvent] 驱动列表/课表平滑回顶；
 * - 底栏包裹独立轻量主题（`MiuixChromeTheme` / `M3EChromeTheme`），实现 2 风格 × 4 底栏无痕混搭，
 *   切换底栏样式时不移动内容子树位置；
 * - 混搭模式双层 `Backdrop` 隔离：只要底栏选用 Miuix 且 `blurActive == true`，内容区外层独立录制
 *   `shellBackdrop` 专供底栏采样，绝不与各页面顶栏的 `pageBackdrop` 混用。
 */
@Composable
internal fun HomeShell(
    selectedTabIndex: Int,
    items: List<FloatingNavItemData>,
    theme: ThemeSettings,
    motionEnabled: Boolean,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onReselectTab: ((Int) -> Unit)? = null,
    pageContent: @Composable (pageIndex: Int, timetableBottomPadding: Dp, pageBottomPadding: Dp) -> Unit,
) {
    if (items.isEmpty()) return
    val safeSelectedIndex = selectedTabIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeSelectedIndex,
        pageCount = { items.size },
    )
    val saveableStateHolder = rememberSaveableStateHolder()
    var reselectSeq by remember { mutableLongStateOf(0L) }
    var reselectEvent by remember { mutableStateOf(TabReselectEvent()) }

    LaunchedEffect(safeSelectedIndex) {
        if (pagerState.currentPage != safeSelectedIndex) {
            pagerState.scrollToPage(safeSelectedIndex)
        }
    }

    val handleTabClick: (Int) -> Unit = remember(safeSelectedIndex, onSelectTab, onReselectTab) {
        { index ->
            if (index == safeSelectedIndex) {
                reselectSeq += 1L
                reselectEvent = TabReselectEvent(tabIndex = index, sequence = reselectSeq)
                onReselectTab?.invoke(index)
            } else {
                onSelectTab(index)
            }
        }
    }

    val wiredItems = remember(items, safeSelectedIndex, handleTabClick) {
        items.mapIndexed { index, item ->
            item.copy(
                selected = index == safeSelectedIndex,
                onClick = { handleTabClick(index) },
            )
        }
    }

    val bottomBarStyle = theme.bottomBarStyle
    val isFloating = BottomBarMetrics.isFloating(bottomBarStyle)
    val surfaceColor = if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surface
    }

    val miuixBlurActive = LocalMiuixBlurActive.current
    val needShellBackdrop = theme.bottomBarUiStyle == UiStyle.MIUIX && miuixBlurActive
    val shellBackdrop = rememberKitBackdrop(
        enabled = needShellBackdrop,
        backgroundColor = surfaceColor,
    )
    // 悬浮底栏或启用模糊的 Miuix 贴底栏让内容滚至底栏后方，以获得连续透出与实时采样效果；
    // 不透明贴底栏采用上下分区，避免内容落入底栏后方被遮挡。
    val contentBehindBar = isFloating || (bottomBarStyle == BottomBarStyle.MIUIX_DOCKED && shellBackdrop != null)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            when (bottomBarStyle) {
                BottomBarStyle.MIUIX_FLOATING -> {
                    MiuixChromeTheme(settings = theme) {
                        MiuixFloatingBottomBar(
                            items = wiredItems,
                            showLabels = theme.showBottomBarLabels,
                            backdrop = shellBackdrop,
                            blurActive = needShellBackdrop,
                        )
                    }
                }
                BottomBarStyle.MIUIX_DOCKED -> {
                    MiuixChromeTheme(settings = theme) {
                        MiuixDockedBottomBar(
                            items = wiredItems,
                            showLabels = theme.showBottomBarLabels,
                            backdrop = shellBackdrop,
                            blurActive = needShellBackdrop,
                        )
                    }
                }
                BottomBarStyle.M3E_FLOATING -> {
                    M3EChromeTheme(settings = theme) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            FloatingNavBar(
                                items = wiredItems,
                                showLabels = theme.showBottomBarLabels,
                                motionEnabled = motionEnabled,
                            )
                        }
                    }
                }
                BottomBarStyle.M3E_DOCKED -> {
                    M3EChromeTheme(settings = theme) {
                        DockedNavBar(
                            items = wiredItems,
                            showLabels = theme.showBottomBarLabels,
                            motionEnabled = motionEnabled,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        val measuredBarHeight = innerPadding.calculateBottomPadding()
        val timetableBottomPadding = if (contentBehindBar) measuredBarHeight + 16.dp else 16.dp
        val pageBottomPadding = if (contentBehindBar) measuredBarHeight + 16.dp else PageBottomPadding

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (contentBehindBar) Modifier else Modifier.padding(bottom = measuredBarHeight))
                .recordKitBackdrop(shellBackdrop)
                .background(surfaceColor),
        ) {
            CompositionLocalProvider(
                LocalShellBackdrop provides shellBackdrop,
                LocalTabReselectEvent provides reselectEvent,
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    userScrollEnabled = false,
                    overscrollEffect = null,
                    beyondViewportPageCount = 0,
                ) { pageIndex ->
                    saveableStateHolder.SaveableStateProvider(key = pageIndex) {
                        pageContent(pageIndex, timetableBottomPadding, pageBottomPadding)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiuixFloatingBottomBar(
    items: List<FloatingNavItemData>,
    showLabels: Boolean,
    backdrop: LayerBackdrop?,
    blurActive: Boolean,
) {
    val displayMode = if (showLabels) {
        NavigationBarDisplayMode.IconAndText
    } else {
        NavigationBarDisplayMode.IconOnly
    }
    val useBlur = blurActive && backdrop != null && isMiuixBlurSupported()
    val containerColor = MiuixTheme.colorScheme.surfaceContainer
    val barModifier = if (useBlur) {
        Modifier.textureBlur(
            backdrop = backdrop,
            shape = CircleShape,
            // Miuix textureBlur 的 blurRadius 单位为 dp（Float），传 25.dp.value，绝不乘 density。
            blurRadius = DefaultMiuixBlurRadius.value,
            colors = BlurColors(
                blendColors = listOf(
                    BlendColorEntry(color = containerColor.copy(alpha = 0.6f)),
                ),
            ),
        )
    } else {
        Modifier
    }

    // 外层 Box 仅负责居中对齐，不画底色、不裁切，让内容背景连续透出到底边；
    // FloatingNavigationBar 已统一底边安全区计算，禁止叠加 navigationBarsPadding()。
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalNavigationBarDisplayMode provides displayMode) {
            FloatingNavigationBar(
                modifier = barModifier,
                color = if (useBlur) Color.Transparent else containerColor,
                defaultWindowInsetsPadding = true,
            ) {
                items.forEach { item ->
                    FloatingNavigationBarItem(
                        selected = item.selected,
                        onClick = item.onClick,
                        icon = if (item.selected) item.selectedIcon else item.icon,
                        label = item.label,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiuixDockedBottomBar(
    items: List<FloatingNavItemData>,
    showLabels: Boolean,
    backdrop: LayerBackdrop?,
    blurActive: Boolean,
) {
    val displayMode = if (showLabels) {
        NavigationBarDisplayMode.IconAndText
    } else {
        NavigationBarDisplayMode.IconOnly
    }
    val useBlur = blurActive && backdrop != null && isMiuixBlurSupported()
    val surfaceColor = MiuixTheme.colorScheme.surface

    BlurredBar(
        backdrop = backdrop,
        blurActive = useBlur,
        containerColor = surfaceColor,
        blurAlpha = 0.8f,
        modifier = Modifier.fillMaxWidth(),
    ) {
        MiuixNavigationBar(
            color = if (useBlur) Color.Transparent else surfaceColor,
            defaultWindowInsetsPadding = true,
            mode = displayMode,
        ) {
            items.forEach { item ->
                MiuixNavigationBarItem(
                    selected = item.selected,
                    onClick = item.onClick,
                    icon = if (item.selected) item.selectedIcon else item.icon,
                    label = item.label,
                )
            }
        }
    }
}
