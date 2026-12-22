package org.arviko.music.descargas

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.random.Random

class CompartirTest {
    private val datos = listOf(Random(1).nextBytes(200_000), Random(2).nextBytes(50_000))
    private val origen = object : OrigenArchivos {
        override val archivos = listOf(
            ArchivoCompartido("Uno <b>", "Banda", "uno.mp3", "audio/mpeg", datos[0].size.toLong()),
            ArchivoCompartido("Dos", "Otra", "dos ñ.mp3", "audio/mpeg", datos[1].size.toLong()),
        )
        override fun abrir(indice: Int) = datos[indice].inputStream()
    }
    private lateinit var servidor: ServidorCompartir
    private lateinit var dir: File

    @Before fun arrancar() { servidor = ServidorCompartir(origen, "ABC234"); servidor.arrancar(); dir = kotlin.io.path.createTempDirectory("compartir").toFile() }
    @After fun parar() { servidor.parar(); dir.deleteRecursively() }

    private val base get() = "http://127.0.0.1:${servidor.puerto}/ABC234/"

    @Test fun listaYBajaConLaFilaNormal() = runBlocking {
        val lista = RecibirDeTelefono.lista(base)
        assertEquals(listOf("Uno <b>", "Dos"), lista.map { it.titulo })
        val p = RecibirDeTelefono.pedido(base, lista[1])
        val f = File(dir, "dos.part")
        BajadaHttp.bajar(p.url, f)
        assertArrayEquals(datos[1], f.readBytes())
    }

    @Test fun sigueDondeSeQuedo() = runBlocking {
        val f = File(dir, "uno.part")
        f.writeBytes(datos[0].copyOfRange(0, 70_000))
        BajadaHttp.bajar(base + "c/0", f)
        assertArrayEquals(datos[0], f.readBytes())
    }

    @Test fun sinCodigoNoHayNada() = runBlocking {
        try { BajadaHttp.texto("http://127.0.0.1:${servidor.puerto}/XXXXXX/lista.json"); fail() } catch (e: ErrorHttp) { assertEquals(404, e.codigo) }
        val pagina = BajadaHttp.texto(base)
        assertTrue(pagina.contains("Uno &lt;b&gt;"))
    }

    @Test fun quienPruebaCodigosSeQuedaFuera() = runBlocking {
        repeat(ServidorCompartir.MAX_FALLOS) { try { BajadaHttp.texto("http://127.0.0.1:${servidor.puerto}/MAL$it/"); fail() } catch (_: ErrorHttp) { } }
        try { BajadaHttp.texto(base); fail("siguió contestando") } catch (e: java.io.IOException) { assertTrue(e !is ErrorHttp) }
    }

    @Test fun cabecerasSinFinNoLlenanLaMemoria() {
        java.net.Socket("127.0.0.1", servidor.puerto).use { s ->
            s.soTimeout = 10_000
            val mandadas = runCatching { s.getOutputStream().apply { write("GET /ABC234/ HTTP/1.1\r\n".toByteArray()); repeat(5000) { write("x$it: ${"a".repeat(900)}\r\n".toByteArray()) }; write("\r\n".toByteArray()); flush() } }
            val respuesta = runCatching { s.getInputStream().readBytes().size }.getOrDefault(0)
            assertTrue("${mandadas.isSuccess} $respuesta", respuesta == 0)
        }
    }

    @Test fun losEnlacesSirvenAunqueLaDireccionSeEscribaSinBarraFinal() = runBlocking {
        val pagina = BajadaHttp.texto(base.removeSuffix("/"))
        val enlace = Regex("href=\"([^\"]+)\"").findAll(pagina).map { it.groupValues[1] }.toList()[1]
        val f = File(dir, "enlace.part")
        BajadaHttp.bajar(java.net.URI(base.removeSuffix("/")).resolve(enlace).toString(), f)
        assertArrayEquals(datos[1], f.readBytes())
    }

