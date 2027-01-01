package org.arviko.music.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** [minimo]: lo menos que hay que oscurecer esta foto para que se lean los textos, de 0 a 1. */
internal class FondoConFoto(val imagen: ImageBitmap, val minimo: Float)

internal const val MENOS_OSCURO = 0.30f
internal const val MAS_OSCURO = 0.90f
private val VELO_OSCURO = Color(0xFF0A0E18)
private const val LADO_CORTO = 1080

/** Los colores de lo que va encima de la foto. Lo secundario se acerca al texto principal: con los tonos de siempre habría que tapar casi toda la foto para leerlos. */
internal fun Paleta.sobreFoto(): Paleta = copy(
    textoSuave = lerp(textoSuave, texto, 0.75f), iconoTenue = lerp(iconoTenue, texto, 0.75f), acentoSuave = lerp(acentoSuave, texto, 0.35f),
    card = card.copy(alpha = 0.72f), barra = barra.copy(alpha = 0.90f),
)

internal fun Paleta.velo() = if (claro) fondo else VELO_OSCURO
internal fun Paleta.textosSobreFoto() = listOf(texto, textoSuave, acentoSuave)

/** Siempre pasa por aquí, haya foto o no: si se quitara y pusiera la envoltura, la pantalla de dentro perdería por dónde iba. */
@Composable
internal fun SobreFoto(activo: Boolean, content: @Composable () -> Unit) {
    val p = LocalPaleta.current
    val q = remember(p, activo) { if (activo) p.sobreFoto() else p }
    CompositionLocalProvider(LocalPaleta provides q, LocalContentColor provides q.texto) {
        MaterialTheme(remember(q) { esquemaDe(q.copy(card = p.card, barra = p.barra)) }, shapes = MaterialTheme.shapes, typography = MaterialTheme.typography, content = content)
    }
}

internal fun minimoParaLeer(foto: Bitmap, p: Paleta): Float {
    val chica = Bitmap.createScaledBitmap(foto, 48, 64, true)
    val puntos = IntArray(48 * 64).also { chica.getPixels(it, 0, 48, 0, 0, 48, 64) }
    val velo = p.velo(); val textos = p.textosSobreFoto()
    for (d in (MENOS_OSCURO * 100).toInt()..(MAS_OSCURO * 100).toInt() step 2) {
        val mal = puntos.count { c -> lerp(Color(c), velo, d / 100f).let { fondo -> textos.any { contraste(it, fondo) < 4.7f } } }
        if (mal <= puntos.size / 20) return d / 100f
    }
    return MAS_OSCURO
}

private fun recortada(ruta: String, ancho: Int, alto: Int): Bitmap? {
    val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(ruta, medidas)
    if (medidas.outWidth <= 0 || medidas.outHeight <= 0) return null
    var paso = 1
    while (medidas.outWidth / (paso * 2) >= ancho && medidas.outHeight / (paso * 2) >= alto) paso *= 2
    val foto = BitmapFactory.decodeFile(ruta, BitmapFactory.Options().apply { inSampleSize = paso }) ?: return null
    val s = maxOf(ancho / foto.width.toFloat(), alto / foto.height.toFloat())
    val w = (ancho / s).roundToInt().coerceIn(1, foto.width); val h = (alto / s).roundToInt().coerceIn(1, foto.height)
    val x = (foto.width - w) / 2; val y = (foto.height - h) / 2
    return Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(foto, Rect(x, y, x + w, y + h), Rect(0, 0, ancho, alto), Paint(Paint.FILTER_BITMAP_FLAG)) }
}

/** El desenfoque de Android solo existe desde la 12: este va en todos. Se hace en pequeño, que borroso se ve igual y tarda mucho menos. */
private fun difuminada(b: Bitmap, cuanto: Float): Bitmap {
    if (cuanto <= 0f) return b
    val radio = cuanto * minOf(b.width, b.height) * 0.045f
    val menos = maxOf(2f, radio / 4f)
    val w = (b.width / menos).toInt().coerceAtLeast(2); val h = (b.height / menos).toInt().coerceAtLeast(2)
    val chica = Bitmap.createScaledBitmap(b, w, h, true).copy(Bitmap.Config.ARGB_8888, true)
    val puntos = IntArray(w * h).also { chica.getPixels(it, 0, w, 0, 0, w, h) }
    val r = (radio / menos).roundToInt().coerceAtLeast(1)
    repeat(3) { suavizar(puntos, w, h, paso = 1, salto = w, radio = r); suavizar(puntos, h, w, paso = w, salto = 1, radio = r) }
    chica.setPixels(puntos, 0, w, 0, 0, w, h)
    return Bitmap.createScaledBitmap(chica, b.width, b.height, true)
}

