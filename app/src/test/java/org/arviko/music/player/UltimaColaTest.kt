package org.arviko.music.player

import org.robolectric.RuntimeEnvironment
import org.arviko.music.data.Song
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UltimaColaTest {
    private val cola = UltimaCola(RuntimeEnvironment.getApplication())

    @Test fun colaCortaSeGuardaEntera() {
        cola.guardar(listOf(1L, 2L, 3L), 2, 1234)
        assertEquals(listOf(1L, 2L, 3L), cola.ids)
        assertEquals(2, cola.indice)
        assertEquals(1234L, cola.posicionMs)
    }

    @Test fun colaEnormeGuardaElTramoDeLaQueSuena() {
        val ids = (0L until 2000L).toList()
        cola.guardar(ids, 1500, 0)
        assertEquals(500, cola.ids.size)
        assertEquals(1500L, cola.ids[cola.indice])
    }

    @Test fun conMezclaElTramoSigueElOrdenEnQueSuenan() {
        val ids = (0L until 2000L).toList()
        val orden = (0 until 2000).shuffled(java.util.Random(7))
        cola.guardar(ids, orden[1200], 0, orden)
        assertEquals(500, cola.ids.size)
        assertEquals(orden[1200].toLong(), cola.ids[cola.indice])
        assertEquals("suenan las mismas y en el mismo orden", orden.subList(950, 1450).map { it.toLong() }, cola.orden.map { cola.ids[it] })
    }

    private fun canciones(vararg ids: Long) = ids.associateWith { Song(it, "$it", "a", "b", 1, 60_000) }

    @Test fun siFaltaLaQueSonabaSigueLaProximaDeLaMezcla() {
        cola.guardar(listOf(1, 2, 3, 4), 2, 30_000, listOf(3, 2, 0, 1))
        val r = cola.recuperar(canciones(1, 2, 4))!!
        assertEquals(listOf(1L, 2L, 4L), r.canciones.map { it.id })
        assertEquals(1L, r.canciones[r.indice].id); assertEquals(0L, r.posicionMs)
        assertEquals(listOf(2, 0, 1), r.orden)
    }

    @Test fun conservaCancionYPosicionConRepetidasYSinMezcla() {
        cola.guardar(listOf(5, 6, 5), 2, 30_000)
        val r = cola.recuperar(canciones(5, 6))!!
        assertEquals(2, r.indice); assertEquals(30_000L, r.posicionMs); assertEquals(null, r.orden)
        cola.guardar(listOf(5, 6), 1, 59_500)
        assertEquals("ya había terminado", 0L, cola.recuperar(canciones(5, 6))!!.posicionMs)
        assertEquals(null, cola.recuperar(canciones(9)))
        cola.guardar(listOf(5, 6), 1, 10_000)
        assertEquals(5L, cola.recuperar(canciones(5))!!.let { it.canciones[it.indice].id })
    }

    @Test fun leeLaColaGuardadaPorLaVersionAnterior() {
        RuntimeEnvironment.getApplication().getSharedPreferences("ultima_cola", 0).edit().clear().putString("ids", "1,2,3").putInt("indice", 1).putLong("pos", 7000).commit()
        val r = cola.recuperar(canciones(1, 2, 3))!!
        assertEquals(2L, r.canciones[r.indice].id); assertEquals(7000L, r.posicionMs); assertEquals(null, r.orden)
    }

    @Test fun alFinalDeUnaColaEnormeTambienCuadra() {
        val ids = (0L until 2000L).toList()
        cola.guardar(ids, 1999, 0)
        assertEquals(1999L, cola.ids[cola.indice])
    }
}
