package org.arviko.music.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arviko.music.data.Song

internal object CoverCache {
    private val cabe = (Runtime.getRuntime().maxMemory() / 8).coerceIn(12L * 1024 * 1024, 24L * 1024 * 1024).toInt()
    private val cache = object : LruCache<String, Bitmap>(cabe) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    /** Android pide memoria: con la app fuera de la vista las portadas se vuelven a leer al regresar, y así no la cierra. */
    fun soltar(nivel: Int) {
        if (nivel >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) cache.evictAll()
        else if (nivel >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) cache.trimToSize(cabe / 3)
    }
    private val vacias = LruCache<String, Boolean>(4000)
    fun sinPortada(k: String) = vacias.get(k) == true
    fun anotarSinPortada(k: String) { vacias.put(k, true) }
    fun get(k: String): Bitmap? = cache.get(k)
    fun put(k: String, b: Bitmap) { cache.put(k, b) }
}

// Al bajar deprisa por una lista larga se pedían decenas de portadas a la vez y el teléfono se quedaba sin aire para mover la lista.
private val LECTURA = Dispatchers.IO.limitedParallelism(4)

// Las portadas de Telegram son archivos propios de la app (Song.coverPath); se cargan reducidas para no gastar memoria.
private fun decodeFile(path: String, px: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= px && bounds.outHeight / (sample * 2) >= px) sample *= 2
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

@Composable
fun rememberFileBitmap(path: String?, px: Int, version: Int = 0): Bitmap? {
    val bitmap by produceState<Bitmap?>(null, path, px, version) {
        if (path == null) { value = null; return@produceState }
        val key = "f:$path:$px:$version"
        value = CoverCache.get(key) ?: withContext(LECTURA) { decodeFile(path, px) }?.also { CoverCache.put(key, it) }
    }
    return bitmap
}

internal fun leerPortada(context: android.content.Context, song: Song, px: Int): Bitmap? =
    song.coverPath?.let { decodeFile(it, px) } ?: runCatching {
        if (Build.VERSION.SDK_INT >= 29) context.contentResolver.loadThumbnail(song.uri, Size(px, px), null)
        else context.contentResolver.openInputStream(
            android.content.ContentUris.withAppendedId(android.net.Uri.parse("content://media/external/audio/albumart"), song.albumId),
        )?.use { s -> BitmapFactory.decodeStream(s) }
    }.getOrNull()

/** Qué canciones ponen la portada de cada lista. Se recuerda para no releer los archivos al deslizar. */
internal object PortadasElegidas {
    private val huellas = LruCache<String, String>(6000)
    private val elegidas = LruCache<Pair<Int, List<Song>>, List<Song>>(300)
    private val hilo = Dispatchers.IO.limitedParallelism(3)

    fun yaElegidas(songs: List<Song>, cuantas: Int): List<Song>? = elegidas.get(cuantas to songs)

    suspend fun elegir(context: android.content.Context, songs: List<Song>, cuantas: Int, px: Int = 64): List<Song> = withContext(if (cuantas == 1) LECTURA else hilo) {
        yaElegidas(songs, cuantas) ?: org.arviko.music.data.elegirPortadas(songs, cuantas) { s ->
            kotlinx.coroutines.yield()
            if (cuantas == 1) dejarLista(context, s, px) else huella(context, s)
        }.also { elegidas.put(cuantas to songs, it) }
    }

    // Para una sola portada no hay con qué compararla: se lee ya al tamaño en que se va a ver y así no hay que leerla dos veces.
    private fun dejarLista(context: android.content.Context, s: Song, px: Int): String? {
        val clave = claveDe(s, px)
        if (CoverCache.get(clave) != null) return clave
        if (CoverCache.sinPortada(clave)) return null
        val foto = leerPortada(context, s, px)
        if (foto == null) CoverCache.anotarSinPortada(clave) else CoverCache.put(clave, foto)
        return foto?.let { clave }
    }

