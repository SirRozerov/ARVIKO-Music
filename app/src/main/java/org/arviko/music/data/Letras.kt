package org.arviko.music.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

data class Linea(val ms: Long, val texto: String)
sealed interface LetraPedida
/** [lineas] ya lleva puesto el ajuste de la persona; [original] son los tiempos de antes de ajustar. */
data class Letra(val lineas: List<Linea>, val sincronizada: Boolean, val ajusteMs: Long = 0, val original: List<Linea> = lineas) : LetraPedida
data object NoHayLetra : LetraPedida
data object SinRespuestaDeLetras : LetraPedida

object Letras {
    /** Sube cada vez que la persona cambia una letra a mano, para que el reproductor vuelva a leerla. */
    val cambios = kotlinx.coroutines.flow.MutableStateFlow(0)

    private val marca = Regex("""\[(\d{1,4}):(\d{1,4})(?:[.:](\d{1,9}))?]""")

    // En el formato LRC, positivo quiere decir que la letra sale antes: al revés que [ajuste].
    private val adelanto = Regex("""^\s*\[offset:\s*([+-]?\d{1,7})\s*]""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))

    const val MAX_AJUSTE_MS = 10_000L

    // Una misma línea puede llevar varias marcas («[00:10][00:50]Estribillo»): se canta en cada una.
    fun parsear(lrc: String): List<Linea> = mover(marcadas(lrc), -adelantoDe(lrc))

    internal fun adelantoDe(lrc: String): Long = adelanto.find(lrc)?.groupValues?.get(1)?.toLong() ?: 0

    fun mover(lineas: List<Linea>, ms: Long): List<Linea> = if (ms == 0L) lineas else lineas.map { it.copy(ms = (it.ms + ms).coerceAtLeast(0)) }

    private fun marcadas(lrc: String): List<Linea> = lrc.lines().flatMap { l ->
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
        if (!tieneVoz(texto)) return false
        val dura = (1_500L + texto.length * 110L).coerceIn(3_000L, 9_000L)
        val sigue = lineas.getOrNull(i + 1)?.ms ?: return posMs - lineas[i].ms < dura
        return sigue - lineas[i].ms < dura + 3_000L || posMs - lineas[i].ms < dura
    }

    fun tieneVoz(texto: String) = texto.any(Char::isLetterOrDigit) && !SIN_VOZ.matches(texto.trim())

    private val SIN_VOZ = Regex("""[\[(*♪ ]*(instrumental|m[uú]sica|music|solo|intro|outro|interludio|interlude|break)\b[^a-zñ]*""", RegexOption.IGNORE_CASE)

    private fun interpretar(json: JSONObject): Letra? {
        val synced = json.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        if (synced != null) return parsear(synced).let { Letra(mover(it, ajusteDe(json)), true, ajusteDe(json), it) }
        val plain = json.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" } ?: return null
        return Letra(plain.lines().map { Linea(0, it) }, false)
    }

    /** La letra guardada tal como se puede editar, con sus marcas de tiempo si las tiene; vacía si no hay. */
    fun texto(context: Context, songId: Long): String {
        val json = guardada(File(context.filesDir, "letras/$songId.json")) ?: return ""
        return listOf("syncedLyrics", "plainLyrics").map { json.optString(it) }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
    }

    // El archivo puede venir de una copia de seguridad retocada.
    private fun ajusteDe(json: JSONObject) = json.optLong(AJUSTE).coerceIn(-MAX_AJUSTE_MS, MAX_AJUSTE_MS)

    /** Cuánto se retrasa la letra de esta canción, en milisegundos; en negativo, se adelanta. */
    fun ajuste(context: Context, songId: Long): Long = guardada(File(context.filesDir, "letras/$songId.json"))?.let(::ajusteDe) ?: 0

    /** Va en el mismo archivo que la letra, y así entra en la copia de seguridad. Dice si se pudo: sin una letra con tiempos guardada no hay qué mover. */
    @Synchronized fun ajustar(context: Context, songId: Long, ms: Long): Boolean {
        val cache = File(context.filesDir, "letras/$songId.json")
        val json = guardada(cache)?.takeIf { interpretar(it)?.sincronizada == true } ?: return false
        val nuevo = ms.coerceIn(-MAX_AJUSTE_MS, MAX_AJUSTE_MS)
        if (nuevo == 0L) json.remove(AJUSTE) else json.put(AJUSTE, nuevo)
        if (runCatching { escribir(cache, json) }.isFailure) return false
        cambios.value++
        return true
    }

    /** La misma letra puede haberse bajado ya en este teléfono: de la copia solo falta el ajuste. */
    internal fun sumarAjuste(mia: File, deLaCopia: File) {
        val a = guardada(mia) ?: return; val b = guardada(deLaCopia) ?: return
        if (ajusteDe(a) != 0L || ajusteDe(b) == 0L || a.optString("syncedLyrics") != b.optString("syncedLyrics")) return
        escribir(mia, a.put(AJUSTE, ajusteDe(b)))
    }

    // Corregir una palabra no debe perder el ajuste; otra letra con otros tiempos sí empieza de cero.
    private fun ajusteQueSigue(cache: File, texto: String): Long {
        val antes = guardada(cache) ?: return 0
        return if (parsear(antes.optString("syncedLyrics")).map { it.ms } == parsear(texto).map { it.ms }) ajusteDe(antes) else 0
    }

    /** Dice si se perdió el ajuste que tenía, porque los tiempos ya son otros. */
    @Synchronized fun guardar(context: Context, songId: Long, texto: String): Boolean {
        val habia = ajuste(context, songId)
        val dir = File(context.filesDir, "letras").apply { mkdirs() }
        val cache = File(dir, "$songId.json")
        val nada = File(dir, "$songId.nada")
        if (texto.isBlank()) { cache.delete(); nada.writeText(QUITADA) }
        else { escribir(cache, JSONObject().put(if (parsear(texto).isNotEmpty()) "syncedLyrics" else "plainLyrics", texto.trim()).apply { ajusteQueSigue(cache, texto).let { if (it != 0L) put(AJUSTE, it) } }); nada.delete() }
        cambios.value++
        return habia != 0L && ajuste(context, songId) == 0L
    }

    private const val AJUSTE = "ajusteMs"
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

    private fun traer(song: Song, cache: File, nada: File): LetraPedida {
        fun comoEsta() = listOf(cache.lastModified(), cache.length(), nada.lastModified())
        val antes = comoEsta()
        val hallazgo = buscador.buscar(song)
        // Buscar tarda segundos: si mientras tanto la persona puso o quitó la letra, manda lo suyo.
        return synchronized(this) {
            if (comoEsta() != antes) return@synchronized guardada(cache)?.let(::interpretar) ?: NoHayLetra
            when (hallazgo) {
                BuscaLetra.Hallazgo.SinRespuesta -> SinRespuestaDeLetras
                BuscaLetra.Hallazgo.No -> { runCatching { nada.writeText(NO_EXISTE) }; NoHayLetra }
                is BuscaLetra.Hallazgo.Si -> { runCatching { escribir(cache, hallazgo.json); nada.delete() }; interpretar(hallazgo.json) ?: NoHayLetra }
            }
        }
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

    // Aparte y luego en su sitio: sin espacio, escribir encima borraría la letra que ya había.
    private fun escribir(cache: File, json: JSONObject) {
        val nuevo = File(cache.path + ".nuevo")
        try { nuevo.writeText(json.toString()); if (!nuevo.renameTo(cache)) throw java.io.IOException("No se pudo guardar la letra") } catch (e: Exception) { nuevo.delete(); throw e }
    }

    // Un archivo a medio escribir (teléfono apagado de golpe, sin espacio) se tira y se vuelve a pedir.
    private fun guardada(cache: File): JSONObject? =
        if (!cache.exists()) null else runCatching { JSONObject(cache.readText()) }.getOrElse { cache.delete(); null }
}
