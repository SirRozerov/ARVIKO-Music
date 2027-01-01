package org.arviko.music.telegram

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import org.arviko.music.ui.CuentaVisitas
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class VisitasTest {
    private fun audio(chat: Long, id: Long, canal: Boolean = true) = audioDe(mensajeAudio(chat, id).apply { isChannelPost = canal })!!
    private fun CoroutineScope.visitas(p: Puerto) = Visitas(p, 20, this)
    private suspend fun CoroutineScope.acabar() = coroutineContext.job.children.toList().forEach { it.join() }
    private fun PuertoFalso.vistas() = de<TdApi.ViewMessages>().map { it.chatId to it.messageIds.toList() }

    @Test fun loQueSeVeEnUnCanalCuentaUnaSolaVez() = runBlocking {
        val p = PuertoFalso { TdApi.Ok() }
        val v = visitas(p)
        v.seVieron(listOf(audio(9, 1), audio(9, 2)))
        v.seVieron(listOf(audio(9, 2), audio(9, 3)))
        acabar()
        assertEquals(listOf(9L to listOf(1L, 2L, 3L)), p.vistas())
        assertTrue(p.de<TdApi.ViewMessages>().single().source is TdApi.MessageSourceChatHistory)
        v.seVieron(listOf(audio(9, 1), audio(9, 4), audio(8, 1)))
        acabar()
        assertEquals(listOf(9L to listOf(4L), 8L to listOf(1L)), p.vistas().drop(1))
    }

    @Test fun loQueSeOyeCuentaSiempreYLosGruposNo() = runBlocking {
        val p = PuertoFalso { TdApi.Ok() }
        val v = visitas(p)
        v.seOyo(audio(9, 1)); acabar(); v.seOyo(audio(9, 1)); v.seOyo(audio(5, 1, canal = false)); acabar()
        assertEquals(listOf(9L to listOf(1L), 9L to listOf(1L)), p.vistas())
        v.seVieron(listOf(audio(9, 1))); acabar()
        assertEquals(2, p.vistas().size)
    }

    @Test fun losGruposNoSeTocan() = runBlocking {
        val p = PuertoFalso { TdApi.Ok() }
        visitas(p).seVieron(listOf(audio(5, 1, canal = false)))
        acabar()
        assertTrue(p.enviados.isEmpty())
        assertFalse(audio(5, 1, canal = false).esDeCanal)
    }

    @Test fun siFallaSeCuentaLaProximaVezQueSeVea() = runBlocking {
        var hayRed = false
        val p = PuertoFalso { if (hayRed) TdApi.Ok() else error(500, "sin red") }
        val v = visitas(p)
        v.seVieron(listOf(audio(9, 1)))
        acabar()
        hayRed = true
        v.seVieron(listOf(audio(9, 1)))
        acabar()
        v.seVieron(listOf(audio(9, 1)))
        acabar()
        assertEquals(2, p.vistas().size)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "es-w360dp-h640dp-xhdpi")
class VisitasEnPantallaTest {
    @get:Rule val regla = createComposeRule()

    @Test fun soloCuentanLasQueSalieronEnPantalla() {
        val audios = (1L..50L).map { audioDe(mensajeAudio(9, it).apply { isChannelPost = true })!! }
        val vistas = LinkedHashSet<Long>()
        lateinit var rueda: LazyListState
        regla.setContent {
            rueda = rememberLazyListState()
            CuentaVisitas(rueda, audios, { it.mensajeId }) { l -> vistas += l.map { it.mensajeId } }
            LazyColumn(Modifier.height(400.dp), rueda) { item { Box(Modifier.height(100.dp)) }; items(audios, key = { it.mensajeId }) { Box(Modifier.height(100.dp)) } }
        }
        regla.waitForIdle()
        assertEquals(setOf(1L, 2L, 3L), vistas.toSet())
        regla.runOnIdle { kotlinx.coroutines.runBlocking { rueda.scrollToItem(20) } }
        regla.waitForIdle()
        assertEquals(setOf(1L, 2L, 3L, 20L, 21L, 22L, 23L), vistas.toSet())
    }

    private val enlace = kotlinx.coroutines.flow.MutableStateFlow<TdApi.ConnectionState?>(TdApi.ConnectionStateReady())
    private val artista = org.arviko.music.acerca.Artista("Unedukated", telegram = "https://t.me/uneducat3d")

    private fun conTelegramFalso(puerto: Puerto): org.arviko.music.TelegramViewModel {
        val app = org.robolectric.RuntimeEnvironment.getApplication() as org.arviko.music.App
        org.robolectric.Shadows.shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, org.arviko.music.player.PlaybackService::class.java))
        app.getSharedPreferences("telegram_sesion", 0).edit().putBoolean("conectado", true).commit()
        // TDLib es código nativo y no carga en Robolectric: se arma una TelegramMusic vacía con lo que usa esta pantalla.
        val unsafe = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null) as sun.misc.Unsafe
        val falsa = unsafe.allocateInstance(TelegramMusic::class.java)
        val cliente = unsafe.allocateInstance(ClienteTd::class.java)
        fun poner(campo: String, valor: Any, en: Any = falsa) = en.javaClass.getDeclaredField(campo).apply { isAccessible = true }.set(en, valor)
        poner("estado", kotlinx.coroutines.flow.MutableStateFlow<EstadoSesion>(EstadoSesion.Lista), cliente); poner("enlace", enlace, cliente)
        poner("cliente", cliente); poner("red", RedWifi(app)); poner("sesion", kotlinx.coroutines.flow.MutableStateFlow<EstadoSesion>(EstadoSesion.Iniciando))
        poner("library", app.library); poner("visitas", Visitas(puerto, 20))
        org.arviko.music.App::class.java.getDeclaredField("telegram\$delegate").apply { isAccessible = true }.set(app, lazyOf(falsa))
        return org.arviko.music.TelegramViewModel(app)
    }

    @Test fun sinInternetLaFichaDelArtistaLoDiceYSeQuitaAlVolver() {
        val cm = org.robolectric.RuntimeEnvironment.getApplication().getSystemService(android.net.ConnectivityManager::class.java)
        val conInternet = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance().also { org.robolectric.Shadows.shadowOf(it).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) }
        org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, conInternet)
        val vm = conTelegramFalso(PuertoFalso { TdApi.Ok() })
        vm.canalDeArtista.value = org.arviko.music.CanalDeArtista("uneducat3d")
        regla.mainClock.autoAdvance = false
        regla.setContent { org.arviko.music.ui.ArtistaScreen(vm, artista, {}, {}) }
        fun sale(): Int { repeat(5) { regla.mainClock.advanceTimeBy(100); Thread.sleep(20) }; return regla.onAllNodesWithText(org.arviko.music.ui.SIN_CONEXION_CON_TELEGRAM).fetchSemanticsNodes().size }
        assertEquals(0, sale())
        enlace.value = TdApi.ConnectionStateWaitingForNetwork(); assertEquals(1, sale())
        enlace.value = TdApi.ConnectionStateReady(); assertEquals(0, sale())
    }

    @Test fun verLasCancionesEnLaFichaDelArtistaTambienCuenta() {
        val puerto = PuertoFalso { TdApi.Ok() }
        val vm = conTelegramFalso(puerto)
        val canciones = (1L..40L).map { audioDe(mensajeAudio(9, it).apply { isChannelPost = true })!! }
        @Suppress("UNCHECKED_CAST")
        val audios = vm.javaClass.getDeclaredField("_audios").apply { isAccessible = true }.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<org.arviko.music.AudiosDeChat>
        audios.value = org.arviko.music.AudiosDeChat(9, canciones, terminado = true)
        vm.canalDeArtista.value = org.arviko.music.CanalDeArtista("uneducat3d", ChatTg(9, "Canal", TipoChat.CANAL, null, null))
        regla.mainClock.autoAdvance = false
        regla.setContent { org.arviko.music.ui.ArtistaScreen(vm, artista, {}, {}) }
        fun vistas() = puerto.de<TdApi.ViewMessages>().flatMap { it.messageIds.toList() }
        for (i in 1..50) { regla.mainClock.advanceTimeBy(100); Thread.sleep(20); if (vistas().isNotEmpty()) break }
        assertTrue("ninguna vista", vistas().isNotEmpty()); assertTrue("solo las que salieron en pantalla: ${vistas()}", vistas().size < 20)
    }
}
