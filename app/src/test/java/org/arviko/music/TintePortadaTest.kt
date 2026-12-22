package org.arviko.music

import android.graphics.Bitmap
import android.graphics.Color
import org.arviko.music.widget.colorDePortada
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class TintePortadaTest {
    private fun tinte(color: Int) = colorDePortada(Bitmap.createBitmap(204, 204, Bitmap.Config.ARGB_8888).apply { eraseColor(color) })
    private fun hsv(c: Int) = FloatArray(3).also { Color.colorToHSV(c, it) }

    @Test fun unaPortadaGrisDaGris() = assertTrue(hsv(tinte(Color.GRAY))[1] < 0.05f)

    @Test fun unaPortadaRojaDaRojoYUnaBlancaNoTapaLasLetras() {
        val rojo = hsv(tinte(Color.RED))
        assertTrue("${rojo.toList()}", (rojo[0] < 12f || rojo[0] > 348f) && rojo[1] > 0.8f)
        assertTrue(hsv(tinte(Color.WHITE))[2] <= 0.69f)
    }
}
