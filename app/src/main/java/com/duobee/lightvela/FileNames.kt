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
            val bytes = if (isBase64) {
                Base64.getDecoder().decode(payload.filterNot { it.isWhitespace() })
            } else {
                java.net.URLDecoder.decode(payload.replace("+", "%2B"), "UTF-8").toByteArray(Charsets.UTF_8)
            }
            DataUrl(mime.lowercase(), bytes)
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}
