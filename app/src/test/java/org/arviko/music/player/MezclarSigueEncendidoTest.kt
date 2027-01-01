package org.arviko.music.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.session.MediaSessionService
import org.arviko.music.data.Abiertas
import org.arviko.music.data.Song
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MezclarSigueEncendidoTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var servicio: ServiceController<PlaybackService>
    private lateinit var mando: PlayerController
    private lateinit var deVerdad: Player
    private var arranco = false

    // Con 30 canciones, que una mezcla salga en orden por casualidad es imposible en la práctica.
    private val lista by lazy {
        val f = wav()
        List(30) { Song(-1_000_000_000_000 - it, "Canción $it", "", "", 0, 60_000, 0, f.path) }
    }
    private val enSuOrden get() = lista.map { it.id }

    private fun wav() = File(app.cacheDir, "larga.wav").also { f ->
        val datos = ByteArray(8000 * 2 * 60)
        f.writeBytes(ByteBuffer.allocate(44 + datos.size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + datos.size); put("WAVEfmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
            putInt(8000); putInt(16000); putShort(2); putShort(16); put("data".toByteArray()); putInt(datos.size); put(datos)
        }.array())
    }

    @Before fun conectar() {
        assertTrue(lista.all { Abiertas.es(it.id) })
        servicio = Robolectric.buildService(PlaybackService::class.java).create()
        deVerdad = servicio.get().sessions.single().player
        val enlace = servicio.get().onBind(Intent(MediaSessionService.SERVICE_INTERFACE))
        shadowOf(RuntimeEnvironment.getApplication()).setComponentNameAndServiceForBindService(ComponentName(app, PlaybackService::class.java), enlace)
        deVerdad.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { if (playWhenReady) arranco = true }
        })
        mando = PlayerController(app)
        asentar()
    }

    @After fun parar() { servicio.destroy() }

    private fun asentar() = repeat(5) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)) }

    // En las pruebas el audio corre más deprisa que el reloj: sin pausar enseguida, las canciones se acabarían solas a mitad.
    private fun tocar(que: PlayerController.() -> Unit) { arranco = false; mando.que(); mando.pause(); asentar() }

    private fun loQueVaASonar(): List<Long> {
        val e = mando.state.value
        assertEquals("lo que muestra la Cola es lo que hará el reproductor", recorridoDe(deVerdad), e.recorrido)
        assertEquals(e.currentIndex, deVerdad.currentMediaItemIndex)
        return e.recorrido.map { e.queueIds[it] }
    }

    private fun loQueSuenaAlPasar() = List(lista.size) { i ->
        if (i > 0) { mando.next(); asentar() }
        deVerdad.currentMediaItem!!.mediaId.toLong()
    }

    @Test fun mezclarEnciendeLaMezclaYConservaElOrdenDeLaLista() {
        tocar { mezclar(lista) }
        assertTrue(mando.state.value.shuffle)
        assertTrue("empieza a sonar", arranco)
        assertEquals(enSuOrden, mando.state.value.queueIds)
        val orden = loQueVaASonar()
        assertEquals("empieza por la que suena", mando.state.value.currentId, orden.first())
        assertEquals(enSuOrden.toSet(), orden.toSet())
        assertNotEquals(enSuOrden, orden)
    }

    @Test fun trasMezclarElegirUnaCancionSigueMezclando() {
        tocar { mezclar(lista) }
        for (elegida in listOf(7, 0, 29, 14)) {
            tocar { play(lista, elegida) }
            assertTrue("la mezcla sigue encendida", mando.state.value.shuffle)
            val orden = loQueVaASonar()
            assertEquals("suena primero la elegida", lista[elegida].id, orden.first())
            assertEquals("suenan todas", enSuOrden.toSet(), orden.toSet())
            assertNotEquals("no van en orden", enSuOrden.drop(elegida) + enSuOrden.take(elegida), orden)
        }
    }

    @Test fun cuarentaVecesSeguidasLaElegidaVaPrimero() {
        tocar { mezclar(lista) }
        repeat(40) { vez ->
            val elegida = (vez * 11) % lista.size
            // Sin esta espera de verdad el hilo del audio no llega a mandar la duración, y el cruce de avisos sale solo a veces.
            mando.play(lista, (vez * 7) % lista.size); shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(30)
            tocar { play(lista, elegida) }
            assertTrue(mando.state.value.shuffle)
            val orden = loQueVaASonar()
            assertEquals("vez $vez", lista[elegida].id, orden.first())
            assertEquals("vez $vez", enSuOrden, orden.sortedDescending())
            assertNotEquals("vez $vez", enSuOrden.drop(elegida) + enSuOrden.take(elegida), orden)
        }
    }

    // La duración de la canción llega tarde y avisa de que «la cola cambió»: si cae justo al elegir otra, habla todavía de la cola de antes.
    private var avisos = 0L
    private fun tocarConAvisoDeLaColaDeAntes(que: PlayerController.() -> Unit) {
        mando.que(); mando.pause()
        val item = deVerdad.getMediaItemAt(0)
        deVerdad.replaceMediaItem(0, item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setDurationMs(++avisos).build()).build())
        asentar()
    }

    @Test fun unAvisoDeLaColaDeAntesNoGastaLaMezclaDeLaNueva() {
        tocar { mezclar(lista) }
        for (vez in 0 until 40) {
            val elegida = (vez * 7) % lista.size
            tocarConAvisoDeLaColaDeAntes { play(lista, elegida) }
            assertTrue("vez $vez: la mezcla sigue encendida", mando.state.value.shuffle)
            val orden = loQueVaASonar()
            assertEquals("vez $vez: suena primero la elegida", lista[elegida].id, orden.first())
            assertEquals("vez $vez: suenan todas, una vez", enSuOrden, orden.sortedDescending())
            assertNotEquals("vez $vez: no van en orden", enSuOrden.drop(elegida) + enSuOrden.take(elegida), orden)
        }
    }

    @Test fun deshacerDevuelveElMismoRecorridoAunqueLaColaSeaLaMisma() {
        tocar { mezclar(lista) }
        val antes = mando.state.value
        val recorrido = antes.recorrido
        tocar { play(lista, (antes.currentIndex + 1) % lista.size) }
        tocarConAvisoDeLaColaDeAntes { restaurar(lista, antes.currentIndex, 0, false, recorrido) }
        assertEquals("con otra canción sonando", recorrido, mando.state.value.recorrido)
        tocar { moveInQueue(3, 9) }
        assertNotEquals(recorrido, mando.state.value.recorrido)
        tocarConAvisoDeLaColaDeAntes { restaurar(lista, antes.currentIndex, 0, false, recorrido) }
        loQueVaASonar()
        assertEquals("con la misma canción sonando", recorrido, mando.state.value.recorrido)
    }

    @Test fun trasQuitarYDeshacerVuelveElRecorrido() {
        tocar { mezclar(lista) }
        val antes = mando.state.value
        tocar { removeAt(antes.recorrido[5]) }
        tocar { restaurar(lista, antes.currentIndex, 0, false, antes.recorrido) }
        loQueVaASonar()
        assertEquals(antes.recorrido, mando.state.value.recorrido)
    }

    @Test fun trasElegirOtraSeguirMezclandoDejaAnadirMoverYApagar() {
        tocar { mezclar(lista.take(20)) }
        tocarConAvisoDeLaColaDeAntes { play(lista.take(20), 7) }
        val antes = loQueVaASonar()
        tocar { playNext(listOf(lista[20])) }
        tocar { addToQueue(listOf(lista[21])) }
        val conNuevas = listOf(antes.first(), lista[20].id) + antes.drop(1) + lista[21].id
        assertEquals(conNuevas, loQueVaASonar())
        tocar { moveInQueue(21, 1) }
        assertEquals(listOf(antes.first(), lista[21].id, lista[20].id) + antes.drop(1), loQueVaASonar())
        tocar { toggleShuffle() }
        assertFalse(mando.state.value.shuffle)
        tocar { toggleShuffle() }
        val otraVez = loQueVaASonar()
        assertEquals("al volver a encender empieza por la que suena", lista[7].id, otraVez.first())
        assertEquals(22, otraVez.toSet().size)
    }

    @Test fun alPasarDeCancionSuenanTodasUnaVez() {
        tocar { mezclar(lista) }
        tocar { play(lista, 7) }
        val sonaron = loQueSuenaAlPasar()
        assertEquals(lista[7].id, sonaron.first())
        assertEquals("ninguna se repite: $sonaron", lista.size, sonaron.toSet().size)
        assertNotEquals(enSuOrden.drop(7) + enSuOrden.take(7), sonaron)
    }

    @Test fun enOrdenApagaLaMezclaYSuenaEnOrden() {
        tocar { mezclar(lista) }
        tocar { enOrden(lista) }
        assertFalse(mando.state.value.shuffle)
        assertTrue("empieza a sonar", arranco)
        assertEquals(enSuOrden, loQueSuenaAlPasar())
    }

    @Test fun conLaListaVaciaNoCambiaNada() {
        tocar { enOrden(lista) }
        tocar { mezclar(emptyList()) }
        assertFalse(mando.state.value.shuffle)
        assertEquals(enSuOrden, mando.state.value.queueIds)
        tocar { mezclar(lista) }
        val antes = loQueVaASonar()
        tocar { enOrden(emptyList()) }
        assertTrue(mando.state.value.shuffle)
        assertEquals(antes, loQueVaASonar())
    }
}
