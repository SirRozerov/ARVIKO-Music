package org.arviko.music.telegram

import android.content.Context
import kotlinx.coroutines.CancellationException
import org.drinkless.tdlib.TdApi

interface AlmacenRevision {
    fun elegidos(): Set<Long>
    fun guardarElegidos(ids: Set<Long>)
    fun ultimoVisto(chatId: Long): Long?
    fun guardarUltimoVisto(chatId: Long, mensajeId: Long)
    fun pendiente(chatId: Long): Pendiente?
    fun guardarPendiente(chatId: Long, p: Pendiente?)
    fun borrarTodo()
}

/** Tramo del historial que no cupo en una revisión: de [desde] (sin incluirlo) hacia atrás hasta [hasta]. */
data class Pendiente(val desde: Long, val hasta: Long)

class AlmacenRevisionPrefs(context: Context) : AlmacenRevision {
    private val prefs = context.getSharedPreferences("telegram_revision", Context.MODE_PRIVATE)

    override fun elegidos(): Set<Long> = prefs.getStringSet(ELEGIDOS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    override fun guardarElegidos(ids: Set<Long>) { prefs.edit().putStringSet(ELEGIDOS, ids.map { it.toString() }.toSet()).apply() }
    override fun ultimoVisto(chatId: Long): Long? = prefs.getLong("visto_$chatId", NADA).takeIf { it != NADA }
    override fun guardarUltimoVisto(chatId: Long, mensajeId: Long) { prefs.edit().putLong("visto_$chatId", mensajeId).apply() }
    override fun pendiente(chatId: Long): Pendiente? =
        prefs.getString("falta_$chatId", null)?.split(':')?.mapNotNull { it.toLongOrNull() }?.takeIf { it.size == 2 }?.let { Pendiente(it[0], it[1]) }
    override fun guardarPendiente(chatId: Long, p: Pendiente?) { prefs.edit().apply { if (p == null) remove("falta_$chatId") else putString("falta_$chatId", "${p.desde}:${p.hasta}") }.apply() }
    override fun borrarTodo() { prefs.edit().clear().apply() }

    private companion object {
        const val ELEGIDOS = "elegidos"
        const val NADA = Long.MIN_VALUE
    }
}

data class NuevasDeChat(val chatId: Long, val audios: List<AudioTg>, val hastaMensajeId: Long, val error: String? = null, val pendiente: Pendiente? = null)

/** Mira si hay audios nuevos en los chats elegidos. Solo lee el historial: no baja audios y no corre en segundo plano. */
class Revisor(private val puerto: Puerto, private val almacen: AlmacenRevision, private val maxPaginas: Int = 20) {
    fun elegidos(): Set<Long> = almacen.elegidos()

    /** Al elegir un chat, lo que ya hay en él cuenta como visto: solo avisan los audios que lleguen después. */
    suspend fun elegir(chatId: Long, elegido: Boolean) {
        if (!elegido) { almacen.guardarElegidos(almacen.elegidos() - chatId); return }
        if (almacen.ultimoVisto(chatId) == null) {
            val chat = puerto.enviarRespetandoEspera(TdApi.GetChat(chatId))
            almacen.guardarUltimoVisto(chatId, chat.lastMessage?.id ?: 0L)
        }
        almacen.guardarElegidos(almacen.elegidos() + chatId)
    }

    suspend fun revisar(chatIds: Collection<Long> = almacen.elegidos()): List<NuevasDeChat> =
        chatIds.map { id ->
            try { revisarUno(id) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                NuevasDeChat(id, emptyList(), almacen.ultimoVisto(id) ?: 0L, e.message ?: "Error")
            }
        }

    /** La persona ya vio estos audios: la próxima revisión parte desde aquí. */
    fun marcarVistos(r: NuevasDeChat) {
        if (r.error != null) return
        almacen.guardarPendiente(r.chatId, r.pendiente)
        if (r.hastaMensajeId > (almacen.ultimoVisto(r.chatId) ?: 0L)) almacen.guardarUltimoVisto(r.chatId, r.hastaMensajeId)
    }

    private suspend fun revisarUno(chatId: Long): NuevasDeChat {
        val chat = puerto.enviarRespetandoEspera(TdApi.GetChat(chatId))
        val visto = almacen.ultimoVisto(chatId)
        if (visto == null) {
            val ultimo = chat.lastMessage?.id ?: 0L
            almacen.guardarUltimoVisto(chatId, ultimo)
            return NuevasDeChat(chatId, emptyList(), ultimo)
        }
        if (chat.hasProtectedContent) return NuevasDeChat(chatId, emptyList(), visto)

        val audios = ArrayList<AudioTg>()
        var masNuevo: Long = visto
        var paginas = 0

        /** null si llegó hasta [hasta]; si se acabaron las páginas, lo que quedó sin mirar. */
        suspend fun recorrer(desde: Long, hasta: Long): Pendiente? {
            var cursor = desde
            while (paginas < maxPaginas) {
                val pagina = historial(puerto, chatId, cursor)
                paginas++
                if (pagina.isEmpty()) return null
                masNuevo = maxOf(masNuevo, pagina.maxOf { it.id })
                pagina.filter { it.id > hasta }.mapNotNullTo(audios) { audioDe(it) }
                if (pagina.any { it.id <= hasta }) return null
                cursor = pagina.last().id
            }
            return Pendiente(cursor, hasta)
        }

        val anterior = almacen.pendiente(chatId)
        val falta = recorrer(0L, visto)
        val pendiente = when {
            anterior == null -> falta
            falta != null -> Pendiente(falta.desde, anterior.hasta)
            else -> recorrer(anterior.desde, anterior.hasta)
        }
        return NuevasDeChat(chatId, audios, masNuevo, pendiente = pendiente)
    }
}
