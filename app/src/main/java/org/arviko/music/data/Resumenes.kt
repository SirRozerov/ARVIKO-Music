package org.arviko.music.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
private val DIAS = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
private const val LETRAS_DE_DIAS = "LMXJVSD"
private const val LETRAS_DE_MESES = "EFMAMJJASOND"

/** Con menos, el resumen sería una sola canción repetida en todas las imágenes. */
private const val MINIMO_DE_REPRODUCCIONES = 3
private const val MESES_PARA_UN_ANIO = 2
// Antes de la 0.6.6 algunas reproducciones se guardaron sin fecha y parecen de 1970.
private const val FECHA_CREIBLE = 1_000_000_000_000L

private fun String.conMayuscula() = replaceFirstChar { it.uppercase() }

/** Una semana de lunes a domingo, un mes o un año del calendario, desde [inicio]. */
data class Lapso(val periodo: Periodo, val inicio: LocalDate) {
    /** El primer día que ya no es suyo: ese día sale el resumen. */
    val sale: LocalDate get() = when (periodo) { Periodo.Semana -> inicio.plusWeeks(1); Periodo.Mes -> inicio.plusMonths(1); Periodo.Anio -> inicio.plusYears(1) }
    val anterior: Lapso get() = when (periodo) { Periodo.Semana -> copy(inicio = inicio.minusWeeks(1)); Periodo.Mes -> copy(inicio = inicio.minusMonths(1)); Periodo.Anio -> copy(inicio = inicio.minusYears(1)) }
    val clave: String get() = "${periodo.name}-$inicio"
    val titulo: String get() = when (periodo) { Periodo.Semana -> "Tu semana"; Periodo.Mes -> "Tu ${MESES[inicio.monthValue - 1]}"; Periodo.Anio -> "Tu ${inicio.year}" }
    val delPeriodo: String get() = when (periodo) { Periodo.Semana -> "de la semana"; Periodo.Mes -> "del mes"; Periodo.Anio -> "del año" }

    /** En los meses y semanas de otros años se dice también el año. */
    fun enLista(hoy: LocalDate): String {
        val ultimo = sale.minusDays(1)
        val anio = if (ultimo.year == hoy.year) "" else " de ${ultimo.year}"
        return when (periodo) {
            Periodo.Anio -> "${inicio.year}"
            Periodo.Mes -> MESES[inicio.monthValue - 1].conMayuscula() + anio
            Periodo.Semana -> if (inicio.month == ultimo.month) "Del ${inicio.dayOfMonth} al ${ultimo.dayOfMonth} de ${MESES[ultimo.monthValue - 1]}$anio"
                else "Del ${inicio.dayOfMonth} de ${MESES[inicio.monthValue - 1]} al ${ultimo.dayOfMonth} de ${MESES[ultimo.monthValue - 1]}$anio"
        }
    }

    fun cuandoSale(): String = if (periodo == Periodo.Semana) "Sale el lunes" else "Sale completo el 1 de ${MESES[sale.monthValue - 1]}"

    companion object {
        fun de(periodo: Periodo, dia: LocalDate) = Lapso(periodo, when (periodo) {
            Periodo.Semana -> dia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            Periodo.Mes -> dia.withDayOfMonth(1)
            Periodo.Anio -> dia.withDayOfYear(1)
        })
    }
}

/** [enTelefono] es falso si la canción ya se borró: se sabe su nombre, pero no se puede poner ni tiene portada. */
data class CancionOida(val song: Song, val veces: Int, val enTelefono: Boolean)
data class ArtistaOido(val nombre: String, val veces: Int, val minutos: Long, val masPuesta: Song)
data class Barra(val letra: String, val ms: Long)

data class Recuento(
    val lapso: Lapso,
    val reproducciones: Int,
    val minutos: Long,
    val canciones: List<CancionOida>,
    val artistas: List<ArtistaOido>,
    val barras: List<Barra>,
    val horaFavorita: Int?,
    val diasConMusica: Int,
    val racha: Int,
) {
    val mejorBarra: Int? get() = barras.indices.maxByOrNull { barras[it].ms }?.takeIf { barras[it].ms > 0 }

    fun fraseDelMejor(): String? = mejorBarra?.let { i ->
        when (lapso.periodo) {
            Periodo.Semana -> "El ${DIAS[i]} fue tu día con más música"
            Periodo.Mes -> "El día ${i + 1} fue el que más música pusiste"
            Periodo.Anio -> "${MESES[i].conMayuscula()} fue tu mes con más música"
        }
    }
}

