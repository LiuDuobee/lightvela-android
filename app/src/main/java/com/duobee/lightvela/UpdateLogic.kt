package com.duobee.lightvela

import org.json.JSONObject
import java.net.URI

/** 语义版本 MAJOR.MINOR[.PATCH][-prerelease][+build]，可带 v 前缀。 */
data class SemVer(val major: Int, val minor: Int, val patch: Int, val pre: String?) : Comparable<SemVer> {

    override fun compareTo(other: SemVer): Int {
        compareValuesBy(this, other, SemVer::major, SemVer::minor, SemVer::patch).let { if (it != 0) return it }
        // 正式版 > 同号预发布版
        if (pre == null || other.pre == null) return (pre == null).compareTo(other.pre == null)
        val a = pre.split('.')
        val b = other.pre.split('.')
        for (i in 0 until minOf(a.size, b.size)) {
            val x = a[i].toIntOrNull()
            val y = b[i].toIntOrNull()
            val c = when {
                x != null && y != null -> x.compareTo(y)
                x != null -> -1
                y != null -> 1
                else -> a[i].compareTo(b[i])
            }
            if (c != 0) return c
        }
        return a.size.compareTo(b.size)
    }

    companion object {
        private val PATTERN = Regex("""[vV]?(\d{1,9})\.(\d{1,9})(?:\.(\d{1,9}))?(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?""")

        fun parse(s: String?): SemVer? {
            val m = PATTERN.matchEntire(s?.trim() ?: return null) ?: return null
            return SemVer(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toIntOrNull() ?: 0, m.groupValues[4].ifEmpty { null })
        }
    }
}

/** 一个可安装的 Release：只有带 app-release.apk 资产的才算。 */
data class ReleaseInfo(
    val tag: String,
    val version: SemVer,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
    /** 小写十六进制；通过校验只需命中其中一个。空表示 Release 没给 SHA-256。 */
    val sha256: Set<String>,
)

/** 应用内更新的纯逻辑：只认本仓库的 GitHub Releases。 */
object UpdateLogic {
    const val REPO = "LiuDuobee/lightvela-android"
    const val LATEST_URL = "https://api.github.com/repos/$REPO/releases/latest"
    const val APK_NAME = "app-release.apk"
    const val CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L

    private const val DOWNLOAD_PREFIX = "/$REPO/releases/download/"
    private val HEX64 = Regex("""(?<![0-9a-fA-F])[0-9a-fA-F]{64}(?![0-9a-fA-F])""")
    private val SHA_LABEL = Regex("""sha-?256""", RegexOption.IGNORE_CASE)
    private val CERT_LABEL = Regex("""证书|公钥|签名|cert|signer|public key""", RegexOption.IGNORE_CASE)

    /** remote 比 current 新才返回 true；任一方不是合法版本号都返回 false。 */
    fun isNewer(remote: String?, current: String?): Boolean {
        val r = SemVer.parse(remote) ?: return false
        val c = SemVer.parse(current) ?: return false
        return r > c
    }

    fun shouldAutoCheck(lastCheck: Long, now: Long): Boolean = now - lastCheck !in 0 until CHECK_INTERVAL_MS

    /** 下载只允许 https 的 GitHub 官方域名（含资产跳转到的 *.githubusercontent.com）。 */
    fun isAllowedUrl(url: String?): Boolean {
        val uri = runCatching { URI(url ?: return false) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", true) || uri.userInfo != null) return false
        val host = uri.host?.lowercase() ?: return false
        return host == "github.com" || host == "api.github.com" || host.endsWith(".githubusercontent.com")
    }

    /** 资产的下载地址必须是本仓库的 Release 资产。 */
    fun isRepoAssetUrl(url: String?): Boolean {
        if (!isAllowedUrl(url)) return false
        val uri = URI(url!!)
        return uri.host.equals("github.com", true) && uri.path.orEmpty().startsWith(DOWNLOAD_PREFIX)
    }

    /** 解析 releases/latest 的 JSON；草稿、预发布、版本号非法、没有 app-release.apk 资产都返回 null。 */
    fun parseRelease(json: String): ReleaseInfo? = runCatching {
        val o = JSONObject(json)
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
        val tag = o.getString("tag_name")
        val version = SemVer.parse(tag) ?: return null
        val notes = if (o.isNull("body")) "" else o.optString("body")
        val assets = o.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            if (a.optString("name") != APK_NAME) continue
            if (a.optString("state", "uploaded") != "uploaded") continue
            val url = a.optString("browser_download_url")
            val size = a.optLong("size", -1)
            if (size <= 0 || !isRepoAssetUrl(url)) continue
            val hashes = sha256FromNotes(notes).toMutableSet()
            val digest = if (a.isNull("digest")) "" else a.optString("digest")
            if (digest.startsWith("sha256:", true)) HEX64.matchEntire(digest.substring(7))?.let { hashes.add(it.value.lowercase()) }
            return ReleaseInfo(tag, version, notes, url, size, hashes)
        }
        null
    }.getOrNull()

    /** 说明里标了 SHA-256 的 64 位十六进制串；证书 / 公钥指纹那几行不算。 */
    fun sha256FromNotes(notes: String): Set<String> =
        notes.lineSequence()
            .filter { SHA_LABEL.containsMatchIn(it) && !CERT_LABEL.containsMatchIn(it) }
            .flatMap { HEX64.findAll(it) }
            .map { it.value.lowercase() }
            .toSet()

    /** 文件大小必须一致；Release 给了 SHA-256 时哈希也必须命中。返回 null 表示通过，否则是原因。 */
    fun verify(release: ReleaseInfo, actualSize: Long, actualSha256: String): String? = when {
        actualSize != release.apkSize -> "size"
        release.sha256.isNotEmpty() && actualSha256.lowercase() !in release.sha256 -> "sha256"
        else -> null
    }

    /** 对话框里显示的说明摘要：去掉「校验」一节、表格和 Markdown 标记，截断到 maxChars。 */
    fun summary(notes: String, maxChars: Int = 600): String {
        val lines = mutableListOf<String>()
        for (raw in notes.lines()) {
            val line = raw.trim()
            if (line.startsWith("#") && line.contains("校验")) break
            if (line.startsWith("|")) continue
            lines += line.replace(Regex("""^#+\s*"""), "").replace("**", "").replace("`", "")
        }
        val text = lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
        return if (text.length <= maxChars) text else text.take(maxChars).trimEnd() + "…"
    }
}
