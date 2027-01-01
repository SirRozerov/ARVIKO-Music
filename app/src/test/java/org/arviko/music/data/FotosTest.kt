package org.arviko.music.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class FotosTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var lib: Library
    private val dao get() = lib.dao
    private val carpeta get() = File(app.filesDir, "fotos")

    @Before fun preparar() { Settings.init(app); Monedas.init(app); Bailes.init(app); app.getDatabasePath("music.db").delete(); carpeta.deleteRecursively(); lib = Library(app); runBlocking { quitarFotoDeFondo(app) } }
    @After fun cerrar() { runBlocking { quitarFotoDeFondo(app) }; Settings.setFondoOscurecer(52); Settings.setFondoDifuminar(0); lib.db.close() }

    private fun foto(ancho: Int, alto: Int, nombre: String = "elegida.jpg", giro: Int? = null, pintar: (Bitmap) -> Unit = { it.eraseColor(Color.RED) }): Uri {
        val f = File(app.cacheDir, nombre)
        val b = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888).also(pintar)
        f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        if (giro != null) ExifInterface(f.path).run {
            setAttribute(ExifInterface.TAG_ORIENTATION, "$giro"); setAttribute(ExifInterface.TAG_GPS_LATITUDE, "23/1,8/1,0/1"); setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N"); setAttribute(ExifInterface.TAG_MAKE, "Marca"); saveAttributes()
        }
        return Uri.fromFile(f)
    }

    private fun medidas(ruta: String) = BitmapFactory.decodeFile(ruta).let { it.width to it.height }
    private suspend fun lista(id: Long) = dao.playlists().first().first { it.id == id }
    private fun archivos() = carpeta.list().orEmpty().toList()
    private fun rechaza(hacer: suspend () -> Unit): String = runBlocking { try { hacer(); throw AssertionError("aceptó la foto") } catch (e: FotoNoValida) { e.message!! } }

    @Test fun ponerCambiarYQuitarDevuelveLaPortadaDeAntes() = runBlocking {
        val id = dao.insert(PlaylistEntity(name = "Canal", coverPath = "/canal.jpg"))
        ponerFotoDeLista(app, dao, id, foto(3000, 2000))
        val primera = lista(id).portada!!
        assertEquals(1000 to 1000, medidas(primera))
        Thread.sleep(5)
        ponerFotoDeLista(app, dao, id, foto(400, 900))
        val segunda = lista(id).portada!!
        assertNotEquals(primera, segunda)
        assertEquals(400 to 400, medidas(segunda))
        assertEquals(listOf(File(segunda).name), archivos())
        quitarFotoDeLista(app, dao, id)
        assertEquals("/canal.jpg", lista(id).portada)
        assertEquals(emptyList<String>(), archivos())
    }

    @Test fun borrarUnaListaBorraSoloSuFoto() = runBlocking {
        val ids = (1..11).map { dao.insert(PlaylistEntity(name = "L$it")) }
        ponerFotoDeLista(app, dao, ids[0], foto(300, 300)); ponerFotoDeLista(app, dao, ids[10], foto(300, 300))
        borrarLista(app, dao, ids[0])
        assertEquals(1, archivos().size)
        assertTrue(File(lista(ids[10]).portada!!).isFile)
        ponerFotoDeLista(app, dao, ids[0], foto(300, 300))
        assertEquals("una lista ya borrada no deja fotos sueltas", 1, archivos().size)
    }

    @Test fun laFotoQuedaDerechaYSinDatosDeLugar() = runBlocking {
        val mitades: (Bitmap) -> Unit = { b -> for (y in 0 until b.height) for (x in 0 until b.width) b.setPixel(x, y, if (x < b.width / 2) Color.RED else Color.BLUE) }
        ponerFotoDeFondo(app, foto(200, 100, giro = ExifInterface.ORIENTATION_ROTATE_90, pintar = mitades))
        val ruta = Settings.fotoFondo.value!!
        val b = BitmapFactory.decodeFile(ruta)
        assertEquals(100 to 200, b.width to b.height)
        assertTrue("lo de la izquierda pasa arriba", Color.red(b.getPixel(50, 20)) > 200 && Color.blue(b.getPixel(50, 180)) > 200)
        ExifInterface(ruta).run { assertNull(getAttribute(ExifInterface.TAG_GPS_LATITUDE)); assertNull(getAttribute(ExifInterface.TAG_MAKE)) }
    }

    @Test fun elFondoGuardaLaFotoEnteraYReducida() = runBlocking {
        ponerFotoDeFondo(app, foto(4000, 1000))
        assertEquals(2400 to 600, medidas(Settings.fotoFondo.value!!))
        ponerFotoDeFondo(app, foto(600, 900))
        assertEquals(600 to 900, medidas(Settings.fotoFondo.value!!))
        assertEquals(1, archivos().size)
        quitarFotoDeFondo(app)
        assertNull(Settings.fotoFondo.value); assertEquals(0, archivos().size)
    }

    @Test fun unaFotoDanadaAvisaYNoCambiaNada() = runBlocking {
        val id = dao.insert(PlaylistEntity(name = "A"))
        ponerFotoDeLista(app, dao, id, foto(300, 300)); ponerFotoDeFondo(app, foto(300, 300))
        val antes = lista(id).portada; val fondo = Settings.fotoFondo.value
        val mala = Uri.fromFile(File(app.cacheDir, "mala.jpg").apply { writeBytes(ByteArray(5000) { 7 }) })
        val vacia = Uri.fromFile(File(app.cacheDir, "vacia.jpg").apply { writeBytes(ByteArray(0)) })
        for (u in listOf(mala, vacia, Uri.fromFile(File(app.cacheDir, "no-existe.jpg")))) {
            assertTrue(rechaza { ponerFotoDeLista(app, dao, id, u) }.contains("Prueba con otra"))
            rechaza { ponerFotoDeFondo(app, u) }
        }
        assertEquals(antes, lista(id).portada); assertEquals(fondo, Settings.fotoFondo.value); assertEquals(2, archivos().size)
    }

    @Test fun unaFotoCortadaAMediasSeRechaza() = runBlocking {
        val entera = File(foto(900, 1600, pintar = { b -> for (y in 0 until 1600) for (x in 0 until 900) b.setPixel(x, y, (255 shl 24) or (x * 7919 xor y * 104729)) }).path!!).readBytes()
        fun con(b: ByteArray) = Uri.fromFile(File(app.cacheDir, "corte.jpg").apply { writeBytes(b) })
        for (parte in listOf(10, 50, 99)) assertTrue(rechaza { ponerFotoDeFondo(app, con(entera.copyOf(entera.size * parte / 100))) }.contains("Prueba con otra"))
        assertNull(Settings.fotoFondo.value)
        ponerFotoDeFondo(app, con(entera + ByteArray(3000) { 0xFF.toByte() }))
        assertNotNull("las fotos con video pegado al final valen", Settings.fotoFondo.value)
        ponerFotoDeFondo(app, foto(200, 100, "con-datos.jpg", giro = 6))
        val png = File(app.cacheDir, "p.png").also { f -> f.outputStream().use { Bitmap.createBitmap(80, 90, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) } }
        ponerFotoDeFondo(app, Uri.fromFile(png)); assertEquals(80 to 90, medidas(Settings.fotoFondo.value!!))
    }

    @Test fun sinSitioParaGuardarAvisa() {
        carpeta.deleteRecursively(); carpeta.writeText("ocupado")
        assertTrue(rechaza { ponerFotoDeFondo(app, foto(300, 300)) }.contains("espacio"))
        assertNull(Settings.fotoFondo.value)
        carpeta.delete()
    }

    private suspend fun copia() = ByteArrayOutputStream().also { Copia(app, lib).escribir(it, emptyList()) }.toByteArray()
    private suspend fun leer(zip: ByteArray) = Copia(app, lib).leer(ByteArrayInputStream(zip), emptyList())
    private fun nombres(zip: ByteArray) = ZipInputStream(ByteArrayInputStream(zip)).use { z -> generateSequence { z.nextEntry?.name }.toSet() }
    private suspend fun otroTelefono() { dao.todasLasListas().forEach { borrarLista(app, dao, it.id) }; quitarFotoDeFondo(app); Settings.setFondoOscurecer(52); Settings.setFondoDifuminar(0) }

    @Test fun lasFotosViajanEnLaCopiaConSusBarras() = runBlocking {
        val id = dao.insert(PlaylistEntity(name = "Canal", coverPath = foto(50, 50, "canal.jpg").path))
        ponerFotoDeLista(app, dao, id, foto(300, 300)); ponerFotoDeFondo(app, foto(300, 500)); Settings.setFondoOscurecer(70); Settings.setFondoDifuminar(25)
        val zip = copia()
        assertEquals(setOf("datos.json", "listas/0.jpg", "propias/0.jpg", "fondo.jpg"), nombres(zip))
        otroTelefono()
        assertEquals(1, leer(zip).listas)
        val nueva = dao.todasLasListas().single()
        assertEquals(300 to 300, medidas(nueva.portada!!))
        assertEquals(300 to 500, medidas(Settings.fotoFondo.value!!))
        assertEquals(70 to 25, Settings.fondoOscurecer.value to Settings.fondoDifuminar.value)
        quitarFotoDeLista(app, dao, nueva.id)
        assertEquals("al quitarla vuelve la del canal", 50 to 50, medidas(dao.todasLasListas().single().portada!!))
    }

    @Test fun recuperarNoPisaLasFotosQueYaHay() = runBlocking {
        val id = dao.insert(PlaylistEntity(name = "A"))
        ponerFotoDeLista(app, dao, id, foto(300, 300)); ponerFotoDeFondo(app, foto(300, 500)); Settings.setFondoOscurecer(80)
        val zip = copia()
        ponerFotoDeLista(app, dao, id, foto(200, 200)); ponerFotoDeFondo(app, foto(100, 100)); Settings.setFondoOscurecer(60)
        val mia = lista(id).portada; val fondo = Settings.fotoFondo.value
        assertEquals(0, leer(zip).listas)
        assertEquals(mia, lista(id).portada); assertEquals(fondo, Settings.fotoFondo.value); assertEquals(60, Settings.fondoOscurecer.value)
    }

    @Test fun unaCopiaViejaSeRecuperaYUnaManipuladaNoMeteNada() = runBlocking {
        fun zip(vararg extra: Pair<String, ByteArray>) = ByteArrayOutputStream().also { s -> ZipOutputStream(s).use { z ->
            (listOf("datos.json" to """{"app":"arviko-music","version":1,"canciones":[],"listas":[{"nombre":"Vieja","canciones":[]}]}""".toByteArray()) + extra).forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() }
        } }.toByteArray()
        assertEquals(1, leer(zip()).listas)
        assertNull(dao.todasLasListas().single().portada); assertNull(Settings.fotoFondo.value)
        otroTelefono()
        val nada = "no soy una foto".toByteArray()
        leer(zip("propias/0.jpg" to nada, "fondo.jpg" to nada, "../fondo.jpg" to nada, "fondo.jpg/../../x" to nada, "propias/../../y.jpg" to nada))
        assertNull(dao.todasLasListas().single().portada); assertNull(Settings.fotoFondo.value); assertEquals(0, archivos().size)
        assertFalse(File(app.filesDir, "y.jpg").exists() || File(app.filesDir.parentFile, "x").exists() || File(app.cacheDir, "fondo.jpg").exists())
        otroTelefono()
        try { leer(zip("fondo.jpg" to ByteArray(9 * 1024 * 1024))); fail("aceptó una foto enorme") } catch (e: CopiaNoValida) { }
    }
}
