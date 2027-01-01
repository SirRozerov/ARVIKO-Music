package org.arviko.music.data

import org.arviko.music.acerca.Artista
import org.arviko.music.acerca.Muestra
import org.arviko.music.acerca.ArtistasRecomendados
import android.content.Context

/**
 * Canciones de muestra de un artista recomendado, guardadas en la web de ARVIKO con su permiso. Nunca entran en la biblioteca:
 * llevan números negativos propios, lejos de los de Telegram y de los de [Abiertas].
 */
object Muestras {
    private const val DESDE = -500_000_000_000L
    private const val HASTA = -999_999_999_999L
    private val canciones = java.util.concurrent.ConcurrentHashMap<Long, Song>()
    private val numeros = HashMap<String, Long>()

    fun es(id: Long) = id in HASTA..DESDE
    fun cancion(id: Long): Song? = canciones[id]

    fun de(context: Context, a: Artista): List<Song> {
        val foto = ArtistasRecomendados.archivoDe(context, a)?.takeIf { it.exists() }?.path
        return a.muestras.map { poner(it, a.nombre, foto) }
    }

    @Synchronized internal fun poner(m: Muestra, artista: String, foto: String?): Song {
        val id = numeros.getOrPut(m.url) { DESDE - numeros.size }
        return Song(id, m.titulo, artista, "", 0, 0, path = m.url, coverPath = foto).also { canciones[id] = it }
    }
}
