package com.duobee.lightvela

/**
 * WebView 导航拦截规则（纯逻辑，无 Android 依赖，便于单测）。
 *
 * 规则：
 * 1. about: / data: / blob: / javascript: 交给 WebView 自己处理。
 * 2. http(s)：
 *    - 主机属于 [IN_APP_DOMAINS]（LightVela 两个站点 + 腾讯登录/支付相关域，含子域）→ 留在 WebView。
 *    - 子框架（iframe）导航一律留在 WebView，不劫持页面内嵌内容。
 *    - 其余主框架导航视为明显外链 → 直接跳系统浏览器。
 * 3. intent:// → 解析成 Intent 拉起对应 App（失败时用 browser_fallback_url 或 toast）。
 * 4. file: / content: 等本地 scheme → 拦截，不加载。
 * 5. 其他自定义 scheme（weixin:// mqqapi:// alipays:// tel: mailto: …）→ 尝试拉起外部 App，失败 toast。
 */
object UrlPolicy {

    val IN_APP_DOMAINS: List<String> = listOf(
        // LightVela 国内版 / 国际版
        "lightvela.com",
        "lightvela.ai",
        // 腾讯账号体系：QQ 互联、微信开放平台、ptlogin 等都在 qq.com 下
        "qq.com",
        "tencent.com",
        // 腾讯云账号与对象存储（控制台文件可能托管在 COS）
        "tencentcloud.com",
        "qcloud.com",
        "myqcloud.com",
        // 微信支付
        "tenpay.com",
        "wechat.com",
    )

    private val WEBVIEW_SCHEMES = setOf("about", "data", "blob", "javascript")
    private val BLOCKED_SCHEMES = setOf("file", "content", "chrome", "chrome-extension", "view-source")
    private val SCHEME_REGEX = Regex("^([a-zA-Z][a-zA-Z0-9+.\\-]*):")

    sealed interface Decision {
        /** 留在当前 WebView 加载。 */
        data object LoadInWebView : Decision

        /** 外链：交给系统浏览器打开。 */
        data object OpenInBrowser : Decision

        /** intent:// 链接：按 Intent URI 解析后拉起。 */
        data object LaunchIntentUri : Decision

        /** 自定义 scheme：用 ACTION_VIEW 拉起外部 App。 */
        data class LaunchExternalApp(val scheme: String) : Decision

        /** 不允许加载（本地文件等）。 */
        data object Block : Decision
    }

    fun decide(url: String, isMainFrame: Boolean = true): Decision {
        val scheme = schemeOf(url) ?: return Decision.Block
        return when (scheme) {
            in WEBVIEW_SCHEMES -> Decision.LoadInWebView
            "http", "https" -> {
                val host = hostOf(url) ?: return Decision.Block
                when {
                    !isMainFrame -> Decision.LoadInWebView
                    isInAppHost(host) -> Decision.LoadInWebView
                    else -> Decision.OpenInBrowser
                }
            }
            "intent" -> Decision.LaunchIntentUri
            in BLOCKED_SCHEMES -> Decision.Block
            else -> Decision.LaunchExternalApp(scheme)
        }
    }

    fun isInAppUrl(url: String): Boolean {
        val scheme = schemeOf(url)
        if (scheme != "http" && scheme != "https") return false
        val host = hostOf(url) ?: return false
        return isInAppHost(host)
    }

    fun isInAppHost(host: String): Boolean {
        val h = host.lowercase().trimEnd('.')
        if (h.isEmpty()) return false
        return IN_APP_DOMAINS.any { h == it || h.endsWith(".$it") }
    }

    fun schemeOf(url: String): String? =
        SCHEME_REGEX.find(url.trim())?.groupValues?.get(1)?.lowercase()

    /** 取 http(s) URL 的主机名；与 Chromium 一致，把 '\' 当作路径分隔符，取最后一个 '@' 之后的部分。 */
    fun hostOf(url: String): String? {
        val trimmed = url.trim()
        val sep = trimmed.indexOf("://")
        if (sep < 0) return null
        val rest = trimmed.substring(sep + 3)
        val end = rest.indexOfFirst { it == '/' || it == '?' || it == '#' || it == '\\' }
        var authority = if (end >= 0) rest.substring(0, end) else rest
        authority = authority.substringAfterLast('@')
        val host = if (authority.startsWith("[")) {
            authority.substringBefore(']') + "]"
        } else {
            authority.substringBefore(':')
        }
        return host.lowercase().trimEnd('.').takeIf { it.isNotEmpty() }
    }

    /** intent:// 指定的包名对应的应用名；未知返回 null。 */
    fun appLabelForPackage(pkg: String?): String? = when (pkg) {
        "com.tencent.mm" -> "微信"
        "com.tencent.mobileqq", "com.tencent.tim", "com.tencent.qqlite" -> "QQ"
        "com.tencent.wework" -> "企业微信"
        "com.alibaba.android.rimet" -> "钉钉"
        "com.ss.android.lark" -> "飞书"
        "com.eg.android.AlipayGphone" -> "支付宝"
        else -> null
    }

    /** 外部 App 拉起失败时 toast 里显示的应用名。 */
    fun appLabelForScheme(scheme: String): String = when (scheme.lowercase()) {
        "weixin", "wechat" -> "微信"
        "mqq", "mqqapi", "mqqwpa", "mqqopensdkapi", "tim" -> "QQ"
        "wework", "wxwork" -> "企业微信"
        "dingtalk" -> "钉钉"
        "lark", "feishu" -> "飞书"
        "alipay", "alipays" -> "支付宝"
        "tel" -> "电话"
        "sms", "smsto" -> "短信"
        "mailto" -> "邮件"
        else -> "对应应用"
    }
}
