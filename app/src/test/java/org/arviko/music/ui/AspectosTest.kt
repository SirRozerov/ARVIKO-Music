package org.arviko.music.ui

import android.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.arviko.music.data.Aspecto
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.pow
import androidx.compose.ui.graphics.Color as Tono

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class AspectosTest {
    private fun luz(c: Int): Double {
        fun l(v: Int) = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * l(Color.red(c)) + 0.7152 * l(Color.green(c)) + 0.0722 * l(Color.blue(c))
    }
    private fun contraste(a: Int, b: Int): Double { val x = luz(a); val y = luz(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }

    @Test fun todosLosTextosSeLeenSobreSusFondos() {
        for (a in Aspecto.entries) {
            val p = paletaDe(a)
            fun mirar(que: String, t: Tono, fondos: List<Tono>, minimo: Double) = fondos.forEach { f -> contraste(t.toArgb(), f.toArgb()).let { assertTrue("$a $que: $it", it >= minimo) } }
            val fondos = listOf(p.fondo, p.card, p.cardHigh, p.cardTop, p.barra, p.acentoHondo)
            mirar("texto", p.texto, fondos, 4.5); mirar("suave", p.textoSuave, fondos, 4.5); mirar("acento", p.acentoSuave, fondos, 4.5)
            mirar("botón", p.sobreBoton, listOf(p.acento), 4.5); mirar("aviso", p.avisoTexto, listOf(p.avisoFondo), 4.5); mirar("rojo", p.rojo, listOf(p.fondo, p.card), 4.5)
        }
    }

    @Test fun elDibujoDeFondoNoTapaLasLetras() {
        for (a in Aspecto.entries) for (sitio in listOf(SitioDecorado.Lista, SitioDecorado.ReproductorConTexto)) {
            val p = paletaDe(a).let { if (sitio == SitioDecorado.Lista) it else it.paraReproductor() }
            val b = decorado(p, sitio, 360, 780)!!
            for (y in 0 until b.height step 5) for (x in 0 until b.width step 5) for (t in listOf(p.texto, p.textoSuave)) {
                val c = contraste(t.toArgb(), b.getPixel(x, y))
                assertTrue("$a $sitio $x,$y: $c", c >= 4.5)
            }
        }
    }

    @Test fun cadaIconoTieneSuDibujo() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val dibujos = org.arviko.music.data.IconoApp.entries.map(::dibujoDe)
        assertTrue(dibujos.toSet().size == 20)
        for (d in dibujos) assertTrue(android.graphics.BitmapFactory.decodeResource(app.resources, d).width > 0)
    }
}
