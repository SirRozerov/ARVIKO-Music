package org.arviko.music.descargas

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.arviko.music.telegram.ErrorTelegram
import org.arviko.music.telegram.valeReintentar
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import kotlin.random.Random

class JsonTest {
    @Test fun leeYEscribeIdaYVuelta() {
        val m = mapOf("a" to "hola \"tú\"\n", "n" to 12L, "l" to listOf(true, null, 1.5), "o" to mapOf("x" to "y"))
        assertEquals(m, Json.leer(Json.escribir(m)))
    }

    @Test fun leeEscapesUnicode() {
        assertEquals("canción", Json.leer("\"canci\\u00f3n\""))
    }

    @Test fun rechazaBasura() {
        try { Json.leer("{\"a\":1} x"); fail() } catch (_: IllegalStateException) {}
    }

    @Test fun pedidoSobreviveGuardado() {
        val p = Pedido("tel:1.mp3|123", "Título", "Artista", "https://a/b", "audio/mpeg", 123, "1.mp3", Origen.TELEFONO, mapOf("Authorization" to "Basic x"))
        assertEquals(p, Pedido.deMapa(Json.leer(Json.escribir(p.aMapa()))))
    }
}

class BajadaHttpTest {
    private lateinit var servidor: HttpServer
    private val datos = Random(7).nextBytes(300_000)
    private var cortarEn = -1
    private var ignorarRango = false
    private val rangosPedidos = mutableListOf<String?>()
    private lateinit var dir: File

    @Before fun arrancar() {
        dir = kotlin.io.path.createTempDirectory("bajada").toFile()
        servidor = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        servidor.createContext("/salta") { ex ->
            ex.responseHeaders.add("Location", "/cancion.mp3")
            ex.sendResponseHeaders(302, -1); ex.close()
        }
        servidor.createContext("/no") { ex -> ex.sendResponseHeaders(404, -1); ex.close() }
        servidor.createContext("/cancion.mp3") { ex ->
            if (ex.requestMethod == "HEAD") {
                ex.responseHeaders.add("Content-Length", datos.size.toString())
                ex.sendResponseHeaders(200, -1); ex.close(); return@createContext
            }
            val rango = ex.requestHeaders.getFirst("Range")
            rangosPedidos += rango
            val desde = if (ignorarRango) 0 else rango?.removePrefix("bytes=")?.substringBefore('-')?.toInt() ?: 0
            if (desde >= datos.size) { ex.responseHeaders.add("Content-Range", "bytes */${datos.size}"); ex.sendResponseHeaders(416, -1); ex.close(); return@createContext }
            val cuerpo = datos.copyOfRange(desde, datos.size)
            if (desde > 0) {
                ex.responseHeaders.add("Content-Range", "bytes $desde-${datos.size - 1}/${datos.size}")
                ex.sendResponseHeaders(206, cuerpo.size.toLong())
            } else ex.sendResponseHeaders(200, cuerpo.size.toLong())
            val limite = if (cortarEn in 1 until cuerpo.size) cortarEn else cuerpo.size
            try { ex.responseBody.write(cuerpo, 0, limite); ex.responseBody.flush() } catch (_: IOException) {}
            if (limite < cuerpo.size) { cortarEn = -1; ex.close(); return@createContext }
            ex.close()
        }
        servidor.start()
    }

    @After fun parar() { servidor.stop(0); dir.deleteRecursively() }

    private fun url(ruta: String) = "http://127.0.0.1:${servidor.address.port}$ruta"

    @Test fun bajaEntera() = runBlocking {
        val f = File(dir, "a.part")
        assertEquals(datos.size.toLong(), BajadaHttp.bajar(url("/cancion.mp3"), f))
        assertArrayEquals(datos, f.readBytes())
    }

    @Test fun sigueDondeSeQuedoTrasUnCorte() = runBlocking {
        val f = File(dir, "b.part")
        cortarEn = 100_000
        try { BajadaHttp.bajar(url("/cancion.mp3"), f); fail("Debía avisar del corte") } catch (_: IOException) {}
        val trozo = f.length()
        assertTrue(trozo in 1 until datos.size)
        BajadaHttp.bajar(url("/cancion.mp3"), f)
        assertArrayEquals(datos, f.readBytes())
        assertEquals("bytes=$trozo-", rangosPedidos.last())
    }

    @Test fun siElServidorIgnoraElRangoEmpiezaDeCero() = runBlocking {
        val f = File(dir, "c.part")
        f.writeBytes(datos.copyOfRange(0, 5000))
        ignorarRango = true
        BajadaHttp.bajar(url("/cancion.mp3"), f)
        assertArrayEquals(datos, f.readBytes())
    }

    @Test fun archivoYaCompletoNoSeVuelveABajar() = runBlocking {
        val f = File(dir, "d.part")
        f.writeBytes(datos)
        assertEquals(datos.size.toLong(), BajadaHttp.bajar(url("/cancion.mp3"), f))
        assertArrayEquals(datos, f.readBytes())
    }

    @Test fun trozoMasLargoQueElArchivoSeDescartaYSeEmpiezaDeCero() = runBlocking {
        val f = File(dir, "g.part")
        f.writeBytes(datos + ByteArray(10))
        try { BajadaHttp.bajar(url("/cancion.mp3"), f); fail("Debía rechazar el trozo") } catch (_: IOException) {}
        assertFalse(f.exists())
        BajadaHttp.bajar(url("/cancion.mp3"), f)
        assertArrayEquals(datos, f.readBytes())
    }

    @Test fun sigueRedirecciones() = runBlocking {
        val f = File(dir, "e.part")
        BajadaHttp.bajar(url("/salta"), f)
        assertArrayEquals(datos, f.readBytes())
        assertEquals(datos.size.toLong(), BajadaHttp.tamano(url("/salta")))
    }

    @Test fun noEncontradoEsPermanente() = runBlocking {
        try { BajadaHttp.bajar(url("/no"), File(dir, "f.part")); fail() } catch (e: ErrorHttp) {
            assertEquals(404, e.codigo)
            assertTrue(esPermanente(e))
        }
        assertFalse(esPermanente(ErrorHttp(503)))
        assertFalse(esPermanente(IOException()))
    }
}

class ReintentosTelegramTest {
    @Test fun soloReintentaCortesDeRed() {
        assertTrue(valeReintentar(IOException(), 1))
        assertTrue(valeReintentar(ErrorTelegram(0, "La descarga no terminó"), 2))
        assertFalse(valeReintentar(ErrorTelegram(400, "FILE_REFERENCE_EXPIRED"), 1))
        assertFalse(valeReintentar(ErrorTelegram(420, "FLOOD_WAIT_30"), 1))
        assertFalse(valeReintentar(IOException(), 5))
    }
}

class RangoTest {
    @Test fun leeInicioDelTrozo() {
        assertEquals(500L, BajadaHttp.inicioDe("bytes 500-999/1000"))
        assertEquals(0L, BajadaHttp.inicioDe("bytes 0-999/1000"))
        assertEquals(null, BajadaHttp.inicioDe(null))
        assertEquals(null, BajadaHttp.inicioDe("bytes */1000"))
    }
}
