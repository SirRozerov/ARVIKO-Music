package org.arviko.music.descargas

import android.content.Context

enum class Origen(val nombre: String) { TELEFONO("Otro teléfono") }

data class Pedido(
    val id: String,
    val titulo: String,
    val artista: String,
    val url: String,
    val mime: String,
    val tamano: Long,
    val nombreArchivo: String,
    val origen: Origen,
    val cabeceras: Map<String, String> = emptyMap(),
) {
    fun aMapa(): Map<String, Any?> = mapOf(
        "id" to id, "titulo" to titulo, "artista" to artista, "url" to url, "mime" to mime,
        "tamano" to tamano, "nombre" to nombreArchivo, "origen" to origen.name, "cabeceras" to cabeceras,
    )

    companion object {
        fun deMapa(m: Any?): Pedido? {
            val id = m.campo("id").comoTexto() ?: return null
            val url = m.campo("url").comoTexto() ?: return null
            // Hasta la 0.7.1 había más orígenes (Internet Archive, Jamendo, red de casa): esas descargas viejas ya no se pueden seguir.
            val origen = Origen.entries.firstOrNull { it.name == m.campo("origen").comoTexto() } ?: return null
            return Pedido(
                id = id,
                titulo = m.campo("titulo").comoTexto().orEmpty(),
                artista = m.campo("artista").comoTexto().orEmpty(),
                url = url,
                mime = m.campo("mime").comoTexto() ?: "audio/mpeg",
                tamano = m.campo("tamano").comoLong() ?: -1L,
                nombreArchivo = m.campo("nombre").comoTexto().orEmpty(),
                origen = origen,
                cabeceras = (m.campo("cabeceras") as? Map<*, *>)?.entries?.associate { (k, v) -> k.toString() to v.comoTexto().orEmpty() }.orEmpty(),
            )
        }
    }
}

/** Lo que cada descarga necesita para volver a empezar; WorkManager solo guarda el id. Las ya terminadas quedan anotadas para marcar «Ya la tienes». */
class AlmacenPedidos(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("descargas", Context.MODE_PRIVATE)

    @Synchronized fun guardar(p: Pedido) = prefs.edit().putString("p:${p.id}", Json.escribir(p.aMapa())).apply()
    @Synchronized fun leer(id: String): Pedido? = prefs.getString("p:$id", null)?.let { runCatching { Pedido.deMapa(Json.leer(it)) }.getOrNull() }
    @Synchronized fun ids(): Set<String> = prefs.all.keys.filter { it.startsWith("p:") }.map { it.removePrefix("p:") }.toSet()
    @Synchronized fun borrar(id: String) = prefs.edit().remove("p:$id").apply()

    @Synchronized fun marcarHecha(id: String, songId: Long) = prefs.edit().putStringSet("hechas", hechas() + id).putLong("h:$id", songId).apply()
    fun cancionDe(id: String): Long? = prefs.getLong("h:$id", -1L).takeIf { it >= 0 }
    @Synchronized fun hechas(): Set<String> = prefs.getStringSet("hechas", emptySet()).orEmpty().toSet()
}
