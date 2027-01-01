package org.arviko.music.ui

import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.PathParser
import org.arviko.music.data.Aspecto
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val VUELTA = (2 * PI).toFloat()
private const val CORAZON = "M0 .3C-.1 -.35 -1 -.3 -1 .28C-1 .75 -.35 1.05 0 1.4C.35 1.05 1 .75 1 .28C1 -.3 .1 -.35 0 .3Z"
private const val BOMBILLA = "M-3.6 1C-6.5 7 -3 14 0 16C3 14 6.5 7 3.6 1Z"
private val LUCES = longArrayOf(0xFFFFD23F, 0xFFFF5148, 0xFF3FC1FF, 0xFF6BE36B, 0xFFFF8FC4)
private val FIESTA = longArrayOf(0xFFFF5A36, 0xFFFFD23F, 0xFF19C6C0, 0xFFFF7FB0)

/* ---------- Fondos, en el lienzo de 360×740 ---------- */

private fun Trazo.relleno(d: String, x: Float, y: Float, s: Float, color: Long, giro: Float = 0f, alfa: Float = 1f, sy: Float = s) = camino(d).let { p -> en(x, y, s, giro, sy) { c.drawPath(p, lleno(color, alfa)) } }

private fun Trazo.clavel(x: Float, y: Float, s: Float, claro: Long, medio: Long, hondo: Long) = en(x, y, s) {
    val capas = listOf(Triple(1f, hondo, 13), Triple(.78f, medio, 11), Triple(.55f, claro, 9), Triple(.32f, hondo, 6))
    capas.forEachIndexed { k, (r, color, n) ->
        val p = android.graphics.Path()
        repeat(n * 3) { i ->
            val a = i / (n * 3f) * VUELTA + k * .3f; val q = r * floatArrayOf(1f, .93f, .84f)[i % 3]
            if (i == 0) p.moveTo(cos(a) * q, sin(a) * q) else p.lineTo(cos(a) * q, sin(a) * q)
        }
        c.drawPath(p.apply { close() }, lleno(color))
    }
}

private fun Trazo.hojaDeClavel(x: Float, y: Float, largo: Float, giro: Float, color: Long) = en(x, y, largo, giro) {
    c.drawPath(camino("M0 0C.25 -.34 .72 -.3 1 0C.72 .3 .25 .34 0 0Z"), lleno(color)); c.drawLine(0f, 0f, .9f, 0f, linea(0xFF3F7A55, .03f))
}

private fun Trazo.murcielago(x: Float, y: Float, s: Float, color: Long, giro: Float) =
    relleno("M0 -.35L.12 -.55L.2 -.3C.5 -.75 1.2 -.7 1.6 -.3C1.3 -.35 1.15 -.1 1.1 .1C.85 -.1 .6 0 .5 .25C.35 .05 .15 .15 0 .5C-.15 .15 -.35 .05 -.5 .25C-.6 0 -.85 -.1 -1.1 .1C-1.15 -.1 -1.3 -.35 -1.6 -.3C-1.2 -.7 -.5 -.75 -.2 -.3L-.12 -.55Z", x, y, s, color, giro)

private fun Trazo.copo(x: Float, y: Float, s: Float, alfa: Float) {
    val brazo = camino("M0 0V-1M0 -.6L.28 -.86M0 -.6L-.28 -.86")
    repeat(6) { en(x, y, s, it * 60f) { c.drawPath(brazo, linea(0xFFFFFFFF, .14f, alfa)) } }
}

private fun Trazo.pino(x: Float, y: Float, h: Float, color: Long) =
    relleno("M0 -1L.2 -.62H.1L.3 -.3H.14L.38 0H-.38L-.14 -.3H-.3L-.1 -.62H-.2Z", x, y, h, color)

private fun Trazo.bombilla(x: Float, y: Float, color: Long, s: Float) = en(x, y, s) {
    c.drawCircle(0f, 7f, 12f, lleno(color, .28f)); c.drawRoundRect(-2.6f, -4f, 2.6f, 1f, 1f, 1f, lleno(0xFF2C3A35))
    c.drawPath(camino(BOMBILLA), lleno(color)); c.drawPath(camino("M-1.6 4Q-2.6 7 -1.4 10"), linea(0xFFFFFFFF, 1.2f, .7f))
}

