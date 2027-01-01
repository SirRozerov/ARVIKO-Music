package org.arviko.music.ui

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import org.arviko.music.data.Aspecto
import org.arviko.music.data.ColorPrincipal
import org.arviko.music.data.Fondo
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Random

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class FondoConFotoTest {
    private fun foto(nombre: String, color: (Int, Int) -> Int): String {
        val b = Bitmap.createBitmap(120, 200, Bitmap.Config.ARGB_8888)
        for (y in 0 until 200) for (x in 0 until 120) b.setPixel(x, y, color(x, y))
        return File(RuntimeEnvironment.getApplication().cacheDir, "$nombre.png").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }.path
    }

    private val azar = Random(7)
    private val fotos by lazy { mapOf(
        "blanca" to foto("blanca") { _, _ -> Color.WHITE }, "negra" to foto("negra") { _, _ -> Color.BLACK },
        "recargada" to foto("recargada") { _, _ -> azar.nextInt() or (255 shl 24) }, "cuadros" to foto("cuadros") { x, y -> if ((x / 6 + y / 6) % 2 == 0) Color.WHITE else Color.BLACK },
        "amarilla" to foto("amarilla") { x, _ -> if (x < 60) Color.YELLOW else Color.MAGENTA },
    ) }
    private val paletas get() = Fondo.entries.flatMap { f -> ColorPrincipal.entries.map { "$f $it" to paletaDe(f, it.color) } } + Aspecto.entries.map { it.name to paletaDe(it) }

    @Test fun losTextosSeLeenConCualquierFotoYLasBarrasAlMinimo() {
        var peor = 99f
        for ((n, base) in paletas) for ((f, ruta) in fotos) {
            val p = base.sobreFoto()
            val b = prepararFondo(ruta, p, 0f, 0f, 60, 100)!!.imagen.asAndroidBitmap()
            for (y in 0 until 100 step 3) for (x in 0 until 60 step 3) {
                val punto = androidx.compose.ui.graphics.Color(b.getPixel(x, y))
                for (fondo in listOf(punto, p.card.compositeOver(punto))) for (t in p.textosSobreFoto()) contraste(t, fondo).let { c ->
                    peor = minOf(peor, c); assertTrue("$n con foto $f en $x,$y: $c", c >= 4.5f)
                }
            }
        }
        println("Peor contraste con foto: $peor")
    }

    @Test fun unaFotoOscuraSeOscureceMenosQueUnaBlanca() {
        val p = paletaDe(Fondo.Negro, ColorPrincipal.Azul.color).sobreFoto()
        fun minimo(f: String) = prepararFondo(fotos.getValue(f), p, 0.52f, 0f, 60, 100)!!.minimo
        println("Mínimos: " + fotos.keys.associateWith(::minimo))
        assertEquals(MENOS_OSCURO, minimo("negra"), 0.001f)
        assertTrue(minimo("blanca") in 0.52f..0.88f)
    }

    @Test fun difuminarSuavizaYConservaLaMedida() {
        val p = paletaDe(Fondo.Negro, ColorPrincipal.Azul.color).sobreFoto()
        fun rango(d: Float) = prepararFondo(fotos.getValue("cuadros"), p, 0.5f, d, 600, 1000)!!.imagen.asAndroidBitmap().let { b ->
            assertEquals(600 to 1000, b.width to b.height)
            (200 until 400).map { Color.green(b.getPixel(it, 500)) }.let { it.max() - it.min() }
        }
        val nitida = rango(0f); val media = rango(0.3f); val mucha = rango(1f)
        assertTrue("$nitida > $media >= $mucha", nitida > media && media >= mucha && mucha < nitida / 3)
    }

    @Test fun unArchivoQueNoEsFotoNoRompe() {
        val malo = File(RuntimeEnvironment.getApplication().cacheDir, "malo.jpg").apply { writeText("x") }.path
        assertNull(prepararFondo(malo, paletaDe(Fondo.Negro, ColorPrincipal.Azul.color).sobreFoto(), 0.5f, 0f, 60, 100))
    }
}
