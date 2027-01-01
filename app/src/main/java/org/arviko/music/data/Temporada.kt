package org.arviko.music.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.arviko.music.acerca.Enlaces
import org.arviko.music.acerca.Web
import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Los días del año en que se puede conseguir algo, los dos incluidos. Vuelve cada año y puede cruzar el fin de año. */
class Temporada(mesDesde: Int, diaDesde: Int, mesHasta: Int, diaHasta: Int) {
    private val desde = MonthDay.of(mesDesde, diaDesde)
    private val hasta = MonthDay.of(mesHasta, diaHasta)

    fun abierta(dia: LocalDate): Boolean = MonthDay.from(dia).let { if (desde <= hasta) it in desde..hasta else it >= desde || it <= hasta }

    /** Días que faltan para el último; 0 es hoy. */
    fun quedan(dia: LocalDate): Int = hasta.atYear(dia.year).let { if (it < dia) hasta.atYear(dia.year + 1) else it }.let { ChronoUnit.DAYS.between(dia, it).toInt() }

    fun faltan(dia: LocalDate): Int = if (abierta(dia)) 0 else desde.atYear(dia.year).let { if (it < dia) desde.atYear(dia.year + 1) else it }.let { ChronoUnit.DAYS.between(dia, it).toInt() }

    fun aviso(dia: LocalDate): String = if (!abierta(dia)) "Vuelve el ${texto(desde)}" else when (val q = quedan(dia)) { 0 -> "Hoy es el último día"; 1 -> "Queda 1 día"; else -> "Quedan $q días" }

    val fechas: String get() = if (desde.month == hasta.month) "Del ${desde.dayOfMonth} al ${texto(hasta)}" else "Del ${texto(desde)} al ${texto(hasta)}"

    private fun texto(d: MonthDay) = "${d.dayOfMonth} de ${MESES[d.monthValue - 1]}"

    private companion object { val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre") }
}

val LA_HABANA: ZoneId = ZoneId.of("America/Havana")

/** El día que es en La Habana según el reloj del teléfono. Solo para enseñarlo: para cobrar se usa [FechaDeInternet]. */
fun hoySegunElTelefono(): LocalDate = LocalDate.now(LA_HABANA)

/** La fecha que da la web de ARVIKO, para que adelantar el reloj del teléfono no sirva. */
object FechaDeInternet {
    suspend fun hoy(): LocalDate? = withContext(Dispatchers.IO) {
        runCatching { Web.pedir(Enlaces.WEB + "music/version.json", 0, soloCabecera = true) }.getOrNull()?.let { diaDe(it.http, it.fecha) }
    }

    internal fun diaDe(http: Int, fechaMs: Long): LocalDate? = if (http in 200..299 && fechaMs > 0) Instant.ofEpochMilli(fechaMs).atZone(LA_HABANA).toLocalDate() else null
}
