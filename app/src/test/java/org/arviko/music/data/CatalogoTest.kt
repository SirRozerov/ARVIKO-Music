package org.arviko.music.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogoTest {
    private var n = 0L
    private fun c(titulo: String, artista: String = "", album: String = "", ruta: String = "Music/a.mp3") = Song(++n, titulo, artista, album, 1, 1, path = ruta)
    private fun titulos(l: List<Song>, q: String) = Catalogo.de(l).pistas(q).map { it.title }

    @Test fun primeroLasQueEmpiezanAsi() {
        val l = listOf(c("Desamor"), c("Un amor"), c("Otra", "Amorosa"), c("Amor eterno"))
        assertEquals(listOf("Amor eterno", "Un amor", "Otra", "Desamor"), titulos(l, "amor"))
    }

    @Test fun losArtistasTambienSalenPorCercania() {
        val l = listOf(c("x", "Dúo Palmares"), c("x", "Luz Marina"), c("x", "Marea Alta"))
        assertEquals(listOf("Marea Alta", "Luz Marina", "Dúo Palmares"), Catalogo.de(l).buscar("mar").artistas.map { it.nombre })
    }

    @Test fun losNombresConTildeNoSeVanAlFinal() {
        val l = listOf(c("x", "Zoé"), c("x", "Ángela"), c("x", "Ñico"), c("x", "Beto"), c("x", "Omar"), c("x", "Nora"))
        assertEquals(listOf("Ángela", "Beto", "Nora", "Ñico", "Omar", "Zoé"), Catalogo.de(l).artistas.map { it.nombre })
    }

    @Test fun lasTildesYLasMayusculasDanIgual() {
        val l = listOf(c("Ojalá"), c("CORAZÓN ñandú"))
        assertEquals(listOf("Ojalá"), titulos(l, "OJALA "))
        assertEquals(listOf("CORAZÓN ñandú"), titulos(l, "corazón Ñ"))
    }

    @Test fun variasPalabrasPuedenEstarEnCamposDistintos() {
        val l = listOf(c("Ojalá", "Silvio Rodríguez"), c("Ojalá", "Otro"))
        assertEquals(listOf(l[0]), Catalogo.de(l).pistas("silvio ojala"))
        assertTrue(Catalogo.de(l).pistas("ojala\nsilvio x").isEmpty())
    }

    @Test fun vaciaNoEncuentraNada() {
        val l = listOf(c("Uno"))
        assertTrue(Catalogo.de(l).pistas("  ").isEmpty())
        assertTrue(Catalogo.de(l).buscar("").run { pistas.isEmpty() && artistas.isEmpty() && albumes.isEmpty() })
    }

    @Test fun seHaceUnaVezPorListaYSeRenuevaConOtra() {
        val l = listOf(c("Uno", "A", "X"))
        val k = Catalogo.de(l)
        assertSame(k, Catalogo.de(l)); assertSame(k.artistas, Catalogo.de(l).artistas)
        assertNotSame(k, Catalogo.de(l + c("Dos")))
    }

    // Lo que daba la app hasta la 0.13.1: no se puede perder ninguna canción, artista ni álbum.
    @Test fun encuentraTodoLoQueEncontrabaAntesYMasDeprisa() {
        val az = java.util.Random(7)
        val palabras = listOf("Amor", "Corazón", "Ñico", "Habana", "Son", "Volver", "Río", "Última", "Noche", "Mar")
        fun frase(k: Int) = List(k) { palabras[az.nextInt(palabras.size)] }.joinToString(" ")
        val l = List(3000) { c(frase(3), frase(2), frase(2)) }
        fun fold(t: String) = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
        val k = Catalogo.de(l).also { it.preparar(OrdenPistas.Titulo) }
        var antes = 0L; var ahora = 0L
        for (q in listOf("a", "co", "nico", "son r", "ultima noche", "mar", "zzz", "h")) {
            var t = System.nanoTime()
            val viejas = l.filter { fold(it.title).contains(q) || fold(it.artist).contains(q) || fold(it.album).contains(q) }
            val artistas = artistasDe(l).filter { fold(it.nombre).contains(q) }.map { it.nombre }
            val albumes = albumesDe(l).filter { fold(it.nombre).contains(q) }.map { it.clave }
            antes += System.nanoTime() - t; t = System.nanoTime()
            val h = k.buscar(q)
            ahora += System.nanoTime() - t
            assertTrue(q, h.pistas.containsAll(viejas)); assertEquals(h.pistas.size, h.pistas.distinct().size)
            assertEquals(artistas.toSet(), h.artistas.map { it.nombre }.toSet()); assertEquals(artistas.size, h.artistas.size)
            assertEquals(albumes.toSet(), h.albumes.map { it.clave }.toSet()); assertEquals(albumes.size, h.albumes.size)
        }
        println("BUSCAR 3000 canciones, por letra: antes ${antes / 8_000} us, ahora ${ahora / 8_000} us")
        assertTrue(ahora < antes)
    }

    @Test fun buscarAlAnadirRespetaElOrdenElegido() {
        val l = listOf(c("Zumba amor"), c("Amor"), c("Nada"))
        assertEquals(listOf("Amor", "Zumba amor"), Catalogo.de(l).enOrden(OrdenPistas.Titulo, "amor").map { it.title })
    }
}
