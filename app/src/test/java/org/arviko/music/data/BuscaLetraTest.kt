package org.arviko.music.data

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONArray
import org.json.JSONObject
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class BuscaLetraTest {
    private val app = RuntimeEnvironment.getApplication()
    private val pedidas = ArrayList<String>()
    private fun cancion(titulo: String = "Hate Me", artista: String = "Juice WRLD", segundos: Int = 186, id: Long = 900) = Song(id, titulo, artista, "Otro álbum", 0, segundos * 1000L)
    private fun ficha(titulo: String, artista: String, segundos: Int, sinc: Boolean = true) = JSONObject()
        .put("trackName", titulo).put("artistName", artista).put("duration", segundos).put("plainLyrics", "texto $segundos")
        .put("syncedLyrics", if (sinc) "[00:01.00]linea $segundos" else JSONObject.NULL)
    private fun servicio(vararg fichas: JSONObject) = BuscaLetra { pedidas += it; if ("/get?" in it) 404 to "" else 200 to JSONArray(fichas.toList()).toString() }
    private fun BuscaLetra.json(s: Song) = (buscar(s) as? BuscaLetra.Hallazgo.Si)?.json

    @After fun dejar() { Letras.buscador = BuscaLetra(BuscaLetra::porInternet) }

    @Test fun conOtroAlbumLaEncuentraYEligeLaMismaGrabacion() {
        val s = servicio(ficha("Hate Me", "Juice WRLD", 127), ficha("Hate Me", "Ellie Goulding, Juice WRLD", 187), ficha("Hate Me", "Otra Persona", 186))
        assertEquals("[00:01.00]linea 187", s.json(cancion())!!.getString("syncedLyrics"))
        assertEquals(2, pedidas.size)
    }

    @Test fun siDuraDistintoVaSinTiemposYSiEsOtraCancionNoSale() {
        val larga = servicio(ficha("Hate Me", "Juice WRLD", 186)).json(cancion(segundos = 200))!!
        assertFalse(larga.has("syncedLyrics")); assertEquals("texto 186", larga.getString("plainLyrics"))
        assertNull(servicio(ficha("Hate Me", "Juice WRLD", 186)).json(cancion(segundos = 400)))
        assertNull(servicio(ficha("Hate Me", "Blue October", 186)).json(cancion()))
        assertNull(servicio(ficha("Hate Me Now", "Juice WRLD", 186)).json(cancion()))
    }

    @Test fun losNombresDeArchivoSeLimpian() {
        for ((t, a) in listOf("Hate Me (feat. Juice WRLD) [Official Video]" to "Ellie Goulding", "Ellie Goulding - Hate Me" to "Artista desconocido",
            "03. Hate Me @CanalDeMusica" to "Ellie Goulding & Juice WRLD", "Ellie Goulding - Hate Me ft. Juice WRLD" to "Ellie Goulding"))
            assertEquals("$t / $a", "Hate Me" to "Ellie Goulding", BuscaLetra.nombres(cancion(t, a)))
        assertEquals("Tema (Remix)", BuscaLetra.tituloLimpio("Tema (Remix)"))
        assertEquals("99 Problems", BuscaLetra.tituloLimpio("99 Problems"))
    }

    /** Pregunta al servicio de verdad; solo con LETRAS_REALES=1, para que las pruebas no dependan de internet. */
    @Test fun conElServicioDeVerdad() {
        org.junit.Assume.assumeTrue(System.getenv("LETRAS_REALES") == "1")
        val b = BuscaLetra(BuscaLetra::porInternet)
        val casos = listOf(cancion(), cancion(segundos = 180), cancion("Ellie Goulding, Juice WRLD - Hate Me (Official Video)", "Artista desconocido", 186), cancion("Hate Me", "Juice WRLD, Ellie Goulding", 189),
            cancion("Life is Beautiful", "Lil Peep", 208), cancion("Tití Me Preguntó @CanalMusica", "Bad Bunny", 243), cancion("Chan Chan", "Buena Vista Social Club", 256), cancion("Zzxqv no existe", "Nadie Qwx", 200))
        for (c in casos) println("LETRA ${c.title} | ${c.artist} | ${c.durationMs / 1000}: " + when (val r = b.buscar(c)) { is BuscaLetra.Hallazgo.Si -> "SI " + r.json.optString("artistName") + " " + r.json.optString("duration") + (if (r.json.isNull("syncedLyrics")) " sin tiempos" else " sincronizada"); else -> "$r" })
    }

    @Test fun unaRespuestaSinFinSeCorta() {
        val sinFin = object : java.io.InputStream() { override fun read() = 97; override fun read(b: ByteArray, o: Int, n: Int) = n }
        try { BuscaLetra.leer(sinFin); org.junit.Assert.fail() } catch (_: IOException) { }
        assertEquals("ñandú", BuscaLetra.leer("ñandú".byteInputStream()))
    }

    @Test fun sinRespuestaNoEsLoMismoQueNoHaberla() = runBlocking {
        val nada = File(app.filesDir, "letras/900.nada")
        Letras.buscador = BuscaLetra { throw IOException() }
        assertEquals(SinRespuestaDeLetras, Letras.cargar(app, cancion())); assertFalse(nada.exists())
        Letras.buscador = BuscaLetra { 503 to "" }
        assertEquals(SinRespuestaDeLetras, Letras.cargar(app, cancion())); assertFalse(nada.exists())
        Letras.buscador = servicio()
        assertEquals(NoHayLetra, Letras.cargar(app, cancion())); assertTrue(nada.exists())
        pedidas.clear()
        assertNull(Letras.alPonerCancion(app, cancion(), true)); assertTrue("volvió a gastar datos", pedidas.isEmpty())
    }

    @Test fun lasQueAntesNoSalieronSeVuelvenABuscarPeroLasQuitadasAManoNo() = runBlocking {
        val nada = File(app.filesDir, "letras/901.nada").apply { parentFile!!.mkdirs(); writeText("1") }
        Letras.buscador = servicio(ficha("Hate Me", "Juice WRLD", 186))
        assertNotNull(Letras.alPonerCancion(app, cancion(id = 901), true)); assertFalse(nada.exists())
        Letras.guardar(app, 901, "")
        assertNull(Letras.alPonerCancion(app, cancion(id = 901), true))
    }
}
