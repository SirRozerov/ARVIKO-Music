package org.arviko.music.ui

import android.content.ComponentName
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.arviko.music.App
import org.arviko.music.MusicViewModel
import org.arviko.music.data.PlaylistEntity
import org.arviko.music.data.Song
import org.arviko.music.player.PlaybackService
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "es-w360dp-h800dp-xhdpi")
class ListasTest {
    // La regla v2, no la antigua: con aquella, al cargar una portada los efectos seguían en otro hilo mientras se medía la lista, y a veces fallaba.
    @get:Rule val regla = createComposeRule()
    private val app get() = RuntimeEnvironment.getApplication() as App
    private val dao get() = app.library.dao
    private lateinit var vm: MusicViewModel
    private var lista = 0L

    @Before fun preparar() {
        Shadows.shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        val canciones = listOf("Uno", "Dos", "Tres", "Cuatro", "Cinco").mapIndexed { i, t -> Song(i + 1L, t, "Artista $t", "Disco", 1, 180_000, 1000L - i, "/m/$t.mp3") }
        @Suppress("UNCHECKED_CAST")
        (app.library.javaClass.getDeclaredField("_songs").apply { isAccessible = true }.get(app.library) as MutableStateFlow<List<Song>>).value = canciones
        lista = runBlocking { dao.insert(PlaylistEntity(name = "Primera")).also { dao.appendToPlaylist(it, listOf(1, 2, 3)) } }
        vm = MusicViewModel(app)
    }

    private fun ver(contenido: @Composable () -> Unit) = regla.setContent { ArvikoTheme { Box(Modifier.background(Black)) { contenido() } } }

