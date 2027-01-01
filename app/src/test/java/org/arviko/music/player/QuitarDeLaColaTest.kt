package org.arviko.music.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuitarDeLaColaTest {
    @Test fun siSeQuitaLaQueSuenaSigueLaProximaDelRecorrido() {
        val orden = listOf(4, 1, 3, 0, 2)
        assertEquals("se queda", 1, proximaQueQueda(orden, 1) { true })
        assertEquals(3, proximaQueQueda(orden, 1) { it != 1 })
        assertEquals("salta también las otras quitadas", 0, proximaQueQueda(orden, 1) { it !in setOf(1, 3) })
        assertEquals("era la última: vuelve a la primera", 4, proximaQueQueda(orden, 2) { it != 2 })
        assertNull(proximaQueQueda(orden, 2) { false })
    }
}
