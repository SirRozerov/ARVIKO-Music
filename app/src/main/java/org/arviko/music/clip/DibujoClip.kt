package org.arviko.music.clip

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.asAndroidBitmap
import org.arviko.music.data.Letras
import org.arviko.music.data.Linea
import org.arviko.music.data.formatDuration
import org.arviko.music.ui.MascotMood
import org.arviko.music.ui.fotograma
import org.arviko.music.ui.manchaDe
import org.arviko.music.ui.pincelInter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.sin

enum class EstiloClip(val nombre: String) { Reproductor("Tu reproductor"), Letra("Letra grande"), Disco("Disco que gira") }

enum class FormaClip(val nombre: String, val ancho: Int, val alto: Int) { Vertical("Vertical", 720, 1280), Cuadrado("Cuadrado", 720, 720) }

/** Lo que se ve de una canción durante el trozo elegido. */
class EscenaClip(
    val titulo: String, val artista: String, val portada: Bitmap?, val onda: FloatArray?, val lineas: List<Linea>,
    val inicioMs: Long, val duraMs: Long, val cancionMs: Long, val trozo: FloatArray? = null, val texto: String = "",
)

const val MAX_TEXTO = 60

/** El texto propio en una sola línea y con [MAX_TEXTO] letras como mucho. Un emoji compuesto cuenta como una y nunca se parte. */
fun textoDelClip(escrito: String): String {
    val t = escrito.replace(Regex("[\\r\\n\\t\\u2028\\u2029]+"), " ").filterNot { it.isISOControl() }
    return t.substring(0, cortes(t).elementAtOrElse(MAX_TEXTO - 1) { t.length })
}

fun letrasDe(t: String): Int = cortes(t).size

private fun cortes(t: String): List<Int> {
    val b = android.icu.text.BreakIterator.getCharacterInstance().apply { setText(t) }
    return generateSequence { b.next().takeIf { it != android.icu.text.BreakIterator.DONE } }.toList()
}

private const val ANCHO = 360f
private const val PASO_DE_LINEA_MS = 400f
private const val BAILE_MS = 200L
private const val VUELTA_DEL_DISCO_MS = 5_000f
private const val AZUL = 0xFF0A6CFF.toInt()

