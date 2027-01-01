package org.arviko.music.telegram

import kotlinx.coroutines.runBlocking
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiosTest {
    @Test fun leeLosDatosDelAudio() {
        val a = audioDe(mensajeAudio(9, 50, titulo = "Sol", artista = "Luna", seg = 123, portada = 7))!!
        assertEquals("Sol", a.titulo)
        assertEquals("Luna", a.artista)
        assertEquals(123, a.duracionSeg)
        assertEquals(5_000_000L, a.tamanoBytes)
        assertEquals(500, a.archivoId)
        assertEquals(7, a.portadaArchivoId)
        assertEquals("audio/mpeg", a.mime)
    }

    @Test fun sinTituloUsaElNombreDelArchivo() {
        val m = mensajeAudio(9, 50)
        (m.content as TdApi.MessageAudio).audio.apply { title = ""; performer = null; fileName = "Mi canción.mp3" }
        val a = audioDe(m)!!
        assertEquals("Mi canción", a.titulo)
        assertEquals("Artista desconocido", a.artista)
    }

    @Test fun ignoraNoAudiosYNoGuardables() {
        assertNull(audioDe(mensajeTexto(9, 1)))
        assertNull(audioDe(mensajeAudio(9, 2, guardable = false)))
    }

    @Test fun paginaYNoRepiteElMensajeDeCorte() = runBlocking {
        val todos = (1L..250L).map { if (it % 5 == 0L) mensajeAudio(9, it) else mensajeTexto(9, it) }
        val puerto = PuertoFalso { f ->
            when (f) {
                is TdApi.GetChat -> canal(9, "Radio")
                is TdApi.GetChatHistory -> historialFalso(todos, f)
                else -> error(400, "no")
            }
        }
        val repo = RepoAudios(puerto)
        val p1 = repo.pagina(9, minimo = 20, conPortadas = false)
        assertEquals(20, p1.audios.size)
        assertNotNull(p1.siguienteDesde)
        val p2 = repo.pagina(9, desde = p1.siguienteDesde!!, minimo = 100, conPortadas = false)
        val ids = (p1.audios + p2.audios).map { it.mensajeId }
        assertEquals(ids.distinct(), ids)
        assertEquals(50, ids.size)
        assertNull(p2.siguienteDesde)
    }

    @Test fun nuncaBajaElAudioSoloMiniaturas() = runBlocking {
        val todos = (1L..10L).map { mensajeAudio(9, it, portada = it.toInt() + 1000) }
        val puerto = PuertoFalso { f ->
            when (f) {
                is TdApi.GetChat -> canal(9, "Radio")
                is TdApi.GetChatHistory -> historialFalso(todos, f)
                is TdApi.DownloadFile -> archivo(f.fileId, 3000, true, "/p/${f.fileId}.jpg")
                else -> error(400, "no")
            }
        }
        val r = RepoAudios(puerto).pagina(9, minimo = 10)
        assertTrue(r.audios.all { it.portadaRuta != null })
        val audiosIds = r.audios.map { it.archivoId }.toSet()
        assertTrue(puerto.de<TdApi.DownloadFile>().none { it.fileId in audiosIds })
        assertEquals(10, puerto.de<TdApi.DownloadFile>().size)
    }

    @Test fun chatProtegidoNoDevuelveNadaNiLeeHistorial() = runBlocking {
        val puerto = PuertoFalso { f -> if (f is TdApi.GetChat) canal(9, "X", protegido = true) else error(400, "no") }
        val r = RepoAudios(puerto).pagina(9)
        assertTrue(r.audios.isEmpty())
        assertNull(r.siguienteDesde)
        assertTrue(puerto.de<TdApi.GetChatHistory>().isEmpty())
    }

    @Test fun buscaEnTodoElCanalYSigueDondeSeQuedo() = runBlocking {
        val paginas = mapOf(0L to (listOf(mensajeAudio(9, 90, "Sol"), mensajeAudio(9, 80, guardable = false)) to 50L), 50L to (listOf(mensajeAudio(9, 40, "Sol 2")) to 0L))
        val puerto = PuertoFalso { f ->
            when (f) {
                is TdApi.GetChat -> canal(9, "Radio")
                is TdApi.SearchChatMessages -> paginas.getValue(f.fromMessageId).let { (m, sigue) -> TdApi.FoundChatMessages(3, m.toTypedArray(), sigue) }
                else -> error(400, "no")
            }
        }
        val repo = RepoAudios(puerto)
        val una = repo.buscar(9, "sol", minimo = 1)
        assertEquals(listOf(90L), una.audios.map { it.mensajeId })
        assertEquals(50L, una.siguienteDesde)
        val resto = repo.buscar(9, "sol", desde = 50)
        assertEquals(listOf(40L), resto.audios.map { it.mensajeId })
        assertNull(resto.siguienteDesde)
        assertTrue(puerto.de<TdApi.SearchChatMessages>().all { it.query == "sol" && it.filter is TdApi.SearchMessagesFilterAudio })
    }

    @Test fun buscarRespetaElContenidoProtegido() = runBlocking {
        val puerto = PuertoFalso { f -> if (f is TdApi.GetChat) canal(9, "X", protegido = true) else error(400, "no") }
        assertTrue(RepoAudios(puerto).buscar(9, "sol").audios.isEmpty())
        assertTrue(puerto.de<TdApi.SearchChatMessages>().isEmpty())
    }

    @Test fun filtraSinTildesYEnCualquierOrden() {
        val audios = listOf(mensajeAudio(9, 2, "Chica de piedra volcánica", "Hans & Shen"), mensajeAudio(9, 1, "Cascanueces", "Shxn")).map { audioDe(it)!! }
        assertEquals(listOf(2L), filtrarAudios(audios, " shen VOLCANICA ").map { it.mensajeId })
        assertEquals(2, filtrarAudios(audios, "  ").size)
        assertTrue(filtrarAudios(audios, "neru").isEmpty())
    }

    @Test fun juntarNoRepiteYVaDeNuevoAViejo() {
        fun a(vararg ids: Long) = ids.map { audioDe(mensajeAudio(9, it))!! }
        assertEquals(listOf(5L, 4L, 3L, 1L), juntarAudios(a(4, 1), a(5, 4, 3)).map { it.mensajeId })
    }
}
