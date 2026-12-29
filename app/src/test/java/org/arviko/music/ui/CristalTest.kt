package org.arviko.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import org.arviko.music.data.Settings
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "es-w360dp-h640dp-xhdpi")
class CristalTest {
    @get:Rule val regla = createComposeRule()

    @Test fun porElCristalSeVeElColorDeDetras() {
        Settings.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        Settings.setCristal(true)
        regla.setContent {
            val fuente = rememberFuenteCristal()
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().comoFuenteDeCristal(fuente)) { Box(Modifier.fillMaxSize().background(Color.Red)) }
                CompositionLocalProvider(LocalFuenteCristal provides fuente) {
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(100.dp).cristalO(Color.Black, RoundedCornerShape(18.dp)))
                }
            }
        }
        val b = regla.onRoot().captureToImage().asAndroidBitmap()
        val p = b.getPixel(b.width / 2, b.height - 60)
        assertTrue("rojo ${android.graphics.Color.red(p)} de ${Integer.toHexString(p)}", android.graphics.Color.red(p) > 90)
    }
}
