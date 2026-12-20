package com.github.echoping07.kemaolife.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.NfcIconKey
import com.github.echoping07.kemaolife.data.NfcTagRecord
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.kit.OverlayScope
import com.github.echoping07.kemaolife.ui.kit.StyleBottomSheet
import com.github.echoping07.kemaolife.ui.kit.StyleButton
import com.github.echoping07.kemaolife.ui.kit.StyleButtonVariant
import com.github.echoping07.kemaolife.ui.kit.StyleConfirmDialog
import com.github.echoping07.kemaolife.ui.kit.StyleTextField
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import java.util.concurrent.atomic.AtomicBoolean
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme

private enum class NfcAdapterStatus {
    UNSUPPORTED,
    DISABLED,
    READY,
}

private const val NFC_READER_FLAGS =
    NfcAdapter.FLAG_READER_NFC_A or
        NfcAdapter.FLAG_READER_NFC_B or
        NfcAdapter.FLAG_READER_NFC_F or
        NfcAdapter.FLAG_READER_NFC_V or
        NfcAdapter.FLAG_READER_NFC_BARCODE

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun queryNfcAdapterStatus(context: Context): NfcAdapterStatus {
    val adapter = runCatching { NfcAdapter.getDefaultAdapter(context) }.getOrNull()
        ?: return NfcAdapterStatus.UNSUPPORTED
    return if (adapter.isEnabled) NfcAdapterStatus.READY else NfcAdapterStatus.DISABLED
}

private fun readNdefTag(tag: Tag): ParsedNfcTag? {
    val ndef = Ndef.get(tag) ?: return null
    val cached = runCatching { ndef.cachedNdefMessage }.getOrNull()
    val message = cached ?: try {
        ndef.connect()
        ndef.ndefMessage
    } catch (_: Exception) {
        null
    } finally {
        try {
            ndef.close()
        } catch (_: Exception) {
        }
    }
    return message?.let(::parseNdefMessage)
}

/**
 * 双风格「添加 NFC 标签」底部弹层（两步：前台贴卡读取 → 命名选图标保存）。
 *
 * 弹层可见且宿主处于 `RESUMED` 的**整个期间**均保持 `enableReaderMode` 激活：
 * 读到结果切入保存表单后不立刻 `disableReaderMode`，而是由回调静默吞掉后续贴卡事件，
 * 避免用户手还没移开标签时系统 NFC 接管并立即拉起支付宝等外部 App；
 * 仅在弹层关闭或切后台时才释放 ReaderMode，平时绝不拦截系统公交卡或门禁卡。
 */
