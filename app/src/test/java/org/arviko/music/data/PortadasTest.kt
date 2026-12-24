package org.arviko.music.data

import android.graphics.Bitmap
import kotlinx.coroutines.runBlocking
import org.arviko.music.ui.PortadasElegidas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class PortadasTest {
    @get:Rule val carpeta = TemporaryFolder()

    private fun cancion(id: Long, album: Long = id, foto: String? = null) = Song(id, "C$id", "A", "B$album", album, 1000, coverPath = foto)
    private fun elegir(songs: List<Song>, cuantas: Int, fotos: Map<Long, String>, miradas: MutableList<Long> = mutableListOf()) =
        runBlocking { elegirPortadas(songs, cuantas) { miradas += it.id; fotos[it.id] } }.map { it.id }

    @Test fun primeraSinFotoSeSalta() = assertEquals(listOf(2L), elegir((1L..3).map { cancion(it) }, 1, mapOf(2L to "x", 3L to "y")))

    @Test fun soloLaUltimaTieneFotoEntreCientos() = assertEquals(listOf(600L), elegir((1L..600).map { cancion(it) }, 4, mapOf(600L to "x")))

    @Test fun ningunaTieneFoto() = assertEquals(emptyList<Long>(), elegir((1L..300).map { cancion(it) }, 4, emptyMap()))

    @Test fun elMosaicoSeLlenaConLasSiguientesEnSuOrden() =
        assertEquals(listOf(2L, 4L, 5L, 7L), elegir((1L..9).map { cancion(it) }, 4, mapOf(2L to "a", 4L to "b", 5L to "c", 7L to "d", 8L to "e")))

    @Test fun conMenosDeCuatroSalenLasQueHaya() {
        val canciones = (1L..9).map { cancion(it) }
        assertEquals(listOf(2L, 4L, 5L), elegir(canciones, 4, mapOf(2L to "a", 4L to "b", 5L to "c")))
        assertEquals(listOf(2L, 4L), elegir(canciones, 4, mapOf(2L to "a", 4L to "b", 5L to "a")))
        assertEquals(listOf(2L), elegir(canciones, 4, mapOf(2L to "a")))
    }

    @Test fun noRepiteLaMismaImagen() =
        assertEquals(listOf(1L, 3L, 4L, 5L), elegir((1L..5).map { cancion(it) }, 4, mapOf(1L to "a", 2L to "a", 3L to "b", 4L to "c", 5L to "d")))

    @Test fun cancionesSueltasDelMismoAlbumConFotosDistintas() =
        assertEquals(listOf(1L, 2L, 3L, 4L), elegir((1L..6).map { cancion(it, album = 9) }, 4, (1L..6).associateWith { "f$it" }))

    @Test fun unAlbumDeCientosNoSeLeeEntero() {
        val miradas = mutableListOf<Long>()
        assertEquals(listOf(1L), elegir((1L..500).map { cancion(it, album = 9) }, 4, (1L..500).associateWith { "igual" }, miradas))
        assertTrue("miró ${miradas.size}", miradas.size <= 25)
    }

    @Test fun laMismaCancionRepetidaCuentaUnaVez() = assertEquals(listOf(1L), elegir(List(6) { cancion(1) }, 4, mapOf(1L to "a")))

    private fun imagen(nombre: String, color: Int) = carpeta.newFile(nombre).also { f ->
        f.outputStream().use { Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.path

    @Test fun fotoDanadaOBorradaNoCuentaComoFoto() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val danada = carpeta.newFile("rota.png").apply { writeBytes(ByteArray(300) { 7 }) }.path
        val buena = cancion(903, foto = imagen("azul.png", 0xFF0000FF.toInt()))
        val lista = listOf(cancion(901, foto = danada), cancion(902, foto = "/no/existe.png"), buena)
        assertNull(PortadasElegidas.huella(app, lista[0]))
        assertNull(PortadasElegidas.huella(app, lista[1]))
        assertNotNull(PortadasElegidas.huella(app, buena))
        assertNull(PortadasElegidas.yaElegidas(lista, 4))
        assertEquals(listOf(buena), PortadasElegidas.elegir(app, lista, 4))
        assertEquals(listOf(buena), PortadasElegidas.yaElegidas(lista, 4))
    }

    @Test fun alCambiarLaListaCambiaLaPortada() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val roja = cancion(911, foto = imagen("roja.png", 0xFFFF0000.toInt())); val verde = cancion(912, foto = imagen("verde.png", 0xFF00FF00.toInt()))
        assertEquals(listOf(roja), PortadasElegidas.elegir(app, listOf(roja, verde), 1))
        assertEquals(listOf(verde), PortadasElegidas.elegir(app, listOf(verde, roja), 1))
        assertEquals(listOf(verde), PortadasElegidas.elegir(app, listOf(verde), 1))
    }
}
