package com.duobee.lightvela

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class UserAgentsTest {
    private val mobile = "Mozilla/5.0 (Linux; Android 14; sdk_gphone64_x86_64 Build/UE1A.230829.036; wv) " +
        "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/113.0.5672.136 Mobile Safari/537.36"

    @Test
    fun desktopUaDropsMobileMarkers() {
        assertEquals(
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/113.0.5672.136 Safari/537.36",
            UserAgents.desktopFrom(mobile),
        )
    }

    @Test
    fun desktopUaHasNoAndroidOrWv() {
        val ua = UserAgents.desktopFrom(mobile)
        assertFalse(ua.contains("Android"))
        assertFalse(ua.contains("; wv"))
        assertFalse(ua.contains("Mobile"))
    }
}
