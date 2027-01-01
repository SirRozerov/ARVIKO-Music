package org.arviko.music.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.arviko.music.data.Aspecto
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private const val ANCHO = 360f
private const val ALTO = 740f

/** Dibuja en un lienzo de 360×740; al ponerlo en pantalla se recorta lo que sobre. */
internal class Trazo(val c: Canvas) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)

    fun lleno(color: Long, alfa: Float = 1f): Paint = p.apply { reset(); isAntiAlias = true; this.color = color.toInt(); alpha = (alfa * 255).toInt() }
    fun linea(color: Long, ancho: Float, alfa: Float = 1f): Paint = lleno(color, alfa).apply { style = Paint.Style.STROKE; strokeWidth = ancho; strokeCap = Paint.Cap.ROUND }
    fun todo(color: Long) = c.drawRect(0f, 0f, ANCHO, ALTO, lleno(color))
    fun degradado(vararg paradas: Pair<Float, Long>) {
        val pincel = lleno(0xFF000000)
        pincel.shader = LinearGradient(0f, 0f, 0f, ALTO, paradas.map { it.second.toInt() }.toIntArray(), paradas.map { it.first }.toFloatArray(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, ANCHO, ALTO, pincel)
    }
    fun camino(d: String): Path = PathParser.createPathFromPathData(d)
    inline fun en(x: Float, y: Float, escala: Float = 1f, giro: Float = 0f, escalaY: Float = escala, hacer: () -> Unit) {
        c.save(); c.translate(x, y); c.rotate(giro); c.scale(escala, escalaY); hacer(); c.restore()
    }

    fun estrellas(n: Int, semilla: Int) { val r = Random(semilla); repeat(n) { c.drawCircle(r.nextFloat() * ANCHO, r.nextFloat() * ALTO, 0.4f + r.nextFloat() * 1.1f, lleno(0xFFFFFFFF, 0.3f + r.nextFloat() * 0.7f)) } }
    fun huella(x: Float, y: Float, r: Float, color: Long, giro: Float) = en(x, y, r, giro) {
        val k = lleno(color)
        c.drawOval(-0.62f, -0.25f, 0.62f, 0.75f, k)
        for ((a, b, t) in listOf(Triple(-0.72f, -0.3f, 0.24f), Triple(-0.26f, -0.68f, 0.26f), Triple(0.26f, -0.68f, 0.26f), Triple(0.72f, -0.3f, 0.24f))) c.drawCircle(a, b, t, k)
    }
    fun flor(x: Float, y: Float, r: Float, color: Long) {
        val k = lleno(color)
        repeat(5) { val a = it * 1.2566f - 1.57f; c.drawCircle(x + r * 0.62f * cos(a), y + r * 0.62f * sin(a), r * 0.48f, k) }
        c.drawCircle(x, y, r * 0.34f, lleno(0xFFFFD34D))
    }
    private val hoja = camino("M0 0C.25 -.42 .75 -.36 1 0C.75 .36 .25 .42 0 0Z")
    private val nervios = camino("M0 0H.9M.3 0L.45 -.17M.3 0L.45 .17M.55 0L.7 -.13M.55 0L.7 .13")
    fun hoja(x: Float, y: Float, largo: Float, giro: Float, color: Long, nervio: Long) = en(x, y, largo, giro) { c.drawPath(hoja, lleno(color)); c.drawPath(nervios, linea(nervio, 0.03f)) }
    private val tribal by lazy {
        camino("M50 97C38 92 27 86 19 74C24 78 30 80 36 80C24 72 14 62 11 46C15 53 20 57 26 59C16 47 12 32 19 15C19 24 21 31 26 36C25 24 31 11 45 4C39 12 37 18 38 25C31 32 29 42 31 52C33 63 40 71 47 76C43 76 39 75 36 73C40 82 45 88 50 90Z M4 30C8 36 9 42 7 50C4 44 3 37 4 30Z M8 66C13 71 15 77 14 84C9 79 7 73 8 66Z M28 92C34 93 39 95 43 99L34 100C31 98 29 95 28 92Z")
    }
    fun tribal(x: Float, y: Float, sx: Float, sy: Float, color: Long, alfa: Float) = en(x, y, sx, 0f, sy) {
        c.drawPath(tribal, lleno(color, alfa))
        c.save(); c.translate(100f, 0f); c.scale(-1f, 1f); c.drawPath(tribal, lleno(color, alfa)); c.restore()
    }
    private val tronco by lazy { camino("M0 0C2 -10 1 -18 -1 -26") }
    private val pencas by lazy { camino("M-1 -26C-7 -31 -12 -29 -14 -22M-1 -26C-8 -26 -11 -21 -11 -15M-1 -26C5 -31 11 -29 13 -22M-1 -26C6 -26 9 -21 9 -15M-1 -26C-3 -32 -1 -36 4 -37") }
    fun palma(x: Float, y: Float, s: Float, color: Long) = en(x, y, s) { c.drawPath(tronco, linea(color, 2.6f)); c.drawPath(pencas, linea(color, 3f)) }
    fun ola(y: Float, color: Long) = c.drawPath(camino("M-20 $y" + "q12 -10 24 0t24 0".repeat(9) + "V740H-20Z"), lleno(color))
    fun puntos(color: Long, radio: Float, alfa: (Float) -> Float) {
        var fila = 0; var y = 0f
        while (y < ALTO) {
            var x = if (fila % 2 == 0) 0f else 9.2f
            while (x < ANCHO + 10) { c.drawCircle(x, y, radio, lleno(color, alfa(y / ALTO))); x += 18.4f }
            y += 9.2f; fila++
        }
    }
}

