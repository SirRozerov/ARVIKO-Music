package org.arviko.music

import android.content.Context
import android.content.Intent
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.Util
import org.arviko.music.data.Song
import org.arviko.music.player.PlaybackService
import org.arviko.music.player.itemDe
import org.arviko.music.widget.WidgetMusic
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import java.time.Duration

/** Lo que hace la sesión (app, tarjeta, audífonos) se ve en el widget, y lo que hace el widget llega a la sesión. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class WidgetEstadoTest {
    private lateinit var servicio: ServiceController<PlaybackService>
    private lateinit var player: Player
    private val app: Context get() = RuntimeEnvironment.getApplication()
    private val widget get() = app.getSharedPreferences("widget", Context.MODE_PRIVATE)

    @Before fun arrancar() {
        servicio = Robolectric.buildService(PlaybackService::class.java).create()
        player = servicio.get().sessions.single().player
    }

    @After fun parar() { servicio.destroy() }

    private fun esperar() = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(400))

    private fun canciones(n: Int): List<MediaItem> = (1L..n).map { itemDe(Song(it, "Canción $it", "Artista", "Álbum", 1, 60_000, 0, "Music/$it.mp3")) }

    private fun tocar(accion: String) {
        servicio.get().onStartCommand(Intent(app, PlaybackService::class.java).setAction(accion), 0, 1)
        esperar()
    }

    private fun iguales(contexto: String) = assertEquals(contexto, !Util.shouldShowPlayButton(player), widget.getBoolean("suena", false))

    @Test fun laSesionSeAnunciaAunqueNadieSeConecte() = assertEquals(1, servicio.get().sessions.size)

    @Test fun reproducirYPausarDesdeLaSesionSeVeEnElWidget() {
        player.setMediaItems(canciones(3)); player.prepare(); player.play()
        esperar(); iguales("al reproducir")
        player.pause()
        esperar(); iguales("al pausar"); assertFalse(widget.getBoolean("suena", true))
    }

    @Test fun repetirSeVeEnElWidgetYElWidgetCambiaLaSesion() {
        player.repeatMode = Player.REPEAT_MODE_ONE
        esperar()
        assertEquals(Player.REPEAT_MODE_ONE, widget.getInt("repetir", 0))
        WidgetMusic().onReceive(app, Intent(WidgetMusic.ACCION_REPETIR))
        esperar()
        assertEquals(Player.REPEAT_MODE_OFF, player.repeatMode)
    }

    @Test fun elWidgetMuestraElMismoModoDeRepetir() {
        val manager = shadowOf(android.appwidget.AppWidgetManager.getInstance(app))
        val id = manager.createWidget(WidgetMusic::class.java, R.layout.widget_music)
        fun boton() = manager.getViewFor(id).findViewById<android.view.View>(R.id.w_repeat).contentDescription.toString()
        WidgetMusic.pintar(app)
        assertEquals("de fábrica", "Repetir: todas", boton())
        for ((modo, texto) in listOf(Player.REPEAT_MODE_ONE to "Repetir: una", Player.REPEAT_MODE_OFF to "Repetir: no", Player.REPEAT_MODE_ALL to "Repetir: todas")) {
            player.repeatMode = modo; esperar()
            assertEquals(texto, boton())
            servicio.destroy(); arrancar(); esperar()
            assertEquals("tras reiniciar", texto, boton()); assertEquals(modo, player.repeatMode)
        }
    }

    @Test fun repetirSigueIgualTrasCerrarElServicio() {
        player.repeatMode = Player.REPEAT_MODE_ALL
        esperar()
        servicio.destroy()
        arrancar()
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
    }

    @Test fun siguienteYAnteriorDesdeElWidgetMuevenLaCola() {
        // Con una dirección de red no se saltan solas: aquí solo importa a cuál se mueve cada botón.
        player.setMediaItems(canciones(3).map { it.buildUpon().setUri("http://127.0.0.1:9/a.mp3").build() }, 1, 0); esperar()
        tocar(WidgetMusic.ACCION_SIGUIENTE); assertEquals(2, player.currentMediaItemIndex); iguales("siguiente")
        tocar(WidgetMusic.ACCION_ANTERIOR); assertEquals(1, player.currentMediaItemIndex); iguales("anterior")
    }

    @Test fun elWidgetPoneElServicioEnPrimerPlanoAlInstante() {
        servicio.get().onStartCommand(Intent(app, PlaybackService::class.java).setAction(WidgetMusic.ACCION_PLAY_PAUSA), 0, 1)
        assertNotNull(shadowOf(servicio.get()).lastForegroundNotification)
    }

    @Test fun alMorirElServicioElWidgetNoSeQuedaEnPausa() {
        widget.edit().putBoolean("suena", true).apply()
        servicio.destroy()
        assertFalse(widget.getBoolean("suena", true))
        arrancar()
    }

    @Test fun alConectarOQuitarAudifonosLaGananciaVuelveACien() {
        val am = app.getSystemService(android.media.AudioManager::class.java)
        org.arviko.music.data.Settings.setVolumenAvisoAceptado(true)
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        val audifonos = org.robolectric.shadows.AudioDeviceInfoBuilder.newBuilder().setType(android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES).build()
        // Robolectric los crea sin decir que son una salida de sonido.
        val puerto = android.media.AudioDeviceInfo::class.java.getDeclaredField("mPort").apply { isAccessible = true }.get(audifonos)
        Class.forName("android.media.AudioPort").getDeclaredField("mRole").apply { isAccessible = true }.setInt(puerto, 2)
        assertTrue(audifonos.isSink)
        for (paso in listOf<() -> Unit>({ shadowOf(am).addOutputDevice(audifonos, true) }, { shadowOf(am).removeOutputDevice(audifonos, true) })) {
            org.arviko.music.data.Volumen.fijar(app, 300)
            assertEquals(300, org.arviko.music.data.Volumen.extra.value)
            paso(); esperar()
            assertEquals(100, org.arviko.music.data.Volumen.extra.value)
        }
    }

    @Test fun enUnaLlamadaLosBotonesNoTocanElVolumenDeLaMusica() {
        val am = app.getSystemService(android.media.AudioManager::class.java)
        val pantalla = Robolectric.buildActivity(PantallaPrincipal::class.java).get()
        val subir = android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_VOLUME_UP)
        am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 5, 0)
        for (modo in listOf(android.media.AudioManager.MODE_IN_CALL, android.media.AudioManager.MODE_IN_COMMUNICATION)) {
            am.mode = modo
            assertFalse("se lo deja a Android", pantalla.onKeyDown(subir.keyCode, subir))
            assertEquals(5, am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC))
        }
        am.mode = android.media.AudioManager.MODE_NORMAL
        assertTrue(pantalla.onKeyDown(subir.keyCode, subir))
        assertTrue(am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) > 5)
    }

    @Test fun laGananciaSeApagaSiElVolumenBajaPorFuera() {
        val am = app.getSystemService(android.media.AudioManager::class.java)
        val max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
        org.arviko.music.data.Settings.setVolumenAvisoAceptado(true)
        org.arviko.music.data.Volumen.fijar(app, 300)
        assertEquals(300, org.arviko.music.data.Volumen.extra.value)
        am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 2, 0)
        org.arviko.music.data.Volumen.cambiar(app, false)
        assertEquals(100, org.arviko.music.data.Volumen.extra.value)
        assertTrue(am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) < 2 && max > 2)
    }
}
