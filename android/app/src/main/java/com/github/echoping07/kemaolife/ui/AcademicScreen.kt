package com.github.echoping07.kemaolife.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.NfcTagRecord
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.kit.LocalTabReselectEvent
import com.github.echoping07.kemaolife.ui.kit.StyleGroupCard
import com.github.echoping07.kemaolife.ui.kit.StyleGroupItem
import com.github.echoping07.kemaolife.ui.kit.StyleLazyScaffold
import com.github.echoping07.kemaolife.ui.kit.StyleSectionHeader
import com.github.echoping07.kemaolife.ui.theme.LocalAppSemanticColors
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val ACADEMIC_TAB_INDEX = 2

private data class ServiceBadgeSpec(
    val text: String,
    val containerColor: Color,
    val contentColor: Color,
)

/**
 * Tab 3 · 服务核心门面（双风格独立实现）：
 * - 四分组：教务（课程成绩 / 空教室 / 十项全能）、图书馆（馆藏找书 / 馆藏借阅 / 个人书架）、
 *   快递取件（淘宝 / 拼多多）、NFC（已保存碰一碰标签平铺 + 底部「添加 NFC 标签」）；
 * - Miuix 侧：`SmallTitle + Card + ArrowPreference` + 40dp 饱和超椭圆图标底托；
 * - MD3E 侧：组外标题 + 2dp 窄缝分组列表 + 按业务域统一异形
 *   （教务 `Cookie9Sided` / 图书馆 `Arch` / 快递取件 `Clover4Leaf` / NFC `Slanted` + `secondaryContainer`）；
 * - 快递取件与 NFC 条目左右热区物理拆分：左侧主热区直接触发，右侧独立 48×48dp 操作按钮互不嵌套；
 * - 响应 `LocalTabReselectEvent` 平滑滚回列表顶部。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AcademicScreen(
    state: AppState,
    viewModel: AppViewModel,
    onOpenGrades: () -> Unit,
    onOpenClassroom: () -> Unit,
    onOpenTenSkills: () -> Unit,
    onOpenLibrarySearch: () -> Unit,
    onOpenLibraryLoans: () -> Unit,
    onOpenLibraryShelves: () -> Unit,
    bottomContentPadding: Dp = PageBottomPadding,
    onShowMessage: (String) -> Unit = {},
) {
    LaunchedEffect(Unit) { viewModel.onEnterAcademic() }

    val listState = rememberLazyListState()
    val reselectEvent = LocalTabReselectEvent.current
    LaunchedEffect(reselectEvent.sequence) {
        if (reselectEvent.sequence > 0L && reselectEvent.tabIndex == ACADEMIC_TAB_INDEX) {
            listState.animateScrollToItem(0)
        }
    }

    val context = LocalContext.current
    val uiStyle = LocalUiStyle.current
    val semantic = LocalAppSemanticColors.current
    val nfcTags by viewModel.nfcTags.collectAsStateWithLifecycle()

    var showAddNfcSheet by remember { mutableStateOf(false) }
    var managingNfcTag by remember { mutableStateOf<NfcTagRecord?>(null) }

    val onTriggerNfc: (NfcTagRecord) -> Unit = { record ->
        if (!triggerNfcTag(context, record)) {
            onShowMessage(context.getString(R.string.nfc_trigger_failed, record.name))
        }
    }
    val onPinNfc: (NfcTagRecord) -> Unit = { record ->
        pinNfcShortcut(context, record, onFeedback = onShowMessage)
    }

    val missingEduCreds =
        state.credentials.studentId.isBlank() || state.credentials.eduPassword.isBlank()
    val missingLibraryCreds =
        state.credentials.libraryUser.isBlank() || state.credentials.libraryPassword.isBlank()

    val gradesReport = state.grades
    val gradesSummary = when {
        gradesReport != null -> stringResource(
            R.string.academic_grades_summary_inline,
            formatGpa(gradesReport.summary.gpa),
            formatNumber(gradesReport.summary.totalCredits),
            gradesReport.summary.courseCount,
        )
        missingEduCreds -> stringResource(R.string.academic_grades_missing_account)
        else -> stringResource(R.string.academic_grades_subtitle)
    }

    val classroomSummary = if (missingEduCreds) {
        stringResource(R.string.academic_grades_missing_account)
    } else {
        stringResource(R.string.academic_classroom_subtitle)
    }

    val tenSkillsReport = state.tenSkills
    val tenSkillsSummary = when {
        tenSkillsReport != null -> {
            val totalModules = if (tenSkillsReport.summary.moduleCount > 0) tenSkillsReport.summary.moduleCount else 5
            stringResource(
                R.string.academic_tenskills_summary_inline,
                formatTenSkillsScore(tenSkillsReport.summary.totalScore),
                tenSkillsReport.summary.metCount,
                totalModules,
            )
        }
        missingEduCreds -> stringResource(R.string.academic_grades_missing_account)
        else -> stringResource(R.string.academic_tenskills_subtitle)
    }

    val loansReport = state.libraryLoans
    val overdueCount = loansReport?.loans?.count { it.overdue } ?: 0
    val dueSoonCount = loansReport?.loans?.count {
        !it.overdue && (it.daysRemaining ?: Int.MAX_VALUE) in 0..3
    } ?: 0
    val loansSummary = when {
        loansReport != null -> buildString {
            append(stringResource(R.string.library_loans_current_count, loansReport.loanCount))
            if (overdueCount > 0) {
                append(" · 逾期 $overdueCount 本")
            } else if (dueSoonCount > 0) {
                append(" · 临期 $dueSoonCount 本")
            } else if (loansReport.historyCount > 0) {
                append(" · ")
                append(stringResource(R.string.library_loans_history_count, loansReport.historyCount))
            }
        }
        missingLibraryCreds -> "需先在「设置 → 图书馆」配置账号与密码"
        else -> "查看当前在借、续借与借阅历史"
    }
    val loansBadge: ServiceBadgeSpec? = when {
        loansReport == null -> null
        overdueCount > 0 -> ServiceBadgeSpec(
            text = "逾期 $overdueCount",
            containerColor = semantic.errorContainer,
            contentColor = semantic.onErrorContainer,
        )
        dueSoonCount > 0 -> ServiceBadgeSpec(
            text = "临期 $dueSoonCount",
            containerColor = semantic.warningContainer,
            contentColor = semantic.onWarningContainer,
        )
        loansReport.loanCount > 0 -> ServiceBadgeSpec(
            text = "${loansReport.loanCount} 本",
            containerColor = semantic.infoContainer,
            contentColor = semantic.onInfoContainer,
        )
        else -> null
    }

    val shelvesReport = state.libraryShelves
    val shelvesTotalBooks = shelvesReport?.shelves?.sumOf { it.bookCount } ?: 0
    val shelvesSummary = when {
        shelvesReport != null -> {
            if (shelvesReport.shelfCount > 0) {
                "共 ${shelvesReport.shelfCount} 个书架 · 收藏 $shelvesTotalBooks 本"
            } else {
                "暂无个人书架，点击管理收藏"
            }
        }
        missingLibraryCreds -> "需先在「设置 → 图书馆」配置账号与密码"
        else -> "管理个人收藏书架与架内书目"
    }

    val taobaoFullTitle = stringResource(R.string.shortcut_pickup_taobao_label)
    val taobaoShortTitle = stringResource(R.string.pickup_taobao)
    val pddFullTitle = stringResource(R.string.shortcut_pickup_pinduoduo_label)
    val pddShortTitle = stringResource(R.string.pickup_pinduoduo)
    val pickupHint = stringResource(R.string.pickup_hint)

    StyleLazyScaffold(
        title = stringResource(R.string.tab_academic),
        listState = listState,
        bottomContentPadding = bottomContentPadding,
        modifier = Modifier.fillMaxSize(),
    ) {
        when (uiStyle) {
            UiStyle.MIUIX -> {
                // 分组 1：教务
                item(key = "miuix_edu_group", contentType = "group") {
                    val eduBg = MiuixTheme.colorScheme.primary
                    val eduFg = MiuixTheme.colorScheme.onPrimary
                    SmallTitle(text = "教务")
                    MiuixCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        ArrowPreference(
                            title = stringResource(R.string.academic_grades_title),
                            summary = gradesSummary,
                            startAction = {
                                MiuixServiceIconBadge(
                                    icon = TabIcons.Award,
                                    containerColor = eduBg,
                                    contentColor = eduFg,
                                )
                            },
                            onClick = onOpenGrades,
                        )
                        ArrowPreference(
                            title = stringResource(R.string.academic_classroom_title),
                            summary = classroomSummary,
                            startAction = {
                                MiuixServiceIconBadge(
                                    icon = TabIcons.Building,
                                    containerColor = eduBg,
                                    contentColor = eduFg,
                                )
                            },
                            onClick = onOpenClassroom,
                        )
                        ArrowPreference(
                            title = stringResource(R.string.academic_tenskills_title),
                            summary = tenSkillsSummary,
                            startAction = {
                                MiuixServiceIconBadge(
                                    icon = TabIcons.Trophy,
                                    containerColor = eduBg,
                                    contentColor = eduFg,
                                )
                            },
                            onClick = onOpenTenSkills,
                        )
                    }
                }

                // 分组 2：图书馆（三独立入口）
                item(key = "miuix_lib_group", contentType = "group") {
                    val libBg = semantic.info
                    val libFg = semantic.onInfo
                    SmallTitle(text = "图书馆")
                    MiuixCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        ArrowPreference(
                            title = "馆藏找书",
                            summary = "公开实时检索馆藏图书与可借复本",
                            startAction = {
                                MiuixServiceIconBadge(
                                    icon = TabIcons.Search,
                                    containerColor = libBg,
                                    contentColor = libFg,
                                )
                            },
                            onClick = onOpenLibrarySearch,
                        )
                        ArrowPreference(
                            title = "馆藏借阅",
                            summary = loansSummary,
                            startAction = {
                                MiuixServiceIconBadge(
                                    icon = TabIcons.Bookmark,
                                    containerColor = libBg,
                                    contentColor = libFg,
                                )
                            },
                            endActions = {
                                loansBadge?.let { badge ->
                                    LibraryStatusBadge(
                                        text = badge.text,
                                        containerColor = badge.containerColor,
                                        contentColor = badge.contentColor,
                                    )
                                }
                            },
                            onClick = onOpenLibraryLoans,
                        )
                        ArrowPreference(
                            title = "个人书架",
                            summary = shelvesSummary,
                            startAction = {
                                MiuixServiceIconBadge(
                                    icon = TabIcons.Books,
                                    containerColor = libBg,
                                    contentColor = libFg,
                                )
                            },
                            onClick = onOpenLibraryShelves,
                        )
                    }
                }

                // 分组 3：快递取件（自定义物理拆分热区行，图标底托与教务保持同主题主色）
                item(key = "miuix_pickup_group", contentType = "group") {
                    val pickupBg = MiuixTheme.colorScheme.primary
                    val pickupFg = MiuixTheme.colorScheme.onPrimary
                    SmallTitle(text = "快递取件")
                    MiuixCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        MiuixPickupSplitRow(
                            title = taobaoFullTitle,
                            subtitle = pickupHint,
                            icon = TabIcons.BrandTaobao,
                            containerColor = pickupBg,
                            contentColor = pickupFg,
                            onOpen = { openPickupCode(context, PickupDestination.TAOBAO, taobaoShortTitle) },
                            onPinShortcut = { pinPickupShortcut(context, PickupDestination.TAOBAO) },
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(0.5.dp)
                                .background(MiuixTheme.colorScheme.dividerLine),
                        )
                        MiuixPickupSplitRow(
                            title = pddFullTitle,
                            subtitle = pickupHint,
                            icon = TabIcons.BrandPinduoduo,
                            containerColor = pickupBg,
                            contentColor = pickupFg,
                            onOpen = { openPickupCode(context, PickupDestination.PINDUODUO, pddShortTitle) },
                            onPinShortcut = { pinPickupShortcut(context, PickupDestination.PINDUODUO) },
                        )
                    }
                }

                // 分组 4：NFC（已保存条目直接平铺 + 组内底部固定「添加 NFC 标签」；应用内严格跟随主题色，不随机取色）
                item(key = "miuix_nfc_group", contentType = "group") {
                    val nfcBg = MiuixTheme.colorScheme.primary
                    val nfcFg = MiuixTheme.colorScheme.onPrimary
                    val addBg = MiuixTheme.colorScheme.secondaryContainer
                    val addFg = MiuixTheme.colorScheme.primary
                    SmallTitle(text = stringResource(R.string.nfc_group_title))
                    MiuixCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        nfcTags.forEach { record ->
                            MiuixNfcSplitRow(
                                title = record.name,
                                subtitle = formatNfcSubtitle(record),
                                icon = NfcIconCatalog.imageVectorFor(record.iconKey),
                                containerColor = nfcBg,
                                contentColor = nfcFg,
                                onTrigger = { onTriggerNfc(record) },
                                onManage = { managingNfcTag = record },
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .height(0.5.dp)
                                    .background(MiuixTheme.colorScheme.dividerLine),
                            )
                        }
                        ArrowPreference(
                            title = stringResource(R.string.nfc_add_tag),
                            summary = if (nfcTags.isEmpty()) {
                                stringResource(R.string.nfc_add_tag_empty_subtitle)
                            } else {
                                stringResource(R.string.nfc_add_tag_subtitle)
                            },
                            startAction = {
                                MiuixServiceIconBadge(
                                    icon = TabIcons.Plus,
                                    containerColor = addBg,
                                    contentColor = addFg,
                                )
                            },
                            onClick = { showAddNfcSheet = true },
                        )
                    }
                }
            }

            UiStyle.M3E -> {
                // 分组 1：教务（3 项统一 MaterialShapes.Cookie9Sided + primaryContainer）
                item(key = "m3e_edu_group", contentType = "group") {
                    val eduShape = MaterialShapes.Cookie9Sided.toShape()
                    StyleSectionHeader(title = "教务")
                    StyleGroupCard {
                        M3EServiceRow(
                            title = stringResource(R.string.academic_grades_title),
                            summary = gradesSummary,
                            icon = TabIcons.Award,
                            iconShape = eduShape,
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            position = GroupPosition.FIRST,
                            onClick = onOpenGrades,
                        )
                        M3EServiceRow(
                            title = stringResource(R.string.academic_classroom_title),
                            summary = classroomSummary,
                            icon = TabIcons.Building,
                            iconShape = eduShape,
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            position = GroupPosition.MIDDLE,
                            onClick = onOpenClassroom,
                        )
                        M3EServiceRow(
                            title = stringResource(R.string.academic_tenskills_title),
                            summary = tenSkillsSummary,
                            icon = TabIcons.Trophy,
                            iconShape = eduShape,
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            position = GroupPosition.LAST,
                            onClick = onOpenTenSkills,
                        )
                    }
                }

                // 分组 2：图书馆（3 项统一 MaterialShapes.Arch + secondaryContainer）
                item(key = "m3e_lib_group", contentType = "group") {
                    val libShape = MaterialShapes.Arch.toShape()
                    StyleSectionHeader(title = "图书馆")
                    StyleGroupCard {
                        M3EServiceRow(
                            title = "馆藏找书",
                            summary = "公开实时检索馆藏图书与可借复本",
                            icon = TabIcons.Search,
                            iconShape = libShape,
                            iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            iconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            position = GroupPosition.FIRST,
                            onClick = onOpenLibrarySearch,
                        )
                        M3EServiceRow(
                            title = "馆藏借阅",
                            summary = loansSummary,
                            icon = TabIcons.Bookmark,
                            iconShape = libShape,
                            iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            iconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            position = GroupPosition.MIDDLE,
                            endContent = loansBadge?.let { badge ->
                                {
                                    LibraryStatusBadge(
                                        text = badge.text,
                                        containerColor = badge.containerColor,
                                        contentColor = badge.contentColor,
                                    )
                                }
                            },
                            onClick = onOpenLibraryLoans,
                        )
                        M3EServiceRow(
                            title = "个人书架",
                            summary = shelvesSummary,
                            icon = TabIcons.Books,
                            iconShape = libShape,
                            iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            iconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            position = GroupPosition.LAST,
                            onClick = onOpenLibraryShelves,
                        )
                    }
                }

                // 分组 3：快递取件（2 项统一 MaterialShapes.Clover4Leaf + primaryContainer，与教务同主题色系，左右热区物理拆分）
                item(key = "m3e_pickup_group", contentType = "group") {
                    val pickupShape = MaterialShapes.Clover4Leaf.toShape()
                    StyleSectionHeader(title = "快递取件")
                    StyleGroupCard {
                        M3EPickupSplitRow(
                            title = taobaoFullTitle,
                            subtitle = pickupHint,
                            icon = TabIcons.BrandTaobao,
                            iconShape = pickupShape,
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            position = GroupPosition.FIRST,
                            onOpen = { openPickupCode(context, PickupDestination.TAOBAO, taobaoShortTitle) },
                            onPinShortcut = { pinPickupShortcut(context, PickupDestination.TAOBAO) },
                        )
                        M3EPickupSplitRow(
                            title = pddFullTitle,
                            subtitle = pickupHint,
                            icon = TabIcons.BrandPinduoduo,
                            iconShape = pickupShape,
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            position = GroupPosition.LAST,
                            onOpen = { openPickupCode(context, PickupDestination.PINDUODUO, pddShortTitle) },
                            onPinShortcut = { pinPickupShortcut(context, PickupDestination.PINDUODUO) },
                        )
                    }
                }

                // 分组 4：NFC（统一 MaterialShapes.Slanted + secondaryContainer，与教务/图书馆/快递形成 primary/secondary 同色系交替）
                item(key = "m3e_nfc_group", contentType = "group") {
                    val nfcShape = MaterialShapes.Slanted.toShape()
                    val nfcContainer = MaterialTheme.colorScheme.secondaryContainer
                    val nfcContent = MaterialTheme.colorScheme.onSecondaryContainer
                    StyleSectionHeader(title = stringResource(R.string.nfc_group_title))
                    StyleGroupCard {
                        nfcTags.forEachIndexed { index, record ->
                            M3ENfcSplitRow(
                                title = record.name,
                                subtitle = formatNfcSubtitle(record),
                                icon = NfcIconCatalog.imageVectorFor(record.iconKey),
                                iconShape = nfcShape,
                                iconContainerColor = nfcContainer,
                                iconContentColor = nfcContent,
                                position = if (index == 0) GroupPosition.FIRST else GroupPosition.MIDDLE,
                                onTrigger = { onTriggerNfc(record) },
                                onManage = { managingNfcTag = record },
                            )
                        }
                        M3EServiceRow(
                            title = stringResource(R.string.nfc_add_tag),
                            summary = if (nfcTags.isEmpty()) {
                                stringResource(R.string.nfc_add_tag_empty_subtitle)
                            } else {
                                stringResource(R.string.nfc_add_tag_subtitle)
                            },
                            icon = TabIcons.Plus,
                            iconShape = nfcShape,
                            iconContainerColor = nfcContainer,
                            iconContentColor = nfcContent,
                            position = if (nfcTags.isEmpty()) GroupPosition.ONLY else GroupPosition.LAST,
                            onClick = { showAddNfcSheet = true },
                        )
                    }
                }
            }
        }
    }

    NfcAddTagSheet(
        show = showAddNfcSheet,
        onDismissRequest = { showAddNfcSheet = false },
        onSave = { name, parsed, iconKey ->
            val saved = viewModel.addNfcTag(name = name, parsed = parsed, iconKey = iconKey)
            onShowMessage(context.getString(R.string.nfc_saved, saved.name))
        },
    )

    NfcManageTagSheet(
        show = managingNfcTag != null,
        record = managingNfcTag,
        existingStartColors = nfcTags.map { it.shortcutColorStart },
        onDismissRequest = { managingNfcTag = null },
        onSaveEdit = { id, name, iconKey, colorStart, colorEnd ->
            val updated = viewModel.updateNfcTag(
                id = id,
                name = name,
                iconKey = iconKey,
                shortcutColorStart = colorStart,
                shortcutColorEnd = colorEnd,
            )
            if (updated != null) {
                onShowMessage(context.getString(R.string.nfc_updated, updated.name))
            }
            updated
        },
        onPinShortcut = onPinNfc,
        onDelete = { record ->
            viewModel.deleteNfcTag(record.id)
            onShowMessage(context.getString(R.string.nfc_deleted, record.name))
        },
        onCopyContent = { text ->
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText("nfc_uri", text))
            onShowMessage(context.getString(R.string.nfc_copied))
        },
    )
}

@Composable
private fun MiuixServiceIconBadge(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
) {
    Box(
        modifier = Modifier
            .padding(end = 14.dp)
            .size(40.dp)
            .squircleBackground(color = containerColor, cornerRadius = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        MiuixIcon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
private fun MiuixPickupSplitRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onOpen: () -> Unit,
    onPinShortcut: () -> Unit,
) {
    // 物理拆分左右热区：外层 Row 不挂载 clickable，防止触发右侧「添加到桌面」时双触发左侧深链跳转。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onOpen)
                .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .squircleBackground(color = containerColor, cornerRadius = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                MiuixIcon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                MiuixText(
                    text = title,
                    style = MiuixTheme.textStyles.headline2,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                MiuixText(
                    text = subtitle,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        MiuixIconButton(
            onClick = onPinShortcut,
            modifier = Modifier.size(48.dp),
        ) {
            MiuixIcon(
                imageVector = TabIcons.LayoutGridAdd,
                contentDescription = stringResource(R.string.pickup_add_to_home),
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun M3EServiceRow(
    title: String,
    summary: String,
    icon: ImageVector,
    iconShape: Shape,
    iconContainerColor: Color,
    iconContentColor: Color,
    position: GroupPosition,
    endContent: (@Composable RowScope.() -> Unit)? = null,
    onClick: () -> Unit,
) {
    StyleGroupItem(
        position = position,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(iconShape)
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconContentColor,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (endContent != null) {
                Spacer(Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    content = endContent,
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = TabIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun M3EPickupSplitRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconShape: Shape,
    iconContainerColor: Color,
    iconContentColor: Color,
    position: GroupPosition,
    onOpen: () -> Unit,
    onPinShortcut: () -> Unit,
) {
    // 物理拆分左右热区：StyleGroupItem 不传 onClick，左侧主热区与右侧 48×48dp 独立 IconButton 互为兄弟节点。
    StyleGroupItem(
        position = position,
        onClick = null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpen)
                    .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(iconShape)
                        .background(iconContainerColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconContentColor,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            IconButton(
                onClick = onPinShortcut,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = TabIcons.LayoutGridAdd,
                    contentDescription = stringResource(R.string.pickup_add_to_home),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun MiuixNfcSplitRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onTrigger: () -> Unit,
    onManage: () -> Unit,
) {
    // 物理拆分左右热区：左侧点击直接触发，右侧独立 48×48dp「更多」按钮负责管理与添加桌面快捷方式。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onTrigger)
                .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .squircleBackground(color = containerColor, cornerRadius = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                MiuixIcon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                MiuixText(
                    text = title,
                    style = MiuixTheme.textStyles.headline2,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                MiuixText(
                    text = subtitle,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        MiuixIconButton(
            onClick = onManage,
            modifier = Modifier.size(48.dp),
        ) {
            MiuixIcon(
                imageVector = TabIcons.DotsVertical,
                contentDescription = stringResource(R.string.nfc_manage_tag),
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun M3ENfcSplitRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconShape: Shape,
    iconContainerColor: Color,
    iconContentColor: Color,
    position: GroupPosition,
    onTrigger: () -> Unit,
    onManage: () -> Unit,
) {
    StyleGroupItem(
        position = position,
        onClick = null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onTrigger)
                    .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(iconShape)
                        .background(iconContainerColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconContentColor,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            IconButton(
                onClick = onManage,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = TabIcons.DotsVertical,
                    contentDescription = stringResource(R.string.nfc_manage_tag),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

internal fun formatGpa(value: Double): String = String.format(Locale.US, "%.2f", value)
