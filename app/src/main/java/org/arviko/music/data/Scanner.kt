package org.arviko.music.data

import android.content.Context
import android.provider.MediaStore

private val WINDOWS = java.nio.charset.Charset.forName("windows-1252")
private val TILDE_ROTA = Regex("[\u00C2-\u00F4][\u0080-\u00BF\u0152-\u2122]")

/** Android a veces lee mal las etiquetas de un MP3 y enseña «CafÃ©» en vez de «Café». Solo se cambia si al deshacerlo sale un texto correcto. */
internal fun conTildes(t: String): String {
    if (!TILDE_ROTA.containsMatchIn(t)) return t
    val bytes = java.io.ByteArrayOutputStream()
    for (c in t) when {
        c.code < 256 -> bytes.write(c.code)
        WINDOWS.newEncoder().canEncode(c) -> bytes.write(c.toString().toByteArray(WINDOWS))
        else -> return t
    }
    return runCatching { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes.toByteArray())).toString() }.getOrDefault(t)
}

object Scanner {
    // La carpeta solo existe desde Android 10; antes no se puede filtrar por carpeta.
    private val folderColumn = if (android.os.Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.RELATIVE_PATH else null

    fun folders(context: Context): List<Pair<String, Int>> {
        val col = folderColumn ?: return emptyList()
        val counts = HashMap<String, Int>()
        context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(col), "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null)?.use { c ->
            while (c.moveToNext()) { val f = c.getString(0) ?: continue; counts[f] = (counts[f] ?: 0) + 1 }
        }
        return counts.toList().sortedBy { it.first.lowercase() }
    }

    private fun pathOf(c: android.database.Cursor): String {
        val name = c.getString(c.columnCount - 1) ?: return ""
        return if (folderColumn != null) (c.getString(7) ?: "") + name else name
    }

    fun ids(context: Context): Set<Long>? = runCatching {
        context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Audio.Media._ID), null, null, null)?.use { c ->
            HashSet<Long>(c.count).apply { while (c.moveToNext()) add(c.getLong(0)) }
        }
    }.getOrNull()

    /** Nombre de archivo de lo que la app ha bajado y sigue en el teléfono; null si no se pudo mirar. */
    fun bajadas(context: Context, carpeta: String): Set<String>? = runCatching {
        @Suppress("DEPRECATION") val ruta = folderColumn ?: MediaStore.Audio.Media.DATA
        context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Audio.Media.DISPLAY_NAME), "$ruta LIKE ?", arrayOf("%$carpeta/%"), null)?.use { c ->
            HashSet<String>(c.count).apply { while (c.moveToNext()) c.getString(0)?.let { add(it.lowercase()) } }
        }
    }.getOrNull()

    /** Con [todo], también lo que la biblioteca oculta: audios cortos y carpetas quitadas. */
    fun scan(context: Context, todo: Boolean = false): List<Song> {
        val result = ArrayList<Song>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
        ) + listOfNotNull(folderColumn, MediaStore.Audio.Media.TRACK, MediaStore.Audio.Media.DATE_MODIFIED, MediaStore.Audio.Media.DISPLAY_NAME)
        val minMs = if (!todo && Settings.hideShort.value) Settings.minSeconds.value * 1000L else 0L
        val excluded = Settings.excluded.value
        // Lo que la persona sacó de un reel lo quiere ver aunque dure segundos.
        val deVideos = if (minMs > 0) DeVideos(context).ids else emptySet()
        val sinTope = if (deVideos.isEmpty()) "" else " OR ${MediaStore.Audio.Media._ID} IN (${deVideos.joinToString(",")})"
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND (${MediaStore.Audio.Media.DURATION} >= ?$sinTope)"
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection,
            arrayOf(minMs.toString()), "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
        )?.use { c ->
            val cambio = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
            val pista = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            while (c.moveToNext()) {
                if (!todo && folderColumn != null && c.getString(7) in excluded) continue
                val artist = c.getString(2)?.takeUnless { it == "<unknown>" }?.let(::conTildes) ?: "Artista desconocido"
                result += Song(c.getLong(0), c.getString(1)?.let(::conTildes) ?: "Sin título", artist, c.getString(3)?.let(::conTildes) ?: "", c.getLong(4), c.getLong(5), c.getLong(6), pathOf(c), modifiedAt = c.getLong(cambio), pista = c.getInt(pista))
            }
        }
        return result
    }
}