private fun Trazo.fuego(x: Float, y: Float, r: Float, uno: Long, dos: Long, n: Int = 18, alfa: Float = 1f) = en(x, y) {
    c.drawCircle(0f, 0f, r * .5f, lleno(uno, .12f * alfa))
    repeat(n) { i ->
        val a = i * VUELTA / n; val k = if (i % 2 == 1) .78f else 1f
        val p = android.graphics.Path().apply { moveTo(cos(a) * r * .22f, sin(a) * r * .22f); quadTo(cos(a) * r * .7f * k, sin(a) * r * .7f * k - r * .06f, cos(a) * r * k, sin(a) * r * k + r * .1f) }
        c.drawPath(p, linea(if (i % 2 == 1) dos else uno, r * .028f + .5f, alfa))
        c.drawCircle(cos(a) * r * k, sin(a) * r * k + r * .1f, r * .035f + .6f, lleno(0xFFFFFFFF, alfa))
        c.drawCircle(cos(a + .17f) * r * .55f, sin(a + .17f) * r * .55f, r * .02f + .5f, lleno(dos, alfa))
    }
    c.drawCircle(0f, 0f, r * .06f, lleno(0xFFFFFFFF, alfa))
}

private fun Trazo.confeti(n: Int, desdeY: Float, alfa: Float, semilla: Int) {
    val r = Random(semilla)
    repeat(n) { en(r.nextFloat() * 360, desdeY + r.nextFloat() * (740 - desdeY), giro = r.nextFloat() * 180) { c.drawRect(0f, 0f, 4 + r.nextFloat() * 5, 3 + r.nextFloat() * 3, lleno(FIESTA[r.nextInt(4)], alfa)) } }
}

private fun Trazo.nieve(n: Int, hasta: Float, semilla: Int) { val r = Random(semilla); repeat(n) { c.drawCircle(r.nextFloat() * 360, r.nextFloat() * hasta, 1 + r.nextFloat() * 2.2f, lleno(0xFFFFFFFF, .22f + r.nextFloat() * .55f)) } }

