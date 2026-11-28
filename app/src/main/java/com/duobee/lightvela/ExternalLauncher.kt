package com.duobee.lightvela

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.net.URISyntaxException

/** 把链接交给外部 App / 系统浏览器；全部失败时 toast，绝不让 WebView 显示 ERR_UNKNOWN_URL_SCHEME。 */
class ExternalLauncher(private val context: Context) {

    fun openInBrowser(url: String): Boolean = start(
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE),
        failMessage = context.getString(R.string.no_browser),
    )

    fun launchScheme(url: String, scheme: String): Boolean = start(
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE),
        failMessage = context.getString(R.string.app_not_installed, UrlPolicy.appLabelForScheme(scheme)),
    )

    /**
     * intent:// 链接：解析后拉起；未安装则依次尝试 browser_fallback_url、应用商店，
     * 都不行再 toast。返回值为 fallback URL（需由调用方在 WebView 内加载）或 null。
     */
    fun launchIntentUri(url: String): String? {
        val intent = try {
            Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
        } catch (e: URISyntaxException) {
            toast(context.getString(R.string.bad_link))
            return null
        }
        // 安全：只允许拉起可被浏览器拉起的 Activity，不允许网页指定组件
        intent.addCategory(Intent.CATEGORY_BROWSABLE)
        intent.component = null
        intent.selector = null
        try {
            context.startActivity(intent)
            return null
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
        val fallback = intent.getStringExtra("browser_fallback_url")
        if (fallback != null) {
            val scheme = UrlPolicy.schemeOf(fallback)
            if (scheme == "http" || scheme == "https") return fallback
        }
        val label = UrlPolicy.appLabelForPackage(intent.`package`)
            ?: intent.scheme?.let { UrlPolicy.appLabelForScheme(it) }
            ?: context.getString(R.string.corresponding_app)
        toast(context.getString(R.string.app_not_installed, label))
        return null
    }

    private fun start(intent: Intent, failMessage: String): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        toast(failMessage)
        false
    } catch (_: SecurityException) {
        toast(failMessage)
        false
    }

    private fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
}
