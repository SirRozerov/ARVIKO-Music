package org.arviko.music.data

import android.app.Application
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SoloWifiTest {
    private val app = RuntimeEnvironment.getApplication()
    private val prefs get() = app.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    private fun alAbrir(guardado: Boolean?): Pair<Boolean, Boolean> {
        prefs.edit().clear().apply { guardado?.let { putBoolean("descargasSoloWifi", it) } }.commit()
        // Settings solo lee al arrancar la app: se le hace olvidar que ya arrancó.
        Settings::class.java.getDeclaredField("prefs").apply { isAccessible = true }.set(null, null)
        Settings.init(app)
        return Settings.descargasSoloWifi.value to Settings.aceptoGastarDatos
    }

    @Test fun vieneApagadoSinTocarLoQueSeEligioAMano() {
        assertEquals("sin tocar: baja con datos, pero lo que suena no pasa solo a los datos", false to false, alAbrir(null))
        assertEquals("encendido a mano", true to false, alAbrir(true))
        assertEquals("apagado a mano", false to true, alAbrir(false))
    }

    @Test fun losDemasAjustesDeWifiSiguenEncendidos() {
        alAbrir(null)
        assertEquals(listOf(true, true), listOf(Settings.tgSoloWifi, Settings.lyricsWifi).map { it.value })
    }

    @Test fun laVersionNuevaSeMiraTambienConDatosSalvoQueSeEligieraOtraCosa() {
        val soloWifi = listOf(null, true, false).map { guardado ->
            prefs.edit().clear().apply { guardado?.let { putBoolean("updWifi", it) } }.commit()
            Settings::class.java.getDeclaredField("prefs").apply { isAccessible = true }.set(null, null)
            Settings.init(app)
            Settings.updWifi.value
        }
        assertEquals("sin tocar, encendido a mano, apagado a mano", listOf(false, true, false), soloWifi)
    }
}