    private fun esperar(que: String, cumple: () -> Boolean) = runCatching {
        // Compose avisa de los cambios por el hilo de la primera prueba, que ya no existe en las siguientes: hay que avisar a mano.
        regla.waitUntil(8_000) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); cumple() }
    }.getOrElse { throw AssertionError("No pasó: $que; la lista está así: ${canciones()}", it) }

    private fun hay(texto: String) = regla.onAllNodesWithText(texto, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun foto(nombre: String) {
        val b = regla.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap()
        File("build/capturas").apply { mkdirs() }.let { d -> File(d, "$nombre.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    }

    private fun canciones(id: Long = lista) = runBlocking { dao.songIds(id) }

    @Test fun arrastrarUnaCancionCambiaElOrden() {
        ver { DetailScreen(Dest.Playlist(lista), vm, {}) {} }
        esperar("salen las canciones") { hay("Tres") }
        foto("lista-por-dentro")
        val alto = regla.onAllNodesWithContentDescription("Arrastrar para mover", useUnmergedTree = true).fetchSemanticsNodes().let { it[1].positionInRoot.y - it[0].positionInRoot.y }
        regla.onAllNodesWithContentDescription("Arrastrar para mover", useUnmergedTree = true)[0].performTouchInput {
            down(center); repeat(20) { moveBy(Offset(0f, alto * 2.1f / 20)) }; up()
        }
        esperar("la primera pasa al final") { canciones() == listOf(2L, 3L, 1L) }
    }

    @Test fun mantenerPresionadaUnaListaLaMueve() {
        val b = runBlocking { dao.insert(PlaylistEntity(name = "Segunda")) }
        var abierta: Dest? = null
        ver { ListsScreen(vm) { abierta = it } }
        esperar("salen las listas") { hay("Segunda") }
        regla.onNodeWithText("Primera").performTouchInput {
            down(center); advanceEventTime(900); repeat(20) { moveBy(Offset(0f, 7f)) }; up()
        }
        esperar("Segunda va primero") { runBlocking { dao.todasLasListas().map { it.id } } == listOf(b, lista) }
        assertEquals("al soltar no se abre la lista", null, abierta)
        regla.onNodeWithText("Primera").performClick()
        esperar("un toque normal la abre") { abierta == Dest.Playlist(lista) }
    }

    @Test fun unaListaVaciaTieneBotonParaAnadir() {
        val vacia = runBlocking { dao.insert(PlaylistEntity(name = "Vacía")) }
        var abierta: Dest? = null
        ver { DetailScreen(Dest.Playlist(vacia), vm, { abierta = it }) {} }
        esperar("sale el botón") { hay("Vacía") }
        foto("lista-vacia")
        regla.onNodeWithText("Añadir canciones").performClick()
        esperar("abre la pantalla") { abierta == Dest.AnadirALista(vacia) }
    }

    @Test fun anadirDesdeDentroMarcaLasQueYaEstan() {
        var cerrada = false
        ver { AnadirCancionesScreen(vm, lista) { cerrada = true } }
        esperar("salen todas") { hay("Cinco") && hay("Ya está") }
        regla.onNodeWithText("Uno").performClick()
        regla.onNodeWithText("Cinco").performClick(); regla.onNodeWithText("Cuatro").performClick()
        esperar("cuenta solo las nuevas") { hay("Añadir 2 canciones") }
        foto("anadir-canciones")
        regla.onNodeWithText("Añadir 2 canciones").performClick()
        esperar("van de primeras, en el orden elegido") { canciones() == listOf(5L, 4L, 1L, 2L, 3L) }
        assertEquals(true, cerrada)
    }

    @Test fun seleccionarTodasMarcaSoloLoQueSaleAlBuscar() {
        ver { AnadirCancionesScreen(vm, lista) {} }
        esperar("salen todas") { hay("Cinco") }
        assertEquals("sin buscar no sale el botón", false, hay("Seleccionar todas"))
        regla.onNodeWithText("Cuatro").performClick()
        regla.onNode(hasSetTextAction()).performTextInput("artista")
        esperar("no cuenta las que ya están en la lista") { hay("Seleccionar todas (2)") }
        regla.onNodeWithText("Seleccionar todas (2)").performClick()
        esperar("no repite la que ya estaba marcada") { hay("Añadir 2 canciones") && hay("Quitar la selección") }
        foto("anadir-seleccionar-todas")
        regla.onNodeWithText("Quitar la selección").performClick()
        esperar("las quita") { hay("Seleccionar todas (2)") && !hay("Añadir 2 canciones") }
        regla.onNodeWithText("Seleccionar todas (2)").performClick()
        regla.onNode(hasSetTextAction()).performTextReplacement("uno")
        esperar("lo marcado sigue al cambiar la búsqueda") { hay("Añadir 2 canciones") && !hay("Cinco") }
        regla.onNodeWithText("Añadir 2 canciones").performClick()
        esperar("entran todas, sin repetir") { canciones().sorted() == listOf(1L, 2L, 3L, 4L, 5L) }
    }

    // El diálogo completo lleva un campo de texto, y con Robolectric un campo dentro de un diálogo nunca queda en reposo: se prueba el aviso solo.
    @Test fun avisaSiLaCancionYaEsta() {
        val cuatro = app.library.songs.value.take(4)
        val nuevas = lasQueNoEstan(cuatro, lista, runBlocking { dao.items().first() })
        assertEquals(listOf(4L), nuevas.map { it.id })
        var elegido = ""
        ver { AvisoYaEstan("Primera", cuatro, nuevas, {}, { elegido = "nuevas" }) { elegido = "todas" } }
        esperar("avisa") { hay("3 de las 4 canciones ya están") }
        regla.onNodeWithText("Solo las nuevas").performClick()
        assertEquals("nuevas", elegido)
    }

    @Test fun arvikoSacaCantaYGuardaElMicrofono() {
        val voz = androidx.compose.runtime.mutableStateOf(false)
        var escena: MascotMood? = null
        ver { escena = escenaDeArviko(sonando = true, estreno = false, hayVoz = voz.value) }
        esperar("sin voz baila") { escena == MascotMood.Dancing }
        voz.value = true
        esperar("con voz canta") { escena == MascotMood.Singing }
        voz.value = false
        esperar("al callar baila otra vez") { escena == MascotMood.Dancing }
    }

    @Test fun quitarDeUnaListaSePuedeDeshacer() {
        vm.removeFromPlaylist(lista, setOf(org.arviko.music.data.EnLista(2, 1)))
        esperar("se quita y ofrece deshacer") { canciones() == listOf(1L, 3L) && vm.deshacer.value != null }
        ver { AvisoDeshacer(vm) }
        regla.onNodeWithText("Deshacer").performClick()
        esperar("vuelve a su sitio") { canciones() == listOf(1L, 2L, 3L) }
    }

    @Test fun buscarEncuentraListasYLasCancionesTienenMenu() {
        ver { SearchScreen(vm, {}) {} }
        regla.onNode(hasSetTextAction()).performTextInput("prim")
        esperar("sale la lista") { hay("Primera") && hay("3 pistas") }
        regla.onNode(hasSetTextAction()).performTextReplacement("cinco")
        esperar("sale la canción con su menú") { regla.onAllNodesWithContentDescription("Más opciones").fetchSemanticsNodes().isNotEmpty() }
        foto("buscar-con-menu")
    }

    @Test fun borrarPreguntaAntes() {
        ver { MenuDeCancion(app.library.songs.value[0], vm, {}) }
        esperar("sale el menú") { hay("Borrar del teléfono") }
        regla.onNodeWithText("Borrar del teléfono").performScrollTo().performClick()
        esperar("pregunta") { hay("¿Borrar esta canción?") && hay("para siempre") }
        assertEquals(5, app.library.songs.value.size)
    }
}
