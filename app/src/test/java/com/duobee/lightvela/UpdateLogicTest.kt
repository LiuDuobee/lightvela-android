package com.duobee.lightvela

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateLogicTest {
    private val sha = "f5419b1608eda04d209012f621a622c0d4562fad48aa07403998c3e3661b96b3"
    private val cert = "845a2dddb93fbc1d9a61d5cfe8af551feddf9dbad76381c529397b3af472a15c"
    private val apkUrl = "https://github.com/LiuDuobee/lightvela-android/releases/download/v0.2.0/app-release.apk"

    private fun asset(name: String = "app-release.apk", url: String = apkUrl, size: Long = 5223777, extra: String = "") =
        """{"name":"$name","state":"uploaded","size":$size,"browser_download_url":"$url"$extra}"""

    private fun release(tag: String = "v0.2.0", assets: String = asset(), body: String = "notes", extra: String = "") =
        """{"tag_name":"$tag","draft":false,"prerelease":false,"body":${org.json.JSONObject.quote(body)},"assets":[$assets]$extra}"""

    @Test
    fun newerVersion() {
        assertTrue(UpdateLogic.isNewer("0.2.0", "0.1.1"))
        assertTrue(UpdateLogic.isNewer("0.1.2", "0.1.1"))
        assertTrue(UpdateLogic.isNewer("1.0.0", "0.9.9"))
        // 按数值比，不按字符串比
        assertTrue(UpdateLogic.isNewer("0.10.0", "0.9.0"))
        assertTrue(UpdateLogic.isNewer("0.1.10", "0.1.9"))
    }

    @Test
    fun olderVersion() {
        assertFalse(UpdateLogic.isNewer("0.1.0", "0.1.1"))
        assertFalse(UpdateLogic.isNewer("0.9.0", "0.10.0"))
        assertFalse(UpdateLogic.isNewer("0.9.9", "1.0.0"))
    }

    @Test
    fun equalVersion() {
        assertFalse(UpdateLogic.isNewer("0.2.0", "0.2.0"))
        assertFalse(UpdateLogic.isNewer("v0.2.0", "0.2.0"))
        assertFalse(UpdateLogic.isNewer("0.2", "0.2.0"))
        assertFalse(UpdateLogic.isNewer("0.2.0+build5", "0.2.0"))
    }

    @Test
    fun vPrefix() {
        assertTrue(UpdateLogic.isNewer("v0.2.0", "0.1.1"))
        assertTrue(UpdateLogic.isNewer("V0.2.0", "v0.1.1"))
        assertFalse(UpdateLogic.isNewer("v0.1.0", "0.1.1"))
        assertEquals(SemVer(0, 2, 0, null), SemVer.parse(" v0.2.0 "))
    }

    @Test
    fun malformedVersionsAreNeverNewer() {
        for (bad in listOf(null, "", "v", "latest", "1", "1.2.3.4", "v1.x.0", "1..2", "-1.0.0", "0.2.0 beta", "９.0.0", "99999999999.0.0", "1.0.0\n2.0.0")) {
            assertNull("parse($bad)", SemVer.parse(bad))
            assertFalse("isNewer($bad)", UpdateLogic.isNewer(bad, "0.1.1"))
        }
        assertFalse(UpdateLogic.isNewer("9.9.9", "not-a-version"))
    }

    @Test
    fun prereleaseOrdering() {
        assertTrue(UpdateLogic.isNewer("0.2.0", "0.2.0-rc.1"))
        assertFalse(UpdateLogic.isNewer("0.2.0-rc.1", "0.2.0"))
        assertTrue(UpdateLogic.isNewer("0.2.0-rc.2", "0.2.0-rc.1"))
        assertTrue(UpdateLogic.isNewer("0.2.0-rc.10", "0.2.0-rc.9"))
        assertTrue(UpdateLogic.isNewer("0.2.0-rc.1", "0.1.9"))
    }

    @Test
    fun autoCheckInterval() {
        val h = 60 * 60 * 1000L
        assertTrue(UpdateLogic.shouldAutoCheck(0, 100 * h))
        assertFalse(UpdateLogic.shouldAutoCheck(100 * h, 100 * h + 6 * h - 1))
        assertTrue(UpdateLogic.shouldAutoCheck(100 * h, 100 * h + 6 * h))
        // 系统时间被往回调：重新检查
        assertTrue(UpdateLogic.shouldAutoCheck(100 * h, 99 * h))
    }

    @Test
    fun parsesReleaseWithApkAsset() {
        val r = UpdateLogic.parseRelease(release(body = "## 变化\n- 新功能"))!!
        assertEquals("v0.2.0", r.tag)
        assertEquals(SemVer(0, 2, 0, null), r.version)
        assertEquals(apkUrl, r.apkUrl)
        assertEquals(5223777L, r.apkSize)
        assertEquals("## 变化\n- 新功能", r.notes)
        assertTrue(r.sha256.isEmpty())
    }

    @Test
    fun onlyAppReleaseApkAssetCounts() {
        val others = listOf(
            asset(name = "app-debug.apk"),
            asset(name = "app-release.apk.sha256"),
            asset(name = "App-Release.apk"),
            asset(name = "source.zip"),
        ).joinToString(",")
        assertNull(UpdateLogic.parseRelease(release(assets = others)))
        assertNull(UpdateLogic.parseRelease(release(assets = "")))
        // 混在其他资产中间也能挑出来
        val r = UpdateLogic.parseRelease(release(assets = "$others,${asset(size = 42)}"))
        assertEquals(42L, r?.apkSize)
    }

    @Test
    fun rejectsUnusableReleases() {
        assertNull(UpdateLogic.parseRelease("not json"))
        assertNull(UpdateLogic.parseRelease("""{"message":"Not Found","status":"404"}"""))
        assertNull(UpdateLogic.parseRelease(release(tag = "nightly")))
        assertNull(UpdateLogic.parseRelease(release(assets = asset(size = 0))))
        assertNull(UpdateLogic.parseRelease(release().replace("\"draft\":false", "\"draft\":true")))
        assertNull(UpdateLogic.parseRelease(release().replace("\"prerelease\":false", "\"prerelease\":true")))
        assertNull(UpdateLogic.parseRelease(release(assets = asset().replace("uploaded", "starter"))))
    }

    @Test
    fun rejectsAssetsOutsideThisRepoOrGitHub() {
        for (url in listOf(
            "https://evil.example.com/LiuDuobee/lightvela-android/releases/download/v0.2.0/app-release.apk",
            "http://github.com/LiuDuobee/lightvela-android/releases/download/v0.2.0/app-release.apk",
            "https://github.com/Someone/else/releases/download/v0.2.0/app-release.apk",
            "https://github.com.evil.com/LiuDuobee/lightvela-android/releases/download/v0.2.0/app-release.apk",
            "https://github.com@evil.com/LiuDuobee/lightvela-android/releases/download/v0.2.0/app-release.apk",
            "https://objects.githubusercontent.com/LiuDuobee/lightvela-android/releases/download/v0.2.0/app-release.apk",
            "",
        )) assertNull(url, UpdateLogic.parseRelease(release(assets = asset(url = url))))
    }

    @Test
    fun allowedHosts() {
        assertTrue(UpdateLogic.isAllowedUrl(UpdateLogic.LATEST_URL))
        assertTrue(UpdateLogic.isAllowedUrl(apkUrl))
        assertTrue(UpdateLogic.isAllowedUrl("https://objects.githubusercontent.com/github-production-release-asset/x?sig=1"))
        assertTrue(UpdateLogic.isAllowedUrl("https://release-assets.githubusercontent.com/x"))
        assertFalse(UpdateLogic.isAllowedUrl("http://objects.githubusercontent.com/x"))
        assertFalse(UpdateLogic.isAllowedUrl("https://githubusercontent.com.evil.com/x"))
        assertFalse(UpdateLogic.isAllowedUrl("https://evilgithubusercontent.com/x"))
        assertFalse(UpdateLogic.isAllowedUrl("https://evilgithub.com/x"))
        assertFalse(UpdateLogic.isAllowedUrl("https://gist.github.com/x"))
        assertFalse(UpdateLogic.isAllowedUrl("file:///sdcard/app-release.apk"))
        assertFalse(UpdateLogic.isAllowedUrl("not a url"))
        assertFalse(UpdateLogic.isAllowedUrl(null))
    }

    @Test
    fun sha256ComesFromNotesButNotFromCertificateRows() {
        val notes = """
            ## 校验
            | 项 | 值 |
            | --- | --- |
            | 大小 | 5,223,777 B |
            | SHA-256 | `${sha.uppercase()}` |
            | 证书 SHA-256 | `$cert` |
            | 证书 SHA-1 | `81cf84e300377cda3f6a33dd1f5d5699252f0e40` |
        """.trimIndent()
        assertEquals(setOf(sha), UpdateLogic.sha256FromNotes(notes))
        assertEquals(setOf(sha), UpdateLogic.parseRelease(release(body = notes))!!.sha256)
        assertTrue(UpdateLogic.sha256FromNotes("commit ${"a".repeat(64)} without label").isEmpty())
        assertTrue(UpdateLogic.sha256FromNotes("SHA256: ${"a".repeat(63)}").isEmpty())
        assertEquals(setOf("b".repeat(64)), UpdateLogic.sha256FromNotes("sha256: ${"b".repeat(64)}"))
    }

    @Test
    fun assetDigestFieldIsUsedToo() {
        val r = UpdateLogic.parseRelease(release(assets = asset(extra = ""","digest":"sha256:$sha"""")))!!
        assertEquals(setOf(sha), r.sha256)
        assertNotNull(UpdateLogic.parseRelease(release(assets = asset(extra = ""","digest":null"""))))
    }

    @Test
    fun verifyChecksSizeAndHash() {
        val noHash = UpdateLogic.parseRelease(release())!!
        assertNull(UpdateLogic.verify(noHash, 5223777, "whatever"))
        assertEquals("size", UpdateLogic.verify(noHash, 5223776, sha))

        val withHash = UpdateLogic.parseRelease(release(body = "SHA-256: $sha"))!!
        assertNull(UpdateLogic.verify(withHash, 5223777, sha.uppercase()))
        assertEquals("sha256", UpdateLogic.verify(withHash, 5223777, cert))
        assertEquals("size", UpdateLogic.verify(withHash, 1, sha))
    }

    @Test
    fun summaryDropsChecksumSectionAndMarkup() {
        val notes = "## 变化\n- **图标**换成 `官方` 图标\n\n\n\n| a | b |\n## 校验\n| SHA-256 | $sha |"
        assertEquals("变化\n- 图标换成 官方 图标", UpdateLogic.summary(notes))
        assertEquals("", UpdateLogic.summary(""))
        val long = UpdateLogic.summary("字".repeat(1000), maxChars = 50)
        assertEquals(51, long.length)
        assertTrue(long.endsWith("…"))
    }
}
