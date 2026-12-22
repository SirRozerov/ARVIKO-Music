package org.arviko.music

import org.arviko.music.widget.WidgetMusic
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetAccionesTest {
    @Test fun losBotonesDeSonidoArrancanElServicioEnPrimerPlanoYLosOtrosVanAlWidget() {
        val app = RuntimeEnvironment.getApplication()
        assertEquals(5, WidgetMusic.ACCIONES.toSet().size)
        for (accion in WidgetMusic.ACCIONES) {
            val real = shadowOf(WidgetMusic.accion(app, accion))
            val deSonido = accion in WidgetMusic.DE_SONIDO
            assertEquals(accion, deSonido, real.isForegroundService)
            assertEquals(accion, !deSonido, real.isBroadcast)
            assertEquals(accion, real.savedIntent.action)
            assertEquals(if (deSonido) "org.arviko.music.player.PlaybackService" else "org.arviko.music.widget.WidgetMusic", real.savedIntent.component?.className)
        }
    }

    @Test fun repetirDaLaVueltaConLaAppCerrada() {
        val app = RuntimeEnvironment.getApplication()
        val vistos = (1..3).map {
            WidgetMusic().onReceive(app, android.content.Intent(WidgetMusic.ACCION_REPETIR))
            WidgetMusic.repetirGuardado(app)
        }
        assertEquals(listOf(1, 0, 2), vistos)
    }
}
