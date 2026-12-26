package org.arviko.music.telegram

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.arviko.music.data.Song
import org.drinkless.tdlib.TdApi
import java.io.IOException
import java.io.InterruptedIOException
import java.io.RandomAccessFile

/**
 * Canciones de Telegram que se escuchan sin guardarlas. Llevan número negativo para no confundirse nunca con las de la biblioteca,
 * y solo valen mientras la app sigue viva: Telegram cambia los números de sus archivos cada vez que se abre la sesión.
 */
object SinGuardar {
    private val canciones = java.util.concurrent.ConcurrentHashMap<Long, Pair<AudioTg, Song>>()
    private val numeros = HashMap<ClaveAudio, Long>()
    private var siguiente = -2L

    @Synchronized fun poner(a: AudioTg): Song {
        val id = numeros.getOrPut(ClaveAudio(a.chatId, a.mensajeId)) { siguiente-- }
        val s = Song(id, a.titulo, a.artista, "", 0, a.duracionSeg * 1000L, coverPath = a.portadaRuta, fromTelegram = true)
        canciones[id] = a to s
        return s
    }

    fun cancion(id: Long): Song? = canciones[id]?.second
    fun audio(id: Long): AudioTg? = canciones[id]?.first

    @Synchronized fun olvidar() { canciones.clear(); numeros.clear() }

    fun uri(id: Long): Uri = Uri.parse("$ESQUEMA://audio/${-id}")
    fun audioDe(uri: Uri): AudioTg? = uri.takeIf { it.scheme == ESQUEMA }?.lastPathSegment?.toLongOrNull()?.let { audio(-it) }

    private const val ESQUEMA = "arviko-escucha"
}

/** Un MP3 sin tabla de saltos volvía al principio al adelantarlo: así se calcula el punto por su tamaño. */
fun lectoresDeAudio() = androidx.media3.extractor.DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)

/** Baja a trozos lo que se está escuchando y borra lo viejo, para gastar pocos datos y poco espacio. */
class ArchivosDeEscucha(private val puerto: Puerto, private val cambios: Flow<TdApi.File>, private val esperaMaxMs: Long = 15_000, private val hayRed: () -> Boolean = { true }, private val puedeBajar: () -> Boolean) {
    class Trozo(val ruta: String, val bytes: Long, val entero: Boolean)

    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val usados = LinkedHashSet<Int>()
    private val guardandose = HashSet<Int>()

    /** Mientras la persona descarga la canción, quien escucha no pide trozos: Telegram dejaría la descarga a medias. */
    suspend fun <T> guardando(id: Int, bloque: suspend () -> T): T {
        synchronized(usados) { guardandose += id }
        try { return bloque() } finally { synchronized(usados) { guardandose -= id } }
    }

    fun enUso(id: Int): Boolean = synchronized(usados) { id in usados }

    fun usar(id: Int) {
        val sobran = synchronized(usados) {
            usados -= id; usados += id
            usados.filter { it !in guardandose }.dropLast(GUARDADAS).also { usados -= it.toSet() }
        }
        borrar(sobran)
    }

    fun soltarTodo() = borrar(synchronized(usados) { usados.filter { it !in guardandose }.also { usados.clear() } })

    private fun borrar(ids: List<Int>) { if (ids.isNotEmpty()) ambito.launch { ids.forEach { runCatching { puerto.enviar(TdApi.DeleteFile(it)) } } } }

