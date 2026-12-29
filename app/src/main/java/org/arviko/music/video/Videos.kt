package org.arviko.music.video

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

data class Video(
    val id: Long, val nombre: String, val duracionMs: Long, val fechaSeg: Long, val tamano: Long, val ancho: Int, val alto: Int,
    val carpeta: String = "", val externa: Uri? = null, val rotacion: Int = 0,
) {
    private val deLado get() = rotacion == 90 || rotacion == 270
    val anchoVisto: Int get() = if (deLado) alto else ancho
    val altoVisto: Int get() = if (deLado) ancho else alto
    val esReel: Boolean get() = anchoVisto > 0 && altoVisto > anchoVisto
    val titulo: String get() = if (EXTENSION_DE_VIDEO.containsMatchIn(nombre)) nombre.substringBeforeLast('.') else nombre
    val uri: Uri get() = externa ?: ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
    // Android reutiliza los números de los archivos borrados: el tamaño evita heredar lo de otro video.
    // Hay apps que no dicen ni nombre ni tamaño: con «Video» y 0 todos los suyos compartían la posición.
    val clave: String get() = if (externa == null) "$id:$tamano" else if (tamano > 0) "ext:$nombre:$tamano" else "ext:$externa"
}

private val EXTENSION_DE_VIDEO = Regex("[^.]\\.(mp4|m4v|mkv|webm|mov|avi|3gp|3g2|ts|mts|mpe?g|flv|wmv|ogv)$", RegexOption.IGNORE_CASE)

data class Avance(val posicion: Long, val duracion: Long, val terminado: Boolean, val cuando: Long = 0) {
    val arranque: Long get() = if (terminado || posicion < MINIMO_MS) 0 else posicion
    val visto: Float get() = when {
        terminado -> 1f
        duracion <= 0 || posicion < MINIMO_MS -> 0f
        else -> (posicion.toFloat() / duracion).coerceIn(0f, 1f)
    }
    val aMedias: Boolean get() = !terminado && visto > 0f
}

private const val MINIMO_MS = 5_000L

// Los créditos de una película larga duran minutos; en un video de un minuto, ese margen se lo comería entero.
fun avance(posicion: Long, duracion: Long, cuando: Long = 0) =
    Avance(posicion, duracion, duracion > 0 && duracion - posicion <= (duracion / 20).coerceIn(3_000, 180_000), cuando)

class Avances(context: Context) {
    private val prefs = context.getSharedPreferences("videos", Context.MODE_PRIVATE)

    fun de(v: Video): Avance? = prefs.getString(v.clave, null)?.split('|')?.let { p ->
        val posicion = p.getOrNull(0)?.toLongOrNull() ?: return null
        val duracion = p.getOrNull(1)?.toLongOrNull() ?: return null
        // La 0.11.0 guardaba por dónde iba cada reel: esas posiciones viejas no deben salir en «Seguir viendo».
        avance(posicion, duracion, p.getOrNull(2)?.toLongOrNull() ?: 0).takeIf { it.terminado || !v.esReel }
    }

    fun guardar(v: Video, posicion: Long, duracion: Long, cuando: Long = System.currentTimeMillis()) {
        // Asomarse unos segundos a un video ya visto no le quita la marca.
        if (duracion <= 0 || (posicion < MINIMO_MS && de(v)?.terminado == true)) return
        prefs.edit().putString(v.clave, "$posicion|$duracion|$cuando").apply()
    }

    fun marcar(videos: List<Video>, visto: Boolean) {
        val cambios = prefs.edit()
        videos.forEach { v ->
            val dura = v.duracionMs.coerceAtLeast(1)
            if (visto) cambios.putString(v.clave, "$dura|$dura|${System.currentTimeMillis()}") else cambios.remove(v.clave)
        }
        cambios.apply()
    }

    fun olvidar(videos: List<Video>) = prefs.edit().apply { videos.forEach { remove(it.clave) } }.apply()
}

enum class Orden(val nombre: String) { Fecha("Fecha"), Nombre("Nombre"), Tamano("Tamaño"), Duracion("Duración") }

/** Cada orden sale como se espera: lo nuevo, lo grande y lo largo primero; los nombres de la A a la Z. */
fun ordenar(videos: List<Video>, orden: Orden, alReves: Boolean = false): List<Video> {
    val letras = java.text.Collator.getInstance(java.util.Locale("es")).apply { strength = java.text.Collator.PRIMARY }
    val lista = when (orden) {
        Orden.Fecha -> videos.sortedWith(compareByDescending<Video> { it.fechaSeg }.thenByDescending { it.id })
        Orden.Nombre -> videos.sortedWith { a, b -> letras.compare(a.nombre, b.nombre) }
        Orden.Tamano -> videos.sortedByDescending { it.tamano }
        Orden.Duracion -> videos.sortedByDescending { it.duracionMs }
    }
    return if (alReves) lista.asReversed() else lista
}

private val ACENTOS = Regex("\\p{Mn}")
internal fun sinAcentos(t: String) = java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFD).replace(ACENTOS, "")

fun filtrar(videos: List<Video>, busqueda: String): List<Video> {
    val palabras = sinAcentos(busqueda).split(' ').filter { it.isNotBlank() }
    return if (palabras.isEmpty()) videos else videos.filter { v -> sinAcentos(v.nombre).let { n -> palabras.all { it in n } } }
}

