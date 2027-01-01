package org.arviko.music.player

/** Avisa una vez por escucha cuando una canción ya sonó [hacenFalta] ms de verdad. En pausa no suma, y repetirla sola no cuenta otra vez. */
internal class OidaDeVerdad(private val hacenFalta: Long = 5_000, private val alOirse: (Long) -> Unit) {
    private var id: Long? = null
    private var sumado = 0L
    private var desde = -1L
    private var contada = false

    /** Devuelve los ms que faltan para volver a mirar, o null si no hay nada que esperar. */
    fun cambio(ahora: Long, cancion: Long?, suena: Boolean): Long? {
        if (desde >= 0) sumado += ahora - desde
        id?.let { if (!contada && sumado >= hacenFalta) { contada = true; alOirse(it) } }
        if (cancion != id) { id = cancion; sumado = 0; contada = false }
        desde = if (suena) ahora else -1
        return if (suena && cancion != null && !contada) hacenFalta - sumado else null
    }
}
