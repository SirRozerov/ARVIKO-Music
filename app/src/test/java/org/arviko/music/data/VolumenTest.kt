package org.arviko.music.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumenTest {
    @Test fun hastaCienDeDiezEnDiez() {
        assertEquals(60, Volumen.siguiente(50, true, true))
        assertEquals(40, Volumen.siguiente(50, false, true))
        assertEquals(100, Volumen.siguiente(90, true, true))
    }

    @Test fun deCienATrescientosDeCienEnCien() {
        assertEquals(200, Volumen.siguiente(100, true, true))
        assertEquals(300, Volumen.siguiente(200, true, true))
        assertEquals(300, Volumen.siguiente(300, true, true))
        assertEquals(200, Volumen.siguiente(300, false, true))
        assertEquals(100, Volumen.siguiente(200, false, true))
        assertEquals(90, Volumen.siguiente(100, false, true))
    }

    @Test fun mantenerPulsadoSePara() {
        fun mantener(desde: Int, sube: Boolean): Int {
            var nivel = Volumen.siguiente(desde, sube, true)
            repeat(80) { if (!Volumen.esperaASoltar(nivel, sube, true)) nivel = Volumen.siguiente(nivel, sube, true) }
            return nivel
        }
        assertEquals(100, mantener(30, true))
        assertEquals("un tramo por pulsación", 200, mantener(100, true))
        assertEquals(300, mantener(200, true))
        assertEquals("bajar mantenido sigue hasta cero", 0, mantener(300, false))
    }

    @Test fun sinAceptarElAvisoNoPasaDeCien() {
        assertEquals(100, Volumen.siguiente(100, true, false))
        assertEquals(0, Volumen.siguiente(0, false, true))
    }

    @Test fun alArrastrarLaBarraSeAjustaALosPasos() {
        assertEquals(40, Volumen.ajustarPedido(43f))
        assertEquals(100, Volumen.ajustarPedido(120f))
        assertEquals(200, Volumen.ajustarPedido(170f))
        assertEquals(300, Volumen.ajustarPedido(280f))
    }

    @Test fun deCeroACienOcupaLaMayorParteDeLaBarra() {
        assertEquals(0f, Volumen.sitio(0))
        assertEquals(0.765f, Volumen.sitio(100))
        assertEquals(1f, Volumen.sitio(300))
        for (n in (0..100 step 10) + listOf(200, 300)) assertEquals(n, Volumen.nivelEnSitio(Volumen.sitio(n)))
        assertEquals("rozar la franja no amplifica", 100, Volumen.nivelEnSitio(0.80f))
    }

    @Test fun elNivelSeCalculaDelVolumenDelTelefonoYLaGanancia() {
        assertEquals(50, Volumen.nivelActual(5, 10, 100))
        assertEquals(100, Volumen.nivelActual(15, 15, 100))
        assertEquals(200, Volumen.nivelActual(15, 15, 200))
        assertEquals(10, Volumen.nivelActual(1, 15, 100))
    }

    @Test fun elVolumenDelTelefonoNuncaPasaDelMaximo() {
        assertEquals(15, Volumen.volumenDeTelefono(250, 15))
        assertEquals(8, Volumen.volumenDeTelefono(50, 15))
    }

    /** Todos los teléfonos posibles (de 5 a 150 pasos), todos los volúmenes y toda la ganancia. */
    private fun cadaCaso(prueba: (volumen: Int, maximo: Int, extra: Int) -> Unit) {
        for (maximo in listOf(5, 7, 10, 15, 16, 25, 30, 100, 150)) for (volumen in 0..maximo) for (extra in listOf(100, 200, 300)) prueba(volumen, maximo, extra)
    }

    private fun pulsar(volumen: Int, maximo: Int, extra: Int, sube: Boolean): Pair<Int, Int> {
        val nuevo = Volumen.siguiente(Volumen.nivelActual(volumen, maximo, extra), sube, true)
        val tel = Volumen.trasPulsar(volumen, maximo, nuevo, sube)
        return tel to (if (tel >= maximo) maxOf(100, nuevo) else 100)
    }

    private fun fuerza(volumen: Int, maximo: Int, extra: Int) = volumen * 1000 / maximo + if (volumen >= maximo) extra else 0

    @Test fun bajarNuncaSubeNiElTelefonoNiLaGanancia() = cadaCaso { v, max, extra ->
        val (tel, gan) = pulsar(v, max, extra, false)
        assertTrue("v=$v max=$max extra=$extra -> $tel/$gan", tel <= v && gan <= (if (v >= max) extra else 100))
        if (v > 0) assertTrue("no baja: v=$v max=$max extra=$extra", fuerza(tel, max, gan) < fuerza(v, max, extra))
    }

    @Test fun subirNuncaBajaYBajandoSiempreSeLlegaACero() = cadaCaso { v, max, extra ->
        val (tel, gan) = pulsar(v, max, extra, true)
        assertTrue("v=$v max=$max extra=$extra -> $tel/$gan", tel >= v && fuerza(tel, max, gan) >= fuerza(v, max, if (v >= max) extra else 100))
        assertTrue("salta a la ganancia sin pasar por 100", v >= max || gan == 100)
        var x = v to extra
        repeat(40) { x = pulsar(x.first, max, x.second, false) }
        assertEquals(0, x.first)
    }

    @Test fun conElTelefonoBajadoPorFueraNoSeMuestraNiSeUsaLaGanancia() {
        assertEquals(20, Volumen.nivelActual(3, 15, 300))
        assertEquals(0, Volumen.nivelActual(0, 15, 300))
        assertEquals(1 to 100, pulsar(3, 15, 300, false).let { (if (it.first < 3) 1 else 0) to it.second })
    }
}
