package org.arviko.music.player

import androidx.media3.common.C
import java.nio.ByteBuffer
import kotlin.math.sqrt

// El pulso de lo que suena, para que ARVIKO baile al ritmo. Se mide en el hilo de audio y lo lee la interfaz: solo números sueltos, sin bloqueos.
object Pulso {
    @Volatile private var nivel = 0f
    @Volatile var golpes = 0
        private set
    @Volatile private var ultimaMedida = 0L
    @Volatile private var ultimoGolpe = 0L

    private var media = 0.0
    private var bajo = 0.0

    fun nivel(): Float = if (System.currentTimeMillis() - ultimaMedida > 400) 0f else nivel

    fun hayRitmo(): Boolean = System.currentTimeMillis() - ultimoGolpe < 1500

    // Solo lo llama EqProcessor desde el mismo hilo de audio que medir(): media y bajo no necesitan bloqueo.
    internal fun reiniciar() { nivel = 0f; media = 0.0; bajo = 0.0; ultimoGolpe = 0L }

    // Media3 entrega el audio un poco antes de que suene; basta para que el baile se sienta al ritmo.
    internal fun medir(buf: ByteBuffer, encoding: Int, canales: Int) {
        val inicio = buf.position()
        val fin = buf.limit()
        val paso = if (encoding == C.ENCODING_PCM_16BIT) 2 else 4
        val salto = paso * canales.coerceAtLeast(1)
        var suma = 0.0
        var n = 0
        var i = inicio
        while (i + paso <= fin) {
            val x = if (paso == 2) buf.getShort(i) / 32768.0 else buf.getFloat(i).toDouble()
            // Paso bajo de un polo (~300 Hz a 44,1 kHz): el bombo es lo que marca el baile.
            bajo += (x - bajo) * 0.04
            suma += bajo * bajo
            n++
            i += salto
        }
        if (n == 0) return
        val energia = sqrt(suma / n)
        media = if (media == 0.0) energia else media * 0.94 + energia * 0.06
        nivel = nivel * 0.6f + (energia * 5).toFloat().coerceIn(0f, 1f) * 0.4f
        val ahora = System.currentTimeMillis()
        ultimaMedida = ahora
        if (energia > media * 1.35 && energia > 0.01 && ahora - ultimoGolpe > 260) {
            ultimoGolpe = ahora
            golpes++
        }
    }
}
