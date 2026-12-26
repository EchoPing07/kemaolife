package com.github.echoping07.kemaolife.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.ButtonDefaults as M3ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.data.DEFAULT_PALETTE_STYLE
import com.github.echoping07.kemaolife.data.ThemePaletteStyle
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.data.formatThemeColorHex
import com.github.echoping07.kemaolife.data.normalizeCustomThemeColor
import com.github.echoping07.kemaolife.data.parseThemeColorHex
import com.github.echoping07.kemaolife.ui.kit.OverlaySessionGuard
import com.github.echoping07.kemaolife.ui.theme.CustomThemePalette
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import com.github.echoping07.kemaolife.ui.theme.customColorScheme
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class QuickPickSeed(
    val argb: Int,
    val color: Color,
    val checkTint: Color,
)

private val QuickPickSeedColors = listOf(
    0xFF26A69A.toInt(), // 青绿
    0xFF2563EB.toInt(), // 钴蓝
    0xFF4F46E5.toInt(), // 靛青
    0xFF9333EA.toInt(), // 紫罗兰
    0xFFEC4899.toInt(), // 樱粉
    0xFFE11D48.toInt(), // 绯红
    0xFFD97706.toInt(), // 琥珀
    0xFF15803D.toInt(), // 松绿
).map { argb ->
    QuickPickSeed(
        argb = argb,
        color = Color(argb),
        checkTint = if (CustomThemePalette.relativeLuminance(argb) > 0.45) {
            Color(0xFF17191C)
        } else {
            Color.White
        },
    )
}

private val HueSpectrumStops = listOf(
    Color(0xFFFF0000),
    Color(0xFFFFFF00),
    Color(0xFF00FF00),
    Color(0xFF00FFFF),
    Color(0xFF0000FF),
    Color(0xFFFF00FF),
    Color(0xFFFF0000),
)

private val ValueOverlayBrush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black))
private val HueSpectrumBrush = Brush.horizontalGradient(HueSpectrumStops)
private val IndicatorShadowColor = Color.Black.copy(alpha = 0.35f)
private val ThumbShadowColor = Color.Black.copy(alpha = 0.28f)

/** 仅放行 `#` 与十六进制字符并截断至 7 位，避免脏字符进入 Hex 草稿。 */
private val HexInputTransformation = InputTransformation {
    val raw = asCharSequence()
    val filtered = buildString(minOf(raw.length, 7)) {
        for (i in 0 until raw.length) {
            val ch = raw[i]
            if (ch == '#' || ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F') {
                append(ch)
                if (length == 7) break
            }
        }
    }
    if (filtered != raw.toString()) {
        replace(0, length, filtered)
    }
}

