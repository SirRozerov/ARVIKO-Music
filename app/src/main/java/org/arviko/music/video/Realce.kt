package org.arviko.music.video

import android.media.audiofx.LoudnessEnhancer
import org.arviko.music.data.Volumen
import kotlin.math.log10

/** Decibelios de más, en centésimas, para que suene a [nivel] sobre 100; la misma cuenta que usa la música. */
internal fun gananciaPara(nivel: Int): Int = (2000 * log10(nivel.coerceAtLeast(100) / 100.0)).toInt()

/** Amplifica solo el sonido del video: va atado a su reproductor y no toca el de la música. */
internal class Realce {
    private var efecto: LoudnessEnhancer? = null
    private var sesion = 0

    /** Falso si este teléfono no deja amplificar. */
    fun aplicar(sesionDeAudio: Int, nivel: Int): Boolean {
        if (sesionDeAudio <= 0) return true
        return runCatching {
            if (efecto == null || sesion != sesionDeAudio) { soltar(); efecto = LoudnessEnhancer(sesionDeAudio); sesion = sesionDeAudio }
            efecto!!.setTargetGain(gananciaPara(nivel))
            efecto!!.setEnabled(nivel > 100)
        }.isSuccess
    }

    fun soltar() { efecto?.release(); efecto = null }

    companion object {
        /** Vuelve la música: la ganancia del video no puede seguir puesta. */
        fun alSalir(antes: Int) { Volumen.puedeAmplificar = true; Volumen.bajarExtraHasta(antes) }
    }
}
