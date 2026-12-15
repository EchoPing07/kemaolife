package com.github.echoping07.kemaolife.ui.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton as M3TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowBottomSheet
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * 弹层宿主归属作用域：
 * - [PAGE]：页内弹层，Miuix 侧使用挂靠当前页面 `Scaffold` 的 `OverlayBottomSheet` / `OverlayDialog`；
 * - [GLOBAL]：跨页全局弹层（如 `ProbeSheet` / `UpdateCheckSheet`），Miuix 侧使用独立窗口层的 `WindowBottomSheet` / `WindowDialog`。
 */
internal enum class OverlayScope {
    PAGE,
    GLOBAL,
}

/**
 * 弹层会话令牌守卫：防止「关闭动画中途重新打开」时，旧退场动画结束触发 `onDismissFinished`
 * 误清最新打开会话的草稿状态。
 */
internal class OverlaySessionGuard {
    private var currentToken: Long = 0L
    private var lastShown: Boolean = false

    fun onShowChanged(show: Boolean): Long {
        if (show && !lastShown) {
            currentToken += 1L
        }
        lastShown = show
        return currentToken
    }

    fun shouldRunDismissCleanup(expectedToken: Long, currentlyShown: Boolean): Boolean =
        !currentlyShown && expectedToken == currentToken
}

/**
 * 双风格底部弹层：
 * - Miuix：**始终保持在组合树中**（严禁 `if (show)` 销毁），通过 `show: Boolean` 驱动显隐，
 *   并在 `onDismissFinished` 中校验 session token；无标题时显式传 `null` 避免预留头部高度；
 * - MD3E：官方 `ModalBottomSheet`（`28.dp` 顶角 + `BottomSheetDefaults.DragHandle()` + 跳过半展开态）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StyleBottomSheet(
    show: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    scope: OverlayScope = OverlayScope.PAGE,
    title: String? = null,
    startAction: (@Composable () -> Unit)? = null,
    endAction: (@Composable () -> Unit)? = null,
    onDismissFinished: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val guard = remember { OverlaySessionGuard() }
    val activeToken = guard.onShowChanged(show)
    val latestShow by rememberUpdatedState(show)
    val latestOnDismissFinished by rememberUpdatedState(onDismissFinished)
    val normalizedTitle = title?.takeIf { it.isNotEmpty() }

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val guardedDismissFinished: () -> Unit = {
                if (guard.shouldRunDismissCleanup(activeToken, latestShow)) {
                    latestOnDismissFinished?.invoke()
                }
            }
            val sheetBody: @Composable () -> Unit = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    content = content,
                )
            }
            when (scope) {
                OverlayScope.PAGE -> {
                    OverlayBottomSheet(
                        show = show,
                        modifier = modifier,
                        title = normalizedTitle,
                        startAction = startAction,
                        endAction = endAction,
                        onDismissRequest = onDismissRequest,
                        onDismissFinished = guardedDismissFinished,
                        content = sheetBody,
                    )
                }
                OverlayScope.GLOBAL -> {
                    WindowBottomSheet(
                        show = show,
                        modifier = modifier,
                        title = normalizedTitle,
                        startAction = startAction,
                        endAction = endAction,
                        onDismissRequest = onDismissRequest,
                        onDismissFinished = guardedDismissFinished,
                        content = sheetBody,
                    )
                }
            }
        }

        UiStyle.M3E -> {
            var dismissedToken by remember { mutableLongStateOf(0L) }
            LaunchedEffect(show, activeToken) {
                if (!show && activeToken > 0L && dismissedToken != activeToken) {
                    dismissedToken = activeToken
                    if (guard.shouldRunDismissCleanup(activeToken, latestShow)) {
                        latestOnDismissFinished?.invoke()
                    }
                }
            }
            if (show) {
                val sheetState = rememberBottomSheetState(
                    initialValue = SheetValue.Hidden,
                    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
                )
                ModalBottomSheet(
                    onDismissRequest = onDismissRequest,
                    modifier = modifier,
                    sheetState = sheetState,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomEnd = 0.dp, bottomStart = 0.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    dragHandle = { BottomSheetDefaults.DragHandle() },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 20.dp),
                    ) {
                        if (normalizedTitle != null || startAction != null || endAction != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                startAction?.invoke()
                                if (normalizedTitle != null) {
                                    Text(
                                        text = normalizedTitle,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                endAction?.invoke()
                            }
                        }
                        content()
                    }
                }
            }
        }
    }
}

/**
 * 双风格确认弹窗：
 * - Miuix：常驻组合树的 `OverlayDialog` / `WindowDialog`，带 session token 守卫，
 *   双按钮严格遵循「左取消、右确认、等宽 `Modifier.weight(1f)`、间距 `20.dp`」规范；
 * - MD3E：官方 `AlertDialog`（`28.dp` `extraLarge` 容器圆角，左取消右确认）。
 */
