package org.arviko.music.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasoTest {
    private fun cuadros(hz: Int, desfase: Long, segundos: Int = 5): List<Long> {
        val entre = 1_000_000_000L / hz
        val salen = ArrayList<Long>()
        var va = desfase
        while (va < segundos * 1_000_000_000L) {
            salen += va
            val despierta = va + 2_000_000 + hastaElPaso(va) * 1_000_000
            va = desfase + ((despierta - desfase) / entre + 1) * entre
        }
        return salen
    }

    @Test fun salenUnosTreintaPorSegundo() {
        for (hz in listOf(60, 90, 120)) for (desfase in 1..16) {
            val porSegundo = cuadros(hz, desfase * 1_000_000L).size / 5
            assertTrue("$hz Hz con desfase $desfase: $porSegundo", porSegundo in 29..31)
        }
    }

    @Test fun dosAnimacionesQueEmpiezanEnOtroMomentoPintanLosMismosCuadros() {
        val entre = 1_000_000_000L / 60
        val una = cuadros(60, 5_000_000)
        val otra = cuadros(60, 5_000_000 + 7 * entre)
        val juntas = (una + otra).filter { it > 1_000_000_000 }.toSet()
        assertEquals(una.count { it > 1_000_000_000 }.toDouble(), juntas.size.toDouble(), 3.0)
    }
}
