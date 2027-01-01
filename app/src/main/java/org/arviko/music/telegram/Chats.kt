package org.arviko.music.telegram

import org.drinkless.tdlib.TdApi
import org.arviko.music.data.alfabetico

enum class TipoChat { CANAL, GRUPO, BOT }

data class ChatTg(
    val id: Long,
    val titulo: String,
    val tipo: TipoChat,
    val fotoArchivoId: Int?,
    val fotoRuta: String?,
)

data class ListaChats(val canales: List<ChatTg>, val grupos: List<ChatTg>, val bots: List<ChatTg> = emptyList()) {
    val todos: List<ChatTg> get() = canales + grupos + bots
}

// null = no se ofrece: charlas con personas, secretos y lo que Telegram marca como contenido protegido.
// Los bots que la persona ya usa sí (decidido el 21 dic 2026): muchos mandan música. La app no tiene bots propios.
fun tipoDe(chat: TdApi.Chat, esBot: Boolean = false): TipoChat? {
    if (chat.hasProtectedContent) return null
    return when (val t = chat.type) {
        is TdApi.ChatTypeBasicGroup -> TipoChat.GRUPO
        is TdApi.ChatTypeSupergroup -> if (t.isChannel) TipoChat.CANAL else TipoChat.GRUPO
        is TdApi.ChatTypePrivate -> if (esBot) TipoChat.BOT else null
        else -> null
    }
}

fun chatTgDe(chat: TdApi.Chat, esBot: Boolean = false): ChatTg? {
    val tipo = tipoDe(chat, esBot) ?: return null
    val foto = chat.photo?.small
    val ruta = foto?.local?.takeIf { it.isDownloadingCompleted && it.path.isNotEmpty() }?.path
    return ChatTg(chat.id, chat.title, tipo, foto?.id, ruta)
}

class RepoChats(private val puerto: Puerto) {
    // Solo la lista principal: lo que la persona ya sigue. Nunca se pide unirse a nada.
    suspend fun listar(): ListaChats {
        cargarTodos()
        val ids = puerto.enviarRespetandoEspera(TdApi.GetChats(TdApi.ChatListMain(), 2000)).chatIds.asList()
        val chats = ids.mapNotNull { id ->
            runCatching { puerto.enviarRespetandoEspera(TdApi.GetChat(id)) }.getOrNull()?.let { c -> chatTgDe(c, esBot(c)) }
        }
        fun de(tipo: TipoChat) = chats.filter { it.tipo == tipo }.alfabetico { it.titulo }
        return ListaChats(
            canales = de(TipoChat.CANAL),
            grupos = de(TipoChat.GRUPO),
            bots = de(TipoChat.BOT),
        )
    }

    private suspend fun esBot(chat: TdApi.Chat): Boolean {
        val privado = chat.type as? TdApi.ChatTypePrivate ?: return false
        return runCatching { puerto.enviarRespetandoEspera(TdApi.GetUser(privado.userId)).type is TdApi.UserTypeBot }.getOrDefault(false)
    }

    // TDLib responde 404 cuando ya no quedan chats por cargar.
    private suspend fun cargarTodos() {
        repeat(MAX_CARGAS) {
            try { puerto.enviarRespetandoEspera(TdApi.LoadChats(TdApi.ChatListMain(), 100)) } catch (e: ErrorTelegram) {
                if (e.codigo == 404) return
                throw e
            }
        }
    }

    suspend fun chat(id: Long): ChatTg? =
        puerto.enviarRespetandoEspera(TdApi.GetChat(id)).let { chatTgDe(it, esBot(it)) }

    /** Un canal por su nombre público, sin unirse a él. null si no se puede enseñar. */
    suspend fun publico(nombre: String): ChatTg? = chatTgDe(puerto.enviarRespetandoEspera(TdApi.SearchPublicChat(nombre)))

    suspend fun estoyDentro(id: Long): Boolean {
        val canal = puerto.enviarRespetandoEspera(TdApi.GetChat(id)).type as? TdApi.ChatTypeSupergroup ?: return false
        return when (val s = puerto.enviarRespetandoEspera(TdApi.GetSupergroup(canal.supergroupId)).status) {
            is TdApi.ChatMemberStatusCreator, is TdApi.ChatMemberStatusAdministrator, is TdApi.ChatMemberStatusMember -> true
            is TdApi.ChatMemberStatusRestricted -> s.isMember
            else -> false
        }
    }

    suspend fun unirse(id: Long): Boolean = puerto.enviarRespetandoEspera(TdApi.JoinChat(id)) is TdApi.ChatJoinResultSuccess

    suspend fun cuantosAudios(id: Long): Int =
        puerto.enviarRespetandoEspera(TdApi.GetChatMessageCount(id, null, TdApi.SearchMessagesFilterAudio(), false)).count

    /** Descarga la foto pequeña del chat (unos KB) y devuelve su ruta; null si no tiene foto. */
    suspend fun foto(chat: ChatTg): String? {
        chat.fotoRuta?.let { return it }
        val id = chat.fotoArchivoId ?: return null
        val f = puerto.enviarRespetandoEspera(TdApi.DownloadFile(id, 1, 0L, 0L, true))
        return f.local?.takeIf { it.isDownloadingCompleted && it.path.isNotEmpty() }?.path
    }

    private companion object { const val MAX_CARGAS = 30 }
}
