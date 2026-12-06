package com.haoze.diting.platform

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants

object ProcessLiveness {
    fun isAlive(pid: Int): Boolean {
        if (pid <= 0) return false
        if (pid == Process.myPid()) return true
        return try {
            Os.kill(pid, 0)
            true
        } catch (error: ErrnoException) {
            error.errno != OsConstants.ESRCH
        } catch (_: Throwable) {
            false
        }
    }

    fun isAlive(context: Context, pid: Int): Boolean {
        if (isAlive(pid)) return true
        if (pid <= 0) return false
        return runCatching {
            val manager = context.applicationContext
                .getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            manager?.runningAppProcesses?.any { it.pid == pid } == true
        }.getOrDefault(false)
    }
}
