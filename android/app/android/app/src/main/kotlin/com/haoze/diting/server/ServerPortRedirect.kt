package com.haoze.diting.server

import android.content.Context
import android.util.Log
import com.haoze.diting.platform.singleThreadExecutor
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 用极小特权外壳把 DNS 流量转到内核监听的本地端口。
 *
 * 内核始终以普通权限在 [INTERNAL_PORT] 监听，`su` 只负责执行一段安静的
 * `iptables` 规则脚本：
 * - 入站 53 被 REDIRECT 到 [INTERNAL_PORT]，源地址保持不变，查询日志里的
 *   局域网客户端 IP 依然真实；
 * - 可选接管本机 DNS 时，`nat OUTPUT` 把本机 53 重定向到仅回环的
 *   [LOCAL_PORT]，并临时关闭系统 Private DNS（规则移植自 BlockAds 的
 *   Root Proxy 模式）；
 * - 同时运行的 VPN 应用按 UID 放行，避免它的上游 DNS 与内核互相重定向成环；
 * - 脚本在前台阻塞读 stdin，App 进程退出后 stdin 关闭，规则随即自动删除，
 *   避免残留规则把 DNS 指向死端口。
 */
object ServerPortRedirect {
    const val INTERNAL_PORT = 1053

    /**
     * 本机接管专用端口。
     *
     * `nat OUTPUT` 的 REDIRECT 会把目的地址改成 `127.0.0.1`，内核必须在这个
     * 回环地址上单独监听，应答源地址才会是 `127.0.0.1`，从而被 conntrack 还原；
     * 与 [INTERNAL_PORT] 共用 `0.0.0.0` 监听会以网关/隧道地址作为源地址，
     * 客户端会丢弃应答。
     */
    const val LOCAL_PORT = 1054

    data class Result(
        val lan: Boolean,
        val local: Boolean,
        /** 内核是否具备 `ip6tables nat`，能同时重定向本机 IPv6 DNS。 */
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
    private var activeUid = -1

    /** 安装规则时放行的 VPN 应用 UID；-1 表示当时没有需要放行的 VPN。 */
    @Volatile
    private var activeVpnUid = -1

    /** 串行化安装，避免监控线程与重启流程同时执行 su 脚本。 */
    private val installLock = Any()

    @Volatile
    private var activeLocalRequest = false

    @Volatile
    private var activeBlockDot = false

    @Volatile
    private var activeResult = EMPTY

    /**
     * 安装 53 端口重定向。
     *
     * @param localTakeover 是否同时接管本机 DNS（需要 Root）
     * @param blockDot 本机接管时是否拒绝 TCP 853，迫使应用回退到 53
     * @param vpnUid 需要从本机 DNS 重定向里放行的 VPN 应用 UID；-1 表示没有
     * @return 入站重定向与本机接管是否各自生效
     */
    fun apply(
        context: Context,
        port: Int,
        appUid: Int,
        vpnUid: Int,
        localTakeover: Boolean,
        blockDot: Boolean,
    ): Result = synchronized(installLock) {
        if (activePort == port &&
            activeUid == appUid &&
            activeVpnUid == vpnUid &&
            activeLocalRequest == localTakeover &&
            activeBlockDot == blockDot &&
            process?.isAlive == true
        ) {
            return activeResult
        }
        clear()
        // 上一次进程异常退出时可能留下关闭的 Private DNS；先恢复再重新接管。
        reconcile(context)
        if (localTakeover) ensureStateFile(context)
        val script = writeScript(context, port, appUid, vpnUid, localTakeover, blockDot)
            ?: return EMPTY
        runCatching {
            val started = ProcessBuilder(
                "su",
                "-c",
                "sh ${ServerRoot.shellQuote(script.absolutePath)}",
            ).redirectErrorStream(true).start()
            val answer = readFirstLine(started)
            if (answer?.trim()?.startsWith(READY) != true) {
                Log.w(TAG, "53 端口重定向未启用: $answer")
                runCatching { started.destroy() }
                return EMPTY
            }
            val tokens = answer.trim().split(Regex("\\s+"))
            val local = tokens.getOrNull(1) == "1"
            val ipv6Nat = tokens.getOrNull(2) == "1"
            process = started
            activePort = port
            activeUid = appUid
            activeVpnUid = vpnUid
            activeLocalRequest = localTakeover
            activeBlockDot = blockDot
            activeResult = Result(lan = true, local = local, ipv6Nat = ipv6Nat)
            activeResult
        }.getOrElse {
            Log.w(TAG, "53 端口重定向执行失败", it)
            EMPTY
        }
    }

    /** 当前规则里放行的 VPN 应用 UID；-1 表示没有或规则未安装。 */
    fun currentVpnUid(): Int = activeVpnUid

    /** 关闭脚本的标准输入，触发其 EXIT trap 删除规则并恢复 Private DNS。 */
    fun clear() {
        val current = process ?: return
        process = null
        activePort = 0
        activeUid = -1
        activeVpnUid = -1
        activeLocalRequest = false
        activeBlockDot = false
        activeResult = EMPTY
        runCatching {
            current.outputStream.close()
            if (!current.waitFor(3, TimeUnit.SECONDS)) current.destroy()
        }.onFailure { Log.w(TAG, "清理 53 端口重定向失败", it) }
    }

    /**
     * 恢复上一次异常退出遗留的 Private DNS 状态。
     *
     * 只在当前进程没有存活的重定向脚本时执行；规则由下一次 [apply] 复用并
     * 覆盖，这里只处理状态文件，避免误删其他进程仍在使用的规则。
     */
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

    /**
     * 先由应用进程创建状态文件，保证之后 root 覆写时文件仍归应用所有、
     * 应用进程可以读取并恢复 Private DNS。
     */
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
        port: Int,
        appUid: Int,
        vpnUid: Int,
        localTakeover: Boolean,
        blockDot: Boolean,
    ): File? = runCatching {
        val file = File(context.filesDir, SCRIPT_NAME)
        val content = ServerRootScript.build(
            port = port,
            localPort = LOCAL_PORT,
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
        Log.w(TAG, "写入 53 端口重定向脚本失败", it)
        null
    }

    private fun readFirstLine(started: Process): String? {
        val reader = singleThreadExecutor("diting-port-redirect")
        return try {
            reader.submit<String?> {
                started.inputStream.bufferedReader().readLine()
            }.get(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (t: Throwable) {
            Log.w(TAG, "等待 53 端口重定向超时或失败", t)
            null
        } finally {
            reader.shutdownNow()
        }
    }
}
