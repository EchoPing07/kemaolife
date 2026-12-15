package com.github.echoping07.kemaolife.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.CampusState

/** 页面默认尾部留白（不含悬浮底栏与系统导航栏 inset）。 */
internal val PageBottomPadding: Dp = 24.dp

/** 分组列表内条目位置：供 `ui/kit/` 窄缝分组圆角计算与各业务页共用。 */
internal enum class GroupPosition { ONLY, FIRST, MIDDLE, LAST }

/** 按列表下标与总数推导 [GroupPosition]。 */
internal fun groupPositionFor(index: Int, count: Int): GroupPosition = when {
    count <= 1 -> GroupPosition.ONLY
    index == 0 -> GroupPosition.FIRST
    index == count - 1 -> GroupPosition.LAST
    else -> GroupPosition.MIDDLE
}

/** 由根布局在生命周期变化时刷新后提供，避免组合期高频触发 Settings Binder IPC。 */
internal val LocalAnimationsEnabled = staticCompositionLocalOf { true }

internal fun readAnimationsEnabled(context: Context): Boolean =
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) != 0f

/** 系统关闭动画时不运行无限装饰动画；状态与静态加载提示仍保留。 */
@Composable
internal fun animationsEnabled(): Boolean = LocalAnimationsEnabled.current

/** 校园网三态 → 本地化文案。 */
@Composable
internal fun campusStateLabel(state: CampusState): String =
    when (state) {
        CampusState.ONLINE -> stringResource(R.string.campusnet_online)
        CampusState.UNAUTH -> stringResource(R.string.campusnet_unauth)
        CampusState.OFFLINE -> stringResource(R.string.campusnet_offline)
    }
