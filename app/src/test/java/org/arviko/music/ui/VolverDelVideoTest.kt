package org.arviko.music.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.flow.MutableStateFlow
import org.arviko.music.App
import org.arviko.music.clip.EstadoClip
import org.arviko.music.clip.EstiloClip
import org.arviko.music.clip.FormaClip
import org.arviko.music.data.Letra
import org.arviko.music.data.Linea
import org.arviko.music.data.Settings
import org.arviko.music.data.Song
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "es-w405dp-h896dp-xhdpi")
class VolverDelVideoTest {
    @get:Rule val regla = createComposeRule()
    private val app get() = RuntimeEnvironment.getApplication() as App
    private val song = Song(1, "Café con lluvia", "Trío Azotea", "Azotea", 1, 204_000, 0, "/no-existe.mp3")
    private val letra = Letra(List(12) { Linea(it * 5_000L, "Línea $it") }, true)
    @Suppress("UNCHECKED_CAST") private val estado get() = app.clips.javaClass.getDeclaredField("_estado").apply { isAccessible = true }.get(app.clips) as MutableStateFlow<EstadoClip>

    @Before fun preparar() {
        shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, org.arviko.music.player.PlaybackService::class.java))
        android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        Settings.setEstiloClip(EstiloClip.Reproductor); Settings.setFormaClip(FormaClip.Vertical); Settings.setDuraClip(15_000)
        estado.value = EstadoClip.Eligiendo
    }

    private fun preparado() {
        regla.onNodeWithText("Video").performClick()
        regla.onNodeWithText("Cuadrado").performScrollTo().performClick()
        regla.onNodeWithText("Disco que gira").performScrollTo().performClick()
        regla.onNodeWithText("30 s").performScrollTo().performClick()
        regla.onNodeWithContentDescription("Empezar 1 segundo después").performScrollTo().performClick()
        regla.onNodeWithText("Añade un texto (opcional)").performScrollTo().performTextInput("Hola")
        regla.onNodeWithText("Listo").performClick()
        comprobar()
    }

    private fun comprobar() {
        regla.onNodeWithText("0:01 a 0:31").assertExists()
        regla.onNodeWithText("4 de 60").assertExists()
        assertEquals(FormaClip.Cuadrado, Settings.formaClip.value); assertEquals(EstiloClip.Disco, Settings.estiloClip.value); assertEquals(30_000L, Settings.duraClip.value)
    }

    @Test fun alVolverOGirarElEditorSigueComoEstaba() {
        val giro = StateRestorationTester(regla)
        giro.setContent { ArvikoTheme { ContenidoCompartir(song, letra, 0) {} } }
        preparado()
        estado.value = EstadoClip.Listo(1, "Café", File(app.cacheDir, "x.mp4"), 8_000, FormaClip.Cuadrado)
        regla.onNodeWithText("Tu video está listo").assertExists()
        giro.emulateSavedInstanceStateRestore()
        regla.onNodeWithText("Tu video está listo").assertExists()
        regla.onNodeWithText("Cambiar el video").performScrollTo().performClick()
        comprobar()
        giro.emulateSavedInstanceStateRestore()
        comprobar()
    }

    @Test fun atrasVuelveAlEditorYDesdeElEditorCierra() {
        var abierta by mutableStateOf(true)
        regla.setContent { ArvikoTheme { if (abierta) CompartirCancion(song, letra, 0) { abierta = false } } }
        fun atras() { regla.runOnUiThread { (org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed() }; regla.waitForIdle() }
        regla.onNodeWithText("Video").performClick()
        regla.onNodeWithText("30 s").performScrollTo().performClick()
        for (e in listOf(EstadoClip.Listo(1, "Café", File(app.cacheDir, "x.mp4"), 8_000, FormaClip.Vertical), EstadoClip.Creando(1, 0.5f))) {
            estado.value = e; regla.waitForIdle()
            atras()
            if (e is EstadoClip.Creando) estado.value = EstadoClip.Eligiendo
            regla.waitForIdle()
            assertTrue(abierta)
            assertEquals(EstadoClip.Eligiendo, estado.value)
            regla.onNodeWithText("Elige el trozo").assertExists()
            regla.onNodeWithText("0:00 a 0:30").assertExists()
        }
        atras()
        assertFalse(abierta)
    }

    @Test fun elBotonDeOirSeVeSinBajar() {
        regla.setContent { ArvikoTheme { ContenidoCompartir(song, letra, 0) {} } }
        regla.onNodeWithText("Video").performClick()
        regla.onNodeWithContentDescription("Oír el trozo").assertIsDisplayed()
        regla.onNodeWithText("Crear video").assertIsDisplayed()
    }

    @Test fun sinLetraSincronizadaNoSalenLineas() {
        regla.setContent { ArvikoTheme { ContenidoCompartir(song, Letra(letra.lineas, false), 0) {} } }
        regla.onNodeWithText("Video").performClick()
        regla.onNodeWithText("O toca la línea donde quieres que empiece").assertDoesNotExist()
    }

    @Test fun tocarUnaLineaEmpiezaAhi() {
        regla.setContent { ArvikoTheme { ContenidoCompartir(song, letra, 0) {} } }
        regla.onNodeWithText("Video").performClick()
        regla.onNodeWithText("Línea 2").performScrollTo().performClick()
        regla.onNodeWithText("0:10 a 0:25").assertExists()
    }

    @Test fun siElAudioNoDiceCuantoDuraNoOfreceUnTrozoDeUnSegundo() {
        regla.setContent { ArvikoTheme { ContenidoCompartir(song.copy(durationMs = 0), letra, 0) {} } }
        regla.onNodeWithText("Video").performClick()
        regla.waitUntil(5_000) { regla.onAllNodesWithText("No pude saber cuánto dura", substring = true).fetchSemanticsNodes().isNotEmpty() }
        regla.onNodeWithText("Crear video").assertDoesNotExist()
        regla.onNodeWithText("Foto").assertExists()
    }

    @Test fun siElAudioNoDiceCuantoDuraLoMideDelArchivo() {
        val hz = 8_000; val segundos = 12; val datos = hz * segundos * 2
        val wav = File(app.cacheDir, "doce.wav").apply {
            writeBytes(java.nio.ByteBuffer.allocate(44 + datos).order(java.nio.ByteOrder.LITTLE_ENDIAN).put("RIFF".toByteArray()).putInt(36 + datos).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(hz).putInt(hz * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(datos).array())
        }
        assertEquals(12_000L, org.arviko.music.clip.duracionDe(app, android.net.Uri.fromFile(wav)))
    }

    @Test fun mantenerPulsadoAvanzaRapidoYUnToqueEsUnSegundo() {
        regla.setContent { ArvikoTheme { ContenidoCompartir(song, letra, 0) {} } }
        regla.onNodeWithText("Video").performClick()
        val mas = regla.onNodeWithContentDescription("1 segundo más").performScrollTo()
        mas.performClick()
        assertEquals(16_000L, Settings.duraClip.value)
        regla.mainClock.advanceTimeBy(300)
        mas.performTouchInput { down(center) }
        regla.mainClock.advanceTimeBy(2_500)
        val apretado = Settings.duraClip.value
        mas.performTouchInput { up() }
        repeat(2) { regla.mainClock.advanceTimeByFrame() }
        val alSoltar = Settings.duraClip.value
        assertTrue(alSoltar - apretado <= 1_000)
        regla.mainClock.advanceTimeBy(1_000)
        assertTrue("$alSoltar", alSoltar in 28_000L..59_000L)
        assertEquals(alSoltar, Settings.duraClip.value)
        mas.performClick()
        assertEquals(alSoltar + 1_000, Settings.duraClip.value)
        mas.performTouchInput { down(center) }
        regla.mainClock.advanceTimeBy(9_000)
        mas.performTouchInput { up() }
        assertEquals(60_000L, Settings.duraClip.value)
    }

    @Test fun enUnaCancionCortaLaDuracionParaEnSuFinal() {
        Settings.setDuraClip(60_000)
        regla.setContent { ArvikoTheme { ContenidoCompartir(song.copy(durationMs = 47_300), letra, 0) {} } }
        regla.onNodeWithText("Video").performClick()
        regla.onNodeWithText("0:00 a 0:47").assertExists()
        regla.onNodeWithText("60 s").assertDoesNotExist()
        regla.onNodeWithText("30 s").performScrollTo().performClick()
        assertEquals(30_000L, Settings.duraClip.value)
    }
}