/** La foto lista para pintar: recortada, difuminada y oscurecida en una sola imagen, para que al mover las listas no cueste más que un dibujo. */
internal fun prepararFondo(ruta: String, p: Paleta, oscurecer: Float, difuminar: Float, ancho: Int, alto: Int): FondoConFoto? = try {
    val escala = minOf(1f, LADO_CORTO.toFloat() / minOf(ancho, alto))
    val w = (ancho * escala).toInt().coerceAtLeast(1); val h = (alto * escala).toInt().coerceAtLeast(1)
    recortada(ruta, w, h)?.let { foto ->
        val minimo = minimoParaLeer(foto, p)
        val d = maxOf(oscurecer, minimo)
        val b = difuminada(foto, difuminar).let { if (it.isMutable) it else it.copy(Bitmap.Config.ARGB_8888, true) }
        val velo = p.velo()
        fun capa(mas: Float) = velo.copy(alpha = (d + mas).coerceAtMost(0.96f)).toArgb()
        val pincel = Paint().apply { shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(capa(0.14f), capa(0f), capa(0f), capa(0.18f), capa(0.18f)), floatArrayOf(0f, 0.18f, 0.72f, 0.88f, 1f), Shader.TileMode.CLAMP) }
        Canvas(b).drawRect(0f, 0f, w.toFloat(), h.toFloat(), pincel)
        asegurarLectura(b, velo.toArgb(), p.textosSobreFoto().map { it.toArgb() }) { 0f }
        FondoConFoto(b.asImageBitmap(), minimo)
    }
} catch (e: OutOfMemoryError) { null }

private class Ultimo(val ruta: String, val fondo: FondoConFoto)
@Volatile private var ultimo: Ultimo? = null

/** [recordar]: al girar el teléfono la pantalla se crea de nuevo, y sin guardar el último fondo se vería un parpadeo liso. */
@Composable
internal fun rememberFondoConFoto(ruta: String?, p: Paleta, oscurecer: Int, difuminar: Int, medida: IntSize, recordar: Boolean = false): FondoConFoto? {
    val fondo by produceState(if (recordar) ultimo?.takeIf { it.ruta == ruta }?.fondo else null, ruta, p, oscurecer, difuminar, medida) {
        if (ruta == null) { value = null; if (recordar) ultimo = null; return@produceState }
        if (medida.width <= 0 || medida.height <= 0) return@produceState
        value = withContext(Dispatchers.Default) { prepararFondo(ruta, p, oscurecer / 100f, difuminar / 100f, medida.width, medida.height) }
        if (recordar) ultimo = value?.let { Ultimo(ruta, it) }
    }
    return fondo.takeIf { ruta != null }
}

private fun DrawScope.trozo(imagen: ImageBitmap, medida: IntSize, desde: Offset, arriba: Float, alto: Float, alfa: Float) {
    if (medida.width <= 0 || alto <= 0f) return
    val e = imagen.width / medida.width.toFloat()
    val y = ((desde.y + arriba) * e).roundToInt().coerceIn(0, imagen.height - 1); val x = (desde.x * e).roundToInt().coerceIn(0, imagen.width - 1)
    drawImage(
        imagen, IntOffset(x, y), IntSize((size.width * e).roundToInt().coerceIn(1, imagen.width - x), (alto * e).roundToInt().coerceIn(1, imagen.height - y)),
        IntOffset(0, arriba.roundToInt()), IntSize(size.width.roundToInt(), alto.roundToInt().coerceAtLeast(1)), alpha = alfa,
    )
}

internal fun DrawScope.fotoEntera(imagen: ImageBitmap, medida: IntSize, alfa: Float) {
    if (alfa > 0f) drawImage(imagen, dstSize = medida, alpha = alfa)
}

/** Lo que va detrás de las barras de abajo: el color liso y, encima, el mismo trozo de foto que hay en ese sitio de la pantalla, para que las listas desaparezcan detrás sin que se note un corte. */
internal fun Modifier.detrasDeBarra(liso: Color, foto: ImageBitmap?, medida: IntSize, alfa: State<Float>, seApaga: Boolean = false): Modifier = if (foto == null && !seApaga) background(liso) else composed {
    var desde by remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { desde = it.positionInRoot() }.drawBehind {
        val a = if (foto == null) 0f else alfa.value
        if (!seApaga) { drawRect(liso); if (a > 0f) trozo(foto!!, medida, desde, 0f, size.height, a); return@drawBehind }
        if (a < 1f) drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(liso.copy(alpha = 0f), liso)), alpha = 1f - a)
        if (a <= 0f) return@drawBehind
        val filas = size.height.toInt().coerceIn(1, 24); val alto = size.height / filas
        repeat(filas) { i -> trozo(foto!!, medida, desde, i * alto, alto, a * (i + 1) / filas) }
    }
}
