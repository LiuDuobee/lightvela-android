package com.duobee.lightvela

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun rejectsMalformedDataUrl() {
        assertNull(FileNames.parseDataUrl("https://x"))
        assertNull(FileNames.parseDataUrl("data:image/png;base64"))
        assertNull(FileNames.parseDataUrl("data:image/png;base64,@@@"))
    }
}