/** Lo que va de la semana que todavía no ha salido. */
data class SemanaEnCurso(val lapso: Lapso, val minutos: Long, val dias: List<Boolean>)

data class Resumenes(
    val hoy: LocalDate,
    /** El último resumen completo de cada clase, de la semana al año. */
    val recientes: List<Recuento>,
    /** Todos los completos, del más nuevo al más viejo. */
    val completos: List<Recuento>,
    val semana: SemanaEnCurso,
    /** El mes y el año que corren, si ya tienen música. */
    val enCurso: List<Recuento>,
) {
    fun de(lapso: Lapso): Recuento? = completos.firstOrNull { it.lapso == lapso } ?: enCurso.firstOrNull { it.lapso == lapso }
}

private const val PRIMER_ID_DE_BORRADA = 1L shl 48

internal fun claveDeBorrada(titulo: String, artista: String) = nombreLimpio(titulo).ifEmpty { titulo.trim().lowercase() } + "\n" + nombreLimpio(artista).ifEmpty { artista.trim().lowercase() }

/** Un número fijo para una canción que no está en el teléfono, lejos de los de Android y de los que usan las canciones sin guardar. */
internal fun idDeBorrada(titulo: String, artista: String): Long =
    -(PRIMER_ID_DE_BORRADA + (claveDeBorrada(titulo, artista).fold(7L) { h, c -> h * 31 + c.code } and 0xFFFFFFFFFFL))

/**
 * Busca de qué canción es cada reproducción. [ocultas] y los demás audios de [enTelefono] que la biblioteca no enseña (notas de voz, sonidos cortos) no cuentan;
 * una que ya no está en el teléfono cuenta por su nombre, y si volvió con otro número se junta con la de ahora.
 */
private class Identificador(private val songs: Map<Long, Song>, ocultas: List<Song>, private val enTelefono: Set<Long>) {
    private val noCuentan = ocultas.mapTo(HashSet()) { it.id }
    private val nombresOcultos = ocultas.mapTo(HashSet()) { claveDeBorrada(it.title, it.artist) }
    private val porNombre by lazy { songs.values.associateBy { claveDeBorrada(it.title, it.artist) } }
    private val borradas = HashMap<Pair<String, String>, Song?>()

    fun cancion(p: Play): Song? = songs[p.songId]
        ?: if (p.titulo.isBlank() || p.songId in noCuentan || p.songId in enTelefono) null else borradas.getOrPut(p.titulo to p.artista) { porSuNombre(p.titulo, p.artista) }

    private fun porSuNombre(titulo: String, artista: String): Song? {
        val clave = claveDeBorrada(titulo, artista)
        return if (clave in nombresOcultos) null else porNombre[clave] ?: Song(idDeBorrada(titulo, artista), titulo, artista, "", 0, 0)
    }
}

private class Oida(val dia: LocalDate, val hora: Int, val song: Song, val ms: Long)

fun calcularResumenes(plays: List<Play>, songs: Map<Long, Song>, ocultas: List<Song>, enTelefono: Set<Long>, hoy: LocalDate, zona: ZoneId = ZoneId.systemDefault()): Resumenes {
    val quien = Identificador(songs, ocultas, enTelefono)
    val oidas = plays.mapNotNull { p ->
        if (p.playedAt < FECHA_CREIBLE) return@mapNotNull null
        val s = quien.cancion(p) ?: return@mapNotNull null
        val cuando = Instant.ofEpochMilli(p.playedAt).atZone(zona)
        Oida(cuando.toLocalDate(), cuando.hour, s, if (p.listenedMs >= 0) p.listenedMs else s.durationMs)
    }.filter { it.dia <= hoy }
    val porLapso = Periodo.entries.associateWith { periodo -> oidas.groupBy { Lapso.de(periodo, it.dia) } }
    val completos = porLapso.values.flatMap { it.entries }.filter { (l, suyas) -> l.sale <= hoy && bastan(l, suyas) }
        .map { (l, suyas) -> recontar(l, suyas, songs) }.sortedWith(compareByDescending<Recuento> { it.lapso.inicio }.thenBy { it.lapso.periodo })
    val recientes = Periodo.entries.mapNotNull { p -> val ultimo = Lapso.de(p, hoy).anterior; completos.firstOrNull { it.lapso == ultimo } }
    val enCurso = listOf(Periodo.Mes, Periodo.Anio).mapNotNull { p -> val l = Lapso.de(p, hoy); porLapso.getValue(p)[l]?.let { recontar(l, it, songs) } }
    val semana = Lapso.de(Periodo.Semana, hoy)
    val deEsta = porLapso.getValue(Periodo.Semana)[semana].orEmpty()
    val dias = deEsta.mapTo(HashSet()) { it.dia }
    return Resumenes(hoy, recientes, completos, SemanaEnCurso(semana, deEsta.sumOf { it.ms } / 60_000, List(7) { semana.inicio.plusDays(it.toLong()) in dias }), enCurso)
}

