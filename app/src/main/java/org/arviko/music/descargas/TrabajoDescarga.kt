package org.arviko.music.descargas

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.arviko.music.App
import org.arviko.music.R
import org.arviko.music.telegram.DestinoMediaStore
import org.arviko.music.telegram.bytesLegibles
import org.arviko.music.telegram.nombreSeguro

class TrabajoDescarga(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val app get() = applicationContext as App

    override suspend fun doWork(): Result {
        val id = inputData.getString(Descargas.ID) ?: return Result.failure()
        val pedido = app.descargas.pedido(id) ?: return Result.failure(workDataOf(Descargas.ERROR to "Se perdieron los datos de esta descarga"))
        val parte = Descargas.parcial(applicationContext, id)
        setProgress(workDataOf(Descargas.ESPERANDO to true))
        return try {
            val songId = turnos.withPermit { bajarYGuardar(pedido, parte) }
            app.descargas.anotarHecha(id, songId)
            Result.success()
        } catch (e: CancellationException) {
            if (stopReason == WorkInfo.STOP_REASON_CANCELLED_BY_APP) parte.delete()
            throw e
        } catch (e: Exception) {
            if (esPermanente(e) || runAttemptCount >= MAX_INTENTOS) {
                parte.delete()
                Result.failure(workDataOf(Descargas.ERROR to textoDeError(e)))
            } else Result.retry()
        }
    }

    private suspend fun bajarYGuardar(pedido: Pedido, parte: java.io.File): Long {
        runCatching { setForeground(aviso(pedido, 0, pedido.tamano)) }
        var ultimo = -1L
        var ultimoAviso = 0L
        val alProgreso: (Long, Long) -> Unit = { bajado, total ->
            if (bajado - ultimo >= PASO || bajado == total) {
                ultimo = bajado
                setProgressAsync(workDataOf(Descargas.ESPERANDO to false, Descargas.BAJADO to bajado, Descargas.TOTAL to total))
                val ahora = System.currentTimeMillis()
                if (ahora - ultimoAviso > 1500) {
                    ultimoAviso = ahora
                    runCatching { notificador().notify(idAviso(pedido), aviso(pedido, bajado, total).notification) }
                }
            }
        }
        BajadaHttp.bajar(pedido.url, parte, pedido.cabeceras, alProgreso)
        val nombre = nombreSeguro(pedido.nombreArchivo, pedido.mime, pedido.titulo)
        val songId = DestinoMediaStore(applicationContext).guardar(nombre, pedido.mime, pedido.titulo, pedido.artista, parte)
        parte.delete()
        runCatching { app.library.refresh() }
        return songId
    }

    private fun notificador() = applicationContext.getSystemService(NotificationManager::class.java)

    private fun idAviso(p: Pedido) = 7000 + (p.id.hashCode() and 0xFFF)

    private fun aviso(p: Pedido, bajado: Long, total: Long): ForegroundInfo {
        if (Build.VERSION.SDK_INT >= 26) {
            notificador().createNotificationChannel(NotificationChannel(CANAL, "Descargas", NotificationManager.IMPORTANCE_LOW))
        }
        val texto = if (total > 0) "${bytesLegibles(bajado)} de ${bytesLegibles(total)}" else bytesLegibles(bajado.coerceAtLeast(1))
        val n = NotificationCompat.Builder(applicationContext, CANAL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(p.titulo.ifBlank { "Bajando música" })
            .setContentText(texto)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setProgress(100, if (total > 0) (bajado * 100 / total).toInt() else 0, total <= 0)
            .build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(idAviso(p), n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else ForegroundInfo(idAviso(p), n)
    }

    companion object {
        private const val CANAL = "descargas"
        private const val PASO = 128 * 1024L
        // El otro teléfono deja de compartir al cerrar su pantalla: insistir horas no sirve.
        private const val MAX_INTENTOS = 4
        // Con 4 Mbps compartidos, bajar más de dos a la vez solo hace que todas vayan lentas.
        private val turnos = Semaphore(2)

        fun textoDeError(e: Throwable): String = when {
            e is ErrorHttp && e.codigo == 404 -> "Ya no está en el servidor"
            e is ErrorHttp && (e.codigo == 401 || e.codigo == 403) -> "El servidor no deja bajarla"
            sinEspacio(e) -> "No queda espacio en el teléfono"
            e is ErrorRed -> e.message ?: "No se pudo bajar"
            else -> "No se pudo bajar. Prueba otra vez más tarde"
        }
    }
}
