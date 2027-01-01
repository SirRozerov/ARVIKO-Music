package org.arviko.music.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OidaDeVerdadTest {
    private val oidas = ArrayList<Long>()
    private val o = OidaDeVerdad { oidas += it }

    @Test fun cuentaUnaVezAlLlegarACincoSegundos() {
        assertEquals(5_000L, o.cambio(0, 7, true)); assertEquals(1_000L, o.cambio(4_000, 7, true)); assertEquals(emptyList<Long>(), oidas)
        assertNull(o.cambio(5_000, 7, true)); o.cambio(60_000, 7, true)
        assertEquals(listOf(7L), oidas)
    }

    @Test fun laPausaNoSumaYPasarRapidoNoCuenta() {
        o.cambio(0, 7, true); o.cambio(3_000, 7, false); assertEquals(2_000L, o.cambio(90_000, 7, true))
        o.cambio(91_000, 8, true); o.cambio(92_000, null, false)
        assertEquals(emptyList<Long>(), oidas)
    }

    @Test fun volverAPonerlaCuentaOtraVez() {
        o.cambio(0, 7, true); o.cambio(6_000, 8, true); o.cambio(12_000, 7, true); o.cambio(18_000, 7, false)
        assertEquals(listOf(7L, 8L, 7L), oidas)
    }
}