private fun Trazo.decorar(a: Aspecto, lista: Boolean) {
    when (a) {
        Aspecto.Enamorados, Aspecto.ParaMama, Aspecto.Carnaval, Aspecto.Brujas, Aspecto.Navidad, Aspecto.Medianoche -> decorarTemporada(a, lista)
        Aspecto.Neon -> {
            degradado(0f to 0xFF1A0838, 0.55f to 0xFF3B0E63, 0.56f to 0xFF0A0418, 1f to 0xFF0A0418)
            val k = linea(0xFFFF1FA8, 1f, 0.5f)
            repeat(17) { c.drawLine(180f, 414f, -460f + it * 80, 740f, k) }
            repeat(9) { val y = 416f + it * it * 4.4f + it * 3; c.drawLine(0f, y, 360f, y, k) }
            c.drawLine(0f, 414f, 360f, 414f, linea(0xFFFF7BD0, 2f))
        }
        Aspecto.Tribal -> {
            todo(0xFF080606)
            if (lista) tribal(-60f, 40f, 4.8f, 6f, 0xFFFF5A1F, 0.28f)
            else { tribal(-60f, -20f, 4.8f, 5.2f, 0xFFFF5A1F, 0.34f); tribal(20f, 440f, 3.2f, 3.2f, 0xFFF6EDE0, 0.2f) }
        }
        Aspecto.Gatito -> { todo(0xFFFFE4EF); repeat(20) { huella(36f + (it % 4) * 96 + ((it shr 2) % 2) * 46, 44f + (it shr 2) * 150, 15f, 0xFFFFCFE0, (it * 37) % 60 - 30f) } }
        Aspecto.Malecon -> if (lista) {
            degradado(0f to 0xFF2B1260, 0.7f to 0xFFA02C63, 1f to 0xFFFF9A45)
            palma(335f, 684f, 10.8f, 0xFF1D0B38)
        } else {
            degradado(0f to 0xFF2B1260, 0.45f to 0xFFC93566, 0.72f to 0xFFFF9A45, 1f to 0xFFFFC65C)
            c.drawCircle(180f, 432f, 120f, lleno(0xFFFFE59A))
            repeat(6) { c.drawRect(0f, 428f + it * 11, 360f, 431f + it * 12, lleno(0xFFFF9F4A)) }
            palma(25f, 526f, 5.4f, 0xFF1D0B38); palma(346f, 526f, 4.3f, 0xFF1D0B38)
            ola(488f, 0xFF0E6E88); ola(560f, 0xFF0A4C6B); ola(626f, 0xFF07304C)
        }
        Aspecto.Consola -> {
            todo(0xFF9BBC0F)
            repeat(74) { c.drawRect(0f, it * 10f, 360f, it * 10f + 2, lleno(0xFF93B40F)) }
            c.drawPath(camino("M0 700h40v-20h40v20h60v-40h40v40h80v-20h60v20h40v40H0z"), lleno(0xFF8BAC0F))
        }
        Aspecto.Casete -> {
            todo(0xFF2A1D18)
            listOf(0xFFE8432E, 0xFFF2A02B, 0xFFF6D77A, 0xFF1C8C84).forEachIndexed { i, color ->
                val y = i * 24
                if (lista) c.drawRect(259f + i * 22, 0f, 281f + i * 22, 740f, lleno(color, 0.9f))
                else c.drawPath(camino("M-20 ${392 + y}H150Q250 ${392 + y} 250 ${282 + y}T380 ${172 + y}"), linea(color, 24f))
            }
        }
        Aspecto.Vinilo -> {
            todo(0xFF563018)
            val r = Random(8)
            repeat(120) {
                val x = r.nextFloat() * 380 - 10; val onda = 3 + r.nextFloat() * 9; val fase = r.nextFloat() * 6
                val veta = Path().apply { moveTo(x + onda * sin(fase), -5f); for (y in 0..750 step 30) lineTo(x + onda * sin(fase + y * 0.006f), y.toFloat()) }
                c.drawPath(veta, linea(if (it % 4 == 0) 0xFF7A4A28 else 0xFF1F0E06, 0.6f + r.nextFloat() * 2.6f, 0.12f + r.nextFloat() * 0.3f))
            }
        }
        Aspecto.Espacio -> {
            degradado(0f to 0xFF0A1036, 1f to 0xFF1B1254)
            estrellas(if (lista) 90 else 110, if (lista) 97 else 41)
            if (lista) { c.drawCircle(344f, 560f, 86f, lleno(0xFF6C4BD8)); c.drawCircle(312f, 530f, 14f, lleno(0xFF5638B8)) }
            else {
                c.drawCircle(336f, 452f, 34f, lleno(0xFF6C4BD8)); c.drawCircle(326f, 444f, 7f, lleno(0xFF5638B8)); c.drawCircle(344f, 462f, 9f, lleno(0xFF5638B8))
                en(18f, 772f) { c.drawCircle(0f, 0f, 92f, lleno(0xFFF0833A)); c.drawPath(camino("M-60 -58Q0 -74 62 -58M-86 -20Q0 -42 86 -20M-88 18Q0 -8 88 18"), linea(0xFFFFC078, 9f)) }
            }
        }
        Aspecto.Selva -> {
            todo(0xFF0B2E1C)
            hoja(-20f, 70f, 190f, -22f, 0xFF17613A, 0xFF0B2E1C); hoja(380f, 60f, 190f, 202f, 0xFF17613A, 0xFF0B2E1C)
            hoja(-30f, 180f, 130f, 14f, 0xFF1F7A45, 0xFF0F3A22); hoja(390f, 190f, 130f, 166f, 0xFF1F7A45, 0xFF0F3A22)
            hoja(-20f, 640f, 110f, -10f, 0xFF1F7A45, 0xFF0F3A22); hoja(380f, 640f, 110f, 190f, 0xFF1F7A45, 0xFF0F3A22)
            hoja(-30f, 730f, 190f, -34f, 0xFF2F9A4A, 0xFF14532F); hoja(390f, 730f, 190f, 214f, 0xFF2F9A4A, 0xFF14532F)
            flor(22f, 722f, 20f, 0xFFFF5D8F); flor(340f, 718f, 16f, 0xFFFFB3C9)
        }
        Aspecto.OroNegro -> {
            todo(0xFF090806)
            repeat(19) { c.drawLine(180f, -40f, -180f + it * 40, if (lista) 200f else 330f, linea(0xFFE3B04B, 1f, 0.24f)) }
            if (!lista) repeat(5) { f -> repeat(4) { col ->
                val x = 60f + col * 120 - (f % 2) * 60; val y = 740f - f * 56
                repeat(4) { val r = 52f - it * 13; c.drawArc(x - r, y - r, x + r, y + r, 180f, 180f, false, linea(0xFFE3B04B, 1.2f, 0.3f)) }
            } }
        }
        Aspecto.Cuaderno -> {
            todo(0xFFFBFAF3)
            repeat(25) { c.drawLine(0f, 40f + it * 29, 360f, 40f + it * 29, linea(0xFFC6DAF2, 1.2f)) }
            c.drawLine(34f, 0f, 34f, 740f, linea(0xFFF2A0A0, 1.4f))
        }
        Aspecto.Comic -> {
            todo(0xFFFFD21F)
            puntos(0xFFF7A500, if (lista) 3f else 3.4f) { y -> if (lista) 1f else (1 - y / 0.62f).coerceIn(0f, 1f) }
            if (!lista) { c.drawPath(camino("M0 650L360 622V740H0Z"), lleno(0xFF0A6CFF)); c.drawLine(0f, 650f, 360f, 622f, linea(0xFF111111, 5f)) }
        }
    }
}

