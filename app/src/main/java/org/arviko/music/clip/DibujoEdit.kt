package org.arviko.music.clip

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import org.arviko.music.data.LetraApp
import org.arviko.music.ui.pincelInter
import org.arviko.music.ui.recurso
import kotlin.math.ceil

/** Lo que [crearClip] necesita de un dibujo para llenar el video cuadro a cuadro. */
interface DibujoDeVideo {
    fun pintar(c: Canvas, tMs: Float)
    /** Cuánto se acerca lo que haya detrás en ese momento. */
    fun zoomDelFondo(tMs: Float) = 1f
}

private const val ANCHO = 360f
private const val MARGEN = 30f
private const val CENTRO = 0.42f
private const val ENTRA_SUAVE = 700f
private const val SALE_SUAVE = 400f
private const val PASO_KARAOKE = 350f
private const val LINEAS_KARAOKE = 4

private fun frena(x: Float) = 1f - (1f - x.coerceIn(0f, 1f)).let { it * it * it }
private fun rebota(x: Float): Float { val y = x.coerceIn(0f, 1f) - 1f; return 1f + 2.9f * y * y * y + 1.9f * y * y }

/** El edit: foto que se mueve despacio y la letra encima. Sin foto se pinta solo lo de encima, para ponerlo sobre un video. [enVivo]: en la vista previa la foto sigue al dedo sin rehacer todo el dibujo. */
class DibujoEdit(private val context: Context, private val escena: EscenaClip, private val edit: PedidoEdit, internal val forma: FormaClip, anchoPx: Int = forma.ancho, altoPx: Int = forma.alto, private val enVivo: (() -> Encuadre)? = null) : DibujoDeVideo {
    private val escala = anchoPx / ANCHO
    private val alto = altoPx / escala
    private val cuadrado = forma == FormaClip.Cuadrado
    private val ancho = ANCHO - 2 * MARGEN
    private val lineas = lineasCantadas(escena.lineas)
    private val grupos = if (edit.sale == SaleLetra.Golpe) lineas.map(::enGrupos) else emptyList()
    private val fino = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tinta = Paint(Paint.FILTER_BITMAP_FLAG)
    private val tipo = edit.letra?.let { l -> runCatching { ResourcesCompat.getFont(context, l.recurso) }.getOrNull() }

    /** Donde puede caer la letra: el pie nunca se pisa con ella. */
    internal val sitioLetra = RectF(MARGEN, if (cuadrado) 24f else 60f, ANCHO - MARGEN, alto - if (cuadrado) 66f else 90f)
    private val centroY = (alto * CENTRO).coerceIn(sitioLetra.top, sitioLetra.bottom)

    private val anchoF = anchoPx.toFloat()
    private val altoF = altoPx.toFloat()
    private fun sitio(b: Bitmap, e: Encuadre) = e.dentro().sitio(b.width, b.height, anchoF, altoF).let { r -> RectF(r[0], r[1], r[2], r[3]) }
    private val foto: Bitmap? = edit.foto?.imagen?.let { b ->
        if (enVivo != null) b else Bitmap.createBitmap(anchoPx, altoPx, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(b, null, sitio(b, edit.encuadre), fino) }
    }
    private val pie = hacerPie()

    override fun pintar(c: Canvas, tMs: Float) {
        val t = tMs.coerceIn(0f, escena.duraMs.toFloat())
        foto?.let { b ->
            val m = movimientoDeFoto(edit.sale, t, escena.duraMs, desdeElGolpe(t))
            c.save()
            c.translate(0f, altoF * m.sube)
            c.scale(m.zoom, m.zoom, anchoF / 2, altoF / 2)
            if (enVivo != null) c.drawBitmap(b, null, sitio(b, enVivo()), fino) else c.drawBitmap(b, 0f, 0f, fino)
            c.restore()
        }
        c.save()
        c.scale(escala, escala)
        c.drawColor((edit.oscurecer.coerceIn(0f, 1f) * 0.8f * 255).toInt() shl 24)
        enPixeles(c, pie, 0f, alto - pie.height / escala, 1f)
        val pos = escena.inicioMs + t
        when (edit.sale) { SaleLetra.Suave -> suave(c, pos); SaleLetra.Golpe -> golpe(c, pos); SaleLetra.Karaoke -> karaoke(c, pos) }
        c.restore()
    }

