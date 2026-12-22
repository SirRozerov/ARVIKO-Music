package org.arviko.music.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class LanzamientoTest {
    private val zona = ZoneId.of("America/Havana")
    private val ahora = en(2026, 12, 21, 12)
    private fun en(a: Int, m: Int, d: Int, h: Int) = LocalDateTime.of(a, m, d, h, 0).atZone(zona).toInstant().toEpochMilli()
    private fun song(id: Long, agregada: Long = 0, ms: Long = 200_000, artista: String = "Artista $id") = Song(id, "Canción $id", artista, "", 1, ms, addedAt = agregada / 1000)

    @Test fun cadaListaAutomaticaLlevaLoSuyo() {
        val songs = listOf(song(1, en(2026, 12, 10, 9)), song(2), song(3), song(4), song(5, ms = 25 * 60_000L))
        val plays = List(3) { Play(songId = 2, playedAt = en(2026, 12, 15 + it, 23)) } +
            List(4) { Play(songId = 3, playedAt = en(2026, 8, 1 + it, 12)) } + Play(songId = 1, playedAt = en(2026, 12, 11, 12))
        val l = listasAutomaticas(songs, plays, ahora, zona).mapValues { e -> e.value.map { it.id } }
        assertEquals(listOf(1L), l[ListaAuto.Recientes])
        assertEquals("con una sola vez no es lo mejor del mes", listOf(2L), l[ListaAuto.DelMes])
        assertEquals(listOf(3L), l[ListaAuto.Olvidadas])
        assertEquals(setOf(4L, 5L), l[ListaAuto.SinEstrenar]!!.toSet())
        assertEquals(listOf(2L), l[ListaAuto.Noche])
        assertEquals(listOf(5L), l[ListaAuto.Largas])
        assertTrue(listasAutomaticas(emptyList(), emptyList(), ahora, zona).isEmpty())
    }

    @Test fun losLogrosCuentanBienYNoSePierdenAlBorrarElHistorial() {
        val plays = List(7) { Play(songId = 1, playedAt = en(2026, 11, 28 + it.coerceAtMost(2), 6) + it.coerceAtLeast(2).minus(2) * 86_400_000L, listenedMs = 200_000) }
        val l = calcularLogros(plays, mapOf(1L to song(1)), 0, 0, zona).associateBy { it.id }
        assertTrue(l.getValue("puestas-1").hecho)
        assertEquals(7L, l.getValue("puestas-100").lleva); assertEquals(7L, l.getValue("racha-7").lleva)
        assertEquals(7L, l.getValue("temprano-50").lleva); assertEquals(0L, l.getValue("noche-50").lleva)
        assertEquals("los nombres no se repiten", l.size, l.values.map { it.titulo }.toSet().size)

        val memoria = MemoriaLogros(RuntimeEnvironment.getApplication())
        val hechos = memoria.conservar(l.values.toList())
        assertEquals(setOf("puestas-1", "racha-7"), memoria.nuevos(hechos).map { it.id }.toSet())
        memoria.marcarVistos(hechos)
        val sinHistorial = memoria.conservar(calcularLogros(emptyList(), emptyMap(), 0, 0, zona))
        assertTrue(sinHistorial.first { it.id == "racha-7" }.hecho)
        assertTrue(memoria.nuevos(sinHistorial).isEmpty())
    }

    @Test fun laRachaCruzaMesesYSeCortaSiFaltaUnDia() {
        val d = LocalDate.of(2026, 2, 27)
        assertEquals(4L, mejorRacha(setOf(d, d.plusDays(1), d.plusDays(2), d.plusDays(3), d.plusDays(5))))
        assertEquals(0L, mejorRacha(emptySet()))
    }

    private val base = "https://arviko-app.github.io/music/lista/"

    @Test fun elEnlaceDeUnaListaVaYVuelve() {
        val lista = ListaCompartida("Pa' la guagua 🚌", listOf(CancionDeLista("Ojalá\t(en vivo)", "Silvio\nRodríguez"), CancionDeLista("1000-7", "")))
        val (enlace, van) = EnlaceLista.escribir(base, lista, 3500)
        assertEquals(2, van)
        assertTrue(enlace, Regex("""https://[\w./-]+#1[\w-]+""").matches(enlace))
        val vuelta = EnlaceLista.leer(enlace)!!
        assertEquals("Pa' la guagua 🚌", vuelta.nombre)
        assertEquals(listOf(CancionDeLista("Ojalá (en vivo)", "Silvio Rodríguez"), CancionDeLista("1000-7", "")), vuelta.canciones)
        assertEquals(vuelta, EnlaceLista.buscar("Mi lista en ARVIKO Music:\n$enlace\n¡Escúchala!"))
        assertEquals(vuelta, EnlaceLista.leer(enlace.replace(base, "arviko-music://lista")))
    }

    @Test fun enUnQrVanLasQueCabenYNuncaSePasa() {
        val lista = ListaCompartida("Larga", (1..300).map { CancionDeLista("Título número $it de la lista ${it * 7919 % 1000}", "Artista ${it % 40}") })
        val (enlace, van) = EnlaceLista.escribir(base, lista, 458)
        assertTrue(enlace.length <= 458); assertTrue("van $van", van in 8..299)
        assertEquals(lista.canciones.take(van), EnlaceLista.leer(enlace)!!.canciones)
        assertNotNull(org.arviko.music.telegram.Qr.codificar(enlace, denso = true))
    }

    @Test fun losEnlacesRarosNoRompenNada() {
        val bomba = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
            java.io.ByteArrayOutputStream().also { s -> java.util.zip.DeflaterOutputStream(s, java.util.zip.Deflater(9, true)).use { d -> repeat(200) { d.write(ByteArray(100_000)) } } }.toByteArray())
        for (e in listOf("", "hola", base, "$base#", "$base#1", "$base#2abc", "$base#1%%%", "$base#1AAAA", "$base#1$bomba")) { assertNull(e.take(60), EnlaceLista.leer(e)); assertNull(EnlaceLista.buscar(e)) }
    }

    @Test fun lasCancionesDeLaListaSeEncuentranAunqueCambienTildesYSignos() {
        val mias = listOf(Song(1, "OJALA", "Silvio Rodriguez", "", 1, 1), Song(2, "Yolanda", "Otro", "", 1, 1))
        val r = buscarEnBiblioteca(ListaCompartida("x", listOf(CancionDeLista("Ojalá", "Silvio Rodríguez"), CancionDeLista("No está", "Nadie"))), mias)
        assertEquals(listOf(1L, null), r.map { it?.id })
    }

    @Test fun lasPosicionesSoloValenEnAudiosLargos() {
        val largo = 60 * 60_000L
        fun vale(p: Long, d: Long) = org.arviko.music.player.Posiciones.queVale(p, d)
        assertTrue(vale(10 * 60_000L, largo)); assertFalse(vale(5_000, largo)); assertFalse(vale(largo - 1_000, largo)); assertFalse(vale(60_000, 200_000))
    }

    @Test fun losTextosLegalesSonLosMismosDentroYFueraDeLaApp() {
        fun fuera(archivo: String) = Regex("## (.+)\n\n(.+)\n").findAll(File("../docs/$archivo").readText()).map { it.groupValues[1] to it.groupValues[2] }.toList()
        assertEquals(org.arviko.music.ui.AVISO_PRIVACIDAD, fuera("PRIVACIDAD.md"))
        assertEquals(org.arviko.music.ui.TERMINOS_USO, fuera("TERMINOS.md"))
    }

    @Test fun lasTildesRotasSeArreglanYLoDemasNoSeToca() {
        fun rota(t: String) = String(t.toByteArray(), java.nio.charset.Charset.forName("windows-1252"))
        for (t in listOf("Café de las seis", "Ñico Saquito", "¿Quién será?", "Corazón — vivo", "Pa’ la guagua")) assertEquals(t, conTildes(rota(t)))
        assertEquals("Álbum", conTildes("Ã\u0081lbum"))
        for (t in listOf("Café", "MÃE", "São João", "日本語", "Ojalá", "Don’t", "Â", "Ã© 日")) assertEquals(t, conTildes(t))
    }

    @Test fun cadaCreditoTraeSuLicencia() {
        for (c in org.arviko.music.acerca.CREDITOS) assertTrue(c.nombre, File("src/main/assets/licencias/${c.archivo}").length() > 1000)
    }
}
