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
                Base64.getMimeDecoder().decode(raw).also { require(isStrictBase64(raw)) { "bad base64" } }
            } else {
                raw
            }
            DataUrl(mime.lowercase(), bytes)
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /** 只允许 base64 字母表、`=` 和空白（MIME 解码器会悄悄跳过其他字符，这里先拒绝）。 */
    private fun isStrictBase64(raw: ByteArray): Boolean = raw.all { b ->
        val c = b.toInt()
        c in 'A'.code..'Z'.code || c in 'a'.code..'z'.code || c in '0'.code..'9'.code ||
            c == '+'.code || c == '/'.code || c == '='.code || c == ' '.code || c == '\n'.code || c == '\r'.code || c == '\t'.code
    }

    /** `%XX` 还原为原始字节，其余内容按 UTF-8 字节原样拷贝；`+` 保持原样。整段一次编码、单次遍历，不逐字符分配。 */
    internal fun percentDecode(s: String): ByteArray {
        val src = s.toByteArray(Charsets.UTF_8)
        if (src.indexOf('%'.code.toByte()) < 0) return src
        val out = ByteArray(src.size)
        var n = 0
        var i = 0
        while (i < src.size) {
            val b = src[i]
            if (b == '%'.code.toByte()) {
                require(i + 2 < src.size) { "bad escape" }
                val hi = Character.digit(src[i + 1].toInt().toChar(), 16)
                val lo = Character.digit(src[i + 2].toInt().toChar(), 16)
                require(hi >= 0 && lo >= 0) { "bad escape" }
                out[n++] = (hi * 16 + lo).toByte()
                i += 3
            } else {
                out[n++] = b
                i++
            }
        }
        return out.copyOf(n)
    }
}
