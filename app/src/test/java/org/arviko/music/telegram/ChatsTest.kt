package org.arviko.music.telegram

import kotlinx.coroutines.runBlocking
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatsTest {
    @Test fun separaCanalesDeGrupos() {
        assertEquals(TipoChat.CANAL, tipoDe(canal(1, "Radio")))
        assertEquals(TipoChat.GRUPO, tipoDe(supergrupo(2, "Amigos")))
        assertEquals(TipoChat.GRUPO, tipoDe(grupoBasico(3, "Familia")))
    }

    @Test fun excluyeProtegidosYPrivados() {
        assertNull(tipoDe(canal(1, "Secreto", protegido = true)))
        assertNull(tipoDe(chatFalso(4, "Ana", TdApi.ChatTypePrivate(4))))
    }

    @Test fun listarSoloUsaLaListaPrincipalYNuncaSeUne() = runBlocking {
        val chats = listOf(canal(1, "zeta"), canal(2, "Alfa"), supergrupo(3, "Grupo"), canal(4, "Protegido", true), chatFalso(5, "Ana", TdApi.ChatTypePrivate(5)))
        var cargas = 0
        val puerto = PuertoFalso { f ->
            when (f) {
                is TdApi.LoadChats -> if (++cargas < 3) TdApi.Ok() else error(404, "Not Found")
                is TdApi.GetChats -> TdApi.Chats(chats.size, chats.map { it.id }.toLongArray())
                is TdApi.GetChat -> chats.first { it.id == f.chatId }
                else -> error(400, "no esperado: $f")
            }
        }
        val r = RepoChats(puerto).listar()
        assertEquals(listOf("Alfa", "zeta"), r.canales.map { it.titulo })
        assertEquals(listOf("Grupo"), r.grupos.map { it.titulo })
        assertEquals(3, cargas)
        assertTrue(puerto.de<TdApi.GetChats>().all { it.chatList is TdApi.ChatListMain })
        assertTrue(puerto.de<TdApi.LoadChats>().all { it.chatList is TdApi.ChatListMain })
        assertTrue(puerto.enviados.none { it.javaClass.simpleName.contains("Join") })
    }

    @Test fun incluyeBotsQueUsasPeroNoCharlasConPersonas() = runBlocking {
        val chats = listOf(chatFalso(5, "Ana", TdApi.ChatTypePrivate(5)), chatFalso(6, "Bot de música", TdApi.ChatTypePrivate(6)), canal(1, "Radio"))
        val puerto = PuertoFalso { f ->
            when (f) {
                is TdApi.LoadChats -> error(404, "Not Found")
                is TdApi.GetChats -> TdApi.Chats(chats.size, chats.map { it.id }.toLongArray())
                is TdApi.GetChat -> chats.first { it.id == f.chatId }
                is TdApi.GetUser -> TdApi.User().apply { id = f.userId; type = if (f.userId == 6L) TdApi.UserTypeBot() else TdApi.UserTypeRegular() }
                else -> error(400, "no esperado: $f")
            }
        }
        val r = RepoChats(puerto).listar()
        assertEquals(listOf("Bot de música"), r.bots.map { it.titulo })
        assertEquals(listOf("Radio"), r.canales.map { it.titulo })
        assertTrue(r.todos.none { it.titulo == "Ana" })
    }

    @Test fun fotoDescargaSoloLaPequena() = runBlocking {
        val chat = canal(1, "Radio").apply { photo = TdApi.ChatPhotoInfo().apply { small = archivo(77); big = archivo(78) } }
        val puerto = PuertoFalso { f -> if (f is TdApi.DownloadFile) archivo(f.fileId, 100, true, "/x/foto.jpg") else error(400, "no") }
        val ruta = RepoChats(puerto).foto(chatTgDe(chat)!!)
        assertEquals("/x/foto.jpg", ruta)
        assertEquals(listOf(77), puerto.de<TdApi.DownloadFile>().map { it.fileId })
    }

    @Test fun soloSeUneAlCanalCuandoSePide() = runBlocking {
        var estado: TdApi.ChatMemberStatus = TdApi.ChatMemberStatusLeft()
        val puerto = PuertoFalso { f ->
            when (f) {
                is TdApi.GetChat -> canal(1, "Radio")
                is TdApi.GetSupergroup -> TdApi.Supergroup().apply { status = estado }
                is TdApi.JoinChat -> { estado = TdApi.ChatMemberStatusMember(); TdApi.ChatJoinResultSuccess() }
                else -> error(400, "no esperado: $f")
            }
        }
        val r = RepoChats(puerto)
        org.junit.Assert.assertFalse(r.estoyDentro(1)); assertTrue(puerto.de<TdApi.JoinChat>().isEmpty())
        assertTrue(r.unirse(1)); assertTrue(r.estoyDentro(1)); assertEquals(1, puerto.de<TdApi.JoinChat>().size)
    }
}