    @Test fun siElOtroCortaElServidorSigueVivo() = runBlocking {
        repeat(3) {
            java.net.Socket("127.0.0.1", servidor.puerto).use { s ->
                s.setSoLinger(true, 0)
                s.getOutputStream().write("GET /ABC234/c/0 HTTP/1.1\r\nHost: x\r\n\r\n".toByteArray())
                s.getInputStream().read()
            }
        }
        assertEquals(2, RecibirDeTelefono.lista(base).size)
    }

    @Test fun direccionDelOtroTelefono() {
        assertEquals("http://192.168.43.1:41234/ABC234/", RecibirDeTelefono.base(" 192.168.43.1:41234/abc234 "))
        assertEquals("http://192.168.43.1:41234/ABC234/", RecibirDeTelefono.base("http://192.168.43.1:41234/ABC234/"))
        assertNull(RecibirDeTelefono.base("8.8.8.8:80/ABC234"))
        assertNull(RecibirDeTelefono.base("192.168.43.1/ABC234"))
        assertNull(RecibirDeTelefono.base("192.168.43.1:41234"))
    }

    @Test fun unTrozoPedidoLlegaJustoYNadaMas() {
        val app = object : OrigenArchivos {
            override val archivos = listOf(ArchivoCompartido("A", "B", "a.mp3", "audio/mpeg", 1000))
            override fun abrir(indice: Int) = ByteArray(1000) { it.toByte() }.inputStream()
        }
        val s = ServidorCompartir(app, "ABC234").also { it.arrancar() }
        try {
            fun pedir(rango: String) = (java.net.URI("http://127.0.0.1:${s.puerto}/ABC234/c/0").toURL().openConnection() as java.net.HttpURLConnection).apply { setRequestProperty("Range", rango) }
            pedir("bytes=10-19").let { c -> assertEquals(206, c.responseCode); assertEquals("bytes 10-19/1000", c.getHeaderField("Content-Range")); assertArrayEquals(ByteArray(10) { (10 + it).toByte() }, c.inputStream.readBytes()) }
            pedir("bytes=0-4").let { c -> assertEquals(206, c.responseCode); assertEquals(5, c.inputStream.readBytes().size) }
            pedir("bytes=990-").let { c -> assertEquals(206, c.responseCode); assertEquals(10, c.inputStream.readBytes().size) }
            pedir("bytes=0-").let { c -> assertEquals(200, c.responseCode); assertEquals(1000, c.inputStream.readBytes().size) }
            assertEquals(416, pedir("bytes=5000-").responseCode)
            assertEquals(416, pedir("bytes=20-10").responseCode)
        } finally { s.parar() }
    }

    @Test fun laAppSePasaPorElNavegadorYNoComoCancion() = runBlocking {
        val app = object : OrigenArchivos {
            override val archivos = listOf(ArchivoCompartido("ARVIKO Music", "Versión 1", "ARVIKO-Music-1.apk", "application/vnd.android.package-archive", datos[0].size.toLong()))
            override val esLaApp get() = true
            override fun abrir(indice: Int) = datos[0].inputStream()
        }
        val s = ServidorCompartir(app, "ABC234").also { it.arrancar() }
        try {
            val aqui = "http://127.0.0.1:${s.puerto}/ABC234/"
            assertEquals(0, RecibirDeTelefono.lista(aqui).size)
            val enlace = Regex("href=\"([^\"]+)\"").find(BajadaHttp.texto(aqui))!!.groupValues[1]
            val c = java.net.URI(aqui).resolve(enlace).toURL().openConnection() as java.net.HttpURLConnection
            assertEquals("application/vnd.android.package-archive", c.contentType)
            assertTrue(c.getHeaderField("Content-Disposition").contains(".apk"))
            assertArrayEquals(datos[0], c.inputStream.readBytes())
        } finally { s.parar() }
    }

    @Test fun codigoSinLetrasConfusas() {
        repeat(50) { val c = codigoNuevo(); assertEquals(6, c.length); assertTrue(c.none { it in "01OIL" }) }
    }
}
