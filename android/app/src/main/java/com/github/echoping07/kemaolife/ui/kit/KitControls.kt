package com.github.echoping07.kemaolife.ui.kit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.ButtonDefaults as M3ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch as M3Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.GroupPosition
import com.github.echoping07.kemaolife.ui.TabIcons
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 双风格开关行：
 * - Miuix：正式 `SwitchPreference`（依赖型子项父关时保持可见但置 `enabled = false`）；
 * - MD3E：[StyleGroupItem] + 整行 `toggleable(Role.Switch)` + Material 3 `Switch`。
 */
@Composable
internal fun StyleSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    position: GroupPosition = GroupPosition.ONLY,
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            SwitchPreference(
                checked = checked,
                onCheckedChange = onCheckedChange,
                title = title,
                modifier = modifier,
                summary = summary,
                startAction = startAction,
                enabled = enabled,
            )
        }
        UiStyle.M3E -> {
            StyleGroupItem(position = position, modifier = modifier) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = checked,
                            enabled = enabled,
                            role = Role.Switch,
                            onValueChange = onCheckedChange,
                        )
                        .padding(start = 20.dp, end = 16.dp, top = 15.dp, bottom = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (startAction != null) {
                        startAction()
                        Spacer(Modifier.width(16.dp))
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (enabled) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            },
                        )
                        if (!summary.isNullOrBlank()) {
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (enabled) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                                },
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                    M3Switch(
                        checked = checked,
                        onCheckedChange = null,
                        enabled = enabled,
                    )
                }
            }
        }
    }
}

/**
 * 双风格单选下拉/选择行：
 * - Miuix：正式 `OverlayDropdownPreference`（内部自维护展开态，无外部 `expanded` 参数）；
 * - MD3E：行内展示当前值，点击弹出 [StyleBottomSheet] 单选列表。
 */
