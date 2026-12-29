package org.arviko.music.video

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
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

    // Sin un video de verdad el reproductor queda en error, y ahí Media3 convierte cualquier toque en «volver a cargar».
    private fun ponerListo(a: VideoActivity) {
        val real = ReflectionHelpers.getField<ExoPlayer>(a, "player")
        val listo = java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(ExoPlayer::class.java)) { _, m, args ->
            if (m.name == "getPlaybackState") Player.STATE_READY else m.invoke(real, *(args ?: emptyArray()))
        }
        ReflectionHelpers.setField(a, "player", listo)
    }

    private fun abrirReel(): VideoActivity {
        val a = rehacer(sonando = true).second
        ponerListo(a)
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

    private val imagen get() = regla.onNodeWithContentDescription("Reel: Reel")

    @Test fun unToqueEnUnReelPausaYOtroSigueSinSacarBotones() {
        val a = abrirReel()
        assertEquals(true, jugador(a).playWhenReady)
        imagen.performTouchInput { click(center) }
        regla.mainClock.advanceTimeBy(1_000)
        assertEquals(false, jugador(a).playWhenReady)
        regla.onNodeWithContentDescription("Más opciones").assertDoesNotExist()
        regla.onNodeWithContentDescription("Pausar").assertDoesNotExist()
        imagen.performTouchInput { click(center) }
        regla.mainClock.advanceTimeBy(1_000)
        assertEquals(true, jugador(a).playWhenReady)
    }

    @Test fun mantenerPresionadoAbreElMenuCompletoSinPausar() {
        val a = abrirReel()
        imagen.performTouchInput { longClick(center) }
        regla.mainClock.advanceTimeBy(1_000)
        assertEquals("mantener no pausa", true, jugador(a).playWhenReady)
        for (n in listOf("Barra del video", "Atrasar 10 segundos", "Adelantar 10 segundos", "Video anterior", "Video siguiente", "Subtítulos", "Pista de sonido", "Velocidad", "Bloquear toques"))
            regla.onNodeWithContentDescription(n).assertExists(n)
        for (n in listOf("Imagen: llenar pantalla", "Girar la pantalla", "Temporizador para apagar", "Guardar como música", "Salir del video"))
            regla.onNodeWithText(n).assertExists(n)
        regla.onNodeWithText("Repetir este video").assertDoesNotExist()
    }

    @Test fun conTalkBackSePuedePausarYAbrirElMenu() {
        val a = abrirReel()
        imagen.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(false, jugador(a).playWhenReady)
        val extras = imagen.fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }
        assertEquals(listOf("Adelantar 10 segundos", "Atrasar 10 segundos", "Volver"), extras)
        imagen.performSemanticsAction(SemanticsActions.OnLongClick)
        regla.onNodeWithText("Salir del video").assertExists()
    }

    @Test fun deUnReelNoSeGuardaPorDondeIbaYDeUnVideoNormalSi() {
        val a = abrirReel()
        val v = ReflectionHelpers.callInstanceMethod<List<Video>>(a, "getVideos").single()
        val memoria = Avances(a)
        ReflectionHelpers.setField(a, "listo", true)
        jugador(a).seekTo(40_000)
        memoria.guardar(v, 30_000, 100_000)
        medir(a, 720, 1280)
        assertEquals("se vuelve al inicio al saber que es un reel", 0L, jugador(a).currentPosition)
        assertEquals(null, memoria.de(v))
        memoria.guardar(v, 30_000, 100_000)
        medir(a, 1280, 720)
        assertEquals(30_000L, memoria.de(v)!!.posicion)
    }
}
