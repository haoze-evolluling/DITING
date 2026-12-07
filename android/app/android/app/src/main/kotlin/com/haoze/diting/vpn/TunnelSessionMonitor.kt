package com.haoze.diting.vpn

internal object TunnelSessionMonitor {
    private const val POLL_MS = 200L

    fun awaitExit(
        isRunning: () -> Boolean,
        isStopping: () -> Boolean,
        waitForNextPoll: () -> Unit = { Thread.sleep(POLL_MS) },
    ) {
        while (!isStopping() && isRunning()) {
            waitForNextPoll()
        }
        check(isStopping()) { "隧道数据面已意外停止" }
    }
}
