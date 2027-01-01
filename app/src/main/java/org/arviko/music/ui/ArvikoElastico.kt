package org.arviko.music.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.PathParser
import org.arviko.music.data.Accesorio
import org.arviko.music.data.Baile
import org.arviko.music.data.Sitio
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Lado del cuadro en el que se dibuja ARVIKO. Lo que salta o se mece mucho asoma un poco por fuera. */
internal const val LADO_DE_ARVIKO = 32f

private val DE_COPA get() = PRENDAS.getValue(Accesorio.Copa)
private const val TARDA = .035f
/** Más arriba la mano se despegaría del cuerpo. */
private const val MANO_MAS_ALTA = 6.5f
private const val CUERPO_X = 9f
private const val CUERPO_Y = 10f

private const val ORO = 0xFFFFC94D.toInt()
private const val ORO_HONDO = 0xFFC98A1B.toInt()
private const val ROSA = 0xFFFF8CAA.toInt()
private const val CIELO = 0xFF7DB2FF.toInt()
private const val VERDE = 0xFF6BE36B.toInt()
private const val METAL = 0xFFC8D2E6.toInt()
private const val NOCHE = 0xFF1A2440.toInt()
private const val HONDO = 0xFF0A1024.toInt()
private const val CREMA = 0xFFFFE9A8.toInt()
private const val ROJO = 0xFFFF5A5F.toInt()
private const val BLANCO = 0xFFFFFFFF.toInt()
private const val NEGRO = 0xFF000000.toInt()
private const val TINTA = 0xFF1B3FA8.toInt()

private fun camino(d: String): Path = PathParser.createPathFromPathData(d)
private fun colorDe(v: Long) = v.toInt()

private object Caminos {
    val tumbadora = camino("M-4.4 18.6Q-5.6 22 -3 26.5H3Q5.6 22 4.4 18.6Z")
    val tumbadoraLado = camino("M1 18.6Q2.6 22 1.4 26.5H3Q5.6 22 4.4 18.6Z")
    val rayo = camino("M1 -6L-3 1H0L-1.5 7L4 -1H.8L3 -6Z")
    val foco = camino("M10 -8H22L31 26H1Z")
    val clavijero = camino("M31.4 17.6h4.6l1 1.6l-1 2.4h-4.6z")
    val guitarra = camino("M6.5 16C9 14 11 17 13 17C15 17 16.6 15 18.4 16.6C17.2 18.2 17.2 20.6 18.6 22.6C16.4 24.8 14.6 22.6 13 22.8C10.6 23.2 8.5 26 6 24C3.6 22 4 18 6.5 16Z")
    val guitarraLuz = camino("M6.5 16C9 14 11 17 13 17C15 17 16.6 15 18.4 16.6l-.6 1C16 16.6 15 18.2 13 18.2C11 18.2 9 15.6 6.6 17.4z")
    val llama = camino("M0 -4.6C1.8 -2.4 1.5 0 0 0C-1.5 0 -1.8 -2.4 0 -4.6Z")
    val llamaDentro = camino("M0 -2.4C.8 -1.2 .7 0 0 0C-.7 0 -.8 -1.2 0 -2.4Z")
    val golpeado = camino("M-5.5 16.5l-1.5 -1.5M5.5 16.5l1.5 -1.5")
    val estrella = camino("M0 -1Q.15 -.15 1 0Q.15 .15 0 1Q-.15 .15 -1 0Q-.15 -.15 0 -1Z")
    val brilloDeLupa = camino("M1 2.4q.2 -1.5 1.7 -1.7")
    val brilloDeDisco = camino("M0 0L5.4 -1.5A5.6 5.6 0 0 1 4.2 3.6ZM0 0L-5.4 1.5A5.6 5.6 0 0 1 -4.2 -3.6Z")
    val corazon = camino("M0 .3C-.1 -.35 -1 -.3 -1 .28C-1 .75 -.35 1.05 0 1.4C.35 1.05 1 .75 1 .28C1 -.3 .1 -.35 0 .3Z")
    val aguja = camino("M0 0l3.3 -1v2z")
    val silueta = camino("M1 0H13V1H14V11H13V12H1V11H0V1H1Z")
    val puntaSola = camino("M7 .4V-1H8V-2H9V-3H10V-2H11V-1H12V.4Z")
}

/**
 * Dibuja a ARVIKO con el cuerpo elástico: se aplasta, se estira y se inclina, y el pico y los audífonos llegan un poco tarde a cada movimiento.
 * Trabaja sobre el lienzo de Android, en cuadros de su dibujo (32 de lado), para servir igual en la pantalla, en las fotos y en el video.
 * Guarda sus pinceles y posturas: dibujar un cuadro no crea ningún objeto. Por eso cada ARVIKO en pantalla lleva el suyo.
 */
internal class PintorArviko {
    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
    private val caja = RectF()
    private val trazo = Path()
    private val ahora = Pose()
    private val antes = Pose()
    private val otra = Pose()
    private val anterior = Pose()
    private lateinit var lienzo: Canvas

    private var lapiz = false
    private var papel = 0
    private var sinAudifonos = false
    private var pegados = false
    private var cuerpo = 0; private var sombra = 0; private var luz = 0; private var pico = 0; private var ojo = 0; private var mejilla = 0
    private var blanco = 0; private var lado = 0; private var lado2 = 0; private var copa = 0; private var copaLuz = 0
    private val puestas = arrayOfNulls<Prenda>(Sitio.entries.size)
    private val llevadas = arrayOfNulls<Prenda>(Sitio.entries.size)

    init { vestir(null) }

    /** Lo que eligió la persona gana al [traje] del aspecto en el mismo sitio. */
    fun vestir(traje: Traje?, suyas: List<Prenda> = emptyList(), papel: Color = Color.White) {
        fun de(c: Color) = (traje?.colores?.get(c) ?: c).toArgb()
        cuerpo = de(CUERPO); sombra = de(SOMBRA); luz = de(LUZ); pico = de(PICO); ojo = de(OJO); mejilla = de(MEJ)
        blanco = de(BLANCO_M); lado = de(LADO_M); lado2 = de(LADO2); copa = de(COPA); copaLuz = traje?.copaLuz?.toArgb() ?: pico
        lapiz = traje?.lapiz == true; sinAudifonos = traje?.sinAudifonos == true; this.papel = papel.toArgb()
        puestas.fill(null)
        traje?.prendas?.forEach { puestas[it.sitio.ordinal] = it }
        suyas.forEach { puestas[it.sitio.ordinal] = it }
        pegados = traje?.audifonosPegados == true && suyas.none { it.sitio == Sitio.Cabeza }
    }

    /** Recuerda la postura de este instante para que la escena siguiente salga de ella y no de un salto. */
    fun cambiarDeEscena() = anterior.copiar(ahora)

