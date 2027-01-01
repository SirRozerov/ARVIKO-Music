package org.arviko.music.data

class Artista(val clave: String, val nombre: String, val canciones: List<Song>)

private val HUECOS = Regex("\\s+")

private fun sinHuecos(nombre: String): String {
    val t = nombre.trim()
    return if (t.indices.any { t[it] < ' ' || t[it] == ' ' && t[it - 1] == ' ' }) t.replace(HUECOS, " ") else t
}

fun claveDeArtista(nombre: String): String = sinHuecos(nombre).lowercase()

/** «Maxxo», «MAXXO» y « maxxo » son el mismo artista; se enseña la forma más repetida. */
fun artistasDe(songs: List<Song>): List<Artista> = songs.groupBy { claveDeArtista(it.artist) }
    .map { (clave, lista) -> Artista(clave, nombreMasUsado(lista), lista) }
    .alfabetico { it.clave }

private fun nombreMasUsado(lista: List<Song>): String =
    lista.groupingBy { sinHuecos(it.artist) }.eachCount().entries
        .maxWith(compareBy({ it.value }, { it.key != it.key.lowercase() && it.key != it.key.uppercase() })).key
