package org.arviko.music.data

import android.content.Context
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CopiaTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()

    private fun song(id: Long, titulo: String, archivo: String, ms: Long = 200_000) = Song(id, titulo, "Artista", "Álbum", 1, ms, path = "/storage/emulated/0/Music/$archivo")

    private val viejas = listOf(song(7, "Ojalá", "ojala.mp3"), song(8, "Yolanda", "yolanda.mp3"), song(9, "Se perdió", "perdida.mp3"))
    // Otro teléfono: números distintos, una cambiada de carpeta y otra con el archivo renombrado.
    private val nuevas = listOf(song(101, "Ojalá", "Telegram/ojala.mp3"), song(102, "YOLANDA", "Pablo - Yolanda.mp3", 201_000), song(103, "Otra", "otra.mp3"))

    private fun biblioteca(archivo: String): Library {
        app.getDatabasePath("music.db").delete()
        app.filesDir.resolve(archivo).deleteRecursively()
        return Library(app)
    }

    private suspend fun llena(): ByteArray {
        val lib = biblioteca("x")
        val dao = lib.dao
        val foto = File(app.filesDir, "f.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val a = dao.insert(PlaylistEntity(name = "Trova", coverPath = foto.path)); dao.appendToPlaylist(a, listOf(8, 7, 9))
        val b = dao.insert(PlaylistEntity(name = "Trova")); dao.appendToPlaylist(b, listOf(7))
        dao.insert(PlaylistEntity(name = "Vacía"))
        dao.addFavorite(Favorite(7, 1234))
        dao.addPlay(Play(songId = 7, playedAt = 1000, listenedMs = 50)); dao.addPlay(Play(songId = 9, playedAt = 2000))
        dao.putSongEdit(SongEdit(8, "Yolanda", "Pablo", "Mi álbum", "Trova", "1970", "2", "", "", foto.path))
        Letras.guardar(app, 7, "[00:01]Ojalá que las hojas")
        val salida = ByteArrayOutputStream()
        Copia(app, lib).escribir(salida, viejas)
        lib.db.close()
        File(app.filesDir, "letras").deleteRecursively()
        return salida.toByteArray()
    }

    @Test fun pasaTodoAOtroTelefonoYRepetirNoDuplica() = runBlocking {
        val zip = llena()
        val lib = biblioteca("letras")
        val dao = lib.dao
        val copia = Copia(app, lib)
        assertEquals(ResultadoCopia(3, 1, 2, 1, 1, letras = 1), copia.leer(ByteArrayInputStream(zip), nuevas))
        val listas = dao.playlists().first()
        assertEquals(setOf("Trova", "Vacía"), listas.map { it.name }.toSet())
        assertEquals(listOf(listOf(102L, 101L), listOf(101L)), listas.filter { it.name == "Trova" }.sortedBy { it.id }.map { dao.songIds(it.id) })
        assertArrayEquals(byteArrayOf(1, 2, 3), File(listas.first { it.coverPath != null }.coverPath!!).readBytes())
        assertEquals(listOf(Favorite(101, 1234)), dao.todasLasFavoritas())
        assertEquals(listOf(Triple(101L, 1000L, 50L)), dao.allPlays().first().filter { it.songId > 0 }.map { Triple(it.songId, it.playedAt, it.listenedMs) })
        assertEquals("la que no está en este teléfono cuenta por su nombre", listOf("Se perdió" to 2000L), dao.allPlays().first().filter { it.songId < 0 }.map { it.titulo to it.playedAt })
        assertEquals("Mi álbum", dao.songEdit(102)!!.album)
        assertTrue(Letras.texto(app, 101).contains("Ojalá que las hojas"))

        assertEquals(ResultadoCopia(0, 0, 0, 0, 1), copia.leer(ByteArrayInputStream(zip), nuevas))
        assertEquals(3, dao.playlists().first().size)
        lib.db.close()
    }

    @Test fun noPisaLoQueYaHay() = runBlocking {
        val zip = llena()
        val lib = biblioteca("letras")
        val dao = lib.dao
        val id = dao.insert(PlaylistEntity(name = "Trova")); dao.appendToPlaylist(id, listOf(103, 101))
        dao.putSongEdit(SongEdit(102, "El mío", "", "", "", "", "", "", "", null))
        Letras.guardar(app, 101, "La mía")
        Copia(app, lib).leer(ByteArrayInputStream(zip), nuevas)
        assertEquals(listOf(103L, 101L, 102L), dao.songIds(id))
        assertEquals("El mío", dao.songEdit(102)!!.title)
        assertEquals("La mía", Letras.texto(app, 101))
        lib.db.close()
    }

    @Test fun elAjusteDeLaLetraViajaEnLaCopia() = runBlocking {
        val lib = biblioteca("letras")
        lib.dao.addFavorite(Favorite(7, 1234))
        Letras.guardar(app, 7, "[00:05]Ojalá"); Letras.ajustar(app, 7, 1_500)
        val zip = ByteArrayOutputStream().also { Copia(app, lib).escribir(it, viejas) }.toByteArray()
        fun borrar() = File(app.filesDir, "letras").deleteRecursively()
        suspend fun leer(): Long { Copia(app, lib).leer(ByteArrayInputStream(zip), nuevas); return Letras.ajuste(app, 101) }
        borrar(); assertEquals(1_500, leer())
        borrar(); Letras.guardar(app, 101, "[00:05]Ojalá"); assertEquals(1_500, leer())
        Letras.ajustar(app, 101, -200); assertEquals(-200, leer())
        borrar(); Letras.guardar(app, 101, "[00:06]Otra"); assertEquals(0, leer())
        lib.db.close()
    }

    @Test fun losArchivosMalosSeRechazanSinTocarNada() = runBlocking {
        val zip = llena()
        val lib = biblioteca("letras")
        val otro = ByteArrayOutputStream().also { s -> ZipOutputStream(s).use { it.putNextEntry(ZipEntry("../../malo.txt")); it.write(1); it.closeEntry() } }.toByteArray()
        val futura = ByteArrayOutputStream().also { s -> ZipOutputStream(s).use { it.putNextEntry(ZipEntry("datos.json")); it.write("""{"app":"arviko-music","version":99}""".toByteArray()); it.closeEntry() } }.toByteArray()
        for (malo in listOf(ByteArray(0), byteArrayOf(9, 9, 9), otro, futura, zip.copyOf(zip.size / 3))) {
            try { Copia(app, lib).leer(ByteArrayInputStream(malo), nuevas); fail("aceptó un archivo malo") } catch (e: CopiaNoValida) { }
        }
        assertEquals(0, lib.dao.playlists().first().size)
        lib.db.close()
    }

    @Test fun unZipLlenoDeRellenoSeRechaza() = runBlocking {
        val relleno = java.io.ByteArrayOutputStream().also { b -> ZipOutputStream(b).use { z -> z.putNextEntry(ZipEntry("otra-cosa.bin")); val cero = ByteArray(1024 * 1024); repeat(9) { z.write(cero) }; z.closeEntry() } }.toByteArray()
        assertTrue(relleno.size < 100_000)
        try { Copia(app, biblioteca("relleno")).leer(ByteArrayInputStream(relleno), emptyList()); org.junit.Assert.fail() } catch (e: CopiaNoValida) { assertTrue(e.message!!.contains("grande")) }
    }

    private fun copiaCon(oculto: LoOculto, songs: List<Song>): ByteArray = runBlocking {
        Ocultos.init(app); Ocultos.poner(oculto)
        val lib = biblioteca("x")
        ByteArrayOutputStream().also { Copia(app, lib).escribir(it, songs) }.toByteArray().also { lib.db.close(); Ocultos.poner(LoOculto()) }
    }

    private fun recuperar(zip: ByteArray, songs: List<Song>) = runBlocking { biblioteca("x").let { lib -> Copia(app, lib).leer(ByteArrayInputStream(zip), songs).also { lib.db.close() } } }

    @Test fun loOcultoViajaEnLaCopia() {
        val zip = copiaCon(LoOculto(listOf(CancionOculta(viejas[0]), CancionOculta(viejas[2])), CarpetasOcultas(setOf("Music/FNF/"), setOf("Notas/"))), viejas)
        assertEquals(ResultadoCopia(0, 0, 0, 0, 1, ocultas = 1, carpetasOcultas = 2), recuperar(zip, nuevas))
        assertEquals(listOf(101L), Ocultos.estado.value.canciones.map { it.id })
        assertEquals(CarpetasOcultas(setOf("Music/FNF/"), setOf("Notas/")), Ocultos.estado.value.carpetas)
        assertEquals("repetirla no suma nada", ResultadoCopia(0, 0, 0, 0, 1), recuperar(zip, nuevas))
        Ocultos.poner(LoOculto())
    }

    @Test fun unaCopiaDeAntesNoCambiaLoOculto() = runBlocking {
        Ocultos.init(app)
        val zip = llena()
        val puesto = LoOculto(listOf(CancionOculta(nuevas[2])), CarpetasOcultas(setOf("Music/FNF/")))
        Ocultos.poner(puesto)
        assertEquals(ResultadoCopia(3, 1, 2, 1, 1, letras = 1), recuperar(zip, nuevas))
        assertEquals(puesto, Ocultos.estado.value)
        Ocultos.poner(LoOculto())
        assertTrue("sin nada oculto la copia sale como antes", "ocultos" !in FormatoCopia.escribir(DatosCopia(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())))
    }

    @Test fun conNombresRepetidosLaCopiaNoEscondeOtra() {
        fun inst(id: Long, ms: Long) = Song(id, "Inst", "Artista", "", 1, ms, path = "Inst.ogg")
        val zip = copiaCon(LoOculto(listOf(CancionOculta(inst(1, 90_000)))), listOf(inst(1, 90_000)))
        assertEquals(0, recuperar(zip, listOf(inst(5, 90_000), inst(6, 90_500))).ocultas)
        assertEquals(1, recuperar(zip, listOf(inst(5, 90_000), inst(6, 150_000))).ocultas)
        assertEquals(listOf(5L), Ocultos.estado.value.canciones.map { it.id })
        Ocultos.poner(LoOculto())
    }

    @Test fun loQueOisteDeCancionesBorradasViajaConSuNombre() = runBlocking {
        val lib = biblioteca("letras"); val dao = lib.dao
        dao.addPlay(Play(songId = 7, playedAt = 1000, listenedMs = 50)); dao.addPlay(Play(songId = 400, playedAt = 2000, listenedMs = 60, titulo = "Ya no está", artista = "Nadie")); dao.addPlay(Play(songId = 401, playedAt = 3000))
        val zip = ByteArrayOutputStream().also { Copia(app, lib).escribir(it, viejas) }.toByteArray()
        dao.clearHistory()
        assertEquals(2, Copia(app, lib).leer(ByteArrayInputStream(zip), emptyList()).reproducciones)
        val sinMusica = dao.todasLasReproducciones()
        assertEquals(setOf("Ya no está" to 60L, viejas.first { it.id == 7L }.title to 50L), sinMusica.map { it.titulo to it.listenedMs }.toSet())
        assertTrue(sinMusica.all { it.songId < 0 })
        assertEquals("al volver a poner la música, la misma copia no cuenta nada dos veces", 0, Copia(app, lib).leer(ByteArrayInputStream(zip), nuevas).reproducciones)
        lib.db.close()
    }

    @Test fun loOcultoQueNoEstaEnElTelefonoNoDejaSuNombre() = runBlocking {
        Ocultos.init(app); Ocultos.poner(LoOculto(listOf(CancionOculta(viejas.first { it.id == 7L }))))
        val lib = biblioteca("letras")
        lib.dao.addPlay(Play(songId = 7, playedAt = 1000, listenedMs = 50))
        val zip = ByteArrayOutputStream().also { Copia(app, lib).escribir(it, viejas) }.toByteArray()
        lib.dao.clearHistory(); Ocultos.poner(LoOculto())
        Copia(app, lib).leer(ByteArrayInputStream(zip), emptyList())
        assertTrue(lib.dao.todasLasReproducciones().isEmpty())
        lib.db.close()
    }
}
