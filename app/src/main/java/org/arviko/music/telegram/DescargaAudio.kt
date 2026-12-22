package org.arviko.music.telegram

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi

/** Único lugar donde se baja un audio: solo se llama cuando la persona lo ordena. Cancelar la corrutina cancela la descarga. */
class DescargaAudio(private val puerto: Puerto, private val actualizaciones: Flow<TdApi.File>) {
    /** Devuelve la ruta del archivo en la carpeta de TDLib. [alProgreso] recibe bytes bajados y total. */
    suspend fun descargar(audio: AudioTg, alProgreso: (Long, Long) -> Unit = { _, _ -> }): String = coroutineScope {
        val progreso = launch(start = CoroutineStart.UNDISPATCHED) {
            actualizaciones.filter { it.id == audio.archivoId }.collect { f ->
                alProgreso(f.local?.downloadedSize ?: 0L, maxOf(audio.tamanoBytes, f.size, f.expectedSize))
            }
        }
        try {
            // Si se estaba escuchando, el último trozo pedido por el reproductor puede cancelar esta descarga justo al empezar.
            val f = try { bajar(audio) } catch (e: ErrorTelegram) { if (e.message.orEmpty().contains("cancel", true)) bajar(audio) else throw e }
            val local = f.local
            if (local == null || !local.isDownloadingCompleted || local.path.isEmpty()) throw ErrorTelegram(0, "La descarga no terminó")
            alProgreso(local.downloadedSize, maxOf(audio.tamanoBytes, f.size))
            local.path
        } catch (e: CancellationException) {
            withContext(NonCancellable) { runCatching { puerto.enviar(TdApi.CancelDownloadFile(audio.archivoId, false)) } }
            throw e
        } finally {
            progreso.cancel()
        }
    }

    private suspend fun bajar(audio: AudioTg) = puerto.enviarRespetandoEspera(TdApi.DownloadFile(audio.archivoId, PRIORIDAD, 0L, 0L, true))

    private companion object { const val PRIORIDAD = 32 }
}