    /**
     * Pinta la escena en el momento [q], de 0 a 1. [llega] dice cuánto falta para dejar atrás la escena de antes (1: ya está).
     * [seguida]: la escena vuelve a empezar al acabar.
     */
    fun pintar(c: Canvas, mood: MascotMood, q: Float, baile: Baile = Baile.Normal, llega: Float = 1f, seguida: Boolean = true) {
        lienzo = c
        posar(mood, baile, q, ahora)
        val de = q - TARDA
        posar(mood, baile, if (de >= 0f) de else if (seguida) de + 1f else 0f, antes)
        if (llega < 1f) { ahora.venirDe(anterior, llega); antes.venirDe(anterior, llega) }
        System.arraycopy(puestas, 0, llevadas, 0, puestas.size)
        if (mood == MascotMood.Moonwalk) prestar(DE_COPA)
        for (e in ROPA_DE_BAILE[baile.ordinal]) prestar(e)
        lienzo.save()
        // Lo que rodea a ARVIKO en estos bailes cabe así en su mismo sitio, sin pisar lo que tiene al lado.
        if (mood == MascotMood.Dancing && baile != Baile.Normal) lienzo.scale(.86f, .86f, 16f, 24.6f)
        // Las tumbadoras y la mesa llegan más abajo que sus pies: se encoge todo un poco para que se apoyen en el mismo suelo.
        if (mood == MascotMood.Congas || mood == MascotMood.Dj) { lienzo.translate(0f, 24.6f - 27.2f); lienzo.scale(.9f, .9f, 16f, 27.2f) }
        if (mood == MascotMood.Dancing && baile != Baile.Normal) {
            detrasDelBaile(baile, q)
            arviko(0f)
            delanteDelBaile(baile, q)
        } else {
            detras(mood, q)
            arviko(parpadeo(mood, q))
            delante(mood, q)
        }
        lienzo.restore()
    }

    /** Sobre la tabla de la onda del avance: se balancea para no caerse. */
    fun surfear(c: Canvas, q: Float) {
        lienzo = c
        System.arraycopy(puestas, 0, llevadas, 0, puestas.size)
        posarEnLaTabla(q, ahora); posarEnLaTabla(q - TARDA, antes)
        arviko(0f)
    }

    private fun prestar(p: Prenda) { if (llevadas[p.sitio.ordinal] == null) llevadas[p.sitio.ordinal] = p }

    private fun parpadeo(mood: MascotMood, q: Float) = when (mood) {
        MascotMood.Loading -> lomo(q, .44f, .52f)
        MascotMood.Searching -> lomo(q, .8f, .88f)
        MascotMood.Empty -> lomo(q, .46f, .54f)
        MascotMood.Popcorn -> lomo(q, .2f, .27f)
        else -> 0f
    }

    // Piezas -----------------------------------------------------------------

    private fun color(c: Int, alfa: Float) { pincel.color = c; if (alfa < 1f) pincel.alpha = ((c ushr 24) * alfa.coerceIn(0f, 1f)).toInt() }

    // Se agranda un pelo para que entre dos cuadros vecinos no se vea una rendija al girar.
    private fun cuadro(x: Float, y: Float, w: Float, h: Float, c: Int, alfa: Float = 1f) {
        if (alfa <= 0f || w <= 0f || h <= 0f) return
        if (lapiz) { aTinta(x, y, w, h, c, alfa); return }
        color(c, alfa)
        lienzo.drawRect(x - .02f, y - .02f, x + w + .02f, y + h + .02f, pincel)
    }

    /** En el Cuaderno todo va a bolígrafo: lo fino, relleno de tinta; lo ancho, papel con su contorno. */
    private fun aTinta(x: Float, y: Float, w: Float, h: Float, c: Int, alfa: Float) {
        if (c == ojo || w <= 1.2f || h <= 1.2f) { color(TINTA, alfa); lienzo.drawRect(x, y, x + w, y + h, pincel); return }
        color(papel, alfa); lienzo.drawRect(x, y, x + w, y + h, pincel)
        contornear(alfa); lienzo.drawRect(x, y, x + w, y + h, pincel); rellenar()
    }

    private fun contornear(alfa: Float = 1f, ancho: Float = .8f, c: Int = TINTA) {
        color(c, alfa); pincel.style = Paint.Style.STROKE; pincel.strokeWidth = ancho; pincel.strokeCap = Paint.Cap.ROUND; pincel.strokeJoin = Paint.Join.ROUND
    }
    private fun rellenar() { pincel.style = Paint.Style.FILL }

    private fun redondo(x: Float, y: Float, w: Float, h: Float, r: Float, c: Int, alfa: Float = 1f) {
        if (alfa <= 0f) return
        if (lapiz) { aTinta(x, y, w, h, c, alfa); return }
        color(c, alfa); caja.set(x, y, x + w, y + h); lienzo.drawRoundRect(caja, r, r, pincel)
    }

    private fun disco(x: Float, y: Float, r: Float, c: Int, alfa: Float = 1f) {
        if (alfa <= 0f || r <= 0f) return
        color(if (lapiz) (if (r < 1.2f) TINTA else papel) else c, alfa); lienzo.drawCircle(x, y, r, pincel)
        if (lapiz && r >= 1.2f) { contornear(alfa, .6f); lienzo.drawCircle(x, y, r, pincel); rellenar() }
    }

    private fun aro(x: Float, y: Float, r: Float, ancho: Float, c: Int, alfa: Float = 1f) {
        if (alfa <= 0f) return
        contornear(alfa, ancho, if (lapiz) TINTA else c); lienzo.drawCircle(x, y, r, pincel); rellenar()
    }

    private fun figura(p: Path, c: Int, alfa: Float = 1f) {
        if (alfa <= 0f) return
        color(if (lapiz) papel else c, alfa); lienzo.drawPath(p, pincel)
        if (lapiz) { contornear(alfa, .6f); lienzo.drawPath(p, pincel); rellenar() }
    }

    private fun linea(p: Path, c: Int, ancho: Float, alfa: Float = 1f) {
        if (alfa <= 0f) return
        contornear(alfa, ancho, if (lapiz) TINTA else c); lienzo.drawPath(p, pincel); rellenar()
    }

    private inline fun girado(grados: Float, x: Float, y: Float, pinta: () -> Unit) { lienzo.save(); lienzo.rotate(grados, x, y); pinta(); lienzo.restore() }
    private inline fun movido(x: Float, y: Float, pinta: () -> Unit) { lienzo.save(); lienzo.translate(x, y); pinta(); lienzo.restore() }
    private inline fun estirado(sx: Float, sy: Float, x: Float, y: Float, pinta: () -> Unit) { lienzo.save(); lienzo.scale(sx, sy, x, y); pinta(); lienzo.restore() }

    private fun sombraEn(x: Float, y: Float = 24.6f, ancho: Float = 8f, alfa: Float = .35f) {
        if (lapiz) return
        color(NEGRO, alfa); caja.set(x - ancho, y - 1f, x + ancho, y + 1f); lienzo.drawOval(caja, pincel)
    }

    private fun nota(x: Float, y: Float, c: Int, alfa: Float) { cuadro(x + 1, y, 1f, 3f, c, alfa); cuadro(x + 2, y, 1f, 1f, c, alfa); cuadro(x, y + 2, 2f, 2f, c, alfa) }

    private fun notas(q: Float) {
        for (i in 0..3) {
            val l = parte(q * 2 + i * .25f)
            val x = when (i) { 0 -> 1f; 1 -> 28f; 2 -> 3f; else -> 27f } + 1.4f * vaiven(l, 1f, i * .3f)
            nota(x, 13f - l * 14f + i % 2 * 4, when (i) { 0 -> pico; 1 -> ROSA; 2 -> ORO; else -> CIELO }, lomo(l))
        }
    }

