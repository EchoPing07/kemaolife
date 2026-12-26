package com.github.echoping07.kemaolife.ui

import android.app.DatePickerDialog as AndroidDatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold as M3Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton as M3TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonSize
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.ClassroomItem
import com.github.echoping07.kemaolife.data.ClassroomMeta
import com.github.echoping07.kemaolife.data.ClassroomOption
import com.github.echoping07.kemaolife.data.ClassroomReport
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.kit.BlurredBar
import com.github.echoping07.kemaolife.ui.kit.KitM3EGroupMetrics
import com.github.echoping07.kemaolife.ui.kit.KitMaxContentWidth
import com.github.echoping07.kemaolife.ui.kit.OverlaySessionGuard
import com.github.echoping07.kemaolife.ui.kit.StyleButton
import com.github.echoping07.kemaolife.ui.kit.StyleButtonVariant
import com.github.echoping07.kemaolife.ui.kit.StyleGroupItem
import com.github.echoping07.kemaolife.ui.kit.StyleLoadingIndicator
import com.github.echoping07.kemaolife.ui.kit.m3eGroupShape
import com.github.echoping07.kemaolife.ui.kit.recordKitBackdrop
import com.github.echoping07.kemaolife.ui.kit.rememberDynamicContentPadding
import com.github.echoping07.kemaolife.ui.kit.rememberKitBackdrop
import com.github.echoping07.kemaolife.ui.kit.styleVerticalScrollBar
import com.github.echoping07.kemaolife.ui.theme.LocalAppSemanticColors
import com.github.echoping07.kemaolife.ui.theme.LocalMiuixBlurActive
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TabRow as MiuixTabRow
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max

/** 与 Go 侧 `internal/core/classroom/protocol.go` 对齐的 6 大节标准起止时刻展示表。 */
private val CLASSROOM_SLOT_TIME_RANGES: Map<String, String> = mapOf(
    "0102" to "08:30~10:00",
    "0304" to "10:20~11:50",
    "0506" to "14:00~15:20",
    "0708" to "15:30~16:50",
    "0910" to "18:30~19:50",
    "1112" to "20:00~21:20",
)

private enum class ClassroomPickerSheet {
    CAMPUS,
    BUILDING,
    WEEK,
    WEEKDAY,
}

private data class ClassroomSheetModel(
    val title: String,
    val subtitle: String?,
    val options: List<ClassroomOption>,
    val selectedId: String,
    val onSelect: (String) -> Unit,
)

/**
 * 「教务 → 空教室」二级页：
 * - 实时按需查询空闲教室（不落盘离线占座结果），仅持久化记忆校区与教学楼 ID；
 * - 双风格（Miuix × MD3 Expressive）折叠顶栏与原生筛选控件；
 * - 结果区明确回显 `report.campusName · report.buildingName`、查询时段、`freeCount / totalCount` 与 `checkedAt`。
 */
@Composable
internal fun ClassroomScreen(
    state: AppState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onOpenEducationSettings: () -> Unit,
) {
    LaunchedEffect(Unit) { viewModel.onEnterClassroom() }
    DisposableEffect(Unit) {
        onDispose { viewModel.onExitClassroom() }
    }

    var activePicker by remember { mutableStateOf<ClassroomPickerSheet?>(null) }
    var retainedPicker by remember { mutableStateOf<ClassroomPickerSheet?>(null) }
    var showM3EDatePicker by remember { mutableStateOf(false) }

    val keywordState = rememberTextFieldState(initialText = state.classroomKeyword)
    val latestKeyword by rememberUpdatedState(state.classroomKeyword)
    LaunchedEffect(keywordState) {
        snapshotFlow { keywordState.text.toString() }.collect { typed ->
            if (typed != latestKeyword) {
                viewModel.setClassroomKeyword(typed)
            }
        }
    }
    LaunchedEffect(state.classroomKeyword) {
        if (keywordState.text.toString() != state.classroomKeyword) {
            keywordState.setTextAndPlaceCursorAtEnd(state.classroomKeyword)
        }
    }

    val missingCredentials =
        state.credentials.studentId.isBlank() || state.credentials.eduPassword.isBlank()
    val meta = state.classroomMeta
    val campuses = meta?.campuses.orEmpty()
    val buildings = state.classroomBuildings
    val slots = meta?.slots?.takeIf { it.isNotEmpty() } ?: DEFAULT_CLASSROOM_SLOTS
    val report = state.classroomReport
    val maxWeek = max(20, state.lastWeek).coerceAtMost(30)

    val selectedCampusName = campuses.firstOrNull { it.id == state.classroomCampusId }?.name
        ?: stringResource(R.string.classroom_all_campuses)
    val selectedBuildingName = buildings.firstOrNull { it.id == state.classroomBuildingId }?.name
        ?: stringResource(R.string.classroom_all_buildings)

    val slotTimeMap = remember(report) {
        buildMap {
            putAll(CLASSROOM_SLOT_TIME_RANGES)
            report?.slots.orEmpty().forEach { s ->
                if (s.startTime.isNotBlank() && s.endTime.isNotBlank()) {
                    put(s.code, "${s.startTime}~${s.endTime}")
                }
            }
        }
    }

    val metaSubtitle = formatClassroomMetaSubtitle(meta)
    val openPicker: (ClassroomPickerSheet) -> Unit = { sheet ->
        retainedPicker = sheet
        activePicker = sheet
    }
    val sheetType = activePicker ?: retainedPicker
    val sheetModel = buildClassroomSheetModel(
        type = sheetType,
        state = state,
        campuses = campuses,
        buildings = buildings,
        selectedCampusName = selectedCampusName,
        maxWeek = maxWeek,
        onSelectCampus = { id ->
            activePicker = null
            viewModel.selectClassroomCampus(id)
        },
        onSelectBuilding = { id ->
            activePicker = null
            viewModel.selectClassroomBuilding(id)
        },
        onSelectWeek = { week ->
            activePicker = null
            viewModel.setClassroomWeek(week)
        },
        onSelectWeekday = { weekday ->
            activePicker = null
            viewModel.setClassroomWeekday(weekday)
        },
    )

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> ClassroomMiuixScreen(
            state = state,
            viewModel = viewModel,
            missingCredentials = missingCredentials,
            metaSubtitle = metaSubtitle,
            selectedCampusName = selectedCampusName,
            selectedBuildingName = selectedBuildingName,
            slots = slots,
            slotTimeMap = slotTimeMap,
            keywordState = keywordState,
            activePicker = activePicker,
            sheetModel = sheetModel,
            onBack = onBack,
            onOpenEducationSettings = onOpenEducationSettings,
            onOpenPicker = openPicker,
            onDismissPicker = { activePicker = null },
            onPickerCleared = { retainedPicker = null },
        )

        UiStyle.M3E -> ClassroomM3EScreen(
            state = state,
            viewModel = viewModel,
            missingCredentials = missingCredentials,
            metaSubtitle = metaSubtitle,
            selectedCampusName = selectedCampusName,
            selectedBuildingName = selectedBuildingName,
            slots = slots,
            slotTimeMap = slotTimeMap,
            keywordState = keywordState,
            activePicker = activePicker,
            sheetModel = sheetModel,
            showDatePicker = showM3EDatePicker,
            onBack = onBack,
            onOpenEducationSettings = onOpenEducationSettings,
            onOpenPicker = openPicker,
            onDismissPicker = {
                activePicker = null
                retainedPicker = null
            },
            onOpenDatePicker = { showM3EDatePicker = true },
            onDismissDatePicker = { showM3EDatePicker = false },
        )
    }
}

