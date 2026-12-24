package org.arviko.music.player

import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import org.arviko.music.App
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// La app se cerraba al abrirla porque el motor usaba el segundo ecualizador antes de crearlo.
@RunWith(RobolectricTestRunner::class)
class ArranqueSonidoTest {
    @Test fun elMotorDeSonidoArrancaSinErrores() {
        val app = ApplicationProvider.getApplicationContext<App>()
        val hilo = Thread.currentThread()
        val anterior = hilo.uncaughtExceptionHandler
        var error: Throwable? = null
        // Un error dentro de una corrutina no hace fallar la prueba por sí solo: en el teléfono cierra la app y aquí se perdería.
        hilo.setUncaughtExceptionHandler { _, e -> error = e }
        try {
            val exo = ExoPlayer.Builder(app).build()
            val motor = SoundEngine(app, exo, EqProcessor(), { ExoPlayer.Builder(app).build() })
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            motor.shutdown()
            exo.release()
        } finally {
            hilo.uncaughtExceptionHandler = anterior
        }
        assertNull(error?.stackTraceToString(), error)
    }
}
