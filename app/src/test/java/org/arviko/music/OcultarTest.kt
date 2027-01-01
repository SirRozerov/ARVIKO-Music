package org.arviko.music

import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.media3.common.Player
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.runBlocking
import org.arviko.music.data.EnLista
import org.arviko.music.data.Favorite
import org.arviko.music.data.LoOculto
import org.arviko.music.data.Ocultos
import org.arviko.music.data.PlaylistEntity
import org.arviko.music.player.PlaybackService
import org.arviko.music.player.UltimaCola
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Duration

private data class Audio(val id: Long, val carpeta: String, val titulo: String)

private class TelefonoFalso(val audio: File) : ContentProvider() {
    var hay = listOf<Audio>()
    var cambios = 0
    override fun onCreate() = true
    override fun query(uri: Uri, columnas: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = MatrixCursor(columnas!!).apply {
        for (x in hay) addRow(columnas.map { c ->
            when (c) {
                MediaStore.Audio.Media._ID -> x.id
                MediaStore.Audio.Media.TITLE -> x.titulo
                MediaStore.Audio.Media.ARTIST -> "Artista"
                MediaStore.Audio.Media.ALBUM -> "Disco"
                MediaStore.Audio.Media.DURATION -> 60_000L
                MediaStore.Audio.Media.RELATIVE_PATH -> x.carpeta
                MediaStore.Audio.Media.DISPLAY_NAME -> "${x.titulo}.wav"
                else -> 0L
            }
        })
    }
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(audio, ParcelFileDescriptor.MODE_READ_ONLY)
    override fun getType(uri: Uri): String? = "audio/wav"
    override fun insert(uri: Uri, v: ContentValues?): Uri? { cambios++; return null }
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0.also { cambios++ }
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0.also { cambios++ }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OcultarTest {
    private val app get() = RuntimeEnvironment.getApplication() as App
    private lateinit var telefono: TelefonoFalso
    private lateinit var servicio: ServiceController<PlaybackService>
    private lateinit var deVerdad: Player
    private lateinit var vm: MusicViewModel

    private fun wav() = File(app.cacheDir, "larga.wav").also { f ->
        val datos = ByteArray(8000 * 2 * 60)
        f.writeBytes(ByteBuffer.allocate(44 + datos.size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + datos.size); put("WAVEfmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
            putInt(8000); putInt(16000); putShort(2); putShort(16); put("data".toByteArray()); putInt(datos.size); put(datos)
        }.array())
    }

    @Before fun preparar() {
        abrirDeNuevo(); Ocultos.poner(LoOculto())
        telefono = TelefonoFalso(wav()).apply {
            hay = listOf(Audio(1, "Music/", "Uno"), Audio(2, "FNF/", "Dos"), Audio(3, "FNF/songs/", "Tres"), Audio(4, "FNF2/", "Cuatro"), Audio(5, "Music/", "Cinco"))
            attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "media" })
        }
        ShadowContentResolver.registerProviderInternal("media", telefono)
        servicio = Robolectric.buildService(PlaybackService::class.java).create()
        deVerdad = servicio.get().sessions.single().player
        shadowOf(app).setComponentNameAndServiceForBindService(ComponentName(app, PlaybackService::class.java), servicio.get().onBind(Intent(MediaSessionService.SERVICE_INTERFACE)))
        vm = MusicViewModel(app)
        vm.refresh()
        esperar("se lee el teléfono") { vm.songs.value.size == 5 }
    }

    @After fun parar() { servicio.destroy(); Ocultos.poner(LoOculto()) }

    private fun abrirDeNuevo() {
        Ocultos.javaClass.getDeclaredField("prefs").apply { isAccessible = true }.set(null, null)
        Ocultos.init(app)
    }

    private fun asentar() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
    private fun esperar(que: String, cumple: () -> Boolean) {
        val tope = System.currentTimeMillis() + 8_000
        while (!cumple()) { if (System.currentTimeMillis() > tope) throw AssertionError("No pasó: $que; se ven ${visibles()}, cola ${cola()}"); asentar(); Thread.sleep(5) }
    }
    private fun visibles() = vm.songs.value.map { it.id }.sorted()
    private fun cola() = vm.player.state.value.queueIds
    private fun song(id: Long) = vm.cancion(id)!!
    private fun deshacer() { vm.deshacer.value!!.hacer() }
    private fun poner(vararg ids: Long, desde: Int = 0) { vm.player.play(ids.map(::song), desde); vm.player.pause(); esperar("está la cola") { cola() == ids.toList() && vm.player.state.value.currentIndex == desde } }

    @Test fun ocultarYDeshacerUnaCancionConSuSitioEnListasYFavoritas() {
        val dao = app.library.dao
        val lista = runBlocking { dao.addFavorite(Favorite(5, 1)); dao.insert(PlaylistEntity(name = "L")).also { dao.appendToPlaylist(it, listOf(1, 5, 4)) } }
        esperar("sale en favoritas") { vm.favorites.value.any { it.id == 5L } }
        vm.ocultar(listOf(song(5)))
        esperar("no sale") { visibles() == listOf(1L, 2L, 3L, 4L) && vm.favorites.value.isEmpty() }
        vm.ordenarCanciones(lista, listOf(EnLista(4, 1), EnLista(1, 1)))
        esperar("al ordenar conserva el sitio") { runBlocking { dao.songIds(lista) } == listOf(4L, 5L, 1L) }
        deshacer()
        esperar("vuelve") { visibles() == listOf(1L, 2L, 3L, 4L, 5L) && vm.favorites.value.any { it.id == 5L } }
        assertTrue(Ocultos.estado.value.vacio)
        assertEquals("los archivos ni se tocan", 0, telefono.cambios)
    }