private val LINEAL = FloatArray(256) { val v = it / 255f; if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f) }
private fun brillo(r: Int, g: Int, b: Int) = 0.2126f * LINEAL[r] + 0.7152f * LINEAL[g] + 0.0722f * LINEAL[b]
private fun brillo(c: Int) = brillo(c shr 16 and 255, c shr 8 and 255, c and 255)

private const val PASOS = 40

/** Acerca al color de fondo cada punto del dibujo sobre el que no se leería alguno de los [textos]. [vivo] dice, por altura, cuánto se deja sin tocar. */
internal fun asegurarLectura(b: Bitmap, fondo: Int, textos: List<Int>, vivo: (Float) -> Float) {
    val claros = textos.map(::brillo)
    fun seLee(l: Float) = claros.all { t -> (maxOf(l, t) + 0.05f) / (minOf(l, t) + 0.05f) >= 4.7f }
    val fr = fondo shr 16 and 255; val fg = fondo shr 8 and 255; val fb = fondo and 255
    fun pasos(r: Int, g: Int, z: Int): Int { for (k in 0 until PASOS) if (seLee(brillo(r + (fr - r) * k / PASOS, g + (fg - g) * k / PASOS, z + (fb - z) * k / PASOS))) return k; return PASOS }
    val sabidos = ByteArray(1 shl 18) { -1 }
    val fila = IntArray(b.width)
    for (y in 0 until b.height) {
        val deja = vivo(y / b.height.toFloat())
        if (deja >= 1f) continue
        b.getPixels(fila, 0, b.width, 0, y, b.width, 1)
        for (x in fila.indices) {
            val r = fila[x] shr 16 and 255; val g = fila[x] shr 8 and 255; val z = fila[x] and 255
            val k = (r shr 2 shl 12) or (g shr 2 shl 6) or (z shr 2)
            if (sabidos[k] < 0) sabidos[k] = pasos((r and 252) + 2, (g and 252) + 2, (z and 252) + 2).toByte()
            if (sabidos[k] == 0.toByte()) continue
            val t = sabidos[k] / PASOS.toFloat() * (1 - deja)
            fila[x] = (255 shl 24) or ((r + (fr - r) * t).toInt() shl 16) or ((g + (fg - g) * t).toInt() shl 8) or (z + (fb - z) * t).toInt()
        }
        b.setPixels(fila, 0, b.width, 0, y, b.width, 1)
    }
}

