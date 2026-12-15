package com.github.echoping07.kemaolife.ui

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.TimetableExport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter

/**
 * 导出底部面板：确认文件名 / 数据时间后再落盘。
 *
 * 为什么不是「点一下就静默写到某个目录」：Android 10+ 没有通用可写公共目录
 * （分区存储），猜路径必然在某些机型上失败；用系统文件选择器（SAF）让用户
 * 自己选位置，既不需要任何存储权限，也不会把文件写进用户找不到的地方。
 *
 * 「分享到微信 / QQ」由用户在文件保存后用系统能力完成，
 * 应用内不再接一套分享面板（WakeUp 的导入链路本身就是从文件管理器 /
 * 聊天应用打开 CSV）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimetableExportSheet(state: TimetableExport, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { next -> !saving || next != SheetValue.Hidden },
    )

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(CSV_MIME_TYPE),
    ) { uri ->
        if (uri == null) {
            // 用户取消选择：留在面板里，让他能再点一次保存。
            saving = false
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            // 单次 IO 切线程直接流式写 UTF-8；NonCancellable 防止面板关闭 / 重建截断写盘中的文件。
            val ok = withContext(NonCancellable + Dispatchers.IO) {
                writeCsv(appContext, uri, state.csv)
            }
            saving = false
            // 保存结果用 Toast 而不是 snackbar：面板马上关闭，snackbar 会跟着消失。
            Toast.makeText(
                appContext,
                appContext.getString(if (ok) R.string.export_saved else R.string.export_failed),
                Toast.LENGTH_SHORT,
            ).show()
            if (ok && isActive) onDismiss()
        }
    }

    ExpressiveModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = sheetState,
    ) {
        ExpressiveSheetHeader(title = stringResource(R.string.export_title))
        Spacer(Modifier.height(16.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            // 顶部文件名卡 + 底部并排指标块，外角 28dp / 内缝 12dp + 3dp 留缝，呈 MD3 Expressive 分块质感。
            ExpressiveSheetGroupSurface(
                position = GroupPosition.FIRST,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                ) {
                    Text(
                        text = stringResource(R.string.export_filename),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = state.filename,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            GroupGap()

            // 数据时间必须展示：导出的不是实时数据，用户得知道这是哪次同步的课表。
            if (state.syncedAt.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    ExportMetricTile(
                        label = stringResource(R.string.export_lessons),
                        value = stringResource(R.string.export_lessons_value, state.lessonCount),
                        valueColor = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(
                            topStart = PageCorners.GroupInner,
                            topEnd = PageCorners.GroupInner,
                            bottomEnd = PageCorners.GroupInner,
                            bottomStart = PageCorners.Nested,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    ExportMetricTile(
                        label = stringResource(R.string.export_synced_at),
                        value = shortStamp(state.syncedAt),
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(
                            topStart = PageCorners.GroupInner,
                            topEnd = PageCorners.GroupInner,
                            bottomEnd = PageCorners.Nested,
                            bottomStart = PageCorners.GroupInner,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                ExportMetricTile(
                    label = stringResource(R.string.export_lessons),
                    value = stringResource(R.string.export_lessons_value, state.lessonCount),
                    valueColor = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(
                        topStart = PageCorners.GroupInner,
                        topEnd = PageCorners.GroupInner,
                        bottomEnd = PageCorners.Nested,
                        bottomStart = PageCorners.Nested,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.export_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                enabled = !saving,
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(ExpressiveSheetButtonHeight),
            ) {
                Text(
                    text = stringResource(android.R.string.cancel),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Button(
                enabled = !saving,
                onClick = {
                    saving = true
                    // 文件名由 Go 侧给出（带快照同步时间），UI 不自己拼。
                    picker.launch(state.filename)
                },
                shape = CircleShape,
                modifier = Modifier
                    .weight(1.4f)
                    .height(ExpressiveSheetButtonHeight),
            ) {
                if (saving) {
                    ExpressiveLoadingIndicator(
                        size = 18.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = stringResource(if (saving) R.string.export_saving else R.string.action_save),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ExportMetricTile(
    label: String,
    value: String,
    valueColor: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 流式写入 UTF-8 CSV 正文（避免额外复制一整份 ByteArray）。
 *
 * 优先用 `"wt"` 模式：部分 provider（尤其从模板复制来的文件）会保留旧内容尾部，
 * 截断模式才能保证导出的文件正好是这份课表。但并非所有 provider 都实现 `wt`
 * （会抛 IllegalArgumentException），所以退回普通的 `"w"` —— 宁可少截断，
 * 也不能让用户换个保存位置就失败。BOM 已由 Go 侧写进正文。
 */
private fun writeCsv(context: Context, uri: Uri, csv: String): Boolean {
    for (mode in listOf("wt", "w")) {
        try {
            val out = context.contentResolver.openOutputStream(uri, mode) ?: continue
            OutputStreamWriter(out, Charsets.UTF_8).buffered().use { writer ->
                writer.write(csv)
                writer.flush()
            }
            return true
        } catch (e: IllegalArgumentException) {
            // 该 provider 不支持这个模式：换下一个。
            continue
        } catch (e: Exception) {
            // 其它失败（空间不足 / 权限 / provider 异常）不再重试，直接回报失败。
            // 不读取 e.message 之外的内容：路径与 provider 细节不进 UI（P2）。
            return false
        }
    }
    return false
}

private const val CSV_MIME_TYPE = "text/csv"
