package org.arviko.music.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.arviko.music.data.LetraApp
import org.arviko.music.data.OndaApp
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = android.app.Application::class)
class OndasTest {
    private fun dibujo(o: OndaApp, p: Float, t: Float = 1.3f, claro: Boolean = false, ancho: Int = 340, luz: Float = .5f) = Bitmap.createBitmap(ancho * 2, 160, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b.asImageBitmap()); c.translate(0f, 40f)
        CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, c, Size(ancho * 2f, 100f)) { PintorOnda().pintar(this, o, p, t, luz, 1f, if (claro) Color(0xFFF6B9D2) else Color(0xFF33405F), claro) { u -> kotlin.math.abs(kotlin.math.sin(u * 27f)) } }
    }
    private fun puntos(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }

    @Test fun todasEnsenanElAvanceYSeMueven() {
        for (o in OndaApp.entries) {
            assertFalse("$o: el avance no se nota", puntos(dibujo(o, .2f)).contentEquals(puntos(dibujo(o, .8f))))
            assertFalse("$o: no se mueve", puntos(dibujo(o, .5f, 1f)).contentEquals(puntos(dibujo(o, .5f, 1.37f, luz = .9f))))
            for (p in listOf(0f, .001f, 1f)) assertTrue("$o vacía en $p", puntos(dibujo(o, p)).any { it ushr 24 > 200 })
            puntos(dibujo(o, .5f, ancho = 40)); puntos(dibujo(o, 1f, 3599f, ancho = 700))
        }
    }

    @Test fun hojaDeOndas() {
        val b = Bitmap.createBitmap(1400, OndaApp.entries.size * 160, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b)
        c.drawColor(0xFF10141D.toInt()); c.drawRect(700f, 0f, 1400f, b.height.toFloat(), android.graphics.Paint().apply { color = 0xFFFFE4EF.toInt() })
        for (o in OndaApp.entries) { c.drawBitmap(dibujo(o, .55f), 10f, o.ordinal * 160f, null); c.drawBitmap(dibujo(o, .3f, claro = true), 710f, o.ordinal * 160f, null) }
        File("build/miniaturas").mkdirs(); File("build/miniaturas/ondas.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
