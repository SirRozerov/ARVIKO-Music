package org.arviko.music.player

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.Util
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.arviko.music.App
import org.arviko.music.data.Library
import org.arviko.music.data.Song
import org.arviko.music.widget.WidgetMusic
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ColaYErroresTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()
    private var servicio: ServiceController<PlaybackService>? = null
    private lateinit var p: Player

    private fun arrancar() {
        servicio = Robolectric.buildService(PlaybackService::class.java).create()
        p = servicio!!.get().sessions.single().player
    }

    private fun parar() { servicio?.destroy(); servicio = null }

    @After fun alFinal() = parar()

    private fun avanzar(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** El reproductor lee los archivos en otro hilo: se deja correr hasta que se cumpla o pasen unos segundos de verdad. */
    private fun hasta(que: String, condicion: () -> Boolean) {
        val fin = System.nanoTime() + 8_000_000_000
        while (!condicion()) {
            if (System.nanoTime() > fin) throw AssertionError("no pasó: $que (canción ${p.currentMediaItemIndex}, estado ${p.playbackState}, error ${p.playerError?.errorCodeName})")
            avanzar(20); Thread.sleep(5)
        }
    }

    private fun wav(nombre: String, segundos: Int = 30): File = File(app.cacheDir, nombre).also { f ->
        val datos = ByteArray(8000 * 2 * segundos)
        f.writeBytes(ByteBuffer.allocate(44 + datos.size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + datos.size); put("WAVEfmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
            putInt(8000); putInt(16000); putShort(2); putShort(16); put("data".toByteArray()); putInt(datos.size); put(datos)
        }.array())
    }

    private fun buena(id: Long, segundos: Int = 30) = item(id, wav("$id.wav", segundos))
    private fun rota(id: Long) = item(id, File(app.cacheDir, "$id.mp3").apply { writeBytes(ByteArray(3000) { (it * 7).toByte() }) })
    private fun borrada(id: Long) = item(id, File(app.cacheDir, "no-existe-$id.mp3"))
    private fun item(id: Long, f: File) = MediaItem.Builder().setMediaId("$id").setUri(android.net.Uri.fromFile(f)).build()

    private fun poner(items: List<MediaItem>, desde: Int = 0) { p.setMediaItems(items, desde, 0); p.prepare(); p.play() }

    @Test fun loDeTelegramSinGuardarNoTocaLaColaGuardadaNiLosNumeros() {
        arrancar()
        poner(listOf(buena(1), buena(2)), 1)
        hasta("suena") { p.isPlaying }
        val antes = UltimaCola(app).ids
        assertEquals(listOf(1L, 2L), antes)
        val dao = (app as App).library.dao
        val contadas = kotlinx.coroutines.runBlocking { dao.allPlays().first() }.size
        poner(listOf(buena(-2, 60), buena(3)))
        hasta("suena la de Telegram") { p.isPlaying && p.currentMediaItem?.mediaId == "-2" }
        p.seekTo(50_000); avanzar(45_000); Thread.sleep(200)
        parar()
        assertEquals(antes, UltimaCola(app).ids)
        assertTrue(kotlinx.coroutines.runBlocking { dao.allPlays().first() }.drop(contadas).none { it.songId < 0 })
    }

    @Test fun abrirLaUltimaColaNoLaHaceSonar() {
        arrancar(); poner(listOf(buena(1), buena(2)), 1)
        hasta("suena") { p.isPlaying }
        p.seekTo(12_000); avanzar(200)
        parar()
        val lib = (app as App).library
        @Suppress("UNCHECKED_CAST") val canciones = Library::class.java.getDeclaredField("_songs").apply { isAccessible = true }.get(lib) as MutableStateFlow<List<Song>>
        canciones.value = (1L..2).map { Song(it, "Canción $it", "", "", 0, 30_000, 0, File(app.cacheDir, "$it.wav").path) }
        arrancar()
        // Así queda el reproductor si se vacía la cola mientras suena.
        p.play()
        PlaybackService.preparar { throw AssertionError("había cola guardada") }
        hasta("vuelve la cola") { p.mediaItemCount == 2 }
        assertFalse(p.playWhenReady)
        assertEquals("2", p.currentMediaItem?.mediaId)
        assertTrue("por donde iba: ${p.currentPosition}", p.currentPosition >= 12_000)
        PlaybackService.reanudar { throw AssertionError("había cola") }
        assertTrue(p.playWhenReady)
    }

    @Test fun deFabricaRepiteTodaLaListaYSiempreSeRecuerdaLoElegido() {
        arrancar()
        assertEquals(Player.REPEAT_MODE_ALL, p.repeatMode)
        p.repeatMode = Player.REPEAT_MODE_OFF; avanzar(50)
        parar(); arrancar()
        assertEquals("apagarlo a propósito se respeta", Player.REPEAT_MODE_OFF, p.repeatMode)
    }

    @Test fun alActualizarElApagadoDeAntesPasaARepetirUnaSolaVez() {
        app.getSharedPreferences("widget", Context.MODE_PRIVATE).edit().putInt("repetir", Player.REPEAT_MODE_OFF).commit()
        assertEquals(Player.REPEAT_MODE_ALL, WidgetMusic.repetirGuardado(app))
        WidgetMusic.guardarRepetir(app, Player.REPEAT_MODE_OFF)
        assertEquals(Player.REPEAT_MODE_OFF, WidgetMusic.repetirGuardado(app))
    }

    @Test fun alActualizarRepetirUnaNoSeToca() {
        app.getSharedPreferences("widget", Context.MODE_PRIVATE).edit().putInt("repetir", Player.REPEAT_MODE_ONE).commit()
        assertEquals(Player.REPEAT_MODE_ONE, WidgetMusic.repetirGuardado(app))
    }

    @Test fun alAcabarLaUltimaSigueConLaPrimera() {
        arrancar(); poner(listOf(buena(1), buena(2)), desde = 1)
        hasta("suena la última") { p.isPlaying }
        p.seekTo(29_800)
        hasta("vuelve a la primera") { p.currentMediaItemIndex == 0 && p.isPlaying }
    }

    @Test fun conUnaSolaCancionVuelveAEmpezar() {
        arrancar(); poner(listOf(buena(1)))
        hasta("suena") { p.isPlaying }
        p.seekTo(29_800)
        hasta("vuelve al principio") { p.isPlaying && p.currentPosition in 1..20_000 }
    }

    @Test fun conMezclaLaVueltaSuenaCompletaSinRepetirLaUltima() {
        arrancar(); p.shuffleModeEnabled = true
        poner((1L..5).map { buena(it) }, desde = 2)
        hasta("suena") { p.isPlaying }
        val vistas = mutableListOf(p.currentMediaItemIndex)
        repeat(10) { p.seekToNextMediaItem(); avanzar(30); vistas += p.currentMediaItemIndex }
        for (i in 0..5) assertEquals("cinco seguidas sin repetir: $vistas", 5, vistas.subList(i, i + 5).toSet().size)
    }

    @Test fun loQueAbreOtraAppSuenaUnaVezYSePara() {
        arrancar(); poner(listOf(buena(-1_000_000_000_000, 2)))
        hasta("se para al acabar") { !p.playWhenReady }
        assertEquals(0, p.currentMediaItemIndex)
        p.play(); assertTrue("se puede volver a poner", p.playWhenReady)
    }

    @Test fun conMezclaLoQueSigueSuenaDeVerdadLoSiguiente() {
        arrancar(); p.shuffleModeEnabled = true
        val ids = (1L..6).map { "$it" }
        PlaybackService.pedirRecorrido(ids, mezclarDesde(6, 5))
        // En pausa: en las pruebas el audio corre más deprisa que el reloj y la canción se acabaría a mitad.
        p.setMediaItems((1L..6).map { buena(it) }, 5, 0); p.prepare()
        hasta("está lista") { p.playbackState == Player.STATE_READY }
        assertEquals("empieza por la elegida", 6L, ordenDeEscucha().first())
        val antes = ordenDeEscucha()
        PlaybackService.pedirRecorrido(ids + listOf("7", "8"), meterEnRecorrido(recorridoDe(p), 6, 2, 5))
        p.addMediaItems(6, listOf(buena(7), buena(8))); avanzar(50)
        assertEquals("va detrás de la que suena aunque sea la última de la cola", listOf(6L, 7L, 8L) + antes.drop(1), ordenDeEscucha())
        PlaybackService.pedirRecorrido(ids + listOf("7", "8", "9"), meterEnRecorrido(recorridoDe(p), 8, 1, null))
        p.addMediaItems(8, listOf(buena(9))); avanzar(50)
        assertEquals("al final de la cola es lo último que suena", listOf(6L, 7L, 8L) + antes.drop(1) + 9L, ordenDeEscucha())
        PlaybackService.pedirRecorrido(ids + listOf("7", "8", "9"), moverEnRecorrido(recorridoDe(p), 8, 1)); avanzar(50)
        assertEquals("mover en la Cola", listOf(6L, 9L, 7L, 8L) + antes.drop(1), ordenDeEscucha())
        assertEquals("no se corta lo que suena", "6", p.currentMediaItem!!.mediaId)
        val sonaron = mutableListOf<String>()
        p.addListener(object : Player.Listener { override fun onMediaItemTransition(m: MediaItem?, r: Int) { m?.let { sonaron += it.mediaId } } })
        p.play()
        hasta("pasan solas dos canciones") { sonaron.size >= 2 }
        assertEquals("al acabar sola sigue el recorrido", listOf("9", "7"), sonaron.take(2))
    }

    @Test fun laDanadaYLaBorradaSeSaltanSolas() {
        arrancar(); poner(listOf(buena(1), rota(2), borrada(3), buena(4)), desde = 1)
        hasta("suena la cuarta") { p.currentMediaItemIndex == 3 && p.isPlaying }
    }

    @Test fun siEstaDanadaLaDeAtrasAnteriorSigueHaciaAtras() {
        arrancar(); poner(listOf(buena(1), rota(2), buena(3)), desde = 2)
        hasta("suena la tercera") { p.isPlaying }
        p.seekToPreviousMediaItem()
        hasta("suena la primera") { p.currentMediaItemIndex == 0 && p.isPlaying }
    }

    @Test fun siTodasFallanSePara() {
        for (modo in listOf(Player.REPEAT_MODE_ALL, Player.REPEAT_MODE_ONE, Player.REPEAT_MODE_OFF)) {
            arrancar(); p.repeatMode = modo
            var cambios = 0
            p.addListener(object : Player.Listener { override fun onMediaItemTransition(m: MediaItem?, r: Int) { cambios++ } })
            poner(listOf(rota(1), borrada(2), rota(3)))
            hasta("se para (modo $modo)") { p.playbackState == Player.STATE_IDLE && p.playerError != null && cambios >= 3 }
            val alParar = cambios
            repeat(60) { avanzar(50); Thread.sleep(2) }
            assertEquals("no sigue dando vueltas (modo $modo)", alParar, cambios)
            assertTrue(Util.shouldShowPlayButton(p)); assertFalse(p.playWhenReady)
            parar()
        }
    }

    // Lo único que el reproductor lee por internet son las canciones de Telegram sin guardar.
    @Test fun unCorteDeRedNoSaltaLaCancion() {
        val deRed = listOf(
            androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            androidx.media3.common.PlaybackException.ERROR_CODE_IO_UNSPECIFIED, org.arviko.music.telegram.ArchivosDeEscucha.SIN_WIFI,
        )
        for (c in deRed) assertFalse("$c", SaltaDanadas.esIlegible(c, org.arviko.music.telegram.SinGuardar.uri(-2).scheme))
        assertTrue(deRed.map(::motivoDeError).toString(), motivoDeError(deRed[0]).contains("Sin internet") && motivoDeError(deRed[3]).contains("Wi-Fi"))
    }

    @Test fun unaMuestraQueNoEstaEnLaWebNoSeConfundeConNoTenerInternet() {
        val falta = motivoDeError(androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
        assertEquals(NO_DISPONIBLE_AHORA, falta)
        assertFalse(falta == motivoDeError(androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
    }

    @Test fun elSegundoToqueRapidoVuelveAReproducir() {
        arrancar(); poner(listOf(buena(1)))
        hasta("suena") { p.isPlaying }
        avanzar(400)
        Util.handlePlayPauseButtonAction(p)
        avanzar(60)
        assertTrue("en cuanto se toca pausa, los botones ya lo saben", Util.shouldShowPlayButton(p))
        Util.handlePlayPauseButtonAction(p)
        avanzar(800)
        assertFalse("el segundo toque cuenta", Util.shouldShowPlayButton(p))
        assertTrue(app.getSharedPreferences("widget", Context.MODE_PRIVATE).getBoolean("suena", false))
        Util.handlePlayPauseButtonAction(p); avanzar(60); Util.handlePlayPauseButtonAction(p); avanzar(60); Util.handlePlayPauseButtonAction(p)
        avanzar(800)
        assertTrue("tres toques: en pausa", Util.shouldShowPlayButton(p))
        assertFalse(app.getSharedPreferences("widget", Context.MODE_PRIVATE).getBoolean("suena", true))
    }

    private fun biblioteca(ids: List<Long>) {
        val canciones = ids.map { Song(it, "Canción $it", "Artista", "Álbum", 1, 60_000, 0, "Music/$it.mp3") }
        @Suppress("UNCHECKED_CAST")
        (Library::class.java.getDeclaredField("_songs").apply { isAccessible = true }.get((app as App).library) as MutableStateFlow<List<Song>>).value = canciones
    }

    private fun ordenDeEscucha(): List<Long> {
        val t = p.currentTimeline
        val orden = mutableListOf<Long>()
        var i = t.getFirstWindowIndex(p.shuffleModeEnabled)
        while (i != -1) { orden += p.getMediaItemAt(i).mediaId.toLong(); i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, p.shuffleModeEnabled) }
        return orden
    }

    private fun mezclaTrasReiniciar(quedan: List<Long>) {
        arrancar(); biblioteca((1L..12).toList())
        p.setMediaItems((1L..12).map { buena(it, 1) }, 4, 0); p.shuffleModeEnabled = true; avanzar(50)
        p.seekToNextMediaItem(); avanzar(50)
        val antes = ordenDeEscucha(); val sonaba = p.currentMediaItem!!.mediaId
        parar(); biblioteca(quedan); arrancar()
        assertTrue("la mezcla sigue encendida antes de tocar nada", p.shuffleModeEnabled)
        // En la prueba los archivos no existen y se saltan solos: se mira en cuál empezó.
        var primera: String? = null
        p.addListener(object : Player.Listener { override fun onMediaItemTransition(m: MediaItem?, r: Int) { if (primera == null) primera = m?.mediaId } })
        servicio!!.get().onStartCommand(Intent(app, PlaybackService::class.java).setAction(WidgetMusic.ACCION_PLAY_PAUSA), 0, 1)
        hasta("recupera la cola") { p.mediaItemCount == quedan.size }
        avanzar(50)
        assertEquals(antes.filter { it in quedan }, ordenDeEscucha())
        if (sonaba.toLong() in quedan) assertEquals(sonaba, primera)
    }

    @Test fun laMezclaSigueIgualTrasReiniciar() = mezclaTrasReiniciar((1L..12).toList())

    @Test fun laMezclaSigueAunqueFaltenCanciones() = mezclaTrasReiniciar(listOf(1, 2, 5, 6, 7, 9, 12))
}