internal fun Trazo.decorarTemporada(a: Aspecto, lista: Boolean) {
    when (a) {
        Aspecto.Enamorados -> {
            val r = Random(if (lista) 11 else 5)
            if (lista) degradado(0f to 0xFF8E1232, 1f to 0xFF3C0512)
            else c.drawRect(0f, 0f, 360f, 740f, lleno(0xFF000000).apply { shader = RadialGradient(180f, 266f, 480f, intArrayOf(0xFFB0193F.toInt(), 0xFF730D2A.toInt(), 0xFF38040F.toInt()), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP) })
            repeat(if (lista) 22 else 16) { relleno(CORAZON, r.nextFloat() * 360, r.nextFloat() * 700, 5 + r.nextFloat() * 16, 0xFFFF8FA3, r.nextFloat() * 60 - 30, .08f + r.nextFloat() * .15f) }
            if (!lista) repeat(20) { (5 + r.nextFloat() * 6).let { s -> relleno("M0 -1C.9 -.7 .8 .6 0 1C-.8 .6 -.9 -.7 0 -1Z", r.nextFloat() * 360, 430 + r.nextFloat() * 300, s * .7f, longArrayOf(0xFFE8274B, 0xFFFF6F86, 0xFFC4153F)[r.nextInt(3)], r.nextFloat() * 360, sy = s) } }
        }
        Aspecto.ParaMama -> {
            todo(0xFFFFF6EA)
            if (lista) {
                hojaDeClavel(330f, 596f, 60f, 200f, 0xFF7FB38A); hojaDeClavel(352f, 570f, 56f, 250f, 0xFF5E9A72)
                clavel(338f, 588f, 30f, 0xFFF0708C, 0xFFE2506F, 0xFFC93A5A); clavel(296f, 602f, 18f, 0xFFFFD5DD, 0xFFFFB7C5, 0xFFF698AC)
            } else {
                c.drawRect(12f, 12f, 348f, 728f, linea(0xFFE9A3A8, 1.6f).apply { pathEffect = android.graphics.DashPathEffect(floatArrayOf(7f, 5f), 0f); strokeCap = Paint.Cap.BUTT })
                listOf(Triple(352f, 500f, -160f), Triple(318f, 530f, -30f), Triple(356f, 520f, -250f), Triple(276f, 526f, 10f)).forEachIndexed { i, (x, y, g) -> hojaDeClavel(x, y, 58f, g, if (i % 2 == 1) 0xFF7FB38A else 0xFF5E9A72) }
                clavel(334f, 508f, 32f, 0xFFF0708C, 0xFFE2506F, 0xFFC93A5A); clavel(18f, 742f, 27f, 0xFFFFB26B, 0xFFF7953F, 0xFFDE7A25)
                clavel(290f, 522f, 20f, 0xFFFFD5DD, 0xFFFFB7C5, 0xFFF698AC); clavel(346f, 744f, 24f, 0xFFFFFFFF, 0xFFFFE4E0, 0xFFF6CDC6)
            }
        }
        Aspecto.Carnaval -> {
            if (lista) { degradado(0f to 0xFF041A33, 1f to 0xFF07546A); confeti(44, 0f, .6f, 44); return }
            degradado(0f to 0xFF041A33, .55f to 0xFF07546A, 1f to 0xFF0A7A7A)
            c.drawPath(camino("M-10 456Q180 510 370 456"), linea(0xFFFFF8E3, 1.4f, .8f))
            repeat(13) { i -> val u = (i + .5f) / 13; relleno("M-10 0h20l-10 21z", -10 + 380 * u, 456 + 108 * u * (1 - u), 1f, longArrayOf(0xFFFF5A36, 0xFFFFD23F, 0xFF19C6C0, 0xFFFF7FB0, 0xFFFFFFFF)[i % 5]) }
            confeti(46, 130f, .8f, 31)
            for ((x, lado, color) in listOf(Triple(-10f, 26, 0xFFFFD23F), Triple(370f, -26, 0xFFFF5A36))) c.drawPath(camino("M$x 480" + "q$lado 14 0 28t0 0".repeat(9)), linea(color, 7f))
        }
        Aspecto.Brujas -> {
            if (lista) {
                degradado(0f to 0xFF1A0B2A, 1f to 0xFF4B1B3E); c.drawCircle(322f, 604f, 54f, lleno(0xFFFF9A3C, .85f))
                murcielago(60f, 430f, 40f, 0xFF26112F, -8f); murcielago(290f, 596f, 22f, 0xFF160A1E, 10f); return
            }
            degradado(0f to 0xFF1A0B2A, .6f to 0xFF4B1B3E, 1f to 0xFF8A3218)
            en(6f, 338f, .96f) {
                c.drawCircle(290f, 150f, 98f, lleno(0xFFFF9A3C, .16f)); c.drawCircle(290f, 150f, 78f, lleno(0xFFFF9A3C))
                c.drawCircle(268f, 128f, 12f, lleno(0xFFE57F22)); c.drawCircle(316f, 170f, 17f, lleno(0xFFE57F22)); c.drawCircle(300f, 112f, 7f, lleno(0xFFE57F22))
                murcielago(250f, 96f, 24f, 0xFF160A1E, -8f)
            }
            murcielago(26f, 474f, 18f, 0xFF160A1E, -12f)
            for (d in listOf("M0 640Q90 606 180 636T360 620V740H0Z", "M24 640V588q0 -13 13 -13t13 13v52zM312 636v-46h-9v-9h9v-10h9v10h9v9h-9v46z", "M344 640L338 520L322 486L338 500L336 460L346 500L364 470V640Z")) c.drawPath(camino(d), lleno(0xFF12071A))
        }
        Aspecto.Navidad -> {
            if (lista) {
                degradado(0f to 0xFF04211B, 1f to 0xFF0B4636); nieve(26, 740f, 18)
                c.drawPath(camino("M-10 0Q90 34 180 6T370 0"), linea(0xFF0C3528, 2f))
                listOf(20f to 10f, 70f to 18f, 120f to 17f, 170f to 8f, 220f to 4f, 270f to 4f, 320f to 3f).forEachIndexed { i, (x, y) -> bombilla(x, y, LUCES[i % 5], .8f) }
                return
            }
            degradado(0f to 0xFF04211B, .6f to 0xFF0B4636, 1f to 0xFF12604A); nieve(26, 640f, 8)
            val r = Random(77); repeat(9) { copo(r.nextFloat() * 360, 60 + r.nextFloat() * 560, 6 + r.nextFloat() * 7, .25f + r.nextFloat() * .4f) }
            pino(46f, 728f, 190f, 0xFF06291F); pino(318f, 724f, 235f, 0xFF06291F); pino(112f, 728f, 100f, 0xFF0A3A2C); pino(252f, 728f, 120f, 0xFF0A3A2C)
            c.drawPath(camino("M0 726Q90 708 180 722T360 714V740H0Z"), lleno(0xFFF3FAFF))
            c.drawPath(camino("M-10 34Q90 82 180 40T370 34"), linea(0xFF0C3528, 2f))
            listOf(10f to 45f, 50f to 58f, 92f to 61f, 134f to 54f, 176f to 42f, 220f to 31f, 264f to 28f, 308f to 32f, 348f to 34f).forEachIndexed { i, (x, y) -> bombilla(x, y, LUCES[i % 5], 1.05f) }
        }
        Aspecto.Medianoche -> {
            if (lista) {
                degradado(0f to 0xFF050920, 1f to 0xFF1A2A6B)
                fuego(320f, 190f, 84f, 0xFFFFD27A, 0xFFFF9A3C, 20, .5f); fuego(40f, 560f, 90f, 0xFF5BD6FF, 0xFFD6F6FF, 18, .35f); fuego(330f, 470f, 70f, 0xFFFF7E9D, 0xFFFFD0DA, 18, .4f); return
            }
            degradado(0f to 0xFF050920, .7f to 0xFF1A2A6B, 1f to 0xFF3A3F86)
            val r = Random(3); repeat(60) { c.drawCircle(r.nextFloat() * 360, r.nextFloat() * 520, .4f + r.nextFloat(), lleno(0xFFFFFFFF, .3f + r.nextFloat() * .6f)) }
            fuego(24f, 150f, 60f, 0xFFFFD27A, 0xFFFF9A3C); fuego(318f, 128f, 74f, 0xFFFF7E9D, 0xFFFFD0DA, 22); fuego(312f, 482f, 56f, 0xFF5BD6FF, 0xFFD6F6FF)
            en(0f, 62f) {
                c.drawPath(camino("M0 640V596H22V570H46V604H64V552H74V540H84V552H96V612H118V578H150V600H168V540C168 520 196 520 196 540V600H214V566H244V610H262V584H290V556H312V600H334V580H360V640Z"), lleno(0xFF050A1F))
                repeat(34) { val x = 6 + r.nextFloat() * 346; val y = 600 + r.nextFloat() * 34; c.drawRect(x, y, x + 2.6f, y + 3.6f, lleno(0xFFFFD27A, .4f + r.nextFloat() * .6f)) }
                c.drawRect(0f, 640f, 360f, 740f, lleno(0xFF0A1638))
                repeat(26) { val x = r.nextFloat() * 340; val y = 648 + r.nextFloat() * 28; c.drawLine(x, y, x + 8 + r.nextFloat() * 34, y, linea(longArrayOf(0xFFFFD27A, 0xFFFF7E9D, 0xFF5BD6FF)[r.nextInt(3)], 1.6f, .2f + r.nextFloat() * .5f)) }
            }
        }
        else -> {}
    }
}

