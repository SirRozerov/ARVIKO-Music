package org.arviko.music.telegram

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DescargaTest {
    private val audio = audioDe(mensajeAudio(9, 5))!!

    @Test fun devuelveLaRutaYAvisaDelProgreso() = runBlocking {
        val flujo = MutableSharedFlow<TdApi.File>(extraBufferCapacity = 16)
        val puerto = PuertoFalso { f -> archivo((f as TdApi.DownloadFile).fileId, 5_000_000, true, "/td/a.mp3") }
        val conProgreso = object : Puerto {
            @Suppress("UNCHECKED_CAST")
            override suspend fun <T : TdApi.Object> enviar(f: TdApi.Function<T>): T {
                flujo.emit(archivo(audio.archivoId, 5_000_000).apply { local.downloadedSize = 2_500_000 })
                kotlinx.coroutines.yield()
                return puerto.enviar(f)
            }
        }
        val vistos = mutableListOf<Pair<Long, Long>>()
        val ruta = DescargaAudio(conProgreso, flujo).descargar(audio) { d, t -> vistos += d to t }
        assertEquals("/td/a.mp3", ruta)
        assertTrue(vistos.any { it.first == 2_500_000L && it.second == 5_000_000L })
        assertEquals(1, puerto.de<TdApi.DownloadFile>().size)
    }

    @Test fun cancelarCancelaLaDescargaEnTelegram() = runBlocking {
        val bloqueo = CompletableDeferred<Unit>()
        val puerto = PuertoFalso { f -> if (f is TdApi.CancelDownloadFile) TdApi.Ok() else error(400, "no") }
        val colgado = object : Puerto {
            override suspend fun <T : TdApi.Object> enviar(f: TdApi.Function<T>): T {
                if (f is TdApi.DownloadFile) { bloqueo.complete(Unit); kotlinx.coroutines.awaitCancellation() }
                return puerto.enviar(f)
            }
        }
        val job: Job = launch { DescargaAudio(colgado, MutableSharedFlow()).descargar(audio) }
        bloqueo.await()
        job.cancelAndJoin()
        val canceladas = puerto.de<TdApi.CancelDownloadFile>()
        assertEquals(1, canceladas.size)
        assertEquals(audio.archivoId, canceladas[0].fileId)
    }

    @Test fun siTelegramNoTerminaEsError() = runBlocking {
        val puerto = PuertoFalso { f -> archivo((f as TdApi.DownloadFile).fileId, 5_000_000, false) }
        val r = async { runCatching { DescargaAudio(puerto, MutableSharedFlow()).descargar(audio) } }.await()
        assertTrue(r.exceptionOrNull() is ErrorTelegram)
        if (r.isSuccess) fail()
    }
}
