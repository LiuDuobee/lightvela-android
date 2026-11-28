package com.duobee.lightvela

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNamesTest {
    @Test
    fun sanitizeStripsPathsAndIllegalChars() {
        assertEquals("passwd", FileNames.sanitize("../../etc/passwd"))
        assertEquals("a_b_c.txt", FileNames.sanitize("a:b*c.txt"))
        assertEquals("evil.sh", FileNames.sanitize("..\\..\\evil.sh"))
        assertEquals("download", FileNames.sanitize(""))
        assertEquals("download", FileNames.sanitize(null))
        assertEquals("报告.pdf", FileNames.sanitize("报告.pdf"))
    }

    @Test
    fun ensureExtension() {
        assertEquals("file.png", FileNames.ensureExtension("file", "png"))
        assertEquals("file.jpg", FileNames.ensureExtension("file.jpg", "png"))
        assertEquals("file", FileNames.ensureExtension("file", null))
    }

    @Test
    fun parseBase64DataUrl() {
        val d = FileNames.parseDataUrl("data:image/png;base64,AAEC")!!
        assertEquals("image/png", d.mimeType)
        assertArrayEquals(byteArrayOf(0, 1, 2), d.bytes)
    }

    @Test
    fun parsePercentEncodedDataUrl() {
        val d = FileNames.parseDataUrl("data:,Hello%2C%20World")!!
        assertEquals("text/plain", d.mimeType)
        assertEquals("Hello, World", String(d.bytes))
    }

    @Test
    fun percentEncodedBinaryKeepsRawBytes() {
        val d = FileNames.parseDataUrl("data:application/octet-stream,%FF%00%80a%E4%BD%A0")!!
        assertArrayEquals(byteArrayOf(-1, 0, -128, 'a'.code.toByte(), -28, -67, -96), d.bytes)
        assertEquals("1+1", String(FileNames.parseDataUrl("data:,1+1")!!.bytes))
        assertEquals("你", String(FileNames.parseDataUrl("data:,你")!!.bytes))
    }

    @Test
    fun base64PayloadMayBePercentEncoded() {
        val d = FileNames.parseDataUrl("data:text/plain;base64,aGk%3D")!!
        assertEquals("hi", String(d.bytes))
    }

    @Test
    fun largeDataUrlsDecodeCorrectlyAndQuickly() {
        val bytes = ByteArray(8 * 1024 * 1024) { (it * 31 + 7).toByte() }
        val b64 = "data:application/octet-stream;base64," + java.util.Base64.getEncoder().encodeToString(bytes)
        var t0 = System.nanoTime()
        assertArrayEquals(bytes, FileNames.parseDataUrl(b64)!!.bytes)
        val b64Ms = (System.nanoTime() - t0) / 1_000_000

        val sb = StringBuilder("data:application/octet-stream,")
        val hex = "0123456789ABCDEF"
        val small = bytes.copyOf(4 * 1024 * 1024)
        for (x in small) { val v = x.toInt() and 0xff; sb.append('%').append(hex[v shr 4]).append(hex[v and 15]) }
        t0 = System.nanoTime()
        assertArrayEquals(small, FileNames.parseDataUrl(sb.toString())!!.bytes)
        val pctMs = (System.nanoTime() - t0) / 1_000_000
        println("dataUrlPerf base64_8MB=${b64Ms}ms percent_4MB=${pctMs}ms")
        assertTrue("base64 8MB took ${b64Ms}ms", b64Ms < 3000)
        assertTrue("percent 4MB took ${pctMs}ms", pctMs < 3000)
    }

    @Test
    fun rejectsMalformedDataUrl() {
        assertNull(FileNames.parseDataUrl("data:,bad%G1"))
        assertNull(FileNames.parseDataUrl("data:,bad%4"))
        assertNull(FileNames.parseDataUrl("https://x"))
        assertNull(FileNames.parseDataUrl("data:image/png;base64"))
        assertNull(FileNames.parseDataUrl("data:image/png;base64,@@@"))
    }
}
