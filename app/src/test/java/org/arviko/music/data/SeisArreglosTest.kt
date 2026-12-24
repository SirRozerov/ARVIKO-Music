package org.arviko.music.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.arviko.music.App
import org.arviko.music.player.PlayerState
import org.arviko.music.player.meterEnRecorrido
import org.arviko.music.player.mezclarDesde
import org.arviko.music.player.moverEnRecorrido
import org.arviko.music.ui.nombresCortos
import org.arviko.music.ui.textoBorradas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource
import java.io.File

class OtraApp : ContentProvider() {
    override fun onCreate() = true
    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) =
        MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply { addRow(arrayOf<Any?>("../../nota de voz.opus", if (uri.lastPathSegment == "enorme") 900L * 1024 * 1024 else 3000L)) }
    override fun getType(uri: Uri) = "audio/ogg"
    override fun insert(uri: Uri, v: ContentValues?) = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(File(context!!.filesDir, "de-otra-app").apply { writeBytes(ByteArray(3000)) }, ParcelFileDescriptor.MODE_READ_ONLY)
}

@RunWith(RobolectricTestRunner::class)
class SeisArreglosTest {
    private val app: Context get() = ApplicationProvider.getApplicationContext()
    private fun c(id: Long, artista: String, album: String, albumId: Long, path: String = "") = Song(id, "t$id", artista, album, albumId, 60_000, path = path)

    @Test fun albumesConElMismoNombreDeArtistasDistintosVanSeparados() {
        val a = albumesDe(listOf(c(1, "Ana", "Grandes éxitos", 10), c(2, "Beto", "Grandes éxitos", 20), c(3, "Ana", "Grandes éxitos", 10)))
        assertEquals(listOf("Ana" to setOf(1L, 3L), "Beto" to setOf(2L)), a.map { it.artista to it.ids })
        assertEquals("cada uno con su clave", 2, a.map { it.clave }.toSet().size)
    }

    @Test fun enLaMismaCarpetaAndroidLesDaElMismoNumeroYSeSeparanIgual() {
        for (n in listOf("Grandes éxitos", "GREATEST HITS", "Lo Mejor", "Grandes Éxitos Vol. 2", "20 grandes éxitos", "En vivo"))
            assertEquals(n, 2, albumesDe(listOf(c(1, "Ana", n, 10), c(2, "Beto", n, 10))).size)
        for (n in listOf("Verano", "Grandes éxitos de la salsa", "Vivo", "Best of 80s"))
            assertEquals(n, 1, albumesDe(listOf(c(1, "Ana", n, 10), c(2, "Beto", n, 10))).size)
        val conPistas = listOf("Ana" to 1, "Ana" to 2, "Beto" to 1, "Beto" to 2).mapIndexed { i, (a, p) -> c(i + 1L, a, "Raíces", 10).copy(pista = p) }
        assertEquals("dos discos completos", 2, albumesDe(conPistas).size)
        assertEquals("recopilatorio de dos discos sin número de disco", 1, albumesDe(conPistas.mapIndexed { i, s -> s.copy(artist = "Artista $i") }).size)
    }

    @Test fun recopilatoriosYDiscosRepartidosSiguenJuntos() {
        assertEquals("un recopilatorio lleva el mismo número", 1, albumesDe(listOf(c(1, "Ana", "Verano", 10), c(2, "Beto", "Verano", 10))).size)
        assertEquals("dos carpetas del mismo artista", 1, albumesDe(listOf(c(1, "Ana", "Doble", 10), c(2, "ana ", "Doble", 20))).size)
        assertEquals("con invitados", 1, albumesDe(listOf(c(1, "Ana", "Dúos", 10), c(2, "Ana feat. Beto", "Dúos", 20))).size)
        assertEquals("sin álbum es un solo grupo", 1, albumesDe(listOf(c(1, "Ana", "", 1), c(2, "Beto", "", 2))).size)
        assertEquals("se unen aunque el puente llegue el último", 1, albumesDe(listOf(c(1, "Ana", "X", 10), c(2, "Beto", "X", 20), c(3, "Ana", "X", 20))).size)
    }

