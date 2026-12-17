package com.github.echoping07.kemaolife.ui

import com.github.echoping07.kemaolife.data.CampusState
import com.github.echoping07.kemaolife.data.CampusStatus
import com.github.echoping07.kemaolife.data.DayUsage

/** 速览页电费趋势柱默认展示的最近天数窗口。 */
internal const val ELECTRICITY_CHART_WINDOW_DAYS = 14

/** 速览页电费趋势柱纯展示视图模型（只消费 Go 已排序的 `usage.days[]`，不做业务统计，AGENTS A3）。 */
internal data class ElectricityChartWindow(
    val days: List<DayUsage>,
    val maxUse: Double,
    val peakIndex: Int,
) {
    /** 默认选中最新一天（`days` 已按日期升序，末项即今天或最新可采集日）。 */
    val defaultSelectedIndex: Int
        get() = days.lastIndex

    val peakDay: DayUsage?
        get() = days.getOrNull(peakIndex)
}

/**
 * 截取最近 [maxDays] 天并计算绘图所需的归一化上限与峰值下标。
 *
 * Go 侧已保证 `days` 按日期升序输出（docs/contract.md §7.3），这里仅做窗口切片与画布比例准备；
 * 若所有天数用量均 ≤ 0，[peakIndex] 为 `-1`（仍保留日期与柱体占位）。
 */
internal fun buildElectricityChartWindow(
    days: List<DayUsage>,
    maxDays: Int = ELECTRICITY_CHART_WINDOW_DAYS,
): ElectricityChartWindow {
    if (days.isEmpty() || maxDays <= 0) {
        return ElectricityChartWindow(days = emptyList(), maxUse = 0.0, peakIndex = -1)
    }
    val sliced = if (days.size > maxDays) days.takeLast(maxDays) else days
    var maxUse = 0.0
    var peakIndex = -1
    sliced.forEachIndexed { index, item ->
        if (item.use.isFinite() && item.use > maxUse) {
            maxUse = item.use
            peakIndex = index
        }
    }
    return ElectricityChartWindow(
        days = sliced,
        maxUse = maxUse,
        peakIndex = peakIndex,
    )
}

/** 计算单柱高度占比：用量为正时保证视觉可见下限，零或非法值返回 0f（画布回落最小胶囊圆点）。 */
internal fun electricityBarRatio(use: Double, maxUse: Double): Float {
    if (!use.isFinite() || !maxUse.isFinite() || use <= 0.0 || maxUse <= 0.0) return 0f
    return (use / maxUse).toFloat().coerceIn(0.12f, 1f)
}

/** 电费趋势柱的横向几何参数（画布绘制与触摸命中共用，保证落点与柱体严丝合缝）。 */
internal data class ElectricityBarGeometry(
    val barWidth: Float,
    val gap: Float,
    val startOffset: Float,
)

/**
 * 计算柱状图横向排布：
 * - 天数较多（如 14 天）时撑满画布宽度；
 * - 月初天数很少（如 1–5 天）时将单柱上限钳制在 [maxBarWidth]，整体居中避免出现过宽色块。
 */
internal fun computeElectricityBarGeometry(
    totalWidth: Float,
    count: Int,
    gap: Float,
    maxBarWidth: Float,
): ElectricityBarGeometry {
    if (totalWidth <= 0f || count <= 0) {
        return ElectricityBarGeometry(barWidth = 0f, gap = gap, startOffset = 0f)
    }
    val effectiveGap = if (count > 1) gap.coerceAtLeast(0f) else 0f
    val totalGap = effectiveGap * (count - 1)
    val availableWidth = (totalWidth - totalGap).coerceAtLeast(1f)
    val rawBarWidth = availableWidth / count
    val barWidth = rawBarWidth.coerceAtMost(maxBarWidth.coerceAtLeast(1f)).coerceAtLeast(1f)
    val contentWidth = barWidth * count + totalGap
    val startOffset = ((totalWidth - contentWidth) / 2f).coerceAtLeast(0f)
    return ElectricityBarGeometry(
        barWidth = barWidth,
        gap = effectiveGap,
        startOffset = startOffset,
    )
}

/**
 * 将画布内横向触摸坐标映射到柱体下标（支持点按与横向划选）。
 *
 * 与渲染端共用同一套 [ElectricityBarGeometry]，确保手指落点与高亮柱一一对应。
 */
internal fun hitTestElectricityBarIndex(
    touchX: Float,
    count: Int,
    geometry: ElectricityBarGeometry,
): Int {
    if (count <= 0 || geometry.barWidth <= 0f) return -1
    val step = geometry.barWidth + geometry.gap
    if (step <= 0f) return -1
    val relativeX = touchX - geometry.startOffset
    val rawIndex = kotlin.math.floor((relativeX + geometry.gap / 2f) / step).toInt()
    return rawIndex.coerceIn(0, count - 1)
}

/** `YYYY-MM-DD` → `MM-DD`；长度不足或非标准格式时原样返回。 */
internal fun shortMonthDay(isoDate: String): String {
    val trimmed = isoDate.trim()
    return if (trimmed.length >= 10 && trimmed[4] == '-' && trimmed[7] == '-') {
        trimmed.substring(5, 10)
    } else {
        trimmed
    }
}

/** 速览页校园网主动作槽位（与状态绑定：在线 → 下线；未认证/离线 → 登录）。 */
internal fun resolveCampusPrimaryAction(state: CampusState?): CampusAction =
    when (state) {
        CampusState.ONLINE -> CampusAction.LOGOUT
        CampusState.UNAUTH, CampusState.OFFLINE, null -> CampusAction.LOGIN
    }

/** 速览页校园网是否展示底部动作行：仅在已探测到校园网（在线/未认证）且未因非 WiFi 跳过时展示。 */
internal fun shouldShowCampusActionRow(state: CampusState?, skipped: Boolean): Boolean =
    !skipped && (state == CampusState.ONLINE || state == CampusState.UNAUTH)

/** 速览页校园网是否存在可展示的非空接入详情字段。 */
internal fun hasCampusAccessDetails(campus: CampusStatus?): Boolean {
    if (campus == null) return false
    return campus.brasName.isNotBlank() ||
        campus.brasAddress.isNotBlank() ||
        campus.vlan.isNotBlank() ||
        campus.deviceIp.isNotBlank() ||
        campus.mac.isNotBlank()
}
