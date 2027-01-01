package org.arviko.music.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ResumenesTest {
    private val zona = ZoneId.of("America/Havana")
    private val hoy = LocalDate.of(2027, 1, 1)
    private val songs = listOf(Song(1, "Café con lluvia", "Trío Azotea", "", 1, 200_000), Song(2, "Malecón a las seis", "Marea Lenta", "", 1, 240_000), Song(3, "Luna", "TRÍO AZOTEA", "", 1, 180_000)).associateBy { it.id }

    private fun oida(id: Long, dia: LocalDate, hora: Int = 21, ms: Long = 60_000, titulo: String = "", artista: String = "") =
        Play(songId = id, playedAt = dia.atTime(hora, 0).atZone(zona).toInstant().toEpochMilli(), listenedMs = ms, titulo = titulo, artista = artista)

    private fun calcular(plays: List<Play>, dia: LocalDate = hoy, ocultas: List<Song> = emptyList(), enTelefono: Set<Long> = songs.keys) = calcularResumenes(plays, songs, ocultas, enTelefono, dia, zona)
    private fun dia(mes: Int, d: Int, anio: Int = 2026) = LocalDate.of(anio, mes, d)

    @Test fun laSemanaVaDeLunesADomingoYSaleElLunes() {
        val plays = listOf(oida(1, dia(12, 21), 0), oida(1, dia(12, 27), 23), oida(2, dia(12, 24)), oida(2, dia(12, 20)), oida(2, dia(12, 28)))
        assertTrue(calcular(plays, dia(12, 27)).recientes.none { it.lapso.periodo == Periodo.Semana })
        val semana = calcular(plays, dia(12, 28)).recientes.single { it.lapso.periodo == Periodo.Semana }
        assertEquals(3, semana.reproducciones)
        assertEquals(dia(12, 21), semana.lapso.inicio)
        assertEquals("Del 21 al 27 de diciembre", semana.lapso.enLista(dia(12, 28)))
        assertEquals(listOf(1L, 0, 0, 1, 0, 0, 1), semana.barras.map { it.ms / 60_000 })
    }

    @Test fun elMesSaleElDiaUnoYElAnioPideDosMeses() {
        val diciembre = (22..28).map { oida(1, dia(12, it)) }
        val r = calcular(diciembre)
        assertEquals(listOf("Tu semana", "Tu diciembre"), r.recientes.map { it.lapso.titulo })
        assertEquals(31, r.recientes[1].barras.size)
        assertEquals("Diciembre de 2026", r.recientes[1].lapso.enLista(hoy))
        assertEquals("Tu 2026", calcular(diciembre + oida(2, dia(11, 3))).recientes.last().lapso.titulo)
    }

    @Test fun unaSemanaEntreDosMesesDiceLosDos() {
        assertEquals("Del 29 de marzo al 4 de abril", Lapso.de(Periodo.Semana, dia(4, 1, 2027)).enLista(dia(5, 1, 2027)))
        assertEquals("Del 28 de diciembre al 3 de enero", Lapso.de(Periodo.Semana, hoy).enLista(dia(2, 1, 2027)))
        assertEquals("Sale completo el 1 de enero", Lapso.de(Periodo.Anio, hoy).cuandoSale())
    }

    @Test fun cuentaCancionesArtistasHoraYRacha() {
        val plays = listOf(oida(1, dia(12, 2), 8), oida(1, dia(12, 3)), oida(1, dia(12, 4)), oida(2, dia(12, 9)), oida(2, dia(12, 10), ms = -1), oida(3, dia(12, 20)))
        val r = calcular(plays).completos.single { it.lapso.periodo == Periodo.Mes }
        assertEquals(listOf(1L to 3, 2L to 2, 3L to 1), r.canciones.map { it.song.id to it.veces })
        assertEquals(listOf("trío azotea" to 4, "marea lenta" to 2), r.artistas.map { it.nombre.lowercase() to it.veces })
        assertEquals("Café con lluvia", r.artistas[0].masPuesta.title)
        assertEquals("sin tiempo guardado vale lo que dura la canción", 9L, r.minutos)
        assertEquals(21, r.horaFavorita)
        assertEquals(3, r.racha)
        assertEquals(6, r.diasConMusica)
        assertEquals("El día 10 fue el que más música pusiste", r.fraseDelMejor())
    }

    @Test fun laBorradaCuentaPorSuNombreYSiVuelveSeJunta() {
        val plays = listOf(oida(50, dia(12, 2), titulo = "Mango verde", artista = "Los del Balcón"), oida(51, dia(12, 3), titulo = "Mango Verde", artista = "Los del balcón"), oida(52, dia(12, 4), titulo = "malecon a las seis", artista = "Marea Lenta"), oida(2, dia(12, 5)), oida(53, dia(12, 6)))
        val r = calcular(plays).completos.single { it.lapso.periodo == Periodo.Mes }
        assertEquals(4, r.reproducciones)
        assertEquals(mapOf("Mango verde" to false, "Malecón a las seis" to true), r.canciones.associate { it.song.title to it.enTelefono })
        assertEquals(listOf(2, 2), r.canciones.map { it.veces })
    }

    @Test fun niLoOcultoNiLosSonidosDelTelefonoSalen() {
        val oculta = Song(9, "Secreta", "Nadie", "", 1, 200_000)
        val plays = List(4) { oida(9, dia(12, 2 + it), titulo = "Secreta", artista = "Nadie") } + List(4) { oida(70, dia(12, 2 + it), titulo = "secreta", artista = "nadie") } + List(4) { oida(8, dia(12, 2 + it), titulo = "Nota de voz", artista = "") } + List(3) { oida(1, dia(12, 2 + it)) }
        val r = calcular(plays, ocultas = listOf(oculta), enTelefono = setOf(1, 2, 3, 8, 9)).completos.single { it.lapso.periodo == Periodo.Mes }
        assertEquals(listOf("Café con lluvia"), r.canciones.map { it.song.title })
        assertEquals(3, r.reproducciones)
    }

    @Test fun conDosReproduccionesNoHayResumenPeroSeVeLoQueVa() {
        val r = calcular(listOf(oida(1, dia(12, 28)), oida(1, dia(12, 30), ms = 90_000), oida(1, LocalDate.ofEpochDay(20))))
        assertTrue(r.completos.isEmpty())
        assertEquals(listOf(true, false, true, false, false, false, false), r.semana.dias)
        assertEquals(2L, r.semana.minutos)
        assertEquals(listOf(Periodo.Mes), calcular(listOf(oida(1, dia(1, 1, 2027))), dia(1, 1, 2027)).enCurso.map { it.lapso.periodo }.take(1))
    }

    @Test fun losArtistasDesconocidosNoSonTuArtista() {
        val sin = mapOf(1L to Song(1, "audio", "Artista desconocido", "", 1, 200_000))
        val r = calcularResumenes(List(3) { oida(1, dia(12, 2)) }, sin, emptyList(), sin.keys, hoy, zona).completos.first()
        assertTrue(r.artistas.isEmpty()); assertEquals(1, r.canciones.size)
    }

    @Test fun elTiempoSeDiceComoHablaLaGente() {
        assertNull(tiempoDicho(59))
        assertEquals("Una hora con música", tiempoDicho(60))
        assertEquals("Casi 7 horas con música", tiempoDicho(412))
        assertEquals("Más de un día entero con música", tiempoDicho(1540))
        assertEquals("Casi 12 días enteros con música", tiempoDicho(16_840))
        assertEquals("365 días enteros con música", tiempoDicho(525_600))
    }
}
