package com.github.echoping07.kemaolife.data

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import com.github.echoping07.kemaolife.R
import java.io.File

/**
 * 基于 Android 系统 [DownloadManager] 与 [FileProvider] 的安装包下载与拉起安装封装。
 *
 * 为什么落盘到 `getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)`：
 * Android 7~15 全版本零存储权限、无需 `WRITE_EXTERNAL_STORAGE`，且只通过 `file_paths.xml`
 * 暴露该目录给系统包安装器，不暴露任何凭据或课表快照。
 */
internal object UpdateDownloader {

    enum class Status { PENDING, RUNNING, PAUSED, SUCCESSFUL, FAILED, MISSING }

    data class DownloadSnapshot(
        val status: Status,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = 0L,
    )

    fun downloadsDir(context: Context): File? =
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)

    /** 检查是否允许调起系统包安装器（Android 8+ 需本应用「安装未知应用」权限）。 */
    fun canRequestPackageInstalls(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** 打开本应用的系统「安装未知应用」授权页（Android 8+）。 */
    fun openUnknownSourcesSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val intent =
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /** 查找已完整下载到本地的同版本 APK；若期望字节数已知则校验文件体积一致。 */
    fun findCompletedApk(
        context: Context,
        fileName: String,
        expectedSizeBytes: Long,
    ): File? {
        if (!UpdateCheck.isSafeApkFileName(fileName)) return null
        val dir = downloadsDir(context) ?: return null
        val file = File(dir, fileName)
        if (!file.isFile) return null
        val len = file.length()
        if (len <= 0L) return null
        if (expectedSizeBytes > 0L && len != expectedSizeBytes) return null
        return file
    }

    /** 清理下载目录下所有残留的旧 APK（发起新下载或应用升级完成后调用）。 */
    fun cleanDownloadedApks(context: Context, keepFileName: String? = null) {
        val dir = downloadsDir(context) ?: return
        val files = dir.listFiles() ?: return
        for (file in files) {
            if (file.isFile && file.name.endsWith(".apk") && file.name != keepFileName) {
                runCatching { file.delete() }
            }
        }
    }

    /** 通过系统 DownloadManager 开始下载可信 APK，返回下载任务 ID；失败返回 null。 */
    fun enqueue(
        context: Context,
        version: String,
        fileName: String,
        downloadUrl: String,
    ): Long? {
        if (!UpdateCheck.isTrustedDownloadUrl(downloadUrl, fileName)) return null
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return null
        val dir = downloadsDir(context) ?: return null

        // 清掉旧版本与同名的不完整残留，避免 DownloadManager 自动改名为 xxx-1.apk 导致定位偏差。
        cleanDownloadedApks(context, keepFileName = null)
        val target = File(dir, fileName)
        if (target.exists()) runCatching { target.delete() }

        return runCatching {
            val request =
                DownloadManager.Request(Uri.parse(downloadUrl))
                    .setTitle(context.getString(R.string.update_download_title, version))
                    .setDescription(fileName)
                    .setMimeType("application/vnd.android.package-archive")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
            manager.enqueue(request)
        }.getOrNull()
    }

    /** 查询指定系统下载任务的当前状态与进度。 */
    fun query(context: Context, downloadId: Long): DownloadSnapshot {
        if (downloadId <= 0L) return DownloadSnapshot(Status.MISSING)
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: return DownloadSnapshot(Status.MISSING)
        return runCatching {
            manager.query(DownloadManager.Query().setFilterById(downloadId))?.use { cursor ->
                if (!cursor.moveToFirst()) return@runCatching DownloadSnapshot(Status.MISSING)
                val statusCol = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val downloadedCol = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val totalCol = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                val rawStatus = if (statusCol >= 0) cursor.getInt(statusCol) else -1
                val downloaded = if (downloadedCol >= 0) cursor.getLong(downloadedCol).coerceAtLeast(0L) else 0L
                val total = if (totalCol >= 0) cursor.getLong(totalCol).coerceAtLeast(0L) else 0L
                val mapped = when (rawStatus) {
                    DownloadManager.STATUS_PENDING -> Status.PENDING
                    DownloadManager.STATUS_RUNNING -> Status.RUNNING
                    DownloadManager.STATUS_PAUSED -> Status.PAUSED
                    DownloadManager.STATUS_SUCCESSFUL -> Status.SUCCESSFUL
                    DownloadManager.STATUS_FAILED -> Status.FAILED
                    else -> Status.MISSING
                }
                DownloadSnapshot(mapped, downloaded, total)
            } ?: DownloadSnapshot(Status.MISSING)
        }.getOrDefault(DownloadSnapshot(Status.MISSING))
    }

    /** 通过 FileProvider 拉起系统包安装器进行覆盖安装。 */
    fun launchInstaller(context: Context, apkFile: File): Boolean {
        if (!apkFile.isFile || !UpdateCheck.isSafeApkFileName(apkFile.name)) return false
        return runCatching {
            val uri =
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile,
                )
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
