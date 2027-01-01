package org.arviko.music.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onVisibilityChanged
import org.arviko.music.data.Accesorio
import org.arviko.music.data.OndaApp
import org.arviko.music.player.Pulso
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

private fun trazoDe(d: String) = PathParser().parsePathString(d).toPath()

private object Piezas {
    val pua = trazoDe("M-11 -15Q0 -20 11 -15Q13 0 0 16Q-13 0 -11 -15Z")
    val tabla = trazoDe("M-24 0Q0 7 26 -5Q20 3 0 4.5Q-16 5 -24 0Z")
    val carro = trazoDe("M-32 -2V-9Q-31 -15 -24 -15H-15Q-11 -25 -4 -25H8Q14 -25 18 -15L28 -13Q34 -12 34 -5V-2Z")
    val cristales = trazoDe("M-11 -15Q-8 -22 -3 -22H1V-15ZM4 -22H8Q11 -22 14 -15H4Z")
}

private val AGUA = Color(0xFF2496FF); private val AGUA_HONDA = Color(0xFF0E5FD0); private val CELESTE = Color(0xFF7DB2FF)
private val DORADO = Color(0xFFFFC94D); private val ROSADO = Color(0xFFFF7FB0); private val CIAN = Color(0xFF1BD8F0); private val PLATA = Color(0xFFC8D2E6); private val TINTA = Color(0xFF0B1020)
private val LUCES = arrayOf(Color(0xFF1BC8FF), Color(0xFF1BC8FF), Color(0xFF4CE08A), Color(0xFFC9E84B), Color(0xFFFFC94D), Color(0xFFFF5C5C))
private val POMPAS = arrayOf(Color(0xFF37B6FF), Color(0xFF5AE0F2), Color(0xFF8CC8FF))

/** Dibuja en dp las ondas que se consiguen en la tienda. Guarda sus trazos para no crear uno por cuadro. */
internal class PintorOnda {
    private val trazo = Path()
    private val arviko = PintorArviko()
    private lateinit var d: DrawScope

    fun vestir(traje: Traje?, accesorios: Set<Accesorio>) = arviko.vestir(traje, accesorios.map(PRENDAS::getValue))

