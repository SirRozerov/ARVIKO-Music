package org.arviko.music.data

import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** [dicho] es lo mismo que [explica] cuando ya se consiguió, para la imagen que se comparte. */
data class Logro(val id: String, val titulo: String, val explica: String, val dicho: String, val meta: Long, val lleva: Long) {
    val hecho get() = lleva >= meta
}

fun calcularLogros(plays: List<Play>, songs: Map<Long, Song>, favoritas: Int, listas: Int, zona: ZoneId = ZoneId.systemDefault()): List<Logro> {
    fun cuando(p: Play) = Instant.ofEpochMilli(p.playedAt).atZone(zona)
    fun duracion(id: Long) = songs[id]?.durationMs ?: 0L
    val horas = minutosEscuchados(plays, ::duracion) / 60
    val porDia = plays.groupBy { cuando(it).toLocalDate() }
    val racha = mejorRacha(porDia.keys)
    val artistas = artistasDe(plays.map { it.songId }.distinct().mapNotNull { songs[it] }).size.toLong()
    val repetida = plays.groupingBy { it.songId }.eachCount().values.maxOrNull()?.toLong() ?: 0L
    val maraton = porDia.values.maxOfOrNull { minutosEscuchados(it, ::duracion) } ?: 0L
    val total = plays.size.toLong()
    return listOf(
        Logro("puestas-1", "Primera canción", "Pon tu primera canción", "Ya puse mi primera canción", 1, total),
        Logro("puestas-100", "Cien canciones", "Pon 100 canciones", "Ya puse 100 canciones", 100, total),
        Logro("puestas-1000", "Mil canciones", "Pon 1000 canciones", "Ya puse 1000 canciones", 1000, total),
        Logro("puestas-10000", "Diez mil canciones", "Pon 10 000 canciones", "Ya puse 10 000 canciones", 10_000, total),
        Logro("horas-10", "Diez horas de música", "Escucha 10 horas en total", "Llevo 10 horas de música", 10, horas),
        Logro("horas-100", "Cien horas de música", "Escucha 100 horas en total", "Llevo 100 horas de música", 100, horas),
        Logro("horas-500", "Quinientas horas", "Escucha 500 horas en total", "Llevo 500 horas de música", 500, horas),
        Logro("racha-7", "Semana completa", "Pon música 7 días seguidos", "7 días seguidos con música", 7, racha),
        Logro("racha-30", "Un mes entero", "Pon música 30 días seguidos", "30 días seguidos con música", 30, racha),
        Logro("racha-100", "Cien días seguidos", "Pon música 100 días seguidos", "100 días seguidos con música", 100, racha),
        Logro("artistas-25", "Oído curioso", "Escucha a 25 artistas distintos", "He escuchado a 25 artistas", 25, artistas),
        Logro("artistas-100", "Gran explorador", "Escucha a 100 artistas distintos", "He escuchado a 100 artistas", 100, artistas),
        Logro("repetida-50", "Esa es la mía", "Pon la misma canción 50 veces", "Puse la misma canción 50 veces", 50, repetida),
        Logro("maraton-180", "Maratón", "Escucha 3 horas en un mismo día", "3 horas de música en un día", 180, maraton),
        Logro("noche-50", "Búho", "Pon 50 canciones de madrugada", "50 canciones de madrugada", 50, plays.count { cuando(it).hour < 5 }.toLong()),
        Logro("temprano-50", "Madrugador", "Pon 50 canciones entre las 5 y las 8", "50 canciones al amanecer", 50, plays.count { cuando(it).hour in 5..7 }.toLong()),
        Logro("favoritas-50", "Corazón lleno", "Guarda 50 canciones favoritas", "Tengo 50 canciones favoritas", 50, favoritas.toLong()),
        Logro("listas-5", "DJ de la casa", "Crea 5 listas", "Ya hice 5 listas", 5, listas.toLong()),
    )
}

internal fun mejorRacha(dias: Set<LocalDate>): Long {
    var mejor = 0L
    for (d in dias) {
        if (d.minusDays(1) in dias) continue
        var n = 1L
        while (d.plusDays(n) in dias) n++
        mejor = maxOf(mejor, n)
    }
    return mejor
}

/** Un logro ganado no se pierde aunque se borre el historial. */
class MemoriaLogros(context: Context) {
    private val prefs = context.getSharedPreferences("logros", Context.MODE_PRIVATE)
    private fun leer(k: String) = prefs.getStringSet(k, emptySet()).orEmpty().toSet()

    fun conservar(l: List<Logro>): List<Logro> {
        val antes = leer("hechos")
        val ahora = l.filter { it.hecho }.mapTo(HashSet()) { it.id } + antes
        if (ahora != antes) prefs.edit().putStringSet("hechos", ahora).apply()
        return l.map { if (!it.hecho && it.id in antes) it.copy(lleva = it.meta) else it }
    }

    fun nuevos(l: List<Logro>): List<Logro> = leer("vistos").let { v -> l.filter { it.hecho && it.id !in v } }
    fun marcarVistos(l: List<Logro>) = prefs.edit().putStringSet("vistos", leer("vistos") + l.filter { it.hecho }.map { it.id }).apply()
}