private fun mezcla(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun conAlfa(color: Int, alfa: Float) = (color and 0xFFFFFF) or ((((color ushr 24) * alfa).toInt().coerceIn(0, 255)) shl 24)

/** Dibuja cada instante del video en unidades de 360 de ancho. La vista previa y el archivo usan este mismo dibujo. */
class DibujoClip(private val context: Context, private val escena: EscenaClip, private val estilo: EstiloClip, internal val forma: FormaClip, private val tema: TemaClip, anchoPx: Int = forma.ancho, altoPx: Int = forma.alto) {
    private val escala = anchoPx / ANCHO
    private val alto = altoPx / escala
    private val cuadrado = forma == FormaClip.Cuadrado
    private val conLetra = escena.lineas.isNotEmpty()
    private val liso = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fino = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val foto = cuadroDePortada()

    private val propio = escena.texto.trim()
    private val conTexto = propio.isNotEmpty()

    /** Lugar del texto de la persona. Sin texto no existe y lo demás ocupa su sitio. */
    internal val sitioTexto: RectF = when {
        !conTexto -> RectF()
        estilo == EstiloClip.Letra -> if (cuadrado) RectF(24f, 67f, 336f, 101f) else RectF(28f, 104f, 332f, 150f)
        else -> if (cuadrado) RectF(24f, 40f, 336f, 74f) else RectF(26f, 72f, 334f, 118f)
    }
    internal var sitioTitulo = RectF()
        private set
    internal val sitioLetra: RectF = when (estilo) {
        EstiloClip.Reproductor -> if (cuadrado) RectF(24f, 206f, 336f, 300f) else RectF(26f, 384f, 334f, 548f)
        EstiloClip.Letra -> if (cuadrado) RectF(24f, if (conTexto) 106f else 74f, 336f, 288f) else RectF(28f, if (conTexto) 158f else 112f, 332f, 530f)
        EstiloClip.Disco -> if (cuadrado) RectF(24f, 250f, 336f, 306f) else RectF(26f, 452f, 334f, 544f)
    }
    private val letra: LetraCantada? = if (!conLetra) null else when (estilo) {
        EstiloClip.Reproductor -> LetraCantada(if (cuadrado) 16f else 23f, 1, 1, 0.5f, false, 0.5f)
        EstiloClip.Letra -> LetraCantada(if (cuadrado) 22f else 32f, 2, 1, 0.42f, true, 0.56f)
        EstiloClip.Disco -> LetraCantada(if (cuadrado) 16f else 21f, 0, 0, 0f, false, 0.5f)
    }

    private val quieto: Bitmap = Bitmap.createBitmap(anchoPx, altoPx, Bitmap.Config.ARGB_8888)
    private val disco: Bitmap? = if (estilo == EstiloClip.Disco) hacerDisco() else null

    init { Canvas(quieto).let { it.scale(escala, escala); fondo(it); loQueNoSeMueve(it) } }

    fun pintar(c: Canvas, tMs: Long) = pintar(c, tMs.toFloat())

    fun pintar(c: Canvas, tMs: Float) {
        val t = tMs.coerceIn(0f, escena.duraMs.toFloat())
        c.drawBitmap(quieto, 0f, 0f, null)
        c.save()
        c.scale(escala, escala)
        marca(c, t)
        when (estilo) {
            EstiloClip.Reproductor -> { if (!conLetra) portadaQueRespira(c, t); onda(c, t) }
            EstiloClip.Letra -> barra(c, t, if (cuadrado) 302f else 552f, 3f)
            EstiloClip.Disco -> { girarDisco(c, t); barra(c, t, if (cuadrado) 320f else 568f, 4f); tiempos(c, t, if (cuadrado) 328f else 580f) }
        }
        letra?.pintar(c, t)
        c.restore()
    }

    internal fun soloFondo(): Bitmap = Bitmap.createBitmap(quieto.width, quieto.height, Bitmap.Config.ARGB_8888).also { b -> Canvas(b).let { it.scale(escala, escala); fondo(it) } }

    private fun cuadroDePortada(): Bitmap? {
        val b = escena.portada ?: return null
        // Una portada en memoria gráfica no se puede pintar en un lienzo normal.
        return if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false)
    }

    private fun fondo(c: Canvas) {
        val caja = RectF(0f, 0f, ANCHO, alto)
        if (tema.fondo != null) {
            c.drawRect(caja, Paint().apply { shader = LinearGradient(0f, 0f, 0f, alto, tema.fondo.first, tema.fondo.second, Shader.TileMode.CLAMP) })
            return
        }
        c.drawColor(0xFF0A3A8C.toInt())
        val lado = maxOf(ANCHO, alto) + 40f
        foto?.let { c.drawBitmap(manchaDe(it), null, RectF((ANCHO - lado) / 2, (alto - lado) / 2, (ANCHO + lado) / 2, (alto + lado) / 2), Paint(Paint.FILTER_BITMAP_FLAG)) }
        c.drawRect(caja, Paint().apply { shader = LinearGradient(0f, 0f, 0f, alto, 0x99000000.toInt(), 0xBF000000.toInt(), Shader.TileMode.CLAMP) })
    }

    private fun loQueNoSeMueve(c: Canvas) {
        val (mx, my) = sitioDeMarca()
        val mascota = ladoMascota()
        val letraMarca = pincel(if (cuadrado) 13f else 16f, 650, tema.texto)
        c.drawText("ARVIKO Music", mx + mascota + 6f, my + mascota * 0.66f, letraMarca)
        if (conTexto) {
            val l = caja(propio, sitioTexto.width(), if (cuadrado) 14f else 19f, 600, tema.texto, 2, if (estilo == EstiloClip.Letra) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_CENTER)
            poner(c, l, sitioTexto.left, sitioTexto.centerY() - l.height / 2f)
        }
        when (estilo) {
            EstiloClip.Reproductor -> {
                if (conLetra) {
                    val abajo = if (cuadrado) 154f else 290f
                    val lado = if (cuadrado) (if (conTexto) 77f else 108f) else if (conTexto) 164f else 208f
                    portada(c, (ANCHO - lado) / 2, abajo - lado, lado, if (cuadrado) 12f else 18f)
                    if (cuadrado) titulares(c, RectF(24f, 162f, 336f, 202f), 17f, 12f, 1) else titulares(c, RectF(26f, 304f, 334f, 376f), 22f, 15f, 2)
                } else if (cuadrado) titulares(c, RectF(24f, 238f, 336f, 296f), 19f, 13f, 1) else titulares(c, RectF(26f, 416f, 334f, 520f), 27f, 17f, 2)
            }
            EstiloClip.Letra -> {
                val lado = if (cuadrado) 46f else 60f
                val x = if (cuadrado) 24f else 28f
                val y = if (cuadrado) 16f else 34f
                portada(c, x, y, lado, 10f)
                titulares(c, RectF(x + lado + 12f, y, 332f, y + lado), if (cuadrado) 16f else 19f, if (cuadrado) 12f else 14f, 1, centrado = false)
            }
            EstiloClip.Disco -> if (cuadrado) titulares(c, RectF(24f, 206f, 336f, 246f), 17f, 12f, 1) else titulares(c, RectF(26f, 372f, 334f, 444f), 22f, 15f, 2)
        }
    }

    private fun ladoMascota() = if (cuadrado) 30f else 42f

    private fun sitioDeMarca(): Pair<Float, Float> {
        val texto = pincel(if (cuadrado) 13f else 16f, 650, tema.texto).measureText("ARVIKO Music")
        val x = (ANCHO - ladoMascota() - 6f - texto) / 2
        return x to if (estilo == EstiloClip.Letra) (if (cuadrado) 316f else 576f) else if (cuadrado) 9f else 26f
    }

    // Ampliada de antemano, cada postura se puede mover fracciones de píxel; ampliándola al vuelo saltaría de píxel en píxel.
    private val posturas by lazy {
        val px = (ladoMascota() * escala).toInt()
        List(MascotMood.Dancing.fotogramas) { i -> Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(fotograma(MascotMood.Dancing, i).asAndroidBitmap(), null, Rect(0, 0, px, px), SIN_FILTRO) } }
    }

    /** Pone un dibujo ya hecho a su tamaño, con [x] e [y] en unidades del video. */
    private fun enPixeles(c: Canvas, b: Bitmap, x: Float, y: Float, p: Paint, s: Float = 1f) {
        c.save()
        c.translate(x, y)
        c.scale(s / escala, s / escala)
        c.drawBitmap(b, 0f, 0f, p)
        c.restore()
    }

    private fun marca(c: Canvas, t: Float) {
        val (x, y) = sitioDeMarca()
        val lado = ladoMascota()
        val cuadro = (t / BAILE_MS % MascotMood.Dancing.fotogramas).toInt()
        val salto = abs(sin(t / BAILE_MS * PI.toFloat() / 2)) * lado * 0.06f
        enPixeles(c, posturas[cuadro], x, y - salto, fino)
    }

    private fun pincel(tam: Float, peso: Int, color: Int, junta: Float = 0f) = pincelInter(context, tam, peso, color, junta)

    private fun caja(texto: String, ancho: Float, tam: Float, peso: Int, color: Int, lineas: Int, alineado: Layout.Alignment, minimo: Float = tam * 0.6f): StaticLayout {
        val p = pincel(tam, peso, color, -0.015f)
        fun armar() = StaticLayout.Builder.obtain(texto, 0, texto.length, p, ancho.toInt()).setMaxLines(lineas).setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(0f, 1.08f).setIncludePad(false).setAlignment(alineado).setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED).build()
        val palabras = texto.split(' ')
        fun cabe(l: StaticLayout) = l.getEllipsisCount(l.lineCount - 1) == 0 && l.lineCount <= lineas && palabras.all { p.measureText(it) <= ancho }
        var l = armar()
        while (!cabe(l) && p.textSize > minimo) { p.textSize -= 0.5f; l = armar() }
        return l
    }

    private fun poner(c: Canvas, l: StaticLayout, x: Float, y: Float) { c.save(); c.translate(x, y); l.draw(c); c.restore() }

    private fun titulares(c: Canvas, zona: RectF, tamTitulo: Float, tamArtista: Float, lineas: Int, centrado: Boolean = true) {
        val lado = if (centrado) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL
        val titulo = caja(escena.titulo, zona.width(), tamTitulo, 750, tema.texto, lineas, lado)
        val artista = caja(escena.artista, zona.width(), tamArtista, 450, tema.suave, 1, lado, tamArtista * 0.85f)
        val hueco = 4f
        val y = zona.top + (zona.height() - titulo.height - hueco - artista.height).coerceAtLeast(0f) / 2
        poner(c, titulo, zona.left, y)
        poner(c, artista, zona.left, y + titulo.height + hueco)
        sitioTitulo = RectF(zona.left, y, zona.right, y + titulo.height)
    }

    private fun portada(c: Canvas, x: Float, y: Float, lado: Float, radio: Float) {
        val sitio = RectF(x, y, x + lado, y + lado)
        val sombra = lado * 0.08f
        c.drawRoundRect(RectF(x + 3f, y + sombra * 0.6f, x + lado - 3f, y + lado + sombra * 0.5f), radio, radio, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66000000; maskFilter = BlurMaskFilter(sombra.coerceAtLeast(4f), BlurMaskFilter.Blur.NORMAL) })
        c.save()
        c.clipPath(Path().apply { addRoundRect(sitio, radio, radio, Path.Direction.CW) })
        fotoEn(c, sitio)
        c.restore()
    }

    private fun fotoEn(c: Canvas, sitio: RectF) {
        val b = foto
        if (b == null) {
            c.drawRect(sitio, Paint().apply { color = AZUL })
            val aire = sitio.width() * 0.14f
            c.drawBitmap(fotograma(MascotMood.Headphones, 5).asAndroidBitmap(), null, RectF(sitio.left + aire, sitio.top + aire, sitio.right - aire, sitio.bottom - aire), SIN_FILTRO)
        } else {
            val corte = minOf(b.width, b.height)
            c.drawBitmap(b, Rect((b.width - corte) / 2, (b.height - corte) / 2, (b.width + corte) / 2, (b.height + corte) / 2), sitio, fino)
        }
    }

    private val portadaGrande: Bitmap? by lazy {
        val lado = if (cuadrado) (if (conTexto) 146f else 178f) else if (conTexto) 262f else 296f
        val aire = 40f
        val px = ((lado + aire * 2) * escala).toInt()
        Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { b -> Canvas(b).let { it.scale(escala, escala); portada(it, aire, aire, lado, 20f) } }
    }

    private fun portadaQueRespira(c: Canvas, t: Float) {
        val b = portadaGrande ?: return
        val lado = b.width / escala * (1f + 0.018f * sin(t / 4_000f * 2 * PI.toFloat()))
        val y = if (cuadrado) (if (conTexto) 152f else 136f) else if (conTexto) 260f else 246f
        c.drawBitmap(b, null, RectF(ANCHO / 2 - lado / 2, y - lado / 2, ANCHO / 2 + lado / 2, y + lado / 2), fino)
    }

    private fun parte(t: Float) = (t / escena.duraMs.coerceAtLeast(1)).coerceIn(0f, 1f)

    private fun nivelDeOnda(parteDelTrozo: Float): Float {
        val o = escena.trozo ?: escena.onda ?: return 0.35f
        val parte = if (escena.trozo != null) parteDelTrozo else (escena.inicioMs + parteDelTrozo * escena.duraMs) / escena.cancionMs.coerceAtLeast(1)
        val sitio = (parte * o.size - 0.5f).coerceIn(0f, o.size - 1f)
        val i = floor(sitio).toInt()
        return mezcla(o[i], o[(i + 1).coerceAtMost(o.size - 1)], sitio - i)
    }

    private fun onda(c: Canvas, t: Float) {
        val y = if (cuadrado) 317f else 574f
        val altura = if (cuadrado) 20f else 32f
        val x0 = 24f
        val paso = 5.2f
        val n = ((ANCHO - 2 * x0) / paso).toInt()
        for (i in 0 until n) {
            val h = altura * (0.14f + 0.86f * nivelDeOnda((i + 0.5f) / n))
            val x = x0 + i * paso
            val hecha = (parte(t) * n - i).coerceIn(0f, 1f)
            for ((color, fuerza) in listOf(tema.riel to 1f, tema.barra to hecha)) if (fuerza > 0f) c.drawRoundRect(RectF(x, y - h / 2, x + 3.2f, y + h / 2), 1.6f, 1.6f, liso.apply { this.color = conAlfa(color, fuerza) })
        }
        tiempos(c, t, if (cuadrado) 332f else 598f)
    }

    private fun barra(c: Canvas, t: Float, y: Float, grueso: Float) {
        val x0 = if (estilo == EstiloClip.Letra && !cuadrado) 28f else 24f
        val x1 = ANCHO - x0
        c.drawRoundRect(RectF(x0, y, x1, y + grueso), grueso / 2, grueso / 2, liso.apply { color = tema.riel })
        c.drawRoundRect(RectF(x0, y, mezcla(x0 + grueso, x1, parte(t)), y + grueso), grueso / 2, grueso / 2, liso.apply { color = tema.barra })
    }

    private val letraTiempo by lazy { pincel(if (cuadrado) 11f else 13f, 550, tema.suave) }

    private fun tiempos(c: Canvas, t: Float, y: Float) {
        val base = y + letraTiempo.textSize
        c.drawText(formatDuration(t.toLong()), 24f, base, letraTiempo)
        // El sonido se corta en bloques y mide unas centésimas menos: 15 segundos dirían «0:14».
        val total = formatDuration(escena.duraMs + 500)
        c.drawText(total, ANCHO - 24f - letraTiempo.measureText(total), base, letraTiempo)
    }

    private fun ladoDisco() = if (cuadrado) (if (conTexto) 124f else 154f) else if (conTexto) 234f else 272f

    private fun hacerDisco(): Bitmap {
        val px = (ladoDisco() * escala).toInt()
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val r = px / 2f
        c.drawCircle(r, r, r - 1f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0B0B0E.toInt() })
        val surco = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = r * 0.006f; color = 0x24FFFFFF }
        var s = r * 0.52f
        while (s < r * 0.97f) { c.drawCircle(r, r, s, surco); s += r * 0.028f }
        val centro = r * 0.46f
        c.save()
        c.clipPath(Path().apply { addCircle(r, r, centro, Path.Direction.CW) })
        fotoEn(c, RectF(r - centro, r - centro, r + centro, r + centro))
        c.restore()
        c.drawCircle(r, r, r * 0.035f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0B0B0E.toInt() })
        return b
    }

    // El brillo es de la luz, no del disco: se queda quieto mientras los surcos giran debajo.
    private val brillo by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = SweepGradient(0f, 0f, intArrayOf(0, 0x2EFFFFFF, 0, 0, 0x2EFFFFFF, 0, 0), floatArrayOf(0f, 0.12f, 0.24f, 0.5f, 0.62f, 0.74f, 1f))
            style = Paint.Style.STROKE; strokeWidth = ladoDisco() * 0.25f
        }
    }

    private fun girarDisco(c: Canvas, t: Float) {
        val b = disco ?: return
        val lado = ladoDisco()
        c.save()
        c.translate(ANCHO / 2, (if (cuadrado) 200f else 356f) - lado / 2)
        c.save()
        c.rotate(t / VUELTA_DEL_DISCO_MS * 360f % 360f)
        c.drawBitmap(b, null, RectF(-lado / 2, -lado / 2, lado / 2, lado / 2), fino)
        c.restore()
        c.drawCircle(0f, 0f, lado * 0.37f, brillo)
        c.drawCircle(0f, 0f, lado / 2 - 0.6f, liso.apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = 0x33FFFFFF })
        liso.style = Paint.Style.FILL
        c.restore()
    }

    /** Las líneas suben de seguido: la que se canta va grande y las demás se encogen y se apagan según se alejan. */
    private inner class LetraCantada(private val tam: Float, private val antes: Int, private val despues: Int, private val tenue: Float, private val aLaIzquierda: Boolean, private val ancla: Float) {
        private val hueco = tam * 0.5f
        private val primera = Letras.indiceActual(escena.lineas, escena.inicioMs)
        private val tinta = Paint(Paint.FILTER_BITMAP_FLAG)
        private val hechas = HashMap<Int, Bitmap>()

        // El texto se coloca en píxeles enteros: escrito de nuevo en cada cuadro sube a saltitos y tiembla al cambiar de tamaño. Como dibujo se desliza de verdad.
        private fun dibujada(i: Int) = hechas.getOrPut(i) {
            val texto = escena.lineas[i].texto.ifBlank { "♪" }
            val l = caja(texto, sitioLetra.width(), tam, 750, tema.texto, 3, if (aLaIzquierda) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_CENTER)
            Bitmap.createBitmap(ceil(l.width * escala).toInt() + 2 * AIRE_PX, ceil(l.height * escala).toInt().coerceAtLeast(1) + 2 * AIRE_PX, Bitmap.Config.ARGB_8888).also { b ->
                Canvas(b).run { translate(AIRE_PX.toFloat(), AIRE_PX.toFloat()); scale(escala, escala); l.draw(this) }
            }
        }

        private fun alto(i: Int) = (dibujada(i).height - 2 * AIRE_PX) / escala

        private fun encoge(d: Float) = mezcla(1f, 0.72f, abs(d).coerceAtMost(1f))

        private fun alfa(d: Float): Float {
            val lejos = abs(d)
            val vecinas = if (d < 0) antes else despues
            return if (lejos <= 1f && vecinas > 0) mezcla(1f, tenue, lejos) else if (vecinas == 0) (1f - lejos * 1.6f).coerceAtLeast(0f) else tenue * (vecinas + 1 - lejos).coerceIn(0f, 1f)
        }

        /** Qué línea está en el centro en el instante [t]; entre dos líneas da un número intermedio. */
        fun foco(t: Float): Float {
            val lineas = escena.lineas
            val i = Letras.indiceActual(lineas, escena.inicioMs + t.toLong())
            // El primer cuadro es la portada que enseñan WhatsApp y la galería: su línea sale ya colocada, sin entrar desde la anterior.
            if (i <= primera) return i.toFloat()
            var antes = i - 1
            while (antes > 0 && lineas[antes].ms >= lineas[i].ms) antes--
            // En un rap las líneas llegan antes de que acabe el paso: se acorta para terminarlo en vez de dar un salto.
            val paso = lineas.getOrNull(i + 1)?.let { minOf(PASO_DE_LINEA_MS, (it.ms - lineas[i].ms).toFloat()) } ?: PASO_DE_LINEA_MS
            val x = ((escena.inicioMs - lineas[i].ms + t) / paso.coerceAtLeast(1f)).coerceIn(0f, 1f)
            return antes + (i - antes) * x * x * (3 - 2 * x)
        }

        fun pintar(c: Canvas, t: Float) {
            val lineas = escena.lineas
            val foco = foco(t)
            val abajo = floor(foco).toInt()
            val desde = (abajo - antes - 1).coerceAtLeast(0)
            val hasta = (abajo + despues + 2).coerceAtMost(lineas.lastIndex)
            hechas.keys.retainAll { it in desde - 1..hasta + 1 }
            val altos = FloatArray(hasta - desde + 1) { alto(desde + it) * encoge(desde + it - foco) }
            val medios = FloatArray(altos.size)
            var y = 0f
            for (k in altos.indices) { medios[k] = y + altos[k] / 2; y += altos[k] + hueco }
            fun medio(j: Int) = if (j < desde) medios.first() - altos.first() - hueco else medios[(j - desde).coerceAtMost(medios.lastIndex)]
            // Parada, la línea que se canta cae en un píxel entero y se ve nítida.
            fun reposo(j: Int): Float { val a = if (j < 0) 0f else alto(j.coerceAtMost(lineas.lastIndex)) / 2; return round((sitioLetra.top + sitioLetra.height() * ancla - a) * escala) / escala + a }
            val entre = foco - abajo
            val corre = mezcla(reposo(abajo), reposo(abajo + 1), entre) - mezcla(medio(abajo), medio(abajo + 1), entre)
            val izquierda = round(sitioLetra.left * escala) / escala
            for (k in altos.indices) {
                val j = desde + k
                val arriba = corre + medios[k] - altos[k] / 2
                val sale = maxOf(sitioLetra.top - arriba, arriba + altos[k] - sitioLetra.bottom, 0f)
                val a = alfa(j - foco) * (1f - sale / minOf(altos[k] * 0.35f, tam * 0.6f)).coerceIn(0f, 1f)
                if (a <= 0.004f) continue
                val s = encoge(j - foco)
                val aire = AIRE_PX * s / escala
                tinta.alpha = (a * 255).toInt()
                enPixeles(c, dibujada(j), izquierda + (if (aLaIzquierda) 0f else sitioLetra.width() * (1 - s) / 2) - aire, arriba - aire, tinta, s)
            }
        }
    }

    internal fun focoDeLetra(t: Float) = letra?.foco(t)

    private companion object { val SIN_FILTRO = Paint().apply { isFilterBitmap = false }; const val AIRE_PX = 4 }
}
