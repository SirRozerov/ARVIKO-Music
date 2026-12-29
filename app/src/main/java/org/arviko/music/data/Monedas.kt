package org.arviko.music.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate

const val MONEDA_MS = 60_000L

/** [compras] guarda lo que costó cada cosa el día que se canjeó: si un precio cambia, el saldo de nadie se mueve. */
data class Cuenta(val ganadoMs: Long = 0, val compras: Map<String, Int> = emptyMap(), val dia: Long = 0, val alEmpezarElDiaMs: Long = 0) {
    val saldo: Int get() = (ganadoMs / MONEDA_MS - compras.values.sum()).coerceAtLeast(0).toInt()
    fun tiene(p: Premio) = p.clave in compras

    fun hoy(dia: Long): Int = if (dia == this.dia) (ganadoMs / MONEDA_MS - alEmpezarElDiaMs / MONEDA_MS).toInt() else 0

    fun sumar(ms: Long, dia: Long): Cuenta =
        if (dia == this.dia) copy(ganadoMs = ganadoMs + ms) else copy(ganadoMs = ganadoMs + ms, dia = dia, alEmpezarElDiaMs = ganadoMs)

    /** La cuenta con el premio ya entregado y cobrado, o vacío si no alcanza. Lo que ya es suyo no se vuelve a cobrar. */
    fun canjear(p: Premio): Cuenta? = if (tiene(p)) this else if (saldo < p.precio) null else copy(compras = compras + (p.clave to p.precio))

    /** Junta esta cuenta con la de una copia. Lo ganado no se suma, se queda el mayor: restaurar la misma copia diez veces da lo mismo que una. */
    fun juntarCon(otra: Cuenta): Cuenta {
        val todas = otra.compras + compras
        val ganado = maxOf(ganadoMs, otra.ganadoMs, todas.values.sum() * MONEDA_MS)
        return copy(ganadoMs = ganado, compras = todas, alEmpezarElDiaMs = alEmpezarElDiaMs + (ganado - ganadoMs))
    }

    fun aJson(): JSONObject = JSONObject().put("ganadoMs", ganadoMs).put("compras", JSONObject(compras))

    companion object {
        fun deJson(o: JSONObject): Cuenta {
            val c = o.optJSONObject("compras") ?: JSONObject()
            val compras = c.keys().asSequence().filter { it.startsWith("aspecto.") || it.startsWith("icono.") }.associateWith { c.optInt(it).coerceIn(0, 100_000) }
            return Cuenta(o.optLong("ganadoMs").coerceIn(0, 100L * 365 * 24 * 60 * MONEDA_MS), compras)
        }
    }
}

enum class Oido { Parado, SinVolumen, EnSilencio, Suena }

/** Solo gana lo que de verdad se oye: con el volumen de salida en cero, en pausa o con un tramo mudo, no. */
fun comoSeOye(toca: Boolean, volumenDelTelefono: Int, silenciado: Boolean, volumenDeLaApp: Float, haySenal: Boolean): Oido = when {
    !toca -> Oido.Parado
    silenciado || volumenDelTelefono <= 0 -> Oido.SinVolumen
    // Al reanudar y entre canciones la app sube el sonido desde cero: ahí no hay que pedirle a nadie que suba el volumen.
    volumenDeLaApp < 0.001f || !haySenal -> Oido.EnSilencio
    else -> Oido.Suena
}

/** Cuenta el tiempo con el reloj que no salta, para que cambiar la hora del teléfono no regale nada. Música y video a la vez cuentan una sola vez. */
class Medidor(private val sumar: (Long) -> Unit) {
    private val suenan = HashSet<String>()
    private var desde = 0L

    @Synchronized fun cambio(fuente: String, suena: Boolean, ahora: Long) {
        // Se mira cada pocos segundos: un hueco mayor es que el teléfono estuvo dormido, y ahí no sonó nada.
        if (suenan.isNotEmpty()) sumar((ahora - desde).coerceIn(0, HUECO_MAXIMO_MS))
        if (suena) suenan += fuente else suenan -= fuente
        desde = ahora
    }

    companion object { const val HUECO_MAXIMO_MS = 10_000L }
}

data class Prueba(val aspecto: Aspecto, val hasta: Long)

object Monedas {
    const val CADA_MS = 3_000L
    private const val PRUEBA_MS = 60_000L
    private const val GUARDAR_CADA_MS = 15_000L

