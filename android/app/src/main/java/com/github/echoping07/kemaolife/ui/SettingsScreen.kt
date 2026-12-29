package com.github.echoping07.kemaolife.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton as M3FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.AppPreferences
import com.github.echoping07.kemaolife.data.Credentials
import com.github.echoping07.kemaolife.data.ElectricityNotifier
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.kit.LocalTabReselectEvent
import com.github.echoping07.kemaolife.ui.kit.StyleCollapsingScaffold
import com.github.echoping07.kemaolife.ui.kit.StyleGroupCard
import com.github.echoping07.kemaolife.ui.kit.StyleGroupItem
import com.github.echoping07.kemaolife.ui.kit.StyleListRow
import com.github.echoping07.kemaolife.ui.kit.StylePasswordField
import com.github.echoping07.kemaolife.ui.kit.StyleSectionHeader
import com.github.echoping07.kemaolife.ui.kit.StyleSwitchRow
import com.github.echoping07.kemaolife.ui.kit.StyleTextField
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.FloatingActionButton as MiuixFloatingActionButton
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 带右下角悬浮保存钮的二级页尾部留白（56dp FAB + 20dp 外距 + 20dp 呼吸空隙，不含导航栏 inset）。 */
private val FabBottomClearance = 96.dp
private const val SETTINGS_TAB_INDEX = 3

/** 设置总览（位于 [AppDestination.Home] 的设置 Tab 内）；二级页路由与预测性返回由外层 NavDisplay 统一管理。 */
@Composable
internal fun SettingsOverviewScreen(
    state: AppState,
    viewModel: AppViewModel,
    rootBottomPadding: Dp = PageBottomPadding,
    onOpen: (SettingsPage) -> Unit,
) {
    val scrollState = rememberScrollState()
    val reselectEvent = LocalTabReselectEvent.current
    val motionEnabled = animationsEnabled()
    LaunchedEffect(reselectEvent.sequence) {
        if (reselectEvent.sequence > 0L && reselectEvent.tabIndex == SETTINGS_TAB_INDEX && scrollState.value > 0) {
            if (motionEnabled) {
                scrollState.animateScrollTo(0)
            } else {
                scrollState.scrollTo(0)
            }
        }
    }

    StyleCollapsingScaffold(
        title = stringResource(R.string.tab_settings),
        scrollState = scrollState,
        bottomContentPadding = rootBottomPadding,
        modifier = Modifier.fillMaxSize(),
    ) {
        SettingsOverview(
            state = state,
            onThemeMode = viewModel::setThemeMode,
            onPredictiveBackEnabled = viewModel::setPredictiveBackEnabled,
            onOpen = onOpen,
        )
    }
}