/* ---------- Portada, botón y avance ---------- */

private fun p(d: String): Path = PathParser().parsePathString(d).toPath()

private object De {
    val corazon = p(CORAZON); val brilloCorazon = p("M-.8 .1C-.78 -.1 -.6 -.14 -.45 -.1")
    val sello = p(buildString {
        val n = 15; val paso = 280f / n; val r = paso * .3f; val q = paso / 2 - r
        append("M0 0")
        repeat(n) { append("h${q}a$r $r 0 0 0 ${2 * r} 0h$q") }; repeat(n) { append("v${q}a$r $r 0 0 0 0 ${2 * r}v$q") }
        repeat(n) { append("h${-q}a$r $r 0 0 0 ${-2 * r} 0h${-q}") }; repeat(n) { append("v${-q}a$r $r 0 0 0 0 ${-2 * r}v${-q}") }
        append("Z")
    })
    val olas = p("M136 24q9 -8 18 0t18 0M134 38q9 -8 18 0t18 0M134 52q9 -8 18 0t18 0M136 66q9 -8 18 0t18 0")
    val baba = p("M-6 14Q-6 0 8 0H272Q286 0 286 14V44Q286 56 277 56T268 44Q268 28 258 28T248 42V80Q248 92 238 92T228 80V40Q228 26 217 26T206 38Q206 48 197 48T188 38Q188 22 176 22T164 36V58Q164 70 154 70T144 58V36Q144 24 133 24T122 36Q122 44 113 44T104 36Q104 22 92 22T80 38V98Q80 110 70 110T60 98V42Q60 28 48 28T36 40V56Q36 66 27 66T18 56V40Q18 30 8 30T-6 40Z")
    val brilloBaba = p("M14 9H120M134 9h10M66 50v34M234 46v20M150 34v16")
    val colas = p("M0 0C-20 34 -34 52 -52 62L-34 66L-32 82C-14 62 -2 34 0 0ZM0 0C16 36 26 54 46 66L28 68L24 84C10 62 0 34 0 0Z")
    val lazo = p("M0 0C-16 -44 -70 -48 -72 -16C-74 12 -26 18 0 0ZM0 0C16 -44 70 -48 72 -16C74 12 26 18 0 0Z")
    val dentroDelLazo = p("M-6 -3C-24 -28 -54 -30 -56 -14C-56 2 -28 6 -6 -3ZM6 -3C24 -28 54 -30 56 -14C56 2 28 6 6 -3Z")
    val flor = Path().apply { repeat(72) { i -> val a = i / 72f * VUELTA; val q = .46f + .04f * cos(a * 12); val x = .5f + q * cos(a); val y = .5f + q * sin(a); if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }
    val rabo = p("M-4 -34Q-6 -50 8 -54L13 -48Q5 -44 6 -34Z"); val brilloCalabaza = p("M-30 -14Q-24 -26 -16 -28M14 -28Q24 -26 30 -14")
    val franjas = p("M-39 9Q0 27 39 9L37 16Q0 36 -37 16ZM-39 -9Q0 9 39 -9L37 -16Q0 2 -37 -16Z"); val brilloBola = p("M-26 -18Q-20 -28 -10 -31")
    val plumas = p("M-146 0l-8 -9h13l8 9l-8 9h-13z"); val plumasClaras = p("M-135 0l-7 -9h10l7 9l-7 9h-10z")
    val hilo = p("M-10 0Q6 13 16 -7"); val aguja = p("M0 -2.6L34 -.6Q38 0 34 .6L0 2.6Q-5 0 0 -2.6Z")
    val palo = p("M-3 9L-1 -4H1L3 9Z")
    val fantasma = p("M-14 11V-5Q-14 -18 0 -18T14 -5V11L9 7L4.600 11L0 7L-4.600 11L-9 7Z")
    val bombilla = p(BOMBILLA); val brilloBombilla = p("M-1.6 4Q-2.6 7 -1.4 10")
}

// Escala del corazón: su dibujo ocupa 2,24 de ancho contando el borde dorado, pegado al borde de arriba de la portada.
private const val ESCALA_CORAZON = 1 / 2.24f
private const val ALTO_CORAZON = .11f
private const val HUECO_SELLO = 19f / 280
private const val HUECO_FAROLAS = 15f / 280
private const val HUECO_RELOJ = .105f

internal val FormaCorazon = GenericShape { s, _ ->
    val k = s.width * ESCALA_CORAZON; val x = s.width / 2; val y = s.width * ALTO_CORAZON
    moveTo(x, y + .3f * k)
    cubicTo(x - .1f * k, y - .35f * k, x - k, y - .3f * k, x - k, y + .28f * k); cubicTo(x - k, y + .75f * k, x - .35f * k, y + 1.05f * k, x, y + 1.4f * k)
    cubicTo(x + .35f * k, y + 1.05f * k, x + k, y + .75f * k, x + k, y + .28f * k); cubicTo(x + k, y - .3f * k, x + .1f * k, y - .35f * k, x, y + .3f * k); close()
}
private fun metida(hueco: Float, esquina: Float) = GenericShape { s, _ -> addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(s.width * hueco, s.width * hueco, s.width * (1 - hueco), s.width * (1 - hueco)), CornerRadius(s.width * esquina))) }
internal val DentroDelSello = metida(HUECO_SELLO, 0f)
internal val EntreFarolas = metida(HUECO_FAROLAS, 8f / 280)
internal val DentroDelReloj = GenericShape { s, _ -> addOval(Rect(s.width * HUECO_RELOJ, s.width * HUECO_RELOJ, s.width * (1 - HUECO_RELOJ), s.width * (1 - HUECO_RELOJ))) }

