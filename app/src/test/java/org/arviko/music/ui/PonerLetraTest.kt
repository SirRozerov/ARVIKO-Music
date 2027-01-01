package org.arviko.music.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlinx.coroutines.flow.MutableStateFlow
import org.arviko.music.App
import org.arviko.music.clip.EstadoClip
import org.arviko.music.data.*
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
class PonerLetraTest {
    @get:Rule val regla = createComposeRule()
    private val app get() = RuntimeEnvironment.getApplication() as App
    private val song = Song(1, "Café con lluvia", "Trío Azotea", "Azotea", 1, 204_000, 0, "/no-existe.mp3")
    private var abierta by mutableStateOf(true)

    @Suppress("UNCHECKED_CAST") @Before fun preparar() {
        shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, org.arviko.music.player.PlaybackService::class.java))
        android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        for (d in listOf("letras", "letras-a-medias")) File(app.filesDir, d).deleteRecursively()
        (app.clips.javaClass.getDeclaredField("_estado").apply { isAccessible = true }.get(app.clips) as MutableStateFlow<EstadoClip>).value = EstadoClip.Eligiendo
    }

    private fun abrir() { abierta = true; regla.setContent { ArvikoTheme { if (abierta) ContenidoPonerLetra(song, true) { abierta = false } } } }
    private fun copiar(texto: String) = (app.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("letra", texto))
    private fun esperar(texto: String) = regla.waitUntil(5_000) { regla.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty() }
    private fun cerrada() = regla.waitUntil(5_000) { !abierta }

    @Test fun unLrcPegadoVaARepasarSeAfinaYSeGuarda() {
        copiar("[ar:Trío]\n[00:01.00]uno\n[00:02.00]dos"); abrir(); esperar("Pegar")
        regla.onNodeWithText("Pegar").performClick(); esperar("Repasar")
        regla.onNodeWithText("dos").performClick()
        regla.onNodeWithContentDescription("Esta línea 0,1 segundos más tarde").performClick()
        regla.onNodeWithText("0:02,1").assertExists()
        assertEquals("", Letras.texto(app, song.id))
        regla.onNodeWithText("Guardar").performClick(); cerrada()
        assertEquals("[00:01.00]uno\n[00:02.10]dos", Letras.texto(app, song.id))
        assertNull(Borradores.leer(app, song.id))
    }

    @Test fun escribirYGuardarSinTiempos() {
        abrir(); esperar("0 líneas")
        regla.onNodeWithContentDescription("Letra de la canción").performTextInput("uno\n\ndos")
        regla.onNodeWithText("2 líneas").assertExists()
        regla.onNodeWithText("Guardar sin tiempos").performClick(); cerrada()
        assertEquals("uno\n\ndos", Letras.texto(app, song.id)); assertNull(Borradores.leer(app, song.id))
    }

    @Test fun salirAMediasGuardaBorradorYLuegoOfreceSeguir() {
        Letras.guardar(app, song.id, "uno\ndos\ntres")
        abrir(); esperar("Sincronizar letra"); regla.onNodeWithText("1 de 3").assertExists()
        regla.onNodeWithContentDescription("Cerrar").performClick(); cerrada(); regla.waitForIdle()
        assertNull("sin cambios no hay borrador", Borradores.leer(app, song.id))
        Borradores.guardar(app, song.id, LetraAMano.desde("uno\ndos\ntres").marcar(1_000))
        abierta = true
        esperar("Dejaste esta letra a medias"); regla.onNodeWithText("Llevas 1 de 3 líneas a tiempo.").assertExists()
        regla.onNodeWithText("Seguir").performClick(); esperar("2 de 3")
        regla.onNodeWithContentDescription("Cerrar").performClick(); cerrada()
        assertEquals("uno\ndos\ntres", Letras.texto(app, song.id))
    }

    @Test fun siLaCancionNoSuenaLoDiceYNoDejaMarcar() {
        Letras.guardar(app, song.id, "uno\ndos")
        abrir(); esperar("Este teléfono no puede hacer sonar esta canción.")
        regla.onNodeWithText("Toca cuando empiece").assertDoesNotExist(); regla.onNodeWithText("1 de 2").assertExists()
    }

    @Test fun empezarDeNuevoDejaElTexto() {
        Borradores.guardar(app, song.id, LetraAMano.desde("uno\ndos").marcar(1_000))
        abrir(); esperar("Empezar de nuevo"); regla.onNodeWithText("Empezar de nuevo").performClick()
        esperar("2 líneas"); regla.onNodeWithText("Sincronizar").performClick(); esperar("1 de 2")
    }

    @Test fun enCompartirLetraGrandeOfreceLoQueFalta() {
        var letra by mutableStateOf<Letra?>(null)
        var s by mutableStateOf(song)
        regla.setContent { ArvikoTheme { ContenidoCompartir(s, letra, 0) {} } }
        regla.onNodeWithText("Video").performClick()
        regla.onNodeWithText("Sin letra").assertExists()
        letra = Letra(listOf(Linea(0, "uno")), false); regla.waitForIdle()
        regla.onNodeWithText("Sin letra").assertDoesNotExist(); regla.onNodeWithText("Falta ponerla a tiempo").assertExists()
        regla.onNodeWithText("Sincronizar").assertExists()
        letra = null; regla.waitForIdle()
        regla.onNodeWithText("Ponerla").performScrollTo().performClick(); esperar("Poner la letra")
        regla.onNodeWithContentDescription("Volver").performClick(); regla.waitForIdle()
        regla.onNodeWithText("Elige el trozo").assertExists()
        letra = Letra(listOf(Linea(0, "uno")), true); regla.waitForIdle()
        regla.onNodeWithText("Letra grande").performScrollTo().performClick()
        assertEquals(org.arviko.music.clip.EstiloClip.Letra, Settings.estiloClip.value)
    }
}
