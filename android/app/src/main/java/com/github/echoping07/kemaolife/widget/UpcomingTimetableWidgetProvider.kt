package com.github.echoping07.kemaolife.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.StaticLayout
import android.text.TextPaint
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.AppPreferences
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 「近日课程」（默认 2×4，最小 2×3，不限制最大尺寸）桌面小组件：
 *
 * - 左栏：大号日期 + `第N周 周X`，下方放今天剩余课程；无剩余课程时紧贴日期下方显示空态；
 * - 右栏：今天放不下的课程续排，之后依次排未来 7 天内各有课日（日期标题 + 课程卡）；
 * - 排布按宿主上报的实际尺寸与真实字体度量决定，排不下时以「其他 N 节课」收尾，不静默丢课；
 * - 全程纯离线读取展示镜像与 Go 本地快照，0 网络请求。
 */
class UpcomingTimetableWidgetProvider : AppWidgetProvider() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_PINNED -> {
                WidgetUpdater.markPinCallbackReceived()
                Toast
                    .makeText(
                        context.applicationContext,
                        context.getString(R.string.widget_pin_success, context.getString(R.string.widget_upcoming_label)),
                        Toast.LENGTH_SHORT,
                    ).show()
                val manager = AppWidgetManager.getInstance(context)
                val pinnedId =
                    intent.getIntExtra(
                        AppWidgetManager.EXTRA_APPWIDGET_ID,
                        AppWidgetManager.INVALID_APPWIDGET_ID,
                    )
                val ids =
                    if (pinnedId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        intArrayOf(pinnedId)
                    } else {
                        manager.getAppWidgetIds(
                            ComponentName(context, UpcomingTimetableWidgetProvider::class.java),
                        )
                    }
                if (ids.isNotEmpty()) {
                    refreshAsync(context, manager, ids)
                }
            }

            WidgetAlarmScheduler.ACTION_REFRESH_ALARM,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> {
                val manager = AppWidgetManager.getInstance(context)
                val ids =
                    manager.getAppWidgetIds(
                        ComponentName(context, UpcomingTimetableWidgetProvider::class.java),
                    )
                if (ids.isNotEmpty()) {
                    refreshAsync(context, manager, ids)
                }
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        refreshAsync(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        refreshAsync(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        if (!WidgetUpdater.hasAnyTimetableWidgets(context)) {
            WidgetAlarmScheduler.cancel(context)
        }
    }

    private fun refreshAsync(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        worker.execute {
            try {
                val nowMillis = System.currentTimeMillis()
                val prefs = AppPreferences(appContext)
                val data = TodayTimetableWidgetDataLoader.loadTodayAndUpcoming(appContext, nowMillis)
                val isDark =
                    (appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                        Configuration.UI_MODE_NIGHT_YES
                val state =
                    TodayTimetableWidgetLogic.buildUpcomingState(
                        today = data.today,
                        upcomingDays = data.upcomingDays,
                        nowMillis = nowMillis,
                        optimizeLocation = prefs.optimizeLocationDisplay,
                        prefixLocationAt = prefs.prefixLocationAt,
                        isDark = isDark,
                    )

                for (widgetId in appWidgetIds) {
                    val options = appWidgetManager.getAppWidgetOptions(widgetId)
                    appWidgetManager.updateAppWidget(widgetId, buildResponsiveViews(appContext, state, options))
                }
                WidgetAlarmScheduler.scheduleNext(appContext, data.today, nowMillis)
            } finally {
                pendingResult.finish()
            }
        }
    }

    /**
     * Android 12+ 按宿主上报的每个候选尺寸（竖屏 / 横屏等）各排一份，由桌面按实际尺寸选用；
     * 更低版本或宿主未上报时，按竖屏口径（最小宽度 × 最大高度）排一份。
     */
    private fun buildResponsiveViews(
        context: Context,
        state: UpcomingWidgetState,
        options: Bundle,
    ): RemoteViews {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val sizes = readReportedSizes(options)
            if (sizes.isNotEmpty()) {
                return RemoteViews(
                    sizes.associateWith { size -> buildRemoteViews(context, state, size.width, size.height) },
                )
            }
        }
        val widthDp =
            options
                .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
                .takeIf { it > 0 } ?: DEFAULT_WIDTH_DP
        val heightDp =
            options
                .getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
                .takeIf { it > 0 }
                ?: options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0).takeIf { it > 0 }
                ?: DEFAULT_HEIGHT_DP
        return buildRemoteViews(context, state, widthDp.toFloat(), heightDp.toFloat())
    }

    @Suppress("DEPRECATION")
    private fun readReportedSizes(options: Bundle): List<SizeF> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return emptyList()
        val sizes: List<SizeF>? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
            } else {
                options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            }
        // RemoteViews(Map) 最多接受 16 个尺寸。
        return sizes
            .orEmpty()
            .filter { it.width > 0f && it.height > 0f }
            .distinct()
            .take(16)
    }

    private fun buildRemoteViews(
        context: Context,
        state: UpcomingWidgetState,
        widthDp: Float,
        heightDp: Float,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_upcoming_timetable)
        val openAppIntent = TodayTimetableWidgetProvider.createOpenTimetableIntent(context)
        val rootPendingIntent =
            PendingIntent.getActivity(
                context,
                REQUEST_OPEN_APP_ROOT,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        views.setOnClickPendingIntent(R.id.widget_upcoming_root, rootPendingIntent)

        val sizeMode = TodayTimetableWidgetLogic.resolveUpcomingWidgetSizeMode(widthDp.roundToInt())
        val spec = UpcomingTypeSpec.forMode(sizeMode)
        val metrics = UpcomingMetrics(context, spec)
        val padH = if (sizeMode == UpcomingWidgetSizeMode.COMPACT_3COL) 12f else 14f
        views.setViewPadding(
            R.id.widget_upcoming_root,
            metrics.dpToPx(padH),
            metrics.dpToPx(ROOT_PAD_V_DP),
            metrics.dpToPx(padH),
            metrics.dpToPx(ROOT_PAD_V_DP),
        )

        // 头部：大号日期 + `第N周 周X`；一行放不下时周次与星期分两行，绝不截断。
        val columnWidthDp = (widthDp - padH * 2 - COLUMN_GAP_DP) / 2f
        val singleLabel =
            TodayTimetableWidgetLogic.formatUpcomingHeaderLabel(
                state.weekText,
                state.todayWeekday,
                stacked = false,
            )
        val labelFits =
            metrics.headerNumberWidthDp(state.todayDayNumber) + HEADER_LABEL_GAP_DP +
                metrics.headerLabelWidthDp(singleLabel) <= columnWidthDp
        val headerLabel =
            if (labelFits) {
                singleLabel
            } else {
                TodayTimetableWidgetLogic.formatUpcomingHeaderLabel(state.weekText, state.todayWeekday, stacked = true)
            }
        views.setTextViewText(R.id.widget_upcoming_day_num, state.todayDayNumber)
        views.setTextViewTextSize(R.id.widget_upcoming_day_num, TypedValue.COMPLEX_UNIT_SP, spec.dayNumSp)
        views.setTextViewText(R.id.widget_upcoming_header_label, headerLabel)
        views.setTextViewTextSize(R.id.widget_upcoming_header_label, TypedValue.COMPLEX_UNIT_SP, spec.headerLabelSp)

        val headerHeightDp =
            max(
                metrics.headerNumberHeightDp(state.todayDayNumber),
                metrics.headerLabelHeightDp(headerLabel),
            ) + HEADER_BOTTOM_MARGIN_DP
        val innerHeightDp = heightDp - ROOT_PAD_V_DP * 2
        val layout =
            TodayTimetableWidgetLogic.layoutUpcomingFlow(
                todayItems = state.todayItems,
                sections = state.sections,
                leftCapacity = innerHeightDp - headerHeightDp,
                rightCapacity = innerHeightDp,
                rowGap = ROW_GAP_DP,
                rowHeight = { row -> metrics.rowHeightDp(context, row) },
            )

        // 左栏：今天的课；今天无剩余课程时紧贴日期下方显示空态。
        views.removeAllViews(R.id.widget_upcoming_left_list)
        if (state.todayItems.isEmpty()) {
            views.setViewVisibility(R.id.widget_upcoming_left_list, View.GONE)
            views.setViewVisibility(R.id.widget_upcoming_today_empty, View.VISIBLE)
            val emptyRes =
                when (state.todayEmptyReason) {
                    TodayWidgetEmptyReason.NO_DATA -> R.string.widget_timetable_no_data

                    TodayWidgetEmptyReason.NOT_IN_SEMESTER -> R.string.timetable_not_in_semester

                    TodayWidgetEmptyReason.NO_CLASS_TODAY,
                    TodayWidgetEmptyReason.ALL_ENDED_TODAY,
                    null,
                    -> R.string.widget_upcoming_today_empty
                }
            views.setTextViewText(R.id.widget_upcoming_today_empty, context.getString(emptyRes))
            views.setTextViewTextSize(R.id.widget_upcoming_today_empty, TypedValue.COMPLEX_UNIT_SP, spec.emptySp)
        } else {
            views.setViewVisibility(R.id.widget_upcoming_left_list, View.VISIBLE)
            views.setViewVisibility(R.id.widget_upcoming_today_empty, View.GONE)
            addRows(context, views, R.id.widget_upcoming_left_list, layout.left, spec)
        }

        // 右栏：今天续排 + 之后各有课日；完全没有近期课程时居中显示空态。
        views.removeAllViews(R.id.widget_upcoming_right_list)
        addRows(context, views, R.id.widget_upcoming_right_list, layout.right, spec)
        val rightEmptyReason = state.rightEmptyReason
        if (layout.right.isEmpty() && rightEmptyReason != null) {
            views.setViewVisibility(R.id.widget_upcoming_right_empty, View.VISIBLE)
            val emptyRes =
                when (rightEmptyReason) {
                    UpcomingRightEmptyReason.NO_DATA -> R.string.widget_timetable_no_data
                    UpcomingRightEmptyReason.NOT_IN_SEMESTER -> R.string.timetable_not_in_semester
                    UpcomingRightEmptyReason.NO_UPCOMING_CLASSES -> R.string.widget_upcoming_empty_upcoming
                }
            views.setTextViewText(R.id.widget_upcoming_right_empty, context.getString(emptyRes))
        } else {
            views.setViewVisibility(R.id.widget_upcoming_right_empty, View.GONE)
        }
        return views
    }

    private fun addRows(
        context: Context,
        views: RemoteViews,
        containerId: Int,
        rows: List<UpcomingFlowRow>,
        spec: UpcomingTypeSpec,
    ) {
        for ((index, row) in rows.withIndex()) {
            val child =
                when (row) {
                    is UpcomingFlowRow.Course -> {
                        buildCourseRow(context, row.item, spec)
                    }

                    is UpcomingFlowRow.DayHeader -> {
                        RemoteViews(context.packageName, R.layout.widget_upcoming_row_header).apply {
                            setTextViewText(R.id.widget_row_header, row.text)
                            setTextViewTextSize(R.id.widget_row_header, TypedValue.COMPLEX_UNIT_SP, spec.dayHeaderSp)
                        }
                    }

                    is UpcomingFlowRow.More -> {
                        RemoteViews(context.packageName, R.layout.widget_upcoming_row_more).apply {
                            setTextViewText(R.id.widget_row_more, moreText(context, row))
                            setTextViewTextSize(R.id.widget_row_more, TypedValue.COMPLEX_UNIT_SP, spec.moreSp)
                        }
                    }
                }
            // 根 paddingTop 即行间距：每栏首行顶格。
            if (index == 0) child.setViewPadding(R.id.widget_row_root, 0, 0, 0, 0)
            views.addView(containerId, child)
        }
    }

    private fun buildCourseRow(
        context: Context,
        item: UpcomingCardItem,
        spec: UpcomingTypeSpec,
    ): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget_upcoming_row_card).apply {
            setInt(R.id.widget_row_bar, "setColorFilter", item.barColorArgb)
            setTextViewText(R.id.widget_row_name, item.name)
            setTextViewTextSize(R.id.widget_row_name, TypedValue.COMPLEX_UNIT_SP, spec.nameSp)
            if (item.locationText.isNotEmpty()) {
                setViewVisibility(R.id.widget_row_loc, View.VISIBLE)
                setTextViewText(R.id.widget_row_loc, item.locationText)
                setTextViewTextSize(R.id.widget_row_loc, TypedValue.COMPLEX_UNIT_SP, spec.subSp)
            }
            if (item.timeText.isNotEmpty()) {
                setViewVisibility(R.id.widget_row_time, View.VISIBLE)
                setTextViewText(R.id.widget_row_time, item.timeText)
                setTextViewTextSize(R.id.widget_row_time, TypedValue.COMPLEX_UNIT_SP, spec.subSp)
            }
        }

    /** 各尺寸档位的字号（sp）；3 列档整体略大，用于补偿部分定制桌面对 2×3 的缩放。 */
    private data class UpcomingTypeSpec(
        val dayNumSp: Float,
        val headerLabelSp: Float,
        val nameSp: Float,
        val subSp: Float,
        val dayHeaderSp: Float,
        val moreSp: Float,
        val emptySp: Float,
    ) {
        companion object {
            fun forMode(mode: UpcomingWidgetSizeMode): UpcomingTypeSpec =
                when (mode) {
                    UpcomingWidgetSizeMode.COMPACT_3COL -> {
                        UpcomingTypeSpec(
                            dayNumSp = 34f,
                            headerLabelSp = 13.5f,
                            nameSp = 13.5f,
                            subSp = 11.5f,
                            dayHeaderSp = 13f,
                            moreSp = 13f,
                            emptySp = 14f,
                        )
                    }

                    UpcomingWidgetSizeMode.REGULAR_4COL -> {
                        UpcomingTypeSpec(
                            dayNumSp = 36f,
                            headerLabelSp = 14f,
                            nameSp = 12.5f,
                            subSp = 10.5f,
                            dayHeaderSp = 12f,
                            moreSp = 12.5f,
                            emptySp = 13.5f,
                        )
                    }
                }
        }
    }

    /**
     * 用与 TextView 相同的字体、字号与回退字体行距实测文字行高（dp），
     * 再叠加行布局里的固定内边距，得到每行的真实占用高度，供流式排版判断放不放得下。
     */
    private class UpcomingMetrics(
        context: Context,
        private val spec: UpcomingTypeSpec,
    ) {
        private val displayMetrics = context.resources.displayMetrics
        private val density = displayMetrics.density
        private val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

        fun dpToPx(dp: Float): Int = (dp * density).roundToInt()

        private fun paint(
            sp: Float,
            typeface: Typeface,
        ): TextPaint =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, displayMetrics)
                this.typeface = typeface
            }

        private fun textHeightDp(
            text: String,
            sp: Float,
            typeface: Typeface,
        ): Float {
            val sample = text.ifEmpty { "课" }
            val textPaint = paint(sp, typeface)
            val builder =
                StaticLayout.Builder
                    .obtain(sample, 0, sample.length, textPaint, Int.MAX_VALUE / 2)
                    .setIncludePad(false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) builder.setUseLineSpacingFromFallbacks(true)
            return builder.build().height / density
        }

        private fun textWidthDp(
            text: String,
            sp: Float,
            typeface: Typeface,
        ): Float = text.lines().maxOfOrNull { paint(sp, typeface).measureText(it) / density } ?: 0f

        fun headerNumberWidthDp(text: String) = textWidthDp(text, spec.dayNumSp, Typeface.DEFAULT_BOLD)

        fun headerLabelWidthDp(text: String) = textWidthDp(text, spec.headerLabelSp, medium)

        fun headerNumberHeightDp(text: String) = textHeightDp(text, spec.dayNumSp, Typeface.DEFAULT_BOLD)

        fun headerLabelHeightDp(text: String) = textHeightDp(text, spec.headerLabelSp, medium)

        fun rowHeightDp(
            context: Context,
            row: UpcomingFlowRow,
        ): Float =
            when (row) {
                is UpcomingFlowRow.Course -> {
                    var height = CARD_PAD_V_DP * 2 + textHeightDp(row.item.name, spec.nameSp, Typeface.DEFAULT_BOLD)
                    if (row.item.locationText.isNotEmpty()) {
                        height += CARD_LINE_GAP_DP + textHeightDp(row.item.locationText, spec.subSp, Typeface.DEFAULT)
                    }
                    if (row.item.timeText.isNotEmpty()) {
                        height += CARD_LINE_GAP_DP + textHeightDp(row.item.timeText, spec.subSp, Typeface.DEFAULT)
                    }
                    height
                }

                is UpcomingFlowRow.DayHeader -> {
                    textHeightDp(row.text, spec.dayHeaderSp, medium)
                }

                is UpcomingFlowRow.More -> {
                    CARD_PAD_V_DP * 2 + textHeightDp(moreText(context, row), spec.moreSp, Typeface.DEFAULT_BOLD)
                }
            }
    }

    companion object {
        const val ACTION_WIDGET_PINNED = "com.github.echoping07.kemaolife.widget.ACTION_UPCOMING_PINNED"
        private const val REQUEST_OPEN_APP_ROOT = 2121

        /** 宿主未上报尺寸时按 2×4 竖屏的常见值兜底。 */
        private const val DEFAULT_WIDTH_DP = 320
        private const val DEFAULT_HEIGHT_DP = 160

        // 以下常量须与 widget_upcoming_*.xml 中的内边距 / 间距保持一致。
        private const val ROOT_PAD_V_DP = 12f
        private const val COLUMN_GAP_DP = 10f
        private const val HEADER_LABEL_GAP_DP = 8f
        private const val HEADER_BOTTOM_MARGIN_DP = 6f
        private const val ROW_GAP_DP = 5f
        private const val CARD_PAD_V_DP = 6f
        private const val CARD_LINE_GAP_DP = 1f

        private fun moreText(
            context: Context,
            row: UpcomingFlowRow.More,
        ): String =
            if (row.partial) {
                context.getString(R.string.widget_upcoming_more_partial, row.count)
            } else {
                context.getString(R.string.widget_upcoming_more_total, row.count)
            }

        private val worker =
            Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "upcoming-widget").apply { isDaemon = true }
            }
    }
}