private val LETRA_DE_SELLO = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF33415F.toInt(); typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }

/** Falso si el aspecto no es de temporada. [portada] dibuja la foto, ya recortada con su forma. */
internal fun DrawScope.marcoDeTemporada(a: Aspecto?, portada: () -> Unit): Boolean {
    val l = size.width; val u = l / 280f
    fun enU(hacer: DrawScope.() -> Unit) = scale(u, u, Offset.Zero, hacer)
    when (a) {
        Aspecto.Enamorados -> {
            fun enCorazon(hacer: DrawScope.() -> Unit) = withTransform({ translate(l / 2, l * ALTO_CORAZON); scale(l * ESCALA_CORAZON, l * ESCALA_CORAZON, Offset.Zero) }) { hacer() }
            enCorazon { drawPath(De.corazon, Color(0xFFFFD9A0), style = Stroke(.14f, join = StrokeJoin.Round)); drawPath(De.corazon, Color(0xFFC4153F), style = Stroke(.09f)) }
            portada()
            enCorazon { drawPath(De.brilloCorazon, Color.White.copy(alpha = .75f), style = Stroke(.06f, cap = StrokeCap.Round)) }
        }
        Aspecto.ParaMama -> rotate(-1.6f, Offset(l / 2, l / 2)) {
            enU { translate(2f, 6f) { drawPath(De.sello, Color(0x337A4B3B)) }; drawPath(De.sello, Color.White) }
            portada()
            enU {
                val tinta = Color(0xFF33415F).copy(alpha = .72f)
                drawCircle(tinta, 34f, Offset(236f, 44f), style = Stroke(2.6f)); drawCircle(tinta, 24f, Offset(236f, 44f), style = Stroke(2.6f)); drawPath(De.olas, tinta, style = Stroke(2.6f, cap = StrokeCap.Round))
                drawIntoCanvas { c -> LETRA_DE_SELLO.textSize = 11f; c.nativeCanvas.drawText("MAMÁ", 236f, 42f, LETRA_DE_SELLO); LETRA_DE_SELLO.textSize = 10f; c.nativeCanvas.drawText("MAYO", 236f, 54f, LETRA_DE_SELLO) }
            }
        }
        Aspecto.Carnaval -> {
            enU {
                drawRoundRect(Color(0xFFC81E3A), Offset.Zero, Size(280f, 280f), CornerRadius(22f)); drawRoundRect(Color(0xFFFFD23F), Offset(1f, 1f), Size(278f, 278f), CornerRadius(21f), style = Stroke(2f))
                repeat(48) { i ->
                    val q = 14 + (i % 12) * 22.9f
                    val c = when (i / 12) { 0 -> Offset(q, 8f); 1 -> Offset(272f, q); 2 -> Offset(280 - q, 272f); else -> Offset(8f, 280 - q) }
                    drawCircle(Color(0xFFFFE27A).copy(alpha = if (i % 2 == 1) .16f else .4f), 6.4f, c); drawCircle(if (i % 2 == 1) Color(0xFFFFB52E) else Color(0xFFFFF7CF), 3.8f, c)
                }
            }
            portada()
        }
        Aspecto.Brujas -> {
            enU {
                for (k in 4 downTo 1) drawRoundRect(Color(0xFF7BE04A).copy(alpha = .07f), Offset(-6f, -6f), Size(292f, 292f), CornerRadius(20f), style = Stroke(k * 7f))
                drawRoundRect(Color(0xFF7BE04A), Offset(-6f, -6f), Size(292f, 292f), CornerRadius(20f)); drawRoundRect(Color(0xFF1A0B22), Offset(-4f, -4f), Size(288f, 288f), CornerRadius(18f))
            }
            portada()
            withTransform({ scale(u, u, Offset.Zero); translate(0f, -6f) }) { drawPath(De.baba, Color(0xFF7BE04A)); drawPath(De.brilloBaba, Color(0xFFD6FF9C), style = Stroke(4f, cap = StrokeCap.Round)) }
        }
        Aspecto.Navidad -> {
            portada()
            enU {
                val rojo = Color(0xFFD7263D); val oro = Color(0xFFFFD98A)
                drawRect(rojo, Offset(206f, 0f), Size(26f, 280f)); for (x in listOf(210f, 224f)) drawRect(oro, Offset(x, 0f), Size(4f, 280f))
                drawRect(rojo, Offset(0f, 48f), Size(280f, 26f)); for (y in listOf(52f, 66f)) drawRect(oro, Offset(0f, y), Size(280f, 4f))
                translate(219f, 61f) {
                    drawPath(De.colas, Color(0xFFA9142C)); drawPath(De.lazo, Color(0xFFE8384F)); drawPath(De.dentroDelLazo, Color(0xFFA9142C))
                    drawRoundRect(Color(0xFFFF6A7C), Offset(-12f, -12f), Size(24f, 24f), CornerRadius(8f))
                }
            }
        }
        Aspecto.Medianoche -> {
            val oro = Color(0xFFF6C65B); val claro = Color(0xFFFFE9B0); val noche = Color(0xFF0B1334)
            fun enReloj(hacer: DrawScope.() -> Unit) = withTransform({ scale(l / 100, l / 100, Offset.Zero); translate(50f, 50f) }) { hacer() }
            enReloj {
                for (k in 3 downTo 1) drawCircle(oro.copy(alpha = .08f), 49f + k * 1.8f, Offset.Zero)
                drawCircle(noche, 49.2f, Offset.Zero); drawCircle(oro, 48.6f, Offset.Zero, style = Stroke(1.6f)); drawCircle(oro, 40.6f, Offset.Zero, style = Stroke(.7f))
                repeat(60) { i -> rotate(i * 6f, Offset.Zero) { if (i % 5 == 0) drawLine(claro, Offset(0f, -46.6f), Offset(0f, -42.4f), if (i % 15 == 0) 2.4f else 1.3f) else drawLine(oro, Offset(0f, -46.6f), Offset(0f, -45.2f), .5f) } }
            }
            portada()
            enReloj {
                for ((color, mas) in listOf(noche to 1.7f, claro to 0f)) { drawLine(color, Offset(0f, 4f), Offset(0f, -24f), 2.8f + mas, StrokeCap.Round); drawLine(color, Offset(1f, 6f), Offset(-4.6f, -36f), 2f + mas, StrokeCap.Round) }
                drawCircle(oro, 3.2f, Offset.Zero); drawCircle(noche, 3.2f, Offset.Zero, style = Stroke(.8f))
            }
        }
        else -> return false
    }
    return true
}

