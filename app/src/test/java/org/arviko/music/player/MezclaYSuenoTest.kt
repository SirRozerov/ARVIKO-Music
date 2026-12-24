package org.arviko.music.player

import androidx.media3.common.C
import org.arviko.music.data.Letras
import org.arviko.music.data.Linea
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class MezclaYSuenoTest {
    @Test fun lasDosCancionesJuntasSuenanIgualDeFuerte() {
        for (i in 0..20) { val t = i / 20f; assertEquals(1f, Mezcla.entra(t) * Mezcla.entra(t) + Mezcla.sale(t) * Mezcla.sale(t), 0.001f) }
    }

    @Test fun laMezclaEmpiezaDondeToca() {
        assertEquals(175_000L, Mezcla.inicio(100_000, 180_000, 5_000))
        assertEquals("si se adelantó a mano, empieza enseguida", 177_700L, Mezcla.inicio(177_000, 180_000, 5_000))
        assertNull("ya no queda sitio", Mezcla.inicio(179_000, 180_000, 5_000))
        assertNull("canción muy corta", Mezcla.inicio(0, 12_000, 5_000))
        assertNull(Mezcla.inicio(0, 180_000, 0))
    }

    @Test fun elTemporizadorBajaPocoAPoco() {
        assertEquals(1f, Dormir.volumen(90_000, 60_000), 0f)
        val bajada = (60 downTo 0).map { Dormir.volumen(it * 1000L, 60_000) }
        assertTrue(bajada.zipWithNext().all { (a, b) -> b < a && a - b < 0.05f })
        assertEquals(0f, bajada.last(), 0f)
        assertEquals(30_000L, Dormir.bajadaALaHora(60_000))
    }

    @Test fun sabeCuandoSeCanta() {
        val l = listOf(Linea(10_000, "Hola mi amor"), Linea(13_000, "te vengo a cantar"), Linea(16_000, ""), Linea(30_000, "Instrumental"), Linea(40_000, "última línea"))
        fun canta(ms: Long) = Letras.seCanta(l, ms)
        assertFalse("antes de la primera", canta(5_000))
        assertTrue(canta(11_000)); assertTrue(canta(15_000))
        assertFalse("línea vacía", canta(20_000)); assertFalse(canta(33_000))
        assertTrue(canta(41_000)); assertFalse("después de la última", canta(55_000))
        val hueco = listOf(Linea(0, "corta"), Linea(40_000, "otra"))
        assertTrue(Letras.seCanta(hueco, 1_000)); assertFalse("solo largo sin marcar", Letras.seCanta(hueco, 20_000))
        assertTrue("una letra que empieza por «solo» sí se canta", Letras.seCanta(listOf(Linea(0, "Solo tú me haces feliz")), 500))
    }

    private fun tono(frecuencia: Double, fuerza: Double) = ByteBuffer.allocateDirect(4096).order(ByteOrder.nativeOrder()).apply {
        for (i in 0 until 1024) { val v = (sin(2 * PI * frecuencia * i / 44100) * fuerza * 32767).toInt().toShort(); putShort(v); putShort(v) }
        flip()
    }

    private val trozoUs = 1024 * 1_000_000L / 44_100
    private fun suena(frecuencia: Double, fuerza: Double, veces: Int = 1) = repeat(veces) { Pulso.medir(tono(frecuencia, fuerza), C.ENCODING_PCM_16BIT, 2, 44_100) }

    @Test fun laPortadaNotaGravesYAgudosIgualEnFuerteYEnSuave() {
        for (volumen in listOf(0.9, 0.15)) {
            Pulso.reiniciar(); Pulso.llega(0)
            suena(80.0, 0.3 * volumen, 60)
            Pulso.seOye(59 * trozoUs)
            assertTrue("en calma casi no se mueve", Pulso.graves() < 0.15f)
            suena(80.0, 1.0 * volumen)
            Pulso.seOye(60 * trozoUs + 100)
            assertTrue("un bombo se nota con volumen $volumen: ${Pulso.graves()}", Pulso.graves() > 0.6f)
            Pulso.reiniciar(); Pulso.llega(0)
            suena(6000.0, 0.2 * volumen, 60)
            suena(6000.0, 0.9 * volumen)
            Pulso.seOye(60 * trozoUs + 100)
            assertTrue("un platillo se nota", Pulso.agudos() > 0.6f)
        }
    }

    @Test fun laPortadaSeMueveCuandoElGolpeSeOyeYNoCuandoSePrepara() {
        Pulso.reiniciar(); Pulso.llega(5_000_000)
        suena(80.0, 0.2, 40); suena(80.0, 0.9); suena(80.0, 0.2, 20)
        Pulso.seOye(5_000_000 + 10 * trozoUs)
        val antes = Pulso.golpes
        assertTrue("el bombo ya está preparado pero aún no se oye", Pulso.graves() < 0.15f)
        Pulso.seOye(5_000_000 + 40 * trozoUs + 100)
        assertTrue(Pulso.graves() > 0.6f)
        assertEquals("ARVIKO da su paso con el mismo golpe", antes + 1, Pulso.golpes)
        Pulso.reiniciar()
        assertEquals("al saltar en la canción no queda nada de lo anterior", 0f, Pulso.graves(), 0f)
    }

    @Test fun laCancionQueSeDespideNoMueveLaPortada() {
        Pulso.reiniciar(); Pulso.llega(0)
        suena(80.0, 0.1, 40)
        val eq = EqProcessor(marcaPulso = false)
        eq.configure(androidx.media3.common.audio.AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_16BIT)); eq.flush()
        eq.queueInput(tono(80.0, 0.1)); eq.queueInput(tono(80.0, 0.9))
        Pulso.seOye(42 * trozoUs)
        assertTrue(Pulso.graves() < 0.15f)
    }
}
