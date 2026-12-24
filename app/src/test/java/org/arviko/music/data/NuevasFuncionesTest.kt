package org.arviko.music.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class NuevasFuncionesTest {
    private val zona = ZoneId.of("UTC")
    private fun ms(d: LocalDate, hora: Int = 12) = d.atTime(hora, 0).atZone(zona).toInstant().toEpochMilli()
    private fun song(id: Long, titulo: String, dur: Long = 180_000) = Song(id, titulo, "Artista", "Album", 1, dur)

    @Test fun elAlbumVaEnElOrdenDelDisco() {
        val a = song(1, "Zeta").copy(pista = 1); val b = song(2, "Alfa").copy(pista = 2); val c = song(3, "Beta").copy(pista = 2001); val d = song(4, "Aaa")
        org.junit.Assert.assertEquals(listOf(1L, 2L, 3L, 4L), listOf(d, b, c, a).enOrdenDeDisco().map { it.id })
        val editada = Library.conCambios(listOf(c), listOf(SongEdit(3, "", "", "", "", "", "7", "", "", null)))
        org.junit.Assert.assertEquals("al editar el número se conserva el disco", 2007, editada[0].pista)
    }

    @Test fun rachaCuentaDiasSeguidosYAguantaHoySinMusica() {
        val hoy = LocalDate.of(2026, 12, 21)
        val plays = listOf(1, 2, 3).map { Play(songId = 1, playedAt = ms(hoy.minusDays(it.toLong()))) }
        assertEquals(3, racha(plays, ms(hoy), zona))
    }

    @Test fun resumenOrdenaPorMasPuestasYSumaMinutos() {
        val hoy = LocalDate.of(2026, 12, 21)
        val songs = mapOf(1L to song(1, "A"), 2L to song(2, "B"))
        val plays = listOf(1L, 1L, 2L).map { Play(songId = it, playedAt = ms(hoy, 21)) }
        val r = calcularResumen(plays, songs, Periodo.Semana, ms(hoy), zona)
        assertEquals("A", r.canciones.first().first.title)
        assertEquals(9L, r.minutos)
        assertEquals(21, r.horaFavorita)
    }

    @Test fun letraSincronizadaSeLeeYSeUbica() {
        val l = Letras.parsear("[00:01.50]Hola\n[00:05.00]Mundo")
        assertEquals(1500L, l[0].ms)
        assertEquals(1, Letras.indiceActual(l, 6000))
    }

    @Test fun repetidasAgrupaMismaCancionConDuracionParecida() {
        val grupos = buscarRepetidas(listOf(song(1, "Hola!"), song(2, "hola", 181_000), song(3, "Otra")))
        assertEquals(1, grupos.size)
        assertEquals(2, grupos[0].size)
    }
}

class ActualizacionTest {
    @Test fun enlaceAjenoSeRechaza() = assertEquals(false, org.arviko.music.acerca.Actualizacion.enlaceSeguro("https://malo.com/a.apk"))
    @Test fun sinPublicarEs404() = assertEquals(org.arviko.music.acerca.EstadoActualizacion.SinPublicar, org.arviko.music.acerca.Actualizacion.interpretar(404, null, 1))
}