@Composable
internal fun NfcAddTagSheet(
    show: Boolean,
    onDismissRequest: () -> Unit,
    onSave: (name: String, parsed: ParsedNfcTag, iconKey: NfcIconKey) -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val scanConsumed = remember { AtomicBoolean(false) }

    var adapterStatus by remember { mutableStateOf(queryNfcAdapterStatus(context)) }
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var parsedTag by remember { mutableStateOf<ParsedNfcTag?>(null) }
    var scanError by remember { mutableStateOf<String?>(null) }
    val nameState = rememberTextFieldState("")
    var nameError by remember { mutableStateOf<String?>(null) }
    var selectedIcon by remember { mutableStateOf(NfcIconKey.NFC) }
    var manualIconPicked by remember { mutableStateOf(false) }

    // 每次打开弹层或从系统 NFC 设置返回时刷新 NFC 开关状态。
    LaunchedEffect(show) {
        if (show) {
            adapterStatus = queryNfcAdapterStatus(context)
            if (parsedTag == null) {
                scanConsumed.set(false)
            }
        }
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isResumed = true
                    adapterStatus = queryNfcAdapterStatus(context)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isResumed = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 整个添加弹层打开期间持续保持前台 ReaderMode（不以 parsedTag 作为 key），
    // 防止读完切到保存表单瞬间释放 ReaderMode 导致仍在贴近标签的手机触发系统 NFC 跳转。
    DisposableEffect(show, isResumed, adapterStatus, activity) {
        val adapter = if (show && isResumed && adapterStatus == NfcAdapterStatus.READY) {
            runCatching { NfcAdapter.getDefaultAdapter(context) }.getOrNull()
        } else {
            null
        }
        if (adapter != null && activity != null) {
            val callback = NfcAdapter.ReaderCallback { tag ->
                // 已读到有效标签且正在填写保存表单时静默吞掉贴卡事件，绝不让系统 NFC 抢走并触发外部跳转。
                if (scanConsumed.get()) return@ReaderCallback
                val result = readNdefTag(tag)
                if (result != null) {
                    if (!scanConsumed.compareAndSet(false, true)) return@ReaderCallback
                    mainHandler.post {
                        val defaultName = suggestDefaultTagName(result)
                        parsedTag = result
                        scanError = null
                        nameError = null
                        manualIconPicked = false
                        nameState.setTextAndPlaceCursorAtEnd(defaultName)
                        selectedIcon = suggestIconKey(defaultName, result.uri, result.aarPackage)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                } else {
                    mainHandler.post {
                        if (!scanConsumed.get()) {
                            scanError = context.getString(R.string.nfc_scan_unreadable)
                        }
                    }
                }
            }
            try {
                adapter.enableReaderMode(activity, callback, NFC_READER_FLAGS, null)
            } catch (_: Exception) {
            }
        }
        onDispose {
            if (adapter != null && activity != null) {
                try {
                    adapter.disableReaderMode(activity)
                } catch (_: Exception) {
                }
            }
        }
    }

    // 用户尚未手动选图标时，根据实时输入的名称关键词自动推荐校园场景图标。
    val currentName = nameState.text.toString()
    LaunchedEffect(currentName, parsedTag, manualIconPicked) {
        val tag = parsedTag ?: return@LaunchedEffect
        if (nameError != null && currentName.isNotBlank()) {
            nameError = null
        }
        if (!manualIconPicked) {
            selectedIcon = suggestIconKey(currentName, tag.uri, tag.aarPackage)
        }
    }

    val title = if (parsedTag == null) {
        stringResource(R.string.nfc_scan_sheet_title)
    } else {
        stringResource(R.string.nfc_save_sheet_title)
    }

    StyleBottomSheet(
        show = show,
        onDismissRequest = onDismissRequest,
        scope = OverlayScope.GLOBAL,
        title = title,
        onDismissFinished = {
            scanConsumed.set(false)
            parsedTag = null
            scanError = null
            nameError = null
            manualIconPicked = false
            selectedIcon = NfcIconKey.NFC
            nameState.setTextAndPlaceCursorAtEnd("")
        },
    ) {
        val scrollState = rememberScrollState()
        val tag = parsedTag
        if (tag == null) {
            NfcScanStepContent(
                status = adapterStatus,
                scanError = scanError,
                onOpenNfcSettings = {
                    try {
                        context.startActivity(
                            Intent(Settings.ACTION_NFC_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    } catch (_: Exception) {
                    }
                },
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                NfcDetectedTargetBanner(parsed = tag)

                StyleTextField(
                    state = nameState,
                    label = stringResource(R.string.nfc_field_name),
                    errorText = nameError,
                )

                NfcIconPickerSection(
                    selected = selectedIcon,
                    onSelect = { key ->
                        selectedIcon = key
                        manualIconPicked = true
                    },
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StyleButton(
                        text = stringResource(R.string.nfc_rescan),
                        onClick = {
                            scanConsumed.set(false)
                            parsedTag = null
                            scanError = null
                            nameError = null
                            manualIconPicked = false
                        },
                        variant = StyleButtonVariant.SECONDARY,
                        modifier = Modifier.weight(1f),
                    )
                    StyleButton(
                        text = stringResource(R.string.action_save),
                        onClick = {
                            val trimmed = nameState.text.toString().trim()
                            if (trimmed.isEmpty()) {
                                nameError = context.getString(R.string.nfc_field_name_empty)
                                return@StyleButton
                            }
                            onSave(trimmed, tag, selectedIcon)
                            onDismissRequest()
                        },
                        variant = StyleButtonVariant.PRIMARY,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * 双风格「管理 NFC 标签」底部弹层：
 * 预览桌面快捷方式（含实时随机渐变底色与换色按钮）、编辑名称/图标、查看复制原始内容、添加桌面与删除确认。
 */
@Composable
internal fun NfcManageTagSheet(
    show: Boolean,
    record: NfcTagRecord?,
    existingStartColors: List<Int>,
    onDismissRequest: () -> Unit,
    onSaveEdit: (id: String, name: String, iconKey: NfcIconKey, colorStart: Int, colorEnd: Int) -> NfcTagRecord?,
    onPinShortcut: (NfcTagRecord) -> Unit,
    onDelete: (NfcTagRecord) -> Unit,
    onCopyContent: (String) -> Unit,
) {
    val context = LocalContext.current
    var cachedRecord by remember { mutableStateOf<NfcTagRecord?>(null) }
    if (record != null) cachedRecord = record

    val active = cachedRecord
    val nameState = rememberTextFieldState("")
    var nameError by remember { mutableStateOf<String?>(null) }
    var selectedIcon by remember { mutableStateOf(NfcIconKey.NFC) }
    var colorStart by remember { mutableIntStateOf(0) }
    var colorEnd by remember { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(show, record?.id) {
        val target = record ?: return@LaunchedEffect
        if (show) {
            nameState.setTextAndPlaceCursorAtEnd(target.name)
            nameError = null
            selectedIcon = target.iconKey
            colorStart = target.shortcutColorStart
            colorEnd = target.shortcutColorEnd
            confirmDelete = false
        }
    }

    val currentName = nameState.text.toString()
    LaunchedEffect(currentName) {
        if (nameError != null && currentName.isNotBlank()) nameError = null
    }

    StyleBottomSheet(
        show = show,
        onDismissRequest = onDismissRequest,
        scope = OverlayScope.GLOBAL,
        title = stringResource(R.string.nfc_edit_sheet_title),
        onDismissFinished = {
            if (!confirmDelete) {
                cachedRecord = null
            }
        },
    ) {
        if (active != null) {
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                NfcShortcutPreviewCard(
                    iconKey = selectedIcon,
                    colorStart = colorStart,
                    colorEnd = colorEnd,
                    onRerollColor = {
                        val next = NfcIconCatalog.generateRandomGradient(
                            existingStartColors = existingStartColors + colorStart,
                        )
                        colorStart = next.startColor
                        colorEnd = next.endColor
                    },
                )

                StyleTextField(
                    state = nameState,
                    label = stringResource(R.string.nfc_field_name),
                    errorText = nameError,
                )

                NfcIconPickerSection(
                    selected = selectedIcon,
                    onSelect = { selectedIcon = it },
                )

                NfcRawContentCard(
                    record = active,
                    onCopy = onCopyContent,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StyleButton(
                        text = stringResource(R.string.nfc_add_to_home),
                        onClick = {
                            val trimmed = nameState.text.toString().trim()
                            if (trimmed.isEmpty()) {
                                nameError = context.getString(R.string.nfc_field_name_empty)
                                return@StyleButton
                            }
                            val saved = onSaveEdit(active.id, trimmed, selectedIcon, colorStart, colorEnd)
                                ?: active
                            onDismissRequest()
                            onPinShortcut(saved)
                        },
                        variant = StyleButtonVariant.SECONDARY,
                        icon = TabIcons.LayoutGridAdd,
                        modifier = Modifier.weight(1f),
                    )
                    StyleButton(
                        text = stringResource(R.string.action_save),
                        onClick = {
                            val trimmed = nameState.text.toString().trim()
                            if (trimmed.isEmpty()) {
                                nameError = context.getString(R.string.nfc_field_name_empty)
                                return@StyleButton
                            }
                            val saved = onSaveEdit(active.id, trimmed, selectedIcon, colorStart, colorEnd)
                            if (saved != null) {
                                onDismissRequest()
                            }
                        },
                        variant = StyleButtonVariant.PRIMARY,
                        modifier = Modifier.weight(1f),
                    )
                }

                StyleButton(
                    text = stringResource(R.string.nfc_delete_action),
                    onClick = { confirmDelete = true },
                    variant = StyleButtonVariant.DESTRUCTIVE,
                    icon = TabIcons.Trash,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    StyleConfirmDialog(
        show = confirmDelete && active != null,
        title = stringResource(R.string.nfc_delete_confirm_title),
        message = stringResource(R.string.nfc_delete_confirm_message, active?.name.orEmpty()),
        confirmText = stringResource(R.string.nfc_delete_action),
        cancelText = stringResource(R.string.action_cancel),
        scope = OverlayScope.GLOBAL,
        destructive = true,
        onConfirm = {
            val target = active
            confirmDelete = false
            onDismissRequest()
            if (target != null) onDelete(target)
        },
        onDismissRequest = { confirmDelete = false },
        onDismissFinished = {
            if (!show) cachedRecord = null
        },
    )
}

@Composable
private fun NfcScanStepContent(
    status: NfcAdapterStatus,
    scanError: String?,
    onOpenNfcSettings: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val badgeColor = when (uiStyle) {
            UiStyle.MIUIX -> if (status == NfcAdapterStatus.READY) {
                MiuixTheme.colorScheme.primary
            } else {
                MiuixTheme.colorScheme.secondaryContainer
            }
            UiStyle.M3E -> if (status == NfcAdapterStatus.READY) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            }
        }
        val iconTint = when (uiStyle) {
            UiStyle.MIUIX -> if (status == NfcAdapterStatus.READY) {
                MiuixTheme.colorScheme.onPrimary
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            }
            UiStyle.M3E -> if (status == NfcAdapterStatus.READY) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        }
        Box(
            modifier = Modifier
                .size(64.dp)
                .then(
                    if (uiStyle == UiStyle.MIUIX) {
                        Modifier.squircleBackground(color = badgeColor, cornerRadius = 20.dp)
                    } else {
                        Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(badgeColor)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (uiStyle == UiStyle.MIUIX) {
                MiuixIcon(
                    imageVector = TabIcons.Nfc,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(32.dp),
                )
            } else {
                Icon(
                    imageVector = TabIcons.Nfc,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(32.dp),
                )
            }
        }

        val headline = when (status) {
            NfcAdapterStatus.UNSUPPORTED -> stringResource(R.string.nfc_unsupported_title)
            NfcAdapterStatus.DISABLED -> stringResource(R.string.nfc_disabled_title)
            NfcAdapterStatus.READY -> stringResource(R.string.nfc_scan_prompt_title)
        }
        val description = when (status) {
            NfcAdapterStatus.UNSUPPORTED -> stringResource(R.string.nfc_unsupported_hint)
            NfcAdapterStatus.DISABLED -> stringResource(R.string.nfc_disabled_hint)
            NfcAdapterStatus.READY -> stringResource(R.string.nfc_scan_prompt_hint)
        }

        if (uiStyle == UiStyle.MIUIX) {
            MiuixText(
                text = headline,
                style = MiuixTheme.textStyles.title4,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            MiuixText(
                text = description,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
        } else {
            Text(
                text = headline,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        if (!scanError.isNullOrBlank()) {
            val errorColor = if (uiStyle == UiStyle.MIUIX) {
                MiuixTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.error
            }
            if (uiStyle == UiStyle.MIUIX) {
                MiuixText(
                    text = scanError,
                    style = MiuixTheme.textStyles.body2,
                    color = errorColor,
                    textAlign = TextAlign.Center,
                )
            } else {
                Text(
                    text = scanError,
                    style = MaterialTheme.typography.bodySmall,
                    color = errorColor,
                    textAlign = TextAlign.Center,
                )
            }
        }

        if (status == NfcAdapterStatus.DISABLED) {
            StyleButton(
                text = stringResource(R.string.nfc_open_settings),
                onClick = onOpenNfcSettings,
                variant = StyleButtonVariant.PRIMARY,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            )
        } else if (status == NfcAdapterStatus.READY) {
            val tip = stringResource(R.string.nfc_scan_dynamic_tip)
            if (uiStyle == UiStyle.MIUIX) {
                MiuixText(
                    text = tip,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp),
                )
            } else {
                Text(
                    text = tip,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun NfcDetectedTargetBanner(parsed: ParsedNfcTag) {
    val uiStyle = LocalUiStyle.current
    val previewRecord = NfcTagRecord(
        id = "",
        name = "",
        uri = parsed.uri,
        aarPackage = parsed.aarPackage,
        mimeType = parsed.mimeType,
        rawNdefBase64 = parsed.rawNdefBase64,
        shortcutColorStart = 0,
        shortcutColorEnd = 0,
        createdAtMs = 0L,
    )
    val summary = formatNfcSubtitle(previewRecord)
    val detail = parsed.uri.ifBlank { parsed.mimeType }
    val label = stringResource(R.string.nfc_detected_target)

    when (uiStyle) {
        UiStyle.MIUIX -> {
            MiuixCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MiuixText(
                        text = "$label · $summary",
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.primary,
                    )
                    MiuixText(
                        text = detail,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        UiStyle.M3E -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "$label · $summary",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun NfcShortcutPreviewCard(
    iconKey: NfcIconKey,
    colorStart: Int,
    colorEnd: Int,
    onRerollColor: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val previewBody: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 与桌面快捷方式 315° 渐变 + 白色场景图标保持所见即所得一致。
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .then(
                        if (uiStyle == UiStyle.MIUIX) {
                            Modifier.squircleClip(15.dp)
                        } else {
                            Modifier.clip(RoundedCornerShape(15.dp))
                        },
                    )
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(colorStart), Color(colorEnd)),
                            start = Offset.Zero,
                            end = Offset(160f, 160f),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NfcIconCatalog.imageVectorFor(iconKey),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = stringResource(R.string.nfc_shortcut_preview_title),
                        style = MiuixTheme.textStyles.headline2,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(2.dp))
                    MiuixText(
                        text = stringResource(R.string.nfc_shortcut_preview_hint),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.nfc_shortcut_preview_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.nfc_shortcut_preview_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            StyleButton(
                text = stringResource(R.string.nfc_reroll_color),
                onClick = onRerollColor,
                variant = StyleButtonVariant.TONAL,
            )
        }
    }

    when (uiStyle) {
        UiStyle.MIUIX -> MiuixCard(modifier = Modifier.fillMaxWidth()) { previewBody() }
        UiStyle.M3E -> Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            content = previewBody,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NfcIconPickerSection(
    selected: NfcIconKey,
    onSelect: (NfcIconKey) -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val sectionTitle = stringResource(R.string.nfc_field_icon)
        if (uiStyle == UiStyle.MIUIX) {
            MiuixText(
                text = sectionTitle,
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(start = 4.dp),
            )
        } else {
            Text(
                text = sectionTitle,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NfcIconKey.entries.forEach { key ->
                val isSelected = key == selected
                val containerColor = when (uiStyle) {
                    UiStyle.MIUIX -> if (isSelected) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.secondaryContainer
                    }
                    UiStyle.M3E -> if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                }
                val contentColor = when (uiStyle) {
                    UiStyle.MIUIX -> if (isSelected) {
                        MiuixTheme.colorScheme.onPrimary
                    } else {
                        MiuixTheme.colorScheme.onBackground
                    }
                    UiStyle.M3E -> if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                }
                val borderColor = if (isSelected && uiStyle == UiStyle.M3E) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.Transparent
                }
                Column(
                    modifier = Modifier
                        .width(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(containerColor)
                        .border(width = 1.5.dp, color = borderColor, shape = RoundedCornerShape(14.dp))
                        .clickable { onSelect(key) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = NfcIconCatalog.imageVectorFor(key),
                        contentDescription = key.label,
                        tint = contentColor,
                        modifier = Modifier.size(20.dp),
                    )
                    if (uiStyle == UiStyle.MIUIX) {
                        MiuixText(
                            text = key.label,
                            style = MiuixTheme.textStyles.footnote1,
                            color = contentColor,
                            maxLines = 1,
                        )
                    } else {
                        Text(
                            text = key.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NfcRawContentCard(
    record: NfcTagRecord,
    onCopy: (String) -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val copyPayload = record.uri.ifBlank { record.mimeType }
    val body: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = stringResource(R.string.nfc_raw_content_label),
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.nfc_raw_content_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (copyPayload.isNotBlank()) {
                    if (uiStyle == UiStyle.MIUIX) {
                        MiuixIconButton(
                            onClick = { onCopy(copyPayload) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            MiuixIcon(
                                imageVector = TabIcons.Copy,
                                contentDescription = stringResource(R.string.nfc_copy_content),
                                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { onCopy(copyPayload) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = TabIcons.Copy,
                                contentDescription = stringResource(R.string.nfc_copy_content),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
            if (record.uri.isNotBlank()) {
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = record.uri,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onBackground,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = record.uri,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (record.aarPackage.isNotBlank()) {
                val appLine = "${stringResource(R.string.nfc_raw_package_label)}：${record.aarPackage}"
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = appLine,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                } else {
                    Text(
                        text = appLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (record.mimeType.isNotBlank()) {
                val mimeLine = "${stringResource(R.string.nfc_raw_mime_label)}：${record.mimeType}"
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = mimeLine,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                } else {
                    Text(
                        text = mimeLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    when (uiStyle) {
        UiStyle.MIUIX -> MiuixCard(modifier = Modifier.fillMaxWidth()) { body() }
        UiStyle.M3E -> Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            content = body,
        )
    }
}
