package com.duobee.lightvela

import android.content.res.Configuration
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.children
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.materialswitch.MaterialSwitch

class SettingsActivity : AppCompatActivity() {
    private lateinit var updater: Updater

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        // 状态栏图标随深浅色切换，浅色背景上不再是白图标
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
        val prefs = Prefs(this)
        updater = Updater(this)

        val toolbar = findViewById<MaterialToolbar>(R.id.settings_toolbar)
        toolbar.setNavigationOnClickListener { finish() }
        toolbar.children.filterIsInstance<ImageButton>().forEach(Motion::pressable)
        if (savedInstanceState == null) Motion.stagger(sections(findViewById(R.id.settings_list)))

        val group = findViewById<RadioGroup>(R.id.home_group)
        group.check(if (prefs.homeSite == HomeSite.CN) R.id.home_cn else R.id.home_intl)
        group.setOnCheckedChangeListener { _, id ->
            prefs.homeSite = if (id == R.id.home_intl) HomeSite.INTL else HomeSite.CN
            toast(getString(R.string.home_changed, prefs.homeSite.label))
        }

        val startIds = mapOf(StartPage.CHAT to R.id.start_chat, StartPage.SITE to R.id.start_site, StartPage.LAST to R.id.start_last)
        val startGroup = findViewById<RadioGroup>(R.id.start_group)
        startGroup.check(startIds.getValue(prefs.startPage))
        startGroup.setOnCheckedChangeListener { _, id ->
            prefs.startPage = startIds.entries.first { it.value == id }.key
            toast(getString(R.string.start_changed))
        }

        val desktop = findViewById<MaterialSwitch>(R.id.desktop_switch)
        desktop.isChecked = prefs.desktopUa
        desktop.setOnCheckedChangeListener { _, checked -> prefs.desktopUa = checked }

        findViewById<TextView>(R.id.btn_clear_cookies).setOnClickListener {
            ShellDialog.show(
                this,
                title = getString(R.string.clear_cookies),
                message = getString(R.string.clear_cookies_confirm),
                positive = getString(R.string.clear),
                onPositive = ::clearCookies,
                negative = getString(android.R.string.cancel),
            )
        }
        findViewById<TextView>(R.id.btn_clear_cache).setOnClickListener {
            // WebView 缓存是应用级的，用临时实例清除即可
            WebView(this).apply { clearCache(true); destroy() }
            toast(getString(R.string.cache_cleared))
        }

        findViewById<TextView>(R.id.btn_check_update).setOnClickListener { updater.manualCheck() }

        findViewById<TextView>(R.id.about_version).text =
            getString(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
    }

    override fun onDestroy() {
        updater.destroy()
        super.onDestroy()
    }

    /** 列表按「标题 + 卡片」分组，一组算一项。 */
    private fun sections(list: ViewGroup): List<List<View>> = list.children.toList().chunked(2)

    private fun clearCookies() {
        WebStorage.getInstance().deleteAllData()
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
            toast(getString(R.string.cookies_cleared))
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
