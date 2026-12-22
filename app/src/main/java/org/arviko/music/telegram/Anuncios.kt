package org.arviko.music.telegram

import kotlinx.coroutines.CancellationException
import org.drinkless.tdlib.TdApi

/** Mensaje patrocinado de Telegram. Sus condiciones (3.3) obligan a enseñarlos en los canales a toda app que use su API; ARVIKO no gana nada con ellos. */
data class AnuncioTg(
    val chatId: Long, val id: Long, val titulo: String, val texto: String, val boton: String, val url: String,
    val patrocinador: String, val recomendado: Boolean, val imagen: String?,
)

class RepoAnuncios(private val puerto: Puerto) {
    suspend fun de(chatId: Long): AnuncioTg? = try {
        puerto.enviarRespetandoEspera(TdApi.GetChatSponsoredMessages(chatId), 1).messages.orEmpty().firstNotNullOfOrNull { armar(chatId, it) }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { null }

    private suspend fun armar(chatId: Long, m: TdApi.SponsoredMessage): AnuncioTg? {
        val (texto, foto) = when (val c = m.content) {
            is TdApi.MessageText -> c.text to null
            is TdApi.MessagePhoto -> c.caption to c.photo?.sizes?.filter { it.width <= 800 }?.maxByOrNull { it.width }?.photo
            is TdApi.MessageVideo -> c.caption to c.video?.thumbnail?.file
            is TdApi.MessageAnimation -> c.caption to c.animation?.thumbnail?.file
            else -> return null
        }
        return AnuncioTg(
            chatId, m.messageId, m.title.orEmpty(), texto?.text.orEmpty(), m.buttonText.orEmpty(), m.sponsor?.url.orEmpty(),
            listOf(m.sponsor?.info, m.additionalInfo).filterNot { it.isNullOrBlank() }.joinToString("\n"), m.isRecommended, foto?.let { bajar(it.id) },
        )
    }

    private suspend fun bajar(id: Int): String? = try {
        puerto.enviarRespetandoEspera(TdApi.DownloadFile(id, 1, 0L, 0L, true), 1).local?.takeIf { it.isDownloadingCompleted && it.path.isNotEmpty() }?.path
    } catch (e: CancellationException) { throw e } catch (e: Exception) { null }

    suspend fun visto(a: AnuncioTg) { puerto.enviar(TdApi.ViewMessages(a.chatId, longArrayOf(a.id), null, false)) }
    suspend fun abierto(a: AnuncioTg) { puerto.enviar(TdApi.ClickChatSponsoredMessage(a.chatId, a.id, false, false)) }
}

private val DE_TELEGRAM = setOf("telegram.org", "t.me", "telegram.me", "telegram.dog", "telegra.ph", "graph.org", "fragment.com", "telesco.pe")

/** Telegram pide preguntar antes de abrir un enlace que no sea de sus páginas. */
fun esDeTelegram(url: String): Boolean {
    val u = runCatching { java.net.URI(url) }.getOrNull() ?: return false
    if (u.scheme == "tg") return true
    val host = u.host?.lowercase() ?: return false
    return u.scheme == "https" && DE_TELEGRAM.any { host == it || host.endsWith(".$it") }
}
