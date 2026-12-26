package com.github.echoping07.kemaolife.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * 课表色块配色：一个课程固定一种颜色，三端不需要约定，本端按课程名散列。
 *
 * 为什么按课程名散列而不是按节次：同一个课程一天里可能出现在两个时段
 * （例如上午第 1-2 节、下午第 7-8 节），按课程上色才能一眼认出「这是同一门课」。
 *
 * 用规范化后的 `String.hashCode()` 叠加 32 位雪崩混合是安全的：
 * 算法跨设备跨版本结果一致，同时把相邻/短中文课名打散到 16 个均布色系中，
 * 显著降低撞色概率，且无需持久化或跨页面同步状态。
 *
 * 全部色值按 CIE L* Tone 统一预计算（浅色 `container` T=89 / `onContainer` T=24，
 * 深色 `container` T=25 / `onContainer` T=89），保证 16 个色系清透柔和、对比度与
 * 明暗节奏一致，同时避免桌面小组件冷启动产生浮点运算开销。
 */
@Immutable
internal data class CoursePalette(val container: Color, val onContainer: Color)

private data class CourseColorPair(val containerArgb: Int, val onContainerArgb: Int)

private val LightColorPairs = listOf(
    CourseColorPair(0xFFF8D8DB.toInt(), 0xFF672027.toInt()), // 绯红
    CourseColorPair(0xFFF7D9D2.toInt(), 0xFF5F291C.toInt()), // 珊瑚
    CourseColorPair(0xFFF6DAC6.toInt(), 0xFF533117.toInt()), // 蜜桃
    CourseColorPair(0xFFF2DDB7.toInt(), 0xFF483615.toInt()), // 杏黄
    CourseColorPair(0xFFEDE0A8.toInt(), 0xFF413815.toInt()), // 奶油
    CourseColorPair(0xFFD1E7B9.toInt(), 0xFF2E3E1C.toInt()), // 青柠
    CourseColorPair(0xFFC5E9C6.toInt(), 0xFF1E4020.toInt()), // 新芽
    CourseColorPair(0xFFBFE9D7.toInt(), 0xFF1D3F31.toInt()), // 薄荷
    CourseColorPair(0xFFBBE8E7.toInt(), 0xFF1B3E3D.toInt()), // 海盐
    CourseColorPair(0xFFC7E4F1.toInt(), 0xFF1C3D4C.toInt()), // 晴空
    CourseColorPair(0xFFD1E1F6.toInt(), 0xFF1F3A5F.toInt()), // 天蓝
    CourseColorPair(0xFFDBDEF7.toInt(), 0xFF2A317A.toInt()), // 霁蓝
    CourseColorPair(0xFFE3DBF7.toInt(), 0xFF3F2A79.toInt()), // 薰衣
    CourseColorPair(0xFFECDAF5.toInt(), 0xFF512766.toInt()), // 丁香
    CourseColorPair(0xFFF4D6F1.toInt(), 0xFF5C2356.toInt()), // 梅紫
    CourseColorPair(0xFFF6D8E6.toInt(), 0xFF622140.toInt()), // 樱粉
)

private val DarkColorPairs = listOf(
    CourseColorPair(0xFF5F2B30.toInt(), 0xFFF0DADD.toInt()), // 绯红
    CourseColorPair(0xFF593126.toInt(), 0xFFEFDCD7.toInt()), // 珊瑚
    CourseColorPair(0xFF4F3622.toInt(), 0xFFEDDCD0.toInt()), // 蜜桃
    CourseColorPair(0xFF473A20.toInt(), 0xFFE9DECA.toInt()), // 杏黄
    CourseColorPair(0xFF423B20.toInt(), 0xFFE6E0C5.toInt()), // 奶油
    CourseColorPair(0xFF314021.toInt(), 0xFFD7E5C7.toInt()), // 青柠
    CourseColorPair(0xFF224223.toInt(), 0xFFCBE6CC.toInt()), // 新芽
    CourseColorPair(0xFF204233.toInt(), 0xFFC8E7D9.toInt()), // 薄荷
    CourseColorPair(0xFF1F403F.toInt(), 0xFFC6E6E5.toInt()), // 海盐
    CourseColorPair(0xFF223F4B.toInt(), 0xFFCEE3EB.toInt()), // 晴空
    CourseColorPair(0xFF273C5A.toInt(), 0xFFD6E1EF.toInt()), // 天蓝
    CourseColorPair(0xFF31366D.toInt(), 0xFFDDDFF1.toInt()), // 霁蓝
    CourseColorPair(0xFF41316C.toInt(), 0xFFE2DDF1.toInt()), // 薰衣
    CourseColorPair(0xFF502D61.toInt(), 0xFFE9DBEF.toInt()), // 丁香
    CourseColorPair(0xFF582A54.toInt(), 0xFFEFDAED.toInt()), // 梅紫
    CourseColorPair(0xFF5E2A42.toInt(), 0xFFF0D9E4.toInt()), // 樱粉
)