/** Dónde se ve el dibujo de fondo: en las listas hay texto por todas partes; en el reproductor de pie, detrás de la portada no. */
enum class SitioDecorado { Lista, Reproductor, ReproductorConTexto }

private val decorados = LruCache<String, Bitmap>(3)

internal fun decorado(p: Paleta, sitio: SitioDecorado, ancho: Int, alto: Int): Bitmap? {
    val a = p.aspecto ?: return null
    val escala = minOf(1f, 540f / minOf(ancho, alto))
    val w = (ancho * escala).toInt().coerceAtLeast(1); val h = (alto * escala).toInt().coerceAtLeast(1)
    val clave = "$a $sitio $w $h"
    synchronized(decorados) { decorados.get(clave) }?.let { return it }
    val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    val s = maxOf(w / ANCHO, h / ALTO)
    c.translate((w - ANCHO * s) / 2, (h - ALTO * s) / 2)
    c.scale(s, s)
    Trazo(c).decorar(a, sitio == SitioDecorado.Lista)
    val textos = listOf(p.texto, p.textoSuave, p.acentoSuave).map { it.toArgb() }
    asegurarLectura(b, p.fondo.toArgb(), textos) { y ->
        if (sitio != SitioDecorado.Reproductor) 0f else minOf((y - 0.24f) / 0.03f, (0.50f - y) / 0.03f).coerceIn(0f, 1f)
    }
    synchronized(decorados) { decorados.put(clave, b) }
    return b
}

/** El dibujo del aspecto en una tira ancha y baja, como el widget: [altura] es la parte del dibujo que queda en el centro, de 0 arriba a 1 abajo. */
internal fun tiraDecorada(a: Aspecto, ancho: Int, alto: Int, altura: Float): Bitmap {
    val b = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    val s = maxOf(ancho / ANCHO, alto / ALTO)
    c.translate((ancho - ANCHO * s) / 2, (alto / 2f - ALTO * s * altura).coerceIn(alto - ALTO * s, 0f))
    c.scale(s, s)
    Trazo(c).decorar(a, lista = true)
    return b
}

/** El fondo de la app: liso de siempre o el dibujo del aspecto. */
@Composable
fun FondoDeApp(sitio: SitioDecorado, modifier: Modifier = Modifier) {
    val p = LocalPaleta.current
    if (p.aspecto == null) return Box(modifier.background(p.fondo))
    BoxWithConstraints(modifier.background(p.fondo)) {
        val ancho = constraints.maxWidth; val alto = constraints.maxHeight
        val conf = LocalConfiguration.current
        val real = if (sitio == SitioDecorado.Reproductor && (ancho > alto || letraGrande() > 1.15f || conf.screenHeightDp < 600)) SitioDecorado.ReproductorConTexto else sitio
        val dibujo by produceState<Bitmap?>(null, p, real, ancho, alto) { value = if (ancho > 0 && alto > 0) withContext(Dispatchers.Default) { decorado(p, real, ancho, alto) } else null }
        dibujo?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
