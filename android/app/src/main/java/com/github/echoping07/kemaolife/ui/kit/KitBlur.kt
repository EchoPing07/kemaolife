package com.github.echoping07.kemaolife.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported

/**
 * 壳层（`HomeShell`）专用的底栏模糊背景录制源，与各页面顶栏的 `pageBackdrop` 严格隔离，
 * 防止混搭模式或嵌套 Scaffold 中发生自采样循环。
 */
internal val LocalShellBackdrop = compositionLocalOf<LayerBackdrop?> { null }

/** 默认顶栏 / 贴底栏材质模糊半径（单位 dp，符合 Miuix 0.9.5-rc06 `textureBlur` 契约）。 */
internal val DefaultMiuixBlurRadius: Dp = 25.dp

/** 运行时检查设备是否支持 AGSL `RuntimeShader`（Android 13+，用于外观页置灰与模糊管线门控）。 */
internal fun isMiuixBlurSupported(): Boolean = isRuntimeShaderSupported()

/**
 * 按需创建页面或壳层的 `LayerBackdrop`：
 * - 关闭或 API < 33 时返回 `null`，避免无效录制层开销；
 * - 仅使用 `backgroundColor`（`0.9.5-rc06` 已移除 `onDraw` 参数）。
 */
@Composable
internal fun rememberKitBackdrop(
    enabled: Boolean,
    backgroundColor: Color,
): LayerBackdrop? {
    if (!enabled || !isRuntimeShaderSupported()) return null
    return rememberLayerBackdrop(backgroundColor = backgroundColor)
}

/** 仅当 `backdrop != null` 时挂载 `Modifier.layerBackdrop`，关闭模糊时不留录制包装。 */
internal fun Modifier.recordKitBackdrop(backdrop: LayerBackdrop?): Modifier =
    if (backdrop != null) this.layerBackdrop(backdrop) else this

/**
 * Miuix 顶栏 / 底栏背景承载器：
 * - 外层 `Box` 顶边不加 `statusBarsPadding`，让 `matchParentSize` 背景层自然延伸至状态栏后方；
 * - 开启模糊且 `backdrop != null` 时使用 `Modifier.textureBlur(blurRadius = 25.dp)` + 半透明着色；
 * - 关闭或 API < 33 时**直接移除 `textureBlur` 包装并恢复不透明底色**，绝不用 `0.dp` / `alpha = 0f` 伪装关闭。
 */
@Composable
internal fun BlurredBar(
    backdrop: LayerBackdrop?,
    blurActive: Boolean,
    containerColor: Color,
    modifier: Modifier = Modifier,
    blurAlpha: Float = 0.8f,
    shape: Shape = RectangleShape,
    blurRadius: Dp = DefaultMiuixBlurRadius,
    content: @Composable BoxScope.() -> Unit,
) {
    val useBlur = blurActive && backdrop != null && isRuntimeShaderSupported()
    Box(modifier = modifier) {
        if (useBlur) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .textureBlur(
                        backdrop = backdrop,
                        shape = shape,
                        // Miuix textureBlur 的 blurRadius 类型为 Float，单位为 dp（内部再乘 density），绝不传 px。
                        blurRadius = blurRadius.value,
                        colors = BlurColors(
                            blendColors = listOf(
                                BlendColorEntry(color = containerColor.copy(alpha = blurAlpha)),
                            ),
                        ),
                    ),
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(containerColor, shape),
            )
        }
        content()
    }
}
