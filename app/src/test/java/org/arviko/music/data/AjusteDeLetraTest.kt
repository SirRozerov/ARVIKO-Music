package org.arviko.music.data

import kotlinx.coroutines.runBlocking
import org.arviko.music.clip.*
import org.arviko.music.ui.AjusteDeLetra
import org.arviko.music.ui.textoDelAjuste
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class AjusteDeLetraTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val song = Song(77, "Café con lluvia", "Trío Azotea", "", 0, 200_000, 0, "/no-existe.mp3")
    private val lrc = "[00:01.00]uno\n[00:10.00]dos\n[00:20.50]tres"
    private fun tiempos() = runBlocking { Letras.alPonerCancion(app, song, false) }!!.lineas.map { it.ms }

    @Before fun limpio() { File(app.filesDir, "letras").deleteRecursively() }

    @Test fun laEtiquetaOffsetPositivaAdelantaLaLetra() {
        assertEquals(listOf(9_500L, 20_000L), Letras.parsear("[ar:Trío]\n[offset:+500]\n[00:10.00]dos\n[00:20.50]tres").map { it.ms })
        assertEquals(listOf(11_500L), Letras.parsear("[00:10.00]dos\r\n[OFFSET: -1500 ]").map { it.ms })
        assertEquals(listOf(0L, 5_000L), Letras.parsear("[offset:5000]\n[00:01.00]uno\n[00:10.00]dos").map { it.ms })
        assertEquals(listOf(10_000L), Letras.parsear("[offset:]\n[00:10.00]dice [offset:900]").map { it.ms })
    }

    @Test fun elAjusteMueveLaLetraEnTodasPartesYNoTocaElTextoGuardado() {
        Letras.guardar(app, song.id, lrc)
        val antes = Letras.cambios.value
        assertTrue(Letras.ajustar(app, song.id, 1_500))
        assertTrue(Letras.cambios.value > antes)
        assertEquals(1_500, Letras.ajuste(app, song.id)); assertEquals(lrc, Letras.texto(app, song.id))
        assertEquals(listOf(2_500L, 11_500L, 22_000L), tiempos())
        val letra = runBlocking { Letras.cargar(app, song) } as Letra
        assertEquals(listOf(2_500L, 11_500L, 22_000L), letra.lineas.map { it.ms })
        assertEquals(0, Letras.indiceActual(letra.lineas, 11_400))
        val clip = DibujoClip(app, EscenaClip("a", "b", null, null, letra.lineas, 10_000, 15_000, 200_000), EstiloClip.Letra, FormaClip.Cuadrado, TemaClip.DePortada, 360, 360)
        assertEquals(0f, clip.focoDeLetra(1_499f)!!, 0f); assertEquals(1f, clip.focoDeLetra(1_900f)!!, 0f)
        Letras.ajustar(app, song.id, -1_500)
        assertEquals(listOf(0L, 8_500L, 19_000L), tiempos())
        Letras.ajustar(app, song.id, 0)
        assertEquals(listOf(1_000L, 10_000L, 20_500L), tiempos())
    }

    @Test fun elAjusteTieneTopeYNecesitaUnaLetraConTiempos() {
        assertFalse(Letras.ajustar(app, song.id, 500))
        Letras.guardar(app, song.id, "sin tiempos")
        assertFalse(Letras.ajustar(app, song.id, 500)); assertEquals(0, Letras.ajuste(app, song.id))
        Letras.guardar(app, song.id, lrc)
        Letras.ajustar(app, song.id, 99_000); assertEquals(10_000, Letras.ajuste(app, song.id))
        Letras.ajustar(app, song.id, -99_000); assertEquals(-10_000, Letras.ajuste(app, song.id))
    }

    @Test fun corregirUnaPalabraConservaElAjusteYOtraLetraNo() {
        Letras.guardar(app, song.id, lrc); Letras.ajustar(app, song.id, 1_500)
        Letras.guardar(app, song.id, lrc.replace("dos", "doce")); assertEquals(1_500, Letras.ajuste(app, song.id))
        assertTrue(Letras.guardar(app, song.id, lrc.replace("00:10", "00:11"))); assertEquals(0, Letras.ajuste(app, song.id))
    }

    private fun vivo(lrc: String): AjusteDeLetra { Letras.guardar(app, song.id, lrc); return AjusteDeLetra(app, song.id, runBlocking { Letras.cargar(app, song) } as Letra) }

    @Test fun unToqueArreglaUnaLetraAdelantadaOAtrasada() {
        for (corrida in listOf(-1_500L, 1_500L)) {
            val a = vivo(lrc)
            a.apuntar(5_000); assertEquals(1, a.objetivo)
            // La voz entra a los 10 s más lo que va corrida la letra: el objetivo sigue fijo aunque la resaltada ya sea esa.
            for (t in 5_000L..10_000L + corrida step 100) a.va(t)
            assertEquals(1, a.objetivo)
            a.laCanta(10_030 + corrida)
            assertEquals(corrida, a.ms); assertEquals(10_000 + corrida, a.lineas[1].ms); assertEquals(2, a.objetivo)
            a.guardar()
            assertEquals(corrida, Letras.ajuste(app, song.id)); assertEquals(10_000 + corrida, tiempos()[1])
            Letras.ajustar(app, song.id, 0)
        }
    }

    @Test fun elObjetivoSaltaLoQueNoSeCantaYPasaSiNadieToca() {
        val a = vivo("[00:01.00]uno\n[00:05.00]\n[00:06.00]♪ Instrumental ♪\n[00:09.00]dos\n[00:15.00]tres")
        a.apuntar(2_000); assertEquals(3, a.objetivo)
        a.va(18_900); assertEquals(3, a.objetivo)
        a.va(19_100); assertEquals(4, a.objetivo)
        a.va(3_000); assertEquals(3, a.objetivo)
        assertEquals(12_000, a.elegir(4)); a.va(12_000); assertEquals(4, a.objetivo)
        assertEquals(0, a.elegir(0)); a.va(0); assertEquals(0, a.objetivo)
        a.laCanta(60_000); assertEquals(10_000, a.ms)
        a.apuntar(500_000); assertEquals(4, a.objetivo)
    }

    @Test fun elAjusteSeDiceClaro() {
        assertEquals(listOf("Sin ajuste", "1,5 s más tarde", "0,5 s antes", "2 s más tarde", "10 s antes"), listOf(0L, 1_500, -500, 2_000, -10_000).map(::textoDelAjuste))
    }
}
