package org.arviko.music.telegram

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.arviko.music.data.MusicDao
import org.arviko.music.data.PlaylistEntity
import org.arviko.music.data.TelegramSong
import java.io.File
import kotlin.coroutines.resume

const val CARPETA_MUSICA = "ARVIKO Music"

/** Guarda el audio donde el escáner de la biblioteca lo ve (MediaStore) y devuelve su id de canción. */
interface DestinoMusica {
    suspend fun guardar(nombre: String, mime: String, titulo: String, artista: String, origen: File): Long
}

class DestinoMediaStore(private val context: Context) : DestinoMusica {
    override suspend fun guardar(nombre: String, mime: String, titulo: String, artista: String, origen: File): Long =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= 29) guardarConMediaStore(nombre, mime, titulo, artista, origen)
            else guardarEnCarpetaPublica(nombre, origen)
        }

    private fun guardarConMediaStore(nombre: String, mime: String, titulo: String, artista: String, origen: File): Long {
        val resolver = context.contentResolver
        val valores = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, nombre)
            put(MediaStore.Audio.Media.MIME_TYPE, mime)
            put(MediaStore.Audio.Media.TITLE, titulo)
            put(MediaStore.Audio.Media.ARTIST, artista)
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/$CARPETA_MUSICA")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), valores)
            ?: error("No se pudo crear el archivo en Música")
        try {
            (resolver.openOutputStream(uri) ?: error("No se pudo escribir en Música")).use { salida -> origen.inputStream().use { it.copyTo(salida) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return ContentUris.parseId(uri)
    }

    // Antes de Android 10 no hay RELATIVE_PATH: se escribe en la carpeta pública y se pide al sistema que la indexe.
    @Suppress("DEPRECATION")
    private suspend fun guardarEnCarpetaPublica(nombre: String, origen: File): Long {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), CARPETA_MUSICA).apply { mkdirs() }
        val destino = File(dir, nombre).let { f -> if (f.exists()) File(dir, "${System.currentTimeMillis()}-$nombre") else f }
        origen.copyTo(destino)
        val uri = suspendCancellableCoroutine<android.net.Uri?> { cont ->
            MediaScannerConnection.scanFile(context, arrayOf(destino.absolutePath), null) { _, u -> cont.resume(u) }
        } ?: error("El sistema no indexó el archivo")
        return ContentUris.parseId(uri)
    }
}

private val RESERVADOS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

fun extensionDeMime(mime: String): String = when (mime.lowercase()) {
    "audio/mpeg", "audio/mp3" -> "mp3"
    "audio/mp4", "audio/x-m4a", "audio/m4a", "audio/aac" -> "m4a"
    "audio/ogg", "audio/opus" -> "ogg"
    "audio/flac", "audio/x-flac" -> "flac"
    "audio/wav", "audio/x-wav" -> "wav"
    else -> "mp3"
}

/** Android 10 o más no deja guardar en Música nada que no diga ser audio, y algunos canales suben canciones como «application/octet-stream». */
fun mimeParaGuardar(mime: String, nombreArchivo: String): String {
    if (mime.startsWith("audio/", ignoreCase = true)) return mime
    return when (nombreArchivo.substringAfterLast('.', "").lowercase()) {
        "m4a", "m4b", "mp4" -> "audio/mp4"
        "aac" -> "audio/aac"
        "ogg", "oga", "opus" -> "audio/ogg"
        "flac" -> "audio/flac"
        "wav" -> "audio/x-wav"
        else -> "audio/mpeg"
    }
}

// Lista cerrada: en «Mr. Big» lo que va tras el punto no es una extensión.
private val EXTENSIONES = setOf("mp3", "m4a", "m4b", "aac", "ogg", "oga", "opus", "flac", "wav", "wma", "mka", "mp4", "webm", "aif", "aiff", "amr", "3gp", "mid")

fun nombreSeguro(nombreArchivo: String, mime: String, titulo: String): String {
    val base = nombreArchivo.ifBlank { titulo }.replace(RESERVADOS, "_").trim().trim('.').ifBlank { "audio" }
    return if (base.substringAfterLast('.', "").lowercase() in EXTENSIONES) base else "$base.${extensionDeMime(mime)}"
}

class ImportadorAudio(
    private val context: Context,
    private val dao: MusicDao,
    private val destino: DestinoMusica,
) {
    private val carpetaPortadas get() = context.filesDir.resolve("portadas").apply { mkdirs() }

    suspend fun idDeDescargada(chatId: Long, mensajeId: Long): Long? = dao.telegramSong(chatId, mensajeId)?.songId?.takeIf(::sigueEnTelefono)

    // Si la persona borró la canción del teléfono hay que dejarla bajar otra vez.
    private fun sigueEnTelefono(songId: Long): Boolean = runCatching {
        context.contentResolver.query(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, songId), arrayOf(MediaStore.Audio.Media._ID), null, null, null)?.use { it.count > 0 }
    }.getOrNull() ?: true

    /** Copia el audio bajado a la música de la app y lo anota en Room. Si ya estaba, no lo duplica y devuelve el id existente. */
    suspend fun registrar(audio: AudioTg, rutaBajada: String, portadaRuta: String?): Long {
        idDeDescargada(audio.chatId, audio.mensajeId)?.let { return it }
        val origen = File(rutaBajada)
        val songId = destino.guardar(nombreSeguro(audio.nombreArchivo, audio.mime, audio.titulo), mimeParaGuardar(audio.mime, audio.nombreArchivo), audio.titulo, audio.artista, origen)
        val portada = portadaRuta?.let { copiarPortada(it, "tg_${audio.chatId}_${audio.mensajeId}") }
        dao.putTelegramSong(
            TelegramSong(audio.chatId, audio.mensajeId, songId, audio.titulo, audio.artista, audio.duracionSeg * 1000L, portada, System.currentTimeMillis()),
        )
        return songId
    }

    /** Crea una lista con lo ya descargado de ese canal; la foto del canal es la portada de la lista. null si no hay nada bajado. */
    suspend fun listaDesdeCanal(chatId: Long, nombre: String, fotoRuta: String?): Long? {
        val ids = idsParaLista(dao.telegramSongsOf(chatId))
        if (ids.isEmpty()) return null
        val portada = fotoRuta?.let { copiarPortada(it, "canal_$chatId") }
        val lista = dao.insert(PlaylistEntity(name = nombre.trim().ifBlank { "Canal" }, coverPath = portada))
        dao.appendToPlaylist(lista, ids)
        return lista
    }

    private suspend fun copiarPortada(origen: String, nombre: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(origen)
            val ext = src.extension.ifBlank { "jpg" }
            File(carpetaPortadas, "$nombre.$ext").also { src.copyTo(it, overwrite = true) }.absolutePath
        }.getOrNull()
    }
}

fun idsParaLista(filas: List<TelegramSong>): List<Long> = filas.sortedBy { it.messageId }.map { it.songId }.distinct()
