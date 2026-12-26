package org.arviko.music.data

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// Volumen propio de la app: hasta 100 es el volumen del teléfono; con el amplificador activado, de 100 a 300 sube la ganancia de la música.
object Volumen {
    const val MAXIMO_EXTRA = 300

    private val _extra = MutableStateFlow(100)
    val extra: StateFlow<Int> = _extra
    private val _nivel = MutableStateFlow(0)
    val nivel: StateFlow<Int> = _nivel
    private val _aviso = MutableStateFlow(0)
    val aviso: StateFlow<Int> = _aviso

    // Un video en un teléfono sin amplificador debe parar en 100: enseñar 200 sin que suene a 200 sería mentir.
    @Volatile var puedeAmplificar = true

    fun noSePuedeAmplificar() {
        puedeAmplificar = false
        _extra.value = 100
        _nivel.value = minOf(_nivel.value, 100)
    }

    private val _pideAviso = MutableStateFlow(false)
    val pideAviso: StateFlow<Boolean> = _pideAviso

    fun cerrarAviso() { _pideAviso.value = false }

    // «Entendido» queda guardado para siempre: el aviso no vuelve a salir.
    fun aceptarAviso(context: Context) {
        Settings.setVolumenAvisoAceptado(true)
        _pideAviso.value = false
        cambiar(context, true)
    }

    const val PASO = 10

    /** Nivel de 0 a 300 que ve la persona: hasta 100 es el volumen del teléfono y desde ahí la ganancia extra. */
    fun nivelActual(volumen: Int, maximo: Int, extra: Int): Int =
        when {
            volumen >= maximo -> maxOf(100, extra)
            volumen <= 0 -> 0
            else -> (Math.round(volumen * 10f / maximo) * PASO).coerceIn(PASO, 100 - PASO)
        }

    fun volumenDeTelefono(nivel: Int, maximo: Int): Int = Math.round(minOf(nivel, 100) * maximo / 100f)

    /** Volumen del teléfono tras pulsar un botón: bajar siempre baja y subir siempre sube, tenga el teléfono 5 pasos o 150. */
    fun trasPulsar(volumen: Int, maximo: Int, nivelNuevo: Int, sube: Boolean): Int {
        val v = volumenDeTelefono(nivelNuevo, maximo)
        return (if (sube) maxOf(v, volumen + 1) else if (nivelNuevo >= 100) minOf(v, volumen) else minOf(v, volumen - 1)).coerceIn(0, maximo)
    }

    const val PASO_EXTRA = 100

    /** Nivel al pulsar subir o bajar: de 10 en 10 hasta 100 y de 100 en 100 hasta 300; sin aceptar el aviso no pasa de 100. */
    fun siguiente(nivel: Int, sube: Boolean, aceptado: Boolean): Int {
        val tope = if (aceptado) MAXIMO_EXTRA else 100
        val nuevo = when {
            sube && nivel >= 100 -> nivel + PASO_EXTRA
            sube -> nivel + PASO
            nivel > 100 -> nivel - PASO_EXTRA
            else -> nivel - PASO
        }
        return nuevo.coerceIn(0, tope)
    }

    // El tramo de 0 a 100 es el que se usa a diario: ocupa la mayor parte de la barra y pasar al amplificado pide llegar arriba.
    const val SITIO_DEL_CIEN = 0.765f

    /** Altura de [nivel] en la barra, de 0 a 1. */
    fun sitio(nivel: Int): Float =
        if (nivel <= 100) (nivel / 100f).coerceAtLeast(0f) * SITIO_DEL_CIEN
        else (SITIO_DEL_CIEN + (nivel - 100f) / (MAXIMO_EXTRA - 100) * (1 - SITIO_DEL_CIEN)).coerceAtMost(1f)

    /** Nivel que se pide al tocar la barra a esa altura. */
    fun nivelEnSitio(sitio: Float): Int {
        val s = sitio.coerceIn(0f, 1f)
        return ajustarPedido(if (s <= SITIO_DEL_CIEN) s / SITIO_DEL_CIEN * 100 else 100 + (s - SITIO_DEL_CIEN) / (1 - SITIO_DEL_CIEN) * (MAXIMO_EXTRA - 100))
    }

