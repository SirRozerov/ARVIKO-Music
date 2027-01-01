package org.arviko.music.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as LienzoDeCompose
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.core.graphics.ColorUtils
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.arviko.music.data.Accesorio
import org.arviko.music.data.Aspecto
import org.arviko.music.ui.AIRE_DE_RETRATO
import org.arviko.music.ui.PRENDAS
import org.arviko.music.ui.Paleta
import org.arviko.music.ui.asegurarLectura
import org.arviko.music.ui.botonDePlay
import org.arviko.music.ui.conMarco
import org.arviko.music.ui.corrimientoDelIcono
import org.arviko.music.ui.formaDePortada
import org.arviko.music.ui.iconoDePlay
import org.arviko.music.ui.paletaDe
import org.arviko.music.ui.retrato
import org.arviko.music.ui.tiraDecorada
import org.arviko.music.ui.trajeDe

/** Puntos por dp de los dibujos chicos. El fondo va a 2 porque es grande y no tiene detalles finos. */
private const val FINO = 3f
private const val LADO_MARCO = 92
private const val LADO_CARATULA = 68
private const val LADO_BOTON = 34
/** Dónde empieza el título: margen, portada y hueco. */
private const val LETRAS_DP = 94f
private const val PUNTOS_DEL_FONDO = 2f

/** El widget con un aspecto puesto. Cada dibujo se guarda: el widget se repinta en cada pausa y cada canción. */
internal class WidgetVestido(val aspecto: Aspecto, private val accesorios: Set<Accesorio>) {
    val paleta: Paleta = paletaDe(aspecto)
    private var fondo: Pair<String, Bitmap>? = null
    private val botones = arrayOfNulls<Bitmap>(2)

    val arviko: Bitmap by lazy { retrato((40 * FINO).toInt(), traje = trajeDe(aspecto), prendas = prendas(), papel = paleta.fondo, aire = true) }

    private fun prendas() = accesorios.map(PRENDAS::getValue)

    fun esDe(a: Aspecto, puestos: Set<Accesorio>) = a == aspecto && puestos == accesorios

