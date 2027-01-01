package org.arviko.music.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import org.arviko.music.AlVolverALaApp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AlVolverALaAppTest {
    @get:Rule val regla = createAndroidComposeRule<ComponentActivity>()

    @Test fun seHaceAlCargarYEnCadaRegreso() {
        var listo by mutableStateOf(false)
        var veces = 0
        regla.setContent { AlVolverALaApp(listo) { veces++ } }
        regla.waitForIdle()
        assertEquals("la música aún no está leída", 0, veces)
        listo = true
        regla.waitForIdle()
        assertEquals("al abrir", 1, veces)
        for (regreso in 1..2) {
            regla.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
            regla.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            regla.waitForIdle()
            assertEquals("regreso $regreso", 1 + regreso, veces)
        }
    }
}
