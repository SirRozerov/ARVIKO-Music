package org.arviko.music.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore

/** Las canciones sacadas de un video, para no guardarlas dos veces y que la biblioteca no las esconda por cortas. */
class DeVideos(private val context: Context) {
    private val prefs = context.getSharedPreferences("musica_de_videos", Context.MODE_PRIVATE)

    val ids: Set<Long> get() = prefs.all.values.mapNotNullTo(HashSet()) { it as? Long }

    fun anotar(claveVideo: String, cancion: Long) = prefs.edit().putLong(claveVideo, cancion).apply()

    fun yaGuardada(claveVideo: String): Boolean {
        val id = prefs.getLong(claveVideo, -1).takeIf { it >= 0 } ?: return false
        return runCatching {
            context.contentResolver.query(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id), arrayOf(MediaStore.Audio.Media._ID), null, null, null)?.use { it.count > 0 }
        }.getOrNull() ?: false
    }
}
