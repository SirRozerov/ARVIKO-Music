package org.arviko.music.ui

import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import org.arviko.music.data.Aspecto
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val TINTA = Color(0xFF1B3FA8)
private val NEGRO_COMIC = Color(0xFF111111)
private val ORO_CLARO = Color(0xFFFFE9A8)
private val ORO_MEDIO = Color(0xFFE3B04B)
private val ORO_OSCURO = Color(0xFF9A6B17)

private fun trazo(d: String): Path = PathParser().parsePathString(d).toPath()

/** Consola, Oro negro y Cómic separan sus filas con una línea; los demás, solo con el color. */
@Composable
fun Modifier.bordeDeFila(): Modifier = when (LocalPaleta.current.aspecto) {
    Aspecto.Consola -> border(2.dp, Color(0xFF306230), FormaFila)
    Aspecto.OroNegro -> border(1.dp, Color(0xFF4B3C1C), FormaFila)
    Aspecto.Comic -> border(2.dp, NEGRO_COMIC, FormaFila)
    else -> this
}

internal fun DrawScope.huella(centro: Offset, r: Float, color: Color) {
    drawOval(color, Offset(centro.x - r * 0.62f, centro.y - r * 0.25f), Size(r * 1.24f, r))
    for ((x, y, t) in listOf(Triple(-0.72f, -0.3f, 0.24f), Triple(-0.26f, -0.68f, 0.26f), Triple(0.26f, -0.68f, 0.26f), Triple(0.72f, -0.3f, 0.24f))) drawCircle(color, r * t, centro + Offset(x * r, y * r))
}

private fun DrawScope.brillo(color: Color, radio: Float, ancho: Float) {
    for (k in 4 downTo 1) drawCircle(color.copy(alpha = 0.10f), radio, style = Stroke(ancho + k * ancho * 1.1f))
}

private val OCTAGONO = trazo("M.5 0L.78 .12L1 .5L.78 .88L.5 1L.22 .88L0 .5L.22 .12Z")
private val PIXELADO = trazo("M.12 0H.88V.12H1V.88H.88V1H.12V.88H0V.12H.12Z")

/** El botón de play de cada aspecto; el dibujo ocupa todo el botón. */
internal fun DrawScope.botonDePlay(p: Paleta) {
    val lado = size.minDimension
    val color = p.acento
    fun unidad(path: Path, c: Color) = scale(lado, lado, Offset.Zero) { drawPath(path, c) }
    when (p.aspecto) {
        Aspecto.Neon -> {
            val r = lado * 0.42f; val a = lado * 0.045f
            brillo(color, r, a); drawCircle(color.copy(alpha = 0.22f), r)
            drawCircle(color, r, style = Stroke(a * 1.9f)); drawCircle(Color(0xFFFFD0EE), r, style = Stroke(a * 0.8f))
        }
        Aspecto.Tribal -> unidad(OCTAGONO, color)
        Aspecto.Gatito -> huella(center + Offset(0f, lado * 0.09f), lado * 0.56f, color)
        Aspecto.Malecon -> drawCircle(p.segundo)
        Aspecto.Consola -> unidad(PIXELADO, color)
        Aspecto.Casete -> {
            val e = CornerRadius(lado * 0.2f)
            drawRoundRect(Color(0xFFA5630C), Offset(0f, lado * 0.09f), Size(lado, lado * 0.91f), e); drawRoundRect(color, Offset.Zero, Size(lado, lado * 0.91f), e)
        }
        Aspecto.Vinilo -> drawCircle(Brush.radialGradient(0f to Color(0xFFFFE2A3), 0.55f to color, 1f to Color(0xFFC08C3C), center = Offset(lado * 0.35f, lado * 0.3f), radius = lado * 0.75f))
        Aspecto.Espacio -> { drawCircle(color.copy(alpha = 0.25f)); drawCircle(color, lado * 0.43f) }
        Aspecto.Selva -> drawRoundRectHoja(color, lado)
        Aspecto.OroNegro -> rotate(45f) {
            val l = lado * 0.7f; val o = (lado - l) / 2
            drawRoundRect(Brush.linearGradient(listOf(ORO_CLARO, ORO_MEDIO, Color(0xFFB8862C)), Offset(o, o), Offset(o + l, o + l)), Offset(o, o), Size(l, l), CornerRadius(lado * 0.07f))
        }
        Aspecto.Cuaderno -> withTransform({ rotate(-8f) }) {
            drawOval(Color.White, Offset(lado * 0.05f, lado * 0.07f), Size(lado * 0.9f, lado * 0.86f))
            drawOval(TINTA, Offset(lado * 0.05f, lado * 0.07f), Size(lado * 0.9f, lado * 0.86f), style = Stroke(lado * 0.045f))
            drawArc(TINTA, 20f, 250f, false, Offset(lado * 0.08f, lado * 0.04f), Size(lado * 0.87f, lado * 0.9f), style = Stroke(lado * 0.025f))
        }
        Aspecto.Comic -> {
            val r = lado * 0.44f; val c = Offset(lado * 0.46f, lado * 0.46f)
            drawCircle(NEGRO_COMIC, r, c + Offset(lado * 0.07f, lado * 0.07f)); drawCircle(color, r, c); drawCircle(NEGRO_COMIC, r - lado * 0.03f, c, style = Stroke(lado * 0.06f))
        }
        null -> drawCircle(color)
        else -> botonDeTemporada(p.aspecto)
    }
}