// ---------------------------------------------------------------------------
// Miuix 侧实现
// ---------------------------------------------------------------------------

@Composable
private fun ClassroomMiuixScreen(
    state: AppState,
    viewModel: AppViewModel,
    missingCredentials: Boolean,
    metaSubtitle: String?,
    selectedCampusName: String,
    selectedBuildingName: String,
    slots: List<ClassroomOption>,
    slotTimeMap: Map<String, String>,
    keywordState: TextFieldState,
    activePicker: ClassroomPickerSheet?,
    sheetModel: ClassroomSheetModel?,
    onBack: () -> Unit,
    onOpenEducationSettings: () -> Unit,
    onOpenPicker: (ClassroomPickerSheet) -> Unit,
    onDismissPicker: () -> Unit,
    onPickerCleared: () -> Unit,
) {
    val listState = rememberLazyListState()
    val blurActive = LocalMiuixBlurActive.current
    val surfaceColor = MiuixTheme.colorScheme.surface
    val pageBackdrop = rememberKitBackdrop(enabled = blurActive, backgroundColor = surfaceColor)
    val useBlur = blurActive && pageBackdrop != null
    val scrollBehavior = MiuixScrollBehavior()
    val title = stringResource(R.string.academic_classroom_title)
    val report = state.classroomReport

    val sheetShow = activePicker != null && sheetModel != null
    val sheetGuard = remember { OverlaySessionGuard() }
    val sheetToken = sheetGuard.onShowChanged(sheetShow)
    val latestSheetShow by rememberUpdatedState(sheetShow)

    MiuixScaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            BlurredBar(
                backdrop = pageBackdrop,
                blurActive = useBlur,
                containerColor = surfaceColor,
                blurAlpha = 0.8f,
            ) {
                MiuixTopAppBar(
                    title = title,
                    subtitle = metaSubtitle.orEmpty(),
                    color = if (useBlur) Color.Transparent else surfaceColor,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        MiuixIconButton(
                            onClick = onBack,
                            modifier = Modifier.padding(start = 12.dp),
                        ) {
                            MiuixIcon(
                                imageVector = TabIcons.ArrowLeft,
                                contentDescription = stringResource(R.string.action_back),
                                tint = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    },
                    actions = {
                        ClassroomMiuixRefreshButton(
                            loading = state.classroomMetaLoading || state.classroomLoading,
                            result = viewModel.classroomFeedback.result,
                            onClick = viewModel::refreshClassroomMeta,
                        )
                    },
                )
            }
        },
    ) { innerPadding ->
        val listContentPadding = rememberDynamicContentPadding(
            innerPadding = innerPadding,
            extraTop = 4.dp,
            extraBottom = 24.dp,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .recordKitBackdrop(pageBackdrop)
                .background(surfaceColor),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = KitMaxContentWidth)
                    .styleVerticalScrollBar(scrollState = listState, trackPadding = listContentPadding)
                    .scrollEndHaptic()
                    .overScrollVertical(
                        onOffsetChanged = { scrollBehavior.state.overscrollOffset = it },
                    )
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .consumeWindowInsets(innerPadding),
                contentPadding = listContentPadding,
                overscrollEffect = null,
            ) {
                if (missingCredentials) {
                    item(key = "missing_credentials", contentType = "missing_credentials") {
                        ClassroomMiuixMissingCard(onOpenEducationSettings = onOpenEducationSettings)
                    }
                } else {
                    item(key = "filter_title", contentType = "section_title") {
                        SmallTitle(text = "查询条件")
                    }
                    item(key = "filter_card", contentType = "filter_card") {
                        ClassroomMiuixFilterCard(
                            state = state,
                            selectedCampusName = selectedCampusName,
                            selectedBuildingName = selectedBuildingName,
                            slots = slots,
                            slotTimeMap = slotTimeMap,
                            keywordState = keywordState,
                            onPickCampus = { onOpenPicker(ClassroomPickerSheet.CAMPUS) },
                            onPickBuilding = { onOpenPicker(ClassroomPickerSheet.BUILDING) },
                            onSelectMode = viewModel::setClassroomMode,
                            onPickWeek = { onOpenPicker(ClassroomPickerSheet.WEEK) },
                            onPickWeekday = { onOpenPicker(ClassroomPickerSheet.WEEKDAY) },
                            onDateChange = viewModel::setClassroomDate,
                            onResetToday = { viewModel.setClassroomDate(state.todayDate) },
                            onToggleSlot = viewModel::toggleClassroomSlot,
                            onQuery = { viewModel.queryClassrooms(manual = true) },
                        )
                    }

                    if (!state.classroomError.isNullOrBlank()) {
                        item(key = "error", contentType = "error") {
                            ClassroomMiuixErrorCard(message = state.classroomError)
                        }
                    }

                    when {
                        state.classroomLoading && report == null -> {
                            item(key = "loading", contentType = "loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 36.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    StyleLoadingIndicator(inlineButton = false)
                                }
                            }
                        }

                        report != null -> {
                            item(key = "result_header", contentType = "result_header") {
                                ClassroomMiuixResultHeader(report = report)
                            }

                            if (report.items.isEmpty()) {
                                item(key = "empty_result", contentType = "empty_result") {
                                    ClassroomMiuixHintCard(
                                        text = stringResource(R.string.classroom_empty_result),
                                    )
                                }
                            } else {
                                itemsIndexed(
                                    items = report.items,
                                    key = { index, item -> "${item.id}|${item.name}|$index" },
                                    contentType = { _, _ -> "classroom_item" },
                                ) { _, item ->
                                    ClassroomMiuixItemCard(item = item)
                                }
                            }
                        }

                        state.classroomError.isNullOrBlank() -> {
                            item(key = "idle", contentType = "idle") {
                                ClassroomMiuixHintCard(
                                    text = stringResource(R.string.classroom_idle_hint),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 常驻组合树的 OverlayBottomSheet，内部使用 LazyColumn。
        ClassroomMiuixOptionSheet(
            show = sheetShow,
            model = sheetModel,
            onDismissRequest = onDismissPicker,
            onDismissFinished = {
                if (sheetGuard.shouldRunDismissCleanup(sheetToken, latestSheetShow)) {
                    onPickerCleared()
                }
            },
        )
    }
}

@Composable
private fun ClassroomMiuixRefreshButton(
    loading: Boolean,
    result: ActionFeedback?,
    onClick: () -> Unit,
) {
    val semantic = LocalAppSemanticColors.current
    MiuixIconButton(
        onClick = onClick,
        enabled = !loading,
        modifier = Modifier.padding(end = 12.dp),
    ) {
        when {
            loading -> StyleLoadingIndicator(
                inlineButton = true,
                color = MiuixTheme.colorScheme.primary,
                size = 20.dp,
            )

            result != null -> {
                val (icon, tint, desc) = when (result) {
                    ActionFeedback.SUCCESS -> Triple(
                        TabIcons.Check,
                        semantic.success,
                        stringResource(R.string.action_succeeded),
                    )

                    ActionFeedback.FAILURE -> Triple(
                        TabIcons.Clear,
                        semantic.error,
                        stringResource(R.string.action_failed),
                    )

                    ActionFeedback.UNAVAILABLE -> Triple(
                        TabIcons.ExclamationMark,
                        semantic.warning,
                        stringResource(R.string.action_unavailable),
                    )
                }
                MiuixIcon(
                    imageVector = icon,
                    contentDescription = desc,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
            }

            else -> MiuixIcon(
                imageVector = TabIcons.Refresh,
                contentDescription = stringResource(R.string.classroom_refresh_meta),
                tint = MiuixTheme.colorScheme.onBackground,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun ClassroomMiuixMissingCard(onOpenEducationSettings: () -> Unit) {
    MiuixCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        insideMargin = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .squircleBackground(
                        color = MiuixTheme.colorScheme.tertiaryContainer,
                        cornerRadius = 18.dp,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                MiuixIcon(
                    imageVector = TabIcons.Building,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            MiuixText(
                text = stringResource(R.string.academic_classroom_title),
                style = MiuixTheme.textStyles.title4,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(8.dp))
            MiuixText(
                text = stringResource(R.string.classroom_missing_credentials),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            StyleButton(
                text = stringResource(R.string.grades_go_settings),
                onClick = onOpenEducationSettings,
                variant = StyleButtonVariant.SECONDARY,
            )
        }
    }
}

@Composable
private fun ClassroomMiuixFilterCard(
    state: AppState,
    selectedCampusName: String,
    selectedBuildingName: String,
    slots: List<ClassroomOption>,
    slotTimeMap: Map<String, String>,
    keywordState: TextFieldState,
    onPickCampus: () -> Unit,
    onPickBuilding: () -> Unit,
    onSelectMode: (ClassroomQueryMode) -> Unit,
    onPickWeek: () -> Unit,
    onPickWeekday: () -> Unit,
    onDateChange: (String) -> Unit,
    onResetToday: () -> Unit,
    onToggleSlot: (String) -> Unit,
    onQuery: () -> Unit,
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val buildingEnabled = state.classroomCampusId.isNotBlank() && !state.classroomBuildingsLoading
    val dateValid = state.classroomMode == ClassroomQueryMode.WEEK || isValidIsoDate(state.classroomDate)
    val modeTabs = listOf(
        stringResource(R.string.classroom_mode_week),
        stringResource(R.string.classroom_mode_date),
    )

    MiuixCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        insideMargin = PaddingValues(14.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. 并排校区 / 教学楼触发行
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ClassroomMiuixSelectorTile(
                    label = stringResource(R.string.classroom_filter_campus),
                    value = selectedCampusName,
                    icon = TabIcons.MapPin,
                    loading = state.classroomMetaLoading,
                    enabled = !state.classroomMetaLoading,
                    onClick = onPickCampus,
                    modifier = Modifier.weight(1f),
                )
                ClassroomMiuixSelectorTile(
                    label = stringResource(R.string.classroom_filter_building),
                    value = selectedBuildingName,
                    icon = TabIcons.Building,
                    loading = state.classroomBuildingsLoading,
                    enabled = buildingEnabled,
                    onClick = onPickBuilding,
                    modifier = Modifier.weight(1f),
                )
            }

            // 2. TabRow 切换「按周次 / 按日期」
            MiuixTabRow(
                tabs = modeTabs,
                selectedTabIndex = if (state.classroomMode == ClassroomQueryMode.WEEK) 0 else 1,
                onTabSelected = { index ->
                    onSelectMode(if (index == 0) ClassroomQueryMode.WEEK else ClassroomQueryMode.DATE)
                },
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.classroomMode == ClassroomQueryMode.WEEK) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ClassroomMiuixCompactTrigger(
                        text = stringResource(R.string.week_only, state.classroomWeek),
                        onClick = onPickWeek,
                        modifier = Modifier.weight(1f),
                    )
                    ClassroomMiuixCompactTrigger(
                        text = classroomWeekdayLabel(state.classroomWeekday),
                        onClick = onPickWeekday,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                // 日期模式：系统 DatePickerDialog + 「今天」快捷按钮
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .squircleBackground(
                                    color = MiuixTheme.colorScheme.secondaryContainer,
                                    cornerRadius = 12.dp,
                                )
                                .clickable {
                                    val (y, m, d) = parseIsoDateParts(
                                        state.classroomDate.ifBlank { state.todayDate },
                                    )
                                    AndroidDatePickerDialog(
                                        context,
                                        { _, year, monthZero, day ->
                                            onDateChange(formatIsoDate(year, monthZero + 1, day))
                                        },
                                        y,
                                        m - 1,
                                        d,
                                    ).show()
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                MiuixText(
                                    text = stringResource(R.string.classroom_date_label),
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                )
                                Spacer(Modifier.height(2.dp))
                                MiuixText(
                                    text = state.classroomDate.ifBlank { state.todayDate },
                                    style = MiuixTheme.textStyles.headline2,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                )
                            }
                            MiuixIcon(
                                imageVector = TabIcons.Timetable,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        if (state.todayDate.isNotBlank()) {
                            MiuixTextButton(
                                text = "今天",
                                onClick = onResetToday,
                                enabled = state.classroomDate != state.todayDate,
                                colors = MiuixButtonDefaults.textButtonColors(),
                            )
                        }
                    }
                    if (state.classroomDate.isNotBlank() && !dateValid) {
                        MiuixText(
                            text = stringResource(R.string.classroom_date_invalid),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
            }

            // 3. 6 大节多选胶囊（展示大节短名 + startTime ~ endTime）
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MiuixText(
                    text = stringResource(R.string.classroom_slots_label),
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                slots.chunked(3).forEach { rowSlots ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowSlots.forEach { slot ->
                            val selected = slot.id in state.classroomSlots
                            ClassroomMiuixSlotPill(
                                title = classroomSlotShortLabel(slot.id, slot.name),
                                timeRange = slotTimeMap[slot.id].orEmpty(),
                                selected = selected,
                                onClick = { onToggleSlot(slot.id) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(3 - rowSlots.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            // 4. 关键字 TextField(state = ...)
            MiuixTextField(
                state = keywordState,
                label = stringResource(R.string.classroom_keyword_label),
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = KeyboardActionHandler {
                    keyboard?.hide()
                    onQuery()
                },
                leadingIcon = {
                    MiuixIcon(
                        imageVector = TabIcons.Search,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .size(18.dp),
                    )
                },
                trailingIcon = if (keywordState.text.isNotEmpty()) {
                    {
                        MiuixIconButton(
                            onClick = { keywordState.setTextAndPlaceCursorAtEnd("") },
                            modifier = Modifier.padding(end = 4.dp),
                        ) {
                            MiuixIcon(
                                imageVector = TabIcons.Clear,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
            )

            // 5. 主查询按钮（ButtonDefaults.buttonColorsPrimary()）
            StyleButton(
                text = if (state.classroomLoading) {
                    stringResource(R.string.classroom_querying)
                } else {
                    stringResource(R.string.classroom_query_action)
                },
                onClick = {
                    keyboard?.hide()
                    onQuery()
                },
                variant = StyleButtonVariant.PRIMARY,
                enabled = dateValid,
                loading = state.classroomLoading,
                icon = TabIcons.Search,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ClassroomMiuixSelectorTile(
    label: String,
    value: String,
    icon: ImageVector,
    loading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .squircleBackground(
                color = MiuixTheme.colorScheme.secondaryContainer,
                cornerRadius = 12.dp,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiuixIcon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.disabledOnSurface,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            MiuixText(
                text = label,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            MiuixText(
                text = value,
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MiuixTheme.colorScheme.onBackground else MiuixTheme.colorScheme.disabledOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(4.dp))
        if (loading) {
            StyleLoadingIndicator(
                inlineButton = true,
                color = MiuixTheme.colorScheme.primary,
                size = 16.dp,
            )
        } else {
            MiuixIcon(
                imageVector = TabIcons.ChevronDown,
                contentDescription = null,
                tint = if (enabled) MiuixTheme.colorScheme.onSurfaceVariantActions else MiuixTheme.colorScheme.disabledOnSurface,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun ClassroomMiuixCompactTrigger(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .squircleBackground(
                color = MiuixTheme.colorScheme.secondaryContainer,
                cornerRadius = 12.dp,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        MiuixText(
            text = text,
            style = MiuixTheme.textStyles.body2,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        MiuixIcon(
            imageVector = TabIcons.ChevronDown,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun ClassroomMiuixSlotPill(
    title: String,
    timeRange: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) {
        MiuixTheme.colorScheme.tertiaryContainer
    } else {
        MiuixTheme.colorScheme.secondaryContainer
    }
    val fg = if (selected) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onBackground
    }
    val subFg = if (selected) {
        MiuixTheme.colorScheme.onTertiaryContainer
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }

    Column(
        modifier = modifier
            .squircleBackground(color = bg, cornerRadius = 12.dp)
            .toggleable(
                value = selected,
                role = Role.Checkbox,
                onValueChange = { onClick() },
            )
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MiuixText(
            text = title,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
        if (timeRange.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            MiuixText(
                text = timeRange,
                style = MiuixTheme.textStyles.footnote2,
                color = subFg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
    }
}

@Composable
private fun ClassroomMiuixErrorCard(message: String) {
    val semantic = LocalAppSemanticColors.current
    MiuixCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        colors = MiuixCardDefaults.defaultColors(
            color = semantic.errorContainer,
            contentColor = semantic.onErrorContainer,
        ),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiuixIcon(
                imageVector = TabIcons.AlertCircle,
                contentDescription = null,
                tint = semantic.onErrorContainer,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            MiuixText(
                text = message,
                style = MiuixTheme.textStyles.body2,
                color = semantic.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ClassroomMiuixResultHeader(report: ClassroomReport) {
    val scopeEcho = formatClassroomScopeEcho(
        campusName = report.campusName,
        buildingName = report.buildingName,
        allCampuses = stringResource(R.string.classroom_all_campuses),
        allBuildings = stringResource(R.string.classroom_all_buildings),
    )
    val timeSummary = remember(report) { classroomTimeSummary(report) }

    Column(modifier = Modifier.fillMaxWidth()) {
        SmallTitle(text = "查询结果")
        MiuixCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MiuixText(
                        text = scopeEcho,
                        style = MiuixTheme.textStyles.headline2,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (report.checkedAt.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        MiuixText(
                            text = stringResource(R.string.classroom_checked_at, shortStamp(report.checkedAt)),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                        )
                    }
                }
                if (timeSummary.isNotBlank()) {
                    MiuixText(
                        text = timeSummary,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .squircleBackground(
                                color = MiuixTheme.colorScheme.tertiaryContainer,
                                cornerRadius = 8.dp,
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        MiuixText(
                            text = stringResource(R.string.classroom_stats_summary, report.freeCount, report.totalCount),
                            style = MiuixTheme.textStyles.footnote1,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                    if (report.items.size != report.freeCount) {
                        Box(
                            modifier = Modifier
                                .squircleBackground(
                                    color = MiuixTheme.colorScheme.secondaryContainer,
                                    cornerRadius = 8.dp,
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            MiuixText(
                                text = stringResource(R.string.classroom_stats_filtered, report.items.size),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClassroomMiuixItemCard(item: ClassroomItem) {
    MiuixCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                MiuixText(
                    text = item.name,
                    style = MiuixTheme.textStyles.headline2,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.seats.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    MiuixText(
                        text = stringResource(R.string.classroom_seats_label, item.seats),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                    )
                }
            }
            if (item.roomType.isNotBlank()) {
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .squircleBackground(
                            color = MiuixTheme.colorScheme.secondaryContainer,
                            cornerRadius = 8.dp,
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    MiuixText(
                        text = item.roomType,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ClassroomMiuixHintCard(text: String) {
    MiuixCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MiuixIcon(
                imageVector = TabIcons.Building,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                modifier = Modifier.size(32.dp),
            )
            MiuixText(
                text = text,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ClassroomMiuixOptionSheet(
    show: Boolean,
    model: ClassroomSheetModel?,
    onDismissRequest: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    OverlayBottomSheet(
        show = show,
        title = model?.title,
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
    ) {
        if (model != null) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!model.subtitle.isNullOrBlank()) {
                    MiuixText(
                        text = model.subtitle,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = screenHeight * 0.56f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        items = model.options,
                        key = { index, option -> "${option.id}|${option.name}|$index" },
                    ) { _, option ->
                        val selected = option.id == model.selectedId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .squircleBackground(
                                    color = if (selected) {
                                        MiuixTheme.colorScheme.tertiaryContainer
                                    } else {
                                        MiuixTheme.colorScheme.secondaryContainer
                                    },
                                    cornerRadius = 14.dp,
                                )
                                .clickable { model.onSelect(option.id) }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MiuixText(
                                text = option.name,
                                style = MiuixTheme.textStyles.headline2,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) {
                                    MiuixTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MiuixTheme.colorScheme.onBackground
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Spacer(Modifier.width(10.dp))
                                MiuixIcon(
                                    imageVector = TabIcons.Check,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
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
// MD3 Expressive 侧实现
// ---------------------------------------------------------------------------

private val CLASSROOM_QUICK_PERIODS: List<Pair<String, List<String>>> = listOf(
    "上午" to listOf("0102", "0304"),
    "下午" to listOf("0506", "0708"),
    "晚上" to listOf("0910", "1112"),
)

private val CLASSROOM_BENTO_OUTER_CORNER = 28.dp
private val CLASSROOM_BENTO_INNER_CORNER = 8.dp
private val CLASSROOM_BENTO_GAP = 4.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClassroomM3EScreen(
    state: AppState,
    viewModel: AppViewModel,
    missingCredentials: Boolean,
    metaSubtitle: String?,
    selectedCampusName: String,
    selectedBuildingName: String,
    slots: List<ClassroomOption>,
    slotTimeMap: Map<String, String>,
    keywordState: TextFieldState,
    activePicker: ClassroomPickerSheet?,
    sheetModel: ClassroomSheetModel?,
    showDatePicker: Boolean,
    onBack: () -> Unit,
    onOpenEducationSettings: () -> Unit,
    onOpenPicker: (ClassroomPickerSheet) -> Unit,
    onDismissPicker: () -> Unit,
    onOpenDatePicker: () -> Unit,
    onDismissDatePicker: () -> Unit,
) {
    val listState = rememberLazyListState()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val title = stringResource(R.string.academic_classroom_title)
    val report = state.classroomReport

    M3Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            MediumFlexibleTopAppBar(
                title = {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                subtitle = metaSubtitle?.let { sub ->
                    {
                        Text(
                            text = sub,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = TabIcons.ArrowLeft,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
                actions = {
                    ClassroomM3ERefreshButton(
                        loading = state.classroomMetaLoading || state.classroomLoading,
                        result = viewModel.classroomFeedback.result,
                        onClick = viewModel::refreshClassroomMeta,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        val listContentPadding = rememberDynamicContentPadding(
            innerPadding = innerPadding,
            extraStart = 16.dp,
            extraTop = 8.dp,
            extraEnd = 16.dp,
            extraBottom = 24.dp,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = KitMaxContentWidth)
                    .styleVerticalScrollBar(scrollState = listState, trackPadding = listContentPadding)
                    .consumeWindowInsets(innerPadding),
                contentPadding = listContentPadding,
            ) {
                if (missingCredentials) {
                    item(key = "missing_credentials", contentType = "missing_credentials") {
                        ClassroomM3EMissingCard(onOpenEducationSettings = onOpenEducationSettings)
                    }
                } else {
                    item(key = "filters", contentType = "filters") {
                        ClassroomM3EFilterDeck(
                            state = state,
                            selectedCampusName = selectedCampusName,
                            selectedBuildingName = selectedBuildingName,
                            slots = slots,
                            slotTimeMap = slotTimeMap,
                            keywordState = keywordState,
                            onPickCampus = { onOpenPicker(ClassroomPickerSheet.CAMPUS) },
                            onPickBuilding = { onOpenPicker(ClassroomPickerSheet.BUILDING) },
                            onSelectMode = viewModel::setClassroomMode,
                            onPickWeek = { onOpenPicker(ClassroomPickerSheet.WEEK) },
                            onPickWeekday = { onOpenPicker(ClassroomPickerSheet.WEEKDAY) },
                            onOpenDatePicker = onOpenDatePicker,
                            onResetToday = { viewModel.setClassroomDate(state.todayDate) },
                            onToggleSlot = viewModel::toggleClassroomSlot,
                            onQuery = { viewModel.queryClassrooms(manual = true) },
                        )
                    }

                    if (!state.classroomError.isNullOrBlank()) {
                        item(key = "error", contentType = "error") {
                            ClassroomM3EErrorCard(
                                message = state.classroomError,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }

                    when {
                        state.classroomLoading && report == null -> {
                            item(key = "loading", contentType = "loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 36.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    StyleLoadingIndicator(inlineButton = false)
                                }
                            }
                        }

                        report != null -> {
                            item(key = "result_header", contentType = "result_header") {
                                ClassroomM3EResultHeroCard(
                                    report = report,
                                    modifier = Modifier.padding(top = 16.dp, bottom = 10.dp),
                                )
                            }

                            if (report.items.isEmpty()) {
                                item(key = "empty_result", contentType = "empty_result") {
                                    ClassroomM3EHintCard(
                                        text = stringResource(R.string.classroom_empty_result),
                                    )
                                }
                            } else {
                                itemsIndexed(
                                    items = report.items,
                                    key = { index, item -> "${item.id}|${item.name}|$index" },
                                    contentType = { _, _ -> "classroom_item" },
                                ) { index, item ->
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        if (index > 0) Spacer(Modifier.height(KitM3EGroupMetrics.SegmentedGap))
                                        ClassroomM3EItemRow(
                                            item = item,
                                            position = groupPositionFor(index, report.items.size),
                                        )
                                    }
                                }
                            }
                        }

                        state.classroomError.isNullOrBlank() -> {
                            item(key = "idle", contentType = "idle") {
                                ClassroomM3EHintCard(
                                    text = stringResource(R.string.classroom_idle_hint),
                                    modifier = Modifier.padding(top = 14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (activePicker != null && sheetModel != null) {
        ClassroomM3EOptionSheet(
            model = sheetModel,
            onDismissRequest = onDismissPicker,
        )
    }

    if (showDatePicker) {
        val initialMillis = remember(state.classroomDate, state.todayDate) {
            isoDateToUtcMillis(state.classroomDate.ifBlank { state.todayDate })
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = onDismissDatePicker,
            confirmButton = {
                M3TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            viewModel.setClassroomDate(utcMillisToIsoDate(millis))
                        }
                        onDismissDatePicker()
                    },
                ) {
                    Text(stringResource(R.string.library_action_confirm))
                }
            },
            dismissButton = {
                M3TextButton(onClick = onDismissDatePicker) {
                    Text("取消")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun ClassroomM3ERefreshButton(
    loading: Boolean,
    result: ActionFeedback?,
    onClick: () -> Unit,
) {
    val semantic = LocalAppSemanticColors.current
    IconButton(onClick = onClick, enabled = !loading) {
        when {
            loading -> StyleLoadingIndicator(
                inlineButton = false,
                color = MaterialTheme.colorScheme.primary,
                size = 20.dp,
            )

            result != null -> {
                val (icon, tint, desc) = when (result) {
                    ActionFeedback.SUCCESS -> Triple(
                        TabIcons.Check,
                        semantic.success,
                        stringResource(R.string.action_succeeded),
                    )

                    ActionFeedback.FAILURE -> Triple(
                        TabIcons.Clear,
                        MaterialTheme.colorScheme.error,
                        stringResource(R.string.action_failed),
                    )

                    ActionFeedback.UNAVAILABLE -> Triple(
                        TabIcons.ExclamationMark,
                        semantic.warning,
                        stringResource(R.string.action_unavailable),
                    )
                }
                Icon(
                    imageVector = icon,
                    contentDescription = desc,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
            }

            else -> Icon(
                imageVector = TabIcons.Refresh,
                contentDescription = stringResource(R.string.classroom_refresh_meta),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun ClassroomM3EMissingCard(onOpenEducationSettings: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TabIcons.Building,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.academic_classroom_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.classroom_missing_credentials),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))
            StyleButton(
                text = stringResource(R.string.grades_go_settings),
                onClick = onOpenEducationSettings,
                variant = StyleButtonVariant.TONAL,
            )
        }
    }
}

/**
 * MD3E 紧凑 Bento 条件台（外角 `28.dp` / 内角 `8.dp` / 块间 `4.dp` 窄缝）：
 * - 地点双列 1:1 并排（校区 / 教学楼）；
 * - 时间与大节拼块（单行融合时间栏 + 快捷时段胶囊 + 2×3 Shape-Morph 大节砖块）；
 * - 下方紧接 `10.dp` 间距的「填充胶囊搜索框 + 唯一 Filled 主按钮」同行。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClassroomM3EFilterDeck(
    state: AppState,
    selectedCampusName: String,
    selectedBuildingName: String,
    slots: List<ClassroomOption>,
    slotTimeMap: Map<String, String>,
    keywordState: TextFieldState,
    onPickCampus: () -> Unit,
    onPickBuilding: () -> Unit,
    onSelectMode: (ClassroomQueryMode) -> Unit,
    onPickWeek: () -> Unit,
    onPickWeekday: () -> Unit,
    onOpenDatePicker: () -> Unit,
    onResetToday: () -> Unit,
    onToggleSlot: (String) -> Unit,
    onQuery: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val animated = animationsEnabled()
    val buildingEnabled = state.classroomCampusId.isNotBlank() && !state.classroomBuildingsLoading
    val dateValid = state.classroomMode == ClassroomQueryMode.WEEK || isValidIsoDate(state.classroomDate)
    val modes = listOf(
        ClassroomQueryMode.WEEK to "按周",
        ClassroomQueryMode.DATE to "按日",
    )
    val campusShape = RoundedCornerShape(
        topStart = CLASSROOM_BENTO_OUTER_CORNER,
        topEnd = CLASSROOM_BENTO_INNER_CORNER,
        bottomEnd = CLASSROOM_BENTO_INNER_CORNER,
        bottomStart = CLASSROOM_BENTO_INNER_CORNER,
    )
    val buildingShape = RoundedCornerShape(
        topStart = CLASSROOM_BENTO_INNER_CORNER,
        topEnd = CLASSROOM_BENTO_OUTER_CORNER,
        bottomEnd = CLASSROOM_BENTO_INNER_CORNER,
        bottomStart = CLASSROOM_BENTO_INNER_CORNER,
    )
    val timeBlockShape = RoundedCornerShape(
        topStart = CLASSROOM_BENTO_INNER_CORNER,
        topEnd = CLASSROOM_BENTO_INNER_CORNER,
        bottomEnd = CLASSROOM_BENTO_OUTER_CORNER,
        bottomStart = CLASSROOM_BENTO_OUTER_CORNER,
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 1. 紧凑 Bento 条件台（块间 4.dp 窄缝）
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(CLASSROOM_BENTO_GAP),
        ) {
            // 1a. 地点 Bento 行（双列 1:1 并排）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CLASSROOM_BENTO_GAP),
            ) {
                ClassroomM3EBentoLocationTile(
                    label = stringResource(R.string.classroom_filter_campus),
                    value = selectedCampusName,
                    icon = TabIcons.MapPin,
                    shape = campusShape,
                    loading = state.classroomMetaLoading,
                    enabled = !state.classroomMetaLoading,
                    onClick = onPickCampus,
                    modifier = Modifier.weight(1f),
                )
                ClassroomM3EBentoLocationTile(
                    label = stringResource(R.string.classroom_filter_building),
                    value = selectedBuildingName,
                    icon = TabIcons.Building,
                    shape = buildingShape,
                    loading = state.classroomBuildingsLoading,
                    enabled = buildingEnabled,
                    onClick = onPickBuilding,
                    modifier = Modifier.weight(1f),
                )
            }

            // 1b. 时间与大节 Bento 块
            Surface(
                shape = timeBlockShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // 单行融合时间栏：左侧时段胶囊 + 右侧 2 选 1 Connected ButtonGroup
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (state.classroomMode == ClassroomQueryMode.WEEK) {
                                    ClassroomM3ETimeCapsule(
                                        text = stringResource(R.string.week_only, state.classroomWeek),
                                        onClick = onPickWeek,
                                    )
                                    ClassroomM3ETimeCapsule(
                                        text = classroomWeekdayLabel(state.classroomWeekday),
                                        onClick = onPickWeekday,
                                    )
                                } else {
                                    ClassroomM3ETimeCapsule(
                                        text = state.classroomDate.ifBlank { state.todayDate },
                                        onClick = onOpenDatePicker,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (state.todayDate.isNotBlank() && state.classroomDate != state.todayDate) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                            onClick = onResetToday,
                                            modifier = Modifier.height(40.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(horizontal = 10.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = "今天",
                                                    style = MaterialTheme.typography.labelMediumEmphasized,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                modes.forEachIndexed { index, (mode, label) ->
                                    val checked = state.classroomMode == mode
                                    val shapes = if (index == 0) {
                                        ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    } else {
                                        ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    }
                                    ToggleButton(
                                        checked = checked,
                                        onCheckedChange = { isChecked -> if (isChecked) onSelectMode(mode) },
                                        buttonSize = ToggleButtonSize.Small,
                                        shapes = shapes,
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        modifier = Modifier.semantics { role = Role.RadioButton },
                                    ) {
                                        Text(
                                            text = label,
                                            style = if (checked) {
                                                MaterialTheme.typography.labelMediumEmphasized
                                            } else {
                                                MaterialTheme.typography.labelMedium
                                            },
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }

                        if (state.classroomMode == ClassroomQueryMode.DATE &&
                            state.classroomDate.isNotBlank() &&
                            !dateValid
                        ) {
                            Text(
                                text = stringResource(R.string.classroom_date_invalid),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }

                    // 快捷时段胶囊 + 2×3 M3E Shape-Morph 大节砖块矩阵
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.classroom_slots_label),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CLASSROOM_QUICK_PERIODS.forEach { (label, periodCodes) ->
                                    val allSelected = periodCodes.all { it in state.classroomSlots }
                                    ClassroomM3EQuickPeriodChip(
                                        label = label,
                                        selected = allSelected,
                                        animated = animated,
                                        onClick = {
                                            val toToggle = if (allSelected) {
                                                periodCodes
                                            } else {
                                                periodCodes.filterNot { it in state.classroomSlots }
                                            }
                                            toToggle.forEach(onToggleSlot)
                                        },
                                    )
                                }
                            }
                        }

                        slots.chunked(3).forEach { rowSlots ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowSlots.forEach { slot ->
                                    ClassroomM3ESlotBrick(
                                        title = classroomSlotShortLabel(slot.id, slot.name),
                                        timeRange = slotTimeMap[slot.id].orEmpty(),
                                        selected = slot.id in state.classroomSlots,
                                        animated = animated,
                                        onToggle = { onToggleSlot(slot.id) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(3 - rowSlots.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. 搜索 + 唯一 High-emphasis Filled 主查询按钮同行
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 16.dp, end = if (keywordState.text.isNotEmpty()) 4.dp else 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = TabIcons.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        BasicTextField(
                            state = keywordState,
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            lineLimits = TextFieldLineLimits.SingleLine,
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            onKeyboardAction = KeyboardActionHandler {
                                keyboard?.hide()
                                onQuery()
                            },
                            decorator = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (keywordState.text.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.classroom_keyword_label),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                        )
                    }
                    if (keywordState.text.isNotEmpty()) {
                        IconButton(onClick = { keywordState.setTextAndPlaceCursorAtEnd("") }) {
                            Icon(
                                imageVector = TabIcons.Clear,
                                contentDescription = "清除",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    keyboard?.hide()
                    onQuery()
                },
                shapes = ButtonDefaults.shapesFor(52.dp),
                enabled = dateValid && !state.classroomLoading,
                contentPadding = PaddingValues(horizontal = 20.dp),
                modifier = Modifier.height(52.dp),
            ) {
                if (state.classroomLoading) {
                    StyleLoadingIndicator(
                        inlineButton = true,
                        color = LocalContentColor.current,
                        size = 18.dp,
                    )
                } else {
                    Icon(
                        imageVector = TabIcons.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (state.classroomLoading) "查询中" else "查询",
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClassroomM3EBentoLocationTile(
    label: String,
    value: String,
    icon: ImageVector,
    shape: RoundedCornerShape,
    loading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentAlpha = if (enabled) 1f else 0.45f
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = contentAlpha)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = contentAlpha),
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                    maxLines = 1,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(4.dp))
            if (loading) {
                StyleLoadingIndicator(
                    inlineButton = true,
                    color = MaterialTheme.colorScheme.primary,
                    size = 16.dp,
                )
            } else {
                Icon(
                    imageVector = TabIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun ClassroomM3ETimeCapsule(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        onClick = onClick,
        modifier = modifier.height(40.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = TabIcons.ChevronDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClassroomM3EQuickPeriodChip(
    label: String,
    selected: Boolean,
    animated: Boolean,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = if (animated) {
            MaterialTheme.motionScheme.fastEffectsSpec()
        } else {
            snap()
        },
        label = "classroom_quick_period_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = if (animated) {
            MaterialTheme.motionScheme.fastEffectsSpec()
        } else {
            snap()
        },
        label = "classroom_quick_period_fg",
    )
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier
            .clip(CircleShape)
            .toggleable(
                value = selected,
                role = Role.Checkbox,
                onValueChange = { onClick() },
            ),
    ) {
        Text(
            text = label,
            style = if (selected) {
                MaterialTheme.typography.labelSmallEmphasized
            } else {
                MaterialTheme.typography.labelSmall
            },
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClassroomM3ESlotBrick(
    title: String,
    timeRange: String,
    selected: Boolean,
    animated: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) 20.dp else 12.dp,
        animationSpec = if (animated) {
            MaterialTheme.motionScheme.fastSpatialSpec()
        } else {
            snap()
        },
        label = "classroom_slot_corner",
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = if (animated) {
            MaterialTheme.motionScheme.fastEffectsSpec()
        } else {
            snap()
        },
        label = "classroom_slot_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = if (animated) {
            MaterialTheme.motionScheme.fastEffectsSpec()
        } else {
            snap()
        },
        label = "classroom_slot_fg",
    )
    val shape = RoundedCornerShape(cornerRadius)

    Surface(
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(shape)
            .toggleable(
                value = selected,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                AnimatedVisibility(
                    visible = selected,
                    enter = if (animated) {
                        fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                            expandHorizontally(MaterialTheme.motionScheme.fastSpatialSpec())
                    } else {
                        EnterTransition.None
                    },
                    exit = if (animated) {
                        fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                            shrinkHorizontally(MaterialTheme.motionScheme.fastSpatialSpec())
                    } else {
                        ExitTransition.None
                    },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = TabIcons.Check,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                    }
                }
                Text(
                    text = title,
                    style = if (selected) {
                        MaterialTheme.typography.labelMediumEmphasized
                    } else {
                        MaterialTheme.typography.titleSmall
                    },
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (timeRange.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = timeRange,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) {
                        contentColor.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

@Composable
private fun ClassroomM3EErrorCard(
    message: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = TabIcons.AlertCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClassroomM3EResultHeroCard(
    report: ClassroomReport,
    modifier: Modifier = Modifier,
) {
    val scopeEcho = formatClassroomScopeEcho(
        campusName = report.campusName,
        buildingName = report.buildingName,
        allCampuses = stringResource(R.string.classroom_all_campuses),
        allBuildings = stringResource(R.string.classroom_all_buildings),
    )
    val timeSummary = remember(report) { classroomTimeSummary(report) }
    val summaryLine = listOf(scopeEcho, timeSummary)
        .filter { it.isNotBlank() }
        .joinToString(" · ")
    val checkedTime = remember(report.checkedAt) { shortTimeOnly(report.checkedAt) }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = report.freeCount.toString(),
                        style = MaterialTheme.typography.headlineMediumEmphasized,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "/ 共 ${report.totalCount} 间空闲",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (report.items.size != report.freeCount) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "命中 ${report.items.size}",
                                style = MaterialTheme.typography.labelSmallEmphasized,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                    if (checkedTime.isNotBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.10f),
                        ) {
                            Text(
                                text = "查询于 $checkedTime",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
            if (summaryLine.isNotBlank()) {
                Text(
                    text = summaryLine,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ClassroomM3EItemRow(
    item: ClassroomItem,
    position: GroupPosition,
) {
    StyleGroupItem(position = position) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.seats.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = TabIcons.User,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = stringResource(R.string.classroom_seats_label, item.seats),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (item.roomType.isNotBlank()) {
                Spacer(Modifier.width(12.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = item.roomType,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ClassroomM3EHintCard(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = TabIcons.Building,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClassroomM3EOptionSheet(
    model: ClassroomSheetModel,
    onDismissRequest: () -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomEnd = 0.dp, bottomStart = 0.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = model.title,
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!model.subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = model.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(14.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.56f),
                verticalArrangement = Arrangement.spacedBy(KitM3EGroupMetrics.SegmentedGap),
            ) {
                itemsIndexed(
                    items = model.options,
                    key = { index, option -> "${option.id}|${option.name}|$index" },
                ) { index, option ->
                    val selected = option.id == model.selectedId
                    Surface(
                        shape = m3eGroupShape(
                            position = groupPositionFor(index, model.options.size),
                            outerCorner = KitM3EGroupMetrics.DenseOuterCorner,
                        ),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        onClick = { model.onSelect(option.id) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = option.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Spacer(Modifier.width(10.dp))
                                Icon(
                                    imageVector = TabIcons.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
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
// 共享纯格式化与日期换算辅助（API 24 兼容，不使用 java.time）
// ---------------------------------------------------------------------------

@Composable
private fun buildClassroomSheetModel(
    type: ClassroomPickerSheet?,
    state: AppState,
    campuses: List<ClassroomOption>,
    buildings: List<ClassroomOption>,
    selectedCampusName: String,
    maxWeek: Int,
    onSelectCampus: (String) -> Unit,
    onSelectBuilding: (String) -> Unit,
    onSelectWeek: (Int) -> Unit,
    onSelectWeekday: (Int) -> Unit,
): ClassroomSheetModel? = when (type) {
    ClassroomPickerSheet.CAMPUS -> ClassroomSheetModel(
        title = stringResource(R.string.classroom_pick_campus),
        subtitle = null,
        options = listOf(ClassroomOption("", stringResource(R.string.classroom_all_campuses))) + campuses,
        selectedId = state.classroomCampusId,
        onSelect = onSelectCampus,
    )

    ClassroomPickerSheet.BUILDING -> ClassroomSheetModel(
        title = stringResource(R.string.classroom_pick_building),
        subtitle = selectedCampusName,
        options = listOf(ClassroomOption("", stringResource(R.string.classroom_all_buildings))) + buildings,
        selectedId = state.classroomBuildingId,
        onSelect = onSelectBuilding,
    )

    ClassroomPickerSheet.WEEK -> ClassroomSheetModel(
        title = stringResource(R.string.classroom_pick_week),
        subtitle = null,
        options = (1..maxWeek).map { week ->
            ClassroomOption(week.toString(), stringResource(R.string.week_only, week))
        },
        selectedId = state.classroomWeek.toString(),
        onSelect = { id -> id.toIntOrNull()?.let(onSelectWeek) },
    )

    ClassroomPickerSheet.WEEKDAY -> ClassroomSheetModel(
        title = stringResource(R.string.classroom_pick_weekday),
        subtitle = null,
        options = (1..7).map { day ->
            ClassroomOption(day.toString(), classroomWeekdayLabel(day))
        },
        selectedId = state.classroomWeekday.toString(),
        onSelect = { id -> id.toIntOrNull()?.let(onSelectWeekday) },
    )

    null -> null
}

private fun shortTimeOnly(rfc3339: String): String =
    if (rfc3339.length >= 16) rfc3339.substring(11, 16) else rfc3339

private fun formatClassroomMetaSubtitle(meta: ClassroomMeta?): String? {
    if (meta == null) return null
    val parts = buildList {
        if (meta.term.isNotBlank()) add(meta.term)
        if (meta.updatedAt.isNotBlank()) add("字典更新于 ${shortStamp(meta.updatedAt)}")
    }
    return parts.joinToString(" · ").takeIf { it.isNotBlank() }
}

private fun formatClassroomScopeEcho(
    campusName: String,
    buildingName: String,
    allCampuses: String,
    allBuildings: String,
): String {
    val campus = campusName.ifBlank { allCampuses }
    val building = buildingName.ifBlank { allBuildings }
    return "$campus · $building"
}

private fun parseIsoDateParts(raw: String): Triple<Int, Int, Int> {
    val match = Regex("""^(\d{4})-(\d{2})-(\d{2})$""").matchEntire(raw.trim())
    if (match != null) {
        val y = match.groupValues[1].toIntOrNull()
        val m = match.groupValues[2].toIntOrNull()
        val d = match.groupValues[3].toIntOrNull()
        if (y != null && m != null && m in 1..12 && d != null && d in 1..31) {
            return Triple(y, m, d)
        }
    }
    val cal = Calendar.getInstance()
    return Triple(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
}

private fun formatIsoDate(year: Int, month: Int, day: Int): String =
    String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

private fun isoDateToUtcMillis(raw: String): Long {
    val (y, m, d) = parseIsoDateParts(raw)
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(y, m - 1, d, 0, 0, 0)
    }
    return cal.timeInMillis
}

private fun utcMillisToIsoDate(utcMillis: Long): String {
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = utcMillis
    }
    return formatIsoDate(
        year = cal.get(Calendar.YEAR),
        month = cal.get(Calendar.MONTH) + 1,
        day = cal.get(Calendar.DAY_OF_MONTH),
    )
}
