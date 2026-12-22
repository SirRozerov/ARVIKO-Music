package org.arviko.music.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader

const val AZUL_WIDGET = 0xFF0B1426.toInt()
private const val LADO = 24

/** Un color que representa la portada: pesan más los puntos vivos, y nunca sale tan claro que tape las letras blancas. Una portada gris da gris. */
fun colorDePortada(portada: Bitmap): Int {
    val origen = if (portada.config == Bitmap.Config.ARGB_8888) portada else portada.copy(Bitmap.Config.ARGB_8888, false)
    val chica = Bitmap.createScaledBitmap(origen, LADO, LADO, true)
    val puntos = IntArray(LADO * LADO).also { chica.getPixels(it, 0, LADO, 0, 0, LADO, LADO) }
    val hsv = FloatArray(3)
    var r = 0f; var g = 0f; var b = 0f; var peso = 0f
    for (p in puntos) {
        Color.colorToHSV(p, hsv)
        val k = 0.08f + hsv[1] * hsv[2]
        r += Color.red(p) * k; g += Color.green(p) * k; b += Color.blue(p) * k; peso += k
    }
    Color.colorToHSV(Color.rgb((r / peso).toInt(), (g / peso).toInt(), (b / peso).toInt()), hsv)
    hsv[2] = hsv[2].coerceIn(0.28f, 0.68f)
    return Color.HSVToColor(hsv)
}

internal fun mezclar(a: Int, b: Int, cuanto: Float): Int {
    fun m(x: Int, y: Int) = (x + (y - x) * cuanto).toInt()
    return Color.rgb(m(Color.red(a), Color.red(b)), m(Color.green(a), Color.green(b)), m(Color.blue(a), Color.blue(b)))
}

/** Fondo del widget: azul oscuro, con el color de la portada en el lado izquierdo. */
fun fondoDeWidget(tinte: Int, ancho: Int, alto: Int, radio: Float): Bitmap {
    val fondo = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
    val pincel = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        shader = LinearGradient(0f, 0f, ancho.toFloat(), 0f, intArrayOf(tinte, mezclar(tinte, AZUL_WIDGET, 0.5f), AZUL_WIDGET, AZUL_WIDGET), floatArrayOf(0f, 0.24f, 0.52f, 1f), Shader.TileMode.CLAMP)
    }
    Canvas(fondo).drawRoundRect(RectF(0f, 0f, ancho.toFloat(), alto.toFloat()), radio, radio, pincel)
    return fondo
}