/**
 * 外观页「自定义主题色」双风格底部选色弹层：
 * - Miuix 侧常驻组合树 `OverlayBottomSheet`（严禁 `if (show)` 销毁）+ `OverlaySessionGuard` +
 *   独立草稿 state + `FocusRequester` + `TextField(state)` 外部内联 `error` 校验 + 左取消右确认等宽 `20.dp` 按钮；
 * - MD3E 侧使用官方 `ModalBottomSheet`（`28.dp` 顶角 + `DragHandle()` + 跳过半展开）+
 *   `OutlinedTextField(state)` + `ButtonDefaults.MediumContainerHeight` 按钮形变。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CustomColorSheet(
    show: Boolean,
    initialColor: Int,
    paletteStyle: ThemePaletteStyle = DEFAULT_PALETTE_STYLE,
    dark: Boolean,
    amoled: Boolean,
    dynamicColorActive: Boolean,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val guard = remember { OverlaySessionGuard() }
    val activeToken = guard.onShowChanged(show)
    val latestShow by rememberUpdatedState(show)
    val latestInitialColor by rememberUpdatedState(normalizeCustomThemeColor(initialColor))

    val initialSeed = remember { normalizeCustomThemeColor(initialColor) }
    val initialHsv = remember { CustomThemePalette.rgbToHsv(initialSeed) }

    // 独立草稿状态：退场动画期间保持内容不闪烁，仅在每次新会话打开或守卫通过后的 onDismissFinished 才重置。
    var hue by remember { mutableFloatStateOf(initialHsv.hue) }
    var saturation by remember { mutableFloatStateOf(initialHsv.saturation) }
    var value by remember { mutableFloatStateOf(initialHsv.value) }
    var selectedArgb by remember { mutableIntStateOf(initialSeed) }
    val hexState = rememberTextFieldState(initialText = formatThemeColorHex(initialSeed))
    var hexInvalid by remember { mutableStateOf(false) }
    var initializedToken by remember { mutableLongStateOf(0L) }
    var focusedToken by remember { mutableLongStateOf(0L) }
    val hexFocusRequester = remember { FocusRequester() }

    fun setHexText(formatted: String) {
        if (hexState.text.toString() != formatted) {
            hexState.edit {
                replace(0, length, formatted)
                selection = TextRange(formatted.length)
            }
        }
    }

    fun resetDraftTo(argb: Int) {
        val normalized = normalizeCustomThemeColor(argb)
        val hsv = CustomThemePalette.rgbToHsv(normalized)
        hue = hsv.hue
        saturation = hsv.saturation
        value = hsv.value
        selectedArgb = normalized
        val formatted = formatThemeColorHex(normalized)
        hexState.edit {
            replace(0, length, formatted)
            selection = TextRange(formatted.length)
        }
        hexInvalid = false
    }

    fun syncFromHsv(nextHue: Float, nextSat: Float, nextVal: Float) {
        hue = nextHue.coerceIn(0f, 360f)
        saturation = nextSat.coerceIn(0f, 1f)
        value = nextVal.coerceIn(0f, 1f)
        val argb = CustomThemePalette.hsvToRgb(hue, saturation, value)
        selectedArgb = argb
        setHexText(formatThemeColorHex(argb))
        hexInvalid = false
    }

    fun applySeedColor(argb: Int) {
        val normalized = normalizeCustomThemeColor(argb)
        val hsv = CustomThemePalette.rgbToHsv(normalized)
        if (hsv.saturation > 0f) {
            hue = hsv.hue
        }
        saturation = hsv.saturation
        value = hsv.value
        selectedArgb = normalized
        setHexText(formatThemeColorHex(normalized))
        hexInvalid = false
    }

    LaunchedEffect(show, activeToken) {
        if (show && activeToken != initializedToken) {
            initializedToken = activeToken
            resetDraftTo(latestInitialColor)
        }
    }

    LaunchedEffect(hexState) {
        snapshotFlow { hexState.text.toString() }.collect { raw ->
            val parsed = parseThemeColorHex(raw)
            if (parsed != null) {
                if (parsed != selectedArgb) {
                    val hsv = CustomThemePalette.rgbToHsv(parsed)
                    if (hsv.saturation > 0f) {
                        hue = hsv.hue
                    }
                    saturation = hsv.saturation
                    value = hsv.value
                    selectedArgb = parsed
                }
                hexInvalid = false
            } else {
                hexInvalid = true
            }
        }
    }

    val previewScheme = remember(selectedArgb, paletteStyle, dark, amoled) {
        customColorScheme(
            seedArgb = selectedArgb,
            dark = dark,
            paletteStyle = paletteStyle,
            amoled = amoled,
        )
    }

    val guardedDismissFinished: () -> Unit = {
        if (guard.shouldRunDismissCleanup(activeToken, latestShow)) {
            resetDraftTo(latestInitialColor)
        }
    }

    when (uiStyle) {
        UiStyle.MIUIX -> {
            OverlayBottomSheet(
                show = show,
                title = AppearanceText.CustomThemeSheetTitle,
                onDismissRequest = onDismiss,
                onDismissFinished = guardedDismissFinished,
            ) {
                val focusManager = LocalFocusManager.current
                LaunchedEffect(show, activeToken) {
                    if (show && activeToken > 0L && focusedToken != activeToken) {
                        focusedToken = activeToken
                        withFrameNanos { }
                        runCatching { hexFocusRequester.requestFocus() }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(bottom = 20.dp),
                ) {
                    CustomColorPickerSections(
                        uiStyle = UiStyle.MIUIX,
                        previewScheme = previewScheme,
                        dark = dark,
                        hue = hue,
                        saturation = saturation,
                        value = value,
                        selectedArgb = selectedArgb,
                        hexState = hexState,
                        hexInvalid = hexInvalid,
                        dynamicColorActive = dynamicColorActive,
                        hexFocusRequester = hexFocusRequester,
                        onClearFocus = { focusManager.clearFocus() },
                        onHsvChange = { nextSat, nextVal -> syncFromHsv(hue, nextSat, nextVal) },
                        onHueChange = { nextHue -> syncFromHsv(nextHue, saturation, value) },
                        onPickSeed = { applySeedColor(it) },
                        onKeyboardDone = {
                            val parsed = parseThemeColorHex(hexState.text.toString())
                            if (parsed != null) {
                                applySeedColor(parsed)
                            }
                            focusManager.clearFocus()
                        },
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        MiuixTextButton(
                            text = AppearanceText.CustomThemeCancel,
                            onClick = onDismiss,
                            colors = MiuixButtonDefaults.textButtonColors(),
                            modifier = Modifier.weight(1f),
                        )
                        MiuixTextButton(
                            text = AppearanceText.CustomThemeApply,
                            onClick = { if (!hexInvalid) onApply(selectedArgb) },
                            enabled = !hexInvalid,
                            colors = MiuixButtonDefaults.textButtonColors(
                                color = previewScheme.primary,
                                textColor = previewScheme.onPrimary,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        UiStyle.M3E -> {
            var dismissedToken by remember { mutableLongStateOf(0L) }
            LaunchedEffect(show, activeToken) {
                if (!show && activeToken > 0L && dismissedToken != activeToken) {
                    dismissedToken = activeToken
                    guardedDismissFinished()
                }
            }
            if (show) {
                val sheetState = rememberBottomSheetState(
                    initialValue = SheetValue.Hidden,
                    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
                )
                ModalBottomSheet(
                    onDismissRequest = onDismiss,
                    sheetState = sheetState,
                    shape = RoundedCornerShape(
                        topStart = 28.dp,
                        topEnd = 28.dp,
                        bottomEnd = 0.dp,
                        bottomStart = 0.dp,
                    ),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    dragHandle = { BottomSheetDefaults.DragHandle() },
                ) {
                    val focusManager = LocalFocusManager.current
                    LaunchedEffect(activeToken) {
                        if (activeToken > 0L && focusedToken != activeToken) {
                            focusedToken = activeToken
                            withFrameNanos { }
                            runCatching { hexFocusRequester.requestFocus() }
                        }
                    }
                    val actionHeight = M3ButtonDefaults.MediumContainerHeight
                    val actionShapes = M3ButtonDefaults.shapesFor(actionHeight)
                    val actionPadding = M3ButtonDefaults.contentPaddingFor(actionHeight)
                    val actionTextStyle = M3ButtonDefaults.textStyleFor(actionHeight)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .imePadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp),
                    ) {
                        Text(
                            text = AppearanceText.CustomThemeSheetTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(14.dp))
                        CustomColorPickerSections(
                            uiStyle = UiStyle.M3E,
                            previewScheme = previewScheme,
                            dark = dark,
                            hue = hue,
                            saturation = saturation,
                            value = value,
                            selectedArgb = selectedArgb,
                            hexState = hexState,
                            hexInvalid = hexInvalid,
                            dynamicColorActive = dynamicColorActive,
                            hexFocusRequester = hexFocusRequester,
                            onClearFocus = { focusManager.clearFocus() },
                            onHsvChange = { nextSat, nextVal -> syncFromHsv(hue, nextSat, nextVal) },
                            onHueChange = { nextHue -> syncFromHsv(nextHue, saturation, value) },
                            onPickSeed = { applySeedColor(it) },
                            onKeyboardDone = {
                                val parsed = parseThemeColorHex(hexState.text.toString())
                                if (parsed != null) {
                                    applySeedColor(parsed)
                                }
                                focusManager.clearFocus()
                            },
                        )
                        Spacer(Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            FilledTonalButton(
                                onClick = onDismiss,
                                shapes = actionShapes,
                                contentPadding = actionPadding,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = actionHeight),
                            ) {
                                Text(
                                    text = AppearanceText.CustomThemeCancel,
                                    style = actionTextStyle,
                                )
                            }
                            M3Button(
                                onClick = { if (!hexInvalid) onApply(selectedArgb) },
                                shapes = actionShapes,
                                enabled = !hexInvalid,
                                colors = M3ButtonDefaults.buttonColors(
                                    containerColor = previewScheme.primary,
                                    contentColor = previewScheme.onPrimary,
                                ),
                                contentPadding = actionPadding,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = actionHeight),
                            ) {
                                Text(
                                    text = AppearanceText.CustomThemeApply,
                                    style = actionTextStyle,
                                )
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomColorPickerSections(
    uiStyle: UiStyle,
    previewScheme: ColorScheme,
    dark: Boolean,
    hue: Float,
    saturation: Float,
    value: Float,
    selectedArgb: Int,
    hexState: TextFieldState,
    hexInvalid: Boolean,
    dynamicColorActive: Boolean,
    hexFocusRequester: FocusRequester,
    onClearFocus: () -> Unit,
    onHsvChange: (Float, Float) -> Unit,
    onHueChange: (Float) -> Unit,
    onPickSeed: (Int) -> Unit,
    onKeyboardDone: () -> Unit,
) {
    // 实时配色预览：展示当前种子色在当前深浅色（含 AMOLED）下派生的主色与容器色。
    val previewModifier = when (uiStyle) {
        UiStyle.MIUIX -> Modifier
            .fillMaxWidth()
            .squircleBackground(color = previewScheme.surface, cornerRadius = 16.dp)
            .squircleBorder(
                width = 1.dp,
                color = MiuixTheme.colorScheme.outline.copy(alpha = 0.6f),
                cornerRadius = 16.dp,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)

        UiStyle.M3E -> Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(previewScheme.surface)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = MaterialTheme.shapes.large,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
    }

    Row(
        modifier = previewModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ThemePaletteDonut(
            scheme = previewScheme,
            selected = false,
            dark = dark,
            size = 52.dp,
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PreviewRoleChip(
                    uiStyle = uiStyle,
                    label = AppearanceText.CustomThemePreviewPrimary,
                    container = previewScheme.primary,
                    content = previewScheme.onPrimary,
                    modifier = Modifier.weight(1f),
                )
                PreviewRoleChip(
                    uiStyle = uiStyle,
                    label = AppearanceText.CustomThemePreviewContainer,
                    container = previewScheme.primaryContainer,
                    content = previewScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PreviewRoleChip(
                    uiStyle = uiStyle,
                    label = AppearanceText.CustomThemePreviewSecondary,
                    container = previewScheme.secondaryContainer,
                    content = previewScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f),
                )
                PreviewRoleChip(
                    uiStyle = uiStyle,
                    label = AppearanceText.CustomThemePreviewTertiary,
                    container = previewScheme.tertiaryContainer,
                    content = previewScheme.onTertiaryContainer,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    Spacer(Modifier.height(16.dp))

    // HSV 二维色板（横轴饱和度，纵轴明度）。
    SaturationValuePanel(
        uiStyle = uiStyle,
        hue = hue,
        saturation = saturation,
        value = value,
        onChange = { nextSat, nextVal ->
            onClearFocus()
            onHsvChange(nextSat, nextVal)
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp),
    )

    Spacer(Modifier.height(14.dp))

    // 360° 色相光谱条。
    HueSliderBar(
        hue = hue,
        onHueChange = { nextHue ->
            onClearFocus()
            onHueChange(nextHue)
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp),
    )

    Spacer(Modifier.height(16.dp))

    // 推荐色快捷点选。
    when (uiStyle) {
        UiStyle.MIUIX -> MiuixText(
            text = AppearanceText.CustomThemeQuickPicks,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )

        UiStyle.M3E -> Text(
            text = AppearanceText.CustomThemeQuickPicks,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(10.dp))
    val normalizedSelected = normalizeCustomThemeColor(selectedArgb)
    val selectedBorderColor = when (uiStyle) {
        UiStyle.MIUIX -> MiuixTheme.colorScheme.onBackground
        UiStyle.M3E -> MaterialTheme.colorScheme.onSurface
    }
    val idleBorderColor = when (uiStyle) {
        UiStyle.MIUIX -> MiuixTheme.colorScheme.outline.copy(alpha = 0.6f)
        UiStyle.M3E -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QuickPickSeedColors.forEach { swatch ->
            val swatchSelected = normalizedSelected == swatch.argb
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(swatch.color)
                    .border(
                        width = if (swatchSelected) 2.dp else 1.dp,
                        color = if (swatchSelected) selectedBorderColor else idleBorderColor,
                        shape = CircleShape,
                    )
                    .clickable(role = Role.RadioButton) {
                        onClearFocus()
                        onPickSeed(swatch.argb)
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (swatchSelected) {
                    when (uiStyle) {
                        UiStyle.MIUIX -> MiuixIcon(
                            imageVector = TabIcons.Check,
                            contentDescription = null,
                            tint = swatch.checkTint,
                            modifier = Modifier.size(16.dp),
                        )

                        UiStyle.M3E -> Icon(
                            imageVector = TabIcons.Check,
                            contentDescription = null,
                            tint = swatch.checkTint,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(16.dp))

    // Hex 精确输入：双风格均基于 TextFieldState，与上方色板双向同步。
    val hexKeyboardOptions = KeyboardOptions(
        capitalization = KeyboardCapitalization.Characters,
        imeAction = ImeAction.Done,
    )
    when (uiStyle) {
        UiStyle.MIUIX -> {
            MiuixTextField(
                state = hexState,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(hexFocusRequester),
                label = AppearanceText.CustomThemeHexLabel,
                useLabelAsPlaceholder = true,
                inputTransformation = HexInputTransformation,
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = hexKeyboardOptions,
                onKeyboardAction = { onKeyboardDone() },
                leadingIcon = {
                    Box(
                        modifier = Modifier
                            .padding(start = 12.dp, end = 4.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(selectedArgb))
                            .border(
                                width = 1.dp,
                                color = MiuixTheme.colorScheme.outline,
                                shape = CircleShape,
                            ),
                    )
                },
            )
            if (hexInvalid) {
                MiuixText(
                    text = AppearanceText.CustomThemeHexError,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                )
            }
            if (dynamicColorActive) {
                MiuixText(
                    text = AppearanceText.CustomThemeDynamicNotice,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                )
            }
        }

        UiStyle.M3E -> {
            OutlinedTextField(
                state = hexState,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(hexFocusRequester),
                label = { Text(AppearanceText.CustomThemeHexLabel) },
                placeholder = { Text(AppearanceText.CustomThemeHexPlaceholder) },
                isError = hexInvalid,
                supportingText = if (hexInvalid) {
                    { Text(AppearanceText.CustomThemeHexError) }
                } else {
                    null
                },
                inputTransformation = HexInputTransformation,
                lineLimits = TextFieldLineLimits.SingleLine,
                leadingIcon = {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(selectedArgb))
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape,
                            ),
                    )
                },
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = hexKeyboardOptions,
                onKeyboardAction = { onKeyboardDone() },
            )
            if (dynamicColorActive) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = AppearanceText.CustomThemeDynamicNotice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PreviewRoleChip(
    uiStyle: UiStyle,
    label: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(30.dp)
            .clip(CircleShape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        when (uiStyle) {
            UiStyle.MIUIX -> MiuixText(
                text = label,
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.SemiBold,
                color = content,
            )

            UiStyle.M3E -> Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = content,
            )
        }
    }
}

@Composable
private fun SaturationValuePanel(
    uiStyle: UiStyle,
    hue: Float,
    saturation: Float,
    value: Float,
    onChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hueBrush = remember(hue) {
        val pureHueColor = Color(CustomThemePalette.hsvToRgb(hue, 1f, 1f))
        Brush.horizontalGradient(listOf(Color.White, pureHueColor))
    }
    val density = LocalDensity.current
    val outerStroke = remember(density) { Stroke(width = with(density) { 2.dp.toPx() }) }
    val innerStroke = remember(density) { Stroke(width = with(density) { 2.5.dp.toPx() }) }
    val latestOnChange by rememberUpdatedState(onChange)

    fun update(position: Offset, size: IntSize) {
        if (size.width <= 0 || size.height <= 0) return
        val nextSat = (position.x / size.width.toFloat()).coerceIn(0f, 1f)
        val nextVal = (1f - position.y / size.height.toFloat()).coerceIn(0f, 1f)
        latestOnChange(nextSat, nextVal)
    }

    val panelModifier = when (uiStyle) {
        UiStyle.MIUIX -> modifier
            .squircleClip(cornerRadius = 16.dp)
            .squircleBorder(
                width = 1.dp,
                color = MiuixTheme.colorScheme.outline.copy(alpha = 0.5f),
                cornerRadius = 16.dp,
            )

        UiStyle.M3E -> modifier
            .clip(MaterialTheme.shapes.large)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.large,
            )
    }

    Canvas(
        modifier = panelModifier.pointerInput(Unit) {
            awaitEachGesture {
                // 消费按下与拖拽事件，避免底部弹层把面板内的纵向选色拖拽误判为下拉关闭。
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                update(down.position, size)
                do {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.pressed) {
                        change.consume()
                        update(change.position, size)
                    }
                } while (event.changes.any { it.pressed })
            }
        },
    ) {
        drawRect(brush = hueBrush)
        drawRect(brush = ValueOverlayBrush)
        val cx = saturation.coerceIn(0f, 1f) * size.width
        val cy = (1f - value.coerceIn(0f, 1f)) * size.height
        val indicatorRadius = 11.dp.toPx()
        drawCircle(
            color = IndicatorShadowColor,
            radius = indicatorRadius + 1.5.dp.toPx(),
            center = Offset(cx, cy),
            style = outerStroke,
        )
        drawCircle(
            color = Color.White,
            radius = indicatorRadius,
            center = Offset(cx, cy),
            style = innerStroke,
        )
    }
}

@Composable
private fun HueSliderBar(
    hue: Float,
    onHueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumbColor = remember(hue) { Color(CustomThemePalette.hsvToRgb(hue, 1f, 1f)) }
    val latestOnHueChange by rememberUpdatedState(onHueChange)

    fun update(position: Offset, size: IntSize) {
        if (size.width <= 0) return
        val nextHue = ((position.x / size.width.toFloat()).coerceIn(0f, 1f)) * 360f
        latestOnHueChange(nextHue)
    }

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    update(down.position, size)
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.pressed) {
                            change.consume()
                            update(change.position, size)
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        val trackHeight = 14.dp.toPx()
        val trackTop = (size.height - trackHeight) / 2f
        val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
        drawRoundRect(
            brush = HueSpectrumBrush,
            topLeft = Offset(0f, trackTop),
            size = androidx.compose.ui.geometry.Size(size.width, trackHeight),
            cornerRadius = corner,
        )

        val thumbRadius = 12.dp.toPx()
        val usableWidth = (size.width - thumbRadius * 2f).coerceAtLeast(1f)
        val cx = thumbRadius + (hue.coerceIn(0f, 360f) / 360f) * usableWidth
        val cy = size.height / 2f
        drawCircle(
            color = ThumbShadowColor,
            radius = thumbRadius + 1.dp.toPx(),
            center = Offset(cx, cy),
        )
        drawCircle(
            color = Color.White,
            radius = thumbRadius,
            center = Offset(cx, cy),
        )
        drawCircle(
            color = thumbColor,
            radius = thumbRadius - 3.dp.toPx(),
            center = Offset(cx, cy),
        )
    }
}