internal fun DrawScope.botonDeTemporada(a: Aspecto?): Boolean {
    val l = size.minDimension
    fun enCien(cy: Float, hacer: DrawScope.() -> Unit) = withTransform({ scale(l / 100, l / 100, Offset.Zero); translate(50f, cy) }) { hacer() }
    when (a) {
        Aspecto.Enamorados -> {
            drawCircle(Color(0xFFFFC98A)); drawCircle(Brush.radialGradient(0f to Color(0xFFFF8FA0), .48f to Color(0xFFE0244A), 1f to Color(0xFF9C0F30), center = Offset(l * .36f, l * .28f), radius = l * .85f), l * .465f)
        }
        Aspecto.ParaMama -> scale(l, l, Offset.Zero) { drawPath(De.flor, Color(0xFFD8456B)) }
        Aspecto.Carnaval -> for ((r, c) in listOf(.5f to 0xFFFFD23F, .48f to 0xFFC81E3A, .42f to 0xFFD9B377, .39f to 0xFFFFF3D2)) drawCircle(Color(c), l * r)
        Aspecto.Brujas -> enCien(50f) {
            drawPath(De.rabo, Color(0xFF5E9A3A))
            for (x in listOf(-24f, 24f)) drawOval(Color(0xFFE8620E), Offset(x - 22, -31f), Size(44f, 70f))
            drawOval(Color(0xFFFF7A1A), Offset(-24f, -34f), Size(48f, 76f)); drawPath(De.brilloCalabaza, Color(0xFFFFB56B), style = Stroke(3f, cap = StrokeCap.Round))
        }
        Aspecto.Navidad -> enCien(56f) {
            val oro = Color(0xFFFFD98A)
            drawArc(oro, 180f, 180f, false, Offset(-5f, -55f), Size(10f, 12f), style = Stroke(3f)); drawRoundRect(oro, Offset(-8f, -49f), Size(16f, 11f), CornerRadius(3f))
            drawCircle(Color(0xFFD7263D), 40f, Offset.Zero); drawPath(De.franjas, oro.copy(alpha = .55f)); drawPath(De.brilloBola, Color.White.copy(alpha = .8f), style = Stroke(5f, cap = StrokeCap.Round))
        }
        Aspecto.Medianoche -> { drawCircle(Color(0xFFF6C65B).copy(alpha = .22f), l * .5f); drawCircle(Brush.radialGradient(0f to Color(0xFFFFF1C4), .52f to Color(0xFFF6C65B), 1f to Color(0xFFB27C1E), center = Offset(l * .35f, l * .28f), radius = l * .9f), l * .46f) }
        else -> return false
    }
    return true
}