private fun DrawScope.drawRoundRectHoja(color: Color, lado: Float) = drawPath(
    Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, lado, lado, CornerRadius(lado * 0.5f), CornerRadius(lado * 0.12f), CornerRadius(lado * 0.5f), CornerRadius(lado * 0.12f))) }, color,
)

internal fun iconoDePlay(p: Paleta): Color = when (p.aspecto) {
    Aspecto.Neon -> Color.White
    Aspecto.Cuaderno -> TINTA
    Aspecto.Malecon -> Color(0xFF4A1540)
    Aspecto.Carnaval -> Color(0xFF7A0F22)
    else -> p.sobreBoton
}

internal fun corrimientoDelIcono(a: Aspecto?): Offset = when (a) {
    Aspecto.Gatito -> Offset(0f, 0.2f)
    Aspecto.Casete -> Offset(0f, -0.045f)
    Aspecto.Comic -> Offset(-0.04f, -0.04f)
    Aspecto.Brujas -> Offset(0f, 0.04f)
    Aspecto.Navidad -> Offset(0f, 0.06f)
    else -> Offset.Zero
}

/** Dónde asoman por encima de la portada los adornos que taparían algo, para un lado de portada de 280. */
internal fun adornosDeArriba(a: Aspecto?): List<androidx.compose.ui.geometry.Rect> = when (a) {
    Aspecto.Gatito -> listOf(androidx.compose.ui.geometry.Rect(9f, -30f, 59f, 0f), androidx.compose.ui.geometry.Rect(221f, -30f, 271f, 0f))
    Aspecto.Cuaderno -> listOf(androidx.compose.ui.geometry.Rect(101f, -14f, 179f, 0f))
    else -> emptyList()
}

/** ARVIKO se para a la derecha de la oreja de Gatito y en lo alto del corazón de Enamorados; [margen] es donde se para siempre. */
internal fun dondeSePara(a: Aspecto?, ladoPortada: Float, margen: Float): Float = when (a) { Aspecto.Gatito -> 60f * ladoPortada / 280f; Aspecto.Enamorados -> 34f * ladoPortada / 280f; else -> margen }

/** Lo que la letra debe subir para no quedar escrita sobre un adorno. */
internal fun subidaDeLetra(a: Aspecto?, ladoPortada: Float): Float = (adornosDeArriba(a).maxOfOrNull { -it.top } ?: 0f) * ladoPortada / 280f

/** Lo que rodea a la portada grande. Todo se dibuja: el sitio que ocupa la portada no cambia. */
internal fun Modifier.marcoDePortada(p: Paleta): Modifier = if (p.aspecto == null) this else drawWithContent { conMarco(p) { drawContent() } }