    fun huella(context: android.content.Context, s: Song): String? {
        val clave = "${s.id}:${s.coverPath}:${s.modifiedAt}"
        val h = huellas.get(clave) ?: (leerPortada(context, s, 64)?.let { b ->
            val puntos = IntArray(b.width * b.height).also { b.copy(Bitmap.Config.ARGB_8888, false).getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
            "${b.width}x${b.height}:${puntos.contentHashCode()}"
        } ?: "").also { huellas.put(clave, it) }
        return h.ifEmpty { null }
    }
}

/** Null mientras se busca por primera vez; si la lista cambia, sigue la elección anterior hasta tener la nueva, para que no parpadee. */
@Composable
internal fun rememberPortadas(songs: List<Song>, cuantas: Int, px: Int = 64): List<Song>? {
    val context = LocalContext.current
    val listas = remember(songs, cuantas) { if (songs.isEmpty()) emptyList() else PortadasElegidas.yaElegidas(songs, cuantas) }
    var ultima by remember { mutableStateOf(listas) }
    LaunchedEffect(songs, cuantas) {
        if (listas != null) { ultima = listas; return@LaunchedEffect }
        // En una lista larga sin fotos la búsqueda tarda: mejor enseñar a ARVIKO que un hueco vacío.
        val aviso = launch { kotlinx.coroutines.delay(700); if (ultima == null) ultima = emptyList() }
        ultima = PortadasElegidas.elegir(context, songs, cuantas, px)
        aviso.cancel()
    }
    return listas ?: ultima
}

@Composable
fun CoverArtDe(songs: List<Song>, size: Dp, shape: Shape = RoundedCornerShape(12.dp), modifier: Modifier = Modifier) {
    val p = rememberPortadas(songs, 1, pxDe(size, portadasLigeras()))
    CoverArt(p?.firstOrNull(), size, shape, modifier, esperando = p == null)
}

@Composable
fun CoverFillDe(songs: List<Song>, loadPx: Int, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(0.dp)) {
    val p = rememberPortadas(songs, 1, loadPx)
    CoverFill(p?.firstOrNull(), loadPx, modifier, shape, esperando = p == null)
}

private class EstadoPortada(val clave: String?, val bitmap: Bitmap?, val cargada: Boolean)

private fun claveDe(s: Song, px: Int) = "${s.id}:${s.coverPath}:${s.modifiedAt}:$px"

@Composable
private fun pxDe(lado: Dp, ligeras: Boolean) = (lado.value * LocalContext.current.resources.displayMetrics.density * (if (ligeras) 0.5f else 1f)).toInt().coerceAtLeast(64)

// Mientras carga la portada nueva se sigue viendo la anterior (no se vacía ni parpadea); si ya está en caché sale al instante.
@Composable
private fun rememberCover(song: Song?, px: Int): EstadoPortada {
    val context = LocalContext.current
    val clave = song?.let { claveDe(it, px) }
    val enCache = clave?.let { CoverCache.get(it) }
    var cargado by remember { mutableStateOf(EstadoPortada(null, null, false)) }
    // Con la portada ya a mano no hace falta poner nada en marcha: es lo que más se repite al bajar por una lista.
    if (enCache != null) { SideEffect { if (cargado.bitmap !== enCache) cargado = EstadoPortada(clave, enCache, true) }; return EstadoPortada(clave, enCache, true) }
    LaunchedEffect(clave) {
        if (song == null || clave == null) { cargado = EstadoPortada(null, null, true); return@LaunchedEffect }
        if (cargado.clave == clave && cargado.cargada) return@LaunchedEffect
        CoverCache.get(clave)?.let { cargado = EstadoPortada(clave, it, true); return@LaunchedEffect }
        if (CoverCache.sinPortada(clave)) { cargado = EstadoPortada(clave, null, true); return@LaunchedEffect }
        val bmp = withContext(LECTURA) { leerPortada(context, song, px) }?.also { CoverCache.put(clave, it) }
        if (bmp == null) CoverCache.anotarSinPortada(clave)
        cargado = EstadoPortada(clave, bmp, true)
    }
    return if (clave != null && CoverCache.sinPortada(clave)) EstadoPortada(clave, null, true)
        // Venir de «ninguna canción» no es saber que esta no tiene foto: ARVIKO salía un instante en cada hueco de la lista.
        else if (clave != null && cargado.clave == null) EstadoPortada(null, null, false) else cargado
}

// Las listas sin carátulas lo enseñan en cada fila: se dibuja una vez y se reutiliza.
private val RETRATO_CHICO by lazy { retrato(200).asImageBitmap() }
private val RETRATO_GRANDE by lazy { retrato(800).asImageBitmap() }

// ARVIKO con los audífonos ya puestos: lo que se ve cuando una canción no tiene portada.
@Composable
fun PortadaMascota(size: Dp) {
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF0B1226), Color(0xFF111A33)))), contentAlignment = Alignment.Center) {
        Image(
            if (size <= 80.dp) RETRATO_CHICO else RETRATO_GRANDE,
            null, Modifier.size(size * 0.9f),
        )
    }
}

