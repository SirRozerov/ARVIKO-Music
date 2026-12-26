package org.arviko.music.telegram

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.TdApi
import java.io.IOException

private const val TANDAS_POR_LISTA = 30
private const val ESPERA_DE_LISTA_MS = 45_000L

fun esChatDesconocido(e: ErrorTelegram) = e.message.orEmpty().contains("chat not found", ignoreCase = true)

/**
 * Sin base de mensajes (useMessageDatabase = false) TDLib olvida los chats al cerrar la app y responde «Chat not found»
 * hasta que se le pide la lista. Aquí se pide por tandas, solo cuando hace falta y solo hasta que aparece el chat.
 */
class BuscaChats(private val puerto: Puerto) : Puerto {
    private val turno = Mutex()

    override suspend fun <T : TdApi.Object> enviar(f: TdApi.Function<T>): T =
        try { puerto.enviar(f) } catch (e: ErrorTelegram) {
            if (!esChatDesconocido(e)) throw e
            turno.withLock { cargarHastaQueSalga(f, e) }
        }

    private suspend fun <T : TdApi.Object> cargarHastaQueSalga(f: TdApi.Function<T>, primero: ErrorTelegram): T {
        for (lista in listOf(TdApi.ChatListMain(), TdApi.ChatListArchive())) {
            var tandas = 0
            do {
                try { return puerto.enviar(f) } catch (e: ErrorTelegram) { if (!esChatDesconocido(e)) throw e }
            } while (tandas++ < TANDAS_POR_LISTA && cargarTanda(lista))
        }
        throw primero
    }

    // TDLib responde 404 cuando ya no quedan chats por cargar.
    private suspend fun cargarTanda(lista: TdApi.ChatList): Boolean =
        try {
            withTimeoutOrNull(ESPERA_DE_LISTA_MS) { puerto.enviarRespetandoEspera(TdApi.LoadChats(lista, 100)) } ?: throw IOException("Telegram no mandó la lista de chats")
            true
        } catch (e: ErrorTelegram) { if (e.codigo == 404) false else throw e }
}
