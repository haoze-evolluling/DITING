package com.haoze.diting.about

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.haoze.diting.composeshared.fillTemplate
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal data class AboutRecognitionMember(
    val name: String,
    val avatarFileName: String? = null,
    val count: Int = 1,
    val frame: String? = null,
)

internal data class AboutRecognitionState(
    val members: List<AboutRecognitionMember>? = null,
    val updatedAt: Long? = null,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val fromCache: Boolean = false,
) {
    val hasMembers: Boolean get() = members != null
}

internal sealed interface AboutRefreshOutcome {
    data class Updated(val members: List<AboutRecognitionMember>) : AboutRefreshOutcome
    data object NotModified : AboutRefreshOutcome
    data class Failed(val message: String) : AboutRefreshOutcome
}

internal class AboutRecognitionFormatException(message: String) : Exception(message)

private class AboutHttpStatusException(val statusCode: Int) : IOException("HTTP $statusCode")

private class AboutLimitException(message: String) : IOException(message)

internal class AboutRecognitionRepository(
    context: Context,
    private val userAgent: String = "DITING-Android",
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(CONTAINER, Context.MODE_PRIVATE)
    private val avatarDir = File(appContext.filesDir, AVATAR_DIR)
    private val avatarCache = LinkedHashMap<String, ImageBitmap>()
    private val avatarMutex = Mutex()

    fun loadInitial(): AboutRecognitionState {
        val raw = prefs.getString(KEY_CONFIG, null)
        val members = if (raw.isNullOrBlank()) {
            null
        } else {
            runCatching { parseRecognitionMembers(raw) }.getOrNull()
        }
        val hasSavedAt = prefs.contains(KEY_SAVED_AT)
        val savedAt = if (hasSavedAt) prefs.getLong(KEY_SAVED_AT, 0L) else null
        return AboutRecognitionState(
            members = members,
            updatedAt = savedAt,
            fromCache = true,
        )
    }

    suspend fun refresh(strings: AboutStrings): AboutRefreshOutcome = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        for (attempt in 0 until REFRESH_ATTEMPTS) {
            try {
                return@withContext refreshOnce(strings)
            } catch (error: Throwable) {
                lastError = error
                if (attempt < REFRESH_ATTEMPTS - 1) {
                    delay(REFRESH_DELAY_BASE_MS * (attempt + 1))
                }
            }
        }
        AboutRefreshOutcome.Failed(describeError(lastError ?: IOException("unknown"), strings))
    }

    private fun refreshOnce(strings: AboutStrings): AboutRefreshOutcome {
        val connection = (URL(MEMBERS_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            useCaches = false
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", userAgent)
        }
        try {
            val etag = prefs.getString(KEY_ETAG, null)
            if (!etag.isNullOrEmpty()) {
                connection.setRequestProperty("If-None-Match", etag)
            }
            val status = connection.responseCode
            if (status == HttpURLConnection.HTTP_NOT_MODIFIED) {
                return AboutRefreshOutcome.NotModified
            }
            if (status != HttpURLConnection.HTTP_OK) {
                throw AboutHttpStatusException(status)
            }
            val bytes = connection.inputStream.use { input ->
                readLimited(input, MAX_CONFIG_BYTES, strings.recognitionConfigTooLarge)
            }
            val raw = bytes.toString(Charsets.UTF_8)
            val members = parseRecognitionMembers(raw)
            writeCache(raw, connection.getHeaderField("ETag"))
            return AboutRefreshOutcome.Updated(members)
        } finally {
            connection.disconnect()
        }
    }

    private fun writeCache(raw: String, etag: String?) {
        val editor = prefs.edit()
            .putString(KEY_CONFIG, raw)
            .putLong(KEY_SAVED_AT, System.currentTimeMillis())
        if (!etag.isNullOrEmpty()) {
            editor.putString(KEY_ETAG, etag)
        }
        editor.apply()
    }

    private fun describeError(error: Throwable, strings: AboutStrings): String = when (error) {
        is AboutRecognitionFormatException ->
            strings.recognitionInvalidConfigKeptTemplate.fillTemplate(
                mapOf("detail" to (error.message ?: "")),
            )
        is AboutLimitException -> error.message ?: strings.recognitionConfigTooLarge
        is SocketTimeoutException -> strings.recognitionGithubTimeout
        is SSLException -> strings.recognitionGithubInterrupted
        is UnknownHostException -> strings.recognitionNetworkUnavailable
        is SocketException -> strings.recognitionNetworkUnavailable
        is AboutHttpStatusException -> strings.genericRetry
        is IOException -> strings.recognitionNetworkUnavailable
        else -> strings.genericRetry
    }

    suspend fun loadAvatar(fileName: String): ImageBitmap? = avatarMutex.withLock {
        avatarCache[fileName]?.let { return@withLock it }
        val file = File(avatarDir, fileName)
        val stored = withContext(Dispatchers.IO) {
            runCatching {
                if (file.isFile && file.length() in 1..MAX_AVATAR_BYTES) file.readBytes() else null
            }.getOrNull()
        }
        if (stored != null) {
            val bitmap = decodeAvatar(stored)
            if (bitmap != null) {
                avatarCache[fileName] = bitmap
                return@withLock bitmap
            }
        }
        val url = AVATAR_BASE_URL + fileName
        for (attempt in 0 until AVATAR_ATTEMPTS) {
            try {
                val bytes = withContext(Dispatchers.IO) { downloadAvatar(url) }
                if (bytes == null || bytes.isEmpty() || bytes.size > MAX_AVATAR_BYTES) {
                    return@withLock null
                }
                withContext(Dispatchers.IO) { writeAvatarAtomically(file, bytes) }
                val bitmap = decodeAvatar(bytes)
                if (bitmap != null) {
                    avatarCache[fileName] = bitmap
                    return@withLock bitmap
                }
                return@withLock null
            } catch (_: Throwable) {
                if (attempt == AVATAR_ATTEMPTS - 1) return@withLock null
                delay(AVATAR_DELAY_BASE_MS * (attempt + 1))
            }
        }
        null
    }

    private fun downloadAvatar(url: String): ByteArray? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            useCaches = false
            requestMethod = "GET"
            setRequestProperty("User-Agent", userAgent)
        }
        return try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            connection.inputStream.use { input ->
                val builder = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_AVATAR_BYTES) return null
                    builder.write(buffer, 0, read)
                }
                builder.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun decodeAvatar(bytes: ByteArray): ImageBitmap? = runCatching {
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        if (bitmap.width <= 0 || bitmap.height <= 0) return null
        bitmap.asImageBitmap()
    }.getOrNull()

    private fun writeAvatarAtomically(target: File, bytes: ByteArray): Boolean {
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, target.name + ".part")
        val ok = runCatching { temp.outputStream().use { it.write(bytes) } }.isSuccess
        if (!ok) {
            temp.delete()
            return false
        }
        if (target.exists()) target.delete()
        return temp.renameTo(target)
    }

    companion object {
        private const val CONTAINER = "recognition_members"
        private const val KEY_CONFIG = "config_json"
        private const val KEY_SAVED_AT = "saved_at_ms"
        private const val KEY_ETAG = "etag"
        private const val AVATAR_DIR = "recognition_avatars"
        private const val MEMBERS_URL =
            "https://raw.githubusercontent.com/haoze-evolluling/DITING/main/recognition_members.json"
        private const val AVATAR_BASE_URL =
            "https://raw.githubusercontent.com/haoze-evolluling/DITING/main/avatars/"
        private const val MAX_CONFIG_BYTES = 256 * 1024
        private const val MAX_AVATAR_BYTES = 1024 * 1024
        private const val TIMEOUT_MS = 10_000
        private const val REFRESH_ATTEMPTS = 3
        private const val REFRESH_DELAY_BASE_MS = 300L
        private const val AVATAR_ATTEMPTS = 3
        private const val AVATAR_DELAY_BASE_MS = 300L
    }
}

