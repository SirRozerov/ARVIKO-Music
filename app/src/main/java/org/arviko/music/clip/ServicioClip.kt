package org.arviko.music.clip

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import org.arviko.music.App
import org.arviko.music.R

/** Android congela las apps que no se ven: sin esto, un video a medio crear se quedaría parado al cambiar de app o apagar la pantalla. */
class ServicioClip : Service() {
    private val ambito = MainScope()
    private var vigia: Job? = null
    private val despierto by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "arviko:video").apply { setReferenceCounted(false) } }
    private val taller get() = (application as App).clips

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Si Android no lo permite, el video sigue como antes: solo mientras la app esté a la vista.
        val puesto = runCatching { ServiceCompat.startForeground(this, AVISO, aviso(0), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0) }.isSuccess
        if (!puesto) { stopSelf(startId); return START_NOT_STICKY }
        despierto.acquire(MAXIMO_MS)
        vigia?.cancel()
        vigia = ambito.launch {
            var dicho = 0
            taller.estado.takeWhile { it is EstadoClip.Creando }.collect { e ->
                val por = ((e as EstadoClip.Creando).avance * 100).toInt()
                if (por >= dicho + 4) { dicho = por; getSystemService(NotificationManager::class.java).notify(AVISO, aviso(por)) }
            }
            ServiceCompat.stopForeground(this@ServicioClip, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    /** Quien quita la app de las recientes ya no quiere el video. */
    override fun onTaskRemoved(rootIntent: Intent?) { taller.soltar() }

    override fun onTimeout(startId: Int, fgsType: Int) { stopSelf() }

    override fun onDestroy() { ambito.cancel(); despierto.release() }

    private fun aviso(por: Int): android.app.Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CANAL, "Videos para compartir", NotificationManager.IMPORTANCE_LOW))
        val abrir = packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        return NotificationCompat.Builder(this, CANAL).setSmallIcon(R.drawable.ic_notification).setContentTitle("Creando tu video").setContentText("$por %")
            .setProgress(100, por, false).setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setContentIntent(abrir).build()
    }

    companion object {
        private const val CANAL = "videos"
        private const val AVISO = 6900
        private const val MAXIMO_MS = 15 * 60_000L

        fun empezar(context: Context) { runCatching { ContextCompat.startForegroundService(context, Intent(context, ServicioClip::class.java)) } }
    }
}
