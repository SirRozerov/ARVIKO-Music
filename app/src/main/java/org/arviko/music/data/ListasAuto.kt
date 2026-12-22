package org.arviko.music.data

import java.time.Instant
import java.time.ZoneId

/** Audios de más de 20 minutos: programas, conciertos, mezclas y libros. */
const val AUDIO_LARGO_MS = 20 * 60_000L

enum class ListaAuto(val nombre: String, val explica: String) {
    Recientes("Recién llegadas", "Lo que agregaste en los últimos 30 días"),
    DelMes("Lo mejor del mes", "Lo que más has puesto en los últimos 30 días"),
    Olvidadas("Olvidadas", "Te gustaban y hace más de dos meses que no suenan"),
    SinEstrenar("Sin estrenar", "Canciones que todavía no has puesto"),
    Noche("Para la noche", "Lo que sueles poner después de las diez"),
    Largas("Audios largos", "Duran más de 20 minutos y siguen por donde ibas"),
}

/** Se hacen solas con lo que hay en el teléfono; las que salen vacías no se devuelven. */
fun listasAutomaticas(songs: List<Song>, plays: List<Play>, ahora: Long = System.currentTimeMillis(), zona: ZoneId = ZoneId.systemDefault()): Map<ListaAuto, List<Song>> {
    val porCancion = plays.groupBy { it.songId }
    val mes = ahora - 30 * DIA_MS
    fun veces(s: Song) = porCancion[s.id].orEmpty()
    fun deNoche(p: Play) = Instant.ofEpochMilli(p.playedAt).atZone(zona).hour.let { it >= 22 || it < 5 }
    return mapOf(
        ListaAuto.Recientes to songs.filter { it.addedAt * 1000 >= mes }.sortedByDescending { it.addedAt }.take(200),
        ListaAuto.DelMes to songs.map { s -> s to veces(s).count { it.playedAt >= mes } }.filter { it.second >= 2 }.sortedByDescending { it.second }.take(50).map { it.first },
        ListaAuto.Olvidadas to songs.filter { s -> veces(s).let { v -> v.size >= 3 && v.maxOf { it.playedAt } < ahora - 60 * DIA_MS } }.sortedByDescending { veces(it).size }.take(100),
        ListaAuto.SinEstrenar to songs.filter { it.id !in porCancion }.sortedByDescending { it.addedAt }.take(500),
        ListaAuto.Noche to songs.map { s -> s to veces(s).count(::deNoche) }.filter { (s, n) -> n >= 3 && n * 2 >= veces(s).size }.sortedByDescending { it.second }.take(50).map { it.first },
        ListaAuto.Largas to songs.filter { it.durationMs >= AUDIO_LARGO_MS },
    ).filterValues { it.isNotEmpty() }
}

private const val DIA_MS = 86_400_000L
