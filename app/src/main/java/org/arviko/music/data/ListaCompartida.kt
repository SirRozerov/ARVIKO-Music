package org.arviko.music.data

import java.io.ByteArrayOutputStream
import java.text.Normalizer
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater

data class CancionDeLista(val titulo: String, val artista: String)
data class ListaCompartida(val nombre: String, val canciones: List<CancionDeLista>)

private val MARCAS = Regex("\\p{M}+")
private val SIGNOS = Regex("[^\\p{L}\\p{N}]+")

internal fun nombreLimpio(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARCAS, "").lowercase().replace(SIGNOS, " ").trim()

/** Los nombres viajan dentro del propio enlace, después de «#»: esa parte nunca llega a ningún servidor. */
object EnlaceLista {
    private const val FORMATO = '1'
    private const val MAX_TEXTO = 128 * 1024
    private const val MAX_CANCIONES = 1000

    /** El enlace con todas las canciones que caben en [maxBytes], y cuántas son. */
    fun escribir(base: String, lista: ListaCompartida, maxBytes: Int): Pair<String, Int> {
        var bien = 0; var mal = lista.canciones.size + 1
        while (mal - bien > 1) { val n = (bien + mal) / 2; if (enlace(base, lista, n).length <= maxBytes) bien = n else mal = n }
        return enlace(base, lista, bien) to bien
    }

    private fun enlace(base: String, l: ListaCompartida, n: Int): String {
        fun limpio(t: String) = t.replace(Regex("\\s+"), " ").trim().take(80)
        val texto = (listOf(limpio(l.nombre)) + l.canciones.take(n).map { limpio(it.titulo) + "\t" + limpio(it.artista) }).joinToString("\n")
        return "$base#$FORMATO" + Base64.getUrlEncoder().withoutPadding().encodeToString(apretar(texto.toByteArray()))
    }

    fun leer(enlace: String): ListaCompartida? = runCatching {
        val datos = enlace.substringAfter('#', "")
        if (datos.firstOrNull() != FORMATO) return null
        val lineas = soltar(Base64.getUrlDecoder().decode(datos.drop(1))).toString(Charsets.UTF_8).split('\n')
        val canciones = lineas.drop(1).take(MAX_CANCIONES).mapNotNull { f ->
            val titulo = f.substringBefore('\t').trim().take(200)
            if (titulo.isEmpty()) null else CancionDeLista(titulo, f.substringAfter('\t', "").trim().take(200))
        }
        if (canciones.isEmpty()) null else ListaCompartida(lineas[0].trim().take(80).ifBlank { "Lista compartida" }, canciones)
    }.getOrNull()

    /** El enlace dentro de un mensaje con más texto. */
    fun buscar(mensaje: String): ListaCompartida? = Regex("\\S*#$FORMATO[\\w-]+").findAll(mensaje).firstNotNullOfOrNull { leer(it.value) }

    private fun apretar(b: ByteArray): ByteArray {
        val d = Deflater(9, true); val r = ByteArrayOutputStream(); val trozo = ByteArray(4096)
        try { d.setInput(b); d.finish(); while (!d.finished()) r.write(trozo, 0, d.deflate(trozo)) } finally { d.end() }
        return r.toByteArray()
    }

    private fun soltar(b: ByteArray): ByteArray {
        val i = Inflater(true); val r = ByteArrayOutputStream(); val trozo = ByteArray(4096)
        try {
            i.setInput(b)
            while (!i.finished()) {
                val n = i.inflate(trozo)
                if (n == 0 && (i.needsInput() || i.needsDictionary())) error("Enlace incompleto")
                r.write(trozo, 0, n)
                if (r.size() > MAX_TEXTO) error("Lista demasiado grande")
            }
        } finally { i.end() }
        return r.toByteArray()
    }
}

/** La canción de este teléfono que corresponde a cada una de la lista, o null si no está. */
fun buscarEnBiblioteca(lista: ListaCompartida, songs: List<Song>): List<Song?> {
    val porTitulo = songs.groupBy { nombreLimpio(it.title) }
    return lista.canciones.map { c ->
        val artista = nombreLimpio(c.artista)
        val iguales = porTitulo[nombreLimpio(c.titulo)].orEmpty()
        iguales.firstOrNull { nombreLimpio(it.artist) == artista }
            ?: iguales.firstOrNull { s -> nombreLimpio(s.artist).let { a -> a.isNotEmpty() && artista.isNotEmpty() && (" $a " in " $artista " || " $artista " in " $a ") } }
    }
}
