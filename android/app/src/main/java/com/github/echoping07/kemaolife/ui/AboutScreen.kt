package com.github.echoping07.kemaolife.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.BuildConfig
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.kit.StyleGroupCard
import com.github.echoping07.kemaolife.ui.kit.StyleListRow
import com.github.echoping07.kemaolife.ui.kit.StyleSwitchRow
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 公开的项目地址，不拼任何本机数据（P1 / P2）。 */
private const val WEBSITE_URL = "https://echoping07.github.io/kemaolife/"
private const val REPOSITORY_URL = "https://github.com/EchoPing07/kemaolife"
private const val LICENSE_URL = "$REPOSITORY_URL/blob/main/LICENSE"
internal const val RELEASES_URL = "$REPOSITORY_URL/releases"

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AboutScreen(
    state: AppState,
    viewModel: AppViewModel,
    onShowMessage: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val uiStyle = LocalUiStyle.current
    fun open(url: String) = openExternalLink(context, url, onFailed = onShowMessage)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (uiStyle) {
            UiStyle.MIUIX -> {
                Image(
                    painter = painterResource(R.drawable.ic_about_logo),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .size(104.dp)
                        .squircleClip(28.dp),
                )
                MiuixText(
                    text = "KeMao Life",
                    style = MiuixTheme.textStyles.title3,
                    color = MiuixTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 14.dp),
                )
                MiuixText(
                    text = stringResource(R.string.app_name),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 4.dp, bottom = 20.dp),
                )
            }
            UiStyle.M3E -> {
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .size(104.dp),
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_about_logo),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Text(
                    text = "KeMao Life",
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 14.dp),
                )
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 20.dp),
                )
            }
        }

        StyleGroupCard {
            StyleListRow(
                title = stringResource(R.string.about_version),
                summary = "${BuildConfig.VERSION_NAME} / ${BuildConfig.VERSION_CODE}",
                startAction = { AboutRowIcon(TabIcons.Version) },
                showArrow = false,
                position = GroupPosition.FIRST,
            )
            StyleListRow(
                title = stringResource(R.string.about_system),
                summary = "${Build.MANUFACTURER} ${Build.MODEL}\nAndroid ${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT}",
                startAction = { AboutRowIcon(TabIcons.Device) },
                showArrow = false,
                position = GroupPosition.LAST,
            )
        }

        StyleGroupCard {
            StyleListRow(
                title = stringResource(R.string.about_website),
                summary = stringResource(R.string.about_website_value),
                startAction = { AboutRowIcon(TabIcons.Website) },
                position = GroupPosition.FIRST,
                onClick = { open(WEBSITE_URL) },
            )
            StyleListRow(
                title = "GitHub",
                summary = "EchoPing07/kemaolife",
                startAction = { AboutRowIcon(TabIcons.Github) },
                position = GroupPosition.MIDDLE,
                onClick = { open(REPOSITORY_URL) },
            )
            StyleListRow(
                title = stringResource(R.string.about_license),
                summary = stringResource(R.string.about_license_value),
                startAction = { AboutRowIcon(TabIcons.License) },
                position = GroupPosition.LAST,
                onClick = { open(LICENSE_URL) },
            )
        }

        // 更新分组：手动检查更新 + 自动检查开关；发现新版本时安静提示。
        StyleGroupCard {
            val newVersion = state.availableUpdateVersion
            StyleListRow(
                title = stringResource(R.string.about_check_update),
                summary =
                    newVersion?.let {
                        stringResource(R.string.about_update_found_hint, it)
                    } ?: stringResource(R.string.about_check_update_hint),
                startAction = { AboutRowIcon(TabIcons.Refresh) },
                endActions = newVersion?.let { version ->
                    {
                        AboutVersionHint(version = version)
                    }
                },
                position = GroupPosition.FIRST,
                onClick = { viewModel.openUpdateCheck(useCacheFirst = false) },
            )
            StyleSwitchRow(
                title = stringResource(R.string.about_auto_check_update),
                summary = stringResource(R.string.about_auto_check_update_hint),
                startAction = { AboutRowIcon(TabIcons.Clock) },
                checked = state.autoUpdateCheckEnabled,
                onCheckedChange = viewModel::setAutoUpdateCheckEnabled,
                position = GroupPosition.LAST,
            )
        }
    }
}

@Composable
private fun AboutRowIcon(imageVector: ImageVector) {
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
private fun AboutVersionHint(version: String) {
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

/**
 * 外链共用一个入口：没有接收 ACTION_VIEW 的应用时通过 [onFailed] 交由宿主 SnackbarHost 提示。
 * LocalContext 通常是 Activity，非 Activity 上下文仍需补 NEW_TASK。
 */
internal fun openExternalLink(
    context: Context,
    url: String,
    onFailed: (String) -> Unit = {},
) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onFailed(context.getString(R.string.open_link_failed))
    }
}