@Composable
internal fun StyleSelectRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    position: GroupPosition = GroupPosition.ONLY,
) {
    val safeIndex = if (options.isEmpty()) 0 else selectedIndex.coerceIn(0, options.lastIndex)
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            OverlayDropdownPreference(
                items = options,
                selectedIndex = safeIndex,
                title = title,
                modifier = modifier,
                summary = summary,
                enabled = enabled && options.isNotEmpty(),
                onSelectedIndexChange = onSelectedIndexChange,
            )
        }
        UiStyle.M3E -> {
            var sheetOpen by rememberSaveable { mutableStateOf(false) }
            val currentLabel = options.getOrNull(safeIndex).orEmpty()

            StyleListRow(
                title = title,
                summary = summary ?: currentLabel.takeIf { it.isNotBlank() },
                endActions = if (!summary.isNullOrBlank() && currentLabel.isNotBlank()) {
                    {
                        Text(
                            text = currentLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    null
                },
                enabled = enabled && options.isNotEmpty(),
                position = position,
                onClick = { sheetOpen = true },
                modifier = modifier,
            )

            StyleBottomSheet(
                show = sheetOpen,
                onDismissRequest = { sheetOpen = false },
                title = title,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    options.forEachIndexed { index, label ->
                        val selected = index == safeIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectedIndexChange(index)
                                    sheetOpen = false
                                }
                                .padding(horizontal = 4.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = null,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 双风格文本输入框（统一基于 Compose `TextFieldState`）：
 * - Miuix：`TextField(state, label, useLabelAsPlaceholder = true)`，校验错误与辅助文案在外部独立组合；
 * - MD3E：官方 state-based `OutlinedTextField(state = ...)`，错误文案替换辅助文案防布局跳动。
 */
@Composable
internal fun StyleTextField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    placeholder: String? = null,
    errorText: String? = null,
    supportingText: String? = null,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.Default
    val hasError = !errorText.isNullOrBlank()
    val caption = if (hasError) errorText else supportingText

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            Column(modifier = modifier.fillMaxWidth()) {
                MiuixTextField(
                    state = state,
                    modifier = Modifier.fillMaxWidth(),
                    label = label,
                    useLabelAsPlaceholder = true,
                    enabled = enabled,
                    readOnly = readOnly,
                    lineLimits = lineLimits,
                    keyboardOptions = keyboardOptions,
                    onKeyboardAction = onKeyboardAction,
                    leadingIcon = leadingIcon,
                    trailingIcon = trailingIcon,
                )
                if (!caption.isNullOrBlank()) {
                    MiuixText(
                        text = caption,
                        style = MiuixTheme.textStyles.footnote1,
                        color = if (hasError) {
                            MiuixTheme.colorScheme.error
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                    )
                }
            }
        }
        UiStyle.M3E -> {
            OutlinedTextField(
                state = state,
                modifier = modifier.fillMaxWidth(),
                enabled = enabled,
                readOnly = readOnly,
                label = { Text(label) },
                placeholder = placeholder?.let { text -> { Text(text) } },
                isError = hasError,
                supportingText = caption?.let { text -> { Text(text) } },
                lineLimits = lineLimits,
                keyboardOptions = keyboardOptions,
                onKeyboardAction = onKeyboardAction,
                leadingIcon = leadingIcon,
                trailingIcon = trailingIcon,
            )
        }
    }
}

private val PasswordBulletOutputTransformation = OutputTransformation {
    for (index in 0 until length) {
        replace(index, index + 1, "•")
    }
}

/**
 * 双风格密码输入框（统一基于 Compose `TextFieldState`）：
 * - Miuix：`TextField(state)` 搭配 `OutputTransformation` 掩码 + 尾端显隐图标，错误文案置于外部；
 * - MD3E：官方 `OutlinedSecureTextField(state)` + `TextObfuscationMode` 切换显隐。
 */
@Composable
internal fun StylePasswordField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    errorText: String? = null,
    supportingText: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    onKeyboardAction: KeyboardActionHandler? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    val hasError = !errorText.isNullOrBlank()
    val caption = if (hasError) errorText else supportingText
    val toggleDesc = if (visible) {
        stringResource(R.string.action_hide_password)
    } else {
        stringResource(R.string.action_show_password)
    }

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            Column(modifier = modifier.fillMaxWidth()) {
                MiuixTextField(
                    state = state,
                    modifier = Modifier.fillMaxWidth(),
                    label = label,
                    useLabelAsPlaceholder = true,
                    enabled = enabled,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = keyboardOptions,
                    onKeyboardAction = onKeyboardAction,
                    leadingIcon = leadingIcon,
                    trailingIcon = {
                        MiuixIconButton(
                            onClick = { visible = !visible },
                            modifier = Modifier.padding(end = 6.dp),
                        ) {
                            MiuixIcon(
                                imageVector = if (visible) TabIcons.EyeOff else TabIcons.Eye,
                                contentDescription = toggleDesc,
                                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    outputTransformation = if (visible) null else PasswordBulletOutputTransformation,
                )
                if (!caption.isNullOrBlank()) {
                    MiuixText(
                        text = caption,
                        style = MiuixTheme.textStyles.footnote1,
                        color = if (hasError) {
                            MiuixTheme.colorScheme.error
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                    )
                }
            }
        }
        UiStyle.M3E -> {
            OutlinedSecureTextField(
                state = state,
                modifier = modifier.fillMaxWidth(),
                enabled = enabled,
                label = { Text(label) },
                isError = hasError,
                supportingText = caption?.let { text -> { Text(text) } },
                textObfuscationMode = if (visible) {
                    TextObfuscationMode.Visible
                } else {
                    TextObfuscationMode.RevealLastTyped
                },
                keyboardOptions = keyboardOptions,
                onKeyboardAction = onKeyboardAction,
                leadingIcon = leadingIcon,
                trailingIcon = {
                    IconButton(onClick = { visible = !visible }) {
                        Icon(
                            imageVector = if (visible) TabIcons.EyeOff else TabIcons.Eye,
                            contentDescription = toggleDesc,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
            )
        }
    }
}

/**
 * 双风格分段单选控件：
 * - Miuix：原生 `TabRowWithContour(selectedTabIndex, onTabSelected)`；
 * - MD3E：官方 Connected `ButtonGroup` 规范（`FlowRow(Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween))` +
 *   `ToggleButton` + `connectedLeading/Middle/TrailingButtonShapes()` + `Role.RadioButton`），禁止塞入 Standard `ButtonGroup`。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun StyleSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<ImageVector?> = emptyList(),
) {
    if (options.isEmpty()) return
    val safeIndex = selectedIndex.coerceIn(0, options.lastIndex)

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            TabRowWithContour(
                tabs = options,
                selectedTabIndex = safeIndex,
                onTabSelected = onSelectedIndexChange,
                modifier = modifier.fillMaxWidth(),
            )
        }
        UiStyle.M3E -> {
            FlowRow(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                options.forEachIndexed { index, label ->
                    val checked = index == safeIndex
                    val icon = icons.getOrNull(index)
                    val shapes = when {
                        options.size == 1 -> ToggleButtonDefaults.shapesFor(ToggleButtonDefaults.size)
                        index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    }
                    ToggleButton(
                        checked = checked,
                        onCheckedChange = { isChecked ->
                            if (isChecked) onSelectedIndexChange(index)
                        },
                        shapes = shapes,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { role = Role.RadioButton },
                    ) {
                        if (icon != null && checked) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(ToggleButtonDefaults.IconSpacing))
                        }
                        Text(
                            text = label,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = if (checked) {
                                MaterialTheme.typography.labelLargeEmphasized
                            } else {
                                MaterialTheme.typography.labelLarge
                            },
                        )
                    }
                }
            }
        }
    }
}

internal enum class StyleButtonVariant {
    PRIMARY,
    SECONDARY,
    TONAL,
    DESTRUCTIVE,
}

/**
 * 双风格主/次操作按钮：
 * - Miuix：统一使用 `Button` + `ButtonDefaults`（参数 `color`，无 `TextButtonDefaults` / `containerColor`）；
 * - MD3E：官方 `ButtonDefaults.MinHeight`（`40.dp`）或 `MediumContainerHeight`（`56.dp`）配套 `shapesFor` /
 *   `contentPaddingFor` / `iconSizeFor` / `textStyleFor`；按钮内短加载仅使用扁平无轨道 `CircularProgressIndicator`。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StyleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: StyleButtonVariant = StyleButtonVariant.PRIMARY,
    enabled: Boolean = true,
    loading: Boolean = false,
    mediumSize: Boolean = false,
    icon: ImageVector? = null,
) {
    val clickable = enabled && !loading
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val colors = when (variant) {
                StyleButtonVariant.PRIMARY -> MiuixButtonDefaults.buttonColorsPrimary()
                StyleButtonVariant.SECONDARY, StyleButtonVariant.TONAL -> MiuixButtonDefaults.buttonColors()
                StyleButtonVariant.DESTRUCTIVE -> MiuixButtonDefaults.buttonColors(
                    color = MiuixTheme.colorScheme.error,
                )
            }
            val contentColor = when (variant) {
                StyleButtonVariant.PRIMARY -> MiuixTheme.colorScheme.onPrimary
                StyleButtonVariant.DESTRUCTIVE -> MiuixTheme.colorScheme.onError
                StyleButtonVariant.SECONDARY, StyleButtonVariant.TONAL -> MiuixTheme.colorScheme.onBackground
            }
            MiuixButton(
                onClick = onClick,
                modifier = modifier,
                enabled = clickable,
                colors = colors,
            ) {
                if (loading) {
                    StyleLoadingIndicator(
                        inlineButton = true,
                        color = contentColor,
                        size = 18.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                } else if (icon != null) {
                    MiuixIcon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                MiuixText(
                    text = text,
                    style = MiuixTheme.textStyles.button,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        UiStyle.M3E -> {
            val height = if (mediumSize) {
                M3ButtonDefaults.MediumContainerHeight
            } else {
                M3ButtonDefaults.MinHeight
            }
            val shapes = M3ButtonDefaults.shapesFor(height)
            val hasLeading = loading || icon != null
            val contentPadding = M3ButtonDefaults.contentPaddingFor(
                buttonHeight = height,
                hasStartIcon = hasLeading,
            )
            val iconSize = M3ButtonDefaults.iconSizeFor(height)
            val iconSpacing = M3ButtonDefaults.iconSpacingFor(height)
            val textStyle = M3ButtonDefaults.textStyleFor(height)

            val buttonContent: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                if (loading) {
                    StyleLoadingIndicator(
                        inlineButton = true,
                        size = iconSize,
                    )
                    Spacer(Modifier.width(iconSpacing))
                } else if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(iconSize),
                    )
                    Spacer(Modifier.width(iconSpacing))
                }
                Text(
                    text = text,
                    style = textStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            when (variant) {
                StyleButtonVariant.PRIMARY -> M3Button(
                    onClick = onClick,
                    shapes = shapes,
                    modifier = modifier.heightIn(min = height),
                    enabled = clickable,
                    contentPadding = contentPadding,
                    content = buttonContent,
                )
                StyleButtonVariant.TONAL, StyleButtonVariant.SECONDARY -> FilledTonalButton(
                    onClick = onClick,
                    shapes = shapes,
                    modifier = modifier.heightIn(min = height),
                    enabled = clickable,
                    contentPadding = contentPadding,
                    content = buttonContent,
                )
                StyleButtonVariant.DESTRUCTIVE -> M3Button(
                    onClick = onClick,
                    shapes = shapes,
                    modifier = modifier.heightIn(min = height),
                    enabled = clickable,
                    colors = M3ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    contentPadding = contentPadding,
                    content = buttonContent,
                )
            }
        }
    }
}