    private fun mano(x: Float, y: Float, c: Int = cuerpo) { cuadro(x, y, 2.8f, 2.8f, c); if (!lapiz) cuadro(x, y, 2.8f, .9f, luz) }

    private fun destello(x: Float, y: Float, tam: Float, c: Int) { if (tam <= 0f) return; movido(x, y) { lienzo.scale(tam, tam); if (lapiz) { color(TINTA, 1f); lienzo.drawPath(Caminos.estrella, pincel) } else figura(Caminos.estrella, c) } }

    private fun corazon(x: Float, y: Float, tam: Float) { if (tam > 0f) movido(x, y) { lienzo.scale(tam, tam); if (lapiz) { color(TINTA, 1f); lienzo.drawPath(Caminos.corazon, pincel) } else figura(Caminos.corazon, colorDe(0xFFFF4D6D)) } }

    private fun zeta(x: Float, y: Float, tam: Float, giro: Float, alfa: Float) {
        lienzo.save(); lienzo.translate(x, y); lienzo.rotate(giro); lienzo.scale(tam, tam)
        cuadro(0f, 0f, 4f, 1f, blanco, alfa); cuadro(2f, 1f, 1f, 1f, blanco, alfa); cuadro(1f, 2f, 1f, 1f, blanco, alfa); cuadro(0f, 3f, 4f, 1f, blanco, alfa)
        lienzo.restore()
    }

    // El cuerpo --------------------------------------------------------------

    private fun contorno(x: Float, y: Float, c: Int) { cuadro(x + 1, y, 12f, 12f, c); cuadro(x, y + 1, 14f, 10f, c) }
    private fun punta(x: Float, y: Float, c: Int) { cuadro(x + 9, y - 3, 1f, 3.2f, c); cuadro(x + 8, y - 2, 3f, 2.2f, c); cuadro(x + 7, y - 1, 5f, 1.4f, c) }

    private fun arviko(parpadeo: Float) {
        val p = ahora; val a = antes
        val giroPico = ((a.x - p.x) * 9f + (a.inclina - p.inclina) * 1.6f).coerceIn(-38f, 38f)
        val altoPico = (1f + (p.y - a.y) * .16f + (p.estira - a.estira) * 2f).coerceIn(.6f, 1.5f)
        val cae = ((a.y - p.y) * .55f + (a.estira - p.estira) * -5f).coerceIn(-1.6f, 1.1f) + p.audifonosY
        val giroAudifonos = ((a.inclina - p.inclina) * .5f).coerceIn(-7f, 7f) + p.audifonosGiro
        val sinPico = llevadas.any { it?.sinPico == true }
        movido(CUERPO_X + p.x, CUERPO_Y + p.y) {
            for (e in llevadas) if (e != null && e.atras) ponerPrenda(e, giroPico)
            piernas(p)
            girado(p.inclina, 7f, 12f) {
                estirado(p.estira.pow(-.8f), p.estira, 7f, 12f) {
                    if (lapiz) cuerpoATinta(sinPico, giroPico, altoPico) else cuerpoDeColor(sinPico, giroPico, altoPico)
                    cara(p, parpadeo)
                    for (e in llevadas) if (e != null && !e.atras && !e.encima) ponerPrenda(e, giroPico)
                    if (pegados) audifonosPegados(p.luz, (giroAudifonos * .2f).coerceIn(-1.2f, 1.2f), (cae * .2f).coerceIn(-.15f, .25f))
                    else if (!sinAudifonos) girado(giroAudifonos, 7f, 3f) { movido(0f, cae) { audifonos(p.luz) } }
                    for (e in llevadas) if (e != null && e.encima) ponerPrenda(e, giroPico)
                    if (!p.sinIzq) manoIzquierda(p.izq.coerceAtMost(MANO_MAS_ALTA))
                    if (!p.sinDer) manoDerecha(p.der.coerceAtMost(MANO_MAS_ALTA))
                }
            }
        }
    }

    private fun cuerpoDeColor(sinPico: Boolean, giro: Float, alto: Float) {
        contorno(-2f, 1f, lado2)
        if (!sinPico) girado(giro, 9f, 1f) { estirado(1f, alto, 9f, 1f) { punta(-2f, 1f, lado2) } }
        contorno(-1f, 0f, lado)
        if (!sinPico) girado(giro, 9f, 1f) {
            estirado(1f, alto, 9f, 1f) { punta(-1f, 0f, lado); punta(0f, 0f, pico); cuadro(7f, -1f, 5f, 1.4f, cuerpo); cuadro(9f, -4f, 1f, 1.1f, blanco) }
        }
        contorno(0f, 0f, cuerpo)
        cuadro(8f, 0f, 5f, 2f, luz); cuadro(13f, 1f, 1f, 1f, luz)
        cuadro(0f, 10f, 14f, 1f, sombra); cuadro(1f, 11f, 12f, 1f, sombra)
    }

    private fun cuerpoATinta(sinPico: Boolean, giro: Float, alto: Float) {
        if (!sinPico) girado(giro, 9f, 1f) { estirado(1f, alto, 9f, 1f) { figura(Caminos.puntaSola, 0) } }
        color(papel, 1f); lienzo.drawPath(Caminos.silueta, pincel)
        contornear(); lienzo.drawPath(Caminos.silueta, pincel); rellenar()
    }

    private fun piernas(p: Pose) {
        val aire = p.y < -.6f
        val vuelo = if (aire) .4f else vaiven(p.pasos, 1f, .25f) * .5f
        for (i in 0..3) {
            val x = when (i) { 0 -> 2f; 1 -> 5f; 2 -> 8f; else -> 11f }
            val largo = 1.5f + (if (i == 0 || i == 3) vuelo else -vuelo) + if (aire) .5f else 0f
            if (!lapiz) cuadro(x - 1f, 12f, 2f, 1f + largo, lado2)
            cuadro(x, 11.5f, 2f, .5f + largo, lado)
        }
    }

    private fun audifonos(brillo: Float) {
        for (i in 0..5) {
            val x = when (i) { 0, 1, 2 -> -4f; 3 -> -3f; 4 -> -2f; else -> -1f }
            val y = -i.toFloat()
            cuadro(x, y, 1f, 1f, blanco); cuadro(11f - x, y, 1f, 1f, blanco)
        }
        cuadro(0f, -6f, 12f, 1f, blanco)
        if (!lapiz) cuadro(0f, -5f, 12f, 1f, luz)
        for (k in 0..1) {
            val x = if (k == 0) -5f else 14f
            val g = 1f + brillo * .12f
            estirado(g, g, x + 1.5f, 4.5f) {
                cuadro(x, 1f, 3f, 7f, copa)
                cuadro(x + 1, 2f, 1f, 5f, if (brillo > .5f) blanco else copaLuz)
                if (!lapiz) { cuadro(x, 7f, 1f, 1f, lado); cuadro(x + 2, 7f, 1f, 1f, lado) }
            }
            if (!lapiz && brillo > .05f) redondo(x - 1, 0f, 5f, 9f, 2f, copaLuz, brillo * .28f)
        }
    }

