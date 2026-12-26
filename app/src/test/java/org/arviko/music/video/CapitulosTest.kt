package org.arviko.music.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapitulosTest {
    private fun videos(vararg nombres: String) = nombres.mapIndexed { i, n -> Video(i + 1L, "$n.mkv", 2_400_000, i.toLong(), 100L + i, 1920, 1080, "Series") }
    private fun orden(abierto: String, vararg nombres: String): Pair<List<String>, List<String>> {
        val todos = videos(*nombres)
        val o = Capitulos().ordenar(todos, todos.first { it.titulo == abierto })
        assertEquals("no se pierde ninguno", todos.toSet(), o.lista.toSet())
        assertEquals(todos.size, o.lista.size)
        return o.lista.filter { it.id in o.serie }.map { it.titulo } to o.lista.filterNot { it.id in o.serie }.map { it.titulo }
    }

    private fun serie(vararg enOrden: String) {
        for (abierto in enOrden) assertEquals("abriendo $abierto", enOrden.toList(), orden(abierto, *(enOrden.reversed() + listOf("Otra cosa", "Fiesta en casa")).toTypedArray()).first)
    }

    @Test fun entiendeLasFormasDeEscribirUnCapitulo() {
        serie("Suits S01E01", "Suits S01E02", "Suits S01E10", "Suits S02E01")
        serie("Suits 1x01", "Suits 1x02", "Suits 1x10", "Suits 2x01")
        serie("suits.s01e01.720p.x264", "Suits S01E02 [1080p]", "SUITS - s1 e3 - La boda")
        serie("La casa Capítulo 1", "La casa capitulo 2", "La casa Capítulo 11")
        serie("Dark Ep 1", "Dark Ep. 2", "Dark ep10")
        serie("Dark Temporada 1 Capítulo 2", "Dark Temporada 2 Capítulo 1", "Dark T2 E5")
        serie("Dark 1ª temporada cap 1", "Dark 1ª temporada cap 2")
        serie("[Fansub] Naruto - 009 [1080p]", "[Fansub] Naruto - 010 [1080p]", "[Fansub] Naruto - 100 [720p]")
        serie("One Piece 999", "One Piece 1000", "One Piece 1001")
        serie("Los 100 02", "Los 100 03", "Los 100 10")
        serie("Capítulo 1 - El comienzo", "Capítulo 2", "Capítulo 3 - Fin")
        serie("01 - Piloto", "02 - La boda", "03 - El viaje")
        serie("01 Suits", "02 Suits", "10 Suits")
        serie("1923 S01E01", "1923 S01E02")
    }

    @Test fun unaTemporadaEnteraNoSeSaltaNinguno() {
        serie(*(1..12).map { "Suits S01E%02d".format(it) }.toTypedArray(), "Suits S02E01")
        serie(*(1..12).map { "Suits 1x$it" }.toTypedArray())
        serie(*(1..12).map { "Suits Capítulo $it" }.toTypedArray())
        serie(*(1..12).map { "Suits $it" }.toTypedArray())
    }

    @Test fun noMezclaSeries() {
        val nombres = arrayOf("The Blacklist S06E22", "The Blacklist S06E21", "Suits S01E03", "Suits S01E01", "Suits S01E02", "Boda")
        assertEquals(listOf("Suits S01E01", "Suits S01E02", "Suits S01E03") to listOf("The Blacklist S06E21", "The Blacklist S06E22", "Boda"), orden("Suits S01E02", *nombres))
        assertEquals(listOf("The Blacklist S06E21", "The Blacklist S06E22"), orden("The Blacklist S06E22", *nombres).first)
        assertEquals(listOf("Capítulo 1 - Dark", "Capítulo 2 - Dark"), orden("Capítulo 1 - Dark", "Capítulo 1 - Suits", "Capítulo 2 - Suits", "Capítulo 2 - Dark", "Capítulo 1 - Dark").first)
    }

    @Test fun noInventaSeries() {
        for (nombres in listOf(
            listOf("7 almas", "12 monos"),
            listOf("Blade Runner 2049", "Blade Runner 1982"),
            listOf("Suits S01E01", "Dark S01E01"),
            listOf("VID_20251224_183000", "VID_20251225_090000"),
            listOf("WhatsApp Video 2025-12-24 at 10.30.22", "WhatsApp Video 2025-12-25 at 11.31.23"),
            listOf("Fiesta 720p", "Fiesta 1080p"),
            listOf("Boda", "Playa"),
        )) assertTrue("$nombres", orden(nombres[0], *nombres.toTypedArray()).first.isEmpty())
    }

    @Test fun sinSerieVaPorNombreConLosNumerosComoNumeros() {
        assertEquals(listOf("Árbol", "Boda", "clip9a", "clip10a", "Zeta"), orden("Boda", "Zeta", "clip10a", "Boda", "clip9a", "Árbol").second)
    }

    @Test fun debajoSalePrimeroLoQueSigue() {
        val todos = videos("Suits S01E04", "Suits S01E01", "Aro", "Suits S01E03", "Suits S01E02", "Zeta")
        val abierto = todos.first { it.titulo == "Suits S01E02" }
        val o = Capitulos().ordenar(todos, abierto)
        val d = debajoDelVideo(o.lista, abierto, o.serie, true)
        assertEquals(listOf("Suits S01E03", "Suits S01E04"), d.siguientes.map { it.titulo })
        assertEquals(listOf("Suits S01E01"), d.anteriores.map { it.titulo })
        assertEquals(listOf("Zeta", "Aro"), d.demas.map { it.titulo })
        val suelto = debajoDelVideo(todos, abierto, emptySet(), false)
        assertEquals("los reels conservan el orden de la lista", todos.filterNot { it == abierto }, suelto.demas)
    }

    @Test fun alBuscarUnNumeroSalePrimeroElExacto() {
        val v = videos("Clases_140", "Clases_141", "Clases_14", "Suits S01E12", "Suits S01E02", "Suits S01E20")
        fun busca(t: String) = primeroElNumeroExacto(filtrar(v, t), t).map { it.titulo }
        assertEquals(listOf("Clases_14", "Clases_140", "Clases_141"), busca("Clases_14"))
        assertEquals("Suits S01E02", busca("suits 2").first())
        assertEquals(v.map { it.titulo }, busca(""))
    }

    @Test fun losReelsNoVanPorCapitulosAunqueSeLlamenAsi() {
        val reels = (1..3L).map { Video(it, "Suits S01E0$it.mp4", 60_000, it, 100 + it, 1080, 1920, "Series") }
        assertEquals(false, vaPorCapitulos(reels, reels[0]))
        assertEquals("del más nuevo al más viejo", listOf(3L, 2L, 1L), reelsDe(reels).map { it.id })
        val acostados = videos("Suits S01E01", "Suits S01E02")
        assertTrue(vaPorCapitulos(acostados, acostados[0]))
        assertTrue(reelsDe(acostados).isEmpty())
    }

    @Test fun elSubtituloSaleSoloPorElNombre() {
        assertEquals("Suits S01E01.srt", elegirSubtitulo("Suits S01E01", listOf("Suits S01E01.en.srt", "Suits S01E01.srt", "Suits S01E01.jpg", "Suits S01E010.srt")))
        assertEquals("Suits S01E01.es.srt", elegirSubtitulo("Suits S01E01", listOf("Suits S01E01.en.srt", "Suits S01E01.es.srt")))
        assertEquals("suits.1x01.Spanish.srt", elegirSubtitulo("Suits S01E01 720p", listOf("suits.1x01.English.srt", "suits.1x01.Spanish.srt", "suits.1x02.Spanish.srt")))
        assertEquals("Película.ass", elegirSubtitulo("pelicula", listOf("Película.ass", "Película 2.srt")))
        for (ajeno in listOf("Suits S01E02.srt", "Suits S01E011.srt", "Dark S01E01.srt", "Suits S01E01.txt")) assertEquals(ajeno, null, elegirSubtitulo("Suits S01E01", listOf(ajeno)))
        assertEquals("un número suelto no basta", null, elegirSubtitulo("Rocky 2", listOf("Rocky 2 1979.txt", "Rocky 3.srt")))
    }

    @Test fun milesDeVideosSeOrdenanRapido() {
        val muchos = videos(*Array(3_000) { "Serie ${it % 40} S0${it % 7}E${it % 50} parte $it" })
        val t = System.nanoTime()
        Capitulos().ordenar(muchos, muchos[0])
        assertTrue("${(System.nanoTime() - t) / 1_000_000} ms", System.nanoTime() - t < 3_000_000_000)
    }
}
