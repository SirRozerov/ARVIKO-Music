package org.arviko.music.telegram

import kotlinx.coroutines.runBlocking
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RevisionTest {
    private fun puerto(historial: List<TdApi.Message>, ultimo: Long? = historial.maxOfOrNull { it.id }, protegido: Boolean = false) = PuertoFalso { f ->
        when (f) {
            is TdApi.GetChat -> chatFalso(f.chatId, "Radio", TdApi.ChatTypeSupergroup(f.chatId, true), protegido, ultimo)
            is TdApi.GetChatHistory -> historialFalso(historial, f)
            else -> error(400, "no")
        }
    }

    @Test fun elegirMarcaLoExistenteComoVisto() = runBlocking {
        val almacen = AlmacenMemoria()
        Revisor(puerto(listOf(mensajeAudio(9, 40)), ultimo = 40), almacen).elegir(9, true)
        assertEquals(40L, almacen.ultimoVisto(9))
        assertEquals(setOf(9L), almacen.elegidos())
    }

    @Test fun devuelveSoloLoPosteriorAlUltimoVisto() = runBlocking {
        val historial = (1L..300L).map { if (it % 10 == 0L) mensajeAudio(9, it) else mensajeTexto(9, it) }
        val almacen = AlmacenMemoria().apply { guardarUltimoVisto(9, 250) }
        val p = puerto(historial)
        val r = Revisor(p, almacen).revisar(listOf(9))
        assertEquals(listOf(300L, 290L, 280L, 270L, 260L), r[0].audios.map { it.mensajeId })
        assertEquals(300L, r[0].hastaMensajeId)
        assertTrue(p.de<TdApi.GetChatHistory>().size <= 2)
        assertTrue(p.de<TdApi.DownloadFile>().isEmpty())
    }

    @Test fun marcarVistosAvanzaYLaSiguienteRevisionVieneVacia() = runBlocking {
        val historial = listOf(mensajeAudio(9, 10), mensajeAudio(9, 20))
        val almacen = AlmacenMemoria().apply { guardarUltimoVisto(9, 10) }
        val revisor = Revisor(puerto(historial), almacen)
        val r = revisor.revisar(listOf(9))[0]
        assertEquals(1, r.audios.size)
        assertEquals(10L, almacen.ultimoVisto(9))
        revisor.marcarVistos(r)
        assertEquals(20L, almacen.ultimoVisto(9))
        assertTrue(revisor.revisar(listOf(9))[0].audios.isEmpty())
    }

    @Test fun sinMarcaPreviaNoInundaConElHistorial() = runBlocking {
        val almacen = AlmacenMemoria()
        val r = Revisor(puerto((1L..50L).map { mensajeAudio(9, it) }), almacen).revisar(listOf(9))
        assertTrue(r[0].audios.isEmpty())
        assertEquals(50L, almacen.ultimoVisto(9))
    }

    @Test fun ignoraNoGuardablesYChatsProtegidos() = runBlocking {
        val almacen = AlmacenMemoria().apply { guardarUltimoVisto(9, 0) }
        val h = listOf(mensajeAudio(9, 1), mensajeAudio(9, 2, guardable = false))
        assertEquals(listOf(1L), Revisor(puerto(h), almacen).revisar(listOf(9))[0].audios.map { it.mensajeId })
        assertTrue(Revisor(puerto(h, protegido = true), almacen).revisar(listOf(9))[0].audios.isEmpty())
    }

    @Test fun unErrorEnUnChatNoParaLosDemas() = runBlocking {
        val almacen = AlmacenMemoria().apply { guardarUltimoVisto(1, 0); guardarUltimoVisto(2, 0) }
        val p = PuertoFalso { f ->
            when (f) {
                is TdApi.GetChat -> if (f.chatId == 1L) error(400, "Chat not found") else canal(2, "ok")
                is TdApi.GetChatHistory -> mensajes(mensajeAudio(2, 5))
                else -> error(400, "no")
            }
        }
        val r = Revisor(p, almacen).revisar(listOf(1, 2))
        assertEquals("Chat not found", r[0].error)
        assertEquals(1, r[1].audios.size)
    }

    @Test fun siNoCabenTodasLasAntiguasSalenEnLaSiguienteRevision() = runBlocking {
        val historial = (1L..950L).map { mensajeAudio(9, it) }.toMutableList()
        val almacen = AlmacenMemoria().apply { guardarUltimoVisto(9, 50) }
        fun revisor() = Revisor(PuertoFalso { f ->
            when (f) {
                is TdApi.GetChat -> chatFalso(f.chatId, "Radio", TdApi.ChatTypeSupergroup(f.chatId, true), false, 950)
                is TdApi.GetChatHistory -> historialFalso(historial, f)
                else -> error(400, "no")
            }
        }, almacen, maxPaginas = 4)
        val vistas = ArrayList<Long>()
        repeat(5) { vuelta ->
            if (vuelta == 1) historial += mensajeAudio(9, 951)
            revisor().revisar(listOf(9))[0].let { r -> vistas += r.audios.map { it.mensajeId }; revisor().marcarVistos(r) }
        }
        assertEquals((51L..951L).toList(), vistas.sorted())
        assertEquals(null, almacen.pendiente(9))
    }
}
