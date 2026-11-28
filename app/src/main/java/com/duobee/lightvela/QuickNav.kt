package com.duobee.lightvela

/**
 * 原生快捷导航：跳转到控制台各页面，并沿用当前页面 URL 里的 `bot` 参数（有就带上，没有就不带）。
 * 只从 LightVela 自家域名的 URL 读取 bot；当前页不在 LightVela 时用 [fallbackOrigin]。
 */
object QuickNav {
    enum class Entry(val path: String, val label: String) {
        CHAT("/agents/chat/", "对话"),
        AUTOMATIONS("/agents/automations/", "定时任务"),
        SKILLS("/agents/skills/", "技能"),
        CHANNELS("/agents/channels/", "通道"),
        CONNECTORS("/agents/connectors/", "应用连接器"),
        PERSONA("/agents/persona/", "探索/人设"),
    }

    private val LIGHTVELA_DOMAINS = listOf("lightvela.com", "lightvela.ai")

    fun build(entry: Entry, currentUrl: String?, fallbackOrigin: String): String {
        val origin = lightVelaOrigin(currentUrl) ?: fallbackOrigin.trimEnd('/')
        val bot = botOf(currentUrl)
        return if (bot == null) origin + entry.path else "$origin${entry.path}?bot=$bot"
    }

    /**
     * 首页按钮的落点：永远在用户所选站点 [site] 上。
     * [chat] 为 true 回对话页，否则回官网首页；只有当前页就在 [site] 上时才沿用它的 bot（两个站点的 bot 不通用）。
     */
    fun home(site: String, chat: Boolean, currentUrl: String?): String {
        val origin = site.trimEnd('/')
        if (!chat) return "$origin/"
        val sameSite = lightVelaOrigin(currentUrl)?.let(::siteOf) == siteOf(origin)
        val bot = botOf(currentUrl).takeIf { sameSite }
        return if (bot == null) origin + Entry.CHAT.path else "$origin${Entry.CHAT.path}?bot=$bot"
    }

    private fun siteOf(origin: String): String? =
        LIGHTVELA_DOMAINS.firstOrNull { origin.endsWith("//$it") || origin.endsWith(".$it") }

    /** 当前 URL 的 bot 参数原值（保持已编码形式）；非 LightVela 页面或没有该参数时返回 null。 */
    fun botOf(url: String?): String? {
        if (url == null || lightVelaOrigin(url) == null) return null
        val query = url.substringBefore('#').substringAfter('?', "")
        return query.split('&')
            .firstOrNull { it.startsWith("bot=") }
            ?.removePrefix("bot=")
            ?.takeIf { it.isNotEmpty() }
    }

    fun isLightVelaUrl(url: String?): Boolean = lightVelaOrigin(url) != null

    private fun lightVelaOrigin(url: String?): String? {
        if (url == null || UrlPolicy.schemeOf(url) != "https") return null
        val host = UrlPolicy.hostOf(url) ?: return null
        val ok = LIGHTVELA_DOMAINS.any { host == it || host.endsWith(".$it") }
        return if (ok) "https://$host" else null
    }
}
