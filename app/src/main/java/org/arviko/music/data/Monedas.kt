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

/**
 * [compras] guarda lo que costó cada cosa el día que se canjeó: si un precio cambia, el saldo de nadie se mueve.
 * [regalado] son monedas de códigos de regalo para una persona; va aparte para que no cuenten como minutos escuchados.
 * [generales] son los códigos para todos ya canjeados, con sus monedas. Van en la copia: así no se cobran otra vez al reinstalar y restaurar.
 */
data class Cuenta(val ganadoMs: Long = 0, val compras: Map<String, Int> = emptyMap(), val dia: Long = 0, val alEmpezarElDiaMs: Long = 0, val regalado: Int = 0, val generales: Map<String, Int> = emptyMap()) {
    private val regalos get() = regalado + generales.values.sum()
    val saldo: Int get() = (ganadoMs / MONEDA_MS + regalos - compras.values.sum()).coerceAtLeast(0).toInt()
    fun tiene(p: Premio) = p.clave in compras

    fun hoy(dia: Long): Int = if (dia == this.dia) (ganadoMs / MONEDA_MS - alEmpezarElDiaMs / MONEDA_MS).toInt() else 0

    fun sumar(ms: Long, dia: Long): Cuenta =
        if (dia == this.dia) copy(ganadoMs = ganadoMs + ms) else copy(ganadoMs = ganadoMs + ms, dia = dia, alEmpezarElDiaMs = ganadoMs)

    /** La cuenta con el premio ya entregado y cobrado, o vacío si no alcanza. Lo que ya es suyo no se vuelve a cobrar. */
    fun canjear(p: Premio): Cuenta? = if (tiene(p)) this else if (saldo < p.precio) null else copy(compras = compras + (p.clave to p.precio))

    /** Junta esta cuenta con la de una copia. Lo ganado y lo regalado no se suman, se queda el mayor: restaurar la misma copia diez veces da lo mismo que una. */
    fun juntarCon(otra: Cuenta): Cuenta {
        val todas = otra.compras + compras
        val conRegalos = copy(regalado = maxOf(regalado, otra.regalado), generales = otra.generales + generales)
        val ganado = maxOf(ganadoMs, otra.ganadoMs, (todas.values.sum() - conRegalos.regalos) * MONEDA_MS)
        return conRegalos.copy(ganadoMs = ganado, compras = todas, alEmpezarElDiaMs = alEmpezarElDiaMs + (ganado - ganadoMs))
    }

    fun aJson(): JSONObject = JSONObject().put("ganadoMs", ganadoMs).put("compras", JSONObject(compras)).put("regalado", regalado).put("generales", JSONObject(generales))

    companion object {
        fun deJson(o: JSONObject): Cuenta {
            val c = o.optJSONObject("compras") ?: JSONObject()
            val compras = c.keys().asSequence().filter { it.substringBefore('.') in FAMILIAS }.associateWith { c.optInt(it).coerceIn(0, 100_000) }
            val g = o.optJSONObject("generales") ?: JSONObject()
            val generales = g.keys().asSequence().filter(ID_DE_REGALO::matches).associateWith { g.optInt(it).coerceIn(0, MAX_MONEDAS_PARA_TODOS) }
            return Cuenta(o.optLong("ganadoMs").coerceIn(0, 100L * 365 * 24 * 60 * MONEDA_MS), compras, regalado = o.optInt("regalado").coerceIn(0, 10_000_000), generales = generales)
        }
    }
}

private val ID_DE_REGALO = Regex("[0-9a-f]{16}")

/** Con qué empieza la clave de cada clase de premio. Una que falte aquí se perdería al abrir la app y al restaurar una copia. */
private val FAMILIAS = setOf("aspecto", "icono", "letra", "onda", "accesorio")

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

data class Prueba(val premio: Premio, val hasta: Long) { val aspecto get() = premio as? Aspecto }

