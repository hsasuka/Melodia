package com.lin0721.linmusic.core.source

// 音源解析结果
data class SourceResult(
    val url: String,
    val platform: MusicPlatform,
    val quality: String = "",
    val pluginId: String? = null,
    // 命中的音源插件名，非插件来源为空
    val sourceName: String? = null,
    val isTrial: Boolean = false,
    // 播放页完整来源标签，例如“椰子 · ikun”；为空时仍用 sourceName 显示“社区 · …”
    val sourceLabel: String? = null
)

// 播放页来源名过长时做保守缩短：去括号后缀、去掉“聚合音源/音乐源”等通用后缀
fun shortSourceName(name: String): String {
    val base = name.substringBefore('(').substringBefore('（').trim()
    var short = base
    for (suffix in arrayOf("聚合音源", "音乐源", "音源", "Clear Music", "clear music", "源")) {
        if (short.endsWith(suffix, ignoreCase = true)) {
            short = short.dropLast(suffix.length).trim()
        }
    }
    return short.ifBlank { base }.take(12)
}

// 脚本在成功返回直链前写入命中后端名，宿主直接拿它拼“椰子 · ikun”这类社区来源标签。
// 后端名去掉“网易 / wy / QQ / tx”等平台词，只保留源名。
fun lxCommunitySourceLabel(pluginName: String, backend: String): String {
    val plugin = shortSourceName(pluginName)
    val short = backend.trim()
        .replace("网易云", "")
        .replace("网易", "")
        .replace("QQ", "")
        .replace("WY", "", ignoreCase = true)
        .replace("TX", "", ignoreCase = true)
        .trim()
    return when {
        short.isBlank() -> plugin
        short.equals(plugin, ignoreCase = true) -> plugin
        else -> "$plugin · $short"
    }
}

// 换源得到的直链是否为试听/口播提示音，与官方接口 isTrialAudio 的 URL 判定保持一致
fun isTrialPlayUrl(url: String): Boolean = url.contains("musicrep-ts", ignoreCase = true)
