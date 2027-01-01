package org.arviko.music.data

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.arviko.music.telegram.ErrorTelegram
import org.arviko.music.telegram.errorParaMostrar
import org.arviko.music.telegram.mimeParaGuardar
import org.arviko.music.telegram.valeReintentar
import org.arviko.music.ui.ArvikoTheme
import org.arviko.music.ui.Pill
import org.arviko.music.ui.SongRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w392dp-h800dp-xhdpi")
class ArreglosDeAuditoriaTest {
    @get:Rule val pantalla = createComposeRule()

    private val app: Context get() = RuntimeEnvironment.getApplication()
    private fun song(id: Long, titulo: String, artista: String = "Artista") = Song(id, titulo, artista, "", 1, 200_000, path = "/storage/emulated/0/Music/$id.mp3")

    @Test fun lasListasImportadasNoConfundenLosTitulosEnOtrosAlfabetos() {
        val canciones = listOf(song(1, "Привет"), song(2, "夜に駆ける"), song(3, "???"), song(4, "Mañana"))
        fun halla(titulo: String) = PlaylistImporter.match(FoundList("x", "x", listOf(ListEntry(path = "/otra/ruta.mp3", title = titulo))), canciones).songs.map { it.id }
        assertEquals(listOf(2L), halla("夜に駆ける"))
        assertEquals(listOf(1L), halla("ПРИВЕТ"))
        assertEquals(listOf(4L), halla("Manana"))
        assertEquals(emptyList<Long>(), halla("また明日"))
        assertEquals(emptyList<Long>(), halla("!!!"))
    }

    @Test fun unaMarcaDeTiempoEnormeEnLaLetraNoCierraLaApp() {
        val l = Letras.parsear("[99999999999999999999:10.00]rara\n[00:10.00]buena\n[00:11.123456789012345678901234]otra")
        assertEquals(listOf(10_000L to "buena"), l.map { it.ms to it.texto })
    }

    @Test fun laCopiaDevuelveLasRepetidasDeUnaListaQueYaExiste() = runBlocking {
        app.getDatabasePath("music.db").delete()
        val lib = Library(app)
        val canciones = listOf(song(1, "Uno"), song(2, "Dos"))
        val lista = lib.dao.insert(PlaylistEntity(name = "Fiesta")); lib.dao.appendToPlaylist(lista, listOf(1, 2, 1))
        val zip = ByteArrayOutputStream().also { Copia(app, lib).escribir(it, canciones) }.toByteArray()
        lib.dao.deletePlaylist(lista)
        val otra = lib.dao.insert(PlaylistEntity(name = "Fiesta")); lib.dao.appendToPlaylist(otra, listOf(1, 2))
        repeat(2) { Copia(app, lib).leer(ByteArrayInputStream(zip), canciones) }
        assertEquals(listOf(1L, 2L, 1L), lib.dao.songIds(otra))
        lib.db.close()
    }

    @Test fun variasLecturasALaVezDeLaBibliotecaTerminan() = runBlocking {
        app.getDatabasePath("music.db").delete()
        val lib = Library(app)
        List(5) { async { lib.refresh() } }.awaitAll()
        assertTrue(lib.loaded.value)
        lib.db.close()
    }

    @Test fun sinEspacioNoSeInsisteNiSeCulpaAInternet() {
        val lleno = IOException("write failed: ENOSPC (No space left on device)")
        assertFalse(valeReintentar(lleno, 1))
        assertTrue(errorParaMostrar(lleno).texto.contains("espacio"))
        assertTrue(valeReintentar(ErrorTelegram(0, "La descarga no terminó"), 1))
    }

    @Test fun unAudioDeTelegramSinTipoDeAudioSeGuardaPorSuNombre() {
        assertEquals("audio/flac", mimeParaGuardar("application/octet-stream", "tema.FLAC"))
        assertEquals("audio/mpeg", mimeParaGuardar("", "tema"))
        assertEquals("audio/mp4", mimeParaGuardar("video/mp4", "tema.m4a"))
        assertEquals("audio/ogg", mimeParaGuardar("audio/ogg", "tema.mp3"))
    }

    @Test fun elLectorDePantallaSabeQueEstaElegido() {
        pantalla.setContent {
            ArvikoTheme {
                Column {
                    Pill("Sí", true) {}; Pill("No", false) {}
                    SongRow(song(1, "Marcada"), isCurrent = false, selecting = true, selected = true, isFavorite = false, onClick = {}, onLongClick = {}, onFavorite = {})
                    SongRow(song(2, "Suelta"), isCurrent = false, selecting = true, selected = false, isFavorite = false, onClick = {}, onLongClick = {}, onFavorite = {})
                }
            }
        }
        pantalla.onNodeWithText("Sí").assertIsSelected(); pantalla.onNodeWithText("No").assertIsNotSelected()
        pantalla.onNodeWithText("Marcada").assertIsSelected(); pantalla.onNodeWithText("Suelta").assertIsNotSelected()
    }
}