    override fun zoomDelFondo(tMs: Float) = 1f + if (edit.sale == SaleLetra.Golpe) pulso(desdeElGolpe(tMs)) else 0f

    private fun desdeElGolpe(t: Float): Long {
        if (edit.sale != SaleLetra.Golpe) return -1
        val pos = (escena.inicioMs + t).toLong()
        val i = lineas.indexOfLast { it.desde <= pos }
        return grupos.getOrNull(i)?.lastOrNull { it.desde <= pos }?.let { pos - it.desde } ?: -1
    }

    private fun pincel(tam: Float, color: Int) = if (tipo == null) pincelInter(context, tam, 800, color, -0.02f) else TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tipo; textSize = tam; this.color = color }

    /** Encoge hasta que cabe entero: aquí no hay puntos suspensivos, porque son las palabras de la canción. */
    private fun bloque(texto: String, tam: Float, altoMaximo: Float, alineado: Layout.Alignment, interlinea: Float, ancho: Float = this.ancho): StaticLayout {
        val p = pincel(tam, -1)
        val palabras = texto.split(Regex("\\s+"))
        fun armar() = StaticLayout.Builder.obtain(texto, 0, texto.length, p, ancho.toInt()).setLineSpacing(0f, interlinea).setIncludePad(true).setAlignment(alineado).setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED).build()
        var l = armar()
        while (p.textSize > 9f && (l.height > altoMaximo || palabras.any { p.measureText(it) > ancho - 1 })) { p.textSize -= 1f; l = armar() }
        return l
    }

    private class Hecho(val disposicion: StaticLayout, val dibujos: List<Bitmap>)
    private val hechos = object : LinkedHashMap<String, Hecho>(16, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Hecho>?) = size > 8 }

    private fun dibujar(l: StaticLayout, borroso: Float): Bitmap = Bitmap.createBitmap(ceil((l.width + 2 * AIRE) * escala).toInt(), ceil((l.height + 2 * AIRE) * escala).toInt(), Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b).apply { scale(escala, escala); translate(AIRE, AIRE) }
        if (borroso > 0) l.paint.maskFilter = BlurMaskFilter(borroso, BlurMaskFilter.Blur.NORMAL) else {
            // La sombra se pinta como otra letra borrosa debajo: así se lee sobre una foto clara.
            l.paint.color = 0x8C000000.toInt(); l.paint.maskFilter = BlurMaskFilter(6f, BlurMaskFilter.Blur.NORMAL)
            c.save(); c.translate(0f, 2f); l.draw(c); c.restore()
            l.paint.color = -1; l.paint.maskFilter = null
        }
        l.draw(c)
        l.paint.maskFilter = null
    }

    private fun enPixeles(c: Canvas, b: Bitmap, x: Float, y: Float, alfa: Float) {
        if (alfa <= 0.004f) return
        tinta.alpha = (alfa.coerceIn(0f, 1f) * 255).toInt()
        c.save(); c.translate(x, y); c.scale(1 / escala, 1 / escala); c.drawBitmap(b, 0f, 0f, tinta); c.restore()
    }

    private fun arribaDe(h: Int) = (centroY - h / 2f).coerceIn(sitioLetra.top, maxOf(sitioLetra.top, sitioLetra.bottom - h))

    private fun suave(c: Canvas, pos: Float) {
        val l = lineas.getOrNull(lineas.indexOfLast { it.desde <= pos }) ?: return
        // La que ya sonaba al empezar sale puesta: el primer cuadro es la portada que enseñan WhatsApp y la galería.
        val entra = if (l.desde <= escena.inicioMs) 1f else frena((pos - l.desde) / minOf(ENTRA_SUAVE, (l.hasta - l.desde) * 0.4f))
        val queda = 1f - (1f - (l.hasta - pos) / minOf(SALE_SUAVE, (l.hasta - l.desde) * 0.25f)).coerceIn(0f, 1f)
        val h = hechos.getOrPut("s${l.desde}") { bloque(l.texto, if (cuadrado) 28f else 34f, sitioLetra.height(), Layout.Alignment.ALIGN_CENTER, 1.05f).let { b -> Hecho(b, BORROSOS.map { dibujar(b, it) }) } }
        val borroso = (1 - entra) * 9f + (1 - queda) * 7f
        val i = BORROSOS.indexOfLast { it <= borroso }.coerceIn(0, BORROSOS.size - 2)
        val entre = ((borroso - BORROSOS[i]) / (BORROSOS[i + 1] - BORROSOS[i])).coerceIn(0f, 1f)
        val y = arribaDe(h.disposicion.height)
        c.save()
        c.translate(0f, (1 - entra) * 10f)
        c.scale(1f + (1 - entra) * 0.05f, 1f, ANCHO / 2, 0f)
        for ((k, parte) in listOf(i to 1 - entre, i + 1 to entre)) enPixeles(c, h.dibujos[k], MARGEN - AIRE, y - AIRE, entra * queda * parte)
        c.restore()
    }

    private fun golpe(c: Canvas, pos: Float) {
        val n = lineas.indexOfLast { it.desde <= pos }
        val l = lineas.getOrNull(n) ?: return
        val g = grupos[n].indexOfLast { it.desde <= pos }.coerceAtLeast(0)
        val p = grupos[n][g]
        val v = if (p.desde <= escena.inicioMs) 1f else (pos - p.desde) / 1000f
        val a = rebota(v / 0.22f)
        val h = hechos.getOrPut("g${p.desde}") { bloque(p.texto, if (cuadrado) 50f else 60f, sitioLetra.height(), Layout.Alignment.ALIGN_CENTER, 0.95f).let { Hecho(it, listOf(dibujar(it, 0f))) } }
        val alto = h.disposicion.height
        val y = arribaDe(alto)
        c.save()
        c.translate(ANCHO / 2, y + alto / 2f)
        (0.6f + 0.4f * a).let { c.scale(it, it) }
        c.rotate((1 - a) * if (g % 2 == 0) -4f else 4f)
        enPixeles(c, h.dibujos[0], -ancho / 2 - AIRE, -alto / 2f - AIRE, minOf(v / 0.08f, (l.hasta - pos) / 120f))
        c.restore()
    }

    private val altoDeKaraoke = sitioLetra.height().coerceAtMost(if (cuadrado) 260f else 380f)

    // Más estrecha que las demás: la línea que se canta crece hacia la derecha.
    private fun bloqueKaraoke(i: Int) = bloque(lineas[i].texto, if (cuadrado) 20f else 24f, (altoDeKaraoke - 3 * HUECO) / LINEAS_KARAOKE, Layout.Alignment.ALIGN_NORMAL, 1.05f, ancho / 1.06f)
    private val arribaKaraoke by lazy {
        val altos = lineas.indices.filter { lineas[it].hasta > escena.inicioMs && lineas[it].desde < escena.inicioMs + escena.duraMs }.map { bloqueKaraoke(it).height + HUECO }
        (centroY - LINEAS_KARAOKE * (altos.average().toFloat().takeIf { it > 0 } ?: 0f) / 2).coerceIn(sitioLetra.top, maxOf(sitioLetra.top, sitioLetra.bottom - altoDeKaraoke))
    }

    private fun hechaKaraoke(i: Int) = hechos.getOrPut("k$i") { bloqueKaraoke(i).let { Hecho(it, listOf(dibujar(it, 0f))) } }

    private fun karaoke(c: Canvas, pos: Float) {
        if (lineas.isEmpty()) return
        val actual = lineas.indexOfLast { it.desde <= pos }
        // Se queda en la primera hasta que empiece: ver lo que viene es la gracia del karaoke.
        val toca = actual.coerceAtLeast(0)
        val paso = if (actual <= 0 || lineas[actual].desde <= escena.inicioMs) 1f else ((pos - lineas[actual].desde) / minOf(PASO_KARAOKE, (lineas[actual].hasta - lineas[actual].desde).toFloat())).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        fun alto(i: Int) = hechaKaraoke(i).disposicion.height + HUECO
        // Queda siempre una ya cantada arriba; al cambiar de línea, todo sube lo que mide la que se va.
        val primera = (toca - 1).coerceAtLeast(0)
        val seVa = if (toca >= 2) alto(toca - 2) * (1 - paso) else 0f
        var y = arribaKaraoke + seVa
        if (seVa > 0.5f) lineaDeKaraoke(c, toca - 2, y - alto(toca - 2), pos, 0.75f * (1 - paso), 0f)
        for (i in primera..minOf(primera + LINEAS_KARAOKE - 1, lineas.lastIndex)) {
            val ultima = i == primera + LINEAS_KARAOKE - 1 && toca >= 2
            val cerca = if (i == actual) paso else if (i == actual - 1) 1 - paso else 0f
            lineaDeKaraoke(c, i, y, pos, (if (i < actual) 0.75f + 0.25f * cerca else 0.5f + 0.5f * cerca) * if (ultima) paso else 1f, cerca)
            y += alto(i)
        }
    }

    private fun lineaDeKaraoke(c: Canvas, i: Int, y: Float, pos: Float, alfa: Float, activa: Float) {
        val h = hechaKaraoke(i); val l = h.disposicion; val b = h.dibujos[0]
        c.save()
        (1f + 0.06f * activa).let { c.scale(it, it, MARGEN, y + l.height / 2f) }
        enPixeles(c, b, MARGEN - AIRE, y - AIRE, alfa * 0.5f)
        val van = letrasCantadas(lineas[i], pos)
        for (r in 0 until l.lineCount) {
            val a = l.getLineStart(r); val z = l.getLineVisibleEnd(r)
            if (van <= a) break
            val derecha = if (van >= z) ANCHO else {
                val n = van.toInt()
                val x = l.getPrimaryHorizontal(n); val x2 = if (n + 1 >= z) l.getLineRight(r) else l.getPrimaryHorizontal(n + 1)
                MARGEN + x + (x2 - x) * (van - n)
            }
            // El borde del relleno se difumina en tiras: un corte recto parte las letras y tiembla al avanzar.
            val tiras = if (van >= z) 1 else 5
            for (k in 0 until tiras) {
                c.save()
                c.clipRect(if (k == 0) 0f else derecha + (k - 1) * 2.5f, y + l.getLineTop(r) - (if (r == 0) AIRE else 0f), if (tiras == 1) ANCHO else derecha + k * 2.5f, y + l.getLineBottom(r) + if (r == l.lineCount - 1) AIRE else 0f)
                val falta = 1f - k / 5f
                // Encima de la tenue: juntas dan el blanco entero.
                enPixeles(c, b, MARGEN - AIRE, y - AIRE, alfa * falta / (2f - alfa).coerceAtLeast(1f))
                c.restore()
            }
        }
        c.restore()
    }

    internal fun letrasCantadas(l: LineaCantada, pos: Float): Float {
        var desde = 0
        for (p in l.palabras) {
            val a = l.texto.indexOf(p.texto, desde).coerceAtLeast(desde)
            if (pos < p.desde) return a.toFloat().coerceAtMost(desde.toFloat())
            if (pos < p.hasta) return a + p.texto.length * (pos - p.desde) / (p.hasta - p.desde)
            desde = a + p.texto.length
        }
        return l.texto.length.toFloat()
    }

    private fun hacerPie(): Bitmap {
        val alto = 76f
        val b = Bitmap.createBitmap(ceil(ANCHO * escala).toInt(), ceil(alto * escala).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b).apply { scale(escala, escala) }
        c.drawRect(0f, 0f, ANCHO, alto, Paint().apply { shader = LinearGradient(0f, 0f, 0f, alto, 0, 0x73000000, Shader.TileMode.CLAMP) })
        val base = if (cuadrado) 12f else 26f
        fun linea(texto: String, final: String, tam: Float, peso: Int, y: Float) {
            val p = pincelInter(context, tam, peso, -1).apply { setShadowLayer(3f, 0f, 1f, 0x99000000.toInt()) }
            // Si no cabe, se recorta el nombre del artista y nunca el de la app.
            val t = TextUtils.ellipsize(texto, p, ancho - p.measureText(final), TextUtils.TruncateAt.END).toString() + final
            c.drawText(t, (ANCHO - p.measureText(t)) / 2, y, p)
        }
        linea(escena.titulo, "", 14f, 700, alto - base - 16f)
        linea(escena.artista, if (escena.artista.isBlank()) "ARVIKO Music" else " · ARVIKO Music", 11f, 500, alto - base)
        return b
    }

    private companion object {
        const val AIRE = 24f
        const val HUECO = 12f
        val BORROSOS = listOf(0f, 3f, 9f)
    }
}