internal fun DrawScope.conMarco(p: Paleta, portada: () -> Unit) {
    if (marcoDeTemporada(p.aspecto, portada)) return
    val l = size.width
    fun cuadro(color: Color, fuera: Float, ancho: Float, esquina: Float = 0f) = drawRoundRect(color, Offset(-fuera, -fuera), Size(l + fuera * 2, l + fuera * 2), CornerRadius(esquina), style = Stroke(ancho))
    val u = l / 280f
    when (p.aspecto) {
        Aspecto.Neon -> { for (k in 5 downTo 1) cuadro(Color(0xFFFF1FA8).copy(alpha = 0.10f), 2 * u, (4 + k * 7) * u, 16 * u) }
        Aspecto.Gatito -> {
            for (alReves in listOf(false, true)) withTransform({ scale(u, u, Offset.Zero); if (alReves) scale(-1f, 1f, Offset(140f, 0f)); translate(12f, -31f); scale(0.72f, 0.9f, Offset.Zero) }) {
                drawPath(trazo("M0 62C-4 18 4 2 14 2C26 2 52 20 64 62Z"), Color.White)
                drawPath(trazo("M12 62C10 24 12 14 17 14C24 14 40 28 48 62Z"), Color(0xFFFF9CC4))
            }
        }
        Aspecto.Casete -> withTransform({ scale(u, u, Offset.Zero); translate(0f, 47f) }) {
            drawRoundRect(Color(0xFFF6E7C8), size = Size(280f, 186f), cornerRadius = CornerRadius(16f))
        }
        Aspecto.Vinilo -> {
            drawCircle(Color(0xFF120E10), l / 2)
            repeat(10) { drawCircle(Color(0xFF33292B), l * (0.48f - it * 0.023f), style = Stroke(l * 0.005f)) }
            for (g in listOf(-128f, 52f)) drawArc(Color.White.copy(alpha = 0.10f), g, 24f, true, Offset.Zero, Size(l, l))
        }
        Aspecto.Espacio -> { drawCircle(Color(0xFF8FD6FF).copy(alpha = 0.18f), l / 2 + 14 * u); drawCircle(Color(0xFFEEF2FF), l / 2 + 8 * u); drawCircle(Color(0xFF0D1440), l / 2 + 5 * u) }
        Aspecto.OroNegro -> { drawRect(Color(0xFF090806), Offset(-13 * u, -13 * u), Size(l + 26 * u, l + 26 * u)); cuadro(ORO_MEDIO, 6 * u, 2 * u); cuadro(ORO_MEDIO, 12 * u, u) }
        Aspecto.Cuaderno -> drawRect(Color(0xFF1D2F78).copy(alpha = 0.16f), Offset(3 * u, 5 * u), size)
        Aspecto.Comic -> drawRect(NEGRO_COMIC, Offset(9 * u, 9 * u), size)
        else -> {}
    }
    portada()
    when (p.aspecto) {
        Aspecto.Neon -> { cuadro(Color(0xFFFF1FA8), 2 * u, 5 * u, 16 * u); cuadro(Color(0xFFFFB8E6), u, 2 * u, 15 * u) }
        Aspecto.Gatito -> cuadro(Color.White, -3.5f * u, 7 * u, l * 0.105f)
        Aspecto.Consola -> cuadro(Color(0xFF0F380F), -3 * u, 6 * u)
        Aspecto.Selva -> drawPath(Path().apply { val a = CornerRadius(l * 0.155f); val b = CornerRadius(l * 0.035f); addRoundRect(androidx.compose.ui.geometry.RoundRect(-2 * u, -2 * u, l + 2 * u, l + 2 * u, a, b, a, b)) }, Color(0xFF8ED45A), style = Stroke(5 * u))
        Aspecto.Cuaderno -> {
            cuadro(Color.White, -4.5f * u, 9 * u); cuadro(Color(0xFF1D2F78).copy(alpha = 0.18f), 0f, u)
            rotate(-4f, Offset(l / 2, 0f)) { drawRect(Color(0xFFFFF08A).copy(alpha = 0.88f), Offset(l / 2 - 38 * u, -11 * u), Size(76 * u, 22 * u)) }
        }
        Aspecto.Comic -> cuadro(NEGRO_COMIC, -2.5f * u, 5 * u, 4 * u)
        Aspecto.Casete -> withTransform({ scale(u, u, Offset.Zero); translate(0f, 47f) }) {
            val negro = Color(0xFF2B2320)
            drawRoundRect(negro, Offset(50f, 52f), Size(180f, 60f), CornerRadius(30f))
            drawCircle(Color(0xFF4B2F22), 29f, Offset(80f, 82f))
            for (x in listOf(80f, 200f)) translate(x, 82f) {
                drawCircle(Color(0xFFFFF8E6), 19f, Offset.Zero)
                repeat(6) { rotate(it * 60f + 15, Offset.Zero) { drawRect(negro, Offset(-2.6f, -18f), Size(5.2f, 9f)) } }
                drawCircle(negro, 7f, Offset.Zero)
            }
            drawPath(trazo("M62 186L76 146H204L218 186Z"), Color(0xFFDCC79B))
            for (x in listOf(98f, 182f)) drawCircle(Color(0xFF6B5A35), 5f, Offset(x, 170f))
        }
        Aspecto.Vinilo -> scale(l / 100f, l / 100f, Offset.Zero) {
            drawCircle(Color(0xFFE8E0D4), 2f, Offset(50f, 50f)); drawCircle(Color(0xFFC9C0B4), 8f, Offset(93f, 7f)); drawCircle(Color(0xFF8D8378), 4.5f, Offset(93f, 7f))
            drawPath(trazo("M93 7L92 52L78 72"), Color(0xFFE8E0D4), style = Stroke(2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            rotate(36f, Offset(76f, 74f)) { drawRoundRect(Color(0xFFE2B25B), Offset(72f, 68f), Size(8f, 12f), CornerRadius(1.6f)) }
        }
        else -> {}
    }
}

/** Barra de avance propia del aspecto. Falso si ese aspecto usa la onda de siempre, con sus colores. */
internal fun DrawScope.barraDeAvance(p: Paleta, avance: Float, crece: Float, niveles: (Int, Int) -> Float): Boolean {
    val a = p.aspecto ?: return false
    if (a == Aspecto.Vinilo) return false
    val u = 1.dp.toPx() * 1.05f
    val y = size.height / 2
    val borde = 6 * u
    val fin = size.width - borde
    val x = borde + (fin - borde) * avance
    fun raya(c: Color, desde: Float, hasta: Float, ancho: Float, efecto: PathEffect? = null) = drawLine(c, Offset(desde, y), Offset(hasta, y), ancho * u, StrokeCap.Round, efecto)
    fun onda(c: Color, hasta: Float, paso: Float, alto: Float, ancho: Float, picos: Boolean = false) {
        if (hasta <= borde) return
        val linea = Path().apply {
            moveTo(borde, y)
            var i = 0
            var k = borde
            while (k < hasta) { k = minOf(k + if (picos) paso else 2 * u, hasta); i++; lineTo(k, if (picos) y + (if (i % 2 == 0) alto else -alto) * u * (0.75f + 0.25f * sin(i * 1.7f)) else y + alto * u * sin((k - borde) / (paso * u) * 2 * PI.toFloat())) }
        }
        drawPath(linea, c, style = Stroke(ancho * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    when (a) {
        Aspecto.Neon -> {
            raya(Color(0xFF3A1C60), borde, fin, 7f)
            for (k in 3 downTo 1) raya(p.segundo.copy(alpha = 0.14f), borde, x, 9f + k * 5)
            raya(p.segundo, borde, x, 9f * crece); raya(Color(0xFFE6FDFF), borde, x, 3.4f)
        }
        Aspecto.Tribal -> {
            val n = 38; val w = size.width / n
            repeat(n) { i ->
                val h = (3 + 17 * niveles(i, n)) * u * crece; val izq = i * w + 1
                drawPath(Path().apply { moveTo(izq, y); lineTo(izq + w / 2 - 1, y - h); lineTo(izq + w - 2, y); lineTo(izq + w / 2 - 1, y + h); close() }, if ((i + 0.5f) / n <= avance) p.acento else Color(0xFF5A4A41))
            }
        }
        Aspecto.Gatito -> {
            raya(Color(0xFFF6B9D2), borde, fin, 6f); onda(p.acento, x, 18f, 4.5f, 4f)
            drawCircle(p.acento, 13 * u * crece, Offset(x, y))
            withTransform({ translate(x - 156 * u, y - 17 * u); scale(u, u, Offset.Zero) }) { drawPath(trazo("M145 13q11 -7 22 1M144 19q12 -8 24 0M149 26q8 -7 16 -2M151 7q-6 10 0 20M160 5q5 12 -1 24"), Color(0xFFFFC4DB), style = Stroke(1.8f)) }
        }
        Aspecto.Malecon -> { raya(Color.White.copy(alpha = 0.45f), x, fin, 4f); onda(Color(0xFFFFE59A), x, 30f, 5.5f, 5f); drawCircle(Color.White, 9 * u * crece, Offset(x, y)) }
        Aspecto.Consola -> {
            val n = 20; val w = size.width / n
            repeat(n) { i -> drawRect(if ((i + 0.5f) / n <= avance) p.texto else Color(0xFF7D9E10), Offset(i * w, y - 9 * u * crece), Size(w * 0.8f, 18 * u * crece)) }
        }
        Aspecto.Casete -> {
            drawRoundRect(p.riel, Offset(0f, y - 5 * u), Size(size.width, 10 * u), CornerRadius(2 * u)); drawRoundRect(p.acento, Offset(0f, y - 5 * u), Size(x, 10 * u), CornerRadius(2 * u))
            drawRoundRect(p.texto, Offset(x - 4 * u, y - 14 * u * crece), Size(8 * u, 28 * u * crece), CornerRadius(2 * u))
        }
        Aspecto.Espacio -> {
            drawLine(p.segundo.copy(alpha = 0.55f), Offset(borde, y), Offset(fin, y), 3 * u, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(u, 9 * u)))
            raya(Color(0xFFFFC078), borde, (x - 22 * u).coerceAtLeast(borde), 4f)
            withTransform({ translate(x - 153 * u, y - 17 * u); scale(u, u, Offset.Zero); scale(crece, crece, Offset(153f, 17f)) }) {
                drawPath(trazo("M134 17l-16 -5v10z"), Color(0xFFFF5A1F)); drawPath(trazo("M132 8h16q18 2 24 9q-6 7 -24 9h-16q4 -9 0 -18z"), Color.White)
                drawPath(trazo("M134 8l-7 -6h14l6 6zM134 26l-7 6h14l6 -6z"), Color(0xFFE8432E)); drawCircle(Color(0xFF0A6CFF), 4f, Offset(153f, 17f))
            }
        }
        Aspecto.Selva -> {
            raya(p.riel, borde, fin, 5f); raya(p.segundo, borde, x, 5f)
            var k = 0
            while (borde + (12 + k * 23) * u < x - 8 * u) {
                val hx = borde + (12 + k * 23) * u
                rotate(if (k % 2 == 1) 48f else -48f, Offset(hx, y)) { translate(hx, y) { scale(17 * u, 17 * u, Offset.Zero) { drawPath(trazo("M0 0C.25 -.42 .75 -.36 1 0C.75 .36 .25 .42 0 0Z"), p.segundo) } } }
                k++
            }
            repeat(5) { val g = it * 1.2566f - 1.57f; drawCircle(Color(0xFFFF5D8F), 6.2f * u * crece, Offset(x + 8 * u * cos(g), y + 8 * u * sin(g))) }
            drawCircle(Color(0xFFFFD34D), 4.4f * u, Offset(x, y))
        }
        Aspecto.OroNegro -> {
            raya(Color(0xFF4B3C1C), borde, fin, 2f); raya(ORO_MEDIO, borde, x, 3f)
            val r = 11 * u * crece
            val rombo = Path().apply { moveTo(x, y - r); lineTo(x + r, y); lineTo(x, y + r); lineTo(x - r, y); close() }
            drawPath(rombo, ORO_CLARO); drawPath(rombo, ORO_OSCURO, style = Stroke(1.2f * u))
        }
        Aspecto.Cuaderno -> { raya(p.riel, borde, fin, 3f); onda(TINTA, x, 3.2f * u, 7f, 2.4f, picos = true); drawCircle(TINTA, 4 * u * crece, Offset(x, y)) }
        Aspecto.Comic -> {
            val h = 20 * u * crece
            drawRoundRect(Color.White, Offset(2 * u, y - h / 2), Size(size.width - 4 * u, h), CornerRadius(3 * u))
            drawRect(p.acento, Offset(2 * u, y - h / 2), Size((x - 2 * u).coerceAtLeast(0f), h)); drawLine(NEGRO_COMIC, Offset(x, y - h / 2), Offset(x, y + h / 2), 4 * u)
            drawRoundRect(NEGRO_COMIC, Offset(2 * u, y - h / 2), Size(size.width - 4 * u, h), CornerRadius(3 * u), style = Stroke(4 * u))
        }
        Aspecto.Vinilo -> return false
        Aspecto.Enamorados, Aspecto.ParaMama, Aspecto.Carnaval, Aspecto.Brujas, Aspecto.Navidad, Aspecto.Medianoche -> avanceDeTemporada(a, p.riel, borde, x, fin, y, u, crece)
    }
    return true
}

internal fun Modifier.fondoDePlay(p: Paleta): Modifier = drawBehind { botonDePlay(p) }