private val LightBarColors = listOf(
    0xFFDF626F.toInt(), // 绯红
    0xFFDE6F54.toInt(), // 珊瑚
    0xFFDF8A49.toInt(), // 蜜桃
    0xFFD9A036.toInt(), // 杏黄
    0xFFD1B32E.toInt(), // 奶油
    0xFF84BF40.toInt(), // 青柠
    0xFF3EBB43.toInt(), // 新芽
    0xFF37B980.toInt(), // 薄荷
    0xFF35BBB6.toInt(), // 海盐
    0xFF41A7D2.toInt(), // 晴空
    0xFF568EDC.toInt(), // 天蓝
    0xFF6E78DD.toInt(), // 霁蓝
    0xFF8F73DE.toInt(), // 薰衣
    0xFFB56ED8.toInt(), // 丁香
    0xFFD666CB.toInt(), // 梅紫
    0xFFDD649D.toInt(), // 樱粉
)

private val DarkBarColors = listOf(
    0xFFEC8D97.toInt(), // 绯红
    0xFFEC9883.toInt(), // 珊瑚
    0xFFEDAB78.toInt(), // 蜜桃
    0xFFE8BC68.toInt(), // 杏黄
    0xFFE5CD61.toInt(), // 奶油
    0xFFA4D56C.toInt(), // 青柠
    0xFF6CD56F.toInt(), // 新芽
    0xFF62D5A3.toInt(), // 薄荷
    0xFF60D7D3.toInt(), // 海盐
    0xFF72C2E4.toInt(), // 晴空
    0xFF84AFEB.toInt(), // 天蓝
    0xFF949BEB.toInt(), // 霁蓝
    0xFFAE98EB.toInt(), // 薰衣
    0xFFCD96E8.toInt(), // 丁香
    0xFFE792DF.toInt(), // 梅紫
    0xFFEB8EBA.toInt(), // 樱粉
)

private val LightPalettes by lazy(LazyThreadSafetyMode.NONE) {
    LightColorPairs.map { CoursePalette(Color(it.containerArgb), Color(it.onContainerArgb)) }
}
private val DarkPalettes by lazy(LazyThreadSafetyMode.NONE) {
    DarkColorPairs.map { CoursePalette(Color(it.containerArgb), Color(it.onContainerArgb)) }
}

internal const val COURSE_COLOR_BUCKET_COUNT = 16

internal fun courseColorIndex(name: String): Int {
    var h = name.trim().hashCode()
    // Murmur3 风格的 32 位终结混合，避免 Java String.hashCode() 对相近短名聚集在少数桶。
    h = h xor (h ushr 16)
    h *= 0x7FEB352D
    h = h xor (h ushr 15)
    h *= 0x846CA68B.toInt()
    h = h xor (h ushr 16)
    return (h and Int.MAX_VALUE) % LightColorPairs.size
}

/** 按课程名取一个稳定配色，直接读取主题解析出的深浅色状态。 */
@Composable
internal fun coursePalette(name: String): CoursePalette {
    val palettes = if (LocalIsDarkTheme.current) DarkPalettes else LightPalettes
    return palettes[courseColorIndex(name)]
}

/**
 * 桌面小组件课程左侧竖条色值（ARGB）：
 * 复用与主课表完全相同的课程名散列索引与 16 个色系，但使用专为 4dp 细条调优的中高明度强调色：
 * 主课表浅色 `onContainer` 是高对比正文深色，落在 4dp 细条上近乎纯黑难以分辨色相；
 * 深色 `onContainer` 则偏淡白。独立强调色阶既保留同课程同色系，又在浅/深色卡片上清晰可辨，
 * 同时避免小组件冷启动初始化 Compose 图形色彩空间。
 */
internal fun courseBarColorArgb(name: String, dark: Boolean): Int {
    val colors = if (dark) DarkBarColors else LightBarColors
    return colors[courseColorIndex(name)]
}

internal fun courseContainerPairArgb(index: Int, dark: Boolean): Pair<Int, Int> {
    val pair = (if (dark) DarkColorPairs else LightColorPairs)[index]
    return pair.containerArgb to pair.onContainerArgb
}
