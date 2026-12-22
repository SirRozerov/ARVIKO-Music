package org.arviko.music.data

import org.junit.Assert.assertEquals
import org.junit.Test

class EscuchaTest {
    private val abiertas = ArrayList<Triple<Long, Long, Long>>()
    private val finales = HashMap<Int, Long>()
    private val escucha = Escucha<Int>(
        abrir = { id, inicio, ms -> abiertas.add(Triple(id, inicio, ms)); finales[abiertas.lastIndex] = ms; abiertas.lastIndex },
        actualizar = { m, ms -> finales[m] = ms },
    )

    @Test fun mitadDeCancionSoloSumaLoOido() {
        escucha.cambio(1, true, 0)
        escucha.cambio(2, true, 90_000)
        assertEquals(90_000L, finales[0])
    }

    @Test fun pausasNoCuentan() {
        escucha.cambio(1, true, 0)
        escucha.cambio(1, false, 30_000)
        escucha.cambio(1, true, 600_000)
        escucha.cambio(1, false, 620_000)
        assertEquals(1, abiertas.size)
        assertEquals(50_000L, finales[0])
    }

    @Test fun saltarPronto_noCuentaReproduccion() {
        escucha.cambio(1, true, 0)
        escucha.cambio(2, true, 4_000)
        escucha.cambio(2, false, 5_000)
        assertEquals(0, abiertas.size)
    }

    @Test fun repetirUnaCancionEsOtraReproduccion() {
        escucha.cambio(1, true, 0)
        escucha.cambio(1, true, 60_000, reinicio = true)
        escucha.cambio(1, false, 100_000)
        assertEquals(2, abiertas.size)
        assertEquals(60_000L, finales[0]); assertEquals(40_000L, finales[1])
    }

    @Test fun minutosUsanLoEscuchadoYLoAntiguoLaDuracion() {
        val plays = listOf(Play(songId = 1, playedAt = 0, listenedMs = 90_000), Play(songId = 1, playedAt = 0))
        assertEquals((90_000L + 180_000L) / 60_000, minutosEscuchados(plays) { 180_000L })
    }
}