    private fun audifonosPegados(brillo: Float, giro: Float, cae: Float) {
        // Quedan escondidas en reposo: tapan la rendija que se abriría en cuanto la diadema se mueve.
        cuadro(1f, -.4f, 12f, .5f, cuerpo); cuadro(13.9f, 1f, .5f, 7.7f, cuerpo)
        girado(giro, 7f, 3f) {
            movido(0f, cae) {
                cuadro(1f, -1.6f, 12f, 1.6f, blanco)
                for (k in 0..1) {
                    cuadro(if (k == 0) -1f else 13f, -.8f, 2f, 1.8f, blanco); cuadro(if (k == 0) -2f else 14.4f, .4f, 1.6f, 2.6f, blanco)
                    val x = if (k == 0) -3.4f else 14f
                    val g = 1f + brillo * .12f
                    estirado(g, g, x + 1.7f, 5.5f) {
                        cuadro(x, 2f, 3.4f, 7f, copa)
                        cuadro(x + 1.2f, 3f, 1f, 5f, if (brillo > .5f) blanco else copaLuz)
                        cuadro(x, 8f, 1f, 1f, lado); cuadro(x + 2.4f, 8f, 1f, 1f, lado)
                    }
                    if (brillo > .05f) redondo(x - .8f, 1f, 5f, 9f, 2f, copaLuz, brillo * .28f)
                }
            }
        }
    }

    // Al subir, la mano sale por fuera de la orejera en vez de quedar tapada.
    private fun manoIzquierda(sube: Float) {
        val k = rampa(sube, 1f, 4f); val x = mezcla(-2f, -4f, if (sinAudifonos) 0f else k); val y = 9f - sube
        cuadro(x, y, 2f, 3f, lado); if (!lapiz) cuadro(x, y, 2f, 1f, cuerpo, k)
    }

    private fun manoDerecha(sube: Float) {
        val k = rampa(sube, 1f, 4f); val x = mezcla(14f, 15f, if (sinAudifonos) 0f else k); val y = 9f - sube
        if (lapiz) { cuadro(x, y, 2f, 3f, cuerpo); return }
        cuadro(x, y, 1.1f, 3f, cuerpo); cuadro(x + 1, y, 1f, 3f, sombra); cuadro(x, y, 2f, 1f, luz, k)
    }

    private fun ponerPrenda(e: Prenda, giroPico: Float) {
        if (e.suelto) girado(giroPico * .35f, 7f, 2f) { movido(0f, ((antes.y - ahora.y) * .7f).coerceIn(-2f, .6f)) { tiras(e) } } else tiras(e)
    }

    private fun tiras(e: Prenda) {
        val t = e.tiras
        var i = 0
        while (i < t.size) {
            val x = t[i] - CUERPO_X; val y = t[i + 1] - CUERPO_Y
            pincel.color = t[i + 3]
            lienzo.drawRect(x - .03f, y - .03f, x + t[i + 2] + .03f, y + 1.06f, pincel)
            i += 4
        }
    }

    private fun arco(x: Float) { cuadro(x, 5f, 1f, 1f, ojo); cuadro(x + 1, 4f, 1f, 1f, ojo); cuadro(x + 2, 5f, 1f, 1f, ojo) }
    private fun abierto(x: Float, y: Float, p: Pose, k: Float) { val h = mezcla(2f, .7f, k); cuadro(x + p.miraX - k * .3f, y + p.miraY + (2f - h) * .7f, 2f + k * .6f, h, ojo) }
    private fun raya(x: Float) = cuadro(x, 5f, 3f, 1f, ojo)

    private fun cara(p: Pose, parpadeo: Float) {
        val i = 3f; val d = 9f; val t = 4f
        when (p.ojos) {
            Ojos.Abiertos -> { abierto(i, t, p, parpadeo); abierto(d, t, p, parpadeo) }
            Ojos.Arcos -> { arco(i); arco(d) }
            Ojos.Cerrados -> { raya(i); raya(d) }
            Ojos.Guino -> { abierto(i, t, p, 0f); raya(d) }
            Ojos.Grandes -> { cuadro(i - 1, t - 1, 3f, 3f, ojo); cuadro(d, t - 1, 3f, 3f, ojo); if (!lapiz) { cuadro(i - 1, t - 1, 1f, 1f, blanco); cuadro(d, t - 1, 1f, 1f, blanco) } }
            Ojos.Concentrados -> { cuadro(i, t + 1, 2f, 1.2f, ojo); cuadro(d, t + 1, 2f, 1.2f, ojo); cuadro(i - .5f, t - .6f, 3f, .8f, lado); cuadro(d - .5f, t - .6f, 3f, .8f, lado) }
            Ojos.Preocupados -> {
                abierto(i, t + 1, p, 0f); abierto(d, t + 1, p, 0f)
                cuadro(i - 1, t - 1, 1f, 1f, ojo); cuadro(i, t - 2, 1f, 1f, ojo); cuadro(d + 1, t - 2, 1f, 1f, ojo); cuadro(d + 2, t - 1, 1f, 1f, ojo)
            }
            Ojos.Duda -> { abierto(i, t, p, 0f); cuadro(d, t + 1, 2f, 1f, ojo); cuadro(d - 1, t - 2, 2f, 1f, ojo); cuadro(d + 1, t - 1, 1f, 1f, ojo) }
            Ojos.Sueno -> { cuadro(i, t + 1, 2f, 1f, ojo); cuadro(d, t + 1, 2f, 1f, ojo); cuadro(i, t, 2f, 1f, lado); cuadro(d, t, 2f, 1f, lado) }
        }
        val abre = p.abre.coerceIn(.3f, 1f)
        when (p.boca) {
            Boca.Nada -> Unit
            Boca.Sonrisa -> { cuadro(6f, 7f, 1f, 1f, ojo); cuadro(9f, 7f, 1f, 1f, ojo); cuadro(7f, 8f, 2f, 1f, ojo) }
            Boca.Abierta -> { val h = 3f * abre; cuadro(6f, 7f, 3f, h, ojo); if (!lapiz) cuadro(7f, 6f + h, 1f, .8f, mejilla, rampa(h, 1f, 2f)) }
            Boca.O -> cuadro(6.5f, 7f, 2f, 1.6f, ojo)
            Boca.Recta -> cuadro(6f, 8f, 3f, 1f, ojo)
            Boca.Triste -> { cuadro(6f, 8f, 2f, 1f, ojo); cuadro(5f, 9f, 1f, 1f, ojo); cuadro(8f, 9f, 1f, 1f, ojo) }
            Boca.Risa -> { val h = 3f * abre; cuadro(5f, 7f, 5f, h, ojo); if (!lapiz) cuadro(6f, 6f + h, 3f, .9f, mejilla) }
            Boca.Bostezo -> { val h = 1.2f + 2.8f * p.abre; cuadro(6f, 6.8f, 3f, h, ojo); if (!lapiz) cuadro(7f, 5.6f + h, 1f, 1f, mejilla, rampa(p.abre, .4f, .8f)) }
        }
        cuadro(2f, 7f, 1f, 1f, mejilla, if (lapiz) .4f else 1f); cuadro(12f, 7f, 1f, 1f, mejilla, if (lapiz) .4f else 1f)
    }

    // Lo que hay en cada escena ----------------------------------------------