/** Al buscar «14», el 14 va antes que el 140: con el teclado abierto a veces solo cabe un resultado. */
internal fun primeroElNumeroExacto(videos: List<Video>, busqueda: String): List<Video> {
    val exactas = sinAcentos(busqueda).split(' ').filter { it.isNotBlank() }
        .map { Regex((if (it.first().isDigit()) "(?<!\\d)0*" else "") + Regex.escape(it) + if (it.last().isDigit()) "(?!\\d)" else "") }
    return if (exactas.isEmpty()) videos else videos.sortedBy { v -> val n = sinAcentos(v.nombre); !exactas.all { it.containsMatchIn(n) } }
}

fun nombreDeCarpeta(carpeta: String): String = carpeta.trimEnd('/').substringAfterLast('/').ifBlank { "Memoria del teléfono" }

fun seguirViendo(videos: List<Video>, avances: Map<Long, Avance>, cuantos: Int = 10): List<Video> =
    videos.filter { avances[it.id]?.aMedias == true }.sortedByDescending { avances.getValue(it.id).cuando }.take(cuantos)

enum class Seccion(val nombre: String) { Todos("Todos"), Reels("Reels"), Carpetas("Carpetas") }

private const val POCOS_VIDEOS = 6

class GrupoDeVideos(val carpeta: String, val cuantos: Int, val recientes: List<Video>) { val nombre: String get() = nombreDeCarpeta(carpeta) }

private val PorReciente = compareByDescending<Video> { it.fechaSeg }.thenByDescending { it.id }

/** Los reels van siempre del más reciente al más antiguo, aunque los demás videos estén en otro orden. */
fun reelsDe(videos: List<Video>): List<Video> = videos.filter { it.esReel }.sortedWith(PorReciente)

/** Las carpetas, primero la que tiene el video más reciente. En cada una van solo los que enseña su cuadro. */
fun porCarpeta(videos: List<Video>): List<GrupoDeVideos> =
    videos.groupBy { it.carpeta }.map { (c, v) -> GrupoDeVideos(c, v.size, v.sortedWith(PorReciente).take(4)) }.sortedWith { a, b -> PorReciente.compare(a.recientes[0], b.recientes[0]) }

/** Lo que enseña «Todos»: con [carpetas] vacías, los videos van en [lista] debajo de la portada. */
class InicioDeVideos(val portada: Video?, val seguir: List<Video>, val reels: List<Video>, val carpetas: List<GrupoDeVideos>, val lista: List<Video>)

fun inicioDeVideos(ordenados: List<Video>, avances: Map<Long, Avance>): InicioDeVideos {
    val pendientes = seguirViendo(ordenados, avances, 11)
    val portada = pendientes.firstOrNull() ?: ordenados.filter { avances[it.id]?.terminado != true }.minWithOrNull(PorReciente) ?: ordenados.minWithOrNull(PorReciente)
    val grupos = porCarpeta(ordenados)
    val seguir = if (ordenados.size > POCOS_VIDEOS) pendientes.drop(1) else emptyList()
    return if (ordenados.size <= POCOS_VIDEOS || grupos.size < 2) InicioDeVideos(portada, seguir, emptyList(), emptyList(), ordenados)
    else InicioDeVideos(portada, seguir, reelsDe(ordenados), grupos, emptyList())
}

fun nombreDeOrden(orden: Orden, alReves: Boolean): String = when (orden) {
    Orden.Fecha -> if (alReves) "Antiguos" else "Recientes"
    else -> orden.nombre
}

enum class AccesoVideos { Todo, Parte, Nada }

fun accesoVideos(todos: Boolean, elegidos: Boolean) = when {
    todos -> AccesoVideos.Todo
    elegidos -> AccesoVideos.Parte
    else -> AccesoVideos.Nada
}

fun tamanoLegible(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(java.util.Locale.ROOT, bytes / 1e9).replace('.', ',')
    bytes >= 1_000_000 -> "${bytes / 1_000_000} MB"
    else -> "${bytes / 1_000} KB"
}

fun tiempoVideo(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

// Un archivo sin fecha llega con 0 (31 de diciembre de 1969) o con 1980, según de dónde se copió.
private const val PRIMERA_FECHA_CREIBLE = 631_152_000L

internal fun fechaCreible(vararg segundos: Long): Long = segundos.firstOrNull { it >= PRIMERA_FECHA_CREIBLE } ?: 0

/** Los videos del teléfono que la persona deja ver, del más nuevo al más antiguo. */
fun leerVideos(context: Context): List<Video> = runCatching {
    val conRuta = Build.VERSION.SDK_INT >= 29
    @Suppress("DEPRECATION")
    val columnas = arrayOf(
        MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.DURATION,
        MediaStore.Video.Media.DATE_ADDED, MediaStore.Video.Media.SIZE, MediaStore.Video.Media.WIDTH, MediaStore.Video.Media.HEIGHT,
        if (conRuta) MediaStore.Video.Media.RELATIVE_PATH else MediaStore.Video.Media.DATA,
        MediaStore.Video.Media.DATE_MODIFIED, MediaStore.Video.Media.DATE_TAKEN,
    ) + if (conRuta) arrayOf(MediaStore.Video.Media.ORIENTATION) else emptyArray()
    context.contentResolver.query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, columnas, null, null, null)?.use { c ->
        buildList {
            while (c.moveToNext()) {
                val ruta = c.getString(7).orEmpty()
                val carpeta = if (conRuta) ruta.trimEnd('/') else ruta.substringBeforeLast('/', "")
                add(Video(c.getLong(0), c.getString(1) ?: "Video", c.getLong(2), fechaCreible(c.getLong(3), c.getLong(8), c.getLong(9) / 1000), c.getLong(4), c.getInt(5), c.getInt(6), carpeta, rotacion = if (conRuta) c.getInt(10) else 0))
            }
        }
    }.orEmpty().sortedWith(PorReciente)
}.getOrDefault(emptyList())