    @Test fun ocultarUnaCarpetaConSubcarpetasYDeshacer() {
        poner(1, 2, 3, 4)
        vm.ocultarCarpeta("FNF/")
        esperar("se va con sus subcarpetas") { visibles() == listOf(1L, 4L, 5L) && cola() == listOf(1L, 4L) }
        deshacer()
        esperar("vuelve todo") { visibles() == listOf(1L, 2L, 3L, 4L, 5L) && cola() == listOf(1L, 2L, 3L, 4L) }
    }

    @Test fun deshacerNoQuitaLoQueYaEstabaOculto() {
        vm.ocultarCarpeta("FNF/songs/"); esperar("la de dentro") { visibles() == listOf(1L, 2L, 4L, 5L) }
        vm.ocultarCarpeta("FNF/"); esperar("la de fuera") { visibles() == listOf(1L, 4L, 5L) }
        deshacer()
        esperar("la de dentro sigue oculta") { visibles() == listOf(1L, 2L, 4L, 5L) }
    }

    @Test fun siSuenaLaOcultaPasaALaSiguiente() {
        poner(1, 5, 4, desde = 1)
        vm.ocultar(listOf(song(5)))
        esperar("pasa a la siguiente") { cola() == listOf(1L, 4L) && vm.player.state.value.currentId == 4L }
        assertEquals("4", deVerdad.currentMediaItem!!.mediaId)
        deshacer()
        esperar("vuelve a la que era") { cola() == listOf(1L, 5L, 4L) && vm.player.state.value.currentId == 5L }
    }

    @Test fun siEraLaUltimaVuelveALaPrimeraSinCerrarse() {
        poner(1, 4, 5, desde = 2)
        vm.ocultar(listOf(song(5)))
        esperar("queda en la primera") { cola() == listOf(1L, 4L) && vm.player.state.value.currentId == 1L }
        assertFalse(deVerdad.playbackState == Player.STATE_ENDED)
        assertFalse(deVerdad.playWhenReady)
    }

    @Test fun siEraLaUnicaLaColaQuedaVacia() {
        poner(5)
        vm.ocultar(listOf(song(5)))
        esperar("cola vacía") { cola().isEmpty() && visibles() == listOf(1L, 2L, 3L, 4L) }
        deshacer()
        esperar("vuelve") { cola() == listOf(5L) && visibles().size == 5 }
    }

    @Test fun conElReproductorVacioElWidgetNoSeQuedaConLaOculta() {
        val ultima = UltimaCola(app).apply { guardar(listOf(1, 5, 4), 1, 9_000) }
        vm.ocultar(listOf(song(5)))
        esperar("apunta la siguiente") { ultima.ids == listOf(1L, 4L) && ultima.indice == 1 }
        esperar("la enseña") { app.getSharedPreferences("widget", 0).getString("titulo", null) == "Cuatro" }
        deshacer()
        esperar("lo devuelve") { ultima.ids == listOf(1L, 5L, 4L) && ultima.indice == 1 && ultima.posicionMs == 9_000L }
    }

    @Test fun sigueOcultaSiAndroidCambiaLosNumerosYTrasCerrarLaApp() {
        vm.ocultar(listOf(song(5)))
        esperar("no sale") { 5L !in visibles() }
        telefono.hay = telefono.hay.map { it.copy(id = it.id + 100) }
        vm.refresh()
        esperar("con otro número tampoco") { visibles() == listOf(101L, 102L, 103L, 104L) }
        assertEquals(listOf(105L), Ocultos.estado.value.canciones.map { it.id })
        val apuntado = Ocultos.estado.value
        abrirDeNuevo()
        assertEquals("queda escrito", apuntado, Ocultos.estado.value)
        vm.mostrar(Ocultos.estado.value.canciones.single())
        esperar("vuelve") { visibles() == listOf(101L, 102L, 103L, 104L, 105L) }
    }

    @Test fun mostrarTodoYDeshacer() {
        vm.ocultar(listOf(song(1))); vm.ocultarCarpeta("FNF/")
        esperar("solo dos") { visibles() == listOf(4L, 5L) }
        vm.mostrarTodo()
        esperar("todas") { visibles().size == 5 }
        deshacer()
        esperar("otra vez ocultas") { visibles() == listOf(4L, 5L) }
    }

    @Test fun lasQueSiguenEnElTelefonoCuentanAunqueEstenOcultas() {
        vm.ocultar(listOf(song(5)))
        esperar("no sale") { 5L !in visibles() }
        assertTrue("Telegram no la baja otra vez", 5L in app.library.enTelefono.value!!)
        assertFalse("Repetidas no la ofrece", vm.songs.value.any { it.id == 5L })
    }
}