    /** Al tocar o arrastrar la barra: de 10 en 10 hasta 100 y desde ahí solo 100, 200 o 300. */
    fun ajustarPedido(bruto: Float): Int =
        if (bruto <= 100f) (Math.round(bruto / PASO) * PASO).coerceIn(0, 100) else (Math.round(bruto / PASO_EXTRA) * PASO_EXTRA).coerceIn(100, MAXIMO_EXTRA)

    /** Si el volumen del teléfono bajó por fuera de la app (o cambió la salida), la ganancia extra se apaga: dejarla daba saltos fuertes. */
    fun sincronizar(context: Context) {
        if (_extra.value <= 100) return
        val am = context.getSystemService(AudioManager::class.java)
        if (am.getStreamVolume(AudioManager.STREAM_MUSIC) < am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)) _extra.value = 100
    }

    /** Al enchufar o quitar audífonos la ganancia extra siempre se apaga, aunque la salida nueva también esté al máximo. */
    fun quitarExtra() { _extra.value = 100 }

    /** Al salir de un video la música no hereda la ganancia que se le puso a él. */
    fun bajarExtraHasta(tope: Int) { _extra.value = minOf(_extra.value, tope) }

    /** Con el botón mantenido no se pasa de 100 ni de un tramo extra al otro: hay que soltar y volver a pulsar. */
    fun esperaASoltar(nivel: Int, sube: Boolean, mantenido: Boolean): Boolean = mantenido && sube && nivel >= 100

    /** Atiende los botones de volumen del teléfono; false si no le tocan. En una llamada deben cambiar la llamada, no la música. */
    fun tecla(context: Context, e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_VOLUME_UP && e.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (context.getSystemService(AudioManager::class.java).mode != AudioManager.MODE_NORMAL) return false
        if (e.action == KeyEvent.ACTION_DOWN) cambiar(context, e.keyCode == KeyEvent.KEYCODE_VOLUME_UP, mantenido = e.repeatCount > 0)
        return true
    }

    fun cambiar(context: Context, sube: Boolean, mantenido: Boolean = false) {
        sincronizar(context)
        val am = context.getSystemService(AudioManager::class.java)
        val maximo = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val volumen = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val nivel = nivelActual(volumen, maximo, _extra.value)
        if (esperaASoltar(nivel, sube, mantenido)) return
        val nuevo = siguiente(nivel, sube, true)
        fijar(context, nuevo, trasPulsar(volumen, maximo, nuevo, sube))
    }

    /** Pone el volumen en [pedido] (0 a 300), también cuando se arrastra la barra con el dedo. */
    fun fijar(context: Context, pedido: Int, enTelefono: Int? = null) {
        val am = context.getSystemService(AudioManager::class.java)
        val maximo = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val aceptado = Settings.volumenAvisoAceptado.value
        val nivel = pedido.coerceIn(0, if (aceptado && puedeAmplificar) MAXIMO_EXTRA else 100)
        if (pedido > 100 && !aceptado && puedeAmplificar) _pideAviso.value = true
        val pedidoAlTelefono = enTelefono ?: volumenDeTelefono(nivel, maximo)
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, pedidoAlTelefono, 0) }
        // Con audífonos algunos teléfonos no dejan pasar de un volumen seguro sin que la persona lo confirme en la barra de Android.
        if (am.getStreamVolume(AudioManager.STREAM_MUSIC) < pedidoAlTelefono) runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, pedidoAlTelefono, AudioManager.FLAG_SHOW_UI) }
        val real = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        _extra.value = if (real >= maximo) maxOf(100, nivel) else 100
        _nivel.value = if (real == volumenDeTelefono(nivel, maximo)) nivel else nivelActual(real, maximo, _extra.value)
        _aviso.value = _aviso.value + 1
    }
}
