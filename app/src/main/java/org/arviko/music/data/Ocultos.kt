package org.arviko.music.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.arviko.music.descargas.Json
import org.arviko.music.descargas.comoLong
import org.arviko.music.descargas.comoTexto

private const val MARGEN_MS = 1_000L

private fun archivoDe(ruta: String) = ruta.substringAfterLast('/').lowercase()

/** La carpeta como la da Android, con la barra al final; null si solo se sabe el nombre del archivo, como en Android 8 y 9. */
fun carpetaDe(ruta: String): String? = if ('/' in ruta) ruta.substringBeforeLast('/') + "/" else null

fun nombreDeCarpeta(ruta: String) = ruta.trimEnd('/').substringAfterLast('/').ifBlank { "Raíz" }

/** El título, el artista y el álbum son los del archivo, no los que puso la persona: sirven para reconocerla. */
data class CancionOculta(val id: Long, val ruta: String, val titulo: String, val artista: String, val album: String, val duracionMs: Long) {
    constructor(s: Song) : this(s.id, s.path, s.title, s.artist, s.album, s.durationMs)

    private val rutaEntera get() = '/' in ruta
    private fun duraCasiIgual(s: Song) = kotlin.math.abs(s.durationMs - duracionMs) <= MARGEN_MS

    /** Con el mismo número no basta: si Android rehace su lista de música, ese número puede acabar en otra canción. */
    internal fun sigueSiendo(s: Song) =
        (rutaEntera && s.path.equals(ruta, ignoreCase = true)) ||
            (duracionMs > 0 && s.durationMs == duracionMs) ||
            (archivoDe(s.path) == archivoDe(ruta) && duraCasiIgual(s) && s.album == album)

    /** Con otro número. En Android 8 y 9 la ruta es solo «Inst.ogg», y puede haber muchas: se pide que coincida también lo demás. */
    internal fun podriaSer(s: Song) = duraCasiIgual(s) &&
        if (rutaEntera) s.path.equals(ruta, ignoreCase = true) else archivoDe(s.path) == archivoDe(ruta) && s.title == titulo && s.artist == artista && s.album == album
}

/** Si dos canciones del teléfono encajan igual de bien con una sola oculta, no se esconde ninguna. */
fun encontrarOcultas(ocultas: Collection<CancionOculta>, songs: List<Song>): Map<CancionOculta, Song> {
    if (ocultas.isEmpty()) return emptyMap()
    val porId = songs.associateBy { it.id }
    val halladas = LinkedHashMap<CancionOculta, Song>()
    val sueltas = ocultas.filter { o -> porId[o.id]?.takeIf(o::sigueSiendo)?.let { halladas[o] = it } == null }
    if (sueltas.isEmpty()) return halladas
    val tomadas = halladas.values.mapTo(HashSet()) { it.id }
    val porArchivo = songs.groupBy { archivoDe(it.path) }
    sueltas.groupBy { o -> porArchivo[archivoDe(o.ruta)].orEmpty().filter { it.id !in tomadas && o.podriaSer(it) } }
        .forEach { (candidatas, suyas) -> if (suyas.size >= candidatas.size) suyas.zip(candidatas).forEach { (o, s) -> halladas[o] = s } }
    return halladas
}

/**
 * [enteras] se ocultan con todo lo que tienen dentro. [sueltas] son las que se ocultaron hasta la 0.13, cuando las subcarpetas seguían saliendo:
 * se quedan así, para que al actualizar no desaparezca música que la persona no escondió.
 */
data class CarpetasOcultas(val enteras: Set<String> = emptySet(), val sueltas: Set<String> = emptySet()) {
    val todas: List<String> get() = (enteras + sueltas).toList().alfabetico { it }

    fun madreDe(carpeta: String): String? = enteras.filter { it != carpeta && carpeta.startsWith(it) }.minByOrNull { it.length }
    fun oculta(carpeta: String): Boolean = carpeta in sueltas || carpeta in enteras || madreDe(carpeta) != null
    fun tapa(s: Song): Boolean = carpetaDe(s.path)?.let(::oculta) == true
}

data class LoOculto(val canciones: List<CancionOculta> = emptyList(), val carpetas: CarpetasOcultas = CarpetasOcultas()) {
    val vacio get() = canciones.isEmpty() && carpetas.todas.isEmpty()
}

data class OpcionDeCarpeta(val ruta: String, val canciones: Int, val carpetas: Int)