    fun sinPortada(): Bitmap {
        val b = Bitmap.createBitmap(204, 204, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(paleta.cardTop.toArgb())
        val foto = retrato(150, traje = trajeDe(aspecto), prendas = prendas(), papel = paleta.cardTop, aire = true)
        c.drawBitmap(foto, 27f, (204 - foto.height) / 2f - AIRE_DE_RETRATO, null)
        return b
    }

    fun fondo(tinte: Int, ancho: Int, alto: Int, radio: Float): Bitmap {
        val clave = "$tinte $ancho $alto"
        fondo?.takeIf { it.first == clave }?.let { return it.second }
        val vivo = tiraDecorada(aspecto, ancho, alto, ALTURAS[aspecto] ?: 0.5f)
        val pincel = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        val puntos = ancho.toFloat()
        // El color de la portada queda entero detrás de ella y baja hasta donde las letras se leen. Se calcula antes: corregirlo punto a punto dejaba rayas.
        val letras = (LETRAS_DP / (ancho / PUNTOS_DEL_FONDO)).coerceIn(0.1f, 0.8f)
        val queda = cuantoTinte(tinte)
        pincel.shader = bajada(tinte, 0f, puntos) { x ->
            if (x < letras) queda + (1f - queda) * (1f - escalon((x / letras - 0.45f) / 0.55f)) else queda * (1f - escalon((x - letras) / (letras * 1.2f)))
        }
        Canvas(vivo).drawRect(0f, 0f, puntos, alto.toFloat(), pincel)
        val legible = vivo.copy(Bitmap.Config.ARGB_8888, true)
        asegurarLectura(legible, paleta.fondo.toArgb(), listOf(paleta.texto.toArgb(), paleta.textoSuave.toArgb())) { 0f }
        val hasta = LADO_MARCO * 2f
        val c = Canvas(legible)
        val capa = c.saveLayer(0f, 0f, hasta, alto.toFloat(), null)
        c.drawBitmap(vivo, 0f, 0f, null)
        c.drawRect(0f, 0f, hasta, alto.toFloat(), Paint().apply {
            shader = bajada(-0x1000000, 0f, hasta) { x -> 1f - escalon((x - 0.5f) / 0.5f) }
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        })
        c.restoreToCount(capa)
        return redondeado(legible, radio).also { fondo = clave to it }
    }

    private fun cuantoTinte(tinte: Int): Float {
        val textos = listOf(paleta.texto.toArgb(), paleta.textoSuave.toArgb())
        return (10 downTo 0).map { it * 0.05f }.first { a ->
            val f = ColorUtils.blendARGB(paleta.fondo.toArgb(), tinte or (0xFF shl 24), a)
            a == 0f || textos.all { ColorUtils.calculateContrast(it or (0xFF shl 24), f) >= 5.0 }
        }
    }

    fun caratula(portada: Bitmap): Bitmap = dibujar(LADO_MARCO) {
        val lado = LADO_CARATULA * FINO
        translate((size.width - lado) / 2, (size.height - lado) / 2) {
            CanvasDrawScope().draw(this, layoutDirection, drawContext.canvas, Size(lado, lado)) {
                val forma = formaDePortada(aspecto).createOutline(size, layoutDirection, this)
                val borde = Path().apply { when (forma) { is Outline.Rectangle -> addRect(forma.rect); is Outline.Rounded -> addRoundRect(forma.roundRect); is Outline.Generic -> addPath(forma.path) } }
                val corte = minOf(portada.width, portada.height)
                conMarco(paleta) {
                    clipPath(borde, ClipOp.Intersect) {
                        drawImage(portada.asImageBitmap(), IntOffset((portada.width - corte) / 2, (portada.height - corte) / 2), IntSize(corte, corte), IntOffset.Zero, IntSize(size.width.toInt(), size.height.toInt()))
                    }
                }
            }
        }
    }

    fun play(suena: Boolean, icono: android.graphics.drawable.Drawable): Bitmap {
        val i = if (suena) 1 else 0
        return botones[i] ?: dibujar(LADO_BOTON) {
            // Las orejas, los dedos y las sombras de algunos botones se salen un poco: sin este aire el borde los corta.
            scale(0.92f) { botonDePlay(paleta) }
            val lado = size.width * if (aspecto == Aspecto.Gatito) 0.36f else 0.46f
            val corre = corrimientoDelIcono(aspecto)
            val x = (size.width - lado) / 2 + size.width * corre.x; val y = (size.height - lado) / 2 + size.height * corre.y
            icono.mutate().setTint(iconoDePlay(paleta).toArgb())
            icono.setBounds(x.toInt(), y.toInt(), (x + lado).toInt(), (y + lado).toInt())
            icono.draw(drawContext.canvas.nativeCanvas)
        }.also { botones[i] = it }
    }

    private fun dibujar(dp: Int, hacer: DrawScope.() -> Unit): Bitmap {
        val lado = (dp * FINO).toInt()
        val b = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
        CanvasDrawScope().draw(Density(FINO), LayoutDirection.Ltr, LienzoDeCompose(b.asImageBitmap()), Size(lado.toFloat(), lado.toFloat()), hacer)
        return b
    }

    private companion object {
        /** Qué trozo del dibujo alto de cada aspecto queda bonito en una tira. Los demás usan el centro. */
        val ALTURAS = mapOf(
            Aspecto.Neon to 0.7f, Aspecto.Tribal to 0.7f, Aspecto.Gatito to 0.25f, Aspecto.Malecon to 0.55f, Aspecto.Consola to 1f, Aspecto.Espacio to 0.7f, Aspecto.Selva to 1f,
            Aspecto.OroNegro to 0f, Aspecto.Enamorados to 0.12f, Aspecto.ParaMama to 0.85f, Aspecto.Carnaval to 0.12f, Aspecto.Brujas to 0.85f, Aspecto.Navidad to 0f, Aspecto.Medianoche to 0.25f,
        )
    }
}

private fun escalon(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Un degradado con muchas paradas: con solo dos o tres se ve la raya donde cambia de cuesta. */
private fun bajada(color: Int, desde: Float, hasta: Float, alfa: (Float) -> Float): Shader {
    val sitios = FloatArray(33) { it / 32f }
    return LinearGradient(desde, 0f, hasta, 0f, IntArray(33) { conAlfa(color, alfa(sitios[it])) }, sitios, Shader.TileMode.CLAMP)
}

private fun conAlfa(color: Int, alfa: Float) = (color and 0xFFFFFF) or ((alfa.coerceIn(0f, 1f) * 255).toInt() shl 24)

private fun redondeado(origen: Bitmap, radio: Float): Bitmap {
    val b = Bitmap.createBitmap(origen.width, origen.height, Bitmap.Config.ARGB_8888)
    val pincel = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.BitmapShader(origen, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    Canvas(b).drawRoundRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), radio, radio, pincel)
    return b
}
