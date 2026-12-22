package org.arviko.music.data

import java.time.Instant
import java.time.ZoneId

enum class Periodo(val etiqueta: String, val dias: Int, val titulo: String) {
    Semana("Semana", 7, "Tu semana"), Mes("Mes", 30, "Tu mes"), Anio("Año", 365, "Tu año")
}

data class Resumen(
    val reproducciones: Int,
    val minutos: Long,
    val canciones: List<Pair<Song, Int>>,
    val artistas: List<Pair<String, Int>>,
    val racha: Int,
    val horaFavorita: Int?,
)

fun calcularResumen(plays: List<Play>, songs: Map<Long, Song>, periodo: Periodo, ahora: Long = System.currentTimeMillis(), zona: ZoneId = ZoneId.systemDefault()): Resumen {
    val desde = ahora - periodo.dias * 86_400_000L
    val enPeriodo = plays.filter { it.playedAt >= desde && it.songId in songs }
    val canciones = enPeriodo.groupingBy { it.songId }.eachCount().entries
        .sortedByDescending { it.value }.map { songs.getValue(it.key) to it.value }
    val artistas = artistasDe(enPeriodo.map { songs.getValue(it.songId) }).map { it.nombre to it.canciones.size }.sortedByDescending { it.second }
    val minutos = minutosEscuchados(enPeriodo) { songs.getValue(it).durationMs }
    val hora = enPeriodo.groupingBy { Instant.ofEpochMilli(it.playedAt).atZone(zona).hour }.eachCount()
        .maxByOrNull { it.value }?.key
    return Resumen(enPeriodo.size, minutos, canciones, artistas, racha(plays, ahora, zona), hora)
}

// La racha cuenta días seguidos con música; si hoy aún no has puesto nada, no se rompe hasta mañana.
fun racha(plays: List<Play>, ahora: Long, zona: ZoneId): Int {
    val dias = plays.map { Instant.ofEpochMilli(it.playedAt).atZone(zona).toLocalDate() }.toSet()
    var dia = Instant.ofEpochMilli(ahora).atZone(zona).toLocalDate()
    if (dia !in dias) dia = dia.minusDays(1)
    var n = 0
    while (dia in dias) { n++; dia = dia.minusDays(1) }
    return n
}
