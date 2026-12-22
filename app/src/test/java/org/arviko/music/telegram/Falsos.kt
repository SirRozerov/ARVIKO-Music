package org.arviko.music.telegram

import org.drinkless.tdlib.TdApi

class PuertoFalso(private val responder: (TdApi.Function<*>) -> TdApi.Object) : Puerto {
    val enviados: MutableList<TdApi.Function<*>> = java.util.Collections.synchronizedList(mutableListOf())

    @Suppress("UNCHECKED_CAST")
    override suspend fun <T : TdApi.Object> enviar(f: TdApi.Function<T>): T {
        enviados += f
        val r = responder(f)
        if (r is TdApi.Error) throw ErrorTelegram(r.code, r.message)
        return r as T
    }

    inline fun <reified F : TdApi.Function<*>> de(): List<F> = enviados.filterIsInstance<F>()
}

fun error(codigo: Int, mensaje: String) = TdApi.Error(codigo, mensaje)

fun archivo(id: Int, tam: Long = 0, completo: Boolean = false, ruta: String = ""): TdApi.File = TdApi.File().apply {
    this.id = id
    size = tam
    local = TdApi.LocalFile().apply { path = ruta; isDownloadingCompleted = completo; downloadedSize = if (completo) tam else 0 }
}

fun mensajeAudio(
    chat: Long, id: Long, titulo: String = "Tema $id", artista: String = "Artista", seg: Int = 200,
    guardable: Boolean = true, portada: Int? = null, archivoId: Int = id.toInt() * 10,
): TdApi.Message = TdApi.Message().apply {
    this.id = id
    chatId = chat
    canBeSaved = guardable
    date = id.toInt()
    content = TdApi.MessageAudio().apply {
        audio = TdApi.Audio().apply {
            duration = seg
            this.title = titulo
            performer = artista
            fileName = "$titulo.mp3"
            mimeType = "audio/mpeg"
            this.audio = archivo(archivoId, 5_000_000)
            albumCoverThumbnail = portada?.let { TdApi.Thumbnail().apply { file = archivo(it, 3_000) } }
        }
    }
}

fun mensajeTexto(chat: Long, id: Long): TdApi.Message = TdApi.Message().apply {
    this.id = id
    chatId = chat
    canBeSaved = true
    content = TdApi.MessageText()
}

fun mensajes(vararg m: TdApi.Message) = TdApi.Messages(m.size, arrayOf(*m))

fun chatFalso(id: Long, titulo: String, tipo: TdApi.ChatType, protegido: Boolean = false, ultimo: Long? = null): TdApi.Chat =
    TdApi.Chat().apply {
        this.id = id
        this.title = titulo
        type = tipo
        hasProtectedContent = protegido
        lastMessage = ultimo?.let { mensajeTexto(id, it) }
    }

fun canal(id: Long, t: String, protegido: Boolean = false) = chatFalso(id, t, TdApi.ChatTypeSupergroup(id, true), protegido)
fun supergrupo(id: Long, t: String) = chatFalso(id, t, TdApi.ChatTypeSupergroup(id, false))
fun grupoBasico(id: Long, t: String) = chatFalso(id, t, TdApi.ChatTypeBasicGroup(id))

/** Historial de un chat como lo devuelve TDLib: del más nuevo al más viejo, con el propio from_message_id incluido. */
fun historialFalso(todos: List<TdApi.Message>, f: TdApi.GetChatHistory): TdApi.Messages {
    val ordenados = todos.sortedByDescending { it.id }
    val desde = if (f.fromMessageId == 0L) ordenados else ordenados.filter { it.id <= f.fromMessageId }
    return mensajes(*desde.take(f.limit).toTypedArray())
}

class AlmacenMemoria : AlmacenRevision {
    private val faltan = HashMap<Long, Pendiente>()
    override fun pendiente(chatId: Long) = faltan[chatId]
    override fun guardarPendiente(chatId: Long, p: Pendiente?) { if (p == null) faltan.remove(chatId) else faltan[chatId] = p }
    private var elegidos = emptySet<Long>()
    private val vistos = HashMap<Long, Long>()
    override fun elegidos() = elegidos
    override fun guardarElegidos(ids: Set<Long>) { elegidos = ids }
    override fun ultimoVisto(chatId: Long) = vistos[chatId]
    override fun guardarUltimoVisto(chatId: Long, mensajeId: Long) { vistos[chatId] = mensajeId }
    override fun borrarTodo() { elegidos = emptySet(); vistos.clear() }
}
