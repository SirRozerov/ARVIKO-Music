package org.arviko.music.video

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import org.arviko.music.player.PlaybackService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/** Android rehace la pantalla al pasar a modo oscuro o cambiar la letra: el video no se puede cerrar ni parar. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "es-w411dp-h891dp-xhdpi")
class RehacerVideoTest {
    @get:Rule val regla = createEmptyComposeRule()

    private fun jugador(a: VideoActivity): Player = ReflectionHelpers.getField(a, "player")

    private fun rehacer(sonando: Boolean): Pair<VideoActivity, VideoActivity> {
        val app = RuntimeEnvironment.getApplication()
        // Robolectric avisa de una conexión sin nombre al servicio de música, y Media3 no la aguanta.
        shadowOf(app).setComponentNameAndServiceForBindService(ComponentName(app, PlaybackService::class.java), null)
        val pedido = Intent(Intent.ACTION_VIEW, Uri.parse("content://otra.app/video/1")).setClass(app, VideoActivity::class.java)
        val control = Robolectric.buildActivity(VideoActivity::class.java, pedido).setup()
        val vieja = control.get()
        jugador(vieja).playWhenReady = sonando
        control.recreate()
        return vieja to control.get()
    }

    @Test fun rehacerNoCierraElVideo() {
        val (vieja, nueva) = rehacer(sonando = true)
        assertFalse(vieja === nueva)
        assertFalse("la destruida comparte ventana con la nueva: terminarla cierra las dos", vieja.isFinishing)
        assertFalse(nueva.isFinishing)
    }

    @Test fun rehacerSigueComoEstaba() {
        assertEquals(true, jugador(rehacer(sonando = true).second).playWhenReady)
        assertEquals(false, jugador(rehacer(sonando = false).second).playWhenReady)
    }

    private fun abrirReel(): VideoActivity {
        val a = rehacer(sonando = true).second
        // El video de mentira ya falló al abrirse, y con un fallo no salen los botones.
        ReflectionHelpers.callInstanceMethod<Unit>(a, "setEstado", ClassParameter.from(EstadoVideo::class.java, EstadoVideo(titulo = "Reel")))
        medir(a, 720, 1280)
        return a
    }

    private fun medir(a: VideoActivity, ancho: Int, alto: Int) {
        regla.runOnUiThread { ReflectionHelpers.getField<Player.Listener>(a, "oyente").onVideoSizeChanged(VideoSize(ancho, alto)) }
        regla.waitForIdle()
    }

    @Test fun unReelSeRepiteSoloYLosDemasVideosNo() {
        val a = abrirReel()
        assertEquals(Player.REPEAT_MODE_ONE, jugador(a).repeatMode)
        medir(a, 1280, 720)
        assertEquals(Player.REPEAT_MODE_OFF, jugador(a).repeatMode)
    }

    @Test fun losBotonesDeUnReelSalenSoloAlTocar() {
        abrirReel()
        regla.onNodeWithContentDescription("Más opciones").assertDoesNotExist()
        regla.onRoot().performTouchInput { click(center) }
        regla.mainClock.advanceTimeBy(1_000)
        regla.onNodeWithContentDescription("Más opciones").assertExists()
        regla.onNodeWithContentDescription("Repetir este video").assertDoesNotExist()
    }
}
