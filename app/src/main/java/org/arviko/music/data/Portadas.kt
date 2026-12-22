package org.arviko.music.data

/**
 * Canciones de las que sale la portada de una lista: las primeras, en su orden, que de verdad tienen imagen y sin repetirla.
 * Devuelve [cuantas] o una sola (nunca un mosaico con huecos); vacío si ninguna tiene. [huella] da null cuando no hay imagen o está dañada.
 */
suspend fun elegirPortadas(songs: List<Song>, cuantas: Int, huella: suspend (Song) -> String?): List<Song> {
    val elegidas = mutableListOf<Song>()
    val vistas = mutableSetOf<String>()
    val albumes = mutableSetOf<Long>()
    val saltadas = mutableListOf<Song>()
    suspend fun probar(s: Song) {
        val h = huella(s) ?: return
        if (vistas.add(h)) { elegidas += s; albumes += s.albumId }
    }
    for (s in songs.distinctBy { it.id }) {
        if (s.coverPath == null && s.albumId in albumes) { saltadas += s; continue }
        probar(s)
        if (elegidas.size == cuantas) return elegidas
    }
    // Android junta en un mismo «álbum» las canciones sueltas de una carpeta aunque cada una lleve su foto; se miran solo unas pocas para no leer cientos de archivos.
    for (s in saltadas.take(24)) {
        probar(s)
        if (elegidas.size == cuantas) return elegidas
    }
    return elegidas.take(1)
}