    private fun detras(mood: MascotMood, q: Float) {
        val p = ahora
        when (mood) {
            MascotMood.Dancing -> { sombraEn(16 + p.x, 24.8f, 8 + p.y * .5f); notas(q) }
            MascotMood.Loading -> { sombraEn(12f, 24.8f); sombraEn(26f, 24.8f, 5f, .3f) }
            MascotMood.Celebrate -> { sombraEn(16f, 24.8f, 8 + p.y * .6f, .35f + p.y * .02f); confeti(q) }
            MascotMood.Congas -> sombraEn(16f, 26.6f, 12f)
            MascotMood.Dj -> { focos(q); sombraEn(16f, 27.3f, 14f) }
            MascotMood.Moonwalk -> pistaDeBaile(q)
            else -> sombraEn(16 + p.x, 24.8f, (8 + p.y * .5f).coerceAtLeast(4f))
        }
    }

    private fun delante(mood: MascotMood, q: Float) {
        when (mood) {
            MascotMood.Jump -> polvo(q)
            MascotMood.Singing -> { microfono(1f); ondasDeVoz(q); notas(q) }
            MascotMood.MicOut -> microfono(conRebote(rampa(q, .12f, .75f)))
            MascotMood.MicAway -> microfono(conRebote(rampa(1f - q, .12f, .75f)))
            MascotMood.Sleeping -> {
                disco(16.6f, 20.4f, (1.2f + 1.3f * (.5f + .5f * vaiven(q))) * .75f, colorDe(0xFFBFE4FF), .75f)
                for (i in 0..2) { val l = parte(q + i / 3f); zeta(21f + l * 7f + 1.2f * vaiven(l), 11f - l * 13f, .5f + l * .75f, 8f * vaiven(l), lomo(l)) }
            }
            MascotMood.Loading -> vinilo(q)
            MascotMood.Greeting -> for (i in 0..2) { val k = if (q > .2f && q < .88f) lomo(parte(q * 3 + i / 3f)) else 0f; destello(27f + i * 1.6f, 9f - i * 3.4f, k * 1.5f, if (i == 1) blanco else pico) }
            MascotMood.Headphones -> if (q > .32f) notas(q)
            MascotMood.Clapping -> palmas(q)
            MascotMood.Searching -> lupa(q)
            MascotMood.Scratching -> { mano(17.6f + 1.4f * vaiven(q, 6f), 7.6f + .5f * vaiven(q, 6f, .25f)); pregunta(q) }
            MascotMood.Yawning -> if (q > .62f) { val l = rampa(q, .62f, 1f); zeta(23f + l * 3f, 9f - l * 6f, .6f + .4f * l, 8f * vaiven(l), lomo(l)) }
            MascotMood.Switch -> interruptor(q)
            MascotMood.Wink -> { val k = lomo(q, .15f, .8f); destello(29f, 6f, 2.6f * k, pico); destello(26.5f, 2.5f, 1.3f * lomo(q, .25f, .75f), blanco) }
            MascotMood.Laugh -> risas(q)
            MascotMood.Sad -> { val l = parte(q * 2); cuadro(10.6f + ahora.x, 17.4f + 5f * l * l, 1.1f, 1.2f + .6f * l, luz, 1f - rampa(l, .75f, 1f)) }
            MascotMood.Empty -> huecoVacio(q)
            MascotMood.Surprised -> for (i in 0..1) { val k = lomo(q, .1f + i * .12f, .85f + i * .12f); destello(if (i == 0) 3f else 28.6f, if (i == 0) 6f else 8f, 3f * k, if (i == 0) pico else blanco) }
            MascotMood.Popcorn -> palomitas(q)
            MascotMood.Clapper -> claqueta(q)
            MascotMood.Congas -> { tumbadoras(q); notas(q) }
            MascotMood.Dj -> { mesa(q); notas(q) }
            MascotMood.Love -> for (i in 0..1) { val l = parte(q * 2 + i * .5f); corazon(7f + i * 17, 4f - l * 10, 2.6f * lomo(l)) }
            MascotMood.Dancing, MascotMood.Moonwalk, MascotMood.Celebrate -> Unit
        }
    }

    private fun microfono(k: Float) {
        if (k <= 0f) return
        val p = ahora
        lienzo.save()
        lienzo.translate(21.6f + p.x + p.inclina * .05f, 20f + p.y); lienzo.rotate(42f + p.inclina * .7f + 70f * (1f - k)); lienzo.scale(k, k)
        redondo(1.5f, -1.3f, 8f, 2.6f, .6f, colorDe(0xFF46557F))
        if (!lapiz) cuadro(1.5f, -1.3f, 8f, .9f, colorDe(0xFF8595BF))
        cuadro(1f, -1.7f, 1.3f, 3.4f, ORO)
        cuadro(4.2f, -1.8f, 2.4f, 3.6f, cuerpo); if (!lapiz) cuadro(4.2f, -1.8f, 2.4f, 1.1f, luz)
        disco(-1f, 0f, 2.9f, METAL); if (!lapiz) disco(-1.5f, -.7f, 1.5f, colorDe(0xFFF2F5FB))
        lienzo.restore()
    }

    private fun ondasDeVoz(q: Float) {
        for (i in 0..2) {
            val l = parte(q * 3 + i / 3f)
            trazo.rewind(); trazo.moveTo(24 + l * 6, 16 - l * 4); trazo.rQuadTo(1.6f, 2.5f, 0f, 5 + l * 3)
            linea(trazo, pico, .7f, lomo(l) * if (q > .45f && q < .85f) .9f else .35f)
        }
    }

    private fun vinilo(q: Float) {
        val b = 1f + .05f * lomo(parte(q * 4))
        movido(26f, 18.4f) {
            lienzo.scale(b, b)
            disco(0f, 0f, 5.6f, HONDO); aro(0f, 0f, 4.6f, .45f, colorDe(0xFF24366B)); aro(0f, 0f, 3.6f, .45f, colorDe(0xFF24366B))
            girado(q * 720f, 0f, 0f) { figura(Caminos.brilloDeDisco, CIELO, .5f) }
            disco(0f, 0f, 2.1f, pico); disco(0f, 0f, .6f, ojo)
        }
        for (i in 0..1) { val l = parte(q * 2 + i * .5f); nota(26 + 2 * vaiven(l, 1f, i * .4f), 10 - l * 11, if (i == 0) pico else CIELO, lomo(l)) }
    }

    private fun palmas(q: Float) {
        val k = palmada(q); val y = 19.4f - .7f * k + ahora.y
        cuadro(mezcla(8.5f, 13f, k), y, 2.8f, 2.8f, sombra); cuadro(mezcla(20.7f, 15.8f, k), y, 2.8f, 2.8f, cuerpo)
        if (!lapiz) { cuadro(mezcla(8.5f, 13f, k), y, 2.8f, .9f, luz); cuadro(mezcla(20.7f, 15.8f, k), y, 2.8f, .9f, luz) }
        val s = rampa(k, .7f, 1f)
        for (i in 0..5) {
            val fuera = 2.5f * s
            destello(if (i < 3) 3.4f - fuera + i % 2 else 28.6f + fuera - i % 2, 12.5f + (i % 3) * 2.6f, .9f * s, when (i % 3) { 0 -> blanco; 1 -> pico; else -> ORO })
        }
    }

