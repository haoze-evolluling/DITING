package com.haoze.diting.platform

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants

/**
 * 跨进程存活判断。
 *
 * **不能用 `/proc/<pid>` 判断另一个进程是否存活。** Android 12+ 把 `/proc`
 * 以 `hidepid=invisible` 挂载，内核用 `ptrace_may_access` 过滤可见性；非
 * debuggable 的 release 进程会被标记为不可 dump，于是**同一 UID 的兄弟进程**
 * 也 stat 不到对方的 `/proc/<pid>`。表现为：数据面明明在跑，主进程却读到
 * “未运行”，界面显示已停止、浮窗不显示、运行时日志抓取立刻中断。
 *
 * `kill(pid, 0)` 只做存在性检查，不发送任何信号，不受 hidepid / dumpable 影响；
 * 同 UID 进程之间发送信号总是允许的，因此这是跨进程存活判断的可靠方式。
 */
object ProcessLiveness {
    /**
     * 判断 pid 是否仍然存活。
     *
     * @return true 表示进程存在（包括无权发信号但确实存在的情况）。
     */
    fun isAlive(pid: Int): Boolean {
        if (pid <= 0) return false
        if (pid == Process.myPid()) return true
        return try {
            Os.kill(pid, 0)
            true
        } catch (error: ErrnoException) {
            // ESRCH：没有这个进程；EPERM：进程存在但无权发信号，仍算存活。
            error.errno != OsConstants.ESRCH
        } catch (_: Throwable) {
            // 极少数定制系统可能拦截 kill，交给调用方决定是否用进程列表兜底。
            false
        }
    }

    /**
     * 带兜底的存活判断：kill 判定失败时再查一次本应用的进程列表。
     *
     * `getRunningAppProcesses()` 不需要额外权限，只会返回调用方自己的进程，
     * 因此适合作为跨进程存活的最后一道确认。
     */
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
