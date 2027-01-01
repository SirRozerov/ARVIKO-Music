package org.arviko.music.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext

/**
 * Audios que otra app abre con ARVIKO Music. Si es una canción de la biblioteca suena esa; si no, se copia a la caché, porque el permiso
 * que da la otra app se acaba al cerrar la pantalla y la canción se cortaría.
 */
object Abiertas {
    private const val DESDE = -1_000_000_000_000L
    private const val MAX_BYTES = 300L * 1024 * 1024
    private const val MAX_FOTO = 10 * 1024 * 1024
    private const val MAX_TEXTO = 200
    private const val AIRE = 50L * 1024 * 1024

    internal val arranque = System.currentTimeMillis()
    private var numero = 0L
    @Volatile private var ultima: Song? = null

    fun es(id: Long) = id <= DESDE
    fun cancion(id: Long): Song? = ultima?.takeIf { it.id == id }

    private fun carpeta(context: Context) = File(context.cacheDir, "abiertas")

    /** Las de la vez anterior ya no están en ninguna cola. */
    fun limpiar(context: Context) { carpeta(context).listFiles()?.filter { it.lastModified() < arranque - 60_000 }?.forEach { it.delete() } }

    suspend fun abrir(context: Context, uri: Uri, biblioteca: Library): Song? = withContext(Dispatchers.IO) {
        // Nuestro propio proveedor nunca es de otra app: solo llegaría aquí alguien intentando leer archivos internos.
        if (uri.scheme != "content" || uri.authority.orEmpty().substringAfterLast('@').startsWith(context.packageName)) return@withContext null
        if (biblioteca.songs.value.isEmpty()) runCatching { biblioteca.refresh() }
        val (nombre, tamano) = datos(context, uri)
        enBiblioteca(context, uri, nombre, tamano, biblioteca.songs.value + biblioteca.ocultas.value)?.let { return@withContext it }
        copiar(context, uri, nombre, tamano)
    }

    private fun datos(context: Context, uri: Uri): Pair<String, Long> {
        val dicho = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0).orEmpty() to (if (c.isNull(1)) -1L else c.getLong(1)) else null
            }
        }.getOrNull()
        return (dicho?.first?.ifBlank { null } ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')) to (dicho?.second ?: -1L)
    }

    internal fun enBiblioteca(context: Context, uri: Uri, nombre: String, tamano: Long, songs: List<Song>): Song? {
        // content://media/…/audio/media/12 y …media.documents/document/audio:12 llevan el mismo número que usa la biblioteca.
        val fin = uri.lastPathSegment.orEmpty()
        val id = when (uri.authority) {
            "media" -> fin.toLongOrNull()?.takeIf { "audio" in uri.pathSegments }
            "com.android.providers.media.documents" -> fin.takeIf { it.startsWith("audio:") }?.substringAfter(':')?.toLongOrNull()
            else -> null
        }
        if (id != null) songs.firstOrNull { it.id == id }?.let { return it }
        if (tamano <= 0) return null
        return songs.filter { it.path.substringAfterLast('/').equals(nombre, ignoreCase = true) }
            .firstOrNull { s -> runCatching { context.contentResolver.openFileDescriptor(s.uri, "r")?.use { it.statSize } }.getOrNull() == tamano }
    }

    private suspend fun copiar(context: Context, uri: Uri, nombre: String, tamano: Long): Song? {
        val dir = carpeta(context).apply { mkdirs() }
        if (tamano > MAX_BYTES || dir.usableSpace - tamano.coerceAtLeast(0) < AIRE) return null
        val id = synchronized(this) { DESDE - numero++ }
        val audio = File(dir, "${arranque}_${-id}.audio")
        try {
            (context.contentResolver.openInputStream(uri) ?: return null).use { de ->
                audio.outputStream().use { a ->
                    val trozo = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = de.read(trozo)
                        if (n < 0) break
                        coroutineContext.ensureActive()
                        // El tamaño lo dice la otra app y puede no ser verdad.
                        total += n
                        if (total > MAX_BYTES) throw IOException("demasiado grande")
                        a.write(trozo, 0, n)
                    }
                }
            }
            val song = leer(audio, nombre, id) ?: throw IOException("no es un audio")
            ultima = song
            dir.listFiles()?.filter { it.path != song.path && it.path != song.coverPath }?.forEach { it.delete() }
            return song
        } catch (e: kotlinx.coroutines.CancellationException) { audio.delete(); throw e }
        catch (e: Exception) { audio.delete(); return null }
    }

    private fun leer(audio: File, nombre: String, id: Long): Song? {
        val porNombre = conTildes(nombre.substringBeforeLast('.')).trim().take(MAX_TEXTO).ifBlank { "Audio" }
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(audio.path)
            if (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == null) return null
            fun dato(k: Int) = r.extractMetadata(k)?.let(::conTildes)?.trim()?.take(MAX_TEXTO)?.ifBlank { null }
            val foto = runCatching { r.embeddedPicture }.getOrNull()?.takeIf { it.size <= MAX_FOTO }
                ?.let { b -> File(audio.path.removeSuffix(".audio") + ".foto").apply { writeBytes(b) }.path }
            return Song(id, dato(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: porNombre, dato(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: "Artista desconocido",
                dato(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty(), 0, dato(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0, path = audio.path, coverPath = foto)
        } catch (e: RuntimeException) { return null } finally { runCatching { r.release() } }
    }
}
