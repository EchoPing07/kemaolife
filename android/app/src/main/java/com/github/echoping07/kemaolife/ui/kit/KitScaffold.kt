package com.github.echoping07.kemaolife.ui.kit

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold as M3Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.nonInteractiveScrollbar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.TabIcons
import com.github.echoping07.kemaolife.ui.theme.LocalMiuixBlurActive
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.basic.verticalScrollBar
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** 全应用统一的竖屏最大内容宽度约束（避免大屏横向拉伸过宽）。 */
internal val KitMaxContentWidth: Dp = 600.dp

/**
 * 统一竖向滚动条修饰符：
 * - Miuix 侧使用 `Modifier.verticalScrollBar` + `rememberScrollBarAdapter`（`@OptIn(ExperimentalScrollBarApi)`）；
 * - MD3E 侧使用官方 `Modifier.nonInteractiveScrollbar`（判空 `scrollIndicatorState` 防崩溃）。
 */
@OptIn(ExperimentalScrollBarApi::class)
@Composable
internal fun Modifier.styleVerticalScrollBar(
    scrollState: ScrollableState,
    trackPadding: PaddingValues = PaddingValues(0.dp),
): Modifier {
    return when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val adapter = rememberScrollBarAdapter(scrollState = scrollState)
            this.verticalScrollBar(
                adapter = adapter,
                trackPadding = trackPadding,
            )
        }
        UiStyle.M3E -> {
            val indicator = scrollState.scrollIndicatorState
            if (indicator != null) {
                this.nonInteractiveScrollbar(
                    state = indicator,
                    orientation = Orientation.Vertical,
                )
            } else {
                this
            }
        }
    }
}