    private inline fun curva(a: Float, b: Float, paso: Float, y: (Float) -> Float): Path {
        trazo.rewind(); trazo.moveTo(a, y(a)); var i = a
        while (i < b) { i = minOf(i + paso, b); trazo.lineTo(i, y(i)) }
        return trazo
    }
    private fun raya(p: Path, c: Color, ancho: Float, alfa: Float = 1f) = d.drawPath(p, c, alfa, Stroke(ancho, cap = StrokeCap.Round, join = StrokeJoin.Round))
    private fun recta(c: Color, x0: Float, x1: Float, y: Float, ancho: Float) { if (x1 > x0) d.drawLine(c, Offset(x0, y), Offset(x1, y), ancho, StrokeCap.Round) }
    private fun bola(x: Float, y: Float, r: Float, c: Color, alfa: Float = 1f) = d.drawCircle(c, r, Offset(x, y), alfa)
    private fun caja(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color, alfa: Float = 1f) = d.drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(r), alpha = alfa)

    /**
     * [p]: avance de 0 a 1. [t]: segundos que lleva moviéndose. [luz]: de 1 a 0 tras cada golpe de la música.
     * [nivel] da la altura de la canción en cada parte, de 0 a 1.
     */
    fun pintar(en: DrawScope, o: OndaApp, p: Float, t: Float, luz: Float, crece: Float, riel: Color, claro: Boolean, nivel: (Float) -> Float) {
        d = en
        val k = en.density
        val w = en.size.width / k; val h = en.size.height / k
        en.withTransform({ scale(k, k, Offset.Zero) }) { pintarEnDp(o, w, h, p, t, luz, crece, riel, claro) { ((.22f + .78f * nivel(it)) * crece).coerceIn(.1f, 1.15f) } }
    }

    private inline fun pintarEnDp(o: OndaApp, w: Float, h: Float, p: Float, t: Float, luz: Float, crece: Float, riel: Color, claro: Boolean, crossinline lv: (Float) -> Float) {
        val y = h / 2; val x = w * p
        when (o) {
            OndaApp.Latido -> {
                val g = { i: Float ->
                    val m = i % 46f / 46f; val a = lv(floor(i / 46f) * 46f / w) * h * .46f
                    y - if (m > .36f && m < .42f) -a * .22f else if (m in .42f..0.5f) a * lomo(m, .42f, .5f) else if (m > .5f && m < .57f) -a * .55f * lomo(m, .5f, .57f) else if (m > .7f && m < .84f) a * .16f * lomo(m, .7f, .84f) else 0f
                }
                val c = Color(0xFFFF5C7F)
                raya(curva(x, w, 1.4f, g), riel, 2.4f); raya(curva(0f, x, 1.4f, g), c, 3.2f)
                bola(x, g(x), 6 + 6 * luz, c, .3f); bola(x, g(x), 5f * crece, if (claro) c else Color.White)
            }
            OndaApp.Cuerda -> {
                for (i in 0..12) caja(i * w / 12 - 1, y - h * .36f, 2f, h * .72f, 0f, riel, .7f)
                recta(riel, x, w, y, 3f)
                val v = { i: Float -> sin(i / w * PI.toFloat() * 6) * sin(t * 42) * h * .15f * (.35f + luz) * sin(PI.toFloat() * minOf(1f, i / maxOf(1f, x))) }
                raya(curva(0f, x, 3f) { y - v(it) * .8f }, DORADO, 2f, .35f); raya(curva(0f, x, 3f) { y + v(it) }, if (claro) Color(0xFFC98A1B) else Color(0xFFFFD98A), 3.4f)
                d.withTransform({ translate(x, y); rotate(8 * luz, Offset.Zero); scale(crece, crece, Offset.Zero) }) { drawPath(Piezas.pua, Color(0xFF2F7DFF)); drawPath(Piezas.pua, Color(0xFFBFDCFF), style = Stroke(1.5f)) }
            }
            OndaApp.Piano -> {
                val n = 26; val a = w / n; val van = floor(p * n).toInt()
                for (i in 0 until n) { val esta = i == van; caja(i * a + .8f, y - h * .38f + if (esta) 3 * luz + 1 else 0f, a - 1.6f, h * .76f, 2.5f, if (esta) (if (claro) Color(0xFF0A6CFF) else Color(0xFF1BFBFD)) else if ((i + .5f) / n <= p) (if (claro) CELESTE else Color(0xFFEAF2FF)) else riel) }
                for (i in 0 until n - 1) if (i % 7 != 2 && i % 7 != 6) caja((i + 1) * a - a * .3f, y - h * .38f, a * .6f, h * .44f, 1.5f, TINTA)
            }
            OndaApp.Bloques -> {
                val n = 34; val a = w / n; val m = 6; val alto = h * .8f / m
                for (i in 0 until n) {
                    val si = (i + .5f) / n <= p; val l = Math.round(m * minOf(1f, lv(i / n.toFloat()) * if (si) .85f + .35f * abs(sin(t * 7 + i * .9f)) else .8f))
                    for (j in 0 until m) caja(i * a + 1, y + h * .4f - (j + 1) * alto + 1, a - 2, alto - 2, 1.2f, if (j < l && si) LUCES[j] else riel, if (j < l) 1f else .35f)
                }
            }
            OndaApp.Burbujas -> {
                val n = 30
                for (i in 0 until n) {
                    val u = (i + .5f) / n; val si = u <= p; val r = 2.5f + lv(u) * h * .15f; val yy = y + sin(i * 1.9f + t * 2.4f) * h * .16f * if (si) 1f else .5f
                    if (si) { bola(u * w, yy, r, POMPAS[i % 3], .85f); bola(u * w - r * .3f, yy - r * .35f, r * .26f, Color.White, .9f) } else bola(u * w, yy, r * .8f, riel)
                }
            }
            OndaApp.Trenza -> {
                val s = { i: Float -> sin(i / w * PI.toFloat() * 9 + t * 2) * h * .3f * (.55f + .45f * lv(i / w)) }
                raya(curva(x, w, 2f) { y + s(it) }, riel, 3f); raya(curva(x, w, 2f) { y - s(it) }, riel, 3f, .7f)
                var i = 0f
                while (i < x) { val a = s(i); d.drawLine(CELESTE, Offset(i, y - a), Offset(i, y + a), 1.6f, alpha = .5f); i += 9 }
                raya(curva(0f, x, 2f) { y + s(it) }, if (claro) Color(0xFF0A8FC4) else CIAN, 4f); raya(curva(0f, x, 2f) { y - s(it) }, ROSADO, 4f)
            }
            OndaApp.Fuego -> {
                val suelo = y + h * .34f
                recta(riel, 2f, w - 2, suelo, 5f)
                for (capa in 0..2) {
                    val e = if (capa == 0) 1.15f else if (capa == 1) .8f else .46f
                    // Las llamas nacen siempre en el mismo sitio: si dependieran del avance, bailarían todas al moverse la canción.
                    trazo.rewind(); trazo.moveTo(0f, suelo); var a = 0f; var i = 0
                    while (a < x) {
                        val b = minOf(a + 13f, x); val medio = (a + b) / 2; val alto = lv(medio / w) * h * .72f * e * (.8f + .35f * sin(t * 9 + i * 2.1f)) * (b - a) / 13f
                        trazo.quadraticTo(a + (b - a) * .15f, y + h * .3f - alto * .5f, medio + 2 * sin(t * 6 + i), y + h * .3f - alto)
                        trazo.quadraticTo(b - (b - a) * .1f, y + h * .3f - alto * .45f, b, y + h * .26f); a = b; i++
                    }
                    trazo.lineTo(x, suelo); trazo.close()
                    d.drawPath(trazo, if (capa == 0) Color(0xFFE8380E) else if (capa == 1) Color(0xFFFF8A1E) else Color(0xFFFFE27A))
                }
                recta(Color(0xFFFFB03B), 2f, x, suelo, 5f); bola(x, suelo, 9 + 3 * luz, Color(0xFFFF8A1E), .4f); bola(x, suelo, 6f * crece, Color(0xFFFFF1B8))
            }
            OndaApp.Arcoiris -> {
                val n = 46; val a = w / n
                for (i in 0 until n) {
                    val u = (i + .5f) / n; val si = u <= p; val alto = (5 + lv(u) * h * .72f) * if (si) .9f + .22f * sin(t * 6 + i * .7f) else .8f
                    caja(i * a + 1.2f, y - alto / 2, a - 2.6f, alto, (a - 2.6f) / 2, if (si) Color.hsl(((i * 9 + t * 70) % 360f), .92f, if (claro) .48f else .64f) else riel)
                }
            }
            OndaApp.Surf -> {
                val q = x.coerceIn(22f, maxOf(22f, w - 22))
                val v = { i: Float, z: Float -> y + h * .12f + sin(i / w * PI.toFloat() * 7 - t * 2.6f + z) * h * .13f }
                recta(riel, x, w - 2, y + h * .2f, 4f)
                for (capa in 0..1) {
                    val z = if (capa == 0) .8f else 0f; val dy = if (capa == 0) -2f else 2f
                    curva(0f, x + 4, 4f) { v(it, z) + dy }; trazo.lineTo(x + 4, h); trazo.lineTo(0f, h); trazo.close()
                    d.drawPath(trazo, if (capa == 0) AGUA_HONDA else AGUA, if (capa == 0) .9f else 1f)
                }
                raya(curva(0f, x, 3f) { v(it, 0f) + 2 }, Color(0xFFCDEBFF), 2.6f)
                val giro = atan2(v(q, 0f) - v(q - 14, 0f), 14f) * 57f
                d.withTransform({ translate(q, v(q, 0f) + 2); rotate(giro, Offset.Zero) }) {
                    drawPath(Piezas.tabla, DORADO)
                    withTransform({ scale(crece, crece, Offset.Zero); translate(-16f, -25f) }) { drawIntoCanvas { arviko.surfear(it.nativeCanvas, parte(t * .4f)) } }
                }
            }
            OndaApp.Almendron -> {
                val calle = y + h * .2f
                caja(0f, calle, w, 8f, 4f, riel); caja(0f, calle, x, 8f, 4f, if (claro) Color(0xFF0A6CFF) else Color(0xFF5AA6FF))
                var i = 8f; while (i < w - 8) { caja(i, calle + 3.2f, 10f, 1.6f, .8f, Color.White, .7f); i += 22 }
                val q = (x - 8).coerceIn(32f, maxOf(32f, w - 34))
                for (n in 0..2) { val l = parte(t * 1.6f + n / 3f); if (t > 0f) bola(q - 32 - l * 22, y + h * .12f - l * 9, 2.5f + l * 4, PLATA, .5f * (1 - l)) }
                d.withTransform({ translate(q, calle - 5); scale(crece, crece, Offset.Zero) }) {
                    withTransform({ translate(0f, -.8f * abs(sin(t * 11))) }) {
                        drawPath(Piezas.carro, Color(0xFF1BB7C9)); drawRect(Color.White, Offset(-32f, -5f), Size(66f, 3f)); drawPath(Piezas.cristales, Color(0xFFD9F6FF))
                        drawCircle(Color(0xFFFFE99A), 2.3f, Offset(32f, -9f)); drawRoundRect(PLATA, Offset(-33f, -3f), Size(68f, 2.4f), CornerRadius(1f))
                    }
                    for (rueda in 0..1) {
                        val c = Offset(if (rueda == 0) -20f else 21f, 0f)
                        drawCircle(TINTA, 6.2f, c); drawCircle(Color(0xFFE6ECF8), 3.2f, c)
                        withTransform({ rotate(t * 600 % 360, c) }) { drawLine(Color(0xFF8593B5), c - Offset(3f, 0f), c + Offset(3f, 0f), 1f); drawLine(Color(0xFF8593B5), c - Offset(0f, 3f), c + Offset(0f, 3f), 1f) }
                    }
                }
            }
        }
    }
}

