package org.arviko.music.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.arviko.music.data.Song

fun itemDe(s: Song): MediaItem = MediaItem.Builder()
    .setMediaId(s.id.toString())
    .setUri(s.uri)
    .setMediaMetadata(
        MediaMetadata.Builder().setTitle(s.title).setArtist(s.artist).setAlbumTitle(s.album).setDurationMs(s.durationMs.takeIf { it > 0 })
            .setArtworkUri(s.coverPath?.let { android.net.Uri.fromFile(java.io.File(it)) } ?: s.uri.takeIf { !s.sinGuardar }).build(),
    )
    .build()

// Android pide al servicio retomar la música (tarjeta del panel rápido, botón del widget) cuando la app ya no está viva.
class UltimaCola(context: Context) {
    private val prefs = context.getSharedPreferences("ultima_cola", Context.MODE_PRIVATE)

    /** [orden] es el recorrido de la mezcla (posiciones de [ids] en el orden en que suenan); null si no hay mezcla. */
    fun guardar(ids: List<Long>, indice: Int, posicionMs: Long, orden: List<Int>? = null) {
        // Con colas enormes se guarda un tramo de 500 alrededor de la canción que suena, siguiendo el orden en que suenan.
        val recorrido = orden?.takeIf { it.size == ids.size } ?: ids.indices.toList()
        val desde = (recorrido.indexOf(indice) - MAX / 2).coerceIn(0, (ids.size - MAX).coerceAtLeast(0))
        val tramo = recorrido.drop(desde).take(MAX)
        val guardadas = tramo.sorted()
        val nueva = guardadas.withIndex().associate { (n, vieja) -> vieja to n }
        prefs.edit().putString("ids", guardadas.joinToString(",") { ids[it].toString() }).putInt("indice", nueva[indice] ?: 0).putLong("pos", posicionMs)
            .putString("orden", if (orden == null) "" else tramo.joinToString(",") { nueva.getValue(it).toString() }).apply()
    }

    private companion object { const val MAX = 500 }

    val ids: List<Long> get() = prefs.getString("ids", "").orEmpty().split(",").mapNotNull { it.toLongOrNull() }
    val indice: Int get() = prefs.getInt("indice", 0)
    val posicionMs: Long get() = prefs.getLong("pos", 0)
    val orden: List<Int> get() = prefs.getString("orden", "").orEmpty().split(",").mapNotNull { it.toIntOrNull() }
    var mezcla: Boolean
        get() = prefs.getBoolean("mezcla", false)
        set(v) = prefs.edit().putBoolean("mezcla", v).apply()
}

/** Lo apuntado tal cual, para poder devolverlo. */
internal data class ColaApuntada(val ids: List<Long>, val indice: Int, val posicionMs: Long, val orden: List<Int>)

internal fun UltimaCola.apuntada() = ColaApuntada(ids, indice, posicionMs, orden)
internal fun UltimaCola.apuntar(c: ColaApuntada) = guardar(c.ids, c.indice, c.posicionMs, c.orden.ifEmpty { null })

class ColaGuardada(val canciones: List<Song>, val indice: Int, val posicionMs: Long, val orden: List<Int>?)

/** Null si no queda ninguna. Si se borraron canciones, las demás conservan su sitio, también dentro de la mezcla. */
internal fun UltimaCola.recuperar(porId: Map<Long, Song>): ColaGuardada? {
    val antes = ids
    val quedan = antes.indices.filter { antes[it] in porId }
    if (quedan.isEmpty()) return null
    val nueva = quedan.withIndex().associate { (n, vieja) -> vieja to n }
    val recorrido = orden.takeIf { it.sorted() == antes.indices.toList() }
    val camino = recorrido ?: antes.indices.toList()
    // Si justo falta la que sonaba, sigue la próxima que quede.
    val actual = camino.drop(camino.indexOf(indice).coerceAtLeast(0)).firstOrNull { it in nueva } ?: camino.last { it in nueva }
    val cancion = porId.getValue(antes[actual])
    // Guardada justo al terminar: seguir ahí serían dos segundos de silencio y a la siguiente.
    val pos = if (actual == indice && (cancion.durationMs <= 0 || posicionMs < cancion.durationMs - 2000)) posicionMs else 0L
    return ColaGuardada(quedan.map { porId.getValue(antes[it]) }, nueva.getValue(actual), pos, recorrido?.mapNotNull { nueva[it] })
}