@Composable
internal fun StyleConfirmDialog(
    show: Boolean,
    title: String,
    message: String,
    confirmText: String,
    cancelText: String,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    scope: OverlayScope = OverlayScope.PAGE,
    destructive: Boolean = false,
    onDismissFinished: (() -> Unit)? = null,
) {
    val guard = remember { OverlaySessionGuard() }
    val activeToken = guard.onShowChanged(show)
    val latestShow by rememberUpdatedState(show)
    val latestOnDismissFinished by rememberUpdatedState(onDismissFinished)

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val guardedDismissFinished: () -> Unit = {
                if (guard.shouldRunDismissCleanup(activeToken, latestShow)) {
                    latestOnDismissFinished?.invoke()
                }
            }
            val dialogContent: @Composable () -> Unit = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        MiuixTextButton(
                            text = cancelText,
                            onClick = onDismissRequest,
                            colors = MiuixButtonDefaults.textButtonColors(),
                            modifier = Modifier.weight(1f),
                        )
                        MiuixTextButton(
                            text = confirmText,
                            onClick = onConfirm,
                            colors = if (destructive) {
                                MiuixButtonDefaults.textButtonColors(
                                    color = MiuixTheme.colorScheme.error,
                                    textColor = MiuixTheme.colorScheme.onError,
                                )
                            } else {
                                MiuixButtonDefaults.textButtonColorsPrimary()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            when (scope) {
                OverlayScope.PAGE -> {
                    OverlayDialog(
                        show = show,
                        modifier = modifier,
                        title = title,
                        summary = message,
                        onDismissRequest = onDismissRequest,
                        onDismissFinished = guardedDismissFinished,
                        content = dialogContent,
                    )
                }
                OverlayScope.GLOBAL -> {
                    WindowDialog(
                        show = show,
                        modifier = modifier,
                        title = title,
                        summary = message,
                        onDismissRequest = onDismissRequest,
                        onDismissFinished = guardedDismissFinished,
                        content = dialogContent,
                    )
                }
            }
        }

        UiStyle.M3E -> {
            var dismissedToken by remember { mutableLongStateOf(0L) }
            LaunchedEffect(show, activeToken) {
                if (!show && activeToken > 0L && dismissedToken != activeToken) {
                    dismissedToken = activeToken
                    if (guard.shouldRunDismissCleanup(activeToken, latestShow)) {
                        latestOnDismissFinished?.invoke()
                    }
                }
            }
            if (show) {
                AlertDialog(
                    onDismissRequest = onDismissRequest,
                    modifier = modifier,
                    shape = MaterialTheme.shapes.extraLarge,
                    title = { Text(title) },
                    text = { Text(message) },
                    dismissButton = {
                        M3TextButton(onClick = onDismissRequest) {
                            Text(cancelText)
                        }
                    },
                    confirmButton = {
                        M3TextButton(onClick = onConfirm) {
                            Text(
                                text = confirmText,
                                color = if (destructive) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                    },
                )
            }
        }
    }
}
