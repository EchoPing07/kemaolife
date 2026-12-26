package com.github.echoping07.kemaolife.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseColorsTest {
    @Test
    fun `courseColorIndex trims whitespace and spreads across all 16 buckets`() {
        assertEquals(courseColorIndex("数据结构"), courseColorIndex("  数据结构\t"))
        assertEquals(courseColorIndex("高等数学"), courseColorIndex("高等数学 "))

        val buckets = (0 until 256).map { courseColorIndex("课程$it") }.toSet()
        assertEquals(COURSE_COLOR_BUCKET_COUNT, buckets.size)
        assertTrue(buckets.all { it in 0 until COURSE_COLOR_BUCKET_COUNT })
    }

    @Test
    fun `light and dark course palettes keep uniform M3 Pastel contrast`() {
        val white = 0xFFFFFFFF.toInt()
        val darkCanvas = 0xFF0F1113.toInt()

        for (index in 0 until COURSE_COLOR_BUCKET_COUNT) {
            val (lightBg, lightFg) = courseContainerPairArgb(index, dark = false)
            val (darkBg, darkFg) = courseContainerPairArgb(index, dark = true)

            assertEquals(0xFF, (lightBg ushr 24) and 0xFF)
            assertEquals(0xFF, (lightFg ushr 24) and 0xFF)
            assertEquals(0xFF, (darkBg ushr 24) and 0xFF)
            assertEquals(0xFF, (darkFg ushr 24) and 0xFF)

            val lightTextContrast = CustomThemePalette.contrastRatio(lightBg, lightFg)
            val lightSurfaceContrast = CustomThemePalette.contrastRatio(lightBg, white)
            assertTrue(
                "浅色桶 $index 正文对比度不足: $lightTextContrast",
                lightTextContrast >= 7.0,
            )
            assertTrue(
                "浅色桶 $index 与白卡区分度偏弱: $lightSurfaceContrast",
                lightSurfaceContrast in 1.28..1.42,
            )

            val darkTextContrast = CustomThemePalette.contrastRatio(darkBg, darkFg)
            val darkSurfaceContrast = CustomThemePalette.contrastRatio(darkBg, darkCanvas)
            assertTrue(
                "深色桶 $index 正文对比度不足: $darkTextContrast",
                darkTextContrast >= 7.0,
            )
            assertTrue(
                "深色桶 $index 与暗底区分度不均: $darkSurfaceContrast",
                darkSurfaceContrast in 1.60..1.85,
            )
        }
    }
}
