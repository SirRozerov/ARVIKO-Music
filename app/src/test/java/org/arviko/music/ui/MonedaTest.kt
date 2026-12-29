package org.arviko.music.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import org.arviko.music.data.Aspecto
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "es-w405dp-h896dp-440dpi")
class MonedaTest {
    @get:Rule val regla = createComposeRule()

    @Test fun cadaFilaMideLoSuyoYNoHayColoresSinNombre() {
        for ((filas, n) in listOf(MONEDA_GRANDE to 44, MONEDA_PEQUENA to 17)) {
            assertEquals(n, filas.size)
            filas.forEachIndexed { i, f -> assertEquals("fila ${i + 1}", n, f.length); assertTrue(f.all { it == '.' || it in COLORES_MONEDA }) }
        }
        for (densidad in listOf(1f, 1.5f, 2f, 2.625f, 2.75f, 3f, 3.5f, 4f)) for ((dp, n) in listOf(17 to 17, 18 to 17, 19 to 17, 34 to 17, 44 to 44)) {
            val mide = pixelesPorCuadro(dp * densidad, n) * n / densidad
            assertTrue("$dp a $densidad: $mide", mide in dp * 0.6f..dp * 1.2f)
        }
    }

    @Test fun losCuadrosSalenIgualesYSinRendijas() {
        regla.setContent { Column { Moneda(44.dp, Modifier.testTag("g")); Moneda(19.dp, Modifier.testTag("p")) } }
        for ((tag, filas) in listOf("g" to MONEDA_GRANDE, "p" to MONEDA_PEQUENA)) {
            val b = regla.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
            assertEquals(0, b.width % filas.size)
            val k = b.width / filas.size
            filas.forEachIndexed { y, f -> f.forEachIndexed { x, l -> COLORES_MONEDA[l]?.let { c -> for (i in listOf(0, k - 1)) assertEquals("$tag $x,$y", c.toInt(), b.getPixel(x * k + i, y * k + i)) } } }
        }
    }

    @Test fun enLosTreceAspectos() {
        regla.setContent {
            Column { for (a in listOf<Aspecto?>(null) + Aspecto.entries) {
                val p = a?.let(::paletaDe) ?: paletaDe(org.arviko.music.data.Settings.fondo.value, acentoElegido())
                ConPaleta(p) {
                    Row(Modifier.fillMaxWidth().background(LocalPaleta.current.fondo).padding(horizontal = 8.dp, vertical = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Moneda(44.dp); Moneda(34.dp, enPausa = true); Moneda(19.dp); Moneda(17.dp); SaldoDeMonedas()
                    }
                }
            } }
        }
        val b = regla.onRoot().captureToImage().asAndroidBitmap()
        File("build/miniaturas").apply { mkdirs() }.resolve("monedas.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
