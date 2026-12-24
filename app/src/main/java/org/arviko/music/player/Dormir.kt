package org.arviko.music.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Lo que el temporizador de sueño le pide al sonido. El que pausa es PlayerController; aquí solo se baja el volumen antes. */
sealed interface PlanDeSueno {
    class ALaHora(val finMs: Long, val totalMs: Long) : PlanDeSueno
    data object AlAcabarLaCancion : PlanDeSueno
}

object Dormir {
    val plan = MutableStateFlow<PlanDeSueno?>(null)

    fun bajadaALaHora(totalMs: Long) = minOf(60_000L, totalMs / 2).coerceAtLeast(1)
    fun bajadaDeCancion(duracionMs: Long) = minOf(30_000L, duracionMs / 3).coerceAtLeast(1)

    /** De 1 a 0 según lo que falta. El oído nota poco el principio de una bajada recta: al cuadrado se oye pareja. */
    fun volumen(faltaMs: Long, bajadaMs: Long): Float = (faltaMs.toFloat() / bajadaMs).coerceIn(0f, 1f).let { it * it }
}

object Mezcla {
    /** Las dos canciones juntas suenan siempre igual de fuerte: con curvas rectas habría un bache a la mitad. */
    fun entra(t: Float) = sin(t.coerceIn(0f, 1f) * PI / 2).toFloat()
    fun sale(t: Float) = cos(t.coerceIn(0f, 1f) * PI / 2).toFloat().coerceAtLeast(0f)

    const val CORTA_MS = 1_500L

    /** Dónde empieza la mezcla, o null si ya no queda sitio para que se note. */
    fun inicio(posicionMs: Long, duracionMs: Long, mezclaMs: Long): Long? {
        if (mezclaMs <= 0 || duracionMs < mezclaMs * 3) return null
        return maxOf(duracionMs - mezclaMs, posicionMs + 700).takeIf { duracionMs - it >= CORTA_MS }
    }
}
