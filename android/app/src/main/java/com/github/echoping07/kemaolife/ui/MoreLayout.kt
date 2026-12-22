package com.github.echoping07.kemaolife.ui

import com.github.echoping07.kemaolife.data.CampusState
import com.github.echoping07.kemaolife.data.CampusStatus
import com.github.echoping07.kemaolife.data.DayUsage
import com.github.echoping07.kemaolife.data.ElectricityReport

/** 是否为仅余额展示模式（7–10 栋 `qydkcz` 或 `usage == null` 时自动降级，隐藏用量与趋势图）。 */
internal fun isElectricityBalanceOnly(report: ElectricityReport): Boolean =
    report.status.isQydkcz || report.usage == null

/** 速览页电费趋势柱默认展示的最近天数窗口。 */
internal const val ELECTRICITY_CHART_WINDOW_DAYS = 14

/** 速览页电费趋势柱纯展示视图模型（只消费 Go 已排序的 `usage.days[]` 与可选 `status.todayUse`，不做业务统计，AGENTS A3）。 */
internal data class ElectricityChartWindow(
    val days: List<DayUsage>,
    val maxUse: Double,
    val peakIndex: Int,
    val todayIndex: Int = -1,
) {
    /** 默认选中最新一天（有今日数据时即末尾的「今日」柱）。 */
    val defaultSelectedIndex: Int
        get() = days.lastIndex

    val peakDay: DayUsage?
        get() = days.getOrNull(peakIndex)
}

/**
 * 在已排序的完整日列表末尾按需追加「今日」条目（供 M3E 与 Miuix 共用）。
 *
 * 仅当 `todayUse` 有限、`collectedAt` 含合法 `YYYY-MM-DD` 日期且该日期未出现在 [days] 中时追加，
 * 避免与上游已结算日期重复。
 */
internal fun appendTodayUsage(
    days: List<DayUsage>,
    todayUse: Double?,
    collectedAt: String,
): List<DayUsage> {
    if (todayUse == null || !todayUse.isFinite()) return days
    val todayDate = isoDateFromStamp(collectedAt)
    if (todayDate.isEmpty() || days.any { it.date == todayDate }) return days
    return days + DayUsage(date = todayDate, use = todayUse)
}

/**
 * 截取最近 [maxDays] 个完整日，并在条件满足时于末尾独立追加「今日」柱（合计最多 `maxDays + 1` 根）。
 *
 * Go 侧已保证 `days` 按日期升序输出（docs/contract.md §7.3），这里仅做窗口切片、可选追加与画布比例准备；
 * 若所有天数用量均 ≤ 0，[peakIndex] 为 `-1`（仍保留日期与柱体占位）。
 */
internal fun buildElectricityChartWindow(
    days: List<DayUsage>,
    maxDays: Int = ELECTRICITY_CHART_WINDOW_DAYS,
    todayUse: Double? = null,
    collectedAt: String = "",
): ElectricityChartWindow {
    if (maxDays <= 0) {
        return ElectricityChartWindow(days = emptyList(), maxUse = 0.0, peakIndex = -1, todayIndex = -1)
    }
    val sliced = if (days.size > maxDays) days.takeLast(maxDays) else days
    val combined = appendTodayUsage(sliced, todayUse, collectedAt)
    // 若原完整列表已包含同一日期（虽不在最近 14 天内不可能，但仍以全量判重为准）则不误标 todayIndex。
    val finalDays = if (combined.size > sliced.size && days.none { it.date == combined.last().date }) {
        combined
    } else {
        sliced
    }
    if (finalDays.isEmpty()) {
        return ElectricityChartWindow(days = emptyList(), maxUse = 0.0, peakIndex = -1, todayIndex = -1)
    }
    val todayIndex = if (finalDays.size > sliced.size) finalDays.lastIndex else -1
    var maxUse = 0.0
    var peakIndex = -1
    finalDays.forEachIndexed { index, item ->
        if (item.use.isFinite() && item.use > maxUse) {
            maxUse = item.use
            peakIndex = index
        }
    }
    return ElectricityChartWindow(
        days = finalDays,
        maxUse = maxUse,
        peakIndex = peakIndex,
        todayIndex = todayIndex,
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

/** 从 RFC3339 或 `YYYY-MM-DD HH:mm:ss` 提取 `YYYY-MM-DD`；不合法时返回空串。 */
internal fun isoDateFromStamp(timestamp: String): String {
    val trimmed = timestamp.trim()
    if (trimmed.length < 10) return ""
    val date = trimmed.substring(0, 10)
    if (date[4] != '-' || date[7] != '-') return ""
    val digitsOk = date.indices.all { i -> i == 4 || i == 7 || date[i].isDigit() }
    return if (digitsOk) date else ""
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
