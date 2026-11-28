package com.duobee.lightvela

import java.util.Base64

object FileNames {
    private val ILLEGAL = Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]")

    /** 去掉路径分隔符和非法字符，避免写出 Downloads 目录；空名退回 [fallback]。 */
    fun sanitize(name: String?, fallback: String = "download"): String {
        val cleaned = name.orEmpty()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(ILLEGAL, "_")
            .trim()
            .trim('.')
            .take(150)
        return cleaned.ifEmpty { fallback }
    }

    /** 文件名没有扩展名时补上 [extension]（不带点）。 */
    fun ensureExtension(name: String, extension: String?): String {
        if (extension.isNullOrBlank()) return name
        val hasExt = name.substringAfterLast('.', "").isNotEmpty() && name.contains('.')
        return if (hasExt) name else "$name.$extension"
    }

    data class DataUrl(val mimeType: String, val bytes: ByteArray)

    /** 解析 data: URL（支持 base64 与百分号编码两种）；格式不对返回 null。 */
    fun parseDataUrl(url: String): DataUrl? {
        if (!url.startsWith("data:", ignoreCase = true)) return null
        val comma = url.indexOf(',')
        if (comma < 0) return null
        val meta = url.substring(5, comma)
        val payload = url.substring(comma + 1)
        val parts = meta.split(';')
        val mime = parts.firstOrNull()?.trim()?.ifEmpty { null } ?: "text/plain"
        val isBase64 = parts.drop(1).any { it.trim().equals("base64", ignoreCase = true) }
        return try {
            val raw = percentDecode(payload)
            val bytes = if (isBase64) {
                Base64.getDecoder().decode(String(raw, Charsets.US_ASCII).filterNot { it.isWhitespace() })
            } else {
                raw
            }
            DataUrl(mime.lowercase(), bytes)
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /** `%XX` 直接还原为原始字节（不经 UTF-8 中转，二进制内容不损坏），其余字符按 UTF-8 编码；`+` 保持原样。 */
    private fun percentDecode(s: String): ByteArray {
        val out = java.io.ByteArrayOutputStream(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '%') {
                require(i + 2 < s.length) { "bad escape" }
                val hi = Character.digit(s[i + 1], 16)
                val lo = Character.digit(s[i + 2], 16)
                require(hi >= 0 && lo >= 0) { "bad escape" }
                out.write(hi * 16 + lo)
                i += 3
            } else {
                val end = if (Character.isHighSurrogate(c) && i + 1 < s.length) i + 2 else i + 1
                out.write(s.substring(i, end).toByteArray(Charsets.UTF_8))
                i = end
            }
        }
        return out.toByteArray()
    }
}
