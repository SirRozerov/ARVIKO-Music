package org.arviko.music.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.content.Context
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.arviko.music.data.Settings
import org.arviko.music.data.Song

private const val LADO = 48

/** La portada reducida a una mancha de color. Es tan pequeña que estirarla no cuesta nada, y se ve igual en cualquier Android. */
internal fun manchaDe(portada: Bitmap): Bitmap {
    val chica = Bitmap.createBitmap(LADO, LADO, Bitmap.Config.ARGB_8888)
    val lado = minOf(portada.width, portada.height)
    val centro = Rect((portada.width - lado) / 2, (portada.height - lado) / 2, (portada.width + lado) / 2, (portada.height + lado) / 2)
    val pincel = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.25f) }) }
    // Las portadas del sistema pueden venir en memoria gráfica, y esas no se dejan pintar aquí.
    val origen = if (portada.config == Bitmap.Config.ARGB_8888) portada else portada.copy(Bitmap.Config.ARGB_8888, false)
    Canvas(chica).drawBitmap(origen, centro, Rect(0, 0, LADO, LADO), pincel)
    val puntos = IntArray(LADO * LADO).also { chica.getPixels(it, 0, LADO, 0, 0, LADO, LADO) }
    repeat(3) { suavizar(puntos, LADO, LADO, paso = 1, salto = LADO); suavizar(puntos, LADO, LADO, paso = LADO, salto = 1) }
    chica.setPixels(puntos, 0, LADO, 0, 0, LADO, LADO)
    return chica
}

internal fun suavizar(puntos: IntArray, largo: Int, lineas: Int, paso: Int, salto: Int, radio: Int = 4) {
    val linea = IntArray(largo)
    for (l in 0 until lineas) {
        val inicio = l * salto
        for (i in 0 until largo) linea[i] = puntos[inicio + i * paso]
        for (i in 0 until largo) {
            var r = 0; var g = 0; var b = 0
            for (k in -radio..radio) { val c = linea[(i + k).coerceIn(0, largo - 1)]; r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255 }
            val n = 2 * radio + 1
            puntos[inicio + i * paso] = (255 shl 24) or (r / n shl 16) or (g / n shl 8) or (b / n)
        }
    }
}

private val MANCHAS = LruCache<String, Bitmap>(12)

private fun claveDeMancha(s: Song) = "${s.id}:${s.coverPath}:${s.modifiedAt}"

private suspend fun manchaDeCancion(context: Context, s: Song): Bitmap? = MANCHAS[claveDeMancha(s)]
    ?: withContext(Dispatchers.IO) { leerPortada(context, s, 128)?.let(::manchaDe)?.also { MANCHAS.put(claveDeMancha(s), it) } }

/** Deja listos los colores de la canción que suena: sin esto el reproductor se abre en negro y el color llega tarde. */
@Composable
internal fun PreparaFondo(song: Song?) {
    val context = LocalContext.current.applicationContext
    val conColor by Settings.coloresPortada.collectAsState()
    LaunchedEffect(song?.id, song?.coverPath, conColor) { if (conColor && song != null) manchaDeCancion(context, song) }
}

/** Fondo con los colores de la portada; sin portada queda en negro puro. */
@Composable
fun FondoDePortada(song: Song?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var mancha by remember { mutableStateOf(song?.let { MANCHAS[claveDeMancha(it)] }) }
    LaunchedEffect(song?.id, song?.coverPath) { mancha = song?.let { manchaDeCancion(context, it) } }
    val quieta = sinAnimaciones()
    Box(modifier.background(Color.Black)) {
        Crossfade(mancha, Modifier.fillMaxSize(), tween(if (quieta) 0 else 800), label = "fondo") { m ->
            if (m != null) Image(remember(m) { m.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        }
        Box(Modifier.fillMaxSize().background(VELO))
    }
}

private val VELO = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.34f), 0.45f to Color.Black.copy(alpha = 0.42f), 0.78f to Color.Black.copy(alpha = 0.80f), 0.95f to Color.Black,
)
