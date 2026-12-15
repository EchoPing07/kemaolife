package com.github.echoping07.kemaolife.ui

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.R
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
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val ACADEMIC_TAB_INDEX = 2

// 淘宝 / 拼多多官方品牌渐变色（与 res/drawable/ic_shortcut_*_bg.xml 保持一致，不走主题染色）。
private val TaobaoGradientColors = listOf(Color(0xFFFF8524), Color(0xFFFF4F00))
private val PinduoduoGradientColors = listOf(Color(0xFFF74E42), Color(0xFFD9261E))

private data class ServiceBadgeSpec(
    val text: String,
    val containerColor: Color,
    val contentColor: Color,
)

/**
 * Tab 3 · 服务核心门面（双风格独立实现，docs/安卓移动端ui重构.md §5.3）：
 * - 三分组：教务系统（课程成绩 / 空教室 / 十项全能）、图书馆系统（馆藏找书 / 馆藏借阅 / 个人书架）、快递身份码（淘宝 / 拼多多）；
 * - Miuix 侧：`SmallTitle + Card + ArrowPreference` + 40dp 饱和超椭圆图标底托 + `endActions` 摘要；
 * - MD3E 侧：组外标题 + 2dp 窄缝分组列表 + 按业务域统一异形（教务 `Cookie9Sided` / 图书馆 `Arch`）+ `*Emphasized` 摘要或语义胶囊；
 * - 快递身份码左右热区物理拆分：左侧主热区走 `PickupCode` 深链回退链，右侧独立 48×48dp「添加到桌面」`IconButton`，互不嵌套；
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
    val gradesEndText = gradesReport?.let { "GPA ${formatGpa(it.summary.gpa)}" }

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
    val tenSkillsEndText = tenSkillsReport?.let {
        val totalModules = if (it.summary.moduleCount > 0) it.summary.moduleCount else 5
        "${it.summary.metCount}/$totalModules"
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
    val shelvesEndText = shelvesReport?.takeIf { it.shelfCount > 0 }?.let { "${it.shelfCount} 个" }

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
                // 分组 1：教务系统
                item(key = "miuix_edu_group", contentType = "group") {
                    val eduBg = MiuixTheme.colorScheme.primary
                    val eduFg = MiuixTheme.colorScheme.onPrimary
                    SmallTitle(text = "教务系统")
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
                            endActions = {
                                if (!gradesEndText.isNullOrBlank()) {
                                    MiuixEndSummaryText(text = gradesEndText)
                                }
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
                            endActions = {
                                if (!tenSkillsEndText.isNullOrBlank()) {
                                    MiuixEndSummaryText(text = tenSkillsEndText)
                                }
                            },
                            onClick = onOpenTenSkills,
                        )
                    }
                }

                // 分组 2：图书馆系统（三独立入口）
                item(key = "miuix_lib_group", contentType = "group") {
                    val libBg = semantic.info
                    val libFg = semantic.onInfo
                    SmallTitle(text = "图书馆系统")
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
                            endActions = {
                                if (!shelvesEndText.isNullOrBlank()) {
                                    MiuixEndSummaryText(text = shelvesEndText)
                                }
                            },
                            onClick = onOpenLibraryShelves,
                        )
                    }
                }

                // 分组 3：快递身份码（自定义物理拆分热区行，避免整行点击与尾按钮事件冲突）
                item(key = "miuix_pickup_group", contentType = "group") {
                    SmallTitle(text = "快递身份码")
                    MiuixCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        MiuixPickupSplitRow(
                            title = taobaoFullTitle,
                            subtitle = pickupHint,
                            iconRes = R.drawable.ic_shortcut_taobao_fg,
                            gradientColors = TaobaoGradientColors,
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
                            iconRes = R.drawable.ic_shortcut_pinduoduo_fg,
                            gradientColors = PinduoduoGradientColors,
                            onOpen = { openPickupCode(context, PickupDestination.PINDUODUO, pddShortTitle) },
                            onPinShortcut = { pinPickupShortcut(context, PickupDestination.PINDUODUO) },
                        )
                    }
                }
            }

            UiStyle.M3E -> {
                // 分组 1：教务系统（3 项统一 MaterialShapes.Cookie9Sided + primaryContainer）
                item(key = "m3e_edu_group", contentType = "group") {
                    val eduShape = MaterialShapes.Cookie9Sided.toShape()
                    StyleSectionHeader(title = "教务系统")
                    StyleGroupCard {
                        M3EServiceRow(
                            title = stringResource(R.string.academic_grades_title),
                            summary = gradesSummary,
                            icon = TabIcons.Award,
                            iconShape = eduShape,
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            position = GroupPosition.FIRST,
                            endContent = gradesEndText?.let { text ->
                                { M3EEndEmphasizedText(text = text) }
                            },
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
                            endContent = tenSkillsEndText?.let { text ->
                                { M3EEndEmphasizedText(text = text) }
                            },
                            onClick = onOpenTenSkills,
                        )
                    }
                }

                // 分组 2：图书馆系统（3 项统一 MaterialShapes.Arch + secondaryContainer）
                item(key = "m3e_lib_group", contentType = "group") {
                    val libShape = MaterialShapes.Arch.toShape()
                    StyleSectionHeader(title = "图书馆系统")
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
                            endContent = shelvesEndText?.let { text ->
                                { M3EEndEmphasizedText(text = text) }
                            },
                            onClick = onOpenLibraryShelves,
                        )
                    }
                }

                // 分组 3：快递身份码（左右热区物理拆分，互不嵌套或双触发）
                item(key = "m3e_pickup_group", contentType = "group") {
                    StyleSectionHeader(title = "快递身份码")
                    StyleGroupCard {
                        M3EPickupSplitRow(
                            title = taobaoFullTitle,
                            subtitle = pickupHint,
                            iconRes = R.drawable.ic_shortcut_taobao_fg,
                            gradientColors = TaobaoGradientColors,
                            position = GroupPosition.FIRST,
                            onOpen = { openPickupCode(context, PickupDestination.TAOBAO, taobaoShortTitle) },
                            onPinShortcut = { pinPickupShortcut(context, PickupDestination.TAOBAO) },
                        )
                        M3EPickupSplitRow(
                            title = pddFullTitle,
                            subtitle = pickupHint,
                            iconRes = R.drawable.ic_shortcut_pinduoduo_fg,
                            gradientColors = PinduoduoGradientColors,
                            position = GroupPosition.LAST,
                            onOpen = { openPickupCode(context, PickupDestination.PINDUODUO, pddShortTitle) },
                            onPinShortcut = { pinPickupShortcut(context, PickupDestination.PINDUODUO) },
                        )
                    }
                }
            }
        }
    }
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
private fun MiuixEndSummaryText(text: String) {
    MiuixText(
        text = text,
        style = MiuixTheme.textStyles.footnote1,
        fontWeight = FontWeight.Medium,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun MiuixPickupSplitRow(
    title: String,
    subtitle: String,
    @DrawableRes iconRes: Int,
    gradientColors: List<Color>,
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
                    .squircleClip(cornerRadius = 12.dp)
                    .background(Brush.linearGradient(gradientColors)),
                contentAlignment = Alignment.Center,
            ) {
                MiuixIcon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.fillMaxSize(),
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3EEndEmphasizedText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLargeEmphasized,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun M3EPickupSplitRow(
    title: String,
    subtitle: String,
    @DrawableRes iconRes: Int,
    gradientColors: List<Color>,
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
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(gradientColors)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.fillMaxSize(),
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

internal fun formatGpa(value: Double): String = String.format(Locale.US, "%.2f", value)