    @Test fun elRecorridoDeLaMezcla() {
        val orden = listOf(2, 0, 1)
        assertEquals("detrás de la 0, que está en medio", listOf(3, 0, 1, 2), meterEnRecorrido(orden, 1, 1, 0))
        assertEquals(listOf(2, 0, 1, 3, 4), meterEnRecorrido(orden, 3, 2, null))
        assertEquals("cola vacía", listOf(0, 1), meterEnRecorrido(emptyList(), 0, 2, null))
        assertEquals(listOf(0, 1, 2), moverEnRecorrido(orden, 0, 2))
        val m = mezclarDesde(50, 7)
        assertEquals(7, m.first()); assertEquals((0 until 50).toSet(), m.toSet()); assertEquals(50, m.size)
        assertEquals(1, PlayerState(queueIds = listOf(5, 6, 7), currentIndex = 0, orden = orden).puesto)
        assertEquals("sin mezcla", 2, PlayerState(queueIds = listOf(5, 6, 7), currentIndex = 2).puesto)
    }

    private fun otraApp() = Robolectric.buildContentProvider(OtraApp::class.java).create(ProviderInfo().apply { authority = "otra.app" })

    @Test fun loQueAbreOtraAppSeCopiaYSeDejaSoloLoUltimo() = runBlocking {
        otraApp()
        for (n in 0..5) ShadowMediaMetadataRetriever.addMetadata(
            DataSource.toDataSource(File(app.cacheDir, "abiertas/${Abiertas.arranque}_${1_000_000_000_000L + n}.audio").path),
            android.media.MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO, "yes",
        )
        val lib = (app as App).library
        val uno = Abiertas.abrir(app, Uri.parse("content://otra.app/1"), lib)
        assertNotNull(uno); uno!!
        assertEquals("el nombre que da la otra app no decide dónde se guarda", File(app.cacheDir, "abiertas"), File(uno.path).parentFile)
        assertTrue(uno.sinGuardar && !uno.fromTelegram && Abiertas.es(uno.id))
        assertEquals("file", uno.uri.scheme)
        assertEquals(uno, Abiertas.cancion(uno.id))
        val dos = Abiertas.abrir(app, Uri.parse("content://otra.app/2"), lib)!!
        assertFalse(File(uno.path).exists()); assertTrue(File(dos.path).exists())
        assertNull("demasiado grande", Abiertas.abrir(app, Uri.parse("content://otra.app/enorme"), lib))
    }

    @Test fun noSeAbrenArchivosPropiosNiRutasSueltas() = runBlocking {
        val lib = (app as App).library
        for (u in listOf("content://${app.packageName}.compartir/compartir/x", "content://0@${app.packageName}.compartir/compartir/x", "file:///data/data/${app.packageName}/databases/music.db", "https://ejemplo.com/a.mp3"))
            assertNull(u, Abiertas.abrir(app, Uri.parse(u), lib))
    }

    @Test fun siEsDeLaBibliotecaSuenaLaDeLaBiblioteca() {
        val songs = listOf(c(12, "Ana", "X", 1, "Music/a.mp3"))
        assertEquals(12L, Abiertas.enBiblioteca(app, Uri.parse("content://media/external/audio/media/12"), "", -1, songs)?.id)
        assertEquals(12L, Abiertas.enBiblioteca(app, Uri.parse("content://com.android.providers.media.documents/document/audio%3A12"), "", -1, songs)?.id)
        assertNull("una foto con el mismo número", Abiertas.enBiblioteca(app, Uri.parse("content://media/external/images/media/12"), "", -1, songs))
        assertNull("otra app con el mismo número", Abiertas.enBiblioteca(app, Uri.parse("content://otra.app/12"), "", -1, songs))
    }

    @Test fun unaNotaDeVozNoSeBuscaSolaEnInternet() = runBlocking {
        val antes = Letras.buscador; val pedidas = mutableListOf<String>()
        Letras.buscador = BuscaLetra { pedidas += it; 404 to "" }
        try {
            val nota = Song(-1_000_000_000_500L, "Nota de Marta", "Artista desconocido", "", 0, 60_000)
            assertNull(Letras.alPonerCancion(app, nota, true)); assertEquals(emptyList<String>(), pedidas)
            Letras.alPonerCancion(app, nota.copy(id = -1_000_000_000_501L, artist = "Ana"), true)
            assertTrue("una canción con artista sí", pedidas.isNotEmpty())
        } finally { Letras.buscador = antes }
    }

    @Test fun losTextosDeBorrarVarias() {
        val s = (1L..5).map { c(it, "a", "b", 1) }
        assertEquals("«t1», «t2» y 3 más", nombresCortos(s))
        assertEquals("«t1», «t2» y «t3»", nombresCortos(s.take(3)))
        assertEquals("«t1» y «t2»", nombresCortos(s.take(2)))
        assertEquals("Se borraron 2 de 5", textoBorradas(s, 2)); assertEquals("5 canciones borradas", textoBorradas(s, 5)); assertEquals("No se borró", textoBorradas(s.take(1), 0))
    }
}
