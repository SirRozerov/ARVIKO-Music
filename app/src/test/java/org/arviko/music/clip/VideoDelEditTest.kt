package org.arviko.music.clip

import org.arviko.music.ui.Agarre
import org.arviko.music.ui.duraDelEdit
import org.arviko.music.ui.llevarBorde
import org.arviko.music.ui.velocidadParaAlcanzar
import org.junit.Assert.*
import org.junit.Test

class VideoDelEditTest {
    @Test fun lasDosPartesDuranLoMismoYNuncaMasQueElVideo() {
        assertEquals(30_000, duraDelEdit(30_000, 200_000, 90_000)); assertEquals(60_000, duraDelEdit(90_000, 200_000, 300_000))
        assertEquals(8_200, duraDelEdit(30_000, 200_000, 8_200)); assertEquals(3_100, duraDelEdit(30_000, 200_000, 3_100)); assertEquals(20_000, duraDelEdit(30_000, 20_000, 90_000))
        assertEquals(30_000, duraDelEdit(30_000, 200_000, null))
        assertEquals("estirar la canción se para en lo que dura el video", 50_000L to 12_000L, llevarBorde(Agarre.Final, 50_000, 8_000, 190_000, 200_000, 12_000))
        assertEquals(46_000L to 12_000L, llevarBorde(Agarre.Principio, 50_000, 8_000, 0, 200_000, 12_000))
    }


    @Test fun cadaCuadroDelEditLlevaElDelVideoQueTocaAunqueVayaAVelocidadVariable() {
        val tiempos = longArrayOf(0, 16_000, 33_000, 400_000, 410_000, 1_000_000)
        val s = SeguidorDeCuadros(); var i = 0; val puestos = ArrayList<Long>()
        fun hasta(us: Long): Long { s.hasta(us, { tiempos.getOrNull(i++) }) { puestos += it }; return puestos.last() }
        assertEquals(0L, hasta(0)); assertEquals(33_000L, hasta(33_333)); assertEquals("en un hueco se queda el de antes", 33_000L, hasta(399_999))
        assertEquals(410_000L, hasta(433_333)); assertEquals(1_000_000L, hasta(5_000_000)); assertEquals("al acabarse queda el último", 1_000_000L, hasta(9_000_000))
        assertEquals(tiempos.toList(), puestos)
    }

    @Test fun siElTrozoEmpiezaAntesDelPrimerCuadroSaleEsePrimero() {
        val s = SeguidorDeCuadros(); val t = longArrayOf(80_000, 120_000); var i = 0; var ultimo = -1L
        assertTrue(s.hasta(0, { t.getOrNull(i++) }) { ultimo = it }); assertEquals(80_000L, ultimo)
        assertFalse(SeguidorDeCuadros().hasta(0, { null }) { })
    }

    // Las esquinas van abajo-izquierda, abajo-derecha, arriba-izquierda y arriba-derecha del cuadro de salida, con el origen abajo como pide GL.
    @Test fun lasEsquinasRespetanElGiro() {
        val todo = floatArrayOf(0f, 0f, 100f, 200f)
        fun e(giro: Int) = esquinasDelVideo(giro, todo, 100f, 200f, 1f).toList()
        assertEquals(listOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f), e(0))
        assertEquals(listOf(1f, 1f, 0f, 1f, 1f, 0f, 0f, 0f), e(180))
        // Un teléfono de pie graba tumbado y anota 90: lo de arriba a la izquierda en pantalla está abajo a la izquierda en el archivo.
        assertEquals(listOf(1f, 0f, 1f, 1f, 0f, 0f, 0f, 1f), e(90))
        assertEquals(listOf(0f, 1f, 0f, 0f, 1f, 1f, 1f, 0f), e(270))
    }

    @Test fun elEncuadreRecortaLoQueSobraYNoEstira() {
        val r = Encuadre().sitio(1920, 1080, 720f, 1280f); val e = esquinasDelVideo(0, r, 720f, 1280f, 1f)
        val parte = 720f * 1080 / (1280f * 1920)
        assertEquals((1 - parte) / 2, e[0], 0.001f); assertEquals((1 + parte) / 2, e[2], 0.001f); assertEquals(0f, e[1], 0.001f); assertEquals(1f, e[5], 0.001f)
        val z = esquinasDelVideo(0, r, 720f, 1280f, 1.02f)
        assertTrue(z[0] > e[0] && z[2] < e[2] && z[1] > 0 && z[5] < 1)
        for (x in listOf(-1f, 1f)) for (v in esquinasDelVideo(90, Encuadre(2f, x, x).sitio(1080, 1920, 720f, 720f), 720f, 720f, 1f)) assertTrue("$v", v in -0.001f..1.001f)
    }

    // Dónde van a parar en pantalla la esquina de arriba a la izquierda del archivo, la de arriba a la derecha y la de abajo a la izquierda.
    @Test fun laVistaPreviaGiraIgualQueElArchivo() {
        val r = floatArrayOf(-10f, 0f, 110f, 200f)
        assertEquals(listOf(-10f, 0f, 110f, 0f, -10f, 200f), destinoDelVideo(0, r).toList())
        assertEquals(listOf(110f, 0f, 110f, 200f, -10f, 0f), destinoDelVideo(90, r).toList())
        assertEquals(listOf(110f, 200f, -10f, 200f, 110f, 0f), destinoDelVideo(180, r).toList())
        assertEquals(listOf(-10f, 200f, -10f, 0f, 110f, 200f), destinoDelVideo(270, r).toList())
    }

    @Test fun laVistaAlcanzaALaCancionSinSaltar() {
        assertEquals(1f, velocidadParaAlcanzar(20), 0f); assertTrue(velocidadParaAlcanzar(400) > 1f); assertTrue(velocidadParaAlcanzar(-400) < 1f)
        for (d in -5_000L..5_000L step 100) assertTrue(velocidadParaAlcanzar(d) in 0.5f..2f)
    }

    @Test fun siUnLectorDeVideoFallaSigueConElOtro() {
        val usados = ArrayList<String?>()
        assertTrue(conCadaLector(listOf("a", "b")) { usados += it; if (it == "a") throw FalloDeFuente(IllegalStateException("codec")); true }); assertEquals(listOf("a", "b"), usados)
        assertEquals(MotivoClip.SinVideo, assertThrows(FalloClip::class.java) { conCadaLector(listOf("a")) { throw FalloDeFuente(IllegalStateException()) } }.motivo)
        usados.clear(); assertTrue(conCadaLector<String>(null) { usados += it; true }); assertEquals(listOf<String?>(null), usados)
        // Lo que falla es el video, no el codificador: no tiene sentido repetirlo más pequeño.
        var veces = 0; val intentos = List(3) { IntentoClip("c", 720, 1280, 1) }
        assertThrows(FalloDeFuente::class.java) { filmarComoSePueda(intentos, { false }) { veces++; throw FalloDeFuente(IllegalStateException()) } }; assertEquals(1, veces)
    }
}