    /** Espera a que haya algo que leer desde [pos]. Pide solo un trozo por delante: si se salta la canción no se bajó entera. */
    suspend fun esperar(id: Int, pos: Long): Trozo {
        var limite = System.nanoTime() + esperaMaxMs * 1_000_000
        var habia = -1L
        while (true) {
            val f = puerto.enviar(TdApi.GetFile(id))
            val l = f.local
            if (l.isDownloadingCompleted && l.path.isNotEmpty()) return Trozo(l.path, Long.MAX_VALUE, true)
            val hay = puerto.enviar(TdApi.GetFileDownloadedPrefixSize(id, pos)).size
            val laGuardan = synchronized(usados) { id in guardandose }
            if (hay < TROZO / 2 && !laGuardan) {
                if (puedeBajar()) puerto.enviar(TdApi.DownloadFile(id, PRIORIDAD, pos, TROZO, false))
                else if (hay <= 0) throw DataSourceException(SIN_WIFI)
            }
            if (hay > 0 && l.path.isNotEmpty()) return Trozo(l.path, hay, false)
            if (l.downloadedSize != habia) { habia = l.downloadedSize; limite = System.nanoTime() + esperaMaxMs * 1_000_000 }
            // Los cortes cortos se aguantan esperando; el reproductor además lo intenta tres veces más antes de parar.
            if (System.nanoTime() > limite) throw DataSourceException(if (hayRed()) PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT else PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
            withTimeoutOrNull(300) { cambios.firstOrNull { it.id == id } }
        }
    }

    companion object {
        const val SIN_WIFI = PlaybackException.CUSTOM_ERROR_CODE_BASE + 1
        const val TROZO = 1024L * 1024
        private const val PRIORIDAD = 32
        /** La que suena, la siguiente y dos más, para volver atrás sin bajarlas otra vez. */
        private const val GUARDADAS = 4
    }
}

/** Lo que lee el reproductor. [archivos] se pide al abrir y no antes: si se pidiera al crear, poner una canción del teléfono arrancaría Telegram. */
class FuenteTelegram(private val archivos: () -> ArchivosDeEscucha) : BaseDataSource(true) {
    private var uri: Uri? = null
    private var id = 0
    private var pos = 0L
    private var quedan = 0L
    private var listos = 0L
    private var entero = false
    private var archivo: RandomAccessFile? = null
    private var abierta = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val audio = SinGuardar.audioDe(dataSpec.uri) ?: throw DataSourceException(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)
        uri = dataSpec.uri
        id = audio.archivoId
        pos = dataSpec.position
        listos = 0
        val total = audio.tamanoBytes.takeIf { it > 0 }
        if (total != null && pos > total) throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        val pedidos = dataSpec.length.takeIf { it != C.LENGTH_UNSET.toLong() }
        // Sin tamaño conocido se lee hasta que Telegram diga que el archivo está entero.
        quedan = minOf(total?.minus(pos) ?: Long.MAX_VALUE, pedidos ?: Long.MAX_VALUE)
        archivos().usar(id)
        abierta = true
        transferStarted(dataSpec)
        return if (quedan == Long.MAX_VALUE) C.LENGTH_UNSET.toLong() else quedan
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (quedan <= 0) return C.RESULT_END_OF_INPUT
        if (listos <= 0) preparar()
        var n = leer(buffer, offset, length)
        // Telegram cambia el archivo de carpeta al terminarlo y lo borra si se cancela la descarga: se vuelve a pedir una vez.
        if (n < 0) { preparar(); n = leer(buffer, offset, length) }
        if (n < 0 && entero && archivo != null) return C.RESULT_END_OF_INPUT
        if (n < 0) throw DataSourceException(PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
        pos += n; quedan -= n; listos -= n
        bytesTransferred(n)
        return n
    }

    private fun leer(buffer: ByteArray, offset: Int, length: Int): Int {
        val f = archivo ?: return -1
        f.seek(pos)
        return f.read(buffer, offset, minOf(length.toLong(), listos, quedan).toInt())
    }

    private fun preparar() {
        val t = try { runBlocking { archivos().esperar(id, pos) } }
        catch (e: InterruptedException) { Thread.currentThread().interrupt(); throw InterruptedIOException() }
        catch (e: IOException) { throw e }
        catch (e: Exception) { throw DataSourceException(e, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED) }
        archivo?.close()
        archivo = try { RandomAccessFile(t.ruta, "r") } catch (_: java.io.FileNotFoundException) { null }
        listos = t.bytes
        entero = t.entero
    }

    override fun getUri() = uri

    override fun close() {
        uri = null
        runCatching { archivo?.close() }
        archivo = null
        if (abierta) { abierta = false; transferEnded() }
    }
}
