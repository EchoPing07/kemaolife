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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.toShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.NfcIconKey
import com.github.echoping07.kemaolife.data.NfcTagRecord
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.kit.KitM3EGroupMetrics
import com.github.echoping07.kemaolife.ui.kit.OverlayScope
import com.github.echoping07.kemaolife.ui.kit.StyleBottomSheet
import com.github.echoping07.kemaolife.ui.kit.StyleButton
import com.github.echoping07.kemaolife.ui.kit.StyleButtonVariant
import com.github.echoping07.kemaolife.ui.kit.StyleConfirmDialog
import com.github.echoping07.kemaolife.ui.kit.StyleGroupItem
import com.github.echoping07.kemaolife.ui.kit.StyleTextField
import com.github.echoping07.kemaolife.ui.theme.LocalAppSemanticColors
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay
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

private fun previewRecordFrom(parsed: ParsedNfcTag): NfcTagRecord = NfcTagRecord(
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

/**
 * 双风格「添加 NFC 标签」底部弹层（两步：前台贴卡读取 → 命名选图标保存）。
 *
 * 弹层可见且宿主处于 `RESUMED` 的**整个期间**均保持 `enableReaderMode` 激活：
 * 读到结果切入保存表单后不立刻 `disableReaderMode`，而是由回调静默吞掉后续贴卡事件，
 * 避免用户手还没移开标签时系统 NFC 接管并立即拉起支付宝等外部 App；
 * 仅在弹层关闭或切后台时才释放 ReaderMode，平时绝不拦截系统公交卡或门禁卡。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NfcAddTagSheet(
    show: Boolean,
    onDismissRequest: () -> Unit,
    onSave: (name: String, parsed: ParsedNfcTag, iconKey: NfcIconKey) -> Unit,
) {
    val context = LocalContext.current
    val uiStyle = LocalUiStyle.current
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
    val openNfcSettings: () -> Unit = {
        try {
            context.startActivity(
                Intent(Settings.ACTION_NFC_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Exception) {
        }
    }
    val onRescan: () -> Unit = {
        scanConsumed.set(false)
        parsedTag = null
        scanError = null
        nameError = null
        manualIconPicked = false
    }
    val onSubmitSave: (ParsedNfcTag) -> Unit = { tag ->
        val trimmed = nameState.text.toString().trim()
        if (trimmed.isEmpty()) {
            nameError = context.getString(R.string.nfc_field_name_empty)
        } else {
            onSave(trimmed, tag, selectedIcon)
            onDismissRequest()
        }
    }

    StyleBottomSheet(
        show = show,
        onDismissRequest = onDismissRequest,
        scope = OverlayScope.GLOBAL,
        // M3E 侧由内部 NfcM3ESheetHeader 承载异形底托 + Emphasized 标题，不渲染通用纯文本顶栏。
        title = if (uiStyle == UiStyle.MIUIX) title else null,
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
        when (uiStyle) {
            UiStyle.MIUIX -> {
                val scrollState = rememberScrollState()
                val tag = parsedTag
                if (tag == null) {
                    MiuixNfcScanStepContent(
                        status = adapterStatus,
                        scanError = scanError,
                        onOpenNfcSettings = openNfcSettings,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        MiuixNfcDetectedTargetBanner(parsed = tag)

                        StyleTextField(
                            state = nameState,
                            label = stringResource(R.string.nfc_field_name),
                            errorText = nameError,
                        )

                        MiuixNfcIconPickerSection(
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
                                onClick = onRescan,
                                variant = StyleButtonVariant.SECONDARY,
                                modifier = Modifier.weight(1f),
                            )
                            StyleButton(
                                text = stringResource(R.string.action_save),
                                onClick = { onSubmitSave(tag) },
                                variant = StyleButtonVariant.PRIMARY,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            UiStyle.M3E -> {
                val motionEnabled = animationsEnabled()
                val semantic = LocalAppSemanticColors.current
                val spatialSizeSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
                val spatialFloatSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
                val effectsFloatSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

                val tag = parsedTag
                val headerSubtitle = if (tag == null) {
                    when (adapterStatus) {
                        NfcAdapterStatus.READY -> stringResource(R.string.nfc_scan_listening_badge)
                        NfcAdapterStatus.DISABLED -> stringResource(R.string.nfc_scan_disabled_badge)
                        NfcAdapterStatus.UNSUPPORTED -> stringResource(R.string.nfc_scan_unsupported_badge)
                    }
                } else {
                    stringResource(R.string.nfc_save_sheet_subtitle)
                }
                val headerIcon = if (tag == null) TabIcons.Nfc else NfcIconCatalog.imageVectorFor(selectedIcon)
                val headerBg = when {
                    tag != null -> MaterialTheme.colorScheme.primaryContainer
                    adapterStatus == NfcAdapterStatus.READY -> MaterialTheme.colorScheme.secondaryContainer
                    adapterStatus == NfcAdapterStatus.DISABLED -> semantic.warningContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                }
                val headerFg = when {
                    tag != null -> MaterialTheme.colorScheme.onPrimaryContainer
                    adapterStatus == NfcAdapterStatus.READY -> MaterialTheme.colorScheme.onSecondaryContainer
                    adapterStatus == NfcAdapterStatus.DISABLED -> semantic.onWarningContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding(),
                ) {
                    M3ENfcSheetHeader(
                        title = title,
                        subtitle = headerSubtitle,
                        icon = headerIcon,
                        badgeContainerColor = headerBg,
                        badgeContentColor = headerFg,
                    )
                    Spacer(Modifier.height(16.dp))

                    AnimatedContent(
                        targetState = tag,
                        contentKey = { it != null },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        transitionSpec = {
                            if (motionEnabled) {
                                ((fadeIn(effectsFloatSpec) + scaleIn(initialScale = 0.95f, animationSpec = spatialFloatSpec)) togetherWith
                                    fadeOut(effectsFloatSpec))
                                    .using(SizeTransform(clip = false) { _, _ -> spatialSizeSpec })
                            } else {
                                (EnterTransition.None togetherWith ExitTransition.None)
                                    .using(SizeTransform(clip = false) { _, _ -> snap() })
                            }
                        },
                        label = "nfcAddStep",
                    ) { activeTag ->
                        if (activeTag == null) {
                            M3ENfcScanStepContent(
                                status = adapterStatus,
                                scanError = scanError,
                                onOpenNfcSettings = openNfcSettings,
                            )
                        } else {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f, fill = false)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    M3ENfcDetectedTargetBanner(parsed = activeTag)

                                    M3ENfcNameTextField(
                                        state = nameState,
                                        errorText = nameError,
                                    )

                                    M3ENfcIconPickerSection(
                                        selected = selectedIcon,
                                        onSelect = { key ->
                                            selectedIcon = key
                                            manualIconPicked = true
                                        },
                                    )
                                }

                                Spacer(Modifier.height(16.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    StyleButton(
                                        text = stringResource(R.string.nfc_rescan),
                                        onClick = onRescan,
                                        variant = StyleButtonVariant.TONAL,
                                        mediumSize = true,
                                        icon = TabIcons.Refresh,
                                        modifier = Modifier.weight(1f),
                                    )
                                    StyleButton(
                                        text = stringResource(R.string.action_save),
                                        onClick = { onSubmitSave(activeTag) },
                                        variant = StyleButtonVariant.PRIMARY,
                                        mediumSize = true,
                                        icon = TabIcons.Check,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 双风格「管理 NFC 标签」底部弹层：
 * 预览桌面快捷方式（含实时随机渐变底色与换色按钮）、编辑名称/图标、查看复制原始内容、添加桌面与删除确认。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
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
    val uiStyle = LocalUiStyle.current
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

    val sheetTitle = stringResource(R.string.nfc_edit_sheet_title)
    val onRerollColor: () -> Unit = {
        val next = NfcIconCatalog.generateRandomGradient(
            existingStartColors = existingStartColors + colorStart,
        )
        colorStart = next.startColor
        colorEnd = next.endColor
    }
    val onPinClick: (NfcTagRecord) -> Unit = { target ->
        val trimmed = nameState.text.toString().trim()
        if (trimmed.isEmpty()) {
            nameError = context.getString(R.string.nfc_field_name_empty)
        } else {
            val saved = onSaveEdit(target.id, trimmed, selectedIcon, colorStart, colorEnd) ?: target
            onDismissRequest()
            onPinShortcut(saved)
        }
    }
    val onSaveClick: (NfcTagRecord) -> Unit = { target ->
        val trimmed = nameState.text.toString().trim()
        if (trimmed.isEmpty()) {
            nameError = context.getString(R.string.nfc_field_name_empty)
        } else {
            val saved = onSaveEdit(target.id, trimmed, selectedIcon, colorStart, colorEnd)
            if (saved != null) {
                onDismissRequest()
            }
        }
    }

    StyleBottomSheet(
        show = show,
        onDismissRequest = onDismissRequest,
        scope = OverlayScope.GLOBAL,
        title = if (uiStyle == UiStyle.MIUIX) sheetTitle else null,
        onDismissFinished = {
            if (!confirmDelete) {
                cachedRecord = null
            }
        },
    ) {
        if (active != null) {
            when (uiStyle) {
                UiStyle.MIUIX -> {
                    val scrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        MiuixNfcShortcutPreviewCard(
                            iconKey = selectedIcon,
                            colorStart = colorStart,
                            colorEnd = colorEnd,
                            onRerollColor = onRerollColor,
                        )

                        StyleTextField(
                            state = nameState,
                            label = stringResource(R.string.nfc_field_name),
                            errorText = nameError,
                        )

                        MiuixNfcIconPickerSection(
                            selected = selectedIcon,
                            onSelect = { selectedIcon = it },
                        )

                        MiuixNfcRawContentCard(
                            record = active,
                            onCopy = onCopyContent,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            StyleButton(
                                text = stringResource(R.string.nfc_add_to_home),
                                onClick = { onPinClick(active) },
                                variant = StyleButtonVariant.SECONDARY,
                                icon = TabIcons.LayoutGridAdd,
                                modifier = Modifier.weight(1f),
                            )
                            StyleButton(
                                text = stringResource(R.string.action_save),
                                onClick = { onSaveClick(active) },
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

                UiStyle.M3E -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .imePadding(),
                    ) {
                        val deleteLabel = stringResource(R.string.nfc_delete_action)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = sheetTitle,
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TooltipBox(
                                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
                                    TooltipAnchorPosition.Above,
                                ),
                                tooltip = { PlainTooltip { Text(deleteLabel) } },
                                state = rememberTooltipState(),
                            ) {
                                IconButton(
                                    onClick = { confirmDelete = true },
                                ) {
                                    Icon(
                                        imageVector = TabIcons.Trash,
                                        contentDescription = deleteLabel,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            val previewName = currentName.trim().ifEmpty {
                                active.name.ifBlank { stringResource(R.string.nfc_shortcut_preview_title) }
                            }
                            M3ENfcShortcutPreviewCard(
                                displayName = previewName,
                                subtitle = formatNfcSubtitle(active),
                                iconKey = selectedIcon,
                                colorStart = colorStart,
                                colorEnd = colorEnd,
                                onRerollColor = onRerollColor,
                            )

                            M3ENfcNameTextField(
                                state = nameState,
                                errorText = nameError,
                            )

                            M3ENfcIconPickerSection(
                                selected = selectedIcon,
                                onSelect = { selectedIcon = it },
                            )

                            M3ENfcRawContentSection(
                                record = active,
                                onCopy = onCopyContent,
                            )
                        }

                        Spacer(Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            StyleButton(
                                text = stringResource(R.string.nfc_add_to_home),
                                onClick = { onPinClick(active) },
                                variant = StyleButtonVariant.TONAL,
                                mediumSize = true,
                                icon = TabIcons.LayoutGridAdd,
                                modifier = Modifier.weight(1f),
                            )
                            StyleButton(
                                text = stringResource(R.string.action_save),
                                onClick = { onSaveClick(active) },
                                variant = StyleButtonVariant.PRIMARY,
                                mediumSize = true,
                                icon = TabIcons.Check,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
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

// ---------------------------------------------------------------------------
// MD3 Expressive 专属弹层组件
// ---------------------------------------------------------------------------

/** M3E 弹层顶部语义锚点：延续服务页 NFC 域 `MaterialShapes.Slanted` 异形底托 + `*Emphasized` 标题。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3ENfcSheetHeader(
    title: String,
    subtitle: String,
    icon: ImageVector,
    badgeContainerColor: Color,
    badgeContentColor: Color,
    trailing: (@Composable () -> Unit)? = null,
) {
    val motionEnabled = animationsEnabled()
    val colorSpec = if (motionEnabled) {
        MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    } else {
        snap()
    }
    val fastSpatialFloat = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val fastEffectsFloat = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val animatedBg by animateColorAsState(
        targetValue = badgeContainerColor,
        animationSpec = colorSpec,
        label = "nfcHeaderBg",
    )
    val animatedFg by animateColorAsState(
        targetValue = badgeContentColor,
        animationSpec = colorSpec,
        label = "nfcHeaderFg",
    )
    val badgeShape = MaterialShapes.Slanted.toShape()

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(badgeShape)
                .background(animatedBg),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = icon,
                transitionSpec = {
                    if (motionEnabled) {
                        (fadeIn(fastEffectsFloat) + scaleIn(initialScale = 0.72f, animationSpec = fastSpatialFloat)) togetherWith
                            fadeOut(fastEffectsFloat)
                    } else {
                        EnterTransition.None togetherWith ExitTransition.None
                    }
                },
                label = "nfcHeaderIcon",
            ) { currentIcon ->
                Icon(
                    imageVector = currentIcon,
                    contentDescription = null,
                    tint = animatedFg,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3ENfcScanStepContent(
    status: NfcAdapterStatus,
    scanError: String?,
    onOpenNfcSettings: () -> Unit,
) {
    val motionEnabled = animationsEnabled()
    val semantic = LocalAppSemanticColors.current
    val spatialSizeSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    val effectsFloatSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (status) {
            NfcAdapterStatus.READY -> {
                M3ENfcSensingHero(motionEnabled = motionEnabled)
            }
            NfcAdapterStatus.DISABLED -> {
                Box(
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .size(88.dp)
                        .clip(MaterialShapes.Diamond.toShape())
                        .background(semantic.warningContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TabIcons.Nfc,
                        contentDescription = null,
                        tint = semantic.onWarningContainer,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
            NfcAdapterStatus.UNSUPPORTED -> {
                Box(
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TabIcons.Nfc,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
        }

        Text(
            text = headline,
            style = MaterialTheme.typography.headlineSmallEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        )

        AnimatedVisibility(
            visible = !scanError.isNullOrBlank(),
            enter = if (motionEnabled) {
                fadeIn(effectsFloatSpec) + expandVertically(spatialSizeSpec)
            } else {
                EnterTransition.None
            },
            exit = if (motionEnabled) {
                fadeOut(effectsFloatSpec) + shrinkVertically(spatialSizeSpec)
            } else {
                ExitTransition.None
            },
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = TabIcons.AlertCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = scanError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (status == NfcAdapterStatus.DISABLED) {
            StyleButton(
                text = stringResource(R.string.nfc_open_settings),
                onClick = onOpenNfcSettings,
                variant = StyleButtonVariant.PRIMARY,
                mediumSize = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            )
        } else if (status == NfcAdapterStatus.READY) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                shape = MaterialTheme.shapes.largeIncreased,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = TabIcons.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.nfc_scan_dynamic_tip),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * 「等待贴卡」Hero Moment（遵循 M3E 动效与形状规范）：
 * - 使用官方 `LoadingIndicator` 驱动 `MaterialShapes` 对称多边形序列（`SoftBurst` → `Cookie9Sided` →
 *   `Sunny` → `Cookie7Sided` → `Clover8Leaf`）的弹簧形变与持续旋转，严禁手写固定时长线性圆环；
 * - 外层柔和 `CircleShape` 底托与内层居中稳态 NFC 图标形成 2.5D 分层景深，图标不随底层旋转、始终清晰可读；
 * - 系统关闭动画时退化为静态 `SoftBurst` 异形徽标，零布局跳动。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3ENfcSensingHero(motionEnabled: Boolean) {
    val sensingPolygons = remember {
        listOf(
            MaterialShapes.SoftBurst,
            MaterialShapes.Cookie9Sided,
            MaterialShapes.Sunny,
            MaterialShapes.Cookie7Sided,
            MaterialShapes.Clover8Leaf,
        )
    }

    Box(
        modifier = Modifier
            .padding(vertical = 4.dp)
            .size(120.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)),
        contentAlignment = Alignment.Center,
    ) {
        if (motionEnabled) {
            // LoadingIndicator 内置 Active/Container ≈ 38/48 比例：120dp 下活性形变体约 95dp，
            // 完整嵌套在 120dp 柔色底圆内，具备 M3E 原生弹簧过冲形变与丝滑旋转。
            LoadingIndicator(
                modifier = Modifier.size(120.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                polygons = sensingPolygons,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(MaterialShapes.SoftBurst.toShape())
                    .background(MaterialTheme.colorScheme.primaryContainer),
            )
        }

        Icon(
            imageVector = TabIcons.Nfc,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(36.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3ENfcDetectedTargetBanner(parsed: ParsedNfcTag) {
    val semantic = LocalAppSemanticColors.current
    val summary = formatNfcSubtitle(previewRecordFrom(parsed))
    val detail = parsed.uri.ifBlank { parsed.mimeType }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.largeIncreased,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(semantic.successContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TabIcons.CircleCheck,
                    contentDescription = null,
                    tint = semantic.onSuccessContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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

/** M3E 名称输入框：大圆角（`16.dp`）、无重复左侧图标、一键清空按钮与键盘完成收起。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3ENfcNameTextField(
    state: TextFieldState,
    errorText: String?,
) {
    val motionEnabled = animationsEnabled()
    val focusManager = LocalFocusManager.current
    val fastSpatialFloat = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val fastEffectsFloat = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val hasError = !errorText.isNullOrBlank()
    val hasText = state.text.isNotEmpty()

    OutlinedTextField(
        state = state,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.nfc_field_name)) },
        isError = hasError,
        supportingText = errorText?.takeIf { it.isNotBlank() }?.let { msg -> { Text(msg) } },
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        onKeyboardAction = { focusManager.clearFocus() },
        shape = MaterialTheme.shapes.large,
        trailingIcon = {
            AnimatedVisibility(
                visible = hasText,
                enter = if (motionEnabled) {
                    fadeIn(fastEffectsFloat) + scaleIn(initialScale = 0.75f, animationSpec = fastSpatialFloat)
                } else {
                    EnterTransition.None
                },
                exit = if (motionEnabled) {
                    fadeOut(fastEffectsFloat) + scaleOut(targetScale = 0.75f, animationSpec = fastSpatialFloat)
                } else {
                    ExitTransition.None
                },
            ) {
                IconButton(onClick = { state.clearText() }) {
                    Icon(
                        imageVector = TabIcons.Clear,
                        contentDescription = stringResource(R.string.nfc_clear_name),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        },
    )
}

/**
 * M3E 单行横向滚动 Shape-Morph 场景图标选择器：
 * 每项上下排布 `48.dp × 48.dp` 图标容器 + 下方 `labelSmall` 短名。
 * 未选为全圆（`24.dp` 圆角）+ `surfaceContainerHigh` / `onSurfaceVariant`；
 * 选中经 `animateDpAsState(fastSpatialSpec)` 形变为 `14.dp` 方圆 + `primaryContainer` / `onPrimaryContainer`
 * 与 `labelSmallEmphasized`，标注 `Role.RadioButton` 并保留触觉反馈。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3ENfcIconPickerSection(
    selected: NfcIconKey,
    onSelect: (NfcIconKey) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val motionEnabled = animationsEnabled()
    val fastSpatialDp = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val colorSpec = if (motionEnabled) {
        MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    } else {
        snap()
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.nfc_field_icon),
            style = MaterialTheme.typography.labelLargeEmphasized,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp),
        )

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            items(items = NfcIconKey.entries, key = { it.id }) { key ->
                val isSelected = key == selected
                val cornerRadius by animateDpAsState(
                    targetValue = if (isSelected) 14.dp else 24.dp,
                    animationSpec = if (motionEnabled) fastSpatialDp else snap(),
                    label = "nfcIconCorner",
                )
                val containerColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    animationSpec = colorSpec,
                    label = "nfcIconBg",
                )
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = colorSpec,
                    label = "nfcIconFg",
                )
                val labelColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = colorSpec,
                    label = "nfcIconLabel",
                )
                val morphShape = RoundedCornerShape(cornerRadius.coerceAtLeast(0.dp))

                Column(
                    modifier = Modifier
                        .width(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = {
                                if (!isSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(key)
                                }
                            },
                        )
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(morphShape)
                            .background(containerColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = NfcIconCatalog.imageVectorFor(key),
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Text(
                        text = key.label,
                        style = if (isSelected) {
                            MaterialTheme.typography.labelSmallEmphasized
                        } else {
                            MaterialTheme.typography.labelSmall
                        },
                        color = labelColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * M3E 居中 Hero 桌面快捷方式预览台：
 * 外层 `extraLarge(28.dp)` + `surfaceContainerHigh`，中央 `72.dp` 圆角渐变图标（`largeIncreased(20.dp)`）
 * 实时联动标签名称与目标摘要胶囊，右上角紧凑换色 `FilledTonalIconButton`（旋转弹簧动效 + `PlainTooltip`）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun M3ENfcShortcutPreviewCard(
    displayName: String,
    subtitle: String,
    iconKey: NfcIconKey,
    colorStart: Int,
    colorEnd: Int,
    onRerollColor: () -> Unit,
) {
    val motionEnabled = animationsEnabled()
    val colorSpec = if (motionEnabled) {
        MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    } else {
        snap()
    }
    val fastSpatialFloat = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val fastEffectsFloat = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val animatedStart by animateColorAsState(
        targetValue = Color(colorStart),
        animationSpec = colorSpec,
        label = "nfcPreviewStart",
    )
    val animatedEnd by animateColorAsState(
        targetValue = Color(colorEnd),
        animationSpec = colorSpec,
        label = "nfcPreviewEnd",
    )
    var rerollTurns by remember { mutableIntStateOf(0) }
    val rerollRotation by animateFloatAsState(
        targetValue = rerollTurns * 180f,
        animationSpec = if (motionEnabled) fastSpatialFloat else snap(),
        label = "nfcRerollSpin",
    )
    val rerollLabel = stringResource(R.string.nfc_reroll_color)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(MaterialTheme.shapes.largeIncreased)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(animatedStart, animatedEnd),
                                start = Offset.Zero,
                                end = Offset.Infinite,
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = iconKey,
                        transitionSpec = {
                            if (motionEnabled) {
                                (fadeIn(fastEffectsFloat) + scaleIn(initialScale = 0.72f, animationSpec = fastSpatialFloat)) togetherWith
                                    fadeOut(fastEffectsFloat)
                            } else {
                                EnterTransition.None togetherWith ExitTransition.None
                            }
                        },
                        label = "nfcPreviewIcon",
                    ) { currentKey ->
                        Icon(
                            imageVector = NfcIconCatalog.imageVectorFor(currentKey),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            TooltipBox(
                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
                    TooltipAnchorPosition.Above,
                ),
                tooltip = { PlainTooltip { Text(rerollLabel) } },
                state = rememberTooltipState(),
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                FilledTonalIconButton(
                    onClick = {
                        rerollTurns += 1
                        onRerollColor()
                    },
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) {
                    Icon(
                        imageVector = TabIcons.Refresh,
                        contentDescription = rerollLabel,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = rerollRotation },
                    )
                }
            }
        }
    }
}

private data class NfcRawDetailItem(
    val label: String,
    val value: String,
    val maxLines: Int,
)

/**
 * M3E 原始内容折叠区块（渐进披露）：
 * 默认折叠为一行 `shapes.large(16.dp)` 的摘要行（左侧标题 + 1 行截断摘要，右侧一键复制按钮 + 旋转 180° 展开箭头）；
 * 点击整行通过 `AnimatedVisibility` 展开完整 URI / 包名 / MIME 分组列表，每行仍可点击单独复制。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3ENfcRawContentSection(
    record: NfcTagRecord,
    onCopy: (String) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val motionEnabled = animationsEnabled()
    val fastSpatialFloat = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val fastEffectsFloat = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val defaultSpatialSize = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    val defaultEffectsFloat = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    var expanded by remember(record.id) { mutableStateOf(false) }
    var copiedKey by remember(record.id) { mutableStateOf<String?>(null) }
    var copyTick by remember(record.id) { mutableIntStateOf(0) }

    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (motionEnabled) fastSpatialFloat else snap(),
        label = "nfcRawExpandArrow",
    )

    LaunchedEffect(copiedKey, copyTick) {
        if (copiedKey != null) {
            delay(1200L)
            copiedKey = null
        }
    }

    val items = buildList {
        if (record.uri.isNotBlank()) {
            add(
                NfcRawDetailItem(
                    label = stringResource(R.string.nfc_raw_uri_label),
                    value = record.uri,
                    maxLines = 3,
                ),
            )
        }
        if (record.aarPackage.isNotBlank()) {
            add(
                NfcRawDetailItem(
                    label = stringResource(R.string.nfc_raw_package_label),
                    value = record.aarPackage,
                    maxLines = 1,
                ),
            )
        }
        if (record.mimeType.isNotBlank()) {
            add(
                NfcRawDetailItem(
                    label = stringResource(R.string.nfc_raw_mime_label),
                    value = record.mimeType,
                    maxLines = 1,
                ),
            )
        }
    }
    if (items.isEmpty()) return

    val summaryText = record.uri.ifBlank { record.mimeType.ifBlank { record.aarPackage } }
    val isSummaryCopied = copiedKey == "summary"

    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "标签原始数据",
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (summaryText.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        copiedKey = "summary"
                        copyTick += 1
                        onCopy(summaryText)
                    },
                ) {
                    AnimatedContent(
                        targetState = isSummaryCopied,
                        transitionSpec = {
                            if (motionEnabled) {
                                (fadeIn(fastEffectsFloat) + scaleIn(initialScale = 0.72f, animationSpec = fastSpatialFloat)) togetherWith
                                    fadeOut(fastEffectsFloat)
                            } else {
                                EnterTransition.None togetherWith ExitTransition.None
                            }
                        },
                        label = "nfcRawSummaryCopyIcon",
                    ) { copied ->
                        Icon(
                            imageVector = if (copied) TabIcons.Check else TabIcons.Copy,
                            contentDescription = stringResource(R.string.nfc_copy_content),
                            tint = if (copied) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Icon(
                    imageVector = TabIcons.ChevronDown,
                    contentDescription = stringResource(
                        if (expanded) R.string.action_collapse else R.string.action_expand,
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = arrowRotation },
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = if (motionEnabled) {
                expandVertically(defaultSpatialSize) + fadeIn(defaultEffectsFloat)
            } else {
                EnterTransition.None
            },
            exit = if (motionEnabled) {
                shrinkVertically(defaultSpatialSize) + fadeOut(defaultEffectsFloat)
            } else {
                ExitTransition.None
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(KitM3EGroupMetrics.SegmentedGap),
            ) {
                items.forEachIndexed { index, item ->
                    val itemKey = "item_$index"
                    val isCopied = copiedKey == itemKey
                    StyleGroupItem(
                        position = groupPositionFor(index, items.size),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        outerCorner = KitM3EGroupMetrics.DenseOuterCorner,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            copiedKey = itemKey
                            copyTick += 1
                            onCopy(item.value)
                        },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = item.value,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = item.maxLines,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            AnimatedContent(
                                targetState = isCopied,
                                transitionSpec = {
                                    if (motionEnabled) {
                                        (fadeIn(fastEffectsFloat) + scaleIn(initialScale = 0.72f, animationSpec = fastSpatialFloat)) togetherWith
                                            fadeOut(fastEffectsFloat)
                                    } else {
                                        EnterTransition.None togetherWith ExitTransition.None
                                    }
                                },
                                label = "nfcRawCopyIcon",
                            ) { copied ->
                                Icon(
                                    imageVector = if (copied) TabIcons.Check else TabIcons.Copy,
                                    contentDescription = stringResource(R.string.nfc_copy_content),
                                    tint = if (copied) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Miuix 专属弹层组件（保持原有 Miuix 视觉与间距规范）
// ---------------------------------------------------------------------------

@Composable
private fun MiuixNfcScanStepContent(
    status: NfcAdapterStatus,
    scanError: String?,
    onOpenNfcSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val badgeColor = if (status == NfcAdapterStatus.READY) {
            MiuixTheme.colorScheme.primary
        } else {
            MiuixTheme.colorScheme.secondaryContainer
        }
        val iconTint = if (status == NfcAdapterStatus.READY) {
            MiuixTheme.colorScheme.onPrimary
        } else {
            MiuixTheme.colorScheme.onSurfaceVariantSummary
        }
        Box(
            modifier = Modifier
                .size(64.dp)
                .squircleBackground(color = badgeColor, cornerRadius = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            MiuixIcon(
                imageVector = TabIcons.Nfc,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(32.dp),
            )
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

        if (!scanError.isNullOrBlank()) {
            MiuixText(
                text = scanError,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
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
            MiuixText(
                text = stringResource(R.string.nfc_scan_dynamic_tip),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun MiuixNfcDetectedTargetBanner(parsed: ParsedNfcTag) {
    val summary = formatNfcSubtitle(previewRecordFrom(parsed))
    val detail = parsed.uri.ifBlank { parsed.mimeType }
    val label = stringResource(R.string.nfc_detected_target)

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

@Composable
private fun MiuixNfcShortcutPreviewCard(
    iconKey: NfcIconKey,
    colorStart: Int,
    colorEnd: Int,
    onRerollColor: () -> Unit,
) {
    MiuixCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .squircleClip(15.dp)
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
            }
            Spacer(Modifier.width(8.dp))
            StyleButton(
                text = stringResource(R.string.nfc_reroll_color),
                onClick = onRerollColor,
                variant = StyleButtonVariant.TONAL,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MiuixNfcIconPickerSection(
    selected: NfcIconKey,
    onSelect: (NfcIconKey) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MiuixText(
            text = stringResource(R.string.nfc_field_icon),
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(start = 4.dp),
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NfcIconKey.entries.forEach { key ->
                val isSelected = key == selected
                val containerColor = if (isSelected) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.secondaryContainer
                }
                val contentColor = if (isSelected) {
                    MiuixTheme.colorScheme.onPrimary
                } else {
                    MiuixTheme.colorScheme.onBackground
                }
                Column(
                    modifier = Modifier
                        .width(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(containerColor)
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
                    MiuixText(
                        text = key.label,
                        style = MiuixTheme.textStyles.footnote1,
                        color = contentColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiuixNfcRawContentCard(
    record: NfcTagRecord,
    onCopy: (String) -> Unit,
) {
    val copyPayload = record.uri.ifBlank { record.mimeType }
    MiuixCard(modifier = Modifier.fillMaxWidth()) {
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
                MiuixText(
                    text = stringResource(R.string.nfc_raw_content_label),
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.weight(1f),
                )
                if (copyPayload.isNotBlank()) {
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
                }
            }
            if (record.uri.isNotBlank()) {
                MiuixText(
                    text = record.uri,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onBackground,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (record.aarPackage.isNotBlank()) {
                MiuixText(
                    text = "${stringResource(R.string.nfc_raw_package_label)}：${record.aarPackage}",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            if (record.mimeType.isNotBlank()) {
                MiuixText(
                    text = "${stringResource(R.string.nfc_raw_mime_label)}：${record.mimeType}",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
