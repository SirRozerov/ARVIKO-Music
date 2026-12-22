package org.arviko.music.player

import android.media.AudioDeviceInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuricularesTest {
    @Test fun soloAudifonos() {
        assertTrue(esAuricular(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26))
        assertTrue(esAuricular(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, 26))
        assertFalse(esAuricular(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, 33))
        assertFalse(esAuricular(AudioDeviceInfo.TYPE_HDMI, 33))
        assertFalse(esAuricular(26, 30))
        assertTrue(esAuricular(26, 31))
    }

    @Test fun arrancaSoloConColaEnPausaYActivado() {
        val bt = listOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        assertTrue(debeArrancar(true, true, false, bt, 33))
        assertFalse(debeArrancar(false, true, false, bt, 33))
        assertFalse(debeArrancar(true, false, false, bt, 33))
        assertFalse(debeArrancar(true, true, true, bt, 33))
        assertFalse(debeArrancar(true, true, false, listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER), 33))
    }
}