    private fun lupa(q: Float) {
        val x = sitioDeLupa(q); val y = 11.5f + 1.3f * vaiven(q, 2f)
        girado(8f * vaiven(q, 1f, .1f), x + 3, y + 3) {
            movido(x + 2.6f, y + 2.6f) { lienzo.rotate(45f); redondo(3.2f, -.9f, 5.6f, 1.8f, .6f, ORO); if (!lapiz) cuadro(3.2f, .2f, 5.6f, .7f, ORO_HONDO) }
            disco(x + 2.6f, y + 2.6f, 3.7f, METAL); disco(x + 2.6f, y + 2.6f, 2.8f, colorDe(0xFF2F66AE))
            movido(x, y) { linea(Caminos.brilloDeLupa, BLANCO, .8f) }
        }
    }

    private fun pregunta(q: Float) {
        val a = tramo(q, .08f, .2f) * (1f - tramo(q, .9f, 1f)); val y = 1.5f - .8f * vaiven(q, 2f)
        cuadro(24f, y, 3f, 1f, CIELO, a); cuadro(26f, y + 1, 1f, 1f, CIELO, a); cuadro(25f, y + 2, 1f, 1f, CIELO, a); cuadro(25f, y + 4, 1f, 1f, CIELO, a)
    }

    private fun interruptor(q: Float) {
        val k = interruptorEncendido(q); val si = k > .5f
        redondo(24f, 14f, 5f, 8f, .8f, METAL); cuadro(25f, 15f, 3f, 6f, HONDO)
        cuadro(25f, mezcla(18f, 15f, k), 3f, 3f, if (si) pico else lado)
        if (k > 0f && !lapiz) disco(26.5f, 7.4f, 5f, ORO, .22f * k)
        disco(26.5f, 7.4f, 1.9f, if (si) ORO else lado2); cuadro(26f, 9f, 1f, 1.8f, METAL)
        for (i in 0..4) { val a = (-200f + i * 55f) * .0174533f; destello(26.5f + cos(a) * 4.2f, 7.4f + sin(a) * 4.2f, .8f * k * (.75f + .25f * vaiven(q, 6f, i * .2f)), if (i % 2 == 0) ORO else blanco) }
    }

    private fun risas(q: Float) {
        for (i in 0..5) {
            val l = parte(q * 2 + (i % 3) * .33f); val izquierda = i < 3; val y = 9f + (i % 3) * 3f
            cuadro(if (izquierda) 2.4f - l * 2.4f else 28.6f + l * 2.4f, y + (i % 3 - 1) * l, 1.3f, .9f, pico, lomo(l))
        }
    }

    private fun polvo(q: Float) {
        val l = rampa(q, .72f, 1f); val a = (1f - l) * if (q > .72f) .8f else 0f
        for (i in 0..1) { val s = if (i == 0) -1 else 1; disco(16 + s * (8f + 4f * l), 24.4f - l, .8f + l, METAL, a); disco(16 + s * (6f + 2.5f * l), 24.6f, .6f + .6f * l, METAL, a) }
    }

    private fun huecoVacio(q: Float) {
        val a = .55f + .35f * vaiven(q, 3f)
        for (i in 0..6) for (j in 0..6) if ((i == 0 || j == 0 || i == 6 || j == 6) && (i + j) % 2 == 0) cuadro(24f + i, 18f + j, 1f, 1f, METAL, a)
        val l = rampa(q, .5f, .95f)
        nota(26f + vaiven(l), 12f - 3f * l, CIELO, lomo(l) * .8f)
    }

    private fun palomitas(q: Float) {
        val saltan = 1f - rampa(q, .36f, .44f)
        for (i in 0..3) { val l = parte(q * 3 + i * .27f); cuadro(21.5f + i * 1.6f + (i - 1.5f) * l * 1.6f, 17f - 22f * l * (1f - l) * (.7f + i % 2 * .4f), 1.2f, 1.2f, if (i % 2 == 0) CREMA else ORO, saltan * if (l in .04f..0.96f) 1f else 0f) }
        for (i in 0..7) cuadro(20f + i, 19f, 1f, if (i in 1..6) 7f else 4f, if (i % 4 < 2) ROJO else blanco)
        for (i in 0..7) cuadro(20f + i, 17.4f + (i % 3) * .5f, 1.2f, 1.9f, if (i % 3 == 1) ORO else CREMA)
        val k = suave(mordida(q)); val x = mezcla(23f, 16.6f, k) + ahora.x * .3f; val y = mezcla(17.4f, 16.2f, k)
        if (q in .3f..0.56f) cuadro(x - .9f, y - .2f, 1.3f, 1.3f, CREMA)
        mano(x, y)
    }

    private fun claqueta(q: Float) {
        val y = 17f + .5f * lomo(q, .48f, .62f)
        redondo(20f, y, 11f, 8f, .6f, lado); if (!lapiz) cuadro(20f, y, 11f, 1f, METAL)
        cuadro(22f, y + 3, 7f, 1f, METAL); cuadro(22f, y + 5, 5f, 1f, METAL)
        girado(-27f * claquetaAbierta(q), 20.4f, y - .4f) { for (i in 0..4) cuadro(20f + i * 2.2f, y - 2.2f, 2.2f, 2f, if (i % 2 == 0) CIELO else blanco) }
        val s = lomo(q, .48f, .85f)
        destello(19f, 11f, 1.5f * s, pico); destello(25f, 9f, 1.9f * s, ORO); destello(31f, 11f, 1.5f * s, pico)
    }

    private fun confeti(q: Float) {
        for (i in 0 until 26) {
            val l = parte(q + i * .137f)
            lienzo.save()
            lienzo.translate(i * 7.3f % 36f - 2 + 2.4f * vaiven(l, 2f, i * .21f), -4 + l * 30); lienzo.rotate(i * 47 + l * 300); lienzo.scale(.25f + .75f * abs(vaiven(l * 3 + i * .17f, 1f, .25f)), 1f)
            cuadro(-.8f, -.5f, 1.6f, 1f, when (i % 5) { 0 -> pico; 1 -> ROSA; 2 -> ORO; 3 -> CIELO; else -> blanco }, minOf(1f, lomo(l) * 1.8f))
            lienzo.restore()
        }
    }

    private fun tumbadoras(q: Float) {
        for (i in 0..1) {
            val x = if (i == 0) 9.5f else 22.5f; val h = golpeDeConga(q, i == 0); val s = 1f - .06f * h
            movido(x, 0f) {
                estirado(1f / s, s, 0f, 25f) {
                    figura(Caminos.tumbadora, if (i == 0) colorDe(0xFFD5433E) else colorDe(0xFF1E9FA8)); if (!lapiz) figura(Caminos.tumbadoraLado, if (i == 0) colorDe(0xFFA62B30) else colorDe(0xFF14757F))
                    cuadro(-4.9f, 19.2f, 9.8f, 1.1f, ORO)
                    ovalo(0f, 18.5f, 4.7f, 1.5f, CREMA); ovalo(0f, 18.5f, 2.6f + h, .8f + h * .3f, colorDe(0xFFE8C98A))
                }
                if (h > .25f) linea(Caminos.golpeado, pico, .7f, h)
            }
        }
        for (i in 0..1) mano(if (i == 0) 8f else 21.5f, mezcla(11.6f, 16.2f, golpeDeConga(q, i == 0)), if (i == 0) sombra else cuerpo)
    }

