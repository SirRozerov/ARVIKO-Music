package org.arviko.music.telegram

import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.drinkless.tdlib.TdApi
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class EscuchaTest {
    @get:Rule val carpeta = TemporaryFolder()
    private val datos = ByteArray(3_000_000) { (it * 31 + it / 977).toByte() }
    private val audio = audioDe(mensajeAudio(9, 5))!!.copy(tamanoBytes = datos.size.toLong())
    private var wifi = true
    private var red = true

    /** Hace de Telegram: entrega 100 KB cada vez que se le pregunta por el archivo, desde donde se le pidió. */
    private inner class Tg {
        val llego = BooleanArray(datos.size / PASO + 1)
        var desde = -1L
        var hasta = 0L
        var ruta = carpeta.newFile("a.temp")
        fun prefijo(pos: Long): Long { var i = (pos / PASO).toInt(); while (i < llego.size && llego[i]) i++; return (minOf(i.toLong() * PASO, datos.size.toLong()) - pos).coerceAtLeast(0) }
        val puerto = PuertoFalso { f ->
            when (f) {
                is TdApi.DownloadFile -> { desde = f.offset; hasta = f.offset + f.limit; archivo(f.fileId) }
                is TdApi.GetFileDownloadedPrefixSize -> TdApi.FileDownloadedPrefixSize(prefijo(f.offset))
                is TdApi.GetFile -> {
                    if (desde >= 0 && red) {
                        val i = (desde / PASO).toInt().let { var k = it; while (k < llego.size && llego[k]) k++; k }
                        if (i < llego.size && i.toLong() * PASO < hasta) {
                            val de = i * PASO; val n = minOf(PASO, datos.size - de)
                            if (n > 0) RandomAccessFile(ruta, "rw").use { it.seek(de.toLong()); it.write(datos, de, n) }
                            llego[i] = true
                        }
                    }
                    archivo(f.fileId, datos.size.toLong(), llego.all { it }, ruta.path).apply { local.downloadedSize = llego.count { it }.toLong() }
                }
                else -> TdApi.Ok()
            }
        }
    }

    private val tg by lazy { Tg() }
    private val archivos by lazy { ArchivosDeEscucha(tg.puerto, MutableSharedFlow(), 1500, { red }) { wifi } }
    private fun fuente() = FuenteTelegram { archivos }
    private fun spec(desde: Long = 0) = DataSpec(SinGuardar.uri(SinGuardar.poner(audio).id), desde, C.LENGTH_UNSET.toLong())
    private fun FuenteTelegram.leer(cuanto: Int): ByteArray {
        val b = ByteArray(cuanto); var van = 0
        while (van < cuanto) { val n = read(b, van, minOf(8192, cuanto - van)); if (n < 0) break; van += n }
        return b.copyOf(van)
    }

    @After fun limpiar() = SinGuardar.olvidar()

    @Test fun suenaMientrasBajaYNoPideMasDeLoQueHaceFalta() {
        val f = fuente()
        assertEquals(datos.size.toLong(), f.open(spec()))
        assertArrayEquals(datos.copyOf(200_000), f.leer(200_000))
        f.close()
        assertTrue("se bajó de más: ${tg.hasta}", tg.hasta <= 200_000 + ArchivosDeEscucha.TROZO)
        assertFalse(tg.puerto.de<TdApi.DownloadFile>().any { it.synchronous || it.limit != ArchivosDeEscucha.TROZO })
    }

    @Test fun enteraYAdelantandoSaleIgual() {
        val f = fuente()
        assertEquals(1_000_000L, f.open(spec(2_000_000)))
        assertArrayEquals(datos.copyOfRange(2_000_000, 3_000_000), f.leer(2_000_000))
        assertEquals(C.RESULT_END_OF_INPUT, f.read(ByteArray(10), 0, 10))
        f.close()
        f.open(spec()); assertArrayEquals(datos, f.leer(datos.size)); f.close()
    }

    @Test fun siTelegramMueveElArchivoAMitadSigueSonando() {
        val f = fuente(); f.open(spec())
        assertArrayEquals(datos.copyOf(150_000), f.leer(150_000))
        tg.ruta = File(carpeta.root, "a.mp3").also { tg.ruta.renameTo(it) }
        assertArrayEquals(datos.copyOfRange(150_000, datos.size), f.leer(datos.size))
        f.close()
    }

    @Test fun sinTamanoConocidoLlegaHastaElFinal() {
        val f = fuente()
        val id = SinGuardar.poner(audio.copy(mensajeId = 88, tamanoBytes = 0)).id
        assertEquals(C.LENGTH_UNSET.toLong(), f.open(DataSpec(SinGuardar.uri(id))))
        assertArrayEquals(datos, f.leer(datos.size + 100))
        f.close()
    }

    private fun reproductor(uri: android.net.Uri, archivos: ArchivosDeEscucha) = androidx.media3.exoplayer.ExoPlayer.Builder(org.robolectric.RuntimeEnvironment.getApplication())
        .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(androidx.media3.datasource.DataSource.Factory { FuenteTelegram { archivos } }, lectoresDeAudio())).build()
        .apply { setMediaItem(androidx.media3.common.MediaItem.fromUri(uri)); prepare(); play() }

    private fun hasta(que: String, p: androidx.media3.common.Player, condicion: () -> Boolean) {
        val fin = System.nanoTime() + 20_000_000_000
        while (!condicion()) {
            if (System.nanoTime() > fin) throw AssertionError("no pasó: $que (estado ${p.playbackState}, posición ${p.currentPosition}, error ${p.playerError?.errorCodeName})")
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20)); Thread.sleep(5)
        }
    }

    /** 187 segundos de WAV dentro de los mismos bytes que reparte el Telegram de mentira. */
    private fun ponerWav() {
        java.nio.ByteBuffer.wrap(datos).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(datos.size - 8); put("WAVEfmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
            putInt(8000); putInt(16000); putShort(2); putShort(16); put("data".toByteArray()); putInt(datos.size - 44)
        }
    }

    /** MP3 de 320 kbps cuya cabecera dice cuánto dura pero no trae la tabla de saltos. */
    private fun ponerMp3SinTabla() {
        val cuadro = 1044
        for (i in 0 until datos.size / cuadro) byteArrayOf(-1, -5, -32, 0).copyInto(datos, i * cuadro)
        datos.fill(0, 4, cuadro)
        java.nio.ByteBuffer.wrap(datos).apply { position(36); put("Xing".toByteArray()); putInt(3); putInt(datos.size / cuadro); putInt(datos.size) }
    }

    @Test fun saltaAdelanteYAtrasAunqueEsaParteNoHayaBajado() {
        ponerWav()
        val p = reproductor(SinGuardar.uri(SinGuardar.poner(audio).id), archivos)
        try {
            p.pause()
            hasta("se sabe cuánto dura", p) { p.duration > 0 }
            assertFalse("el final ya había bajado", tg.llego[(170_000L * 16 / PASO).toInt()])
            p.play()
            for (ms in listOf(170_000L, 100_000L, 15_000L, 120_000L, 60_000L, 2_000L)) {
                p.seekTo(ms)
                hasta("suena desde $ms", p) { p.isPlaying && p.currentPosition > ms }
                assertTrue("saltó a otro sitio: ${p.currentPosition} en vez de $ms", p.currentPosition >= ms)
            }
        } finally { p.release() }
    }

    @Test fun unMp3SinTablaDeSaltosTambienSeAdelanta() {
        ponerMp3SinTabla()
        val p = reproductor(SinGuardar.uri(SinGuardar.poner(audio).id), archivos)
        try {
            hasta("se sabe cuánto dura", p) { p.duration > 0 }
            assertTrue(p.isCurrentMediaItemSeekable)
            p.seekTo(40_000)
            repeat(50) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20)); Thread.sleep(3) }
            assertTrue("volvió al principio: ${p.currentPosition}", p.currentPosition >= 40_000)
        } finally { p.release() }
    }

    @Test fun elReproductorDeVerdadLaTocaLaAdelantaYSigueTrasUnCorte() {
        ponerWav()
        val p = reproductor(SinGuardar.uri(SinGuardar.poner(audio).id), archivos)
        try {
            hasta("suena", p) { p.isPlaying && p.currentPosition > 500 }
            assertTrue("se bajó entera nada más tocarla", tg.llego.count { it } < tg.llego.size)
            p.seekTo(150_000)
            hasta("suena tras adelantar", p) { p.isPlaying && p.currentPosition > 150_300 }
            red = false
            p.seekTo(80_000)
            hasta("se para sin red", p) { p.playerError != null }
            assertEquals(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, p.playerError!!.errorCode)
            red = true
            androidx.media3.common.util.Util.handlePlayButtonAction(p)
            // No exacto: con el equipo cargado, el reproductor puede haber avanzado un poco antes de mirar.
            assertTrue("no guardó por dónde iba: ${p.currentPosition}", p.currentPosition >= 80_000)
            // El altavoz simulado da por tocado al instante todo lo cargado (pasa igual con un archivo local), así que aquí no hay tope por arriba.
            hasta("sigue al tocar reproducir", p) { p.isPlaying && p.currentPosition > 80_000 }
        } finally { p.release() }
    }

    private fun codigo(bloque: () -> Unit): Int = try { bloque(); fail("no falló"); 0 } catch (e: DataSourceException) { e.reason }

    @Test fun cadaFalloDiceLoSuyo() {
        val f = fuente(); f.open(spec())
        wifi = false
        assertEquals(ArchivosDeEscucha.SIN_WIFI, codigo { f.leer(10) })
        assertTrue("gastó datos sin permiso", tg.puerto.de<TdApi.DownloadFile>().isEmpty())
        wifi = true; red = false
        assertEquals(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, codigo { f.leer(10) })
        red = true
        assertArrayEquals(datos.copyOf(10), f.leer(10))
        f.close()
        val vieja = spec(); SinGuardar.olvidar()
        assertEquals(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND, codigo { fuente().open(vieja) })
    }

    @Test fun siNoLlegaNadaSeRinde() {
        val mudo = PuertoFalso { f -> when (f) { is TdApi.GetFileDownloadedPrefixSize -> TdApi.FileDownloadedPrefixSize(0); is TdApi.GetFile, is TdApi.DownloadFile -> archivo(50); else -> TdApi.Ok() } }
        val f = FuenteTelegram { ArchivosDeEscucha(mudo, MutableSharedFlow(), 400) { true } }
        f.open(spec())
        assertEquals(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT, codigo { f.leer(10) })
    }

    @Test fun soloQuedanLasUltimasYNoSeBorraLaQueSeEstaDescargando() = runBlocking {
        val p = PuertoFalso { TdApi.Ok() }
        val a = ArchivosDeEscucha(p, MutableSharedFlow()) { true }
        fun borradas() = p.de<TdApi.DeleteFile>().map { it.fileId }
        fun esperar(n: Int) { repeat(200) { if (borradas().size < n) Thread.sleep(5) } }
        a.guardando(1) {
            (1..6).forEach(a::usar); esperar(1); Thread.sleep(50)
            assertEquals(listOf(2), borradas())
        }
        assertTrue(a.enUso(1))
        a.soltarTodo(); esperar(6)
        assertEquals((1..6).toSet(), borradas().toSet())
        assertFalse(a.enUso(1))
    }

    @Test fun mientrasSeDescargaElReproductorNoPideTrozos() = runBlocking {
        tg.llego[0] = true; RandomAccessFile(tg.ruta, "rw").use { it.write(datos, 0, PASO) }
        archivos.guardando(audio.archivoId) { assertEquals(PASO.toLong(), archivos.esperar(audio.archivoId, 0).bytes) }
        assertTrue(tg.puerto.de<TdApi.DownloadFile>().isEmpty())
    }

    @Test fun losNumerosNoChocanConLosDeLaBiblioteca() {
        val a = SinGuardar.poner(audio); val b = SinGuardar.poner(audio.copy(mensajeId = 77))
        assertTrue(a.id < -1 && b.id < -1); assertNotEquals(a.id, b.id)
        assertEquals(a.id, SinGuardar.poner(audio).id)
        assertTrue(a.sinGuardar)
        assertEquals(audio, SinGuardar.audioDe(a.uri))
        assertNull(SinGuardar.audioDe(android.net.Uri.parse("content://media/external/audio/media/2")))
    }

    @Test fun siElReproductorCancelaLaDescargaSePideOtraVez() = runBlocking {
        var veces = 0
        val p = PuertoFalso { if (++veces == 1) error(400, "File download has failed or was canceled") else archivo(50, 9, true, "/td/a.mp3") }
        assertEquals("/td/a.mp3", DescargaAudio(p, MutableSharedFlow()).descargar(audio))
        assertEquals(2, veces)
    }

    private companion object { const val PASO = 100_000 }
}
