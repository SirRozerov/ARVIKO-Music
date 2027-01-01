package org.arviko.music.telegram

import android.content.Context
import org.json.JSONObject
import org.arviko.music.data.alfabetico

/** Un chat elegido, con lo que enseña la pestaña Descargas. [canciones] es null si Telegram aún no lo dijo. */
data class FichaChat(val chat: ChatTg, val canciones: Int?)

/** Guarda nombre, foto y cuenta de los chats elegidos para pintarlos al momento, sin esperar a Telegram. */
class FichasDeChats(context: Context) {
    private val prefs = context.getSharedPreferences("telegram_fichas", Context.MODE_PRIVATE)

    fun leer(ids: Collection<Long>): List<FichaChat> = ids.mapNotNull(::leer).alfabetico { it.chat.titulo }

    private fun leer(id: Long): FichaChat? = runCatching {
        val o = JSONObject(prefs.getString(id.toString(), null) ?: return null)
        FichaChat(
            ChatTg(id, o.getString("titulo"), TipoChat.valueOf(o.getString("tipo")), null, o.optString("foto").ifBlank { null }),
            o.optInt("canciones", -1).takeIf { it >= 0 },
        )
    }.getOrNull()

    fun guardar(f: FichaChat) {
        val o = JSONObject().put("titulo", f.chat.titulo).put("tipo", f.chat.tipo.name).put("foto", f.chat.fotoRuta.orEmpty()).put("canciones", f.canciones ?: -1)
        prefs.edit().putString(f.chat.id.toString(), o.toString()).apply()
    }

    fun borrarTodo() = prefs.edit().clear().apply()
}