    private lateinit var prefs: SharedPreferences
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _cuenta = MutableStateFlow(Cuenta())
    val cuenta: StateFlow<Cuenta> = _cuenta
    val saldo = _cuenta.map { it.saldo }.distinctUntilChanged()
    val ganadasHoy = _cuenta.map { it.hoy(hoy()) }.distinctUntilChanged()
    private val _aspecto = MutableStateFlow<Aspecto?>(null)
    /** El que la persona tiene puesto y es suyo. Lo que se comparte usa este, nunca uno en prueba. */
    val aspecto: StateFlow<Aspecto?> = _aspecto
    private val _prueba = MutableStateFlow<Prueba?>(null)
    val prueba: StateFlow<Prueba?> = _prueba
    val aspectoALaVista = combine(_aspecto, _prueba) { mio, p -> p?.aspecto ?: mio }
    private val _icono = MutableStateFlow<IconoApp?>(null)
    val icono: StateFlow<IconoApp?> = _icono
    private val _sinVolumen = MutableStateFlow(false)
    /** Hay música o video en marcha pero el volumen está en cero. */
    val sinVolumen: StateFlow<Boolean> = _sinVolumen

    private val oidos = HashMap<String, Oido>()
    private val medidor = Medidor(::sumar)
    private var sinGuardarMs = 0L
    private var finDePrueba: Job? = null

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.getSharedPreferences("monedas", Context.MODE_PRIVATE)
        val guardada = runCatching { Cuenta.deJson(JSONObject(prefs.getString("cuenta", null) ?: "{}")) }.getOrDefault(Cuenta())
        _cuenta.value = guardada.copy(dia = prefs.getLong("dia", 0), alEmpezarElDiaMs = prefs.getLong("alEmpezarElDiaMs", 0))
        _aspecto.value = Aspecto.entries.firstOrNull { it.name == prefs.getString("aspecto", null) && _cuenta.value.tiene(it) }
        _icono.value = IconoApp.entries.firstOrNull { it.name == prefs.getString("icono", null) && _cuenta.value.tiene(it) }
    }

    private fun hoy() = LocalDate.now().toEpochDay()

    /** Todo va en una sola escritura: o quedan guardados el cobro y la entrega, o ninguno de los dos. */
    private fun guardar(c: Cuenta, ya: Boolean): Boolean {
        val e = prefs.edit().putString("cuenta", c.aJson().toString()).putLong("dia", c.dia).putLong("alEmpezarElDiaMs", c.alEmpezarElDiaMs)
        sinGuardarMs = 0
        return if (ya) e.commit() else { e.apply(); true }
    }

    @Synchronized private fun sumar(ms: Long) {
        if (ms <= 0) return
        val c = _cuenta.value.sumar(ms, hoy())
        _cuenta.value = c
        sinGuardarMs += ms
        if (sinGuardarMs >= GUARDAR_CADA_MS) guardar(c, ya = false)
    }

    /** La música y el video avisan aquí de cómo se oyen, cada [CADA_MS] y en cuanto algo cambia. */
    fun seOye(fuente: String, como: Oido, ahora: Long = SystemClock.elapsedRealtime()) {
        medidor.cambio(fuente, como == Oido.Suena, ahora)
        synchronized(this) {
            oidos[fuente] = como
            _sinVolumen.value = Oido.SinVolumen in oidos.values && Oido.Suena !in oidos.values
            if (como != Oido.Suena && sinGuardarMs > 0) guardar(_cuenta.value, ya = false)
        }
    }

    /** Verdadero si el premio ya es suyo al terminar. */
    @Synchronized fun canjear(p: Premio): Boolean {
        val antes = _cuenta.value
        if (antes.tiene(p)) return true
        val despues = antes.canjear(p) ?: return false
        if (!guardar(despues, ya = true)) { guardar(antes, ya = false); return false }
        _cuenta.value = despues
        return true
    }

    @Synchronized fun restaurar(deLaCopia: Cuenta) {
        val c = _cuenta.value.juntarCon(deLaCopia)
        if (guardar(c, ya = true)) _cuenta.value = c
    }

    /** Vacío vuelve al aspecto de siempre. */
    @Synchronized fun ponerAspecto(a: Aspecto?) {
        if (a != null && !_cuenta.value.tiene(a)) return
        dejarDeProbar()
        _aspecto.value = a
        prefs.edit().putString("aspecto", a?.name).apply()
    }

    @Synchronized fun anotarIcono(i: IconoApp?) {
        if (i != null && !_cuenta.value.tiene(i)) return
        _icono.value = i
        prefs.edit().putString("icono", i?.name).apply()
    }

    /** La prueba no se guarda: si la app se cierra a la mitad, al volver está el aspecto de antes. */
    @Synchronized fun probar(a: Aspecto) {
        finDePrueba?.cancel()
        val p = Prueba(a, SystemClock.elapsedRealtime() + PRUEBA_MS)
        _prueba.value = p
        finDePrueba = ambito.launch {
            // El teléfono puede dormirse a mitad de la espera: se mira el reloj, no se confía en la espera.
            while (SystemClock.elapsedRealtime() < p.hasta) delay((p.hasta - SystemClock.elapsedRealtime()).coerceIn(1, 1_000))
            _prueba.compareAndSet(p, null)
        }
    }

    @Synchronized fun dejarDeProbar() { finDePrueba?.cancel(); _prueba.value = null }
}
