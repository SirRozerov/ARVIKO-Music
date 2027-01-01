package org.arviko.music.clip

import org.arviko.music.data.Linea
import org.junit.Assert.*
import org.junit.Test

class LineasDelEditTest {
    private fun una(texto: String, sigue: Long?) = lineasCantadas(listOfNotNull(Linea(10_000, texto), sigue?.let { Linea(it, "otra") }))[0]

    @Test fun lasPalabrasSeRepartenPorSuLargoYNoPasanDeLaSiguienteLinea() {
        val l = una("Huele a café la mañana", 12_000)
        assertEquals(listOf("Huele", "a", "café", "la", "mañana"), l.palabras.map { it.texto })
        assertEquals(10_000L, l.palabras.first().desde); assertTrue(l.palabras.last().hasta <= 12_000)
        l.palabras.zipWithNext { a, b -> assertEquals(a.hasta, b.desde) }
        fun dura(i: Int) = l.palabras[i].run { hasta - desde }
        assertTrue(dura(4) > dura(2)); assertTrue(dura(2) > dura(1)); assertTrue(dura(1) > 0)
        assertEquals(12_000L, l.hasta)
    }

    @Test fun unSilencioLargoNoEstiraLasPalabrasNiDejaLaLineaPuesta() {
        val l = una("Huele a café", 60_000)
        assertTrue("${l.palabras.last().hasta}", l.palabras.last().hasta <= 12_000)
        assertTrue("${l.hasta}", l.hasta in 12_500L..14_000L)
        val ultima = una("Huele a café", null)
        assertEquals(l.hasta, ultima.hasta)
    }

    @Test fun lasLineasSinVozNoSalenPeroCortanLaAnterior() {
        val l = lineasCantadas(listOf(Linea(0, "♪"), Linea(1_000, "uno"), Linea(2_000, ""), Linea(5_000, "(Instrumental)"), Linea(9_000, "dos")))
        assertEquals(listOf("uno", "dos"), l.map { it.texto }); assertEquals(2_000L, l[0].hasta)
    }

    @Test fun dosLineasConElMismoTiempoSalenJuntas() {
        val l = lineasCantadas(listOf(Linea(1_000, "hello"), Linea(1_000, "hola"), Linea(4_000, "fin")))
        assertEquals(listOf("hello\nhola", "fin"), l.map { it.texto }); assertEquals(listOf("hello", "hola"), l[0].palabras.map { it.texto })
        assertTrue(l[0].palabras.all { it.hasta > it.desde })
    }

    @Test fun losGruposJuntanLasPalabrasCortasConLaSiguiente() {
        fun grupos(t: String, sigue: Long = 14_000) = enGrupos(una(t, sigue)).map { it.texto }
        assertEquals(listOf("Huele", "a café", "la mañana"), grupos("Huele a café la mañana"))
        assertEquals(listOf("dibujo", "un barco", "de sal"), grupos("dibujo un barco de sal"))
        assertEquals(listOf("dímelo tú"), grupos("dímelo tú"))
        assertEquals(listOf("sí"), grupos("sí"))
    }

    @Test fun enUnRapRapidoLosGruposNoParpadean() {
        val l = una("voy corriendo por la calle sin parar buscando un lugar para gritar", 10_900)
        val g = enGrupos(l)
        assertTrue(g.joinToString { "${it.hasta - it.desde}" }, g.all { it.hasta - it.desde >= 180 })
        assertEquals(l.texto, g.joinToString(" ") { it.texto })
        assertEquals(1, enGrupos(una("ay ay ay", 10_100)).size)
    }

    @Test fun laFotoSiempreLlenaLaForma() {
        for ((w, h) in listOf(3000 to 1000, 1000 to 3000, 500 to 500)) for (z in listOf(0.2f, 1f, 4f)) for (x in listOf(-9f, -1f, 0f, 1f, 9f)) for (alto in listOf(360f, 640f)) {
            val r = Encuadre(z, x, x).dentro().sitio(w, h, 360f, alto)
            assertTrue("$w $h $z $x $alto ${r.toList()}", r[0] <= 0.01f && r[1] <= 0.01f && r[2] >= 359.99f && r[3] >= alto - 0.01f)
            assertEquals(w.toFloat() / h, (r[2] - r[0]) / (r[3] - r[1]), 0.01f)
        }
    }

    @Test fun moverYAcercarSigueAlDedo() {
        val e = Encuadre().mover(36f, 0f, 1f, 1440, 640, 360f, 640f)
        val antes = Encuadre().sitio(1440, 640, 360f, 640f); val r = e.sitio(1440, 640, 360f, 640f)
        assertEquals(antes[0] + 36f, r[0], 0.1f)
        assertEquals(2f, Encuadre().mover(0f, 0f, 2f, 1440, 640, 360f, 640f).zoom, 0f)
        assertEquals(ZOOM_MAXIMO, Encuadre().mover(0f, 0f, 90f, 1440, 640, 360f, 640f).zoom, 0f)
        assertEquals(0f, Encuadre().mover(0f, 50f, 1f, 1440, 640, 360f, 640f).y, 0f)
    }

    @Test fun elMovimientoLentoNuncaDejaVerElBorde() {
        for (sale in SaleLetra.entries) for (dura in listOf(5_000L, 15_000L, 60_000L)) for (t in 0L..dura step 50) {
            val m = movimientoDeFoto(sale, t.toFloat(), dura, 0L)
            assertTrue("$sale $dura $t", m.zoom in 1f..1.22f); assertTrue("$sale $dura $t", kotlin.math.abs(m.sube) <= (m.zoom - 1f) / 2 + 1e-4f)
        }
        assertTrue(movimientoDeFoto(SaleLetra.Suave, 60_000f, 60_000, 0).zoom > movimientoDeFoto(SaleLetra.Suave, 0f, 60_000, 0).zoom + 0.08f)
    }
}