/** [u] es el tamaño de una unidad del dibujo, [x] donde va la canción, y todo se centra en [y]. */
internal fun DrawScope.avanceDeTemporada(a: Aspecto, riel: Color, borde: Float, x: Float, fin: Float, y: Float, u: Float, crece: Float) {
    fun raya(c: Color, desde: Float, hasta: Float, ancho: Float, efecto: PathEffect? = null) { if (hasta > desde) drawLine(c, Offset(desde, y), Offset(hasta, y), ancho * u, StrokeCap.Round, efecto) }
    fun aqui(px: Float, s: Float = u, hacer: DrawScope.() -> Unit) = withTransform({ translate(px, y); scale(s, s, Offset.Zero) }) { hacer() }
    when (a) {
        Aspecto.Enamorados -> {
            raya(riel, borde, fin, 4f); raya(Color(0xFFFFC98A), borde, x, 4f)
            aqui(borde + 150 * u) { drawPath(De.plumas, Color(0xFFFF6F86)); drawPath(De.plumasClaras, Color(0xFFFFF1EC)) }
            aqui(x, 15 * u * crece) { translate(0f, -.6f) { drawPath(De.corazon, Color(0xFFFF4D6D)); drawPath(De.brilloCorazon, Color.White, style = Stroke(.13f, cap = StrokeCap.Round)) } }
        }
        Aspecto.ParaMama -> {
            raya(riel, x, fin, 3f, PathEffect.dashPathEffect(floatArrayOf(.1f * u, 8 * u)))
            var i = 0
            while (borde + (4 + i * 11.4f) * u < x - 4 * u) {
                val q = borde + (4 + i * 11.4f) * u; val c = if (i % 3 == 1) Color(0xFFF7953F) else Color(0xFFD8456B); val r = 4 * u
                drawLine(c, Offset(q - r, y - r), Offset(q + r, y + r), 2.6f * u, StrokeCap.Round); drawLine(c, Offset(q + r, y - r), Offset(q - r, y + r), 2.6f * u, StrokeCap.Round); i++
            }
            // Cerca del final la aguja se queda dentro de la barra.
            aqui(minOf(x, fin - 36 * u)) { drawPath(De.hilo, Color(0xFFD8456B), style = Stroke(2f, cap = StrokeCap.Round)); scale(crece, crece, Offset.Zero) { rotate(-14f, Offset.Zero) { drawPath(De.aguja, Color(0xFF7E8BA0)); drawLine(Color(0xFFFFF6EA), Offset(3f, 0f), Offset(10f, 0f), 1.6f) } } }
        }
        Aspecto.Carnaval -> {
            raya(riel, borde, fin, 5f)
            for ((k, c) in listOf(0xFFFF5A36, 0xFFFFD23F, 0xFF19C6C0).withIndex()) {
                val linea = Path(); var q = borde; linea.moveTo(q, y + (k - 1) * 3.6f * u)
                while (q < x) { q = minOf(q + 2 * u, x); linea.lineTo(q, y + (k - 1) * 3.6f * u - 11 * u * sin((q - borde) / (30 * u) * VUELTA)) }
                drawPath(linea, Color(c), style = Stroke(3.4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            aqui(x, u * crece) { drawPath(De.palo, Color.White); drawCircle(Color(0xFFFFD23F), 10f, Offset(0f, -6f)); drawCircle(Color(0xFFFF5A36), 10f, Offset(0f, -6f), style = Stroke(2.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f)))) }
        }
        Aspecto.Brujas -> {
            val verde = Color(0xFF7BE04A); raya(riel, borde, fin, 4f); raya(verde, borde, x, 7f)
            var i = 0
            while (borde + (16 + i * 31) * u < x - 18 * u) { val h = floatArrayOf(8f, 13f, 7f, 15f)[i % 4] * u; drawRoundRect(verde, Offset(borde + (12 + i * 31) * u, y), Size(8 * u, h), CornerRadius(4 * u)); i++ }
            aqui(x, u * crece) { drawPath(De.fantasma, Color.White); val ojo = Color(0xFF160A1E); drawCircle(ojo, 2.3f, Offset(-4.8f, -6f)); drawCircle(ojo, 2.3f, Offset(4.8f, -6f)); drawOval(ojo, Offset(-2f, -2.8f), Size(4f, 5.6f)) }
        }
        Aspecto.Navidad -> {
            fun cable(q: Float) = y - 7 * u - 4 * u * sin((q - borde) / (150 * u) * VUELTA)
            val hilo = Path(); var q = borde; hilo.moveTo(q, cable(q)); while (q < fin) { q = minOf(q + 4 * u, fin); hilo.lineTo(q, cable(q)) }
            drawPath(hilo, Color(0xFF2C6A55), style = Stroke(2.4f * u))
            val n = ((fin - borde) / (23 * u)).toInt().coerceAtLeast(2); val paso = (fin - borde - 12 * u) / (n - 1)
            repeat(n) { i ->
                val bx = borde + 6 * u + i * paso; val si = bx <= x; val color = if (si) Color(LUCES[i % 5]) else Color(0xFF3B7562)
                withTransform({ translate(bx, cable(bx) + 3 * u); scale(u * if (si) 1.02f * crece else .86f, u * if (si) 1.02f * crece else .86f, Offset.Zero) }) {
                    if (si) drawCircle(color.copy(alpha = .28f), 12f, Offset(0f, 7f))
                    drawRoundRect(Color(0xFF2C3A35), Offset(-2.6f, -4f), Size(5.2f, 5f), CornerRadius(1f)); drawPath(De.bombilla, color); drawPath(De.brilloBombilla, Color.White.copy(alpha = .7f), style = Stroke(1.2f, cap = StrokeCap.Round))
                }
            }
        }
        Aspecto.Medianoche -> {
            raya(Color(0xFF6C78A8), x, fin, 3.4f, PathEffect.dashPathEffect(floatArrayOf(6 * u, 7 * u)))
            if (x > borde) drawLine(Brush.horizontalGradient(listOf(Color(0x1AF6C65B), Color(0xFFFFE9B0)), borde, x), Offset(borde, y), Offset(x, y), 3 * u, StrokeCap.Round)
            val r = Random(9); repeat(18) { val px = x - (4 + r.nextFloat() * 118) * u; val py = y + (r.nextFloat() * 22 - 11) * u; val g = (.7f + r.nextFloat() * 1.6f) * u; val c = Color(longArrayOf(0xFFFFD27A, 0xFFFF7E9D, 0xFF5BD6FF)[r.nextInt(3)]); if (px > borde) drawCircle(c, g, Offset(px, py)) }
            aqui(x, 19 * u * crece) {
                repeat(12) { i -> val g = i * VUELTA / 12; val k = if (i % 2 == 1) .78f else 1f; val punta = Offset(cos(g) * k, sin(g) * k); drawLine(if (i % 2 == 1) Color.White else Color(0xFFFFD27A), punta * .22f, punta, .055f, StrokeCap.Round); drawCircle(Color.White, .065f, punta) }
                drawCircle(Color.White, .14f, Offset.Zero)
            }
        }
        else -> {}
    }
}