/** El reloj de una onda: avanza solo mientras se mueve y se ve. Se lee al dibujar, para no recomponer en cada cuadro. */
internal class RelojDeOnda { val t = mutableFloatStateOf(0f); val luz = mutableFloatStateOf(0f); val seVe = mutableStateOf(true) }

@Composable
internal fun rememberRelojDeOnda(anda: Boolean): RelojDeOnda {
    val r = remember { RelojDeOnda() }
    LaunchedEffect(anda, r.seVe.value) {
        if (!anda || !r.seVe.value) { r.luz.floatValue = 0f; return@LaunchedEffect }
        var antes = 0L; var golpes = Pulso.golpes; var desde = 1f
        while (true) {
            val ahora = cuadroAlPaso(antes)
            val s = if (antes == 0L) 0f else ((ahora - antes) / 1e9f).coerceAtMost(.1f); antes = ahora; desde += s
            if (Pulso.golpes != golpes) { golpes = Pulso.golpes; desde = 0f }
            r.luz.floatValue = exp(-desde * 5f)
            r.t.floatValue = (r.t.floatValue + s) % 3600f
        }
    }
    return r
}

private val NIVEL_DE_MUESTRA = { u: Float -> val i = u * 50; abs(sin(i * .55f) * kotlin.math.cos(i * .19f + .6f)) }

/** Una onda en la tienda. En las casillas está quieta: diez moviéndose a la vez cansan y gastan. */
@Composable
internal fun MuestraDeOnda(o: OndaApp, viva: Boolean, modifier: Modifier) {
    val pintor = remember { PintorOnda() }
    val reloj = rememberRelojDeOnda(viva && !sinAnimaciones())
    val p = LocalPaleta.current
    val accesorios by org.arviko.music.data.Monedas.accesorios.collectAsState()
    LaunchedEffect(p.aspecto, accesorios) { pintor.vestir(trajeDe(p.aspecto), accesorios); reloj.t.floatValue += .001f }
    Canvas(modifier.onVisibilityChanged(minFractionVisible = .01f) { reloj.seVe.value = it }) { pintor.pintar(this, o, .55f, reloj.t.floatValue + .8f, reloj.luz.floatValue, 1f, p.riel, p.claro, NIVEL_DE_MUESTRA) }
}
