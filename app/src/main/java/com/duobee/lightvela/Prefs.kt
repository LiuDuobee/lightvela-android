package com.duobee.lightvela

import android.content.Context

enum class HomeSite(val url: String, val label: String) {
    CN("https://lightvela.com/", "国内版 lightvela.com"),
    INTL("https://lightvela.ai/", "国际版 lightvela.ai"),
}

class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("lightvela", Context.MODE_PRIVATE)

    var homeSite: HomeSite
        get() = runCatching { HomeSite.valueOf(sp.getString(KEY_HOME, null) ?: "") }.getOrDefault(HomeSite.CN)
        set(value) = sp.edit().putString(KEY_HOME, value.name).apply()

    var desktopUa: Boolean
        get() = sp.getBoolean(KEY_DESKTOP_UA, false)
        set(value) = sp.edit().putBoolean(KEY_DESKTOP_UA, value).apply()

    var toolbarHidden: Boolean
        get() = sp.getBoolean(KEY_TOOLBAR_HIDDEN, false)
        set(value) = sp.edit().putBoolean(KEY_TOOLBAR_HIDDEN, value).apply()

    private companion object {
        const val KEY_HOME = "home_site"
        const val KEY_DESKTOP_UA = "desktop_ua"
        const val KEY_TOOLBAR_HIDDEN = "toolbar_hidden"
    }
}
