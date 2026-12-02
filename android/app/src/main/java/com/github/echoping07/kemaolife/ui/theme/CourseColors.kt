package com.github.echoping07.kemaolife.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * 课表色块配色：一个课程固定一种颜色，三端不需要约定，本端按课程名散列。
 *
 * 为什么按课程名散列而不是按节次：同一个课程一天里可能出现在两个时段
 * （例如上午第 1-2 节、下午第 7-8 节），按课程上色才能一眼认出「这是同一门课」。
 *
 * 用 `String.hashCode()` 是安全的：Java 规定它的算法，跨设备跨版本结果一致，
 * 不会出现「同一个课程今天红明天绿」。
 */
@Immutable
internal data class CoursePalette(val container: Color, val onContainer: Color)

private data class CourseColorPair(val containerArgb: Int, val onContainerArgb: Int)

private val LightColorPairs = listOf(
    CourseColorPair(0xFFFFD9DC.toInt(), 0xFF6E1220.toInt()), // 玫瑰
    CourseColorPair(0xFFFFE0CC.toInt(), 0xFF6B2E00.toInt()), // 蜜桃
    CourseColorPair(0xFFFFEFC1.toInt(), 0xFF4F3B00.toInt()), // 琥珀
    CourseColorPair(0xFFDDF3D0.toInt(), 0xFF1F4113.toInt()), // 新芽
    CourseColorPair(0xFFC9F1E3.toInt(), 0xFF00382C.toInt()), // 薄荷
    CourseColorPair(0xFFCFE7FF.toInt(), 0xFF0A3557.toInt()), // 天蓝
    CourseColorPair(0xFFE3DDFF.toInt(), 0xFF2B1F63.toInt()), // 淡紫
    CourseColorPair(0xFFFBD9EE.toInt(), 0xFF571B44.toInt()), // 樱粉
)

private val DarkColorPairs = listOf(
    CourseColorPair(0xFF5C2A31.toInt(), 0xFFFFD9DC.toInt()),
    CourseColorPair(0xFF5C3A22.toInt(), 0xFFFFE0CC.toInt()),
    CourseColorPair(0xFF4C3C10.toInt(), 0xFFFFEFC1.toInt()),
    CourseColorPair(0xFF2C4A1E.toInt(), 0xFFDDF3D0.toInt()),
    CourseColorPair(0xFF0E4A3C.toInt(), 0xFFC9F1E3.toInt()),
    CourseColorPair(0xFF1C3F5C.toInt(), 0xFFCFE7FF.toInt()),
    CourseColorPair(0xFF3A2F6E.toInt(), 0xFFE3DDFF.toInt()),
    CourseColorPair(0xFF542441.toInt(), 0xFFFBD9EE.toInt()),
)

private val LightPalettes by lazy(LazyThreadSafetyMode.NONE) {
    LightColorPairs.map { CoursePalette(Color(it.containerArgb), Color(it.onContainerArgb)) }
}
private val DarkPalettes by lazy(LazyThreadSafetyMode.NONE) {
    DarkColorPairs.map { CoursePalette(Color(it.containerArgb), Color(it.onContainerArgb)) }
}

private fun courseColorIndex(name: String): Int =
    (name.hashCode() and Int.MAX_VALUE) % LightColorPairs.size

/** 按课程名取一个稳定配色，跟随应用当前色彩模式（而非仅系统深色）。 */
@Composable
internal fun coursePalette(name: String): CoursePalette {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palettes = if (dark) DarkPalettes else LightPalettes
    return palettes[courseColorIndex(name)]
}

/**
 * 桌面小组件课程左侧竖条色值（ARGB）：
 * 复用与主课表完全相同的课程名散列索引；在浅色/深色卡片上统一取 `onContainer`，
 * 既保持同课程同色系，又避免小组件冷启动初始化 Compose 图形色彩空间。
 */
internal fun courseBarColorArgb(name: String, dark: Boolean): Int {
    val pairs = if (dark) DarkColorPairs else LightColorPairs
    return pairs[courseColorIndex(name)].onContainerArgb
}
