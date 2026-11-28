package com.duobee.lightvela

import com.duobee.lightvela.MediaPermissions.AUDIO_CAPTURE
import com.duobee.lightvela.MediaPermissions.VIDEO_CAPTURE
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaPermissionsTest {
    @Test
    fun mapsOnlyMicAndCamera() {
        val map = MediaPermissions.androidPermissionsFor(
            arrayOf(AUDIO_CAPTURE, VIDEO_CAPTURE, "android.webkit.resource.MIDI_SYSEX"),
        )
        assertEquals(mapOf(AUDIO_CAPTURE to MediaPermissions.RECORD_AUDIO, VIDEO_CAPTURE to MediaPermissions.CAMERA), map)
    }

    @Test
    fun grantsOnlyResourcesWithAndroidPermission() {
        val granted = MediaPermissions.grantable(arrayOf(AUDIO_CAPTURE, VIDEO_CAPTURE)) { it == MediaPermissions.RECORD_AUDIO }
        assertArrayEquals(arrayOf(AUDIO_CAPTURE), granted)
        assertArrayEquals(emptyArray<String>(), MediaPermissions.grantable(arrayOf(AUDIO_CAPTURE)) { false })
    }
}
