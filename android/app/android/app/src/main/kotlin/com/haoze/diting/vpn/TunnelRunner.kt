package com.haoze.diting.vpn

import android.content.Context
import android.util.Log
import com.haoze.diting.core.rule.EngineRuleLoader
import com.haoze.diting.core.rule.RuleDataset
import com.haoze.diting.engine.Engine
import com.haoze.diting.engine.SocketProtector
import com.haoze.diting.log.RuntimeEventLog
import com.haoze.diting.platform.reason

internal object TunnelRunner {
    private const val SESSION_POLL_MS = 200L

    fun start(
        context: Context,
        engine: Engine,
        dataset: RuleDataset,
        eventDomain: String,
        threadName: String,
        logTag: String,
        tunFd: Int,
        protect: (Int) -> Boolean,
        isStopping: () -> Boolean,
        onFatal: (String) -> Unit,
    ): Thread = Thread({
        try {
            if (isStopping()) return@Thread
            try {
                EngineRuleLoader.apply(context, engine, dataset, logTag)
            } catch (t: Throwable) {
                Log.e(logTag, "Unable to build rule snapshot", t)
                RuntimeEventLog.error(
                    eventDomain,
                    "rule.snapshot_fail",
                    "error" to t.reason(),
                )
                if (!isStopping()) {
                    onFatal("规则加载失败：${t.reason()}")
                    return@Thread
                }
            }
            if (isStopping()) return@Thread
            engine.startFull(tunFd.toLong(), object : SocketProtector {
                override fun protect(fd: Long): Boolean = protect(fd.toInt())
            })
            awaitSession(engine, logTag, isStopping)
        } catch (t: Throwable) {
            crash(eventDomain, logTag, t, isStopping, onFatal)
        }
    }, threadName).also { it.start() }

    fun guard(
        engine: Engine,
        eventDomain: String,
        threadName: String,
        logTag: String,
        isStopping: () -> Boolean,
        onFatal: (String) -> Unit,
    ): Thread = Thread({
        try {
            awaitSession(engine, logTag, isStopping)
        } catch (t: Throwable) {
            crash(eventDomain, logTag, t, isStopping, onFatal)
        }
    }, threadName).also { it.start() }

    fun reload(
        context: Context,
        engine: Engine,
        dataset: RuleDataset,
        eventDomain: String,
        threadName: String,
        logTag: String,
        isStopping: () -> Boolean,
    ): Thread = Thread({
        try {
            if (isStopping()) return@Thread
            EngineRuleLoader.apply(context, engine, dataset, logTag)
            if (isStopping()) return@Thread
            Log.i(logTag, "rule snapshot hot-reloaded")
        } catch (t: Throwable) {
            Log.e(logTag, "rule hot-reload failed; keeping previous rules", t)
            RuntimeEventLog.warn(
                eventDomain,
                "rule.reload_fail",
                "error" to t.reason(),
            )
        }
    }, threadName).also { it.start() }

    private fun awaitSession(engine: Engine, logTag: String, isStopping: () -> Boolean) {
        while (!isStopping() && engine.isFullRunning()) {
            Thread.sleep(SESSION_POLL_MS)
        }
        Log.i(logTag, "tunnel exited")
    }

    private fun crash(
        eventDomain: String,
        logTag: String,
        error: Throwable,
        isStopping: () -> Boolean,
        onFatal: (String) -> Unit,
    ) {
        Log.e(logTag, "tunnel crashed", error)
        RuntimeEventLog.error(
            eventDomain,
            "tunnel.crashed",
            "error" to error.reason(),
        )
        if (!isStopping()) {
            onFatal("隧道运行异常：${error.reason()}")
        }
    }
}
