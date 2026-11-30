package com.duobee.lightvela

import android.content.Context

enum class HomeSite(val url: String, val label: String) {
    CN("https://lightvela.com/", "国内版 lightvela.com"),
    INTL("https://lightvela.ai/", "国际版 lightvela.ai"),
}

/** 启动后打开的页面。 */
enum class StartPage { CHAT, SITE, LAST }

class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("lightvela", Context.MODE_PRIVATE)

    var homeSite: HomeSite
        get() = runCatching { HomeSite.valueOf(sp.getString(KEY_HOME, null) ?: "") }.getOrDefault(HomeSite.CN)
        set(value) = sp.edit().putString(KEY_HOME, value.name).apply()

    var startPage: StartPage
        get() = runCatching { StartPage.valueOf(sp.getString(KEY_START, null) ?: "") }.getOrDefault(StartPage.CHAT)
        set(value) = sp.edit().putString(KEY_START, value.name).apply()

    /** 上次离开时的 LightVela 页面，只存在本机 SharedPreferences。 */
    var lastUrl: String?
        get() = sp.getString(KEY_LAST_URL, null)
        set(value) = sp.edit().putString(KEY_LAST_URL, value).apply()

    /** 首页按钮 / 切换站点后的落点：永远在所选站点上；选「官网首页」回官网，否则回对话页。 */
    fun homeUrl(currentUrl: String?): String =
        QuickNav.home(homeSite.url, chat = startPage != StartPage.SITE, currentUrl = currentUrl)

    /** 冷启动时打开的页面。 */
    fun startUrl(): String =
        lastUrl?.takeIf { startPage == StartPage.LAST && QuickNav.isLightVelaUrl(it) } ?: homeUrl(null)

    var desktopUa: Boolean
        get() = sp.getBoolean(KEY_DESKTOP_UA, false)
        set(value) = sp.edit().putBoolean(KEY_DESKTOP_UA, value).apply()

    var toolbarHidden: Boolean
        get() = sp.getBoolean(KEY_TOOLBAR_HIDDEN, false)
        set(value) = sp.edit().putBoolean(KEY_TOOLBAR_HIDDEN, value).apply()

    /** 上次成功检查更新的时间（毫秒）。 */
    var lastUpdateCheck: Long
        get() = sp.getLong(KEY_UPDATE_CHECK, 0)
        set(value) = sp.edit().putLong(KEY_UPDATE_CHECK, value).apply()

    /** 用户选了「以后再说」的版本 tag，自动检查不再为它弹框。 */
    var skippedUpdate: String?
        get() = sp.getString(KEY_UPDATE_SKIPPED, null)
        set(value) = sp.edit().putString(KEY_UPDATE_SKIPPED, value).apply()

    private companion object {
        const val KEY_HOME = "home_site"
        const val KEY_START = "start_page"
        const val KEY_LAST_URL = "last_url"
        const val KEY_DESKTOP_UA = "desktop_ua"
        const val KEY_TOOLBAR_HIDDEN = "toolbar_hidden"
        const val KEY_UPDATE_CHECK = "update_last_check"
        const val KEY_UPDATE_SKIPPED = "update_skipped"
    }
}