@Composable
fun PortadaAzul(size: Dp) {
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(ArvikoBlue, ArvikoBlueLight))), contentAlignment = Alignment.Center) {
        Icon(Ico.Note, null, tint = SobreBoton, modifier = Modifier.size(size * 0.45f))
    }
}

private object SinFoto

/** Lo que ya estaba listo sale puesto y solo se funde lo que llega tarde o cambia: bajar por la lista no parpadea ni gasta de más. */
@Composable
private fun Fundida(que: Any?, size: Dp) {
    val primera = remember { que }
    val funde = remember { booleanArrayOf(false) }
    if (que !== primera) funde[0] = true
    if (!funde[0]) return FotoOArviko(primera, size)
    val paso = remember { MutableTransitionState(primera) }
    paso.targetState = que
    rememberTransition(paso, "portada").Crossfade(animationSpec = tween(180)) { FotoOArviko(it, size) }
}

@Composable
private fun FotoOArviko(que: Any?, size: Dp) = when (que) {
    is Bitmap -> Image(remember(que) { que.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    SinFoto -> PortadaMascota(size)
    else -> Unit
}

@Composable
fun CoverArt(song: Song?, size: Dp, shape: Shape = RoundedCornerShape(12.dp), modifier: Modifier = Modifier, esperando: Boolean = false) {
    val px = pxDe(size, portadasLigeras())
    val e = rememberCover(song, px)
    Box(modifier.size(size).clip(shape).background(CardHigh), contentAlignment = Alignment.Center) {
        Fundida(e.bitmap ?: SinFoto.takeIf { e.cargada && !esperando }, size)
    }
}

// Portada que ocupa el tamaño que le da el modificador (reproductor grande y fondo).
@Composable
fun CoverFill(song: Song?, loadPx: Int, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(0.dp), esperando: Boolean = false, previa: Dp? = null) {
    val e = rememberCover(song, loadPx)
    val ligeras = portadasLigeras()
    // Mientras se lee la grande vale la pequeña que ya está en pantalla: sin ella la portada crecería vacía.
    val chica = if (previa != null && song != null && (e.bitmap == null || e.clave != claveDe(song, loadPx))) CoverCache.get(claveDe(song, pxDe(previa, ligeras))) else null
    Box(modifier.clip(shape).background(CardHigh), contentAlignment = Alignment.Center) {
        val b = chica ?: e.bitmap
        if (previa == null) Fundida(b ?: SinFoto.takeIf { e.cargada && !esperando }, 160.dp)
        else if (b != null) Image(remember(b) { b.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (e.cargada && !esperando) PortadaMascota(160.dp)
    }
}

/** Portada de un archivo (lista creada desde un canal, audio de Telegram aún no bajado); azul ARVIKO si no hay imagen. */
@Composable
fun PortadaArchivo(path: String?, size: Dp, shape: Shape = RoundedCornerShape(12.dp), modifier: Modifier = Modifier) {
    val px = (size.value * LocalContext.current.resources.displayMetrics.density).toInt().coerceAtLeast(64)
    val b = rememberFileBitmap(path, px)
    Box(modifier.size(size).clip(shape).background(CardHigh), contentAlignment = Alignment.Center) {
        if (b != null) Image(remember(b) { b.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else PortadaAzul(size)
    }
}
