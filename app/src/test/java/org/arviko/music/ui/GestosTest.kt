package org.arviko.music.ui

import android.content.ComponentName
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.arviko.music.MusicViewModel
import org.arviko.music.data.Settings
import org.arviko.music.data.Song
import org.arviko.music.player.PlaybackService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "es-w360dp-h800dp-xhdpi")
class GestosTest {
    @get:Rule val regla = createComposeRule()

    @After fun restaurar() = Settings.setOldPhone(false)

    private fun posturasDurante(ms: Long, base: MascotMood): List<String> {
        regla.mainClock.autoAdvance = false
        regla.setContent { ArvikoTheme { MascotTocable(base) } }
        val vistas = mutableListOf<String>()
        repeat((ms / 500).toInt()) {
            regla.mainClock.advanceTimeBy(500)
            val ahora = regla.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription), useUnmergedTree = true)
                .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].first()
            if (vistas.lastOrNull() != ahora) vistas += ahora
        }
        return vistas
    }

    @Test fun tranquilaHaceGestosSinRepetirElAnterior() {
        val gestos = posturasDurante(300_000, MascotMood.Greeting).filter { it != MascotMood.Greeting.descripcion }
        assertTrue("solo hizo $gestos", gestos.size >= 15)
        assertTrue("repitió: $gestos", gestos.zipWithNext().none { (a, b) -> a == b })
    }

    @Test fun mientrasDuermeNoGesticula() =
        assertEquals(listOf(MascotMood.Sleeping.descripcion), posturasDurante(60_000, MascotMood.Sleeping))

    @Test fun enUnTelefonoViejoSeQuedaQuieta() {
        Settings.setOldPhone(true)
        assertEquals(listOf(MascotMood.Greeting.descripcion), posturasDurante(60_000, MascotMood.Greeting))
    }

    @Test fun tocarLaBarraAbreElReproductorYSoloElBotonLoHaceSonar() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        val hecho = mutableListOf<String>()
        val vm = MusicViewModel(app)
        regla.setContent { ArvikoTheme { MiniPlayer(vm, Song(1, "Guitarra", "Maxxo", "", 0, 180_000), { hecho += "suena" }, { hecho += "abre" }) } }
        regla.onNodeWithText("Guitarra", useUnmergedTree = true).performClick()
        assertEquals(listOf("abre"), hecho)
        regla.onNodeWithContentDescription("Reanudar").performClick()
        assertEquals(listOf("abre", "suena"), hecho)
    }

    // El reproductor se abre al tocar la canción, cuando Telegram aún no ha dicho cuánto dura.
    @Test fun laBarraSaltaAlPuntoTocadoAunqueLaDuracionLlegueTarde() {
        var total by mutableLongStateOf(1L)
        val saltos = mutableListOf<Long>()
        regla.setContent {
            val duracion = total
            ArvikoTheme { WaveSeekBar({ 0f }, null, false, false, Modifier, {}) { saltos += (it * duracion).toLong() } }
        }
        val barra = regla.onNodeWithContentDescription("Avance de la canción")
        barra.performTouchInput { click(center) }
        total = 100_000
        regla.waitForIdle()
        saltos.clear()
        barra.performTouchInput { click(centerRight.copy(x = width * 0.75f)) }
        barra.performTouchInput { down(center.copy(x = width * 0.8f)); moveTo(center); moveTo(center.copy(x = width * 0.25f)); up() }
        assertEquals(listOf(75L, 25L), saltos.map { (it + 500) / 1000 })
    }
}
