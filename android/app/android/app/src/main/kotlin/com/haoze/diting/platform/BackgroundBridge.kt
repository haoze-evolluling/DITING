package com.haoze.diting.platform

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

class BackgroundBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {

    companion object {
        const val CHANNEL = "com.haoze.diting/background"

        private const val REQUEST_PICK_IMAGE = 0x5705

        private const val LEGACY_CACHE_DIR = "background"
        private const val WALLPAPER_DIR = "wallpaper"

        private const val MAX_DIMENSION = 2560
        private const val MAX_PIXELS = 4_000_000.0
        private const val JPEG_QUALITY = 92

        private const val LEGACY_MAX_DIMENSION = 2048
    }

    private var pendingPickResult: MethodChannel.Result? = null

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "pick" -> pick(result)
            "dir" -> result.success(wallpaperDir().absolutePath)
            "resolve" -> resolve(call, result)
            "release" -> release(call, result)
            else -> result.notImplemented()
        }
    }

    private fun pick(result: MethodChannel.Result) {
        if (pendingPickResult != null) {
            ChannelResults.error(result, "picker_busy", "另一个图片选择器仍在打开")
            return
        }
        pendingPickResult = result
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        runCatching { activity.startActivityForResult(intent, REQUEST_PICK_IMAGE) }
            .onFailure {
                pendingPickResult = null
                ChannelResults.error(result, "picker_failed", it)
            }
    }

    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != REQUEST_PICK_IMAGE) return false
        val pending = pendingPickResult ?: return true
        pendingPickResult = null
        val uri = data?.data
        if (resultCode != Activity.RESULT_OK || uri == null) {
            pending.success(mapOf("cancelled" to true))
            return true
        }
        Thread {
            val file = runCatching { importImage(uri) }.getOrNull()
            activity.runOnUiThread {
                if (file == null) {
                    ChannelResults.error(pending, "decode_failed", "无法读取所选图片")
                } else {
                    pending.success(
                        mapOf(
                            "cancelled" to false,
                            "file" to file.name,
                            "path" to file.absolutePath,
                        ),
                    )
                }
            }
        }.start()
        return true
    }

    private fun resolve(call: MethodCall, result: MethodChannel.Result) {
        val uri = call.argument<String>("uri")?.trim().orEmpty()
        if (uri.isEmpty()) {
            result.success(null)
            return
        }
        val cached = legacyCacheFileFor(uri)
        if (cached.exists() && cached.length() > 0) {
            result.success(cached.absolutePath)
            return
        }
        Thread {
            val path = runCatching { cacheImage(Uri.parse(uri)) }.getOrNull()
            activity.runOnUiThread { result.success(path) }
        }.start()
    }

    private fun release(call: MethodCall, result: MethodChannel.Result) {
        val uri = call.argument<String>("uri")?.trim().orEmpty()
        if (uri.isEmpty()) {
            result.success(true)
            return
        }
        result.success(runCatching { legacyCacheFileFor(uri).delete() }.getOrDefault(false))
    }

    private fun wallpaperDir(): File =
        File(activity.filesDir, WALLPAPER_DIR).apply { mkdirs() }

    private fun importImage(uri: Uri): File? {
        val resolver = activity.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val width = bounds.outWidth
        val height = bounds.outHeight
        val scale = min(
            1.0,
            min(
                MAX_DIMENSION.toDouble() / max(width, height),
                sqrt(MAX_PIXELS / (width.toDouble() * height)),
            ),
        )
        val targetWidth = max(1, (width * scale).roundToInt())
        val targetHeight = max(1, (height * scale).roundToInt())
        val opaque = bounds.outMimeType == "image/jpeg"
        val options = BitmapFactory.Options().apply {
            inSampleSize = if (scale >= 1.0) {
                1
            } else {
                sampleSize(width, height, targetWidth, targetHeight)
            }
            inPreferredConfig = if (opaque) {
                Bitmap.Config.RGB_565
            } else {
                Bitmap.Config.ARGB_8888
            }
        }
        val decoded = runCatching {
            resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            }
        }.getOrNull() ?: return null

        val orientation = readOrientation(uri)
        val swapped = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE
        val orientedWidth = if (swapped) decoded.height else decoded.width
        val orientedHeight = if (swapped) decoded.width else decoded.height
        val finalWidth = if (swapped) targetHeight else targetWidth
        val finalHeight = if (swapped) targetWidth else targetHeight
        val matrix = orientationMatrix(orientation, decoded.width, decoded.height)
        matrix.postScale(
            finalWidth.toFloat() / orientedWidth,
            finalHeight.toFloat() / orientedHeight,
        )
        val flattened = Bitmap.createBitmap(finalWidth, finalHeight, Bitmap.Config.RGB_565)
        try {
            Canvas(flattened).apply {
                drawColor(Color.WHITE)
                drawBitmap(
                    decoded,
                    matrix,
                    Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
                )
            }
        } catch (t: Throwable) {
            flattened.recycle()
            throw t
        } finally {
            decoded.recycle()
        }

        val dir = wallpaperDir()
        val target = File(dir, "wallpaper_${System.currentTimeMillis()}.jpg")
        val temp = File(dir, target.name + ".part")
        val ok = runCatching {
            temp.outputStream().use {
                flattened.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it)
            }
        }.getOrDefault(false)
        flattened.recycle()
        if (!ok) {
            temp.delete()
            return null
        }
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.delete()
            return null
        }
        return target
    }

    private fun readOrientation(uri: Uri): Int = runCatching {
        activity.contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

    private fun orientationMatrix(orientation: Int, width: Int, height: Int): Matrix {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> {
                matrix.setScale(-1f, 1f)
                matrix.postTranslate(width.toFloat(), 0f)
            }
            ExifInterface.ORIENTATION_ROTATE_180 -> {
                matrix.setRotate(180f)
                matrix.postTranslate(width.toFloat(), height.toFloat())
            }
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setScale(1f, -1f)
                matrix.postTranslate(0f, height.toFloat())
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> {
                matrix.setRotate(90f)
                matrix.postTranslate(height.toFloat(), 0f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
                matrix.postTranslate(height.toFloat(), width.toFloat())
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> {
                matrix.setRotate(-90f)
                matrix.postTranslate(0f, width.toFloat())
            }
        }
        return matrix
    }

    private fun sampleSize(
        width: Int,
        height: Int,
        targetWidth: Int,
        targetHeight: Int,
    ): Int {
        var size = 1
        while (width / (size * 2) >= targetWidth &&
            height / (size * 2) >= targetHeight
        ) {
            size *= 2
        }
        return size
    }

    private fun legacyCacheDir(): File =
        File(activity.filesDir, LEGACY_CACHE_DIR).apply { mkdirs() }

    private fun legacyCacheFileFor(uri: String): File =
        File(legacyCacheDir(), "bg_" + sha1Hex(uri.toByteArray()).take(20) + ".png")

    private fun cacheImage(uri: Uri): String? {
        val resolver = activity.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = legacySampleSize(
                bounds.outWidth,
                bounds.outHeight,
                LEGACY_MAX_DIMENSION,
            )
        }
        val bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null

        val target = legacyCacheFileFor(uri.toString())
        val temp = File(target.parentFile, target.name + ".part")
        val ok = runCatching {
            temp.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }.isSuccess
        bitmap.recycle()
        if (!ok) {
            temp.delete()
            return null
        }
        if (target.exists()) target.delete()
        return if (temp.renameTo(target)) target.absolutePath else null
    }

    private fun legacySampleSize(width: Int, height: Int, max: Int): Int {
        var size = 1
        while (width / (size * 2) >= max && height / (size * 2) >= max) {
            size *= 2
        }
        return size
    }
}
