package com.haoze.diting.hiddenfeatures

import android.content.Context
import com.haoze.diting.networkpages.WorkModePrefs

internal const val HIDDEN_FEATURES_PREFS = "dns_vpn_prefs"
internal const val KEY_HIDDEN_FEATURES = "hidden_features_set"
internal const val KEY_HIDDEN_FEATURES_SIMPLE = "hidden_features_set_simple"
internal const val KEY_SIMPLE_SEEDED = "hidden_features_simple_defaults_seeded"

internal interface HiddenFeaturesStore {
    fun read(): Set<String>
    fun setVisible(key: String, visible: Boolean): Set<String>
    fun resetAll(): Set<String>
}

/**
 * 直接读写 Flutter 侧 `dns_vpn_prefs` 中的隐藏功能集合：
 * 普通/服务器模式使用 `hidden_features_set`，简洁模式使用 `hidden_features_set_simple`，
 * 并在首次读取时合并三类默认隐藏项（与 Flutter `HiddenFeatureKeysNotifier` 一致）。
 */
internal class PrefsHiddenFeaturesStore(
    context: Context,
    private val simpleSeedKeys: Set<String>,
) : HiddenFeaturesStore {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences(HIDDEN_FEATURES_PREFS, Context.MODE_PRIVATE)
    private val express = WorkModePrefs.isExpress(app)
    private val storageKey = if (express) KEY_HIDDEN_FEATURES_SIMPLE else KEY_HIDDEN_FEATURES

    override fun read(): Set<String> {
        val stored = prefs.getStringSet(storageKey, null)
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?: emptySet()
        if (!express) return stored
        if (prefs.getBoolean(KEY_SIMPLE_SEEDED, false)) return stored
        val next = stored + simpleSeedKeys
        prefs.edit()
            .putStringSet(storageKey, next)
            .putBoolean(KEY_SIMPLE_SEEDED, true)
            .apply()
        return next
    }

    override fun setVisible(key: String, visible: Boolean): Set<String> {
        val next = read().toMutableSet()
        if (visible) next.remove(key) else next.add(key)
        write(next)
        return next
    }

    override fun resetAll(): Set<String> {
        write(emptySet())
        return emptySet()
    }

    private fun write(next: Set<String>) {
        prefs.edit().putStringSet(storageKey, next.toSet()).apply()
    }
}
