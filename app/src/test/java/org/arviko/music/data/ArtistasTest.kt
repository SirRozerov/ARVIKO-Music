package org.arviko.music.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ArtistasTest {
    private var n = 0L
    private fun c(artista: String, titulo: String = "t", fecha: Long = 0, dura: Long = 1) = Song(++n, titulo, artista, "", 1, dura, fecha)

    @Test fun elMismoArtistaConOtrasMayusculasSaleUnaSolaVez() {
        val a = artistasDe(listOf(c("MAXXO"), c("Maxxo"), c("maxxo "), c("Maxxo"), c("Silvio")))
        assertEquals(listOf("Maxxo" to 4, "Silvio" to 1), a.map { it.nombre to it.canciones.size })
    }

    @Test fun enEmpateGanaElQueNoVaTodoEnMayusculas() = assertEquals("Al2 El Aldeano", artistasDe(listOf(c("AL2 EL ALDEANO"), c("Al2 El Aldeano"))).single().nombre)

    @Test fun elOrdenDeLasPistas() {
        val l = listOf(c("B", "Ñandú", 3, 30), c("a", "Zumba", 1, 10), c("C", "ánimo", 2, 20))
        assertEquals(listOf("ánimo", "Ñandú", "Zumba"), l.enOrden(OrdenPistas.Titulo).map { it.title })
        assertEquals(listOf("a", "B", "C"), l.enOrden(OrdenPistas.Artista).map { it.artist })
        assertEquals(listOf(3L, 2L, 1L), l.enOrden(OrdenPistas.Fecha).map { it.addedAt })
    }
}
