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
) {
    /** Se está escuchando desde Telegram y no está en el teléfono. */
    val sinGuardar: Boolean get() = id < 0
    val uri: Uri get() = if (sinGuardar) org.arviko.music.telegram.SinGuardar.uri(id) else ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
}

fun formatDuration(ms: Long): String {
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}
