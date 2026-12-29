package org.arviko.music.widget

import androidx.media3.common.Player
import androidx.media3.common.util.Util
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.arviko.music.App
import org.arviko.music.data.Favorite
import org.arviko.music.player.PlaybackService
import org.arviko.music.player.UltimaCola
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.widget.RemoteViews
import androidx.compose.ui.graphics.asAndroidBitmap
import org.arviko.music.PantallaPrincipal
import org.arviko.music.R
import org.arviko.music.ui.MascotMood
import org.arviko.music.ui.fotograma
import java.io.File

class WidgetMusic : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = pintar(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, opciones: android.os.Bundle) = pintar(context)

    // Favorita y repetir no necesitan que suene nada: funcionan también con la app cerrada y sin arrancar el reproductor.
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACCION_REPETIR -> {
                val modo = when (repetirGuardado(context)) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }
                guardarRepetir(context, modo)
                PlaybackService.repetir(modo)
            }
            ACCION_FAVORITA -> {
                // La última cola guardada es otra: el corazón marcaría una canción que no es la que suena.
                if (PlaybackService.suenaSinGuardar()) return
                val cola = UltimaCola(context)
                val id = cola.ids.getOrNull(cola.indice) ?: return
                val fin = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val dao = (context.applicationContext as App).library.dao
                        val quitar = id in dao.favorites().first()
                        if (quitar) dao.removeFavorite(id) else dao.addFavorite(Favorite(id, System.currentTimeMillis()))
                        guardarFavorita(context, !quitar)
                    } finally { fin.finish() }
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        private const val PREFS = "widget"
        private const val LADO_PORTADA = 204

        fun guardar(context: Context, titulo: String, artista: String, suena: Boolean, portada: Bitmap?) {
            val archivo = File(context.filesDir, "widget_portada.png")
            // Se escribe aparte y se renombra: si el widget se repinta a mitad de escritura no ve una portada rota y parpadeando.
            // Se guarda ya recortada a su tamaño: el widget se repinta en el hilo principal y una portada grande lo trababa.
            synchronized(this) {
                if (portada != null) {
                    val temporal = File(context.filesDir, "widget_portada.tmp")
                    temporal.outputStream().use { redondear(portada).compress(Bitmap.CompressFormat.PNG, 100, it) }
                    temporal.renameTo(archivo)
                } else archivo.delete()
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("titulo", titulo).putString("artista", artista).putBoolean("suena", suena)
                .putInt("tinte", portada?.let(::colorDePortada) ?: AZUL_WIDGET).apply()
            pintar(context)
        }

        // La misma regla que usa la tarjeta multimedia de Android: así app, widget y notificación muestran siempre el mismo botón.
        fun suena(p: Player): Boolean = !Util.shouldShowPlayButton(p)

        fun cambiarSuena(context: Context, suena: Boolean) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (prefs.contains("suena") && prefs.getBoolean("suena", false) == suena) return
            prefs.edit().putBoolean("suena", suena).apply()
            pintar(context)
        }

        fun pintar(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, WidgetMusic::class.java))
            if (ids.isEmpty()) return
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val titulo = prefs.getString("titulo", null)
            val vistas = RemoteViews(context.packageName, R.layout.widget_music)
            vistas.setTextViewText(R.id.w_titulo, titulo ?: "ARVIKO Music")
            vistas.setTextViewText(R.id.w_artista, if (titulo == null) "Toca para elegir música" else prefs.getString("artista", "") ?: "")
            vistas.setImageViewResource(R.id.w_play, if (prefs.getBoolean("suena", false)) R.drawable.w_pause else R.drawable.w_play)
            vistas.setInt(R.id.w_play, "setColorFilter", 0xFFE6E9FF.toInt())
            val portada = File(context.filesDir, "widget_portada.png").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
            vistas.setImageViewBitmap(R.id.w_portada, redondear(portada ?: mascota()))
            vistas.setOnClickPendingIntent(R.id.w_raiz, PendingIntent.getActivity(context, 0, Intent(context, PantallaPrincipal::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            vistas.setOnClickPendingIntent(R.id.w_play, accion(context, ACCION_PLAY_PAUSA))
            vistas.setOnClickPendingIntent(R.id.w_prev, accion(context, ACCION_ANTERIOR))
            vistas.setOnClickPendingIntent(R.id.w_next, accion(context, ACCION_SIGUIENTE))
            val fav = prefs.getBoolean("fav", false)
            vistas.setImageViewResource(R.id.w_fav, if (fav) R.drawable.w_fav_on else R.drawable.w_fav)
            vistas.setInt(R.id.w_fav, "setColorFilter", if (fav) 0xFF3D8BFF.toInt() else 0xFFE6E9FF.toInt())
            val repetir = repetirGuardado(context)
            vistas.setImageViewResource(R.id.w_repeat, if (repetir == 1) R.drawable.w_repeat_one else R.drawable.w_repeat)
            vistas.setInt(R.id.w_repeat, "setColorFilter", if (repetir == 0) 0xFFE6E9FF.toInt() else 0xFF3D8BFF.toInt())
            for (id in intArrayOf(R.id.w_prev, R.id.w_next)) vistas.setInt(id, "setColorFilter", 0xFFE6E9FF.toInt())
            vistas.setOnClickPendingIntent(R.id.w_fav, accion(context, ACCION_FAVORITA))
            vistas.setOnClickPendingIntent(R.id.w_repeat, accion(context, ACCION_REPETIR))
            vistas.setContentDescription(R.id.w_play, if (prefs.getBoolean("suena", false)) "Pausar" else "Reproducir")
            vistas.setContentDescription(R.id.w_fav, if (fav) "Quitar de favoritos" else "Añadir a favoritos")
            vistas.setContentDescription(R.id.w_repeat, when (repetir) { Player.REPEAT_MODE_ONE -> "Repetir: una"; Player.REPEAT_MODE_ALL -> "Repetir: todas"; else -> "Repetir: no" })
            val tinte = prefs.getInt("tinte", AZUL_WIDGET)
            for (id in ids) {
                val medidas = manager.getAppWidgetOptions(id)
                val ancho = medidas.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 361
                val alto = medidas.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 92
                // A 2 puntos por dp basta para una mancha suave y no se pasa del tope de memoria que Android da a los widgets.
                vistas.setImageViewBitmap(R.id.w_fondo, fondoDeWidget(tinte, ancho.coerceAtMost(600) * 2, alto.coerceAtMost(300) * 2, 52f))
                manager.updateAppWidget(id, vistas)
            }
        }

        const val ACCION_FAVORITA = "org.arviko.music.widget.FAVORITA"
        const val ACCION_REPETIR = "org.arviko.music.widget.REPETIR"
        const val ACCION_SIGUIENTE = "org.arviko.music.widget.SIGUIENTE"
        const val ACCION_ANTERIOR = "org.arviko.music.widget.ANTERIOR"
        const val ACCION_PLAY_PAUSA = "org.arviko.music.widget.PLAY_PAUSA"
        val ACCIONES = listOf(ACCION_FAVORITA, ACCION_REPETIR, ACCION_SIGUIENTE, ACCION_ANTERIOR, ACCION_PLAY_PAUSA)

        val DE_SONIDO = setOf(ACCION_SIGUIENTE, ACCION_ANTERIOR, ACCION_PLAY_PAUSA)

        fun guardarFavorita(context: Context, fav: Boolean) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("fav", fav).apply()
            pintar(context)
        }

        fun guardarRepetir(context: Context, modo: Int) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("repetir", modo).putBoolean("repetir_lista_de_fabrica", true).apply()
            pintar(context)
        }

        // Hasta la 0.7.0 venía apagado y no se sabía si lo había elegido la persona: se pasa una sola vez a repetir la lista.
        @Synchronized fun repetirGuardado(context: Context): Int {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!prefs.getBoolean("repetir_lista_de_fabrica", false)) {
                val modo = if (prefs.getInt("repetir", 0) == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
                prefs.edit().putInt("repetir", modo).putBoolean("repetir_lista_de_fabrica", true).apply()
            }
            return prefs.getInt("repetir", Player.REPEAT_MODE_ALL)
        }

        // Con la app cerrada Android no deja arrancar un servicio normal desde el widget; uno en primer plano sí.
        fun accion(context: Context, accion: String): PendingIntent {
            val marcas = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            return if (accion in DE_SONIDO) PendingIntent.getForegroundService(context, accion.hashCode(), Intent(context, PlaybackService::class.java).setAction(accion), marcas)
            else PendingIntent.getBroadcast(context, accion.hashCode(), Intent(context, WidgetMusic::class.java).setAction(accion), marcas)
        }

        // Sin canción, en el lugar de la portada va ARVIKO con sus audífonos.
        private fun mascota(): Bitmap {
            val fondo = Bitmap.createBitmap(176, 176, Bitmap.Config.ARGB_8888)
            val lienzo = Canvas(fondo)
            lienzo.drawColor(0xFF0B1226.toInt())
            val sprite = Bitmap.createScaledBitmap(fotograma(MascotMood.Headphones, 5).asAndroidBitmap(), 160, 160, false)
            lienzo.drawBitmap(sprite, 8f, 8f, null)
            return fondo
        }

        private fun redondear(origen: Bitmap): Bitmap {
            val lado = LADO_PORTADA
            val salida = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
            val lienzo = Canvas(salida)
            val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
            lienzo.drawRoundRect(RectF(0f, 0f, lado.toFloat(), lado.toFloat()), 48f, 48f, pincel)
            pincel.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            val corte = minOf(origen.width, origen.height)
            val desde = Rect((origen.width - corte) / 2, (origen.height - corte) / 2, (origen.width + corte) / 2, (origen.height + corte) / 2)
            lienzo.drawBitmap(origen, desde, RectF(0f, 0f, lado.toFloat(), lado.toFloat()), pincel)
            return salida
        }
    }
}
