package org.arviko.music.telegram

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

/**
 * Le dice a Telegram qué publicaciones de un canal vio la persona, para que el canal reciba la visita como si se abriera en Telegram.
 * Solo canales: los grupos no cuentan visitas y sus mensajes quedarían como leídos para nada.
 */
class Visitas(
    private val puerto: Puerto, private val esperaMs: Long = 700,
    private val ambito: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val contadas = HashSet<ClaveAudio>()
    private val porContar = LinkedHashSet<ClaveAudio>()
    private var envio: Job? = null

    @Synchronized fun seVieron(audios: List<AudioTg>) {
        audios.filter { it.esDeCanal }.map(::claveDe).filterTo(porContar) { it !in contadas }
        if (porContar.isEmpty() || envio != null) return
        envio = ambito.launch {
            do {
                delay(esperaMs)
                tomar().groupBy { it.chatId }.forEach { (chat, claves) -> enviar(chat, claves) }
            } while (quedan())
        }
    }

    /** Sonó de verdad: se dice cada vez que se escucha, aunque ya se hubiera visto en la lista. Telegram decide si suma. */
    fun seOyo(audio: AudioTg) {
        if (!audio.esDeCanal) return
        val clave = claveDe(audio)
        synchronized(this) { contadas += clave; porContar -= clave }
        ambito.launch { enviar(clave.chatId, listOf(clave)) }
    }

    @Synchronized fun olvidar() { contadas.clear(); porContar.clear() }

    @Synchronized private fun tomar(): List<ClaveAudio> = porContar.toList().also { porContar.clear(); contadas += it }
    @Synchronized private fun quedan(): Boolean = porContar.isNotEmpty().also { if (!it) envio = null }
    @Synchronized private fun devolver(claves: List<ClaveAudio>) { contadas -= claves.toSet() }

    // Si falla no se avisa ni se insiste: vuelve a intentarse cuando la canción se vea otra vez.
    private suspend fun enviar(chat: Long, claves: List<ClaveAudio>) {
        try {
            claves.chunked(100).forEach { puerto.enviar(TdApi.ViewMessages(chat, it.map(ClaveAudio::mensajeId).toLongArray(), TdApi.MessageSourceChatHistory(), false)) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { devolver(claves) }
    }
}
