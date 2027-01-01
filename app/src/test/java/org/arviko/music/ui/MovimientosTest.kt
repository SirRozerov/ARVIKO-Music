package org.arviko.music.ui

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class MovimientosTest {
    @Test fun elEmojiYLosAcentosCuentanComoUnaLetra() {
        assertEquals(listOf("a", "é", "🎵"), letrasDe("aé🎵").map { "aé🎵".substring(it) })
        assertEquals(listOf("e\u0301", "x"), letrasDe("e\u0301x").map { "e\u0301x".substring(it) })
        assertTrue(letrasDe("").isEmpty())
    }

    @Test fun elPaseVaHaciaDondeSeFue() {
        assertEquals(1, ladoDelPase(2, 3, 10)); assertEquals(-1, ladoDelPase(3, 2, 10))
        assertEquals("del último al primero se sigue", 1, ladoDelPase(9, 0, 10))
        assertEquals("del primero al último se vuelve", -1, ladoDelPase(0, 9, 10))
        assertEquals(1, ladoDelPase(-1, 0, 1))
        assertEquals(-1, ladoDelPase(1, 0, 2))
    }

    @Test fun elLadoPedidoSeUsaUnaVezYCaduca() {
        val p = PaseDePortada(1)
        assertNull(p.tomarPedido(0))
        p.pedir(-1, 1_000); assertEquals(-1, p.tomarPedido(1_200)); assertNull(p.tomarPedido(1_200))
        p.pedir(-1, 1_000); assertNull("«Anterior» solo reinició la canción", p.tomarPedido(60_000))
    }

    @Test fun siElDedoSueltaAntesLaVecinaSeVa() = kotlinx.coroutines.runBlocking {
        val p = PaseDePortada(1)
        p.otra = 2; p.x.snapTo(-.1f)
        val reloj = object : androidx.compose.runtime.MonotonicFrameClock {
            var ahora = 0L
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { kotlinx.coroutines.yield(); ahora += 16_000_000; return onFrame(ahora) }
        }
        kotlinx.coroutines.withContext(reloj) { p.volver() }
        assertEquals(0f, p.x.value, 0f); assertNull(p.otra); assertEquals(1L, p.puesta)
    }

    @Test fun asomaLaCancionDeVerdad() {
        val ids = listOf(10L, 11L, 12L, 13L)
        assertEquals(12L, vecina(ids, listOf(0, 1, 2, 3), 1, 1, false))
        assertEquals("con la mezcla, la que toca en el recorrido", 10L, vecina(ids, listOf(2, 3, 0, 1), 1, 1, false))
        assertNull("en la última no hay otra", vecina(ids, listOf(0, 1, 2, 3), 3, 1, false))
        assertNull("en la primera tampoco", vecina(ids, listOf(0, 1, 2, 3), 0, -1, false))
        assertEquals("repitiendo todas se da la vuelta", 10L, vecina(ids, listOf(0, 1, 2, 3), 3, 1, true))
        assertEquals(13L, vecina(ids, listOf(0, 1, 2, 3), 0, -1, true))
        assertNull(vecina(emptyList(), emptyList(), -1, 1, true))
    }

    @Test fun laFiestaEsCadaDiezMonedas() {
        assertEquals(0, monedasPorCelebrar(8, 9)); assertEquals(10, monedasPorCelebrar(9, 10)); assertEquals(0, monedasPorCelebrar(10, 11))
        assertEquals("una copia restaurada no se celebra", 0, monedasPorCelebrar(5, 500))
        assertEquals(0, monedasPorCelebrar(20, 10))
    }

    @Test fun laLineaSeLlenaHastaLaSiguienteYNoSeArrastraSiVieneUnSolo() {
        assertEquals(3_000, duraLaLinea("Huele a café la mañana y suena", 1_000, 4_000))
        assertTrue(duraLaLinea("Que llueva", 1_000, 60_000) in 1_200..2_000)
        assertTrue(duraLaLinea("La última", 1_000, null) >= 1_200)
    }

    @Test fun elResorteLlegaYSeQueda() {
        assertEquals(0f, resorte(0f), 0f); assertEquals(1f, resorte(3f), .01f)
        assertTrue("se pasa un poco", (1..60).maxOf { resorte(it / 60f) } > 1.05f)
    }
}
