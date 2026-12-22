package org.arviko.music.data

import java.text.Collator
import java.util.Locale

enum class OrdenPistas(val nombre: String) { Fecha("Fecha añadida"), Titulo("Título"), Artista("Artista"), Duracion("Duración") }

fun List<Song>.enOrden(orden: OrdenPistas): List<Song> = when (orden) {
    OrdenPistas.Fecha -> sortedByDescending { it.addedAt }
    OrdenPistas.Titulo -> alfabetico { it.title }
    OrdenPistas.Artista -> alfabetico { it.artist }
    OrdenPistas.Duracion -> sortedByDescending { it.durationMs }
}

private fun List<Song>.alfabetico(texto: (Song) -> String): List<Song> {
    val espanol = Collator.getInstance(Locale("es")).apply { strength = Collator.PRIMARY }
    return map { it to espanol.getCollationKey(texto(it).trim()) }.sortedBy { it.second }.map { it.first }
}
