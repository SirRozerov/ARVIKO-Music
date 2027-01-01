package org.arviko.music.telegram

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.drinkless.tdlib.TdApi

data class AudioTg(
    val chatId: Long,
    val mensajeId: Long,
    val titulo: String,
    val artista: String,
    val duracionSeg: Int,
    val nombreArchivo: String,
    val mime: String,
    val tamanoBytes: Long,
    val archivoId: Int,
    val portadaArchivoId: Int?,
    val portadaRuta: String?,
    val fechaUnix: Int,
    val esDeCanal: Boolean = false,
)

/** [siguienteDesde] es el id del mensaje desde el que pedir la página siguiente; null si ya no hay más historial. */
data class PaginaAudios(val audios: List<AudioTg>, val siguienteDesde: Long?)

/** null si el mensaje no es un audio o Telegram no permite guardarlo. */
fun audioDe(m: TdApi.Message): AudioTg? {
    val c = m.content as? TdApi.MessageAudio ?: return null
    if (!m.canBeSaved) return null
    val a = c.audio ?: return null
    val archivo = a.audio ?: return null
    val portada = a.albumCoverThumbnail?.file
    val nombre = a.fileName.orEmpty()
    return AudioTg(
        chatId = m.chatId,
        mensajeId = m.id,
        titulo = a.title?.takeIf { it.isNotBlank() } ?: nombre.substringBeforeLast('.').ifBlank { "Sin título" },
        artista = a.performer?.takeIf { it.isNotBlank() } ?: "Artista desconocido",
        duracionSeg = a.duration,
        nombreArchivo = nombre,
        mime = a.mimeType.orEmpty(),
        tamanoBytes = archivo.size.takeIf { it > 0 } ?: archivo.expectedSize,
        archivoId = archivo.id,
        portadaArchivoId = portada?.id,
        portadaRuta = portada?.local?.takeIf { it.isDownloadingCompleted && it.path.isNotEmpty() }?.path,
        fechaUnix = m.date,
        esDeCanal = m.isChannelPost,
    )
}

// Con offset 0 TDLib incluye el propio from_message_id: se descarta para no repetir el último mensaje de la página anterior.
internal suspend fun historial(puerto: Puerto, chatId: Long, desde: Long): List<TdApi.Message> =
    puerto.enviarRespetandoEspera(TdApi.GetChatHistory(chatId, desde, 0, RepoAudios.TAM_PAGINA, false))
        .messages.orEmpty().filter { desde == 0L || it.id < desde }

class RepoAudios(private val puerto: Puerto) {
    /**
     * Recorre el historial del más nuevo al más viejo con getChatHistory hasta juntar [minimo] audios
     * o agotar [maxPaginas]. Un chat con contenido protegido no devuelve nada.
     */
    suspend fun pagina(
        chatId: Long,
        desde: Long = 0L,
        minimo: Int = 30,
        maxPaginas: Int = 10,
        conPortadas: Boolean = true,
    ): PaginaAudios {
        if (puerto.enviarRespetandoEspera(TdApi.GetChat(chatId)).hasProtectedContent) return PaginaAudios(emptyList(), null)
        val audios = ArrayList<AudioTg>()
        var cursor = desde
        var paginas = 0
        var fin = false
        while (audios.size < minimo && paginas < maxPaginas) {
            val mensajes = historial(puerto, chatId, cursor)
            if (mensajes.isEmpty()) { fin = true; break }
            mensajes.mapNotNullTo(audios) { audioDe(it) }
            cursor = mensajes.last().id
            paginas++
        }
        val resultado = if (conPortadas) conPortadas(audios) else audios
        return PaginaAudios(resultado, if (fin) null else cursor)
    }

    /** Busca [texto] en todo el chat, no solo en lo cargado: la búsqueda la hace Telegram, también sin base de mensajes. */
    suspend fun buscar(chatId: Long, texto: String, desde: Long = 0L, minimo: Int = 30, maxPaginas: Int = 3): PaginaAudios {
        if (puerto.enviarRespetandoEspera(TdApi.GetChat(chatId)).hasProtectedContent) return PaginaAudios(emptyList(), null)
        val audios = ArrayList<AudioTg>()
        var cursor = desde
        var paginas = 0
        do {
            val hallado = puerto.enviarRespetandoEspera(TdApi.SearchChatMessages(chatId, null, texto, null, cursor, 0, TAM_PAGINA, TdApi.SearchMessagesFilterAudio()))
            hallado.messages.orEmpty().mapNotNullTo(audios) { audioDe(it) }
            cursor = hallado.nextFromMessageId
            paginas++
        } while (cursor != 0L && audios.size < minimo && paginas < maxPaginas)
        return PaginaAudios(conPortadas(audios), cursor.takeIf { it != 0L })
    }

    /** Solo miniaturas de portada (pocos KB): nunca el archivo de audio. */
    suspend fun conPortadas(audios: List<AudioTg>): List<AudioTg> {
        val limite = Semaphore(4)
        return coroutineScope {
            audios.map { a ->
                async(Dispatchers.Default) {
                    val id = a.portadaArchivoId
                    if (id == null || a.portadaRuta != null) a
                    else limite.withPermit {
                        val ruta = runCatching { puerto.enviarRespetandoEspera(TdApi.DownloadFile(id, 1, 0L, 0L, true)).local }
                            .getOrNull()?.takeIf { it.isDownloadingCompleted && it.path.isNotEmpty() }?.path
                        a.copy(portadaRuta = ruta)
                    }
                }
            }.awaitAll()
        }
    }

    companion object { const val TAM_PAGINA = 100 }
}
