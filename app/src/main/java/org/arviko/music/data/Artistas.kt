package org.arviko.music.data

class Artista(val clave: String, val nombre: String, val canciones: List<Song>)

private val HUECOS = Regex("\\s+")

fun claveDeArtista(nombre: String): String = nombre.trim().replace(HUECOS, " ").lowercase()

/** «Maxxo», «MAXXO» y « maxxo » son el mismo artista; se enseña la forma más repetida. */
fun artistasDe(songs: List<Song>): List<Artista> = songs.groupBy { claveDeArtista(it.artist) }
    .map { (clave, lista) -> Artista(clave, nombreMasUsado(lista), lista) }
    .sortedBy { it.clave }

private fun nombreMasUsado(lista: List<Song>): String =
    lista.groupingBy { it.artist.trim().replace(HUECOS, " ") }.eachCount().entries
        .maxWith(compareBy({ it.value }, { it.key != it.key.lowercase() && it.key != it.key.uppercase() })).key
