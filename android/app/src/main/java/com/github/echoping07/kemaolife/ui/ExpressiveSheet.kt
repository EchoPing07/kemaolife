package com.github.echoping07.kemaolife.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 底部面板主 / 次胶囊操作钮统一高度，对齐 MD3 Expressive 中大号按钮手感。 */
internal val ExpressiveSheetButtonHeight: Dp = 50.dp

/**
 * 统一的 MD3 Expressive 底部面板容器：
 * - 顶角采用 [PageCorners.Card]（36dp，跟随连续曲率圆角开关），底边齐平不裁切导航栏；
 * - 统一跳过半展开态，避免底部操作按钮被截断；
 * - 面板底面用 `surfaceContainerLow`，内部卡片与分组条目升至 `surfaceContainerHigh` 形成清晰明暗层次。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExpressiveModalBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = PageCorners.Card, topEnd = PageCorners.Card, bottomEnd = 0.dp, bottomStart = 0.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.42f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 38.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f)),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            content = content,
        )
    }
}

/** 底部面板顶部标题区：纯排版层次（加粗标题 + 可选副标题）。 */
@Composable
internal fun ExpressiveSheetHeader(
    title: String,
    subtitle: String? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 底部面板内的 MD3 Expressive 窄缝分组容器：
 * 外角取 [PageCorners.Nested]（28dp），内角取 [PageCorners.GroupInner]（12dp），
 * 配合 [GroupGap]（3dp）显露面板底色 `surfaceContainerLow`，不画分隔线。
 */
@Composable
internal fun ExpressiveSheetGroupSurface(
    position: GroupPosition,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val outer = PageCorners.Nested
    val inner = PageCorners.GroupInner
    val shape = when (position) {
        GroupPosition.ONLY -> RoundedCornerShape(outer)
        GroupPosition.FIRST -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomEnd = inner, bottomStart = inner)
        GroupPosition.MIDDLE -> RoundedCornerShape(inner)
        GroupPosition.LAST -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomEnd = outer, bottomStart = outer)
    }
    if (onClick == null) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            content = { Column(content = content) },
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            onClick = onClick,
            content = { Column(content = content) },
        )
    }
}

/** 按列表下标与总数推导 [GroupPosition]。 */
internal fun groupPositionFor(index: Int, count: Int): GroupPosition = when {
    count <= 1 -> GroupPosition.ONLY
    index == 0 -> GroupPosition.FIRST
    index == count - 1 -> GroupPosition.LAST
    else -> GroupPosition.MIDDLE
}