/**
 * 双风格折叠顶栏普通滚动页骨架（`Column` + `verticalScroll`）：
 * - Miuix：页面级 `Scaffold` + `BlurredBar` + `TopAppBar` + `MiuixScrollBehavior`，内容区 `recordKitBackdrop(pageBackdrop)` 独立于 `shellBackdrop`，
 *   列表托管 `scrollEndHaptic` + `overScrollVertical` + `nestedScroll` + `overscrollEffect = null`；
 * - MD3E：`Scaffold` + 官方 `LargeFlexibleTopAppBar` + `TopAppBarDefaults.exitUntilCollapsedScrollBehavior()`。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StyleCollapsingScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    scrollState: ScrollState = rememberScrollState(),
    bottomContentPadding: Dp = 24.dp,
    floatingActionButton: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val blurActive = LocalMiuixBlurActive.current
            val surfaceColor = MiuixTheme.colorScheme.surface
            val pageBackdrop = rememberKitBackdrop(enabled = blurActive, backgroundColor = surfaceColor)
            val useBlur = blurActive && pageBackdrop != null
            val scrollBehavior = MiuixScrollBehavior()

            MiuixScaffold(
                modifier = modifier.fillMaxSize(),
                topBar = {
                    BlurredBar(
                        backdrop = pageBackdrop,
                        blurActive = useBlur,
                        containerColor = surfaceColor,
                        blurAlpha = 0.8f,
                    ) {
                        MiuixTopAppBar(
                            title = title,
                            subtitle = subtitle.orEmpty(),
                            color = if (useBlur) Color.Transparent else surfaceColor,
                            scrollBehavior = scrollBehavior,
                            navigationIcon = {
                                if (onBack != null) {
                                    MiuixIconButton(
                                        onClick = onBack,
                                        modifier = Modifier.padding(start = 12.dp),
                                    ) {
                                        MiuixIcon(
                                            imageVector = TabIcons.ArrowLeft,
                                            contentDescription = stringResource(R.string.action_back),
                                            tint = MiuixTheme.colorScheme.onBackground,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            },
                            actions = actions,
                        )
                    }
                },
                floatingActionButton = { floatingActionButton?.invoke() },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .recordKitBackdrop(pageBackdrop)
                        .background(surfaceColor),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = KitMaxContentWidth)
                            .styleVerticalScrollBar(scrollState = scrollState, trackPadding = innerPadding)
                            .scrollEndHaptic()
                            .overScrollVertical(
                                onOffsetChanged = { scrollBehavior.state.overscrollOffset = it },
                            )
                            .nestedScroll(scrollBehavior.nestedScrollConnection)
                            .verticalScroll(state = scrollState, overscrollEffect = null)
                            .consumeWindowInsets(innerPadding),
                    ) {
                        Spacer(Modifier.height(innerPadding.calculateTopPadding()))
                        content()
                        Spacer(Modifier.height(innerPadding.calculateBottomPadding() + bottomContentPadding))
                        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.ime.exclude(WindowInsets.navigationBars)))
                    }
                }
            }
        }

        UiStyle.M3E -> {
            val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
            M3Scaffold(
                modifier = modifier
                    .fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                containerColor = MaterialTheme.colorScheme.surface,
                topBar = {
                    LargeFlexibleTopAppBar(
                        title = {
                            Text(
                                text = title,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        subtitle = subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                            {
                                Text(
                                    text = sub,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        navigationIcon = {
                            if (onBack != null) {
                                IconButton(onClick = onBack) {
                                    Icon(
                                        imageVector = TabIcons.ArrowLeft,
                                        contentDescription = stringResource(R.string.action_back),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        },
                        actions = actions,
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        scrollBehavior = scrollBehavior,
                    )
                },
                floatingActionButton = { floatingActionButton?.invoke() },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = KitMaxContentWidth)
                            .styleVerticalScrollBar(scrollState = scrollState, trackPadding = innerPadding)
                            .verticalScroll(scrollState)
                            .consumeWindowInsets(innerPadding),
                    ) {
                        Spacer(Modifier.height(innerPadding.calculateTopPadding()))
                        content()
                        Spacer(Modifier.height(innerPadding.calculateBottomPadding() + bottomContentPadding))
                        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.ime.exclude(WindowInsets.navigationBars)))
                    }
                }
            }
        }
    }
}

/**
 * 双风格折叠顶栏懒加载列表骨架（`LazyColumn` + 可选下拉刷新）：
 * - Miuix 接入 `PullToRefresh` 时严守**默认列表托管拓扑**：`PullToRefresh(topAppBarScrollBehavior = null)`，
 *   由内层 `LazyColumn` 独占 `overScrollVertical` 与 `scrollBehavior.nestedScrollConnection`，不双重挂载；
 * - MD3E 接入官方 `PullToRefreshBox` + `rememberPullToRefreshState()` + `PullToRefreshDefaults.LoadingIndicator`。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StyleLazyScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    bottomContentPadding: Dp = 24.dp,
    isRefreshing: Boolean? = null,
    onRefresh: (() -> Unit)? = null,
    floatingActionButton: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    val refreshEnabled = isRefreshing != null && onRefresh != null

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val blurActive = LocalMiuixBlurActive.current
            val surfaceColor = MiuixTheme.colorScheme.surface
            val pageBackdrop = rememberKitBackdrop(enabled = blurActive, backgroundColor = surfaceColor)
            val useBlur = blurActive && pageBackdrop != null
            val scrollBehavior = MiuixScrollBehavior()

            MiuixScaffold(
                modifier = modifier.fillMaxSize(),
                topBar = {
                    BlurredBar(
                        backdrop = pageBackdrop,
                        blurActive = useBlur,
                        containerColor = surfaceColor,
                        blurAlpha = 0.8f,
                    ) {
                        MiuixTopAppBar(
                            title = title,
                            subtitle = subtitle.orEmpty(),
                            color = if (useBlur) Color.Transparent else surfaceColor,
                            scrollBehavior = scrollBehavior,
                            navigationIcon = {
                                if (onBack != null) {
                                    MiuixIconButton(
                                        onClick = onBack,
                                        modifier = Modifier.padding(start = 12.dp),
                                    ) {
                                        MiuixIcon(
                                            imageVector = TabIcons.ArrowLeft,
                                            contentDescription = stringResource(R.string.action_back),
                                            tint = MiuixTheme.colorScheme.onBackground,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            },
                            actions = actions,
                        )
                    }
                },
                floatingActionButton = { floatingActionButton?.invoke() },
            ) { innerPadding ->
                val listContentPadding = remember(innerPadding, bottomContentPadding, layoutDirection) {
                    PaddingValues(
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        top = innerPadding.calculateTopPadding(),
                        end = innerPadding.calculateEndPadding(layoutDirection),
                        bottom = innerPadding.calculateBottomPadding() + bottomContentPadding,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .recordKitBackdrop(pageBackdrop)
                        .background(surfaceColor),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val listBody: @Composable () -> Unit = {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = KitMaxContentWidth)
                                .styleVerticalScrollBar(scrollState = listState, trackPadding = listContentPadding)
                                .scrollEndHaptic()
                                .overScrollVertical(
                                    onOffsetChanged = { scrollBehavior.state.overscrollOffset = it },
                                )
                                .nestedScroll(scrollBehavior.nestedScrollConnection)
                                .consumeWindowInsets(innerPadding),
                            contentPadding = listContentPadding,
                            overscrollEffect = null,
                            content = content,
                        )
                    }

                    if (refreshEnabled) {
                        // 默认列表托管拓扑：topAppBarScrollBehavior 保持 null，由内层列表独占滚动链。
                        PullToRefresh(
                            isRefreshing = isRefreshing,
                            onRefresh = onRefresh,
                            contentPadding = innerPadding,
                            topAppBarScrollBehavior = null,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                listBody()
                            }
                        }
                    } else {
                        listBody()
                    }
                }
            }
        }

        UiStyle.M3E -> {
            val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
            M3Scaffold(
                modifier = modifier
                    .fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                containerColor = MaterialTheme.colorScheme.surface,
                topBar = {
                    LargeFlexibleTopAppBar(
                        title = {
                            Text(
                                text = title,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        subtitle = subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                            {
                                Text(
                                    text = sub,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        navigationIcon = {
                            if (onBack != null) {
                                IconButton(onClick = onBack) {
                                    Icon(
                                        imageVector = TabIcons.ArrowLeft,
                                        contentDescription = stringResource(R.string.action_back),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        },
                        actions = actions,
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        scrollBehavior = scrollBehavior,
                    )
                },
                floatingActionButton = { floatingActionButton?.invoke() },
            ) { innerPadding ->
                val listContentPadding = remember(innerPadding, bottomContentPadding, layoutDirection) {
                    PaddingValues(
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        top = innerPadding.calculateTopPadding(),
                        end = innerPadding.calculateEndPadding(layoutDirection),
                        bottom = innerPadding.calculateBottomPadding() + bottomContentPadding,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val lazyList: @Composable () -> Unit = {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = KitMaxContentWidth)
                                .styleVerticalScrollBar(scrollState = listState, trackPadding = listContentPadding)
                                .consumeWindowInsets(innerPadding),
                            contentPadding = listContentPadding,
                            content = content,
                        )
                    }

                    if (refreshEnabled) {
                        val pullState = rememberPullToRefreshState()
                        PullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = onRefresh,
                            state = pullState,
                            indicator = {
                                PullToRefreshDefaults.LoadingIndicator(
                                    state = pullState,
                                    isRefreshing = isRefreshing,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = innerPadding.calculateTopPadding()),
                                )
                            },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                lazyList()
                            }
                        }
                    } else {
                        lazyList()
                    }
                }
            }
        }
    }
}
