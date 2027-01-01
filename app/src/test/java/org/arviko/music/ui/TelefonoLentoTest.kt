package org.arviko.music.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import org.arviko.music.data.Settings
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = android.app.Application::class)
class TelefonoLentoTest {
    @get:Rule val regla = createComposeRule()

    @Before fun preparar() { Settings.init(ApplicationProvider.getApplicationContext()); Settings.setOldPhone(false) }
    @After fun restaurar() = Settings.setOldPhone(false)

    private fun puntos(): IntArray = regla.onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false).let { b -> IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) } }

    @Test fun losBotonesConservanSuFondoAlCambiarElModo() {
        regla.setContent { ArvikoTheme { Row { Pill("Inicio", true) {}; Pill("Pistas", false) {} } } }
        val antes = puntos()
        Settings.setOldPhone(true); regla.waitForIdle()
        assertArrayEquals(antes, puntos())
    }

    @Test fun lasBarritasSeQuedanQuietas() {
        Settings.setOldPhone(true)
        regla.mainClock.autoAdvance = false
        regla.setContent { ArvikoTheme { EqBars(true) } }
        regla.mainClock.advanceTimeBy(100); val antes = puntos()
        regla.mainClock.advanceTimeBy(400)
        assertArrayEquals(antes, puntos())
    }
}
