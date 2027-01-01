package org.arviko.music.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class LineaAMano(val texto: String, val ms: Long? = null) {
    val seCanta: Boolean get() = Letras.tieneVoz(texto) && !TITULO_DE_PARTE.matches(texto.trim())
}

private val TITULO_DE_PARTE = Regex("""\[[^]]*]""")
private val DATO_DEL_ARCHIVO = Regex("""^\s*\[(ar|ti|al|au|by|re|ve|la|tool|length|offset|id)\s*:.*]\s*$""", RegexOption.IGNORE_CASE)
private val MARCA_DE_PALABRA = Regex("""<\d{1,4}:\d{1,2}(?:[.:]\d{1,3})?>""")

internal fun sinMarcasDePalabra(texto: String) = texto.replace(MARCA_DE_PALABRA, "")

private const val HUECO_MS = 10L
private const val PARA_RETOMAR_MS = 3_000L

/** Una letra a la que se le van poniendo los tiempos. [hechas] son las líneas marcadas por la persona, en orden: las que ya venían con tiempo no se deshacen. */
data class LetraAMano(val lineas: List<LineaAMano>, val hechas: List<Int> = emptyList()) {
    val siguiente: Int? get() = lineas.indices.firstOrNull { lineas[it].ms == null && lineas[it].seCanta }
    val completa: Boolean get() = siguiente == null && cuantas > 0
    val conMarcas: Boolean get() = lineas.any { it.ms != null }
    val cuantas: Int get() = lineas.count { it.seCanta }
    val marcadas: Int get() = lineas.count { it.seCanta && it.ms != null }
    val numero: Int get() = siguiente?.let { s -> lineas.take(s + 1).count { it.seCanta } } ?: cuantas
    val vacia: Boolean get() = lineas.all { it.texto.isBlank() }
    val texto: String get() = lineas.joinToString("\n") { it.texto }

    fun marcar(ms: Long): LetraAMano = siguiente?.let { i -> LetraAMano(conTiempo(i, ms), hechas + i) } ?: this

    /** Sin la última marca, y a dónde retroceder para volver a oír esa línea. */
    fun deshacer(): Pair<LetraAMano, Long>? {
        val i = hechas.lastOrNull() ?: return null
        return LetraAMano(lineas.con(i, null), hechas.dropLast(1)) to paraOir(i)
    }

    fun mover(i: Int, cuanto: Long): LetraAMano = lineas[i].ms?.let { copy(lineas = conTiempo(i, it + cuanto)) } ?: this
    fun marcarDeNuevo(i: Int, ms: Long): LetraAMano = copy(lineas = conTiempo(i, ms))
    fun paraOir(i: Int): Long = ((lineas[i].ms ?: 0) - PARA_RETOMAR_MS).coerceAtLeast(0)

    /** Desde dónde seguir una letra a medias. */
    fun paraSeguir(): Long = lineas.take(siguiente ?: lineas.size).lastOrNull { it.ms != null }?.let { (it.ms!! - PARA_RETOMAR_MS).coerceAtLeast(0) } ?: 0

    private fun conTiempo(i: Int, ms: Long): List<LineaAMano> {
        val desde = lineas.take(i).lastOrNull { it.ms != null }?.let { it.ms!! + HUECO_MS } ?: 0
        val hasta = lineas.drop(i + 1).firstOrNull { it.ms != null }?.let { it.ms!! - HUECO_MS } ?: Long.MAX_VALUE
        val redondo = (ms.coerceAtLeast(0) + 5) / 10 * 10
        return lineas.con(i, redondo.coerceIn(desde, maxOf(desde, hasta)))
    }

    private fun List<LineaAMano>.con(i: Int, ms: Long?) = mapIndexed { j, l -> if (j == i) l.copy(ms = ms) else l }