/** 设置二级页分发入口：由 NavDisplay 的 `entryProvider` 按页面渲染。 */
@Composable
internal fun SettingsChildScreen(
    page: SettingsPage,
    state: AppState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {},
) {
    // 日志页自带 StyleLazyScaffold 与 LazyColumn 虚拟化列表，不可再外包 StyleCollapsingScaffold。
    if (page == SettingsPage.LOGS) {
        LogsScreen(
            state = state,
            viewModel = viewModel,
            onBack = onBack,
            onShowMessage = onShowMessage,
        )
        return
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val simpleBottomPadding = navBottom + PageBottomPadding
    val fabBottomPadding = navBottom + FabBottomClearance

    when (page) {
        SettingsPage.EDUCATION -> EducationSettings(state, viewModel, onBack, fabBottomPadding)
        SettingsPage.ELECTRICITY -> ElectricitySettings(state, viewModel, onBack, fabBottomPadding)
        SettingsPage.LIBRARY -> LibrarySettings(state, viewModel, onBack, fabBottomPadding)
        SettingsPage.CAMPUS -> CampusSettings(state, viewModel, onBack, fabBottomPadding)
        SettingsPage.APPEARANCE -> {
            StyleCollapsingScaffold(
                title = stringResource(R.string.settings_appearance),
                onBack = onBack,
                bottomContentPadding = simpleBottomPadding,
                modifier = Modifier.fillMaxSize(),
            ) {
                AppearanceScreen(state, viewModel)
            }
        }
        SettingsPage.ABOUT -> {
            StyleCollapsingScaffold(
                title = stringResource(R.string.settings_about),
                onBack = onBack,
                bottomContentPadding = simpleBottomPadding,
                modifier = Modifier.fillMaxSize(),
            ) {
                AboutScreen(state, viewModel, onShowMessage)
            }
        }
        SettingsPage.LOGS -> Unit
    }
}

@Composable
private fun ProbeTestAction(onClick: () -> Unit) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixIconButton(
                onClick = onClick,
                modifier = Modifier.padding(end = 12.dp),
            ) {
                MiuixIcon(
                    imageVector = TabIcons.PlugConnected,
                    contentDescription = stringResource(R.string.action_test),
                    tint = MiuixTheme.colorScheme.onBackground,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        UiStyle.M3E -> {
            IconButton(onClick = onClick) {
                Icon(
                    imageVector = TabIcons.PlugConnected,
                    contentDescription = stringResource(R.string.action_test),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(23.dp),
                )
            }
        }
    }
}

/** 教务 / 电费 / 图书馆 / 校园网共用详情页骨架：顶栏「测试」动作 + 右下角悬浮保存钮 + 保存后回调。 */
@Composable
private fun DomainSettingsScreen(
    title: String,
    probeTarget: ProbeTarget,
    state: AppState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    bottomContentPadding: Dp,
    onSave: () -> Unit,
    onSaved: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val latestOnSaved by rememberUpdatedState(onSaved)
    LaunchedEffect(state.settingsSaved) {
        if (state.settingsSaved) latestOnSaved?.invoke()
    }
    StyleCollapsingScaffold(
        title = title,
        onBack = onBack,
        actions = { ProbeTestAction { viewModel.runProbe(probeTarget) } },
        bottomContentPadding = bottomContentPadding,
        floatingActionButton = {
            SaveFab(
                saved = state.settingsSaved,
                onSavedShown = viewModel::consumeSettingsSaved,
                onSave = onSave,
            )
        },
        modifier = Modifier.fillMaxSize(),
        content = content,
    )
}

@Composable
private fun SettingsOverview(
    state: AppState,
    onThemeMode: (String) -> Unit,
    onPredictiveBackEnabled: (Boolean) -> Unit,
    onOpen: (SettingsPage) -> Unit,
) {
    val context = LocalContext.current
    val appName = stringResource(R.string.app_name)
    val chooserTitle = stringResource(R.string.share_chooser_title)

    Column(modifier = Modifier.fillMaxWidth()) {
        StyleSectionHeader(stringResource(R.string.settings_accounts))
        StyleGroupCard {
            StyleListRow(
                title = stringResource(R.string.section_edu),
                summary =
                    if (state.credentials.studentId.isBlank()) {
                        stringResource(R.string.settings_not_configured)
                    } else {
                        stringResource(R.string.settings_edu_configured)
                    },
                startAction = { OverviewRowIcon(TabIcons.Timetable) },
                position = GroupPosition.FIRST,
                onClick = { onOpen(SettingsPage.EDUCATION) },
            )
            StyleListRow(
                title = stringResource(R.string.section_power),
                summary = when {
                    !state.credentials.hasCompleteElectricityConfig ->
                        stringResource(R.string.settings_not_configured)
                    state.credentials.isQydkcz && state.credentials.electricityInheritEducation ->
                        stringResource(R.string.settings_electricity_qydkcz_inherited)
                    state.credentials.isQydkcz ->
                        stringResource(R.string.settings_electricity_qydkcz_own_account)
                    state.credentials.electricityInheritEducation ->
                        stringResource(R.string.settings_electricity_inherited)
                    else ->
                        stringResource(R.string.settings_electricity_own_account)
                },
                startAction = { OverviewRowIcon(TabIcons.Bolt) },
                position = GroupPosition.MIDDLE,
                onClick = { onOpen(SettingsPage.ELECTRICITY) },
            )
            StyleListRow(
                title = stringResource(R.string.section_library),
                summary =
                    if (state.credentials.libraryUser.isBlank()) {
                        stringResource(R.string.settings_not_configured)
                    } else {
                        stringResource(R.string.settings_library_configured)
                    },
                startAction = { OverviewRowIcon(TabIcons.Book) },
                position = GroupPosition.MIDDLE,
                onClick = { onOpen(SettingsPage.LIBRARY) },
            )
            StyleListRow(
                title = stringResource(R.string.section_portal),
                summary =
                    if (state.credentials.campusUser.isBlank()) {
                        stringResource(R.string.settings_not_configured)
                    } else {
                        stringResource(R.string.settings_campus_configured)
                    },
                startAction = { OverviewRowIcon(TabIcons.Campus) },
                position = GroupPosition.LAST,
                onClick = { onOpen(SettingsPage.CAMPUS) },
            )
        }

        StyleSectionHeader(stringResource(R.string.settings_personalization))
        StyleGroupCard {
            // 颜色模式保留在「个性化」组首项；ThemeModeSelector 内部按 LocalUiStyle 分发。
            ThemeModeSelector(themeMode = state.themeMode, onSelect = onThemeMode)
            StyleListRow(
                title = stringResource(R.string.settings_appearance),
                summary = stringResource(R.string.settings_theme_hint),
                startAction = { OverviewRowIcon(TabIcons.Appearance) },
                position = GroupPosition.MIDDLE,
                onClick = { onOpen(SettingsPage.APPEARANCE) },
            )
            StyleSwitchRow(
                title = stringResource(R.string.settings_predictive_back),
                summary = stringResource(R.string.settings_predictive_back_hint),
                startAction = { OverviewRowIcon(TabIcons.HandMove) },
                checked = state.predictiveBackEnabled,
                onCheckedChange = onPredictiveBackEnabled,
                position = GroupPosition.LAST,
            )
        }

        StyleSectionHeader(stringResource(R.string.settings_about_support))
        StyleGroupCard {
            val newVersion = state.availableUpdateVersion
            StyleListRow(
                title = stringResource(R.string.settings_about),
                summary =
                    newVersion?.let {
                        stringResource(R.string.about_update_found_hint, it)
                    } ?: stringResource(R.string.settings_about_hint),
                startAction = { OverviewRowIcon(TabIcons.Info) },
                endActions = newVersion?.let { version ->
                    {
                        OverviewUpdateHint(version = version)
                    }
                },
                position = GroupPosition.FIRST,
                onClick = { onOpen(SettingsPage.ABOUT) },
            )
            StyleListRow(
                title = stringResource(R.string.settings_logs),
                summary =
                    if (state.requestLogEnabled) {
                        stringResource(R.string.settings_logs_hint)
                    } else {
                        stringResource(R.string.settings_logs_idle)
                    },
                startAction = { OverviewRowIcon(TabIcons.Bug) },
                position = GroupPosition.MIDDLE,
                onClick = { onOpen(SettingsPage.LOGS) },
            )
            // 交流只跳 QQ 交流群，不带任何本机数据；加群逻辑见 joinQQGroup。
            StyleListRow(
                title = stringResource(R.string.settings_contact),
                summary = stringResource(R.string.settings_contact_hint, QQ_GROUP_NUMBER),
                startAction = { OverviewRowIcon(TabIcons.QQ) },
                position = GroupPosition.MIDDLE,
                onClick = { joinQQGroup(context) },
            )
            // 分享只发固定的公开项目信息，不读取任何查询结果 / 日志 / 凭据。
            StyleListRow(
                title = stringResource(R.string.settings_share),
                summary = stringResource(R.string.settings_share_hint),
                startAction = { OverviewRowIcon(TabIcons.Share) },
                position = GroupPosition.LAST,
                onClick = { shareProject(context, appName, chooserTitle) },
            )
        }

        if (!state.bridgeReady && state.bridgeError != null) {
            when (LocalUiStyle.current) {
                UiStyle.MIUIX -> {
                    MiuixText(
                        text = state.bridgeError,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                }
                UiStyle.M3E -> {
                    Text(
                        text = state.bridgeError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

/** 设置总览行图标：保持极简无彩色底托轮廓，与服务页形成明确视觉区分。 */
@Composable
private fun OverviewRowIcon(imageVector: ImageVector) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixIcon(
                imageVector = imageVector,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                modifier = Modifier
                    .padding(end = 16.dp)
                    .size(22.dp),
            )
        }
        UiStyle.M3E -> {
            Icon(
                imageVector = imageVector,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun OverviewUpdateHint(version: String) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixText(
                text = "v$version",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 6.dp),
            )
        }
        UiStyle.M3E -> {
            Text(
                text = "v$version",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun EducationSettings(
    state: AppState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    bottomContentPadding: Dp,
) {
    val studentIdState = rememberTextFieldState(state.credentials.studentId)
    val passwordState = rememberTextFieldState()
    val intervalState = rememberTextFieldState(state.timetableInterval.toString())

    LaunchedEffect(state.credentials.studentId) {
        if (studentIdState.text.toString() != state.credentials.studentId) {
            studentIdState.setTextAndPlaceCursorAtEnd(state.credentials.studentId)
        }
    }
    LaunchedEffect(state.timetableInterval) {
        val text = state.timetableInterval.toString()
        if (intervalState.text.toString() != text) {
            intervalState.setTextAndPlaceCursorAtEnd(text)
        }
    }

    DomainSettingsScreen(
        title = stringResource(R.string.section_edu),
        probeTarget = ProbeTarget.TIMETABLE,
        state = state,
        viewModel = viewModel,
        onBack = onBack,
        bottomContentPadding = bottomContentPadding,
        onSaved = { passwordState.clearText() },
        onSave = {
            val student = studentIdState.text.toString().trim()
            val pwd = passwordState.text.toString()
            viewModel.updateCredentials {
                it.copy(studentId = student, eduPassword = pwd)
            }
            viewModel.setTimetableInterval(
                intervalState.text.toString().toIntOrNull() ?: AppPreferences.DEFAULT_TIMETABLE_INTERVAL,
            )
            intervalState.setTextAndPlaceCursorAtEnd(viewModel.state.value.timetableInterval.toString())
        },
    ) {
        StyleSectionHeader(stringResource(R.string.settings_group_configuration))
        StyleGroupCard {
            StyleFormItem(position = GroupPosition.ONLY) {
                StyleTextField(
                    state = studentIdState,
                    label = stringResource(R.string.field_student_id),
                    leadingIcon = { FieldLeadingIcon(TabIcons.User) },
                    trailingIcon = { FieldClearIcon(studentIdState) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                    ),
                )
                Spacer(Modifier.height(14.dp))
                StylePasswordField(
                    state = passwordState,
                    label = stringResource(R.string.field_edu_password),
                    leadingIcon = { FieldLeadingIcon(TabIcons.Lock) },
                    supportingText = stringResource(R.string.password_kept_hint),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                )
            }
        }

        StyleSectionHeader(stringResource(R.string.settings_group_advanced))
        StyleGroupCard {
            StyleFormItem(position = GroupPosition.FIRST) {
                IntervalField(
                    state = intervalState,
                    label = stringResource(R.string.field_min_interval),
                    supporting = stringResource(
                        R.string.interval_hint_education,
                        AppPreferences.MIN_TIMETABLE_INTERVAL,
                    ),
                    minimum = AppPreferences.MIN_TIMETABLE_INTERVAL,
                )
            }
            // 开关即改即生效，不必等「保存」：它不影响凭据，只控制课表紧凑位的展示口径。
            StyleSwitchRow(
                title = stringResource(R.string.field_optimize_location_display),
                summary = stringResource(R.string.field_optimize_location_display_hint),
                checked = state.optimizeLocationDisplay,
                onCheckedChange = viewModel::setOptimizeLocationDisplay,
                position = GroupPosition.MIDDLE,
            )
            StyleSwitchRow(
                title = stringResource(R.string.field_prefix_location_at),
                summary = stringResource(R.string.field_prefix_location_at_hint),
                checked = state.prefixLocationAt,
                onCheckedChange = viewModel::setPrefixLocationAt,
                position = GroupPosition.MIDDLE,
            )
            StyleSwitchRow(
                title = stringResource(R.string.field_hide_timetable_overflow),
                summary = stringResource(R.string.field_hide_timetable_overflow_hint),
                checked = state.hideTimetableOverflow,
                onCheckedChange = viewModel::setHideTimetableOverflow,
                position = GroupPosition.MIDDLE,
            )
            StyleSwitchRow(
                title = stringResource(R.string.field_optimize_location_export),
                summary = stringResource(R.string.field_optimize_location_export_hint),
                checked = state.optimizeLocationExport,
                onCheckedChange = viewModel::setOptimizeLocationExport,
                position = GroupPosition.LAST,
            )
        }
    }
}

/**
 * 电费设置：支持 1–6 栋 / 11 栋（`wanxiao`，完美校园）与 7–10 栋（`qydkcz`，清远电控）（docs/android.md tab4）。
 *
 * 依赖型子设置项遵循「父关则子保持可见但 enabled = false」：
 * - 「继承教务账号与密码」打开时，电费学号框保持可见置灰并展示当前教务学号；
 * - 7–10 栋关闭继承时同时输入独立电费学号与独立电费密码，并始终显示宿舍房间号输入框，隐藏学校代码与「按预计天数」提醒；
 * - 「低电费通知」关闭时，权限提示、通知方式与阈值输入框保持可见置灰。
 */
@Composable
private fun ElectricitySettings(
    state: AppState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    bottomContentPadding: Dp,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var provider by remember(state.credentials.normalizedElectricityProvider) {
        mutableStateOf(state.credentials.normalizedElectricityProvider)
    }
    val isQydkcz = provider == Credentials.ELECTRICITY_PROVIDER_QYDKCZ
    var inherit by remember(state.credentials.electricityInheritEducation) {
        mutableStateOf(state.credentials.electricityInheritEducation)
    }
    val inheritedAccountState = rememberTextFieldState(state.credentials.studentId)
    val ownAccountState = rememberTextFieldState(state.credentials.electricityStudentId)
    val ownPasswordState = rememberTextFieldState()
    val roomState = rememberTextFieldState(state.credentials.electricityRoom)
    val wechatIdState = rememberTextFieldState(state.credentials.electricityWechatId)
    val customerCodeState = rememberTextFieldState(state.credentials.customerCode)
    val intervalState = rememberTextFieldState(state.electricityInterval.toString())
    val balanceThresholdState = rememberTextFieldState(
        AppPreferences.formatBalanceThreshold(state.electricityBalanceThreshold),
    )
    val daysThresholdState = rememberTextFieldState(state.electricityDaysThreshold.toString())

    LaunchedEffect(state.credentials.studentId) {
        if (inheritedAccountState.text.toString() != state.credentials.studentId) {
            inheritedAccountState.setTextAndPlaceCursorAtEnd(state.credentials.studentId)
        }
    }
    LaunchedEffect(state.credentials.electricityStudentId) {
        if (ownAccountState.text.toString() != state.credentials.electricityStudentId) {
            ownAccountState.setTextAndPlaceCursorAtEnd(state.credentials.electricityStudentId)
        }
    }
    LaunchedEffect(state.credentials.electricityRoom) {
        if (roomState.text.toString() != state.credentials.electricityRoom) {
            roomState.setTextAndPlaceCursorAtEnd(state.credentials.electricityRoom)
        }
    }
    LaunchedEffect(state.credentials.electricityWechatId) {
        if (wechatIdState.text.toString() != state.credentials.electricityWechatId) {
            wechatIdState.setTextAndPlaceCursorAtEnd(state.credentials.electricityWechatId)
        }
    }
    LaunchedEffect(state.credentials.customerCode) {
        if (customerCodeState.text.toString() != state.credentials.customerCode) {
            customerCodeState.setTextAndPlaceCursorAtEnd(state.credentials.customerCode)
        }
    }
    LaunchedEffect(state.electricityInterval) {
        val text = state.electricityInterval.toString()
        if (intervalState.text.toString() != text) {
            intervalState.setTextAndPlaceCursorAtEnd(text)
        }
    }
    LaunchedEffect(state.electricityBalanceThreshold) {
        val text = AppPreferences.formatBalanceThreshold(state.electricityBalanceThreshold)
        if (balanceThresholdState.text.toString() != text) {
            balanceThresholdState.setTextAndPlaceCursorAtEnd(text)
        }
    }
    LaunchedEffect(state.electricityDaysThreshold) {
        val text = state.electricityDaysThreshold.toString()
        if (daysThresholdState.text.toString() != text) {
            daysThresholdState.setTextAndPlaceCursorAtEnd(text)
        }
    }
    LaunchedEffect(daysThresholdState) {
        snapshotFlow { daysThresholdState.text.toString() }.collect { raw ->
            val filtered = raw.filter { it.isDigit() }.take(3)
            if (filtered != raw) {
                daysThresholdState.setTextAndPlaceCursorAtEnd(filtered)
            }
        }
    }
    LaunchedEffect(balanceThresholdState) {
        snapshotFlow { balanceThresholdState.text.toString() }.collect { raw ->
            val filtered = AppPreferences.sanitizeDecimalInput(raw)
            if (filtered != raw) {
                balanceThresholdState.setTextAndPlaceCursorAtEnd(filtered)
            }
        }
    }

    var hasNotificationPermission by remember {
        mutableStateOf(ElectricityNotifier.hasPermission(context))
    }

    // 从系统通知设置页返回时立即同步最新权限态。
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = ElectricityNotifier.hasPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            hasNotificationPermission = ElectricityNotifier.hasPermission(context)
            if (granted && hasNotificationPermission) {
                viewModel.onNotificationPermissionGranted()
            }
        }

    fun requestOrOpenNotificationSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val activity = context.findActivity()
            val canAskDirectly =
                viewModel.shouldRequestNotificationPermissionOnLaunch() ||
                    (
                        activity != null &&
                            ActivityCompat.shouldShowRequestPermissionRationale(
                                activity,
                                Manifest.permission.POST_NOTIFICATIONS,
                            )
                        )
            if (canAskDirectly) {
                viewModel.markNotificationPermissionAsked()
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        ElectricityNotifier.openNotificationSettings(context)
    }

    DomainSettingsScreen(
        title = stringResource(R.string.section_power),
        probeTarget = ProbeTarget.ELECTRICITY,
        state = state,
        viewModel = viewModel,
        onBack = onBack,
        bottomContentPadding = bottomContentPadding,
        onSaved = { ownPasswordState.clearText() },
        onSave = {
            val selectedProvider = provider
            val selectedIsQydkcz = selectedProvider == Credentials.ELECTRICITY_PROVIDER_QYDKCZ
            val useInherit = inherit
            val own = if (useInherit) "" else ownAccountState.text.toString().trim()
            val ownPwd = if (useInherit || !selectedIsQydkcz) "" else ownPasswordState.text.toString()
            val room = roomState.text.toString().trim()
            val wechatId = wechatIdState.text.toString().trim()
            val code = customerCodeState.text.toString().trim().ifBlank { Credentials.DEFAULT_CUSTOMER_CODE }
            if (selectedIsQydkcz && state.electricityAlertMode == AppPreferences.ALERT_MODE_DAYS) {
                viewModel.setElectricityAlertMode(AppPreferences.ALERT_MODE_BALANCE)
            }
            viewModel.updateCredentials {
                it.copy(
                    electricityProvider = selectedProvider,
                    electricityInheritEducation = useInherit,
                    electricityStudentId = own,
                    electricityPassword = if (selectedIsQydkcz) ownPwd else it.electricityPassword,
                    electricityRoom = room,
                    electricityWechatId = wechatId,
                    customerCode = code,
                )
            }
            viewModel.setElectricityInterval(
                intervalState.text.toString().toIntOrNull() ?: AppPreferences.DEFAULT_ELECTRICITY_INTERVAL,
            )
            intervalState.setTextAndPlaceCursorAtEnd(viewModel.state.value.electricityInterval.toString())
            viewModel.setElectricityAlertThresholds(
                balanceThreshold =
                    balanceThresholdState.text.toString().toDoubleOrNull()
                        ?: AppPreferences.DEFAULT_BALANCE_THRESHOLD,
                daysThreshold =
                    daysThresholdState.text.toString().toIntOrNull()
                        ?: AppPreferences.DEFAULT_DAYS_THRESHOLD,
            )
            balanceThresholdState.setTextAndPlaceCursorAtEnd(
                AppPreferences.formatBalanceThreshold(viewModel.state.value.electricityBalanceThreshold),
            )
            daysThresholdState.setTextAndPlaceCursorAtEnd(
                viewModel.state.value.electricityDaysThreshold.toString(),
            )
        },
    ) {
        StyleSectionHeader(stringResource(R.string.settings_group_configuration))
        StyleGroupCard {
            ElectricityProviderSelector(
                provider = provider,
                onSelect = { nextProvider ->
                    provider = nextProvider
                    if (nextProvider == Credentials.ELECTRICITY_PROVIDER_QYDKCZ &&
                        state.electricityAlertMode == AppPreferences.ALERT_MODE_DAYS
                    ) {
                        viewModel.setElectricityAlertMode(AppPreferences.ALERT_MODE_BALANCE)
                    }
                },
                position = GroupPosition.FIRST,
            )
            StyleSwitchRow(
                title = stringResource(R.string.field_inherit_edu),
                summary = stringResource(
                    if (isQydkcz) R.string.field_inherit_edu_hint_qydkcz else R.string.field_inherit_edu_hint,
                ),
                checked = inherit,
                onCheckedChange = { checked ->
                    // 关闭继承时把教务学号带过来当起点：大多数人只是「电费想用同一个号」（绝不预填教务密码）。
                    if (!checked && ownAccountState.text.isBlank()) {
                        ownAccountState.setTextAndPlaceCursorAtEnd(state.credentials.studentId)
                    }
                    inherit = checked
                },
                position = GroupPosition.MIDDLE,
            )
            StyleFormItem(position = GroupPosition.LAST) {
                val shownAccountState = if (inherit) inheritedAccountState else ownAccountState
                val missingInheritedEduForQydkcz =
                    isQydkcz && inherit && (state.credentials.studentId.isBlank() || state.credentials.eduPassword.isBlank())
                StyleTextField(
                    state = shownAccountState,
                    label = stringResource(R.string.field_electricity_student_id),
                    enabled = !inherit,
                    errorText = if (missingInheritedEduForQydkcz) {
                        stringResource(R.string.field_inherit_edu_missing_qydkcz)
                    } else {
                        null
                    },
                    supportingText = when {
                        !inherit -> null
                        isQydkcz -> stringResource(R.string.field_inherit_edu_qydkcz_ready)
                        else -> stringResource(R.string.field_inherit_edu_value)
                    },
                    leadingIcon = { FieldLeadingIcon(TabIcons.User, enabled = !inherit) },
                    trailingIcon = { FieldClearIcon(shownAccountState, enabled = !inherit) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = if (isQydkcz) ImeAction.Next else ImeAction.Done,
                    ),
                )
                if (isQydkcz && !inherit) {
                    Spacer(Modifier.height(14.dp))
                    val hasSavedOwnPassword =
                        !state.credentials.electricityInheritEducation && state.credentials.electricityPassword.isNotBlank()
                    StylePasswordField(
                        state = ownPasswordState,
                        label = stringResource(R.string.field_electricity_password),
                        leadingIcon = { FieldLeadingIcon(TabIcons.Lock) },
                        supportingText = stringResource(
                            if (hasSavedOwnPassword) R.string.password_kept_hint else R.string.field_electricity_password_hint,
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Next,
                        ),
                    )
                }
                if (isQydkcz) {
                    Spacer(Modifier.height(14.dp))
                    StyleTextField(
                        state = roomState,
                        label = stringResource(R.string.field_electricity_room),
                        placeholder = stringResource(R.string.field_electricity_room_placeholder),
                        supportingText = stringResource(R.string.field_electricity_room_hint),
                        leadingIcon = { FieldLeadingIcon(TabIcons.Building) },
                        trailingIcon = { FieldClearIcon(roomState) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Next,
                        ),
                    )
                    Spacer(Modifier.height(14.dp))
                    // 凭证含链接与 openId，不脱敏为圆点便于用户核对粘贴内容；绝不写入日志或 Snackbar。
                    StyleTextField(
                        state = wechatIdState,
                        label = stringResource(R.string.field_electricity_wechat_id),
                        placeholder = stringResource(R.string.field_electricity_wechat_id_placeholder),
                        supportingText = stringResource(R.string.field_electricity_wechat_id_hint),
                        leadingIcon = { FieldLeadingIcon(TabIcons.Link) },
                        trailingIcon = { FieldClearIcon(wechatIdState) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Done,
                        ),
                    )
                }
            }
        }

        StyleSectionHeader(stringResource(R.string.settings_group_notification))
        val alertChildEnabled = state.electricityAlertEnabled
        StyleGroupCard {
            StyleSwitchRow(
                title = stringResource(R.string.field_electricity_alert),
                summary = stringResource(R.string.field_electricity_alert_hint),
                checked = state.electricityAlertEnabled,
                onCheckedChange = { enabled ->
                    viewModel.setElectricityAlertEnabled(enabled)
                    if (enabled && !ElectricityNotifier.hasPermission(context)) {
                        requestOrOpenNotificationSettings()
                    }
                },
                position = GroupPosition.FIRST,
            )
            if (!hasNotificationPermission) {
                StyleListRow(
                    title = stringResource(R.string.alert_permission_missing_title),
                    summary = stringResource(R.string.alert_permission_missing_hint),
                    startAction = {
                        FieldAlertIcon(enabled = alertChildEnabled)
                    },
                    enabled = alertChildEnabled,
                    position = GroupPosition.MIDDLE,
                    onClick = ::requestOrOpenNotificationSettings,
                )
            }
            if (!isQydkcz) {
                ElectricityAlertModeSelector(
                    mode = state.electricityAlertMode,
                    onSelect = viewModel::setElectricityAlertMode,
                    enabled = alertChildEnabled,
                    position = GroupPosition.MIDDLE,
                )
            }
            StyleFormItem(position = GroupPosition.LAST) {
                if (!isQydkcz && state.electricityAlertMode == AppPreferences.ALERT_MODE_DAYS) {
                    val parsedDays = daysThresholdState.text.toString().toIntOrNull()
                    val daysOutOfRange =
                        parsedDays != null &&
                            (
                                parsedDays < AppPreferences.MIN_DAYS_THRESHOLD ||
                                    parsedDays > AppPreferences.MAX_DAYS_THRESHOLD
                                )
                    StyleTextField(
                        state = daysThresholdState,
                        label = stringResource(R.string.field_alert_days_threshold),
                        enabled = alertChildEnabled,
                        errorText = if (daysOutOfRange) {
                            stringResource(
                                R.string.alert_days_threshold_clamped,
                                AppPreferences.MIN_DAYS_THRESHOLD,
                                AppPreferences.MAX_DAYS_THRESHOLD,
                            )
                        } else {
                            null
                        },
                        supportingText = stringResource(
                            R.string.alert_days_threshold_hint,
                            AppPreferences.DEFAULT_DAYS_THRESHOLD,
                        ),
                        leadingIcon = { FieldLeadingIcon(TabIcons.Clock, enabled = alertChildEnabled) },
                        trailingIcon = { FieldClearIcon(daysThresholdState, enabled = alertChildEnabled) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                    )
                } else {
                    val parsedBalance = balanceThresholdState.text.toString().toDoubleOrNull()
                    val balanceOutOfRange =
                        parsedBalance != null &&
                            (
                                parsedBalance < AppPreferences.MIN_BALANCE_THRESHOLD ||
                                    parsedBalance > AppPreferences.MAX_BALANCE_THRESHOLD
                                )
                    StyleTextField(
                        state = balanceThresholdState,
                        label = stringResource(R.string.field_alert_balance_threshold),
                        enabled = alertChildEnabled,
                        errorText = if (balanceOutOfRange) {
                            stringResource(
                                R.string.alert_balance_threshold_clamped,
                                AppPreferences.formatBalanceThreshold(AppPreferences.MIN_BALANCE_THRESHOLD),
                                AppPreferences.formatBalanceThreshold(AppPreferences.MAX_BALANCE_THRESHOLD),
                            )
                        } else {
                            null
                        },
                        supportingText = stringResource(
                            if (isQydkcz) R.string.alert_balance_threshold_hint_qydkcz else R.string.alert_balance_threshold_hint,
                            AppPreferences.formatBalanceThreshold(AppPreferences.DEFAULT_BALANCE_THRESHOLD),
                        ),
                        leadingIcon = { FieldLeadingIcon(TabIcons.Bolt, enabled = alertChildEnabled) },
                        trailingIcon = { FieldClearIcon(balanceThresholdState, enabled = alertChildEnabled) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done,
                        ),
                    )
                }
            }
        }

        StyleSectionHeader(stringResource(R.string.settings_group_advanced))
        StyleGroupCard {
            if (!isQydkcz) {
                StyleFormItem(position = GroupPosition.FIRST) {
                    StyleTextField(
                        state = customerCodeState,
                        label = stringResource(R.string.field_customer_code),
                        leadingIcon = { FieldLeadingIcon(TabIcons.School) },
                        trailingIcon = { FieldClearIcon(customerCodeState) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next,
                        ),
                    )
                }
            }
            StyleFormItem(position = if (isQydkcz) GroupPosition.ONLY else GroupPosition.LAST) {
                IntervalField(
                    state = intervalState,
                    label = stringResource(R.string.field_min_interval),
                    supporting = stringResource(
                        R.string.interval_hint_electricity,
                        AppPreferences.MIN_ELECTRICITY_INTERVAL,
                    ),
                    minimum = AppPreferences.MIN_ELECTRICITY_INTERVAL,
                )
            }
        }
    }
}

/** 宿舍楼栋选择（1–6 栋 / 11 栋 vs 7–10 栋）双风格二选一。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ElectricityProviderSelector(
    provider: String,
    onSelect: (String) -> Unit,
    position: GroupPosition,
) {
    val wanxiaoLabel = stringResource(R.string.electricity_provider_wanxiao)
    val qydkczLabel = stringResource(R.string.electricity_provider_qydkcz)
    val options = remember(wanxiaoLabel, qydkczLabel) {
        listOf(
            Credentials.ELECTRICITY_PROVIDER_WANXIAO to wanxiaoLabel,
            Credentials.ELECTRICITY_PROVIDER_QYDKCZ to qydkczLabel,
        )
    }
    val normalized = Credentials.normalizeElectricityProvider(provider)
    val selectedIndex = if (normalized == Credentials.ELECTRICITY_PROVIDER_QYDKCZ) 1 else 0
    val labels = remember(wanxiaoLabel, qydkczLabel) { listOf(wanxiaoLabel, qydkczLabel) }

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                MiuixText(
                    text = stringResource(R.string.field_electricity_provider),
                    style = MiuixTheme.textStyles.headline1,
                    color = MiuixTheme.colorScheme.onBackground,
                )
                MiuixText(
                    text = stringResource(R.string.field_electricity_provider_hint),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 2.dp, bottom = 12.dp),
                )
                TabRowWithContour(
                    tabs = labels,
                    selectedTabIndex = selectedIndex,
                    onTabSelected = { index ->
                        options.getOrNull(index)?.first?.let(onSelect)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        UiStyle.M3E -> {
            StyleGroupItem(position = position) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(start = 20.dp, end = 16.dp, top = 16.dp)) {
                        Text(
                            text = stringResource(R.string.field_electricity_provider),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.field_electricity_provider_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        options.forEachIndexed { index, (value, label) ->
                            val checked = index == selectedIndex
                            val shapes = if (index == 0) {
                                ButtonGroupDefaults.connectedLeadingButtonShapes()
                            } else {
                                ButtonGroupDefaults.connectedTrailingButtonShapes()
                            }
                            ToggleButton(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    if (isChecked) onSelect(value)
                                },
                                shapes = shapes,
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics { role = Role.RadioButton },
                            ) {
                                if (checked) {
                                    Icon(
                                        imageVector = TabIcons.Building,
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
    }
}

/** 通知方式（电费 / 预计天数）双风格二选一；父开关关闭时保持可见但置灰禁用。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ElectricityAlertModeSelector(
    mode: String,
    onSelect: (String) -> Unit,
    enabled: Boolean,
    position: GroupPosition,
) {
    val balanceLabel = stringResource(R.string.alert_mode_balance)
    val daysLabel = stringResource(R.string.alert_mode_days)
    val options = remember(balanceLabel, daysLabel) {
        listOf(
            AppPreferences.ALERT_MODE_BALANCE to balanceLabel,
            AppPreferences.ALERT_MODE_DAYS to daysLabel,
        )
    }
    val normalized = AppPreferences.normalizeAlertMode(mode)
    val selectedIndex = if (normalized == AppPreferences.ALERT_MODE_DAYS) 1 else 0
    val labels = remember(balanceLabel, daysLabel) { listOf(balanceLabel, daysLabel) }

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val disabledModifier = if (enabled) {
                Modifier
            } else {
                Modifier
                    .graphicsLayer { alpha = 0.45f }
                    .semantics { disabled() }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(disabledModifier)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                MiuixText(
                    text = stringResource(R.string.field_alert_mode),
                    style = MiuixTheme.textStyles.headline1,
                    color = if (enabled) {
                        MiuixTheme.colorScheme.onBackground
                    } else {
                        MiuixTheme.colorScheme.disabledOnSurface
                    },
                )
                MiuixText(
                    text = stringResource(R.string.field_alert_mode_hint),
                    style = MiuixTheme.textStyles.body2,
                    color = if (enabled) {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    } else {
                        MiuixTheme.colorScheme.disabledOnSurface
                    },
                    modifier = Modifier.padding(top = 2.dp, bottom = 12.dp),
                )
                TabRowWithContour(
                    tabs = labels,
                    selectedTabIndex = selectedIndex,
                    onTabSelected = { index ->
                        if (enabled) {
                            options.getOrNull(index)?.first?.let(onSelect)
                        }
                    },
                    indication = if (enabled) androidx.compose.foundation.LocalIndication.current else null,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        UiStyle.M3E -> {
            StyleGroupItem(position = position) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(start = 20.dp, end = 16.dp, top = 16.dp)) {
                        Text(
                            text = stringResource(R.string.field_alert_mode),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (enabled) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            },
                        )
                        Text(
                            text = stringResource(R.string.field_alert_mode_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (enabled) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                            },
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        options.forEachIndexed { index, (value, label) ->
                            val checked = index == selectedIndex
                            val icon = if (index == 0) TabIcons.Bolt else TabIcons.Clock
                            val shapes = if (index == 0) {
                                ButtonGroupDefaults.connectedLeadingButtonShapes()
                            } else {
                                ButtonGroupDefaults.connectedTrailingButtonShapes()
                            }
                            ToggleButton(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    if (enabled && isChecked) onSelect(value)
                                },
                                enabled = enabled,
                                shapes = shapes,
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics { role = Role.RadioButton },
                            ) {
                                if (checked) {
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
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

@Composable
private fun LibrarySettings(
    state: AppState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    bottomContentPadding: Dp,
) {
    val userState = rememberTextFieldState(state.credentials.libraryUser)
    val passwordState = rememberTextFieldState()
    val intervalState = rememberTextFieldState(state.libraryInterval.toString())

    LaunchedEffect(state.credentials.libraryUser) {
        if (userState.text.toString() != state.credentials.libraryUser) {
            userState.setTextAndPlaceCursorAtEnd(state.credentials.libraryUser)
        }
    }
    LaunchedEffect(state.libraryInterval) {
        val text = state.libraryInterval.toString()
        if (intervalState.text.toString() != text) {
            intervalState.setTextAndPlaceCursorAtEnd(text)
        }
    }

    DomainSettingsScreen(
        title = stringResource(R.string.section_library),
        probeTarget = ProbeTarget.LIBRARY,
        state = state,
        viewModel = viewModel,
        onBack = onBack,
        bottomContentPadding = bottomContentPadding,
        onSaved = { passwordState.clearText() },
        onSave = {
            val account = userState.text.toString().trim()
            val pwd = passwordState.text.toString()
            viewModel.updateCredentials {
                it.copy(libraryUser = account, libraryPassword = pwd)
            }
            viewModel.setLibraryInterval(
                intervalState.text.toString().toIntOrNull() ?: AppPreferences.DEFAULT_LIBRARY_INTERVAL,
            )
            intervalState.setTextAndPlaceCursorAtEnd(viewModel.state.value.libraryInterval.toString())
        },
    ) {
        StyleSectionHeader(stringResource(R.string.settings_group_configuration))
        StyleGroupCard {
            StyleFormItem(position = GroupPosition.ONLY) {
                StyleTextField(
                    state = userState,
                    label = stringResource(R.string.field_library_user),
                    supportingText = stringResource(R.string.field_library_account_hint),
                    leadingIcon = { FieldLeadingIcon(TabIcons.User) },
                    trailingIcon = { FieldClearIcon(userState) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                Spacer(Modifier.height(14.dp))
                StylePasswordField(
                    state = passwordState,
                    label = stringResource(R.string.field_library_password),
                    leadingIcon = { FieldLeadingIcon(TabIcons.Lock) },
                    supportingText = stringResource(R.string.password_kept_hint),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                )
            }
        }

        StyleSectionHeader(stringResource(R.string.settings_group_advanced))
        StyleGroupCard {
            StyleFormItem(position = GroupPosition.ONLY) {
                IntervalField(
                    state = intervalState,
                    label = stringResource(R.string.field_min_interval),
                    supporting = stringResource(
                        R.string.interval_hint_library,
                        AppPreferences.MIN_LIBRARY_INTERVAL,
                    ),
                    minimum = AppPreferences.MIN_LIBRARY_INTERVAL,
                )
            }
        }
    }
}

@Composable
private fun CampusSettings(
    state: AppState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    bottomContentPadding: Dp,
) {
    val userState = rememberTextFieldState(state.credentials.campusUser)
    val passwordState = rememberTextFieldState()
    val fingerprintState = rememberTextFieldState(state.credentials.campusFingerprint)

    LaunchedEffect(state.credentials.campusUser) {
        if (userState.text.toString() != state.credentials.campusUser) {
            userState.setTextAndPlaceCursorAtEnd(state.credentials.campusUser)
        }
    }
    LaunchedEffect(state.credentials.campusFingerprint) {
        if (fingerprintState.text.toString() != state.credentials.campusFingerprint) {
            fingerprintState.setTextAndPlaceCursorAtEnd(state.credentials.campusFingerprint)
        }
    }

    DomainSettingsScreen(
        title = stringResource(R.string.section_portal),
        probeTarget = ProbeTarget.CAMPUS,
        state = state,
        viewModel = viewModel,
        onBack = onBack,
        bottomContentPadding = bottomContentPadding,
        onSaved = { passwordState.clearText() },
        onSave = {
            val account = userState.text.toString().trim()
            val pwd = passwordState.text.toString()
            val fp = fingerprintState.text.toString().trim()
            viewModel.updateCredentials {
                it.copy(campusUser = account, campusPassword = pwd, campusFingerprint = fp)
            }
        },
    ) {
        StyleSectionHeader(stringResource(R.string.settings_group_configuration))
        StyleGroupCard {
            StyleFormItem(position = GroupPosition.ONLY) {
                StyleTextField(
                    state = userState,
                    label = stringResource(R.string.field_campus_user),
                    leadingIcon = { FieldLeadingIcon(TabIcons.User) },
                    trailingIcon = { FieldClearIcon(userState) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                Spacer(Modifier.height(14.dp))
                StylePasswordField(
                    state = passwordState,
                    label = stringResource(R.string.field_campus_password),
                    leadingIcon = { FieldLeadingIcon(TabIcons.Lock) },
                    supportingText = stringResource(R.string.password_kept_hint),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next,
                    ),
                )
            }
        }

        StyleSectionHeader(stringResource(R.string.settings_group_advanced))
        StyleGroupCard {
            StyleFormItem(position = GroupPosition.FIRST) {
                StyleTextField(
                    state = fingerprintState,
                    label = stringResource(R.string.field_campus_fingerprint),
                    supportingText = stringResource(R.string.field_optional),
                    leadingIcon = { FieldLeadingIcon(TabIcons.Fingerprint) },
                    trailingIcon = { FieldClearIcon(fingerprintState) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                )
            }
            // 开关即改即生效，不必等「保存」：它不影响凭据，只影响何时去探测。
            StyleSwitchRow(
                title = stringResource(R.string.field_campus_wifi_only),
                summary = stringResource(R.string.field_campus_wifi_only_hint),
                checked = state.campusWifiOnly,
                onCheckedChange = viewModel::setCampusWifiOnly,
                position = GroupPosition.LAST,
            )
        }
    }
}

/**
 * 教务 / 电费 / 图书馆 / 校园网右下角纯图标悬浮保存按钮：
 * - Miuix：原生 `FloatingActionButton`，显式设置 `Icon(tint = MiuixTheme.colorScheme.onPrimary)`；
 * - MD3E：`MaterialTheme.motionScheme.fastSpatialSpec()` 驱动进场、脉冲与圆角形变，
 *   `MaterialTheme.motionScheme.fastEffectsSpec()` 驱动容器与内容颜色过渡（无过冲）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SaveFab(
    saved: Boolean,
    onSavedShown: () -> Unit,
    onSave: () -> Unit,
) {
    val motionEnabled = animationsEnabled()
    var tapCount by remember { mutableIntStateOf(0) }
    val latestSaved by rememberUpdatedState(saved)
    val latestOnSavedShown by rememberUpdatedState(onSavedShown)

    // 离页时若仍处在「已保存」短暂态，先消费掉避免切入另一个二级页时误闪完成图标。
    DisposableEffect(Unit) {
        onDispose { if (latestSaved) latestOnSavedShown() }
    }

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            LaunchedEffect(saved, tapCount) {
                if (!saved) return@LaunchedEffect
                delay(1800)
                latestOnSavedShown()
            }
            MiuixFloatingActionButton(
                onClick = {
                    tapCount++
                    onSave()
                },
            ) {
                MiuixIcon(
                    imageVector = if (saved) TabIcons.Check else TabIcons.Save,
                    contentDescription = stringResource(if (saved) R.string.save_done else R.string.action_save),
                    tint = MiuixTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        UiStyle.M3E -> {
            val spatialFloatSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
            val spatialDpSpec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
            val effectsColorSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
            val effectsFloatSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

            val enter = remember { Animatable(if (motionEnabled) 0f else 1f) }
            val pulse = remember { Animatable(1f) }

            LaunchedEffect(motionEnabled) {
                if (motionEnabled) enter.animateTo(1f, spatialFloatSpec) else enter.snapTo(1f)
            }
            LaunchedEffect(saved, tapCount) {
                if (!saved) return@LaunchedEffect
                if (motionEnabled) {
                    pulse.animateTo(1.08f, spatialFloatSpec)
                    pulse.animateTo(1f, spatialFloatSpec)
                } else {
                    pulse.snapTo(1f)
                }
                delay(1800)
                latestOnSavedShown()
            }

            val cornerRadius by animateDpAsState(
                targetValue = if (saved) 28.dp else 16.dp,
                animationSpec = if (motionEnabled) spatialDpSpec else snap(),
                label = "saveFabCorner",
            )
            val containerColor by animateColorAsState(
                targetValue = if (saved) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.primary
                },
                animationSpec = if (motionEnabled) effectsColorSpec else snap(),
                label = "saveFabContainer",
            )
            val contentColor by animateColorAsState(
                targetValue = if (saved) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onPrimary
                },
                animationSpec = if (motionEnabled) effectsColorSpec else snap(),
                label = "saveFabContent",
            )

            M3FloatingActionButton(
                onClick = {
                    tapCount++
                    onSave()
                },
                shape = RoundedCornerShape(cornerRadius),
                containerColor = containerColor,
                contentColor = contentColor,
                modifier = Modifier.graphicsLayer {
                    val e = enter.value
                    val s = (0.76f + 0.24f * e) * pulse.value
                    scaleX = s
                    scaleY = s
                    alpha = e.coerceIn(0f, 1f)
                },
            ) {
                AnimatedContent(
                    targetState = saved,
                    transitionSpec = {
                        if (motionEnabled) {
                            (fadeIn(effectsFloatSpec) + scaleIn(spatialFloatSpec, initialScale = 0.6f)) togetherWith
                                (fadeOut(effectsFloatSpec) + scaleOut(spatialFloatSpec, targetScale = 0.65f))
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    label = "saveFabIcon",
                ) { isSaved ->
                    Icon(
                        imageVector = if (isSaved) TabIcons.Check else TabIcons.Save,
                        contentDescription = stringResource(
                            if (isSaved) R.string.save_done else R.string.action_save,
                        ),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

/** 表单卡片内单项容器：在 Miuix 共享父 Card 内提供一致留白，在 MD3E 侧自动对齐 2dp 窄缝圆角。 */
@Composable
private fun StyleFormItem(
    position: GroupPosition = GroupPosition.ONLY,
    content: @Composable ColumnScope.() -> Unit,
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val topPad = if (position == GroupPosition.ONLY || position == GroupPosition.FIRST) 16.dp else 10.dp
            val bottomPad = if (position == GroupPosition.ONLY || position == GroupPosition.LAST) 16.dp else 10.dp
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = topPad, bottom = bottomPad),
                content = content,
            )
        }
        UiStyle.M3E -> {
            StyleGroupItem(position = position) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    content = content,
                )
            }
        }
    }
}

/**
 * 最小值约束的间隔输入框（基于 [TextFieldState]）。
 *
 * 键入过程中不做钳制，仅过滤非数字并提示下限；与本页凭据一起点击「保存」时钳制并回填实际生效值。
 */
@Composable
private fun IntervalField(
    state: TextFieldState,
    label: String,
    supporting: String,
    minimum: Int,
) {
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { raw ->
            val filtered = raw.filter { it.isDigit() }.take(4)
            if (filtered != raw) {
                state.setTextAndPlaceCursorAtEnd(filtered)
            }
        }
    }
    val parsed = state.text.toString().toIntOrNull()
    val invalid = parsed != null && parsed < minimum
    StyleTextField(
        state = state,
        label = label,
        errorText = if (invalid) {
            stringResource(R.string.interval_clamped, minimum, AppPreferences.INTERVAL_UNIT)
        } else {
            null
        },
        supportingText = supporting,
        leadingIcon = { FieldLeadingIcon(TabIcons.Clock) },
        trailingIcon = { FieldClearIcon(state) },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
        ),
    )
}

@Composable
private fun FieldLeadingIcon(
    icon: ImageVector,
    enabled: Boolean = true,
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixIcon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.disabledOnSurface
                },
                modifier = Modifier
                    .padding(start = 12.dp, end = 4.dp)
                    .size(20.dp),
            )
        }
        UiStyle.M3E -> {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                },
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun FieldAlertIcon(enabled: Boolean) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixIcon(
                imageVector = TabIcons.AlertCircle,
                contentDescription = null,
                tint = if (enabled) {
                    MiuixTheme.colorScheme.error
                } else {
                    MiuixTheme.colorScheme.disabledOnSurface
                },
                modifier = Modifier
                    .padding(end = 16.dp)
                    .size(22.dp),
            )
        }
        UiStyle.M3E -> {
            Icon(
                imageVector = TabIcons.AlertCircle,
                contentDescription = null,
                tint = if (enabled) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.38f)
                },
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun FieldClearIcon(
    state: TextFieldState,
    enabled: Boolean = true,
) {
    if (!enabled || state.text.isEmpty()) return
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixIconButton(
                onClick = { state.clearText() },
                modifier = Modifier.padding(end = 6.dp),
            ) {
                MiuixIcon(
                    imageVector = TabIcons.Clear,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        UiStyle.M3E -> {
            IconButton(onClick = { state.clearText() }) {
                Icon(
                    imageVector = TabIcons.Clear,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
