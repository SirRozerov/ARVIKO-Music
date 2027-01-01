package org.arviko.music.ui

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import kotlinx.coroutines.flow.MutableStateFlow
import org.arviko.music.App
import org.arviko.music.CompartirViewModel
import org.arviko.music.MainContent
import org.arviko.music.MusicViewModel
import org.arviko.music.TelegramViewModel
import org.arviko.music.data.Song
import org.arviko.music.player.PlaybackService
import org.arviko.music.telegram.ClienteTd
import org.arviko.music.telegram.EstadoSesion
import org.arviko.music.telegram.PuertoFalso
import org.arviko.music.telegram.RedWifi
import org.arviko.music.telegram.TelegramMusic
import org.arviko.music.telegram.Visitas
import org.drinkless.tdlib.TdApi
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w392dp-h800dp-xhdpi")
class VolverAlMismoLugarTest {
    @get:Rule val regla = createAndroidComposeRule<ComponentActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as App
    private val canciones = (1..90L).map { Song(it, "Canción %03d".format(it), "Artista %03d".format(it), "Álbum %03d".format(it), it, 180_000, path = "/storage/emulated/0/Music/c$it.mp3") }

    private fun <T> vacio(c: Class<T>): T {
        val u = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null) as sun.misc.Unsafe
        @Suppress("UNCHECKED_CAST") return u.allocateInstance(c) as T
    }

    private fun poner(o: Any, campo: String, valor: Any?) {
        generateSequence<Class<*>>(o.javaClass) { it.superclass }.firstNotNullOf { runCatching { it.getDeclaredField(campo) }.getOrNull() }.apply { isAccessible = true }.set(o, valor)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> flujo(o: Any, campo: String) = o.javaClass.getDeclaredField(campo).apply { isAccessible = true }.get(o) as MutableStateFlow<T>

    private fun abrir(): MusicViewModel {
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        flujo<List<Song>>(app.library, "_songs").value = canciones; flujo<Boolean>(app.library, "_loaded").value = true
        // TDLib es código nativo y no carga aquí: basta una sesión sin conectar.
        val cliente = vacio(ClienteTd::class.java)
        poner(cliente, "memoria", app.getSharedPreferences("telegram_sesion", 0)); poner(cliente, "estado", MutableStateFlow<EstadoSesion>(EstadoSesion.PideTelefono)); poner(cliente, "enlace", MutableStateFlow<TdApi.ConnectionState?>(null))
        val tg = vacio(TelegramMusic::class.java)
        poner(tg, "library", app.library); poner(tg, "sesion", MutableStateFlow<EstadoSesion>(EstadoSesion.PideTelefono)); poner(tg, "cliente", cliente)
        poner(tg, "red", RedWifi(app)); poner(tg, "visitas", Visitas(PuertoFalso { TdApi.Ok() }))
        poner(app, "telegram\$delegate", lazyOf(tg))
        val vm = MusicViewModel(app); val tvm = TelegramViewModel(app); val cvm = CompartirViewModel(app)
        regla.mainClock.autoAdvance = false
        regla.setContent { ArvikoTheme { MainContent(vm, tvm, cvm) } }
        esperar()
        return vm
    }

    private fun esperar() = repeat(8) { shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(20); regla.mainClock.advanceTimeBy(300) }

    @Test fun alVolverDeUnAlbumLaListaSigueDondeEstaba() {
        val vm = abrir()
        vm.pila += Dest.Albums; esperar()
        regla.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(60); esperar()
        regla.onNodeWithText("Álbum 061").assertIsDisplayed()
        vm.pila += Dest.Album("Álbum 061", setOf(61)); esperar()
        vm.pila.removeAt(1); esperar()
        regla.onNodeWithText("Álbum 061").assertIsDisplayed()
        vm.pila.clear(); esperar()
        vm.pila += Dest.Albums; esperar()
        regla.onNodeWithText("Álbum 001").assertIsDisplayed()
    }

    @Test fun laBusquedaSigueAlVolverDeUnArtistaYSeOlvidaAlSalir() {
        val vm = abrir()
        vm.pila += Dest.Search; esperar()
        regla.onNode(hasSetTextAction()).performTextInput("artista 045"); esperar()
        vm.pila += Dest.Artist("Artista 045"); esperar()
        vm.pila.removeAt(1); esperar()
        regla.onNodeWithText("artista 045").assertIsDisplayed()
        vm.pila.clear(); esperar()
        vm.pila += Dest.Search; esperar()
        regla.onNodeWithText("artista 045").assertDoesNotExist()
    }
}
