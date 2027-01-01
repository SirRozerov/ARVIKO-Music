package org.arviko.music.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val addedAt: Long = 0,
    val path: String = "",
    val coverPath: String? = null,
    val fromTelegram: Boolean = false,
    val modifiedAt: Long = 0,
    /** Como la da Android: el disco en los millares y el número de pista detrás; 0 si no se sabe. */
    val pista: Int = 0,
) {
    /** No es de la biblioteca: se escucha desde Telegram, es una muestra de un artista o la abrió otra app. */
    val sinGuardar: Boolean get() = id < 0
    val uri: Uri get() = if (Abiertas.es(id)) Uri.fromFile(java.io.File(path)) else if (Muestras.es(id)) Uri.parse(path) else if (sinGuardar) org.arviko.music.telegram.SinGuardar.uri(id) else ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
}

fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val s = total % 60
    return if (s < 10) "${total / 60}:0$s" else "${total / 60}:$s"
}
