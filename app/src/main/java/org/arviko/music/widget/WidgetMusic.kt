package org.arviko.music.widget

import androidx.media3.common.Player
import androidx.media3.common.util.Util
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.arviko.music.App
import org.arviko.music.data.Favorite
import org.arviko.music.data.Monedas
import org.arviko.music.player.PlaybackService
import org.arviko.music.player.UltimaCola
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.widget.RemoteViews
import org.arviko.music.PantallaPrincipal
import org.arviko.music.R
import org.arviko.music.ui.Paleta
import org.arviko.music.ui.retrato
import androidx.compose.ui.graphics.toArgb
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
            // Se guarda ya a su tamaño, sin redondear porque cada aspecto la recorta a su manera: el widget se repinta en el hilo principal y una portada grande lo trababa.
            synchronized(this) {
                if (portada != null) {
                    val temporal = File(context.filesDir, "widget_portada.tmp")
                    // Con el teléfono lleno la imagen sale cortada o falla: mejor sin portada que con una rota o la de otra canción.
                    val entera = runCatching { temporal.outputStream().use { recortar(portada).compress(Bitmap.CompressFormat.PNG, 100, it) } }.getOrDefault(false)
                    if (entera) temporal.renameTo(archivo) else { temporal.delete(); archivo.delete() }
                } else archivo.delete()
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("titulo", titulo).putString("artista", artista).putBoolean("suena", suena)
                .putInt("tinte", portada?.let(::colorDePortada) ?: AZUL_WIDGET).apply()
            pintar(context)
        }

        /** Para cuando el reproductor está vacío y nadie más repinta el widget. */
        suspend fun ensenar(context: Context, cancion: org.arviko.music.data.Song?) = kotlinx.coroutines.withContext(Dispatchers.IO) {
            if (cancion == null) {
                synchronized(this@Companion) { File(context.filesDir, "widget_portada.png").delete() }
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("titulo").remove("artista").remove("tinte").putBoolean("fav", false).apply()
                return@withContext pintar(context)
            }
            val portada = runCatching { org.arviko.music.player.CoverBitmapLoader(context).loadBitmapFromMetadata(org.arviko.music.player.itemDe(cancion).mediaMetadata)?.get() }.getOrNull()
            guardar(context, cancion.title, cancion.artist, false, portada)
            guardarFavorita(context, cancion.id in (context.applicationContext as App).library.dao.favorites().first())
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
            val vestido = vestido()
            val portada = File(context.filesDir, "widget_portada.png").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
            val tinte = if (portada == null && vestido != null) vestido.paleta.fondo.toArgb() else prefs.getInt("tinte", AZUL_WIDGET)
            for (id in ids) {
                val medidas = manager.getAppWidgetOptions(id)
                val ancho = medidas.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 361
                val alto = medidas.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 92
                // A 2 puntos por dp basta para una mancha suave y no se pasa del tope de memoria que Android da a los widgets.
                val w = ancho.coerceAtMost(600) * 2; val h = alto.coerceAtMost(300) * 2
                // Cada widget con sus propias vistas: unas mismas vistas guardan los fondos de todos y juntos se pasan de ese tope.
                val vistas = vistasComunes(context, prefs, vestido, portada)
                vistas.setImageViewBitmap(R.id.w_fondo, vestido?.fondo(tinte, w, h, 52f) ?: fondoDeWidget(tinte, w, h, 52f))
                // Sin canción ya está en el sitio de la portada, y en un widget estrecho le quitaría sitio al título.
                vistas.setViewVisibility(R.id.w_arviko, if (vestido != null && portada != null && ancho >= 250) View.VISIBLE else View.GONE)
                manager.updateAppWidget(id, vistas)
            }
        }

        private fun vistasComunes(context: Context, prefs: android.content.SharedPreferences, vestido: WidgetVestido?, portada: Bitmap?): RemoteViews {
            val titulo = prefs.getString("titulo", null)
            val vistas = RemoteViews(context.packageName, R.layout.widget_music)
            val color = Colores(vestido?.paleta)
            vistas.setTextColor(R.id.w_titulo, color.titulo)
            vistas.setTextColor(R.id.w_artista, color.artista)
            vistas.setTextViewText(R.id.w_titulo, titulo ?: "ARVIKO Music")
            vistas.setTextViewText(R.id.w_artista, if (titulo == null) "Toca para elegir música" else prefs.getString("artista", "") ?: "")
            val suena = prefs.getBoolean("suena", false)
            val dibujoDePlay = if (suena) R.drawable.w_pause else R.drawable.w_play
            if (vestido == null) vistas.setImageViewResource(R.id.w_play, dibujoDePlay) else vistas.setImageViewBitmap(R.id.w_play, vestido.play(suena, context.getDrawable(dibujoDePlay)!!))
            // El lanzador reutiliza las vistas: sin este color transparente, al ponerse un aspecto el botón se quedaría con el tinte de antes.
            vistas.setInt(R.id.w_play, "setColorFilter", if (vestido == null) color.boton else 0)
            vistas.setViewPadding(R.id.w_play, 0, margenDePlay(context, vestido), 0, margenDePlay(context, vestido))
            vistas.setImageViewBitmap(R.id.w_portada, if (vestido == null) redondear(portada ?: mascota()) else TRANSPARENTE)
            vistas.setViewVisibility(R.id.w_marco, if (vestido == null) View.GONE else View.VISIBLE)
            vistas.setImageViewBitmap(R.id.w_marco, vestido?.caratula(portada ?: vestido.sinPortada()) ?: TRANSPARENTE)
            vistas.setImageViewBitmap(R.id.w_arviko, vestido?.arviko ?: TRANSPARENTE)
            vistas.setOnClickPendingIntent(R.id.w_raiz, PendingIntent.getActivity(context, 0, Intent(context, PantallaPrincipal::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            vistas.setOnClickPendingIntent(R.id.w_play, accion(context, ACCION_PLAY_PAUSA))
            vistas.setOnClickPendingIntent(R.id.w_prev, accion(context, ACCION_ANTERIOR))
            vistas.setOnClickPendingIntent(R.id.w_next, accion(context, ACCION_SIGUIENTE))
            val fav = prefs.getBoolean("fav", false)
            vistas.setImageViewResource(R.id.w_fav, if (fav) R.drawable.w_fav_on else R.drawable.w_fav)
            vistas.setInt(R.id.w_fav, "setColorFilter", if (fav) color.marcado else color.boton)
            val repetir = repetirGuardado(context)
            vistas.setImageViewResource(R.id.w_repeat, if (repetir == 1) R.drawable.w_repeat_one else R.drawable.w_repeat)
            vistas.setInt(R.id.w_repeat, "setColorFilter", if (repetir == 0) color.boton else color.marcado)
            for (id in intArrayOf(R.id.w_prev, R.id.w_next)) vistas.setInt(id, "setColorFilter", color.boton)
            vistas.setOnClickPendingIntent(R.id.w_fav, accion(context, ACCION_FAVORITA))
            vistas.setOnClickPendingIntent(R.id.w_repeat, accion(context, ACCION_REPETIR))
            vistas.setContentDescription(R.id.w_play, if (suena) "Pausar" else "Reproducir")
            vistas.setContentDescription(R.id.w_fav, if (fav) "Quitar de favoritos" else "Añadir a favoritos")
            vistas.setContentDescription(R.id.w_repeat, when (repetir) { Player.REPEAT_MODE_ONE -> "Repetir: una"; Player.REPEAT_MODE_ALL -> "Repetir: todas"; else -> "Repetir: no" })
            return vistas
        }

        private var puesto: WidgetVestido? = null

        /** Con el aspecto que es suyo, nunca con uno en prueba: la prueba dura un minuto y el widget se queda. */
        @Synchronized private fun vestido(): WidgetVestido? {
            val aspecto = Monedas.aspecto.value
            val accesorios = Monedas.accesorios.value
            if (aspecto == null || puesto?.esDe(aspecto, accesorios) != true) puesto = aspecto?.let { WidgetVestido(it, accesorios) }
            return puesto
        }

        private class Colores(p: Paleta?) {
            val titulo = p?.texto?.toArgb() ?: 0xFFF2F5FF.toInt()
            val artista = p?.textoSuave?.toArgb() ?: 0xFFC3CEE8.toInt()
            val boton = p?.icono?.toArgb() ?: 0xFFE6E9FF.toInt()
            val marcado = p?.acentoClaro?.toArgb() ?: 0xFF3D8BFF.toInt()
        }

        private val TRANSPARENTE: Bitmap by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }

        private fun margenDePlay(context: Context, vestido: WidgetVestido?) = if (vestido == null) (6 * context.resources.displayMetrics.density).toInt() else 0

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
            lienzo.drawBitmap(retrato(160, prendas = Monedas.accesorios.value.map(org.arviko.music.ui.PRENDAS::getValue)), 8f, 8f, null)
            return fondo
        }

        private fun recortar(origen: Bitmap): Bitmap {
            val lado = LADO_PORTADA
            val salida = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
            val corte = minOf(origen.width, origen.height)
            val desde = Rect((origen.width - corte) / 2, (origen.height - corte) / 2, (origen.width + corte) / 2, (origen.height + corte) / 2)
            Canvas(salida).drawBitmap(origen, desde, RectF(0f, 0f, lado.toFloat(), lado.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
            return salida
        }

        private fun redondear(origen: Bitmap): Bitmap {
            val cuadrada = if (origen.width == LADO_PORTADA && origen.height == LADO_PORTADA) origen else recortar(origen)
            val salida = Bitmap.createBitmap(LADO_PORTADA, LADO_PORTADA, Bitmap.Config.ARGB_8888)
            val pincel = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(cuadrada, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            Canvas(salida).drawRoundRect(0f, 0f, LADO_PORTADA.toFloat(), LADO_PORTADA.toFloat(), 48f, 48f, pincel)
            return salida
        }
    }
}
