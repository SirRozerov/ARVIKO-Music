package org.arviko.music.player

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SigueLargosTest {
    private var pos = 0L
    private var actual: MediaItem? = null
    private var activo = true
    private val avisos = mutableListOf<Long>()
    private val player = java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Player::class.java)) { _, m, a ->
        when (m.name) { "getCurrentPosition" -> pos; "getCurrentMediaItem" -> actual; "seekTo" -> { pos = a[0] as Long; Unit }; else -> error(m.name) }
    } as Player
    private val sigue by lazy { SigueLargos(player, Posiciones(RuntimeEnvironment.getApplication()), { activo }, avisos::add) }

    private fun item(id: Int, min: Int) = MediaItem.Builder().setMediaId("$id").setMediaMetadata(MediaMetadata.Builder().setDurationMs(min * 60_000L).build()).build()
    private fun suena(i: MediaItem, por: Int = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) { actual = i; pos = 0; sigue.onMediaItemTransition(i, por) }

    @Test fun elLargoSigueYLaCancionNo() {
        val largo = item(1, 60); val corta = item(2, 4)
        suena(largo); pos = 34 * 60_000L; sigue.onIsPlayingChanged(false)
        suena(corta); pos = 60_000; sigue.anotarAhora()
        suena(largo)
        assertEquals(34 * 60_000L, pos); assertEquals(listOf(34 * 60_000L), avisos)
        suena(corta); assertEquals(0L, pos)
    }

    @Test fun alTerminarloORepetirloEmpiezaDeNuevo() {
        val largo = item(1, 60)
        suena(largo); pos = 20 * 60_000L; sigue.anotarAhora()
        suena(largo, Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT); assertEquals(0L, pos)
        pos = 60 * 60_000L - 500; sigue.anotarAhora()
        suena(largo); assertEquals(0L, pos)
    }

    @Test fun apagadoNoHaceNada() {
        val largo = item(1, 60)
        suena(largo); pos = 20 * 60_000L; sigue.anotarAhora()
        activo = false; suena(largo); assertEquals(0L, pos)
    }
}
