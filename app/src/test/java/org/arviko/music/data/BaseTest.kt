package org.arviko.music.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.arviko.music.ui.moverJuntoA
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BaseTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()

    /** La base tal como la dejaba la primera versión, con datos dentro. */
    private fun baseVieja() {
        val archivo = app.getDatabasePath("music.db").apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(archivo, null).use { db ->
            db.execSQL("CREATE TABLE `playlist` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
            db.execSQL("CREATE TABLE `playlist_item` (`playlistId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `songId` INTEGER NOT NULL, PRIMARY KEY(`playlistId`, `position`))")
            db.execSQL("CREATE TABLE `favorite` (`songId` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`songId`))")
            db.execSQL("CREATE TABLE `play` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `songId` INTEGER NOT NULL, `playedAt` INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX `index_play_songId` ON `play` (`songId`)")
            db.execSQL("CREATE INDEX `index_play_playedAt` ON `play` (`playedAt`)")
            db.execSQL("INSERT INTO playlist VALUES (1, 'Mi lista')")
            db.execSQL("INSERT INTO playlist_item VALUES (1, 0, 7), (1, 1, 8)")
            db.execSQL("INSERT INTO favorite VALUES (7, 1700000000000)")
            db.execSQL("INSERT INTO play VALUES (1, 7, 1700000000000), (2, 8, 90000000), (3, 7, 5000), (4, 9, 6000)")
            db.version = 1
        }
    }

    @Test fun actualizarDesdeLaPrimeraVersionNoPierdeNada() = runBlocking {
        baseVieja()
        val db = MusicDb.create(app)
        val dao = db.dao()
        assertEquals(listOf("Mi lista"), dao.playlists().first().map { it.name })
        assertEquals(listOf(7L, 8L), dao.songIds(1))
        assertEquals(listOf(7L), dao.favorites().first())
        assertEquals(4, dao.allPlays().first().size)
        assertEquals("el historial va por orden de llegada aunque la fecha esté mal", listOf(9L, 7L, 8L, 7L), dao.history().first())
        db.close()
    }

    @Test fun losCambiosDeUnaCancionSeGuardanYMandan() = runBlocking {
        baseVieja()
        val db = MusicDb.create(app); val dao = db.dao()
        val cambio = SongEdit(7, "Título nuevo", "", "Mi álbum", "Rap", "2009", "3", "", "", "/fotos/7.jpg")
        dao.putSongEdit(cambio)
        assertEquals(cambio, dao.songEdit(7))
        val songs = listOf(Song(7, "Viejo", "Artista", "Álbum", 1, 1000), Song(8, "Otra", "Otro", "", 2, 1000))
        val r = Library.conCambios(songs, dao.songEdits())
        assertEquals("Título nuevo", r[0].title); assertEquals("sin artista se queda el de antes", "Artista", r[0].artist)
        assertEquals("Mi álbum", r[0].album); assertEquals("/fotos/7.jpg", r[0].coverPath); assertEquals(songs[1], r[1])
        dao.deleteSongEdit(7)
        assertEquals(songs, Library.conCambios(songs, dao.songEdits()))
        db.close()
    }

    @Test fun laLetraEscritaAManoSeGuardaYSePuedeBorrar() {
        Letras.guardar(app, 50, "[00:10.00]Hola\n[00:20.00]Adiós"); assertEquals("[00:10.00]Hola\n[00:20.00]Adiós", Letras.texto(app, 50))
        Letras.guardar(app, 50, "Una letra\nsin tiempos"); assertEquals("Una letra\nsin tiempos", Letras.texto(app, 50))
        Letras.guardar(app, 50, "  "); assertEquals("", Letras.texto(app, 50))
    }

    @Test fun quitarUnaRepetidaDejaLaOtraYElOrden() = runBlocking {
        baseVieja()
        val db = MusicDb.create(app); val dao = db.dao()
        dao.appendToPlaylist(1, listOf(7, 9, 7))
        assertEquals(listOf(7L, 8L, 7L, 9L, 7L), dao.songIds(1))
        dao.removeFromPlaylist(1, setOf(EnLista(7, 2)))
        assertEquals(listOf(7L, 8L, 9L, 7L), dao.songIds(1))
        dao.removeFromPlaylist(1, setOf(EnLista(7, 1), EnLista(7, 2)))
        assertEquals(listOf(8L, 9L), dao.songIds(1))
        assertEquals(listOf(0, 1), dao.items().first().map { it.position })
        db.close()
    }

    @Test fun loAnadidoVaDePrimeroSinMoverLoDemas() = runBlocking {
        baseVieja()
        val db = MusicDb.create(app); val dao = db.dao()
        dao.ponerDePrimeras(1, listOf(9, 7))
        assertEquals(listOf(9L, 7L, 7L, 8L), dao.songIds(1))
        val vacia = dao.insert(PlaylistEntity(name = "Vacía"))
        dao.ponerDePrimeras(vacia, listOf(8, 9))
        assertEquals(listOf(8L, 9L), dao.songIds(vacia))
        db.close()
    }

    @Test fun lasListasSeOrdenanYLaNuevaVaAlFinal() = runBlocking {
        baseVieja()
        val db = MusicDb.create(app); val dao = db.dao()
        val b = dao.insert(PlaylistEntity(name = "B")); val c = dao.insert(PlaylistEntity(name = "C"))
        assertEquals(listOf(1L, b, c), dao.playlists().first().map { it.id })
        dao.ordenarListas(listOf(c, 1, b))
        val d = dao.insert(PlaylistEntity(name = "D"))
        assertEquals(listOf(c, 1L, b, d), dao.playlists().first().map { it.id })
        assertEquals(listOf(c, 1L, b, d), dao.todasLasListas().map { it.id })
        db.close()
    }

    @Test fun ordenarCancionesNoPierdeLasQueFaltanNiLasRepetidas() = runBlocking {
        baseVieja()
        val db = MusicDb.create(app); val dao = db.dao()
        dao.appendToPlaylist(1, listOf(99, 7))
        dao.ordenarCanciones(1, listOf(EnLista(7, 2), EnLista(8, 1), EnLista(7, 1)))
        assertEquals("la 99 no está en el teléfono y conserva su sitio", listOf(7L, 8L, 99L, 7L), dao.songIds(1))
        dao.ordenarCanciones(1, listOf(EnLista(8, 1), EnLista(7, 1), EnLista(7, 2)))
        assertEquals(listOf(8L, 7L, 99L, 7L), dao.songIds(1))
        db.close()
    }

    @Test fun moverUnaFilaRepitiendoElAvisoNoLaDevuelve() {
        val uno = listOf("a", "b", "c").let { it.moverJuntoA("a", "b", true) }
        assertEquals(listOf("b", "a", "c"), uno)
        assertEquals(uno, uno.moverJuntoA("a", "b", true))
    }

    @Test fun repararSoloTocaLasFechasMalGuardadasYNoRepite() = runBlocking {
        baseVieja()
        val db = MusicDb.create(app)
        val encendido = 1_766_000_000_000L
        repeat(2) { db.dao().repararFechas(encendido) }
        assertEquals(listOf(1_700_000_000_000L, encendido + 90_000_000, encendido + 5000, encendido + 6000), db.dao().allPlays().first().sortedBy { it.id }.map { it.playedAt })
        db.close()
    }

    @Test fun laFechaSaleDelRelojDelTelefonoYNoDelTiempoEncendido() {
        assertEquals(1_766_000_000_000L - 30_000, fechaDe(inicio = 70_000, ahoraMonotono = 100_000, ahora = 1_766_000_000_000L))
        val p = Play(songId = 1, playedAt = fechaDe(70_000, 100_000, System.currentTimeMillis()), listenedMs = 60_000)
        val cancion = Song(1, "t", "a", "b", 1, 60_000, 0, "x")
        val r = calcularResumen(listOf(p), mapOf(1L to cancion), Periodo.Semana)
        assertEquals(1, r.reproducciones); assertEquals(1L, r.minutos); assertEquals(1, r.racha)
    }

    @Test fun lasReproduccionesDeAntesRecibenSuNombreYLasOcultasLoPierden() = runBlocking {
        baseVieja()
        val db = MusicDb.create(app); val dao = db.dao()
        val siete = Song(7, "Siete", "Alguien", "", 1, 1000); val ocho = Song(8, "Ocho", "Otra", "", 1, 1000)
        dao.ponerNombresAlDia(mapOf(7L to siete, 8L to ocho), emptySet())
        assertEquals(mapOf(7L to "Siete", 8L to "Ocho", 9L to ""), dao.todasLasReproducciones().associate { it.songId to it.titulo })
        dao.ponerNombresAlDia(mapOf(7L to siete.copy(title = "Siete y media")), setOf(8L))
        assertEquals(mapOf(7L to "Siete y media", 8L to "", 9L to ""), dao.todasLasReproducciones().associate { it.songId to it.titulo })
        dao.ponerNombresAlDia(emptyMap(), emptySet())
        assertEquals("borrada del teléfono, su nombre se queda", "Siete y media", dao.todasLasReproducciones().first { it.songId == 7L }.titulo)
        db.close()
    }
}
