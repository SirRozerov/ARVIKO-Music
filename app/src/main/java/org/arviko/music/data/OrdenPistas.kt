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

/** Las que no traen número van al final, por título. */
fun List<Song>.enOrdenDeDisco(): List<Song> = alfabetico { it.title }.sortedBy { if (it.pista > 0) it.pista else Int.MAX_VALUE }

/** Como en un diccionario en español: «Ángel» va con la A y «Ñico» después de la N, no al final detrás de la Z. */
fun <T> List<T>.alfabetico(texto: (T) -> String): List<T> {
    val espanol = Collator.getInstance(Locale("es")).apply { strength = Collator.PRIMARY }
    return map { it to espanol.getCollationKey(texto(it).trim()) }.sortedBy { it.second }.map { it.first }
}
