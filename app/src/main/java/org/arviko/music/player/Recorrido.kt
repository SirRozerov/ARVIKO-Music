package org.arviko.music.player

import androidx.media3.common.C
import androidx.media3.common.Player

// El recorrido es la lista de puestos de la cola en el orden en que van a sonar. Sin mezcla es 0, 1, 2…

internal fun recorridoDe(p: Player): List<Int> {
    val total = p.mediaItemCount
    if (!p.shuffleModeEnabled) return List(total) { it }
    val t = p.currentTimeline
    val orden = ArrayList<Int>(total)
    var i = if (t.isEmpty) C.INDEX_UNSET else t.getFirstWindowIndex(true)
    while (i != C.INDEX_UNSET && orden.size < total) { orden += i; i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true) }
    return if (orden.size == total) orden else List(total) { it }
}

/** El recorrido tras meter [cuantas] canciones en el puesto [en] de la cola para que suenen detrás de [detrasDe]; con null, al final. */
internal fun meterEnRecorrido(orden: List<Int>, en: Int, cuantas: Int, detrasDe: Int?): List<Int> {
    val corrido = orden.map { if (it >= en) it + cuantas else it }
    val sitio = if (detrasDe == null) corrido.size else orden.indexOf(detrasDe) + 1
    return corrido.take(sitio) + List(cuantas) { en + it } + corrido.drop(sitio)
}

internal fun moverEnRecorrido(orden: List<Int>, desde: Int, hasta: Int): List<Int> = orden.toMutableList().apply { add(hasta, removeAt(desde)) }

/** La actual si se queda; si no, la próxima que se quede o, si ya no hay más adelante, la primera. Null si no queda ninguna. */
internal fun proximaQueQueda(orden: List<Int>, actual: Int, queda: (Int) -> Boolean): Int? = orden.drop(orden.indexOf(actual).coerceAtLeast(0)).firstOrNull(queda) ?: orden.firstOrNull(queda)

/** Mezcla que empieza por la elegida: si cayera en medio, las de delante no sonarían hasta dar la vuelta. */
internal fun mezclarDesde(total: Int, primera: Int): List<Int> = listOf(primera) + (0 until total).filter { it != primera }.shuffled()
