package org.arviko.music.data

private fun limpio(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

/** Mismo título y artista con duración casi igual (3 s de margen). */
fun buscarRepetidas(songs: List<Song>): List<List<Song>> =
    songs.groupBy { limpio(it.title) + "|" + limpio(it.artist) }.values
        .flatMap { grupo ->
            val sorted = grupo.sortedBy { it.durationMs }
            val partes = ArrayList<MutableList<Song>>()
            sorted.forEach { s -> val p = partes.lastOrNull(); if (p != null && s.durationMs - p.last().durationMs <= 3000) p += s else partes += mutableListOf(s) }
            partes.filter { it.size > 1 }
        }
        .sortedBy { it.first().title.lowercase() }
