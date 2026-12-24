package org.arviko.music.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

data class Linea(val ms: Long, val texto: String)
sealed interface LetraPedida
data class Letra(val lineas: List<Linea>, val sincronizada: Boolean) : LetraPedida
data object NoHayLetra : LetraPedida
data object SinRespuestaDeLetras : LetraPedida

object Letras {
    /** Sube cada vez que la persona cambia una letra a mano, para que el reproductor vuelva a leerla. */
    val cambios = kotlinx.coroutines.flow.MutableStateFlow(0)

    private val marca = Regex("""\[(\d+):(\d+)(?:[.:](\d+))?]""")

    // Una misma línea puede llevar varias marcas («[00:10][00:50]Estribillo»): se canta en cada una.
    fun parsear(lrc: String): List<Linea> = lrc.lines().flatMap { l ->
        val marcas = ArrayList<kotlin.text.MatchResult>()
        var fin = 0
        while (true) {
            val m = marca.find(l, fin)?.takeIf { l.substring(fin, it.range.first).isBlank() } ?: break
            marcas += m
            fin = m.range.last + 1
        }
        val texto = l.substring(fin).trim()
        marcas.map { m ->
            val frac = m.groupValues[3]
            Linea(m.groupValues[1].toLong() * 60_000 + m.groupValues[2].toLong() * 1000 + (if (frac.isEmpty()) 0 else (frac + "00").take(3).toLong()), texto)
        }
    }.sortedBy { it.ms }

    fun indiceActual(lineas: List<Linea>, posMs: Long): Int = lineas.indexOfLast { it.ms <= posMs }

    /** Si en este momento alguien canta. La letra solo dice cuándo empieza cada línea: si la siguiente tarda mucho, se calcula cuánto dura por lo larga que es. */
    fun seCanta(lineas: List<Linea>, posMs: Long): Boolean {
        val i = indiceActual(lineas, posMs)
        val texto = lineas.getOrNull(i)?.texto?.trim() ?: return false
        if (texto.none(Char::isLetterOrDigit) || SIN_VOZ.matches(texto)) return false
        val dura = (1_500L + texto.length * 110L).coerceIn(3_000L, 9_000L)
        val sigue = lineas.getOrNull(i + 1)?.ms ?: return posMs - lineas[i].ms < dura
        return sigue - lineas[i].ms < dura + 3_000L || posMs - lineas[i].ms < dura
    }

    private val SIN_VOZ = Regex("""[\[(*♪ ]*(instrumental|m[uú]sica|music|solo|intro|outro|interludio|interlude|break)\b[^a-zñ]*""", RegexOption.IGNORE_CASE)

    private fun interpretar(json: JSONObject): Letra? {
        val synced = json.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        if (synced != null) return Letra(parsear(synced), true)
        val plain = json.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" } ?: return null
        return Letra(plain.lines().map { Linea(0, it) }, false)
    }

    /** La letra guardada tal como se puede editar, con sus marcas de tiempo si las tiene; vacía si no hay. */
    fun texto(context: Context, songId: Long): String {
        val json = guardada(File(context.filesDir, "letras/$songId.json")) ?: return ""
        return listOf("syncedLyrics", "plainLyrics").map { json.optString(it) }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
    }

    fun guardar(context: Context, songId: Long, texto: String) {
        val dir = File(context.filesDir, "letras").apply { mkdirs() }
        val cache = File(dir, "$songId.json")
        val nada = File(dir, "$songId.nada")
        if (texto.isBlank()) { cache.delete(); nada.writeText(QUITADA) }
        else { cache.writeText(JSONObject().put(if (parsear(texto).isNotEmpty()) "syncedLyrics" else "plainLyrics", texto.trim()).toString()); nada.delete() }
        cambios.value++
    }

    private const val QUITADA = "quitada"
    private const val NO_EXISTE = "2"
    private val reintentoSinLetra = 30L * 86_400_000L

    // Las marcas «1» son de cuando solo se buscaba con el álbum y la duración exactos: hay que volver a mirar.
    private fun yaSeMiro(nada: File) = runCatching {
        when (nada.readText()) { QUITADA -> true; NO_EXISTE -> System.currentTimeMillis() - nada.lastModified() < reintentoSinLetra; else -> false }
    }.getOrDefault(false)

    internal var buscador = BuscaLetra(BuscaLetra::porInternet)

    /** Búsqueda automática: sin red si ya está guardada o ya se vio que no existe; nunca da errores. */
    suspend fun alPonerCancion(context: Context, song: Song, permitirRed: Boolean): Letra? = withContext(Dispatchers.IO) {
        // Una nota de voz se llama con fecha o con nombres de personas: eso no sale a internet si nadie lo pidió.
        if (Abiertas.es(song.id) && claveDeArtista(song.artist) == "artista desconocido") return@withContext sueltas.get(song.id) as? Letra
        if (song.sinGuardar) return@withContext (if (permitirRed) deTelegram(song) else sueltas.get(song.id)) as? Letra
        val dir = File(context.filesDir, "letras").apply { mkdirs() }
        val cache = File(dir, "${song.id}.json")
        val nada = File(dir, "${song.id}.nada")
        guardada(cache)?.let { return@withContext interpretar(it) }
        if (yaSeMiro(nada)) return@withContext null
        if (!permitirRed) return@withContext null
        traer(song, cache, nada) as? Letra
    }

    private fun traer(song: Song, cache: File, nada: File): LetraPedida = when (val r = buscador.buscar(song)) {
        BuscaLetra.Hallazgo.SinRespuesta -> SinRespuestaDeLetras
        BuscaLetra.Hallazgo.No -> { runCatching { nada.writeText(NO_EXISTE) }; NoHayLetra }
        is BuscaLetra.Hallazgo.Si -> { runCatching { cache.writeText(r.json.toString()); nada.delete() }; interpretar(r.json) ?: NoHayLetra }
    }

    /** Desde el botón Letra: la persona lo pidió, así que se intenta aunque antes no hubiera. */
    suspend fun cargar(context: Context, song: Song): LetraPedida = withContext(Dispatchers.IO) {
        if (song.sinGuardar) return@withContext deTelegram(song)
        val dir = File(context.filesDir, "letras").apply { mkdirs() }
        val cache = File(dir, "${song.id}.json")
        guardada(cache)?.let(::interpretar) ?: traer(song, cache, File(dir, "${song.id}.nada"))
    }

    // La letra de una canción que no está guardada solo se recuerda mientras la app sigue abierta.
    private val sueltas = android.util.LruCache<Long, LetraPedida>(30)

    private fun deTelegram(song: Song): LetraPedida = sueltas.get(song.id) ?: when (val r = buscador.buscar(song)) {
        BuscaLetra.Hallazgo.SinRespuesta -> SinRespuestaDeLetras
        BuscaLetra.Hallazgo.No -> NoHayLetra.also { sueltas.put(song.id, it) }
        is BuscaLetra.Hallazgo.Si -> (interpretar(r.json) ?: NoHayLetra).also { sueltas.put(song.id, it) }
    }

    // Un archivo a medio escribir (teléfono apagado de golpe, sin espacio) se tira y se vuelve a pedir.
    private fun guardada(cache: File): JSONObject? =
        if (!cache.exists()) null else runCatching { JSONObject(cache.readText()) }.getOrElse { cache.delete(); null }
}
