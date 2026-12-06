package com.haoze.diting.vpn

import android.os.ParcelFileDescriptor
import android.util.Log
import com.haoze.diting.engine.Engine
import com.haoze.diting.engine.SocketProtector

internal sealed interface TunnelSwap {
    data class Switched(
        val tun: ParcelFileDescriptor,
        val previous: ParcelFileDescriptor?,
    ) : TunnelSwap

    data object Unchanged : TunnelSwap

    data class Restored(val error: Throwable) : TunnelSwap

    data class Failed(val error: Throwable) : TunnelSwap
}

internal object TunnelSwitcher {
    fun swap(
        engine: Engine,
        protector: SocketProtector,
        previous: ParcelFileDescriptor?,
        logTag: String,
        establish: () -> ParcelFileDescriptor?,
    ): TunnelSwap {
        val newTun = establish() ?: return TunnelSwap.Unchanged
        val newFd = try {
            newTun.fd
        } catch (t: IllegalStateException) {
            runCatching { newTun.close() }
            Log.w(logTag, "tunnel swap skipped: ${t.message}")
            return TunnelSwap.Unchanged
        }
        val previousFd = previous?.let { runCatching { it.fd }.getOrNull() }
        try {
            engine.restartFull(newFd.toLong(), protector)
        } catch (t: Throwable) {
            runCatching { newTun.close() }
            if (engine.isFullRunning()) return TunnelSwap.Restored(t)
            if (previousFd == null) return TunnelSwap.Failed(t)
            val restored = runCatching {
                engine.restartFull(previousFd.toLong(), protector)
            }.isSuccess
            Log.w(logTag, "tunnel swap failed; kept the previous interface", t)
            return if (restored) TunnelSwap.Restored(t) else TunnelSwap.Failed(t)
        }
        return TunnelSwap.Switched(newTun, previous)
    }
}
