package org.arviko.music.telegram

import kotlinx.coroutines.runBlocking
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BuscaChatsTest {
    /** Se porta como TDLib recién abierto: no conoce ningún chat hasta que se le pide la lista. */
    private class RecienAbierto(val principal: List<List<Long>>, val archivo: List<List<Long>> = emptyList()) {
        private val conocidos = HashSet<Long>()
        private var pPrincipal = 0
        private var pArchivo = 0
        val puerto = PuertoFalso { f ->
            when (f) {
                is TdApi.LoadChats -> {
                    val deArchivo = f.chatList is TdApi.ChatListArchive
                    val tanda = if (deArchivo) archivo.getOrNull(pArchivo++) else principal.getOrNull(pPrincipal++)
                    if (tanda == null) error(404, "Not Found") else { conocidos += tanda; TdApi.Ok() }
                }
                is TdApi.GetChat -> if (f.chatId in conocidos) chatFalso(f.chatId, "Radio", TdApi.ChatTypeSupergroup(f.chatId, true), ultimo = 3) else error(400, "Chat not found")
                is TdApi.GetChatHistory -> if (f.chatId in conocidos) historialFalso((1L..3L).map { mensajeAudio(f.chatId, it) }, f) else error(400, "Chat not found")
                else -> error(400, "no")
            }
        }
    }

    @Test fun abrirUnCanalNadaMasEntrarTraeSusCanciones() = runBlocking {
        val td = RecienAbierto(listOf(listOf(1, 2), listOf(9)))
        assertEquals(3, RepoAudios(BuscaChats(td.puerto)).pagina(9).audios.size)
        assertEquals(2, td.puerto.de<TdApi.LoadChats>().size)
    }

    @Test fun buscarCancionesNuevasNadaMasEntrarFunciona() = runBlocking {
        val td = RecienAbierto(listOf(listOf(9, 8)))
        val almacen = AlmacenMemoria().apply { guardarUltimoVisto(9, 1); guardarUltimoVisto(8, 2) }
        val r = Revisor(BuscaChats(td.puerto), almacen).revisar(listOf(9, 8))
        assertEquals(listOf(null, null), r.map { it.error })
        assertEquals(listOf(2, 1), r.map { it.audios.size })
        assertEquals(1, td.puerto.de<TdApi.LoadChats>().size)
    }

    @Test fun siYaLoConoceNoPideLaLista() = runBlocking {
        val td = RecienAbierto(listOf(listOf(9)))
        val b = BuscaChats(td.puerto)
        b.enviar(TdApi.GetChat(9)); b.enviar(TdApi.GetChat(9))
        assertEquals(1, td.puerto.de<TdApi.LoadChats>().size)
    }

    @Test fun encuentraUnCanalArchivado() = runBlocking {
        val td = RecienAbierto(listOf(listOf(1)), archivo = listOf(listOf(9)))
        assertEquals(9L, BuscaChats(td.puerto).enviar(TdApi.GetChat(9)).id)
    }

    @Test fun unCanalDelQueSalisteSeDiceClaro() = runBlocking {
        try { BuscaChats(RecienAbierto(listOf(listOf(1))).puerto).enviar(TdApi.GetChat(9)); fail() } catch (e: ErrorTelegram) {
            val texto = errorParaMostrar(e).texto
            assertTrue(texto, "ya no sale en tu Telegram" in texto); assertFalse("internet" in texto)
        }
    }

    /** «Probar otra vez» repite el mismo pedido: tiene que volver a pedir la lista de chats y no quedarse en el fallo anterior. */
    @Test fun probarOtraVezVuelveACargarLaListaYAbreElCanal() = runBlocking {
        val td = RecienAbierto(listOf(listOf(1), listOf(9)))
        var sinRed = true
        val p = PuertoFalso { f -> if (sinRed && f is TdApi.LoadChats) error(500, "Request aborted") else runBlocking { runCatching { td.puerto.enviar(f) }.getOrElse { e -> (e as ErrorTelegram).let { error(it.codigo, it.message!!) } } } }
        val audios = RepoAudios(BuscaChats(p))
        repeat(2) { try { audios.pagina(9); fail() } catch (e: ErrorTelegram) { assertEquals(500, e.codigo) } }
        sinRed = false
        assertEquals(3, audios.pagina(9).audios.size)
    }

    @Test fun otroErrorNoCargaLaLista() = runBlocking {
        val p = PuertoFalso { error(500, "Internal") }
        try { BuscaChats(p).enviar(TdApi.GetChat(9)); fail() } catch (e: ErrorTelegram) { assertEquals(500, e.codigo) }
        assertTrue(p.de<TdApi.LoadChats>().isEmpty())
    }
}