    /** El mismo trabajo con el texto corregido: lo que no cambió por arriba y por abajo conserva sus tiempos. */
    fun conTexto(nuevo: String): LetraAMano {
        if (nuevo == texto) return this
        val otra = desde(nuevo)
        if (otra.conMarcas) return otra
        val a = lineas; val b = otra.lineas
        val arriba = a.indices.takeWhile { it < b.size && a[it].texto == b[it].texto }.size
        val abajo = (0 until minOf(a.size, b.size) - arriba).takeWhile { a[a.lastIndex - it].texto == b[b.lastIndex - it].texto }.size
        val mismasLineas = a.size == b.size
        val puestas = b.mapIndexed { i, l ->
            when {
                i < arriba || mismasLineas && l.seCanta && a[i].seCanta -> l.copy(ms = a[i].ms)
                i >= b.size - abajo -> l.copy(ms = a[i - b.size + a.size].ms)
                else -> l
            }
        }
        return LetraAMano(puestas, puestas.indices.filter { puestas[it].ms != null })
    }

    /** Las líneas sin marca se quedan en el texto: el reproductor no las muestra, pero al editar la letra siguen ahí. */
    fun lrc(): String = lineas.joinToString("\n") { l -> l.ms?.let { "[%02d:%02d.%02d]".format(java.util.Locale.ROOT, it / 60_000, it / 1000 % 60, it % 1000 / 10) }.orEmpty() + l.texto }.trim()

    fun aJson(): String = JSONObject()
        .put("lineas", JSONArray().apply { lineas.forEach { l -> put(JSONObject().put("texto", l.texto).apply { l.ms?.let { put("ms", it) } }) } })
        .put("hechas", JSONArray(hechas)).toString()

    companion object {
        /** Acepta una letra normal o un LRC, con todas las líneas marcadas o solo algunas. */
        fun desde(texto: String): LetraAMano {
            val adelanto = Letras.adelantoDe(texto)
            var antes = -1L
            val lineas = sinMarcasDePalabra(texto.trim()).lines().filterNot { DATO_DEL_ARCHIVO.matches(it) }.flatMap { l ->
                val marcas = Letras.parsear(l)
                if (marcas.isEmpty()) listOf(antes to LineaAMano(l.trim()))
                else marcas.map { m -> (m.ms - adelanto).coerceAtLeast(0).let { it to LineaAMano(m.texto, it) } }.also { antes = it.first().first }
            }
            // Una línea sin tiempo va detrás de la que tenía encima, aunque el archivo no viniera en orden.
            return LetraAMano(lineas.sortedBy { it.first }.map { it.second }.dropWhile { it.texto.isBlank() && it.ms == null }.dropLastWhile { it.texto.isBlank() && it.ms == null })
        }

        fun deJson(json: String): LetraAMano? = runCatching {
            val o = JSONObject(json); val l = o.getJSONArray("lineas"); val h = o.getJSONArray("hechas")
            val lineas = List(l.length()) { i -> l.getJSONObject(i).let { LineaAMano(it.getString("texto"), if (it.has("ms")) it.getLong("ms") else null) } }
            LetraAMano(lineas, List(h.length(), h::getInt).filter { it in lineas.indices })
        }.getOrNull()
    }
}

/** Letras a medio poner. Van aparte de las guardadas para no cambiarlas hasta que la persona pulse «Guardar». */
object Borradores {
    private fun archivo(context: Context, songId: Long) = File(File(context.filesDir, "letras-a-medias"), "$songId.json")

    @Synchronized fun leer(context: Context, songId: Long): LetraAMano? = archivo(context, songId).takeIf { it.exists() }?.let { f -> runCatching { f.readText() }.getOrNull()?.let(LetraAMano::deJson) }

    @Synchronized fun guardar(context: Context, songId: Long, letra: LetraAMano) {
        if (letra.vacia) return borrar(context, songId)
        val f = archivo(context, songId).apply { parentFile?.mkdirs() }
        // Si el teléfono se apaga a mitad de escribir, se queda el borrador anterior entero.
        val nuevo = File(f.path + ".nuevo")
        runCatching { nuevo.writeText(letra.aJson()); nuevo.renameTo(f) }
    }

    @Synchronized fun borrar(context: Context, songId: Long) { archivo(context, songId).delete() }
}
