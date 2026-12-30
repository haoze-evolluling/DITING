package com.haoze.diting.server

import android.content.Context
import android.util.Log
import com.haoze.diting.platform.singleThreadExecutor
import java.io.File
import java.util.concurrent.TimeUnit

object ServerPortRedirect {
    const val INTERNAL_PORT = ServerPorts.INTERNAL_PORT

    const val LOCAL_PORT = ServerPorts.LOCAL_PORT

    data class Result(
        val lan: Boolean,
        val local: Boolean,
        val ipv6Nat: Boolean = false,
    )

    private val EMPTY = Result(lan = false, local = false)

    private const val TAG = "ServerPortRedirect"
    private const val SCRIPT_NAME = "server-port-redirect.sh"
    private const val READY = "READY"
    private const val TIMEOUT_MS = 12_000L

    @Volatile
    private var process: Process? = null

    @Volatile
    private var activePort = 0

    @Volatile
    private var activePublicPort = 0

    @Volatile
    private var activeLocalPort = 0

    @Volatile
    private var activeUid = -1

    @Volatile
    private var activeVpnUid = -1

    private val installLock = Any()
    private val cleanup = singleThreadExecutor("diting-port-redirect-cleanup")

    @Volatile
    private var activeLocalRequest = false

    @Volatile
    private var activeBlockDot = false

    @Volatile
    private var activeResult = EMPTY

    fun apply(
        context: Context,
        publicPort: Int,
        port: Int,
        localPort: Int,
        appUid: Int,
        vpnUid: Int,
        localTakeover: Boolean,
        blockDot: Boolean,
    ): Result = synchronized(installLock) {
        if (activePort == port &&
            activePublicPort == publicPort &&
            activeLocalPort == localPort &&
            activeUid == appUid &&
            activeVpnUid == vpnUid &&
            activeLocalRequest == localTakeover &&
            activeBlockDot == blockDot &&
            process?.isAlive == true
        ) {
            return activeResult
        }
        clear(wait = true)
        reconcile(context)
        if (localTakeover) ensureStateFile(context)
        val script = writeScript(
            context,
            publicPort,
            port,
            localPort,
            appUid,
            vpnUid,
            localTakeover,
            blockDot,
        ) ?: return EMPTY
        runCatching {
            val started = ProcessBuilder(
                "su",
                "-c",
                "sh ${ServerRoot.shellQuote(script.absolutePath)}",
            ).redirectErrorStream(true).start()
            val answer = readFirstLine(started)
            if (answer?.trim()?.startsWith(READY) != true) {
                Log.w(TAG, "端口重定向未启用: $answer")
                runCatching { started.destroy() }
                return EMPTY
            }
            val tokens = answer.trim().split(Regex("\\s+"))
            val local = tokens.getOrNull(1) == "1"
            val ipv6Nat = tokens.getOrNull(2) == "1"
            process = started
            activePort = port
            activePublicPort = publicPort
            activeLocalPort = localPort
            activeUid = appUid
            activeVpnUid = vpnUid
            activeLocalRequest = localTakeover
            activeBlockDot = blockDot
            activeResult = Result(lan = true, local = local, ipv6Nat = ipv6Nat)
            activeResult
        }.getOrElse {
            Log.w(TAG, "端口重定向执行失败", it)
            EMPTY
        }
    }

    fun currentVpnUid(): Int = activeVpnUid

    fun clear() = clear(wait = false)

    private fun clear(wait: Boolean) {
        val current = process ?: return
        process = null
        activePort = 0
        activePublicPort = 0
        activeLocalPort = 0
        activeUid = -1
        activeVpnUid = -1
        activeLocalRequest = false
        activeBlockDot = false
        activeResult = EMPTY
        runCatching { current.outputStream.close() }
            .onFailure { Log.w(TAG, "关闭端口重定向输入失败", it) }
        val reap = {
            runCatching {
                if (!current.waitFor(3, TimeUnit.SECONDS)) current.destroy()
            }.onFailure { Log.w(TAG, "清理端口重定向失败", it) }
        }
        if (wait) {
            reap()
        } else {
            cleanup.execute { reap() }
        }
    }

    fun reconcile(context: Context) {
        if (process?.isAlive == true) return
        val state = ServerRootScript.stateFile(context)
        if (!state.isFile) return
        val previous = runCatching { state.readText().trim() }.getOrNull().orEmpty()
        val command = ServerRootScript.recover(previous, state.absolutePath)
        if (command.isBlank()) {
            runCatching { state.delete() }
            return
        }
        runCatching {
            val restore = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            if (!restore.waitFor(8, TimeUnit.SECONDS)) restore.destroyForcibly()
        }.onFailure { Log.w(TAG, "恢复 Private DNS 失败", it) }
    }

    private fun ensureStateFile(context: Context) {
        val state = ServerRootScript.stateFile(context)
        if (state.exists()) return
        runCatching {
            state.parentFile?.mkdirs()
            state.createNewFile()
        }.onFailure { Log.w(TAG, "创建 Private DNS 状态文件失败", it) }
    }

    private fun writeScript(
        context: Context,
        publicPort: Int,
        port: Int,
        localPort: Int,
        appUid: Int,
        vpnUid: Int,
        localTakeover: Boolean,
        blockDot: Boolean,
    ): File? = runCatching {
        val file = File(context.filesDir, SCRIPT_NAME)
        val content = ServerRootScript.build(
            port = port,
            publicPort = publicPort,
            localPort = localPort,
            appUid = appUid,
            vpnUid = vpnUid,
            localTakeover = localTakeover,
            blockDot = blockDot,
            stateFile = ServerRootScript.stateFile(context).absolutePath,
        )
        if (!file.isFile || file.readText() != content) {
            file.writeText(content)
        }
        file
    }.getOrElse {
        Log.w(TAG, "写入端口重定向脚本失败", it)
        null
    }

    private fun readFirstLine(started: Process): String? {
        val reader = singleThreadExecutor("diting-port-redirect")
        return try {
            reader.submit<String?> {
                started.inputStream.bufferedReader().readLine()
            }.get(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (t: Throwable) {
            Log.w(TAG, "等待端口重定向超时或失败", t)
            null
        } finally {
            reader.shutdownNow()
        }
    }
}
