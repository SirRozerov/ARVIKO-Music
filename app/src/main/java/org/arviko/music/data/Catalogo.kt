package org.arviko.music.data

import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

private val MARCAS = Regex("\\p{M}+")

/** En minúsculas y sin tildes, para comparar lo que se escribe con lo que hay. */
fun sinTildes(t: String): String = (if (t.all { it.code < 128 }) t else Normalizer.normalize(t, Normalizer.Form.NFD).replace(MARCAS, "")).lowercase()

class Hallazgos(val pistas: List<Song> = emptyList(), val artistas: List<Artista> = emptyList(), val albumes: List<Album> = emptyList())

/**
 * Lo que se saca de la lista entera de canciones, hecho una sola vez por lista.
 * [Library] lo prepara por detrás en cuanto hay canciones: con miles de ellas, hacerlo al abrir una pestaña o en cada letra que se busca se nota.
 */
class Catalogo private constructor(val canciones: List<Song>) {
    val artistas: List<Artista> by lazy { artistasDe(canciones) }
    val albumes: List<Album> by lazy { albumesDe(canciones) }
    val carpetas: List<Pair<String, List<Song>>> by lazy { canciones.groupBy { it.path.substringBeforeLast('/', "") }.toList().alfabetico { it.first } }

    private val ordenes = ConcurrentHashMap<OrdenPistas, List<Song>>()
    fun enOrden(orden: OrdenPistas): List<Song> = ordenes.computeIfAbsent(orden) { canciones.enOrden(it) }

    // El salto de línea separa los campos: nadie lo escribe al buscar, así que una frase no se encuentra a caballo entre dos.
    private val textos by lazy { canciones.map { sinTildes("${it.title}\n${it.artist}\n${it.album}") } }
    private val nombresDeArtistas by lazy { artistas.map { sinTildes(it.nombre) } }
    private val nombresDeAlbumes by lazy { albumes.map { sinTildes(it.nombre) } }

    /** Primero las que empiezan así, luego las que tienen una palabra que empieza así, y al final el resto. Con varias palabras vale que estén todas, aunque sea una en el título y otra en el artista. */
    fun pistas(busca: String): List<Song> {
        val q = sinTildes(busca.trim())
        if (q.isEmpty()) return emptyList()
        val palabras = q.split(' ').filter { it.isNotEmpty() }
        val puestas = Array(4) { ArrayList<Song>() }
        canciones.forEachIndexed { i, s ->
            val t = textos[i]
            when {
                q in t -> puestas[cercania(t, q)] += s
                palabras.size > 1 && palabras.all { it in t } -> puestas[3] += s
            }
        }
        return puestas.flatMap { it }
    }

    fun buscar(busca: String): Hallazgos {
        val q = sinTildes(busca.trim())
        if (q.isEmpty()) return Hallazgos()
        return Hallazgos(pistas(q), cercanos(artistas, nombresDeArtistas, q), cercanos(albumes, nombresDeAlbumes, q))
    }

    /** Las que contienen lo escrito, en el orden pedido. */
    fun enOrden(orden: OrdenPistas, busca: String): List<Song> {
        if (busca.isBlank()) return enOrden(orden)
        val ids = pistas(busca).mapTo(HashSet()) { it.id }
        return enOrden(orden).filter { it.id in ids }
    }

    internal fun preparar(orden: OrdenPistas) { enOrden(orden); artistas; albumes; carpetas; textos; nombresDeArtistas; nombresDeAlbumes }

    companion object {
        @Volatile private var actual = Catalogo(emptyList())

        fun de(songs: List<Song>): Catalogo = actual.takeIf { it.canciones === songs } ?: synchronized(this) {
            actual.takeIf { it.canciones === songs } ?: Catalogo(songs).also { actual = it }
        }
    }
}

private fun cercania(t: String, q: String) = if (t.startsWith(q)) 0 else if (empiezaPalabra(t, q)) 1 else 2

private fun <T> cercanos(cosas: List<T>, nombres: List<String>, q: String): List<T> =
    cosas.indices.filter { q in nombres[it] }.sortedBy { cercania(nombres[it], q) }.map(cosas::get)

private fun empiezaPalabra(t: String, q: String): Boolean {
    var i = t.indexOf(q)
    while (i >= 0) { if (i == 0 || !t[i - 1].isLetterOrDigit()) return true; i = t.indexOf(q, i + 1) }
    return false
}
