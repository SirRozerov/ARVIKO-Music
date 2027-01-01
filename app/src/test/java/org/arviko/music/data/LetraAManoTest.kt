package org.arviko.music.data

import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.Dispatchers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LetraAManoTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val song = Song(91, "Café con lluvia", "Trío Azotea", "", 0, 200_000, 0, "/no-existe.mp3")
    private val deFabrica = Letras.buscador
    private fun LetraAMano.tiempos() = lineas.map { it.ms }

    @Before fun limpio() { File(app.filesDir, "letras").deleteRecursively(); File(app.filesDir, "letras-a-medias").deleteRecursively() }
    @After fun volver() { Letras.buscador = deFabrica }

    @Test fun marcaEnOrdenYSaltaLasLineasVaciasYLosTitulos() {
        var l = LetraAMano.desde("uno\n\n[Coro]\ndos\ntres")
        assertEquals(3, l.cuantas); assertEquals(1, l.numero); assertEquals(0, l.siguiente)
        l = l.marcar(1_004); assertEquals(3, l.siguiente); assertEquals(2, l.numero)
        l = l.marcar(5_000).marcar(9_999)
        assertEquals(listOf(1_000L, null, null, 5_000L, 10_000L), l.tiempos())
        assertTrue(l.completa); assertNull(l.siguiente); assertEquals(l, l.marcar(20_000))
    }

    @Test fun siNoSePuedeEscribirSeQuedaLaLetraDeAntes() {
        Letras.guardar(app, song.id, "[00:01.00]la de antes")
        // Una carpeta con ese nombre hace fallar la escritura, como un teléfono sin espacio.
        val estorbo = File(app.filesDir, "letras/${song.id}.json.nuevo/x").apply { mkdirs() }
        assertThrows(java.io.IOException::class.java) { Letras.guardar(app, song.id, "la nueva") }
        assertFalse(Letras.ajustar(app, song.id, 500))
        assertEquals("[00:01.00]la de antes", Letras.texto(app, song.id))
        estorbo.parentFile!!.deleteRecursively()
        Letras.guardar(app, song.id, "la nueva"); assertEquals("la nueva", Letras.texto(app, song.id))
        assertEquals(listOf("${song.id}.json"), File(app.filesDir, "letras").list()!!.toList())
    }

    // Android cierra la app si lo que se guarda al salir pasa de medio mega, contando todo lo demás que haya abierto.
    @Test fun laLetraMasLargaCabeEnLoQueGuardaAndroidAlSalir() {
        val larga = "sí, no\n".repeat(org.arviko.music.ui.MAX_LETRAS).take(org.arviko.music.ui.MAX_LETRAS)
        var l = LetraAMano.desde(larga); l = l.copy(lineas = l.lineas.mapIndexed { i, x -> x.copy(ms = i * 1_000L) }, hechas = l.lineas.indices.toList())
        val p = android.os.Parcel.obtain()
        p.writeBundle(android.os.Bundle().apply { putString("letra", l.aJson()); putString("texto", larga); putString("antes", larga) })
        val mide = p.dataSize(); p.recycle()
        assertTrue("$mide", mide < 400_000)
    }

    @Test fun lasMarcasSiempreCrecen() {
        val l = LetraAMano.desde("uno\ndos\ntres").marcar(5_000).marcar(5_000).marcar(1_000)
        assertEquals(listOf(5_000L, 5_010L, 5_020L), l.tiempos())
        assertEquals(0L, LetraAMano.desde("uno").marcar(-50).lineas[0].ms)
    }

    @Test fun volverUnaQuitaLaUltimaYDiceADondeRetroceder() {
        val l = LetraAMano.desde("uno\ndos\ntres").marcar(1_000).marcar(8_000)
        val (menos, a) = l.deshacer()!!
        assertEquals(listOf(1_000L, null, null), menos.tiempos()); assertEquals(5_000L, a); assertEquals(1, menos.siguiente)
        val (nada, b) = menos.deshacer()!!
        assertEquals(0L, b); assertNull(nada.deshacer())
    }

    @Test fun volverUnaNoQuitaLasMarcasQueVenianPegadas() {
        val l = LetraAMano.desde("[00:01.00]uno\ndos\n[00:09.00]tres")
        assertEquals(1, l.siguiente); assertNull(l.deshacer())
        assertEquals(8_990L, l.marcar(30_000).lineas[1].ms)
        assertEquals(l.tiempos(), l.marcar(4_000).deshacer()!!.first.tiempos())
    }

    @Test fun unLrcCompletoSeRespeta() {
        val l = LetraAMano.desde("[ar:Trío]\n[ti:Café]\n[length: 03:20]\n[00:10.50][00:30]coro\n[00:20.123]dos\n[00:25]\n")
        assertTrue(l.completa); assertTrue(l.conMarcas)
        assertEquals(listOf(Linea(10_500, "coro"), Linea(20_123, "dos"), Linea(25_000, ""), Linea(30_000, "coro")), l.lineas.map { Linea(it.ms!!, it.texto) })
        assertEquals("coro\ndos\n\ncoro", l.texto)
    }

    @Test fun respetaElOffsetYQuitaLasMarcasDePalabra() {
        val l = LetraAMano.desde("[offset:+500]\n[00:10.00]<00:10.00>hola <00:10.80>mundo")
        assertEquals(listOf(LineaAMano("hola mundo", 9_500)), l.lineas)
    }

    @Test fun elLrcQueSaleLoEntiendeElReproductor() {
        val l = LetraAMano.desde("uno\n\ndos").marcar(61_230).marcar(6_000_000)
        assertEquals("[01:01.23]uno\n\n[100:00.00]dos", l.lrc())
        assertEquals(listOf(Linea(61_230, "uno"), Linea(6_000_000, "dos")), Letras.parsear(l.lrc()))
        assertEquals(l.tiempos(), LetraAMano.desde(l.lrc()).tiempos())
    }

    @Test fun afinarYMarcarDeNuevoNoPasanDeSusVecinas() {
        val l = LetraAMano.desde("[00:01.00]uno\n[00:02.00]dos\n[00:03.00]tres")
        assertEquals(2_100L, l.mover(1, 100).lineas[1].ms)
        assertEquals(1_010L, l.mover(1, -5_000).lineas[1].ms)
        assertEquals(2_990L, l.marcarDeNuevo(1, 9_000).lineas[1].ms)
        assertEquals(0L, l.mover(0, -9_000).lineas[0].ms)
        assertEquals(listOf(1_000L, 2_500L, 3_000L), l.marcarDeNuevo(1, 2_500).tiempos())
    }

    @Test fun corregirElTextoConservaLosTiemposDeLoQueNoCambio() {
        val l = LetraAMano.desde("uno\ndos\ntres\ncuatro").marcar(1_000).marcar(2_000).marcar(3_000).marcar(4_000)
        assertEquals(listOf(1_000L, 2_000L, 3_000L, 4_000L), l.conTexto("uno\ndoce\ntres\ncuatro").tiempos())
        assertEquals(listOf(1_000L, 2_000L, null, 3_000L, 4_000L), l.conTexto("uno\ndos\nnueva\ntres\ncuatro").tiempos())
        assertEquals(listOf(1_000L, 4_000L), l.conTexto("uno\ncuatro").tiempos())
        assertEquals(listOf(7_000L), l.conTexto("[00:07.00]otra").tiempos())
        assertSame(l, l.conTexto(l.texto))
    }

    @Test fun elBorradorVuelveIgualYNoTocaLaLetraGuardada() {
        Letras.guardar(app, song.id, "la de antes")
        val l = LetraAMano.desde("uno\n\ndos").marcar(1_000)
        Borradores.guardar(app, song.id, l)
        assertEquals(l, Borradores.leer(app, song.id)); assertEquals("la de antes", Letras.texto(app, song.id))
        assertNotNull(Borradores.leer(app, song.id)!!.deshacer())
        Borradores.borrar(app, song.id); assertNull(Borradores.leer(app, song.id))
        Borradores.guardar(app, song.id, l); Borradores.guardar(app, song.id, LetraAMano.desde("  \n"))
        assertNull(Borradores.leer(app, song.id))
    }

    @Test fun unBorradorRotoNoRompeNada() {
        File(app.filesDir, "letras-a-medias").mkdirs()
        File(app.filesDir, "letras-a-medias/${song.id}.json").writeText("{\"lineas\":[{")
        assertNull(Borradores.leer(app, song.id))
    }

    private fun respuesta(url: String, letra: String) = if ("/get?" in url) 404 to "" else 200 to """[{"trackName":"Café con lluvia","artistName":"Trío Azotea","duration":200.0,"syncedLyrics":"$letra"}]"""

    @Test fun unaBusquedaQueLlegaTardeNoPisaLaLetraPuestaAMano() {
        for (quita in listOf(false, true)) {
            limpio()
            val salio = CountDownLatch(1); val sigue = CountDownLatch(1)
            Letras.buscador = BuscaLetra { salio.countDown(); sigue.await(); respuesta(it, "[00:01.00]de internet") }
            runBlocking {
                val busqueda = async(Dispatchers.IO) { Letras.alPonerCancion(app, song, true) }
                salio.await()
                Letras.guardar(app, song.id, if (quita) "" else "[00:02.00]la mía")
                sigue.countDown()
                assertEquals(if (quita) null else listOf(Linea(2_000, "la mía")), busqueda.await()?.lineas)
            }
            assertEquals(if (quita) "" else "[00:02.00]la mía", Letras.texto(app, song.id))
        }
    }

    @Test fun laLetraPuestaAManoNoSeVuelveABuscar() {
        var buscadas = 0
        Letras.buscador = BuscaLetra { buscadas++; respuesta(it, "[00:01.00]de internet") }
        Letras.guardar(app, song.id, LetraAMano.desde("mía").marcar(3_000).lrc())
        runBlocking {
            assertEquals("mía", Letras.alPonerCancion(app, song, true)!!.lineas.single().texto)
            assertEquals("mía", (Letras.cargar(app, song) as Letra).lineas.single().texto)
        }
        assertEquals(0, buscadas)
    }

    @Test fun buscarlaOtraVezTraeLaDeInternetAunqueAntesSeQuitara() {
        Letras.guardar(app, song.id, "")
        Letras.buscador = BuscaLetra { respuesta(it, "[00:01.00]de internet") }
        runBlocking { assertEquals("de internet", (Letras.cargar(app, song) as Letra).lineas.single().texto) }
    }
}
