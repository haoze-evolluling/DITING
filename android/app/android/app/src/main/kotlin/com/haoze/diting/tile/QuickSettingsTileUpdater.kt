package com.haoze.diting.tile

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import android.util.Log
import com.haoze.diting.widget.DitingWidgetProvider

object QuickSettingsTileUpdater {
    private const val TAG = "QuickSettingsTileUpdater"

    const val TILE_SERVICE_CLASS = "com.haoze.diting.tile.DitingTileService"

    fun requestTileUpdate(context: Context) {
        runCatching {
            val appContext = context.applicationContext
            val component = ComponentName(appContext.packageName, TILE_SERVICE_CLASS)
            TileService.requestListeningState(appContext, component)
        }.onFailure { Log.w(TAG, "Failed to request tile listening state", it) }
        DitingWidgetProvider.requestRefresh(context)
        // 状态变化广播（自动化）统一由主进程的 DataPlaneState 监听器发出：
        // 自动化开关等偏好在主进程写，数据面进程读到的可能是旧缓存。
    }
}
