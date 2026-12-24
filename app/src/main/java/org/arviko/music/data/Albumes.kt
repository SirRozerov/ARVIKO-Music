package org.arviko.music.data

const val SIN_ALBUM = "Sin álbum"

class Album(val nombre: String, val canciones: List<Song>) {
    val ids: Set<Long> = canciones.mapTo(HashSet()) { it.id }
    val artista: String = canciones.distinctBy { claveDeArtista(it.artist) }.singleOrNull()?.artist ?: "Varios artistas"
    val clave: String get() = "$nombre#${canciones.minOf { it.id }}"
}

private val INVITADOS = Regex("\\s*[,;/&]\\s*|\\s+(?:feat|ft)\\.?\\s+", RegexOption.IGNORE_CASE)

// Títulos que usa casi cualquier artista: si coinciden, lo normal es que sean discos distintos.
private val TITULO_DE_TODOS = Regex(
    "(?:(?:mis|sus|los|las|the|todos sus|todos los) )?(?:(?:\\d+ )?(?:grandes|mejores|nuevos|super) exitos|exitos|(?:greatest|super) hits|hits|(?:the )?(?:very )?best(?: of)?|lo mejor|en vivo|en directo|en concierto|live|in concert|(?:mtv )?unplugged|acustico|acoustic|antologia|anthology|coleccion|collection|singles?|sencillos?|demos?|album|unknown|desconocido)(?: (?:vol(?:umen)?\\.? ?)?\\d+)?",
)

/**
 * Dos «Grandes éxitos» de artistas distintos son dos álbumes; un recopilatorio con muchos artistas o un disco repartido en varias carpetas, uno.
 * El número de álbum de Android no basta: junta todo lo que se llame igual dentro de una misma carpeta.
 */
fun albumesDe(songs: List<Song>): List<Album> = songs.groupBy { it.album.ifBlank { SIN_ALBUM } }
    .flatMap { (nombre, suyas) -> if (nombre == SIN_ALBUM) listOf(Album(nombre, suyas)) else separar(nombre, suyas).map { Album(nombre, it) } }
    .sortedWith(compareBy({ it.nombre.lowercase() }, { it.artista.lowercase() }))

private fun separar(nombre: String, songs: List<Song>): List<List<Song>> {
    class Grupo(val senas: MutableSet<Any>, val canciones: MutableList<Song>)
    val grupos = mutableListOf<Grupo>()
    val sueltos = songs.groupBy { it.albumId }.filterValues { sonVarios(nombre, it) }.keys
    songs.groupBy { senasDe(it, it.albumId !in sueltos) }.forEach { (senas, iguales) ->
        val tocan = grupos.filter { g -> senas.any { it in g.senas } }
        val g = tocan.firstOrNull() ?: Grupo(mutableSetOf(), mutableListOf()).also { grupos += it }
        tocan.drop(1).forEach { g.senas.addAll(it.senas); g.canciones.addAll(it.canciones); grupos -= it }
        g.senas.addAll(senas); g.canciones.addAll(iguales)
    }
    if (grupos.size == 1) return listOf(songs)
    return grupos.map { g -> val ids = g.canciones.mapTo(HashSet()) { it.id }; songs.filter { it.id in ids } }
}

private fun sonVarios(nombre: String, mismoNumero: List<Song>): Boolean {
    val porArtista = mismoNumero.groupBy(::principal)
    if (porArtista.size < 2) return false
    if (TITULO_DE_TODOS.matches(sinTildes(nombre))) return true
    // Dos artistas con su propia pista 1 no caben en un disco. A un recopilatorio de dos discos también le pasa, pero trae casi una canción por artista.
    if (mismoNumero.size < porArtista.size * 2) return false
    return porArtista.values.flatMap { suyas -> suyas.map { it.pista }.filter { it > 0 }.distinct() }.let { it.size != it.distinct().size }
}

private fun sinTildes(t: String) = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().trim()

private fun principal(s: Song) = claveDeArtista(s.artist.split(INVITADOS, 2).first())

private fun senasDe(s: Song, conNumero: Boolean): Set<Any> = setOfNotNull(
    s.albumId.takeIf { conNumero && it != 0L },
    principal(s).takeUnless { it.isBlank() || it == "artista desconocido" || it == "varios artistas" || it == "various artists" },
).ifEmpty { setOf("sin señas") }