private val AVATAR_NAME_PATTERN = Regex("^[a-z0-9_]+_avatar\\.jpg$")

private fun readLimited(input: java.io.InputStream, limit: Int, tooLarge: String): ByteArray {
    val builder = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    var total = 0
    while (true) {
        val read = input.read(buffer)
        if (read <= 0) break
        total += read
        if (total > limit) throw AboutLimitException(tooLarge)
        builder.write(buffer, 0, read)
    }
    return builder.toByteArray()
}

internal fun parseRecognitionMembers(raw: String): List<AboutRecognitionMember> {
    val tokener = org.json.JSONTokener(raw)
    val root = try {
        tokener.nextValue()
    } catch (error: Exception) {
        throw AboutRecognitionFormatException("名单配置不是合法 JSON")
    }
    if (root !is JSONObject) throw AboutRecognitionFormatException("名单配置应为 JSON 对象")
    try {
        while (tokener.more()) {
            val trailing = tokener.next()
            if (!trailing.isWhitespace()) {
                throw AboutRecognitionFormatException("JSON 之后存在多余内容")
            }
        }
    } catch (error: AboutRecognitionFormatException) {
        throw error
    } catch (error: Exception) {
        throw AboutRecognitionFormatException("名单配置不是合法 JSON")
    }
    if (!root.has("version") || root.isNull("version")) {
        throw AboutRecognitionFormatException("缺少 version")
    }
    val versionValue = root.get("version")
    if (versionValue !is Int && versionValue !is Long) {
        throw AboutRecognitionFormatException("version 应为整数")
    }
    if (!root.has("sponsors") || root.isNull("sponsors")) {
        throw AboutRecognitionFormatException("缺少 sponsors")
    }
    val sponsorsValue = root.get("sponsors")
    if (sponsorsValue !is JSONArray) throw AboutRecognitionFormatException("sponsors 应为数组")
    val names = HashSet<String>()
    val avatars = HashSet<String>()
    val members = ArrayList<AboutRecognitionMember>(sponsorsValue.length())
    for (index in 0 until sponsorsValue.length()) {
        val item = sponsorsValue.opt(index)
        if (item !is JSONObject) {
            throw AboutRecognitionFormatException("第 ${index + 1} 位成员不是对象")
        }
        val rawName = if (item.has("name") && !item.isNull("name")) item.get("name") else null
        if (rawName !is String) throw AboutRecognitionFormatException("第 ${index + 1} 位成员缺少名字")
        val name = rawName.trim()
        if (name.isEmpty()) throw AboutRecognitionFormatException("第 ${index + 1} 位成员名字为空")
        if (!names.add(name)) throw AboutRecognitionFormatException("成员名字重复：$name")

        var avatarFileName: String? = null
        if (item.has("avatarFileName") && !item.isNull("avatarFileName")) {
            val rawAvatar = item.get("avatarFileName")
            if (rawAvatar !is String) {
                throw AboutRecognitionFormatException("$name 的 avatarFileName 应为字符串")
            }
            val trimmed = rawAvatar.trim()
            if (trimmed.isNotEmpty()) {
                if (!AVATAR_NAME_PATTERN.matches(trimmed)) {
                    throw AboutRecognitionFormatException("$name 的头像文件名不合法")
                }
                if (!avatars.add(trimmed)) {
                    throw AboutRecognitionFormatException("头像文件名重复：$trimmed")
                }
                avatarFileName = trimmed
            }
        }

        var count = 1
        if (item.has("count") && !item.isNull("count")) {
            val rawCount = item.get("count")
            if (rawCount !is Int && rawCount !is Long) {
                throw AboutRecognitionFormatException("$name 的 count 应为整数")
            }
            val parsed = (rawCount as Number).toLong()
            if (parsed < 1 || parsed > 9999) {
                throw AboutRecognitionFormatException("$name 的 count 超出范围")
            }
            count = parsed.toInt()
        }

        var frame: String? = null
        if (item.has("frame") && !item.isNull("frame")) {
            val rawFrame = item.get("frame")
            if (rawFrame !is String) {
                throw AboutRecognitionFormatException("$name 的 frame 应为字符串")
            }
            val trimmedFrame = rawFrame.trim()
            if (trimmedFrame.isNotEmpty()) {
                if (trimmedFrame != "rainbow") {
                    throw AboutRecognitionFormatException("$name 的头像框不受支持：$trimmedFrame")
                }
                frame = trimmedFrame
            }
        }
        members.add(
            AboutRecognitionMember(
                name = name,
                avatarFileName = avatarFileName,
                count = count,
                frame = frame,
            ),
        )
    }
    return members
}
