package com.github.echoping07.kemaolife.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.ClassroomItem
import com.github.echoping07.kemaolife.data.ClassroomOption
import com.github.echoping07.kemaolife.data.ClassroomReport
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlin.math.max
import kotlin.math.roundToInt

private val ClassroomContentMaxWidth = 600.dp
private val ClassroomExpandedTitleSize = 34.sp
private val ClassroomExpandedTitleLineHeight = 42.sp
private val ClassroomCollapsedTitleHeight = 52.dp
private val ClassroomExpandedTitleGap = 12.dp
private val ClassroomExpandedTitleHeight = 52.dp

private enum class ClassroomPickerSheet {
    CAMPUS,
    BUILDING,
    WEEK,
    WEEKDAY,
}

private fun classroomCollapseScrollPx(listState: LazyListState, collapseDistancePx: Int): Int =
    if (listState.firstVisibleItemIndex == 0) {
        listState.firstVisibleItemScrollOffset
    } else {
        collapseDistancePx
    }

/**
 * 「教务 → 空教室」二级页：
 * - 实时按需查询空闲教室（不落盘离线占座结果），持久化记忆上次选择的校区与教学楼 ID；
 * - 可折叠大标题顶栏 + 顶部 Expressive 筛选卡（校区/教学楼弹层、按周/按日期切换、6 大节多选、关键字搜索与主查询按钮）；
 * - 接入 Navigation 3 返回栈与系统预测性返回，进入自动收起底栏。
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

    var activeSheet by remember { mutableStateOf<ClassroomPickerSheet?>(null) }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val collapseDistancePx = with(density) { (ClassroomExpandedTitleGap + ClassroomExpandedTitleHeight).toPx().roundToInt() }
    val expandedTitleHeightPx = with(density) { ClassroomExpandedTitleHeight.toPx() }
    val motionEnabled = animationsEnabled()
    val title = stringResource(R.string.academic_classroom_title)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.union(WindowInsets.ime).asPaddingValues().calculateBottomPadding()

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = PageHorizontalPadding,
                end = PageHorizontalPadding,
                top = statusBarTop + ClassroomCollapsedTitleHeight,
                bottom = bottomInset + PageBottomPadding,
            ),
        ) {
            item(key = "header", contentType = "header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(ClassroomExpandedTitleGap))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = ClassroomExpandedTitleSize,
                            lineHeight = ClassroomExpandedTitleLineHeight,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(ClassroomExpandedTitleHeight)
                            .graphicsLayer {
                                val scrollPx = classroomCollapseScrollPx(listState, collapseDistancePx)
                                val progress = collapsingTitleProgress(scrollPx, collapseDistancePx)
                                translationY = if (motionEnabled) -expandedTitleHeightPx * progress else 0f
                                alpha = 1f - progress
                            },
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }

            if (missingCredentials) {
                item(key = "missing_credentials", contentType = "missing_credentials") {
                    ClassroomCenteredBlock { blockModifier ->
                        ClassroomMissingAccountCard(
                            onOpenEducationSettings = onOpenEducationSettings,
                            modifier = blockModifier,
                        )
                    }
                }
            } else {
                item(key = "filters", contentType = "filters") {
                    ClassroomCenteredBlock { blockModifier ->
                        ClassroomFilterCard(
                            state = state,
                            selectedCampusName = selectedCampusName,
                            selectedBuildingName = selectedBuildingName,
                            slots = slots,
                            onPickCampus = { activeSheet = ClassroomPickerSheet.CAMPUS },
                            onPickBuilding = { activeSheet = ClassroomPickerSheet.BUILDING },
                            onSelectMode = viewModel::setClassroomMode,
                            onPickWeek = { activeSheet = ClassroomPickerSheet.WEEK },
                            onPickWeekday = { activeSheet = ClassroomPickerSheet.WEEKDAY },
                            onDateChange = viewModel::setClassroomDate,
                            onResetToday = { viewModel.setClassroomDate(state.todayDate) },
                            onToggleSlot = viewModel::toggleClassroomSlot,
                            onKeywordChange = viewModel::setClassroomKeyword,
                            onQuery = { viewModel.queryClassrooms(manual = true) },
                            modifier = blockModifier,
                        )
                    }
                }

                if (!state.classroomError.isNullOrBlank()) {
                    item(key = "error", contentType = "error") {
                        ClassroomCenteredBlock(modifier = Modifier.padding(top = 12.dp)) { blockModifier ->
                            ClassroomErrorCard(
                                message = state.classroomError,
                                modifier = blockModifier,
                            )
                        }
                    }
                }

                when {
                    state.classroomLoading && report == null -> {
                        item(key = "loading", contentType = "loading") {
                            ClassroomCenteredBlock(modifier = Modifier.padding(top = 12.dp)) { blockModifier ->
                                LoadingBlock(modifier = blockModifier)
                            }
                        }
                    }

                    report != null -> {
                        item(key = "stats", contentType = "stats") {
                            ClassroomCenteredBlock(modifier = Modifier.padding(top = 16.dp, bottom = 10.dp)) { blockModifier ->
                                ClassroomResultHeader(
                                    report = report,
                                    modifier = blockModifier,
                                )
                            }
                        }

                        if (report.items.isEmpty()) {
                            item(key = "empty_result", contentType = "empty_result") {
                                ClassroomCenteredBlock { blockModifier ->
                                    EmptyHint(
                                        text = stringResource(R.string.classroom_empty_result),
                                        icon = TabIcons.Building,
                                        shape = RoundedCornerShape(PageCorners.Card),
                                        modifier = blockModifier,
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = report.items,
                                key = { index, item -> "${item.id}|${item.name}|$index" },
                                contentType = { _, _ -> "classroom_item" },
                            ) { index, item ->
                                ClassroomCenteredBlock { blockModifier ->
                                    Column(modifier = blockModifier) {
                                        if (index > 0) GroupGap()
                                        ClassroomItemRow(
                                            item = item,
                                            position = groupPositionFor(index, report.items.size),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    state.classroomError.isNullOrBlank() -> {
                        item(key = "idle", contentType = "idle") {
                            ClassroomCenteredBlock(modifier = Modifier.padding(top = 14.dp)) { blockModifier ->
                                EmptyHint(
                                    text = stringResource(R.string.classroom_idle_hint),
                                    icon = TabIcons.Building,
                                    shape = RoundedCornerShape(PageCorners.Card),
                                    modifier = blockModifier,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 固定折叠顶栏：返回按钮 + 淡入小标题 + 右上角刷新字典操作。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .statusBarsPadding()
                .height(ClassroomCollapsedTitleHeight)
                .padding(horizontal = PageHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TabIcons.ArrowLeft,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        val scrollPx = classroomCollapseScrollPx(listState, collapseDistancePx)
                        val progress = collapsingTitleProgress(scrollPx, collapseDistancePx)
                        alpha = if (motionEnabled) progress else if (scrollPx > 0) 1f else 0f
                    },
            )
            RefreshAction(
                loading = state.classroomMetaLoading || state.classroomLoading,
                result = viewModel.classroomFeedback.result,
                contentDescription = stringResource(R.string.classroom_refresh_meta),
                onClick = viewModel::refreshClassroomMeta,
                modifier = Modifier.size(40.dp),
            )
        }
    }

    when (activeSheet) {
        ClassroomPickerSheet.CAMPUS -> {
            val options = listOf(
                ClassroomOption("", stringResource(R.string.classroom_all_campuses)),
            ) + campuses
            ClassroomOptionSheet(
                title = stringResource(R.string.classroom_pick_campus),
                options = options,
                selectedId = state.classroomCampusId,
                onSelect = { id ->
                    activeSheet = null
                    viewModel.selectClassroomCampus(id)
                },
                onDismiss = { activeSheet = null },
            )
        }

        ClassroomPickerSheet.BUILDING -> {
            val options = listOf(
                ClassroomOption("", stringResource(R.string.classroom_all_buildings)),
            ) + buildings
            ClassroomOptionSheet(
                title = stringResource(R.string.classroom_pick_building),
                subtitle = selectedCampusName,
                options = options,
                selectedId = state.classroomBuildingId,
                onSelect = { id ->
                    activeSheet = null
                    viewModel.selectClassroomBuilding(id)
                },
                onDismiss = { activeSheet = null },
            )
        }

        ClassroomPickerSheet.WEEK -> {
            val options = (1..maxWeek).map { week ->
                ClassroomOption(week.toString(), stringResource(R.string.week_only, week))
            }
            ClassroomOptionSheet(
                title = stringResource(R.string.classroom_pick_week),
                options = options,
                selectedId = state.classroomWeek.toString(),
                onSelect = { id ->
                    activeSheet = null
                    id.toIntOrNull()?.let(viewModel::setClassroomWeek)
                },
                onDismiss = { activeSheet = null },
            )
        }

        ClassroomPickerSheet.WEEKDAY -> {
            val options = (1..7).map { day ->
                ClassroomOption(day.toString(), classroomWeekdayLabel(day))
            }
            ClassroomOptionSheet(
                title = stringResource(R.string.classroom_pick_weekday),
                options = options,
                selectedId = state.classroomWeekday.toString(),
                onSelect = { id ->
                    activeSheet = null
                    id.toIntOrNull()?.let(viewModel::setClassroomWeekday)
                },
                onDismiss = { activeSheet = null },
            )
        }

        null -> Unit
    }
}

@Composable
private fun ClassroomCenteredBlock(
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        content(Modifier.widthIn(max = ClassroomContentMaxWidth).fillMaxWidth())
    }
}

@Composable
private fun ClassroomMissingAccountCard(
    onOpenEducationSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(PageCorners.Card),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(PageCorners.Nested))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TabIcons.Building,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.height(18.dp))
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
            FilledTonalButton(
                onClick = onOpenEducationSettings,
                shape = CircleShape,
                modifier = Modifier.height(48.dp),
            ) {
                Text(stringResource(R.string.grades_go_settings))
            }
        }
    }
}

@Composable
private fun ClassroomFilterCard(
    state: AppState,
    selectedCampusName: String,
    selectedBuildingName: String,
    slots: List<ClassroomOption>,
    onPickCampus: () -> Unit,
    onPickBuilding: () -> Unit,
    onSelectMode: (ClassroomQueryMode) -> Unit,
    onPickWeek: () -> Unit,
    onPickWeekday: () -> Unit,
    onDateChange: (String) -> Unit,
    onResetToday: () -> Unit,
    onToggleSlot: (String) -> Unit,
    onKeywordChange: (String) -> Unit,
    onQuery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val modeOptions = listOf(
        SegmentedOption(ClassroomQueryMode.WEEK, stringResource(R.string.classroom_mode_week)),
        SegmentedOption(ClassroomQueryMode.DATE, stringResource(R.string.classroom_mode_date)),
    )
    val buildingEnabled = state.classroomCampusId.isNotBlank() && !state.classroomBuildingsLoading
    val dateValid = state.classroomMode == ClassroomQueryMode.WEEK || isValidIsoDate(state.classroomDate)

    Surface(
        shape = RoundedCornerShape(PageCorners.Card),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. 校区 & 教学楼选择器
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ClassroomSelectorTile(
                    label = stringResource(R.string.classroom_filter_campus),
                    value = selectedCampusName,
                    icon = TabIcons.MapPin,
                    loading = state.classroomMetaLoading,
                    enabled = !state.classroomMetaLoading,
                    onClick = onPickCampus,
                    modifier = Modifier.weight(1f),
                )
                ClassroomSelectorTile(
                    label = stringResource(R.string.classroom_filter_building),
                    value = selectedBuildingName,
                    icon = TabIcons.Building,
                    loading = state.classroomBuildingsLoading,
                    enabled = buildingEnabled,
                    onClick = onPickBuilding,
                    modifier = Modifier.weight(1f),
                )
            }

            // 2. 周次/星期 或 日期切换胶囊
            ConnectedSegmentedGroup(
                options = modeOptions,
                selected = state.classroomMode,
                onSelect = onSelectMode,
                height = 38.dp,
                selectedWeight = 1.1f,
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.classroomMode == ClassroomQueryMode.WEEK) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ClassroomCompactPickerPill(
                        label = stringResource(R.string.week_only, state.classroomWeek),
                        onClick = onPickWeek,
                        modifier = Modifier.weight(1f),
                    )
                    ClassroomCompactPickerPill(
                        label = classroomWeekdayLabel(state.classroomWeekday),
                        onClick = onPickWeekday,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                OutlinedTextField(
                    value = state.classroomDate,
                    onValueChange = onDateChange,
                    label = { Text(stringResource(R.string.classroom_date_label)) },
                    singleLine = true,
                    isError = state.classroomDate.isNotBlank() && !dateValid,
                    supportingText = if (state.classroomDate.isNotBlank() && !dateValid) {
                        { Text(stringResource(R.string.classroom_date_invalid)) }
                    } else {
                        null
                    },
                    trailingIcon = if (state.classroomDate != state.todayDate && state.todayDate.isNotBlank()) {
                        {
                            Text(
                                text = stringResource(R.string.week_current_label).replace("周", ""),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onResetToday)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    } else {
                        null
                    },
                    shape = RoundedCornerShape(PageCorners.Field),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        onQuery()
                    }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // 3. 6 大节可多选 Expressive FilterChip 组（2 行 × 3 列）
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.classroom_slots_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                slots.chunked(3).forEach { rowSlots ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowSlots.forEach { slot ->
                            val selected = slot.id in state.classroomSlots
                            ClassroomSlotChip(
                                label = classroomSlotChipLabel(slot.id, slot.name),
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

            // 4. 关键字搜索框
            OutlinedTextField(
                value = state.classroomKeyword,
                onValueChange = onKeywordChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.classroom_keyword_label),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = TabIcons.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                trailingIcon = if (state.classroomKeyword.isNotEmpty()) {
                    {
                        IconButton(onClick = { onKeywordChange("") }) {
                            Icon(
                                imageVector = TabIcons.Clear,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(PageCorners.Field),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    onQuery()
                }),
                modifier = Modifier.fillMaxWidth(),
            )

            // 5. 醒目胶囊主按钮「查询空教室」
            Button(
                onClick = {
                    keyboard?.hide()
                    onQuery()
                },
                enabled = !state.classroomLoading && dateValid,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                if (state.classroomLoading) {
                    ExpressiveLoadingIndicator(
                        size = 18.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.classroom_querying),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                } else {
                    Icon(
                        imageVector = TabIcons.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.classroom_query_action),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ClassroomSelectorTile(
    label: String,
    value: String,
    icon: ImageVector,
    loading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(PageCorners.Field),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (enabled) 1f else 0.55f),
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
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.45f),
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.5f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(4.dp))
            if (loading) {
                ExpressiveLoadingIndicator(size = 16.dp)
            } else {
                Icon(
                    imageVector = TabIcons.ChevronDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.4f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun ClassroomCompactPickerPill(
    label: String,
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
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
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

@Composable
private fun ClassroomSlotChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "slotChipBg",
    )
    val content by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "slotChipFg",
    )
    Surface(
        shape = CircleShape,
        color = container,
        onClick = onClick,
        modifier = modifier.height(36.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = content,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ClassroomErrorCard(
    message: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(PageCorners.Nested),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier,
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

@Composable
private fun ClassroomResultHeader(
    report: ClassroomReport,
    modifier: Modifier = Modifier,
) {
    val timeSummary = remember(report) { classroomTimeSummary(report) }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = stringResource(R.string.classroom_stats_summary, report.freeCount, report.totalCount),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
                if (report.items.size != report.freeCount) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.classroom_stats_filtered, report.items.size),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
            if (report.checkedAt.isNotBlank()) {
                MetaText(text = stringResource(R.string.classroom_checked_at, shortStamp(report.checkedAt)))
            }
        }
        if (timeSummary.isNotBlank()) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    text = timeSummary,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ClassroomItemRow(
    item: ClassroomItem,
    position: GroupPosition,
) {
    GroupSurface(
        position = position,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 15.dp),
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
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.classroom_seats_label, item.seats),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClassroomOptionSheet(
    title: String,
    subtitle: String? = null,
    options: List<ClassroomOption>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        ExpressiveSheetHeader(title = title, subtitle = subtitle)
        Spacer(Modifier.height(14.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = screenHeight * 0.56f)
                .verticalScroll(rememberScrollState()),
        ) {
            options.forEachIndexed { index, option ->
                if (index > 0) GroupGap()
                val selected = option.id == selectedId
                ExpressiveSheetGroupSurface(
                    position = groupPositionFor(index, options.size),
                    containerColor = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    onClick = { onSelect(option.id) },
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
            Spacer(Modifier.height(20.dp))
        }
    }
}
