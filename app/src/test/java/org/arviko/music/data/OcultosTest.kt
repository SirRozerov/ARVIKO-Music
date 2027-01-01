package org.arviko.music.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OcultosTest {
    private fun song(id: Long, ruta: String, titulo: String = ruta.substringAfterLast('/'), ms: Long = 90_000, album: String = "", artista: String = "") = Song(id, titulo, artista, album, 1, ms, path = ruta)
    private fun halladas(ocultas: List<Song>, ahora: List<Song>) = encontrarOcultas(ocultas.map(::CancionOculta), ahora).values.map { it.id }

    @Test fun unaCarpetaOcultaTapaSusSubcarpetasYNoLasParecidas() {
        val o = CarpetasOcultas(setOf("Musica/"))
        for (r in listOf("Musica/a.mp3", "Musica/FNF/a.mp3", "Musica/FNF/songs/b/a.mp3")) assertTrue(r, o.tapa(song(1, r)))
        for (r in listOf("Musica2/a.mp3", "Musica 2/FNF/a.mp3", "Otra/Musica/a.mp3", "/a.mp3", "a.mp3")) assertFalse(r, o.tapa(song(1, r)))
        assertEquals("Musica/", o.madreDe("Musica/FNF/songs/"))
        assertNull(o.madreDe("Musica/"))
        assertNull(o.madreDe("Musica2/"))
    }

    @Test fun lasOcultasDeAntesSiguenSinSubcarpetas() {
        val o = CarpetasOcultas(sueltas = setOf("Music/"))
        assertTrue(o.tapa(song(1, "Music/a.mp3")))
        assertFalse(o.tapa(song(1, "Music/Buena/a.mp3")))
    }

    @Test fun ocultarLaRaizNoEscondeElTelefonoEntero() {
        val o = CarpetasOcultas(setOf("/"))
        assertTrue(o.tapa(song(1, "/a.mp3")))
        assertFalse(o.tapa(song(1, "Music/a.mp3")))
    }

    @Test fun seReconoceAunqueCambieElNumero() {
        val vieja = song(1, "Music/FNF/Inst.ogg")
        assertEquals(listOf(50L), halladas(listOf(vieja), listOf(song(50, "Music/FNF/Inst.ogg"), song(51, "Music/Otra/Inst.ogg"))))
    }

    @Test fun elMismoNumeroEnOtraCancionNoLaEsconde() {
        assertEquals(emptyList<Long>(), halladas(listOf(song(1, "Music/FNF/Inst.ogg")), listOf(song(1, "Music/Salsa.mp3", ms = 240_000))))
        assertEquals("la que la tenía sigue oculta", listOf(9L), halladas(listOf(song(1, "Music/FNF/Inst.ogg")), listOf(song(1, "Music/Salsa.mp3", ms = 240_000), song(9, "Music/FNF/Inst.ogg"))))
    }

    @Test fun movidaORenombradaConSuNumeroSigueOculta() {
        assertEquals(listOf(1L), halladas(listOf(song(1, "Music/a.mp3")), listOf(song(1, "Otra/b.mp3", titulo = "a.mp3"))))
    }

    @Test fun enAndroid8ElNombreRepetidoNoEscondeOtra() {
        val a = song(1, "Inst.ogg", "Inst", 90_000); val b = song(2, "Inst.ogg", "Inst", 90_000)
        assertEquals("con su número, solo ella", listOf(1L), halladas(listOf(a), listOf(a, b)))
        assertEquals("con números nuevos y dos iguales, ninguna", emptyList<Long>(), halladas(listOf(a), listOf(a.copy(id = 11), b.copy(id = 12))))
        assertEquals("si se ocultaron las dos, las dos", setOf(11L, 12L), halladas(listOf(a, b), listOf(a.copy(id = 11), b.copy(id = 12))).toSet())
        assertEquals("la otra dura distinto", listOf(11L), halladas(listOf(a), listOf(a.copy(id = 11), b.copy(id = 12, durationMs = 120_000))))
        assertEquals("o es de otro álbum", listOf(11L), halladas(listOf(a), listOf(a.copy(id = 11), b.copy(id = 12, album = "FNF"))))
        assertEquals("si solo queda la otra, no se esconde", listOf(2L), halladas(listOf(b), listOf(a, b)))
    }

    @Test fun alOcultarSeOfrecenLasDeArribaQueEscondenMas() {
        val songs = listOf(song(1, "Download/FNF/a/Inst.ogg"), song(2, "Download/FNF/a/Voices.ogg"), song(3, "Download/FNF/b/Inst.ogg"), song(4, "Music/x.mp3"))
        assertEquals(listOf(OpcionDeCarpeta("Download/FNF/a/", 2, 1), OpcionDeCarpeta("Download/FNF/", 3, 2)), opcionesDeOcultar("Download/FNF/a/", songs))
        assertEquals(listOf(OpcionDeCarpeta("Music/", 1, 1)), opcionesDeOcultar("Music/", songs))
        assertEquals(listOf(OpcionDeCarpeta("/", 1, 1)), opcionesDeOcultar("/", listOf(song(1, "/a.mp3"))))
    }

    @Test fun losAjustesDicenQueMadreLaOculta() {
        val filas = carpetasParaElegir(listOf("FNF/a/" to 2, "FNF/b/" to 3, "Music/" to 4, "Musica2/" to 1), CarpetasOcultas(setOf("FNF/"), setOf("Music/")))
        assertEquals(
            listOf(CarpetaDelTelefono("FNF/", 5, true, null), CarpetaDelTelefono("FNF/a/", 2, true, "FNF/"), CarpetaDelTelefono("FNF/b/", 3, true, "FNF/"), CarpetaDelTelefono("Music/", 4, true, null), CarpetaDelTelefono("Musica2/", 1, false, null)),
            filas.sortedBy { it.ruta },
        )
    }
}
