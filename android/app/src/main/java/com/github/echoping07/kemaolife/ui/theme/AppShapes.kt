package com.github.echoping07.kemaolife.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * MD3 Expressive（material3 1.5.0）完整的 8 档 Shapes 阶梯（外加 `0.dp` 与 `CircleShape` 构成 10 档）。
 *
 * 严格对齐官方 M3E Token：
 * `extraSmall(4dp)` / `small(8dp)` / `medium(12dp)` / `large(16dp)` /
 * `largeIncreased(20dp)` / `extraLarge(28dp)` / `extraLargeIncreased(32dp)` / `extraExtraLarge(48dp)`。
 * 嵌套圆角须遵循光学同心公式 `inner = outer - padding`。
 */
internal val AppM3EShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
    largeIncreased = RoundedCornerShape(20.dp),
    extraLargeIncreased = RoundedCornerShape(32.dp),
    extraExtraLarge = RoundedCornerShape(48.dp),
)
