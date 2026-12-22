package org.arviko.music.player

import android.content.Context
import org.arviko.music.data.AUDIO_LARGO_MS

/** Por dónde iba cada audio largo. Los primeros y los últimos 30 segundos no cuentan: ahí se empieza de nuevo. */
class Posiciones(context: Context) {
    private val prefs = context.getSharedPreferences("posiciones", Context.MODE_PRIVATE)

    fun de(id: String, duracionMs: Long): Long = prefs.getLong(id, 0L).takeIf { queVale(it, duracionMs) } ?: 0L

    fun anotar(id: String, posicionMs: Long, duracionMs: Long) {
        // Los números negativos son canciones de Telegram sin guardar, y cambian cada vez que se abre la app.
        if (duracionMs < AUDIO_LARGO_MS || id.startsWith("-")) return
        if (queVale(posicionMs, duracionMs)) prefs.edit().putLong(id, posicionMs).apply() else olvidar(id)
    }

    fun olvidar(id: String) { if (prefs.contains(id)) prefs.edit().remove(id).apply() }

    companion object {
        private const val BORDE_MS = 30_000L
        fun queVale(posicionMs: Long, duracionMs: Long) = duracionMs >= AUDIO_LARGO_MS && posicionMs in BORDE_MS..(duracionMs - BORDE_MS)
    }
}
