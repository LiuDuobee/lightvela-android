package com.duobee.lightvela

import com.duobee.lightvela.UrlPolicy.Decision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlPolicyTest {

    // ---- 同域：留在 WebView ----

    @Test
    fun lightvelaSitesStayInWebView() {
        listOf(
            "https://lightvela.com/",
            "https://lightvela.com/console?tab=agents",
            "https://www.lightvela.com/login",
            "https://lightvela.ai/",
            "https://app.lightvela.ai/chat#x",
            "HTTPS://LIGHTVELA.COM/",
            "https://lightvela.com:443/path",
            "https://lightvela.com./",
        ).forEach { assertEquals(it, Decision.LoadInWebView, UrlPolicy.decide(it)) }
    }

    @Test
    fun tencentLoginDomainsStayInWebView() {
        listOf(
            "https://open.weixin.qq.com/connect/qrconnect?appid=x",
            "https://graph.qq.com/oauth2.0/authorize?client_id=1",
            "https://xui.ptlogin2.qq.com/cgi-bin/xlogin",
            "https://ssl.ptlogin2.qq.com/jump",
            "https://cloud.tencent.com/login",
            "https://www.tencentcloud.com/account/login",
            "https://wx.tenpay.com/cgi-bin/mmpayweb-bin/checkmweb",
            "https://bucket-1250000000.cos.ap-guangzhou.myqcloud.com/file.zip",
        ).forEach { assertEquals(it, Decision.LoadInWebView, UrlPolicy.decide(it)) }
    }

    @Test
    fun webViewInternalSchemesStayInWebView() {
        listOf("about:blank", "data:text/html,hi", "blob:https://lightvela.com/uuid", "javascript:void(0)")
            .forEach { assertEquals(it, Decision.LoadInWebView, UrlPolicy.decide(it)) }
    }

    @Test
    fun subframeNavigationIsNeverHijacked() {
        assertEquals(Decision.LoadInWebView, UrlPolicy.decide("https://example.com/embed", isMainFrame = false))
    }

    // ---- 外链：跳系统浏览器 ----

    @Test
    fun thirdPartySitesOpenInBrowser() {
        listOf(
            "https://github.com/NousResearch/hermes-agent",
            "http://example.com/",
            "https://docs.python.org/3/",
            "https://www.baidu.com/s?wd=lightvela.com",
        ).forEach { assertEquals(it, Decision.OpenInBrowser, UrlPolicy.decide(it)) }
    }

    @Test
    fun lookalikeHostsAreTreatedAsExternal() {
        listOf(
            "https://lightvela.com.evil.com/",
            "https://evillightvela.com/",
            "https://notqq.com/",
            "https://lightvela.com@evil.com/",
            "https://evil.com\\@lightvela.com/",
            "https://evil.com/?next=https://lightvela.com/",
            "https://evil.com#lightvela.com",
        ).forEach { assertEquals(it, Decision.OpenInBrowser, UrlPolicy.decide(it)) }
    }

    // ---- 外部 scheme：拉起 App ----

    @Test
    fun customSchemesLaunchExternalApps() {
        assertEquals(Decision.LaunchExternalApp("weixin"), UrlPolicy.decide("weixin://dl/business/?t=abc"))
        assertEquals(Decision.LaunchExternalApp("mqqapi"), UrlPolicy.decide("mqqapi://forward/url?src_type=web"))
        assertEquals(Decision.LaunchExternalApp("mqq"), UrlPolicy.decide("mqq://im/chat"))
        assertEquals(Decision.LaunchExternalApp("alipays"), UrlPolicy.decide("alipays://platformapi/startapp"))
        assertEquals(Decision.LaunchExternalApp("tel"), UrlPolicy.decide("tel:10086"))
        assertEquals(Decision.LaunchExternalApp("mailto"), UrlPolicy.decide("mailto:a@b.c"))
        // 子框架里的外部 scheme 也要拉起，不能让 iframe 显示 ERR_UNKNOWN_URL_SCHEME
        assertEquals(Decision.LaunchExternalApp("weixin"), UrlPolicy.decide("weixin://x", isMainFrame = false))
    }

    @Test
    fun intentUrisAreLaunchedAsIntents() {
        assertEquals(
            Decision.LaunchIntentUri,
            UrlPolicy.decide("intent://scan/#Intent;scheme=weixin;package=com.tencent.mm;end"),
        )
        assertEquals(Decision.LaunchIntentUri, UrlPolicy.decide("INTENT://x#Intent;end"))
    }

    @Test
    fun localAndMalformedUrlsAreBlocked() {
        listOf("file:///sdcard/a.html", "content://com.x/1", "chrome://settings", "", "not a url", "https://")
            .forEach { assertEquals(it, Decision.Block, UrlPolicy.decide(it)) }
    }

    // ---- 辅助函数 ----

    @Test
    fun hostParsing() {
        assertEquals("lightvela.com", UrlPolicy.hostOf("https://user:pw@LightVela.com:8443/a?b#c"))
        assertEquals("evil.com", UrlPolicy.hostOf("https://lightvela.com@evil.com/"))
        assertEquals("[::1]", UrlPolicy.hostOf("http://[::1]:8080/"))
        assertNull(UrlPolicy.hostOf("weixin:foo"))
    }

    @Test
    fun isInAppUrlOnlyForHttpOnWhitelist() {
        assertTrue(UrlPolicy.isInAppUrl("https://lightvela.ai/x"))
        assertFalse(UrlPolicy.isInAppUrl("https://example.com/"))
        assertFalse(UrlPolicy.isInAppUrl("weixin://lightvela.com"))
    }

    @Test
    fun appLabels() {
        assertEquals("微信", UrlPolicy.appLabelForScheme("weixin"))
        assertEquals("QQ", UrlPolicy.appLabelForScheme("MQQAPI"))
        assertEquals("对应应用", UrlPolicy.appLabelForScheme("foo"))
        assertEquals("QQ", UrlPolicy.appLabelForPackage("com.tencent.mobileqq"))
        assertEquals("微信", UrlPolicy.appLabelForPackage("com.tencent.mm"))
        assertNull(UrlPolicy.appLabelForPackage(null))
    }
}
