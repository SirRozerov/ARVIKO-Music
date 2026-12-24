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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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

private object CoverCache {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val vacias = LruCache<String, Boolean>(4000)
    fun sinPortada(k: String) = vacias.get(k) == true
    fun anotarSinPortada(k: String) { vacias.put(k, true) }
    fun get(k: String): Bitmap? = cache.get(k)
    fun put(k: String, b: Bitmap) { cache.put(k, b) }
}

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
        value = CoverCache.get(key) ?: withContext(Dispatchers.IO) { decodeFile(path, px) }?.also { CoverCache.put(key, it) }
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

    suspend fun elegir(context: android.content.Context, songs: List<Song>, cuantas: Int): List<Song> = withContext(hilo) {
        yaElegidas(songs, cuantas) ?: org.arviko.music.data.elegirPortadas(songs, cuantas) { s ->
            kotlinx.coroutines.yield()
            huella(context, s)
        }.also { elegidas.put(cuantas to songs, it) }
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
internal fun rememberPortadas(songs: List<Song>, cuantas: Int): List<Song>? {
    val context = LocalContext.current
    val listas = remember(songs, cuantas) { if (songs.isEmpty()) emptyList() else PortadasElegidas.yaElegidas(songs, cuantas) }
    var ultima by remember { mutableStateOf(listas) }
    LaunchedEffect(songs, cuantas) {
        if (listas != null) { ultima = listas; return@LaunchedEffect }
        // En una lista larga sin fotos la búsqueda tarda: mejor enseñar a ARVIKO que un hueco vacío.
        val aviso = launch { kotlinx.coroutines.delay(700); if (ultima == null) ultima = emptyList() }
        ultima = PortadasElegidas.elegir(context, songs, cuantas)
        aviso.cancel()
    }
    return listas ?: ultima
}

@Composable
fun CoverArtDe(songs: List<Song>, size: Dp, shape: Shape = RoundedCornerShape(12.dp), modifier: Modifier = Modifier) {
    val p = rememberPortadas(songs, 1)
    CoverArt(p?.firstOrNull(), size, shape, modifier, esperando = p == null)
}

@Composable
fun CoverFillDe(songs: List<Song>, loadPx: Int, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(0.dp)) {
    val p = rememberPortadas(songs, 1)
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
    LaunchedEffect(clave) {
        if (song == null || clave == null) { cargado = EstadoPortada(null, null, true); return@LaunchedEffect }
        CoverCache.get(clave)?.let { cargado = EstadoPortada(clave, it, true); return@LaunchedEffect }
        if (CoverCache.sinPortada(clave)) { cargado = EstadoPortada(clave, null, true); return@LaunchedEffect }
        val bmp = withContext(Dispatchers.IO) { leerPortada(context, song, px) }?.also { CoverCache.put(clave, it) }
        if (bmp == null) CoverCache.anotarSinPortada(clave)
        cargado = EstadoPortada(clave, bmp, true)
    }
    return if (enCache != null) EstadoPortada(clave, enCache, true) else if (clave != null && CoverCache.sinPortada(clave)) EstadoPortada(clave, null, true) else cargado
}

// ARVIKO con los audífonos ya puestos: lo que se ve cuando una canción no tiene portada.
@Composable
fun PortadaMascota(size: Dp) {
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF0B1226), Color(0xFF111A33)))), contentAlignment = Alignment.Center) {
        Image(
            androidx.compose.ui.graphics.painter.BitmapPainter(fotograma(MascotMood.Headphones, 5), filterQuality = androidx.compose.ui.graphics.FilterQuality.None),
            null, Modifier.size(size * 0.9f),
        )
    }
}

@Composable
fun PortadaAzul(size: Dp) {
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(ArvikoBlue, ArvikoBlueLight))), contentAlignment = Alignment.Center) {
        Icon(Ico.Note, null, tint = Color.White, modifier = Modifier.size(size * 0.45f))
    }
}

@Composable
fun CoverArt(song: Song?, size: Dp, shape: Shape = RoundedCornerShape(12.dp), modifier: Modifier = Modifier, esperando: Boolean = false) {
    val low by org.arviko.music.data.Settings.lowCovers.collectAsState()
    val px = pxDe(size, low)
    val e = rememberCover(song, px)
    Box(modifier.size(size).clip(shape).background(CardHigh), contentAlignment = Alignment.Center) {
        Crossfade(e.bitmap, animationSpec = tween(160), label = "portada") { b ->
            if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else if (e.cargada && !esperando) PortadaMascota(size)
        }
    }
}

// Portada que ocupa el tamaño que le da el modificador (reproductor grande y fondo).
@Composable
fun CoverFill(song: Song?, loadPx: Int, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(0.dp), esperando: Boolean = false, previa: Dp? = null) {
    val e = rememberCover(song, loadPx)
    val ligeras by org.arviko.music.data.Settings.lowCovers.collectAsState()
    // Mientras se lee la grande vale la pequeña que ya está en pantalla: sin ella la portada crecería vacía.
    val chica = if (previa != null && song != null && (e.bitmap == null || e.clave != claveDe(song, loadPx))) CoverCache.get(claveDe(song, pxDe(previa, ligeras))) else null
    Box(modifier.clip(shape).background(CardHigh), contentAlignment = Alignment.Center) {
        val b = chica ?: e.bitmap
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (e.cargada && !esperando) PortadaMascota(160.dp)
    }
}

/** Portada de un archivo (lista creada desde un canal, audio de Telegram aún no bajado); azul ARVIKO si no hay imagen. */
@Composable
fun PortadaArchivo(path: String?, size: Dp, shape: Shape = RoundedCornerShape(12.dp), modifier: Modifier = Modifier) {
    val px = (size.value * LocalContext.current.resources.displayMetrics.density).toInt().coerceAtLeast(64)
    val b = rememberFileBitmap(path, px)
    Box(modifier.size(size).clip(shape).background(CardHigh), contentAlignment = Alignment.Center) {
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else PortadaAzul(size)
    }
}
