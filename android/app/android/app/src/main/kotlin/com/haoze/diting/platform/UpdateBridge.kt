package com.haoze.diting.platform

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.io.File

class UpdateBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {

    companion object {
        const val CHANNEL = "com.haoze.diting/update"

        private const val UPDATE_DIR = "app-update"

    }

    private val context: Activity get() = activity
    private var channel: MethodChannel? = null

    @Volatile
    private var downloading = false

    fun register(messenger: BinaryMessenger) {
        val methodChannel = MethodChannel(messenger, CHANNEL)
        channel = methodChannel
        methodChannel.setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "download" -> download(call, result)
            "install" -> install(call, result)
            else -> result.notImplemented()
        }
    }

    private fun download(call: MethodCall, result: MethodChannel.Result) {
        val url = call.argument<String>("url")?.trim().orEmpty()
        val version = call.argument<String>("version")?.trim().orEmpty()
        if (url.isEmpty()) {
            ChannelResults.error(result, "invalid_url", "下载地址为空")
            return
        }
        if (downloading) {
            ChannelResults.error(result, "busy", "另一个更新正在下载")
            return
        }
        downloading = true
        val dir = File(context.filesDir, UPDATE_DIR)
        val safeVersion = version.ifEmpty { "latest" }.replace(Regex("[^0-9A-Za-z._-]"), "_")

        Thread {
            try {
                val finalFile = UpdateApkDownloader.download(
                    url, dir, "update-$safeVersion.apk", ::emitProgress,
                )
                downloading = false
                activity.runOnUiThread { result.success(finalFile.absolutePath) }
            } catch (error: Exception) {
                failDownload(result, "下载更新失败：${error.message ?: error.javaClass.simpleName}")
            }
        }.start()
    }

    private fun failDownload(result: MethodChannel.Result, message: String) {
        downloading = false
        activity.runOnUiThread { ChannelResults.error(result, "download_failed", message) }
    }

    private fun emitProgress(downloaded: Long, total: Long) {
        activity.runOnUiThread {
            channel?.invokeMethod(
                "progress",
                mapOf("downloaded" to downloaded, "total" to total),
            )
        }
    }

    private fun install(call: MethodCall, result: MethodChannel.Result) {
        val path = call.argument<String>("path")?.trim().orEmpty()
        if (path.isEmpty()) {
            ChannelResults.error(result, "invalid_path", "安装包路径为空")
            return
        }
        val file = File(path)
        if (!file.exists()) {
            ChannelResults.error(result, "missing_file", "安装包不存在，请重新下载")
            return
        }
        val ok = runCatching {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
        if (ok) {
            result.success(true)
        } else {
            ChannelResults.error(result, "install_failed", "无法调起系统安装器")
        }
    }

}