/** La carpeta y las de más arriba que esconderían algo más: un juego reparte sus sonidos en decenas de carpetas dentro de la suya. */
fun opcionesDeOcultar(carpeta: String, songs: List<Song>): List<OpcionDeCarpeta> {
    val cuantas = songs.mapNotNull { carpetaDe(it.path) }.groupingBy { it }.eachCount()
    val opciones = ArrayList<OpcionDeCarpeta>()
    var ruta = carpeta
    while (true) {
        val dentro = cuantas.filterKeys { it.startsWith(ruta) }
        val opcion = OpcionDeCarpeta(ruta, dentro.values.sum(), dentro.size)
        if (opciones.isEmpty() || opcion.canciones > opciones.last().canciones) opciones += opcion
        ruta = ruta.trimEnd('/').substringBeforeLast('/', "").ifEmpty { return opciones } + "/"
    }
}

data class CarpetaDelTelefono(val ruta: String, val canciones: Int, val oculta: Boolean, val madre: String?)

/** Las que tienen música y también las ocultas que solo tienen otras carpetas dentro: si no salieran, no se podrían volver a mostrar. */
fun carpetasParaElegir(conMusica: List<Pair<String, Int>>, ocultas: CarpetasOcultas): List<CarpetaDelTelefono> {
    val cuantas = conMusica.toMap()
    return (cuantas.keys + ocultas.todas).toList().alfabetico { it }.map { ruta ->
        CarpetaDelTelefono(ruta, cuantas[ruta] ?: cuantas.filterKeys { it.startsWith(ruta) }.values.sum(), ocultas.oculta(ruta), ocultas.madreDe(ruta))
    }
}

/** Solo apunta qué no enseñar: los archivos del teléfono no se tocan nunca. */
object Ocultos {
    private lateinit var prefs: SharedPreferences
    private val _estado = MutableStateFlow(LoOculto())
    val estado: StateFlow<LoOculto> = _estado

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        fun carpetas(clave: String) = prefs.getStringSet(clave, emptySet()).orEmpty().toSet()
        _estado.value = LoOculto(leerCanciones(prefs.getString("cancionesOcultas", null)), CarpetasOcultas(carpetas("carpetasOcultas"), carpetas("excluded")))
    }

    @Synchronized private fun cambiar(hacer: (LoOculto) -> LoOculto) {
        val antes = _estado.value
        val nuevo = hacer(antes)
        if (nuevo == antes) return
        _estado.value = nuevo
        prefs.edit().putString("cancionesOcultas", escribirCanciones(nuevo.canciones)).putStringSet("carpetasOcultas", nuevo.carpetas.enteras).putStringSet("excluded", nuevo.carpetas.sueltas).apply()
    }

    fun ocultar(canciones: List<CancionOculta>) = cambiar { e -> e.copy(canciones = (e.canciones + canciones).distinct()) }
    fun mostrar(canciones: Collection<CancionOculta>) = canciones.mapTo(HashSet()) { it.id to it.ruta }.let { fuera -> cambiar { e -> e.copy(canciones = e.canciones.filter { (it.id to it.ruta) !in fuera }) } }
    fun ocultarCarpeta(ruta: String) = cambiar { e -> e.copy(carpetas = e.carpetas.copy(enteras = e.carpetas.enteras + ruta)) }
    fun mostrarCarpeta(ruta: String) = cambiar { e -> e.copy(carpetas = CarpetasOcultas(e.carpetas.enteras - ruta, e.carpetas.sueltas - ruta)) }
    fun poner(todo: LoOculto) = cambiar { todo }

    /** Android cambió el número o el sitio de alguna: se apunta el nuevo para seguir reconociéndola. */
    internal fun ponerAlDia(halladas: Map<CancionOculta, Song>) {
        val nuevas = halladas.filter { (o, s) -> o.id != s.id || o.ruta != s.path }
        if (nuevas.isNotEmpty()) cambiar { e -> e.copy(canciones = e.canciones.map { o -> nuevas[o]?.let(::CancionOculta) ?: o }.distinct()) }
    }

    private fun escribirCanciones(l: List<CancionOculta>) = Json.escribir(l.map { listOf(it.id, it.ruta, it.titulo, it.artista, it.album, it.duracionMs) })

    private fun leerCanciones(texto: String?): List<CancionOculta> = (texto?.let { runCatching { Json.leer(it) }.getOrNull() } as? List<*>).orEmpty().mapNotNull { f ->
        (f as? List<*>)?.takeIf { it.size >= 6 }?.let { CancionOculta(it[0].comoLong() ?: return@mapNotNull null, it[1].comoTexto().orEmpty(), it[2].comoTexto().orEmpty(), it[3].comoTexto().orEmpty(), it[4].comoTexto().orEmpty(), it[5].comoLong() ?: 0) }
    }
}
