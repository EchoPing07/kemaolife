package com.github.echoping07.kemaolife.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Tabler Icons，MIT License，2dp 圆头描边。
 * 保留官方 SVG 的路径数据，仅转为 Compose path，不自行重绘。
 * 全部图标按需延迟解析（主线程访问），避免冷启动在 `<clinit>` 一次性构造全部路径。
 * https://github.com/tabler/tabler-icons/tree/main/icons/outline
 */
internal object TabIcons {
    private fun icon(name: String, paths: List<String>, filled: Boolean = false): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { data ->
                // addPath 需要 List<PathNode>；官方 SVG 路径串先由 addPathNodes 解析（VectorKt）。
                addPath(
                    pathData = addPathNodes(data),
                    fill = if (filled) SolidColor(Color.Black) else null,
                    stroke = if (filled) null else SolidColor(Color.Black),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                    pathFillType = PathFillType.NonZero,
                )
            }
        }.build()

    val Timetable: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("CalendarWeek", listOf(
            "M4 7a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-12",
            "M16 3v4", "M8 3v4", "M4 11h16",
            "M7 14h.013", "M10.01 14h.005", "M13.01 14h.005", "M16.015 14h.005",
            "M13.015 17h.005", "M7.01 17h.005", "M10.01 17h.005",
        ))
    }

    val More: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("LayoutDashboard", listOf(
            "M5 4h4a1 1 0 0 1 1 1v6a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1v-6a1 1 0 0 1 1 -1",
            "M5 16h4a1 1 0 0 1 1 1v2a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1v-2a1 1 0 0 1 1 -1",
            "M15 12h4a1 1 0 0 1 1 1v6a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1v-6a1 1 0 0 1 1 -1",
            "M15 4h4a1 1 0 0 1 1 1v2a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1v-2a1 1 0 0 1 1 -1",
        ))
    }

    val Settings: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Settings", listOf(
            "M10.325 4.317c.426 -1.756 2.924 -1.756 3.35 0a1.724 1.724 0 0 0 2.573 1.066c1.543 -.94 3.31 .826 2.37 2.37a1.724 1.724 0 0 0 1.065 2.572c1.756 .426 1.756 2.924 0 3.35a1.724 1.724 0 0 0 -1.066 2.573c.94 1.543 -.826 3.31 -2.37 2.37a1.724 1.724 0 0 0 -2.572 1.065c-.426 1.756 -2.924 1.756 -3.35 0a1.724 1.724 0 0 0 -2.573 -1.066c-1.543 .94 -3.31 -.826 -2.37 -2.37a1.724 1.724 0 0 0 -1.065 -2.572c-1.756 -.426 -1.756 -2.924 0 -3.35a1.724 1.724 0 0 0 1.066 -2.573c-.94 -1.543 .826 -3.31 2.37 -2.37c1 .608 2.296 .07 2.572 -1.065z",
            "M9 12a3 3 0 1 0 6 0a3 3 0 0 0 -6 0",
        ))
    }

    val TimetableFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("CalendarWeekFilled", listOf(
            "M16 2c.183 0 .355 .05 .502 .135l.033 .02c.28 .177 .465 .49 .465 .845v1h1a3 3 0 0 1 2.995 2.824l.005 .176v12a3 3 0 0 1 -2.824 2.995l-.176 .005h-12a3 3 0 0 1 -2.995 -2.824l-.005 -.176v-12a3 3 0 0 1 2.824 -2.995l.176 -.005h1v-1a1 1 0 0 1 .514 -.874l.093 -.046l.066 -.025l.1 -.029l.107 -.019l.12 -.007q .083 0 .161 .013l.122 .029l.04 .012l.06 .023c.328 .135 .568 .44 .61 .806l.007 .117v1h6v-1a1 1 0 0 1 1 -1m3 7h-14v9.625c0 .705 .386 1.286 .883 1.366l.117 .009h12c.513 0 .936 -.53 .993 -1.215l.007 -.16z",
            "M9.015 13a1 1 0 0 1 -1 1a1.001 1.001 0 1 1 -.005 -2c.557 0 1.005 .448 1.005 1",
            "M13.015 13a1 1 0 0 1 -1 1a1.001 1.001 0 1 1 -.005 -2c.557 0 1.005 .448 1.005 1",
            "M17.02 13a1 1 0 0 1 -1 1a1.001 1.001 0 1 1 -.005 -2c.557 0 1.005 .448 1.005 1",
            "M12.02 15a1 1 0 0 1 0 2a1.001 1.001 0 1 1 -.005 -2z",
            "M9.015 16a1 1 0 0 1 -1 1a1.001 1.001 0 1 1 -.005 -2c.557 0 1.005 .448 1.005 1",
        ), filled = true)
    }

    val MoreFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("LayoutDashboardFilled", listOf(
            "M9 3a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-4a2 2 0 0 1 -2 -2v-6a2 2 0 0 1 2 -2zm0 12a2 2 0 0 1 2 2v2a2 2 0 0 1 -2 2h-4a2 2 0 0 1 -2 -2v-2a2 2 0 0 1 2 -2zm10 -4a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-4a2 2 0 0 1 -2 -2v-6a2 2 0 0 1 2 -2zm0 -8a2 2 0 0 1 2 2v2a2 2 0 0 1 -2 2h-4a2 2 0 0 1 -2 -2v-2a2 2 0 0 1 2 -2z",
        ), filled = true)
    }

    val SettingsFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("SettingsFilled", listOf(
            "M14.647 4.081a.724 .724 0 0 0 1.08 .448c2.439 -1.485 5.23 1.305 3.745 3.744a.724 .724 0 0 0 .447 1.08c2.775 .673 2.775 4.62 0 5.294a.724 .724 0 0 0 -.448 1.08c1.485 2.439 -1.305 5.23 -3.744 3.745a.724 .724 0 0 0 -1.08 .447c-.673 2.775 -4.62 2.775 -5.294 0a.724 .724 0 0 0 -1.08 -.448c-2.439 1.485 -5.23 -1.305 -3.745 -3.744a.724 .724 0 0 0 -.447 -1.08c-2.775 -.673 -2.775 -4.62 0 -5.294a.724 .724 0 0 0 .448 -1.08c-1.485 -2.439 1.305 -5.23 3.744 -3.745a.722 .722 0 0 0 1.08 -.447c.673 -2.775 4.62 -2.775 5.294 0zm-2.647 4.919a3 3 0 1 0 0 6a3 3 0 0 0 0 -6",
        ), filled = true)
    }

    val Appearance: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Palette", listOf(
            "M12 21a9 9 0 0 1 0 -18c4.97 0 9 3.582 9 8c0 1.06 -.474 2.078 -1.318 2.828c-.844 .75 -1.989 1.172 -3.182 1.172h-2.5a2 2 0 0 0 -1 3.75a1.3 1.3 0 0 1 -1 2.25",
            "M7.5 10.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M11.5 7.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M15.5 10.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        ))
    }

    val Info: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("InfoCircle", listOf(
            "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0", "M12 9h.01", "M11 12h1v4h1",
        ))
    }

    val Version: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Tag", listOf(
            "M6.5 7.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M3 6v5.172a2 2 0 0 0 .586 1.414l7.71 7.71a2.41 2.41 0 0 0 3.408 0l5.592 -5.592a2.41 2.41 0 0 0 0 -3.408l-7.71 -7.71a2 2 0 0 0 -1.414 -.586h-5.172a3 3 0 0 0 -3 3",
        ))
    }

    val Device: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("DeviceMobile", listOf(
            "M6 5a2 2 0 0 1 2 -2h8a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2v-14",
            "M11 4h2", "M12 17v.01",
        ))
    }

    val Website: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("World", listOf(
            "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0",
            "M3.6 9h16.8", "M3.6 15h16.8",
            "M11.5 3a17 17 0 0 0 0 18", "M12.5 3a17 17 0 0 1 0 18",
        ))
    }

    val Github: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("BrandGithub", listOf(
            "M9 19c-4.3 1.4 -4.3 -2.5 -6 -3m12 5v-3.5c0 -1 .1 -1.4 -.5 -2c2.8 -.3 5.5 -1.4 5.5 -6a4.6 4.6 0 0 0 -1.3 -3.2a4.2 4.2 0 0 0 -.1 -3.2s-1.1 -.3 -3.5 1.3a12.3 12.3 0 0 0 -6.2 0c-2.4 -1.6 -3.5 -1.3 -3.5 -1.3a4.2 4.2 0 0 0 -.1 3.2a4.6 4.6 0 0 0 -1.3 3.2c0 4.6 2.7 5.7 5.5 6c-.6 .6 -.6 1.2 -.5 2v3.5",
        ))
    }

    val License: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("License", listOf(
            "M15 21h-9a3 3 0 0 1 -3 -3v-1h10v2a2 2 0 0 0 4 0v-14a2 2 0 1 1 2 2h-2m2 -4h-11a3 3 0 0 0 -3 3v11",
            "M9 7h4", "M9 11h4",
        ))
    }

    val Campus: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Wifi", listOf(
            "M12 18h.01", "M9.172 15.172a4 4 0 0 1 5.656 0",
            "M6.343 12.343a8 8 0 0 1 11.314 0",
            "M3.515 9.515c4.686 -4.687 12.284 -4.687 17 0",
        ))
    }

    val Eye: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Eye", listOf(
            "M10 12a2 2 0 1 0 4 0a2 2 0 0 0 -4 0",
            "M21 12c-2.4 4 -5.4 6 -9 6c-3.6 0 -6.6 -2 -9 -6c2.4 -4 5.4 -6 9 -6c3.6 0 6.6 2 9 6",
        ))
    }

    val EyeOff: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("EyeOff", listOf(
            "M10.585 10.587a2 2 0 0 0 2.829 2.828",
            "M16.681 16.673a8.717 8.717 0 0 1 -4.681 1.327c-3.6 0 -6.6 -2 -9 -6c1.272 -2.12 2.712 -3.678 4.32 -4.674m2.86 -1.146a9.055 9.055 0 0 1 1.82 -.18c3.6 0 6.6 2 9 6c-.666 1.11 -1.379 2.067 -2.138 2.87",
            "M3 3l18 18",
        ))
    }

    val User: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("User", listOf(
            "M8 7a4 4 0 1 0 8 0a4 4 0 0 0 -8 0",
            "M6 21v-2a4 4 0 0 1 4 -4h4a4 4 0 0 1 4 4v2",
        ))
    }

    val Lock: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Lock", listOf(
            "M5 13a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6",
            "M11 16a1 1 0 1 0 2 0a1 1 0 0 0 -2 0",
            "M8 11v-4a4 4 0 1 1 8 0v4",
        ))
    }

    // Tabler outline/school.svg：底栏「教务」未选中态及学校代码输入框图标。
    val School: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("School", listOf(
            "M22 9l-10 -4l-10 4l10 4l10 -4v6",
            "M6 10.6v5.4a6 3 0 0 0 12 0v-5.4",
        ))
    }

    // Tabler filled/school.svg：底栏「教务」选中态图标。
    val SchoolFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("SchoolFilled", listOf(
            "M19 13.431v2.569c0 2.398 -3.205 4 -7 4s-7 -1.602 -7 -4v-2.569l5.886 2.354a3 3 0 0 0 2.011 .078l.217 -.078zm2 -2.955l-8.629 3.452a1 1 0 0 1 -.742 0l-10 -4c-.839 -.335 -.839 -1.521 0 -1.856l10 -4a1 1 0 0 1 .245 -.064l.126 -.008l.126 .008a1 1 0 0 1 .245 .064l10.032 4.013l.108 .055l.099 .068l.088 .076l.075 .082l.035 .044l.073 .115l.052 .115l.034 .102l.025 .135l.006 .058l.002 6.065a1 1 0 0 1 -2 0z",
        ), filled = true)
    }

    // Tabler outline/award.svg：教务「课程成绩」入口图标。
    val Award: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Award", listOf(
            "M6 9a6 6 0 1 0 12 0a6 6 0 1 0 -12 0",
            "M12 15l3.4 5.89l1.598 -3.233l3.598 .232l-3.4 -5.889",
            "M6.802 12l-3.4 5.89l3.598 -.233l1.598 3.232l3.4 -5.889",
        ))
    }

    val Fingerprint: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Fingerprint", listOf(
            "M18.9 7a8 8 0 0 1 1.1 5v1a6 6 0 0 0 .8 3",
            "M8 11a4 4 0 0 1 8 0v1a10 10 0 0 0 2 6",
            "M12 11v2a14 14 0 0 0 2.5 8",
            "M8 15a18 18 0 0 0 1.8 6",
            "M4.9 19a22 22 0 0 1 -.9 -7v-1a8 8 0 0 1 12 -6.95",
        ))
    }

    // 全应用统一使用 Tabler 路径，不额外引入 material-icons 依赖（AGENTS A5）。
    val Bolt: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Bolt", listOf(
            "M13 3v7h6l-8 11v-7h-6l8 -11z",
        ))
    }

    val AlertCircle: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("AlertCircle", listOf(
            "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0",
            "M12 8v4",
            "M12 16h.01",
        ))
    }

    val Clock: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Clock", listOf(
            "M12 12m-9 0a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
            "M12 7v5l3 3",
        ))
    }

    val Clear: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("X", listOf(
            "M18 6l-12 12",
            "M6 6l12 12",
        ))
    }

    val Refresh: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Refresh", listOf(
            "M20 11a8.1 8.1 0 0 0 -15.5 -2m-.5 -4v4h4",
            "M4 13a8.1 8.1 0 0 0 15.5 2m.5 4v-4h-4",
        ))
    }

    // Tabler `device-floppy`：设置二级页右下角悬浮保存按钮。
    val Save: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("DeviceFloppy", listOf(
            "M6 4h10l4 4v10a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2",
            "M10 14a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M14 4l0 4l-6 0l0 -4",
        ))
    }

    val Check: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Check", listOf("M5 12l5 5l10 -10"))
    }

    val CircleCheck: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("CircleCheck", listOf(
            "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
            "M9 12l2 2l4 -4",
        ))
    }

    val ChevronRight: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("ChevronRight", listOf("M9 6l6 6l-6 6"))
    }

    // Tabler `chevron-down`：展开/收起指示箭头。
    val ChevronDown: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("ChevronDown", listOf("M6 9l6 6l6 -6"))
    }

    val ArrowLeft: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("ArrowLeft", listOf(
            "M5 12l14 0", "M5 12l6 6", "M5 12l6 -6",
        ))
    }

    val ExclamationMark: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("ExclamationMark", listOf("M12 19v.01", "M12 15v-10"))
    }

    val PlugConnected: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("PlugConnected", listOf(
            "M7 12l5 5l-1.5 1.5a3.536 3.536 0 1 1 -5 -5l1.5 -1.5",
            "M17 12l-5 -5l1.5 -1.5a3.536 3.536 0 1 1 5 5l-1.5 1.5",
            "M3 21l2.5 -2.5", "M18.5 5.5l2.5 -2.5", "M10 11l-2 2", "M13 14l-2 2",
        ))
    }

    // Tabler outline/login.svg：箭头向矩形内进入。
    val Login: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Login", listOf(
            "M15 8v-2a2 2 0 0 0 -2 -2h-7a2 2 0 0 0 -2 2v12a2 2 0 0 0 2 2h7a2 2 0 0 0 2 -2v-2",
            "M21 12h-13l3 -3", "M11 15l-3 -3",
        ))
    }

    val Logout: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Logout", listOf(
            "M14 8v-2a2 2 0 0 0 -2 -2h-7a2 2 0 0 0 -2 2v12a2 2 0 0 0 2 2h7a2 2 0 0 0 2 -2v-2",
            "M7 12h14", "M18 9l3 3l-3 3",
        ))
    }

    val Moon: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Moon", listOf(
            "M12 3c.132 0 .263 0 .393 0a7.5 7.5 0 0 0 7.92 12.446a9 9 0 1 1 -8.313 -12.454z",
        ))
    }

    // Tabler `sun`：颜色模式「浅色」段图标（保留官方路径坐标）。
    val Sun: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Sun", listOf(
            "M12 12m-4 0a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
            "M3 12h1", "M12 3v1", "M20 12h1", "M12 20v1",
            "M5.6 5.6l.7 .7", "M18.4 5.6l-.7 .7",
            "M17.7 17.7l.7 .7", "M6.3 17.7l-.7 .7",
        ))
    }

    // Tabler `contrast`：颜色模式入口（官方路径，右半圆为 5 半径的月牙内轮廓）。
    val Contrast: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Contrast", listOf(
            "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M12 17a5 5 0 0 0 0 -10v10",
        ))
    }

    // Tabler `bug`：日志页（请求记录）入口。
    val Bug: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Bug", listOf(
            "M9 9v-1a3 3 0 0 1 6 0v1",
            "M8 9h8a6 6 0 0 1 1 3v3a5 5 0 0 1 -10 0v-3a6 6 0 0 1 1 -3",
            "M3 13h4", "M17 13h4",
            "M12 20v-6",
            "M4 19l3.35 -2", "M20 19l-3.35 -2",
            "M4 7l3.75 2.4", "M20 7l-3.75 2.4",
        ))
    }

    // Tabler `share-2`：设置页「分享」（箭头从方框向外）。
    val Share: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Share2", listOf(
            "M8 9h-1a2 2 0 0 0 -2 2v8a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-8a2 2 0 0 0 -2 -2h-1",
            "M12 14v-11",
            "M9 6l3 -3l3 3",
        ))
    }

    // Tabler `brand-qq`：设置页「交流」入口（跳 QQ 交流群）。
    val QQ: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("BrandQQ", listOf(
            "M6 9.748a14.716 14.716 0 0 0 11.995 -.052c.275 -9.236 -11.104 -11.256 -11.995 .052",
            "M18 10c.984 2.762 1.949 4.765 2 7.153c.014 .688 -.664 1.346 -1.184 .303c-.346 -.696 -.952 -1.181 -1.816 -1.456",
            "M17 16c.031 1.831 .147 3.102 -1 4",
            "M8 20c-1.099 -.87 -.914 -2.24 -1 -4",
            "M6 10c-.783 2.338 -1.742 4.12 -1.968 6.43c-.217 2.227 .716 1.644 1.16 .917c.296 -.487 .898 -.934 1.808 -1.347",
            "M15.898 13l-.476 -2",
            "M8 20l-1.5 1c-.5 .5 -.5 1 .5 1h10c1 0 1 -.5 .5 -1l-1.5 -1",
            "M12.75 7a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M9.25 7a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        ))
    }

    // Tabler `trash`：日志页右上角的清空按钮。
    val Trash: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Trash", listOf(
            "M4 7h16",
            "M10 11v6", "M14 11v6",
            "M5 7l1 12a2 2 0 0 0 2 2h8a2 2 0 0 0 2 -2l1 -12",
            "M9 7v-3a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v3",
        ))
    }

    // Tabler `download`：导出课表（导出到用户选定的文件位置）。
    val Export: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Download", listOf(
            "M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2 -2v-2",
            "M7 11l5 5l5 -5",
            "M12 4l0 12",
        ))
    }

    // Tabler `brand-taobao`：服务页「淘宝身份码」图标。
    val BrandTaobao: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("BrandTaobao", listOf(
            "M2 5c.968 .555 1.335 1.104 2 2",
            "M2 10c5.007 3.674 2.85 6.544 0 10",
            "M10 4c-.137 4.137 -2.258 5.286 -3.709 6.684",
            "M10 6c2.194 -.8 3.736 -.852 6.056 -.993c4.206 -.158 5.523 2.264 5.803 5.153c.428 4.396 -.077 7.186 -2.117 9.298c-1.188 1.23 -3.238 2.62 -7.207 .259",
            "M11 10h6",
            "M13 10v6.493",
            "M8 13h10",
            "M16 15.512l.853 1.72",
            "M16.5 17c-1.145 .361 -7 3 -8.5 -.5",
            "M11.765 8.539l-1.765 2.461",
        ))
    }

    // 拼多多品牌轮廓图标（24×24、2dp 圆头描边，与 Tabler 图标族统一）：服务页「拼多多身份码」图标。
    val BrandPinduoduo: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("BrandPinduoduo", listOf(
            "M12 7l-3.36 -2.35q-1.64 -1.15 -3.28 0l-1.72 1.2q-1.64 1.15 -1.64 3.15v3q0 2 1.64 3.15l6.56 4.59q1.8 1.26 3.6 0l6.56 -4.59q1.64 -1.15 1.64 -3.15v-3q0 -2 -1.64 -3.15l-1.72 -1.2q-1.64 -1.15 -3.28 0z",
            "M12 7l2.95 2.07q2.05 1.43 0 2.86l-1.15 .81q-1.8 1.26 -3.6 0l-1.15 -.81q-2.05 -1.43 0 -2.86z",
        ))
    }

    // Tabler `link`：拼多多没有品牌图标，取件码跳转用通用链接图标。
    val Link: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Link", listOf(
            "M9 15l6 -6",
            "M11 6l.463 -.536a5 5 0 0 1 7.071 7.072l-.534 .464",
            "M13 18l-.397 .534a5.068 5.068 0 0 1 -7.127 0a4.972 4.972 0 0 1 0 -7.071l.524 -.463",
        ))
    }

    // Tabler `qrcode`：拼多多取件码桌面快捷方式菜单图标。
    val Qrcode: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Qrcode", listOf(
            "M4 5a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
            "M7 17v.01",
            "M14 5a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
            "M7 7v.01",
            "M4 15a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
            "M17 7v.01",
            "M14 14h3", "M20 14v.01", "M14 14v3", "M14 20h3", "M17 17h3", "M20 17v3",
        ))
    }

    // Tabler `layout-grid-add`：更多页取件码卡片右上角「添加到桌面」纯图标按钮。
    val LayoutGridAdd: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("LayoutGridAdd", listOf(
            "M4 5a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -4",
            "M14 5a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -4",
            "M4 15a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1l0 -4",
            "M14 17h6",
            "M17 14v6",
        ))
    }

    // Tabler `plus`：添加到桌面弹层条目右侧操作图标。
    val Plus: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Plus", listOf(
            "M12 5l0 14",
            "M5 12l14 0",
        ))
    }

    // Tabler `hand-move`：设置「个性化」组「预测性返回手势」开关图标。
    val HandMove: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("HandMove", listOf(
            "M8 13v-8.5a1.5 1.5 0 0 1 3 0v7.5",
            "M11 11.5v-2a1.5 1.5 0 0 1 3 0v2.5",
            "M14 10.5a1.5 1.5 0 0 1 3 0v1.5",
            "M17 11.5a1.5 1.5 0 0 1 3 0v4.5a6 6 0 0 1 -6 6h-2h.208a6 6 0 0 1 -5.012 -2.7l-.196 -.3c-.312 -.479 -1.407 -2.388 -3.286 -5.728a1.5 1.5 0 0 1 .536 -2.022a1.867 1.867 0 0 1 2.28 .28l1.47 1.47",
            "M2.541 5.594a13.487 13.487 0 0 1 2.46 -1.427",
            "M14 3.458c1.32 .354 2.558 .902 3.685 1.612",
        ))
    }

    // Tabler outline/building.svg：教务「空教室」入口与教学楼选择图标。
    val Building: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Building", listOf(
            "M3 21l18 0",
            "M9 8l1 0", "M9 12l1 0", "M9 16l1 0",
            "M14 8l1 0", "M14 12l1 0", "M14 16l1 0",
            "M5 21v-16a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v16",
        ))
    }

    // Tabler outline/trophy.svg：教务「十项全能」入口图标。
    val Trophy: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Trophy", listOf(
            "M8 21l8 0",
            "M12 17l0 4",
            "M7 4l10 0",
            "M17 4v8a5 5 0 0 1 -10 0v-8",
            "M5 9m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M19 9m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
        ))
    }

    // Tabler outline/search.svg：空教室关键字搜索框前置图标。
    val Search: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Search", listOf(
            "M10 10m-7 0a7 7 0 1 0 14 0a7 7 0 1 0 -14 0",
            "M21 21l-6 -6",
        ))
    }

    // Tabler outline/map-pin.svg：空教室校区选择器图标。
    val MapPin: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("MapPin", listOf(
            "M9 11a3 3 0 1 0 6 0a3 3 0 0 0 -6 0",
            "M17.657 16.657l-4.243 4.243a2 2 0 0 1 -2.827 0l-4.244 -4.243a8 8 0 1 1 11.314 0z",
        ))
    }

    // Tabler outline/alert-triangle.svg：十项全能缺分与必修预警卡片图标。
    val AlertTriangle: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("AlertTriangle", listOf(
            "M12 9v4",
            "M10.363 3.591l-8.106 13.534a1.914 1.914 0 0 0 1.636 2.871h16.214a1.914 1.914 0 0 0 1.636 -2.87l-8.106 -13.536a1.914 1.914 0 0 0 -3.274 0z",
            "M12 16h.01",
        ))
    }

    // Tabler outline/apps.svg：底栏「服务」未选中态图标。
    val Services: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Apps", listOf(
            "M4 4m0 1a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
            "M4 14m0 1a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
            "M14 14m0 1a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
            "M14 7l6 0",
            "M17 4l0 6",
        ))
    }

    // Tabler filled/apps.svg：底栏「服务」选中态图标。
    val ServicesFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("AppsFilled", listOf(
            "M9 3h-4a2 2 0 0 0 -2 2v4a2 2 0 0 0 2 2h4a2 2 0 0 0 2 -2v-4a2 2 0 0 0 -2 -2z",
            "M9 13h-4a2 2 0 0 0 -2 2v4a2 2 0 0 0 2 2h4a2 2 0 0 0 2 -2v-4a2 2 0 0 0 -2 -2z",
            "M19 13h-4a2 2 0 0 0 -2 2v4a2 2 0 0 0 2 2h4a2 2 0 0 0 2 -2v-4a2 2 0 0 0 -2 -2z",
            "M17 3a1 1 0 0 1 .993 .883l.007 .117v2h2a1 1 0 0 1 .117 1.993l-.117 .007h-2v2a1 1 0 0 1 -1.993 .117l-.007 -.117v-2h-2a1 1 0 0 1 -.117 -1.993l.117 -.007h2v-2a1 1 0 0 1 1 -1z",
        ), filled = true)
    }

    // Tabler outline/book.svg：图书馆「找书」与服务入口图标。
    val Book: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Book", listOf(
            "M3 19a9 9 0 0 1 9 0a9 9 0 0 1 9 0",
            "M3 6a9 9 0 0 1 9 0a9 9 0 0 1 9 0",
            "M3 6l0 13",
            "M12 6l0 13",
            "M21 6l0 13",
        ))
    }

    // Tabler outline/books.svg：图书馆「书架」图标。
    val Books: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Books", listOf(
            "M5 4m0 1a1 1 0 0 1 1 -1h2a1 1 0 0 1 1 1v14a1 1 0 0 1 -1 1h-2a1 1 0 0 1 -1 -1z",
            "M9 4m0 1a1 1 0 0 1 1 -1h2a1 1 0 0 1 1 1v14a1 1 0 0 1 -1 1h-2a1 1 0 0 1 -1 -1z",
            "M5 8h4",
            "M9 16h4",
            "M13.803 4.56l2.184 -.53c.562 -.135 1.133 .19 1.282 .732l3.695 13.418a1.02 1.02 0 0 1 -.634 1.219l-.133 .041l-2.184 .53c-.562 .135 -1.133 -.19 -1.282 -.732l-3.695 -13.418a1.02 1.02 0 0 1 .634 -1.219l.133 -.041z",
            "M14 9l4 -1",
            "M16 16l3.923 -.98",
        ))
    }

    // Tabler outline/bookmark.svg：图书馆「借阅」与收藏书目图标。
    val Bookmark: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Bookmark", listOf(
            "M18 7v14l-6 -4l-6 4v-14a4 4 0 0 1 4 -4h4a4 4 0 0 1 4 4z",
        ))
    }

    // Tabler outline/pencil.svg：编辑个人书架图标。
    val Pencil: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Pencil", listOf(
            "M4 20h4l10.5 -10.5a2.828 2.828 0 1 0 -4 -4l-10.5 10.5v4",
            "M13.5 6.5l4 4",
        ))
    }

    // Tabler outline/chevron-left.svg：分页上一页图标。
    val ChevronLeft: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("ChevronLeft", listOf("M15 6l-6 6l6 6"))
    }

    // Tabler outline/copy.svg：接入详情底部弹层条目复制提示图标。
    val Copy: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Copy", listOf(
            "M7 7m0 2.667a2.667 2.667 0 0 1 2.667 -2.667h8.666a2.667 2.667 0 0 1 2.667 2.667v8.666a2.667 2.667 0 0 1 -2.667 2.667h-8.666a2.667 2.667 0 0 1 -2.667 -2.667z",
            "M4.012 16.737a2.005 2.005 0 0 1 -1.012 -1.737v-10c0 -1.1 .9 -2 2 -2h10c.75 0 1.158 .385 1.5 1",
        ))
    }

    // Tabler outline/dots-vertical.svg：NFC 条目右侧「更多」管理按钮图标。
    val DotsVertical: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("DotsVertical", listOf(
            "M12 12m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M12 19m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M12 5m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        ))
    }

    // Tabler outline/nfc.svg：NFC 扫卡提示与默认图标（路径复用 NfcIconCatalog 单一数据源）。
    val Nfc: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        icon("Nfc", NfcIconCatalog.pathsFor(com.github.echoping07.kemaolife.data.NfcIconKey.NFC))
    }
}
