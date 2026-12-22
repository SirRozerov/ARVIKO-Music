package org.arviko.music.descargas

import java.io.IOException

class ErrorRed(mensaje: String) : IOException(mensaje)

fun mimeDeNombre(nombre: String) = when (nombre.substringAfterLast('.', "").lowercase()) {
    "m4a", "aac" -> "audio/mp4"
    "ogg", "opus" -> "audio/ogg"
    "flac" -> "audio/flac"
    "wav" -> "audio/wav"
    else -> "audio/mpeg"
}

object RedLocal {
    fun esDeCasa(host: String): Boolean {
        val h = host.lowercase().trim('[', ']')
        if (h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home") || !h.contains('.') && !h.contains(':')) return true
        if (h.contains(':')) return h.startsWith("fe80:") || h.startsWith("fd") || h.startsWith("fc") || h == "::1"
        // Los cuatro trozos deben ser números: «192.168.1.1.nip.io» es un servidor de internet que se hace pasar por uno de casa.
        val partes = h.split('.').map { it.toIntOrNull()?.takeIf { n -> n in 0..255 } ?: return false }
        if (partes.size != 4) return false
        return partes[0] == 10 || partes[0] == 192 && partes[1] == 168 || partes[0] == 172 && partes[1] in 16..31 || partes[0] == 127
    }
}