    private fun ovalo(x: Float, y: Float, rx: Float, ry: Float, c: Int) {
        color(if (lapiz) papel else c, 1f); caja.set(x - rx, y - ry, x + rx, y + ry); lienzo.drawOval(caja, pincel)
        if (lapiz) { contornear(1f, .6f); lienzo.drawOval(caja, pincel); rellenar() }
    }

    // Los bailes de cada género -----------------------------------------------

    private var corista: PintorArviko? = null

    private fun coro(q: Float) {
        val o = corista ?: PintorArviko().also { corista = it }
        o.cuerpo = cuerpo; o.sombra = sombra; o.luz = luz; o.pico = pico; o.ojo = ojo; o.mejilla = mejilla
        o.blanco = blanco; o.lado = lado; o.lado2 = lado2; o.copa = copa; o.copaLuz = copaLuz; o.lapiz = lapiz; o.papel = papel
        for (i in 0..1) movido(if (i == 0) -4.4f else 21.4f, 13f - 1.1f * lomo(parte(q * 8))) {
            lienzo.scale(.47f, .47f)
            o.lienzo = lienzo
            o.llevadas.fill(null)
            val ropa = ROPA_DEL_CORO[i]; o.llevadas[ropa.sitio.ordinal] = ropa
            posarCorista(parte(q + i * .06f), o.ahora); posarCorista(parte(q + i * .06f - TARDA + 1f), o.antes)
            o.arviko(0f)
        }
    }

    private fun altavoz(x: Float, b: Float, c: Int) {
        cuadro(x, 12.6f, 7f, 12f, NOCHE); if (!lapiz) cuadro(x, 12.6f, 7f, .8f, colorDe(0xFF3A4870))
        val m = x + 3.5f
        disco(m, 16f, 1.2f + .3f * b, HONDO); disco(m, 16f, .5f, c)
        disco(m, 20.7f, 2.4f + .5f * b, HONDO); disco(m, 20.7f, 1.5f + .4f * b, colorDe(0xFF2C3860)); disco(m, 20.7f, .6f, c)
    }

    private fun detrasDelBaile(baile: Baile, q: Float) {
        val p = ahora
        when (baile) {
            Baile.Rap -> { coro(q); sombraEn(16 + p.x, 24.8f) }
            Baile.Reggaeton -> {
                val h = dembow(q)
                for (i in 0..1) for (n in 0..1) { val l = parte(q * 4 + n * .5f); aro(if (i == 0) .5f else 31.5f, 20.7f, 2.5f + l * 3f, .5f, if (i == 0) pico else ROSA, .6f * (1f - l)) }
                altavoz(-3f, h, pico); altavoz(28f, h, ROSA)
                for (i in 0..4) cuadro(-3f + i * 7.7f, 25f, 7.1f, 1.4f, when ((i + (q * 8).toInt()) % 4) { 0 -> pico; 1 -> ORO; 2 -> ROSA; else -> CIELO }, .35f + .55f * h)
                sombraEn(16 + p.x, 24.8f)
            }
            Baile.Electronica -> {
                if (!lapiz) {
                    lienzo.save(); lienzo.clipRect(-3.6f, -7f, 35.6f, 25.4f)
                    for (i in 0..5) {
                        val a = (i - 2.5f) * 17f + 16f * vaiven(q, 1f, i * .17f); val x = 16f + kotlin.math.tan(a * .0174533f) * 34f
                        trazo.rewind(); trazo.moveTo(16f, -7f); trazo.lineTo(x - .5f, 26f); trazo.lineTo(x + .5f, 26f); trazo.close()
                        figura(trazo, when (i) { 0 -> pico; 1, 5 -> ROSA; 2 -> VERDE; 3 -> ORO; else -> CIELO }, .3f + .5f * golpe(q, 4))
                    }
                    lienzo.restore()
                }
                sombraEn(16f, 24.8f, 8 + p.y * .5f)
            }
            Baile.Rock -> {
                for (i in 0..1) { val o = golpe(q + i * .0625f, 4); movido(if (i == 0) -1f else 33f, 6f - o) { lienzo.scale(.8f + .2f * o, .8f + .2f * o); figura(Caminos.rayo, ORO, .25f + .75f * o) } }
                sombraEn(15.4f, 24.8f)
            }
            Baile.Balada -> {
                if (!lapiz) { figura(Caminos.foco, CIELO, .1f); color(CIELO, .18f); caja.set(1f, 23.4f, 31f, 27.4f); lienzo.drawOval(caja, pincel) }
                for (i in 0..3) { val l = parte(q + i / 4f); movido(when (i) { 0 -> 1f; 1 -> 32f; 2 -> 3f; else -> 33.5f } + 1.2f * vaiven(l), 17 - l * 19) { val k = 1f + 1.1f * l; lienzo.scale(k, k); figura(Caminos.corazon, colorDe(0xFFFF7D97), lomo(l) * .9f) } }
                sombraEn(16 + p.x, 24.9f)
            }
            Baile.Salsa -> sombraEn(16 + p.x, 24.8f)
            Baile.Normal -> Unit
        }
    }

    private fun delanteDelBaile(baile: Baile, q: Float) {
        val p = ahora
        when (baile) {
            Baile.Rap -> {
                val k = q * 8; val e = tramo(k % 1f, .35f, .95f); val de = k.toInt() % 4; val a = (de + 1) % 4
                mano(mezcla(gestoX(de), gestoX(a), e) + p.x, mezcla(gestoY(de), gestoY(a), e) + p.y)
                movido(11.6f + p.x * 1.3f, 20 + p.y) {
                    lienzo.rotate(150f)
                    redondo(1.5f, -1.2f, 7f, 2.4f, .6f, colorDe(0xFF46557F)); cuadro(1f, -1.6f, 1.2f, 3.2f, ORO)
                    disco(-1f, 0f, 2.5f, METAL); if (!lapiz) disco(-1.5f, -.7f, 1.2f, colorDe(0xFFF2F5FB))
                }
                mano(6.6f + p.x * 1.3f, 20.6f + p.y, sombra)
                for (n in 0..2) {
                    val l = parte(q * 3 + n / 3f); val v = lomo(l)
                    movido(when (n) { 0 -> -3.4f; 1 -> 23f; else -> 28.6f }, 3f - l * 5 + if (n == 1) -4 else 2) {
                        lienzo.rotate(n * 8f - 8f)
                        redondo(0f, 0f, 6.6f, 3.7f, 1.4f, when (n) { 0 -> ORO; 1 -> pico; else -> ROSA }, v)
                        cuadro(1.1f, 1f, 4.4f, .6f, ojo, v); cuadro(1.1f, 2.1f, 2.8f, .6f, ojo, v)
                    }
                }
            }
            Baile.Electronica -> { val w = vaiven(q, 4f); barraDeLuz(1.6f, 13 + p.y - 1.5f * w, -14 - 20 * w, pico); barraDeLuz(27.6f, 13 + p.y + 1.5f * w, 14 - 20 * w, ROSA) }
            Baile.Rock -> guitarra(p.inclina * .6f - 20f, q)
            Baile.Balada -> vela(26f + p.x * 1.5f, 15.5f + p.y - p.inclina * .06f, q)
            Baile.Salsa -> { val w = vaiven(q, 8f); maraca(2.2f + p.x, 16 + p.y - 1.8f * w, -20 - 12 * w, colorDe(0xFFE8384F)); maraca(26.8f + p.x, 16 + p.y + 1.8f * w, 20 - 12 * w, colorDe(0xFF1FA58B)); notas(q) }
            Baile.Reggaeton, Baile.Normal -> Unit
        }
    }

