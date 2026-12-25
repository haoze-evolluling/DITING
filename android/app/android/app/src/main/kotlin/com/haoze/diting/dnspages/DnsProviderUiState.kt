package com.haoze.diting.dnspages

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.string
import com.haoze.diting.networkpages.PresetBootstrap
import com.haoze.diting.networkpages.PresetProvider
import com.haoze.diting.networkpages.parsePresetBootstrap
import com.haoze.diting.networkpages.parsePresetProviders

internal data class DnsProviderUiState(
    val chrome: ComposePageChrome,
    val strings: Strings,
    val presetProviders: List<PresetProvider>,
    val presetBootstrap: List<PresetBootstrap>,
) {
    val colors get() = chrome.colors
    val textScale get() = chrome.textScale
    val topInset get() = chrome.topInset
    val listTopPadding get() = chrome.listTopPadding
    val bottomInset get() = chrome.bottomInset
    val fontFamily get() = chrome.fontFamily
    val fontPath get() = chrome.fontPath
    val locale get() = chrome.locale

    data class Strings(
        val title: String = "服务商管理",
        val addTooltip: String = "新增 DNS 服务商",
        val current: String = "当前用于解析 DNS",
        val notConfigured: String = "未配置",
        val custom: String = "自定义服务商",
        val builtin: String = "内置服务商",
        val emptyCustom: String = "暂无自定义服务商",
        val emptyCustomSubtitle: String = "点击右上角「+」添加 DoH、DoT 或传统 DNS 服务",
        val moduleMore: String = "更多功能",
        val bootstrap: String = "引导解析设置",
        val deleteTitle: String = "删除 DNS 服务商",
        val deleteBody: String = "确定删除「{name}」吗？删除后无法再作为解析服务使用。",
        val cancel: String = "取消",
        val delete: String = "删除",
        val edit: String = "编辑",
        val addTitle: String = "新增 DNS 服务商",
        val editTitle: String = "编辑 DNS 服务商",
        val protocol: String = "协议",
        val name: String = "名称",
        val dohAddressLabel: String = "DoH 地址",
        val addressLabel: String = "地址",
        val portLabel: String = "端口",
        val nameRequired: String = "请填写名称",
        val dohRequired: String = "DoH 地址需以 https:// 开头",
        val addressRequired: String = "请填写地址",
        val portRange: String = "端口需在 1–65535 之间",
        val probeTooltip: String = "测试该服务是否可用",
        val probeOk: String = "可用 · {ms} ms",
        val probeFailed: String = "不可用：{message}",
        val probeNoResponse: String = "无响应",
        val unsupported: String = "当前设备不支持测速",
        val save: String = "保存",
    )

    companion object {
        fun fromPayload(payload: Map<*, *>?): DnsProviderUiState {
            val p = payload ?: emptyMap<String, Any?>()
            val s = Strings(
                title = p.string("title", "服务商管理"),
                addTooltip = p.string("addTooltip", "新增 DNS 服务商"),
                current = p.string("current", "当前用于解析 DNS"),
                notConfigured = p.string("notConfigured", "未配置"),
                custom = p.string("custom", "自定义服务商"),
                builtin = p.string("builtin", "内置服务商"),
                emptyCustom = p.string("emptyCustom", "暂无自定义服务商"),
                emptyCustomSubtitle = p.string(
                    "emptyCustomSubtitle",
                    "点击右上角「+」添加 DoH、DoT 或传统 DNS 服务",
                ),
                moduleMore = p.string("moduleMore", "更多功能"),
                bootstrap = p.string("bootstrap", "引导解析设置"),
                deleteTitle = p.string("deleteTitle", "删除 DNS 服务商"),
                deleteBody = p.string("deleteBody", "确定删除「{name}」吗？删除后无法再作为解析服务使用。"),
                cancel = p.string("cancel", "取消"),
                delete = p.string("delete", "删除"),
                edit = p.string("edit", "编辑"),
                addTitle = p.string("addTitle", "新增 DNS 服务商"),
                editTitle = p.string("editTitle", "编辑 DNS 服务商"),
                protocol = p.string("protocol", "协议"),
                name = p.string("name", "名称"),
                dohAddressLabel = p.string("dohAddressLabel", "DoH 地址"),
                addressLabel = p.string("addressLabel", "地址"),
                portLabel = p.string("portLabel", "端口"),
                nameRequired = p.string("nameRequired", "请填写名称"),
                dohRequired = p.string("dohRequired", "DoH 地址需以 https:// 开头"),
                addressRequired = p.string("addressRequired", "请填写地址"),
                portRange = p.string("portRange", "端口需在 1–65535 之间"),
                probeTooltip = p.string("probeTooltip", "测试该服务是否可用"),
                probeOk = p.string("probeOk", "可用 · {ms} ms"),
                probeFailed = p.string("probeFailed", "不可用：{message}"),
                probeNoResponse = p.string("probeNoResponse", "无响应"),
                unsupported = p.string("unsupported", "当前设备不支持测速"),
                save = p.string("save", "保存"),
            )
            return DnsProviderUiState(
                chrome = ComposePageChrome.fromPayload(p),
                strings = s,
                presetProviders = parsePresetProviders(p["presetProviders"] as? String),
                presetBootstrap = parsePresetBootstrap(p["presetBootstrap"] as? String),
            )
        }
    }
}
