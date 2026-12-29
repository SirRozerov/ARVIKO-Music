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
}