    private fun gestoX(i: Int) = when (i) { 0 -> 27.5f; 1 -> 29f; 2 -> 25.5f; else -> 29.5f }
    private fun gestoY(i: Int) = when (i) { 0 -> 13f; 1 -> 8.5f; 2 -> 16.5f; else -> 11f }

    private fun barraDeLuz(x: Float, y: Float, giro: Float, c: Int) {
        girado(giro, x + 1.4f, y + 1.4f) {
            if (!lapiz) redondo(x - .4f, y - 9.6f, 3.6f, 11f, 1.8f, c, .3f)
            redondo(x + .5f, y - 9f, 1.8f, 10f, .9f, c); if (!lapiz) redondo(x + 1f, y - 8.5f, .7f, 9f, .3f, BLANCO)
        }
        mano(x, y)
    }

    private fun guitarra(giro: Float, q: Float) {
        girado(giro, 14f, 20f) {
            cuadro(17f, 18.7f, 15f, 2f, colorDe(0xFF7A4A25))
            for (i in 0..3) cuadro(19f + i * 2.5f, 18.7f, .4f, 2f, colorDe(0xFFE8D7A8))
            figura(Caminos.clavijero, NOCHE); figura(Caminos.guitarra, ROJO); if (!lapiz) figura(Caminos.guitarraLuz, colorDe(0xFFFF8A97))
            cuadro(9.5f, 17.9f, 1f, 4.6f, colorDe(0xFFFFF1D8)); cuadro(12.5f, 17.9f, 1f, 4.6f, colorDe(0xFFFFF1D8))
            cuadro(8f, 19.2f, 24f, .25f, BLANCO); cuadro(8f, 20.2f, 24f, .25f, BLANCO)
            mano(24 + 2.4f * vaiven(q, 3f), 18.3f, sombra); mano(9.6f, 18.2f + 1.6f * vaiven(q, 16f))
        }
    }

    private fun vela(x: Float, y: Float, q: Float) {
        val ll = .9f + .1f * vaiven(q, 9f); val c = colorDe(0xFFFFD27A)
        if (!lapiz) { disco(x + 1.4f, y - 6, 6f, c, .14f * ll); disco(x + 1.4f, y - 6, 3.5f, c, .22f) }
        cuadro(x + .3f, y - 3.5f, 2.2f, 5f, colorDe(0xFFFFF1D8)); if (!lapiz) cuadro(x + 1.7f, y - 3.5f, .8f, 5f, colorDe(0xFFE8CFA0))
        movido(x + 1.4f, y - 4) { lienzo.save(); lienzo.rotate(-ahora.inclina * 1.2f); lienzo.scale(1f, ll); figura(Caminos.llama, colorDe(0xFFFFB23F)); lienzo.restore(); if (!lapiz) figura(Caminos.llamaDentro, colorDe(0xFFFFF3C4)) }
        mano(x, y)
    }

    private fun maraca(x: Float, y: Float, giro: Float, c: Int) {
        girado(giro, x + 1.4f, y + 1.4f) {
            cuadro(x + 1, y - 4, .9f, 5f, colorDe(0xFFC98A4B)); ovalo(x + 1.45f, y - 6.3f, 2.9f, 3.4f, c)
            cuadro(x - 1.3f, y - 6.9f, 5.5f, 1.3f, ORO); if (!lapiz) { color(BLANCO, .5f); caja.set(x - .2f, y - 8.9f, x + 1.4f, y - 6.9f); lienzo.drawOval(caja, pincel) }
        }
        mano(x, y)
    }

    private fun focos(q: Float) {
        if (lapiz) return
        for (i in 0..1) {
            val s = if (i == 0) -1f else 1f
            trazo.rewind(); trazo.moveTo(16 + s * 13, -5f); trazo.lineTo(16 + s * (6 + 5 * vaiven(q, 1f, i * .3f)), 27f); trazo.rLineTo(s * -9, 0f); trazo.close()
            figura(trazo, if (i == 1) ROSA else pico, .1f + .14f * golpe(q, 4))
        }
    }

    private fun plato(x: Float, giro: Float) {
        disco(x, 21.2f, 3.5f, HONDO); aro(x, 21.2f, 2.7f, .4f, colorDe(0xFF2C4384))
        movido(x, 21.2f) { lienzo.rotate(giro); figura(Caminos.aguja, CIELO, .7f) }
        disco(x, 21.2f, 1.1f, pico)
    }

    private fun mesa(q: Float) {
        cuadro(1.5f, 18.6f, 29f, 1.2f, colorDe(0xFF4A5B8C)); cuadro(1.5f, 19.6f, 29f, 7.4f, NOCHE); if (!lapiz) cuadro(1.5f, 26f, 29f, 1f, colorDe(0xFF0F1730))
        plato(7f, 80f * vaiven(q, 4f)); plato(25f, q * 1440f)
        for (i in 0..6) { val h = 1 + 2.6f * abs(sin(q * 25.13f + i * 1.3f)) * (.5f + .5f * golpe(q, 8)); cuadro(12.6f + i, 26 - h, .7f, h, if (i % 2 == 1) pico else CIELO) }
        mano(5.5f + 1.2f * vaiven(q, 4f), 18.6f, sombra)
        if (ahora.sinDer) mano(24f + .4f * vaiven(q, 8f), 18.4f)
    }

    private fun pistaDeBaile(q: Float) {
        for (i in 0..4) cuadro(-1f + i * 7, 25.3f, 6.4f, 1.3f, when ((i + (q * 8).toInt()) % 5) { 0 -> pico; 1 -> ROSA; 2 -> ORO; 3 -> CIELO; else -> VERDE }, (.45f + .5f * golpe(q, 8)) * .9f)
        if (q < .72f) for (i in 1..3) {
            val de = q - i * .03f
            if (de > 0f) { posar(MascotMood.Moonwalk, Baile.Normal, de, otra); cuadro(8f + otra.x, 24.3f, 14f, .8f, pico, .32f - i * .08f) }
        }
    }
}

/** Cuadros de más por arriba en los retratos, para que quepan los sombreros. */
internal const val AIRE_DE_RETRATO = 5

/** Una foto fija de ARVIKO de [ladoPx] de ancho. Con [aire] lleva [AIRE_DE_RETRATO] cuadros más por arriba. */
internal fun retrato(ladoPx: Int, mood: MascotMood = MascotMood.Headphones, q: Float = mood.quieto, traje: Traje? = null, prendas: List<Prenda> = emptyList(), papel: Color = Color.White, aire: Boolean = false, baile: Baile = Baile.Normal): Bitmap {
    val u = ladoPx / LADO_DE_ARVIKO
    val sobra = if (aire) AIRE_DE_RETRATO else 0
    val b = Bitmap.createBitmap(ladoPx, (ladoPx + sobra * u).toInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    c.scale(u, u); c.translate(0f, sobra.toFloat())
    PintorArviko().apply { vestir(traje, prendas, papel) }.pintar(c, mood, q, baile, seguida = mood.vueltas == 0)
    return b
}