/** Un año con música de un solo mes diría lo mismo que ese mes. */
private fun bastan(l: Lapso, suyas: List<Oida>) = suyas.size >= MINIMO_DE_REPRODUCCIONES &&
    (l.periodo != Periodo.Anio || suyas.mapTo(HashSet()) { it.dia.monthValue }.size >= MESES_PARA_UN_ANIO)

private fun recontar(lapso: Lapso, oidas: List<Oida>, songs: Map<Long, Song>): Recuento {
    val canciones = oidas.groupBy { it.song.id }.values
        .sortedWith(compareByDescending<List<Oida>> { it.size }.thenByDescending { l -> l.sumOf { it.ms } })
        .map { CancionOida(it[0].song, it.size, it[0].song.id in songs) }
    val deArtista = oidas.groupBy { claveDeArtista(it.song.artist) }
    val veces = canciones.associate { it.song.id to it.veces }
    val artistas = artistasDe(oidas.map { it.song }).filterNot { it.clave.isBlank() || it.clave == "artista desconocido" || it.clave == "<unknown>" }
        .map { a -> ArtistaOido(a.nombre, a.canciones.size, deArtista.getValue(a.clave).sumOf { it.ms } / 60_000, a.canciones.maxBy { veces.getValue(it.id) }) }
        .sortedWith(compareByDescending<ArtistaOido> { it.veces }.thenByDescending { it.minutos })
    val dias = oidas.mapTo(HashSet()) { it.dia }
    return Recuento(
        lapso, oidas.size, oidas.sumOf { it.ms } / 60_000, canciones.take(5), artistas.take(5), barrasDe(lapso, oidas),
        oidas.groupingBy { it.hora }.eachCount().maxByOrNull { it.value }?.key, dias.size, mejorRacha(dias).toInt(),
    )
}

private fun barrasDe(lapso: Lapso, oidas: List<Oida>): List<Barra> {
    fun sitio(d: LocalDate) = if (lapso.periodo == Periodo.Anio) d.monthValue - 1 else ChronoUnit.DAYS.between(lapso.inicio, d).toInt()
    val ms = oidas.groupingBy { sitio(it.dia) }.fold(0L) { suma, o -> suma + o.ms }
    return when (lapso.periodo) {
        Periodo.Semana -> LETRAS_DE_DIAS.map { "$it" }
        Periodo.Mes -> List(lapso.inicio.lengthOfMonth()) { if (it % 7 == 0) "${it + 1}" else "" }
        Periodo.Anio -> LETRAS_DE_MESES.map { "$it" }
    }.mapIndexed { i, letra -> Barra(letra, ms[i] ?: 0) }
}

/** «Casi 7 horas con música»: cuánto es ese tiempo, dicho como lo diría una persona. Con menos de una hora no dice nada. */
fun tiempoDicho(minutos: Long): String? {
    val (cuanto, una, varias) = when {
        minutos >= 24 * 60 -> Triple(minutos / (24 * 60.0), "un día entero", "días enteros")
        minutos >= 60 -> Triple(minutos / 60.0, "una hora", "horas")
        else -> return null
    }
    val enteros = cuanto.toLong(); val sobra = cuanto - enteros
    fun dicho(n: Long) = if (n == 1L) una else "$n $varias"
    return when {
        sobra >= 0.6 -> "Casi ${dicho(enteros + 1)} con música"
        sobra >= 0.04 -> "Más de ${dicho(enteros)} con música"
        else -> dicho(enteros).conMayuscula() + " con música"
    }
}