object Monedas {
    const val CADA_MS = 3_000L
    private const val PRUEBA_MS = 60_000L
    private const val GUARDAR_CADA_MS = 15_000L
    private const val NUMERO = "numero"
    private const val USADOS = "regalosUsados"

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
    private val _letra = MutableStateFlow<LetraApp?>(null)
    val letra: StateFlow<LetraApp?> = _letra
    val letraALaVista = combine(_letra, _prueba) { mia, p -> p?.premio as? LetraApp ?: mia }.distinctUntilChanged()
    private val _onda = MutableStateFlow<OndaApp?>(null)
    val onda: StateFlow<OndaApp?> = _onda
    val ondaALaVista = combine(_onda, _prueba) { mia, p -> p?.premio as? OndaApp ?: mia }.distinctUntilChanged()
    private val _accesorios = MutableStateFlow<Set<Accesorio>>(emptySet())
    /** Uno en cada sitio como mucho. */
    val accesorios: StateFlow<Set<Accesorio>> = _accesorios
    val accesoriosALaVista = combine(_accesorios, _prueba) { mios, p -> (p?.premio as? Accesorio)?.let { mios.con(it) } ?: mios }.distinctUntilChanged()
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
        _letra.value = LetraApp.entries.firstOrNull { it.name == prefs.getString("letra", null) && _cuenta.value.tiene(it) }
        _onda.value = OndaApp.entries.firstOrNull { it.name == prefs.getString("onda", null) && _cuenta.value.tiene(it) }
        _accesorios.value = prefs.getString("accesorios", null).orEmpty().split(',').mapNotNull { n -> Accesorio.entries.firstOrNull { it.name == n && _cuenta.value.tiene(it) } }.distinctBy { it.sitio }.toSet()
        _icono.value = IconoApp.entries.firstOrNull { it.name == prefs.getString("icono", null) && _cuenta.value.tiene(it) }
    }

    private fun Set<Accesorio>.con(a: Accesorio) = filterTo(LinkedHashSet<Accesorio>()) { it.sitio != a.sitio } + a

    /** Todas las que ha dado la música desde el primer día, gastadas o no. */
    fun ganadas(): Long = _cuenta.value.ganadoMs / MONEDA_MS

    private fun hoy() = LocalDate.now().toEpochDay()

    /** Todo va en una sola escritura: o quedan guardados el cobro y la entrega, o ninguno de los dos. */
    private fun guardar(c: Cuenta, ya: Boolean, usados: Set<String>? = null): Boolean {
        val e = prefs.edit().putString("cuenta", c.aJson().toString()).putLong("dia", c.dia).putLong("alEmpezarElDiaMs", c.alEmpezarElDiaMs)
        if (usados != null) e.putStringSet(USADOS, usados)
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

    /** Verdadero si el premio ya es suyo al terminar. Lo de temporada solo se da en sus días, y [hoy] tiene que venir de [FechaDeInternet]. */
    @Synchronized fun canjear(p: Premio, hoy: LocalDate? = null): Boolean {
        val antes = _cuenta.value
        if (antes.tiene(p)) return true
        (p as? Aspecto)?.temporada?.let { if (hoy == null || !it.abierta(hoy)) return false }
        val despues = antes.canjear(p) ?: return false
        if (!guardar(despues, ya = true)) { guardar(antes, ya = false); return false }
        _cuenta.value = despues
        return true
    }

    /** El de este teléfono. Ni él ni los regalos personales usados van en la copia de seguridad: con otro teléfono sale otro número y los códigos viejos ya no sirven. */
    @Synchronized fun miNumero(): String =
        prefs.getString(NUMERO, null)?.takeIf(NumeroPropio::estaBien) ?: NumeroPropio.nuevo().also { prefs.edit().putString(NUMERO, it).commit() }

    /** Las monedas y la marca de usado van en la misma escritura: ni dos toques ni un cierre a la mitad lo cobran dos veces o lo pierden. */
    @Synchronized fun canjearRegalo(texto: String): Canje = canjearRegalo(texto, Regalos.LLAVE, LocalDate.now())

    @Synchronized internal fun canjearRegalo(texto: String, llave: java.security.PublicKey, hoy: LocalDate): Canje {
        val r = Regalos.abrir(Regalos.buscar(texto) ?: return Canje.Incompleto, llave) ?: return Canje.NoVale
        val antes = _cuenta.value
        if (r.numero == null) {
            if (r.id in antes.generales) return Canje.Usado
            // Un día de margen: donde vive quien lo recibe puede ser todavía el día de antes.
            if (hoy < r.desde.minusDays(1)) return Canje.FechaMala
            if (hoy > r.hasta) return Canje.Vencido(r.hasta)
            return entregar(antes, antes.copy(generales = antes.generales + (r.id to r.monedas)), r.monedas)
        }
        if (r.numero != miNumero()) return Canje.OtroNumero
        val usados = prefs.getStringSet(USADOS, null).orEmpty().toSet()
        if (r.id in usados) return Canje.Usado
        return entregar(antes, antes.copy(regalado = antes.regalado + r.monedas), r.monedas, usados, usados + r.id)
    }

    private fun entregar(antes: Cuenta, despues: Cuenta, monedas: Int, usadosAntes: Set<String>? = null, usados: Set<String>? = null): Canje {
        if (!guardar(despues, ya = true, usados = usados)) { guardar(antes, ya = false, usados = usadosAntes); return Canje.SinGuardar }
        _cuenta.value = despues
        return Canje.Hecho(monedas)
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

    /** Vacío vuelve a la letra de siempre. */
    @Synchronized fun ponerLetra(l: LetraApp?) {
        if (l != null && !_cuenta.value.tiene(l)) return
        dejarDeProbar(); _letra.value = l
        prefs.edit().putString("letra", l?.name).apply()
    }

    /** Vacío vuelve a la onda del aspecto. */
    @Synchronized fun ponerOnda(o: OndaApp?) {
        if (o != null && !_cuenta.value.tiene(o)) return
        dejarDeProbar(); _onda.value = o
        prefs.edit().putString("onda", o?.name).apply()
    }

    /** Ponerse uno quita el que hubiera en ese mismo sitio. */
    @Synchronized fun ponerAccesorio(a: Accesorio, puesto: Boolean) {
        if (puesto && !_cuenta.value.tiene(a)) return
        dejarDeProbar()
        _accesorios.value = if (puesto) _accesorios.value.con(a) else _accesorios.value - a
        guardarAccesorios()
    }

    @Synchronized fun quitarAccesorios() { dejarDeProbar(); _accesorios.value = emptySet(); guardarAccesorios() }

    private fun guardarAccesorios() = prefs.edit().putString("accesorios", _accesorios.value.joinToString(",") { it.name }).apply()

    @Synchronized fun anotarIcono(i: IconoApp?) {
        if (i != null && !_cuenta.value.tiene(i)) return
        _icono.value = i
        prefs.edit().putString("icono", i?.name).apply()
    }

    /** La prueba no se guarda: si la app se cierra a la mitad, al volver está el aspecto de antes. */
    @Synchronized fun probar(a: Premio) {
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
