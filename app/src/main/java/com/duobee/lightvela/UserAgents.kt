package com.duobee.lightvela

object UserAgents {
    private val PLATFORM = Regex("\\([^)]*\\)")

    /**
     * 由 WebView 默认（移动端）UA 派生桌面版 UA：
     * 平台段换成桌面 Linux，去掉 "Version/4.0"（WebView 标记）和 "Mobile"。
     */
    fun desktopFrom(mobileUa: String): String =
        mobileUa
            .replaceFirst(PLATFORM, "(X11; Linux x86_64)")
            .replace(Regex("\\s*Version/\\d+(\\.\\d+)*"), "")
            .replace(Regex("\\s+Mobile(?=\\s|$)"), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
}
