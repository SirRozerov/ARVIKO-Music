package org.arviko.music.video

/** Un número del título que puede ser el del capítulo. [seguro] si el nombre lo dice («S01E02», «1x02», «Cap 2»); si no, es un número suelto. */
internal data class Capitulo(val antes: String, val despues: String, val temporada: Int, val numero: Int, val seguro: Boolean)

private const val PALABRAS = "capitulo|cap|episodio|episode|ep|chapter|parte|part"
private val CORCHETES = Regex("\\[[^\\]]*]|\\([^)]*\\)|\\{[^}]*\\}")
private val RUIDO = Regex("(?<![a-z0-9])(\\d{3,4}x\\d{3,4}|\\d{3,4}[pi]|[xh][. ]?26[45]|\\d{2,3} ?fps|[48]k|10 ?bits?|5\\.1|7\\.1)(?![a-z0-9])")
private val FECHA = Regex("(?<!\\d)((19|20)\\d{2}[-_. ]\\d{2}[-_. ]\\d{2}|\\d{2}[-_. ]\\d{2}[-_. ](19|20)\\d{2}).*")
private val SEPARADORES = Regex("[\\s._\\-–—:,#~|\\[\\](){}]+")
private val SUELTO = Regex("(?<![\\p{L}\\d])\\d{1,4}(?![\\p{L}\\d])")
private val ANIO = Regex("(19|20)\\d{2}")

private val CON_TEMPORADA = listOf(
    Regex("(?<![a-z0-9])s(\\d{1,2})[ -]*ep?[ -]*(\\d{1,4})(?!\\d)"),
    Regex("(?<![a-z0-9])s(\\d{1,2}) *- *(\\d{1,4})(?!\\d)"),
    Regex("(?<![a-z0-9])(\\d{1,2}) ?x ?(\\d{1,3})(?![a-z0-9])"),
    Regex("(?<![a-z0-9])(?:temporada|temp|season|t) *(\\d{1,2})[^a-z0-9]*(?:$PALABRAS|e|c)[^a-z0-9]*(\\d{1,4})(?!\\d)"),
    Regex("(?<![a-z0-9])(\\d{1,2}) ?[aª]? *temporada[^a-z0-9]*(?:$PALABRAS|e|c)[^a-z0-9]*(\\d{1,4})(?!\\d)"),
)
private val SIN_TEMPORADA = Regex("(?<![a-z0-9])(?:(?:$PALABRAS)[^a-z0-9]*|e)(\\d{1,4})(?!\\d)")

private fun limpio(t: String) = t.replace(CORCHETES, " ").replace(SEPARADORES, " ").trim()

internal fun capitulosPosibles(titulo: String): List<Capitulo> {
    val t = sinAcentos(titulo).replace(RUIDO, " ").replace(FECHA, "").replace(Regex("[._]"), " ")
    fun con(texto: String, m: MatchResult, temporada: Int, numero: String, seguro: Boolean) =
        Capitulo(limpio(texto.substring(0, m.range.first)), limpio(texto.substring(m.range.last + 1)), temporada, numero.toInt(), seguro)
    CON_TEMPORADA.firstNotNullOfOrNull { it.find(t) }?.let { m -> return listOf(con(t, m, m.groupValues[1].toInt(), m.groupValues[2], true)) }
    SIN_TEMPORADA.find(t)?.let { m -> return listOf(con(t, m, 1, m.groupValues[1], true)) }
    val pelado = t.replace(CORCHETES, " ")
    return SUELTO.findAll(pelado).filterNot { ANIO.matches(it.value) }.map { con(pelado, it, 1, it.value, false) }.toList()
}

/** «Capítulo 10» va después de «Capítulo 9»: los números se comparan como números y el resto como letras. */
private class NombreOrdenado(titulo: String, letras: java.text.Collator) {
    private val trozos: List<Any> = TROZOS.findAll(titulo).map { m -> if (m.value[0] in '0'..'9') m.value.trimStart('0') else letras.getCollationKey(m.value) }.toList()

    fun comparar(otro: NombreOrdenado): Int {
        for (i in 0 until minOf(trozos.size, otro.trozos.size)) {
            val a = trozos[i]
            val b = otro.trozos[i]
            val c = when {
                a is String && b is String -> compareValuesBy(a, b, { it.length }, { it })
                a is java.text.CollationKey && b is java.text.CollationKey -> a.compareTo(b)
                else -> if (a is String) -1 else 1
            }
            if (c != 0) return c
        }
        return trozos.size - otro.trozos.size
    }

    private companion object { val TROZOS = Regex("[0-9]+|[^0-9]+") }
}

/** Los videos de una carpeta según el que se está viendo: [lista] para «anterior» y «siguiente»; [serie], los que son capítulos de la misma. */
internal class OrdenDeCarpeta(val lista: List<Video>, val serie: Set<Long>)

internal class Capitulos {
    // Leer cientos de nombres en cada cambio de video se notaba en teléfonos lentos.
    private val leidos = HashMap<String, List<Capitulo>>()
    private val nombres = HashMap<String, NombreOrdenado>()
    private val letras = java.text.Collator.getInstance(java.util.Locale("es")).apply { strength = java.text.Collator.PRIMARY }

    private fun de(v: Video) = leidos.getOrPut(v.titulo) { capitulosPosibles(v.titulo) }
    private fun nombre(v: Video) = nombres.getOrPut(v.titulo) { NombreOrdenado(v.titulo, letras) }

    private fun serieDe(videos: List<Video>, abierto: Video): List<Pair<Video, Capitulo>> = de(abierto).map { suyo ->
        val parecidos = videos.mapNotNull { v -> de(v).firstOrNull { it.seguro == suyo.seguro && it.antes == suyo.antes && (v.id != abierto.id || it == suyo) }?.let { v to it } }
        when {
            suyo.antes.isNotEmpty() -> parecidos
            // «01 Suits», «02 Suits»: el nombre de la serie va detrás.
            suyo.despues.isNotEmpty() && parecidos.count { it.second.despues == suyo.despues } > 1 -> parecidos.filter { it.second.despues == suyo.despues }
            suyo.seguro -> parecidos
            // «7 almas» y «12 monos» no son una serie; «01 Piloto» y «02 La boda», sí.
            parecidos.any { kotlin.math.abs(it.second.numero - suyo.numero) == 1 } -> parecidos
            else -> emptyList()
        }
    }.filter { grupo -> grupo.distinctBy { it.second.temporada to it.second.numero }.size > 1 }.maxByOrNull { it.size }.orEmpty()

    fun ordenar(videos: List<Video>, abierto: Video): OrdenDeCarpeta {
        val porNombre = Comparator<Video> { a, b -> nombre(a).comparar(nombre(b)) }
        val serie = serieDe(videos, abierto)
            .sortedWith(compareBy<Pair<Video, Capitulo>>({ it.second.temporada }, { it.second.numero }).thenBy(porNombre) { it.first }).map { it.first }
        if (serie.isEmpty()) return OrdenDeCarpeta(videos.sortedWith(porNombre), emptySet())
        val ids = serie.mapTo(HashSet()) { it.id }
        // Lo que sigue por nombre va antes que lo ya pasado: así, al acabar una serie, «siguiente» no vuelve a la anterior.
        val (antes, despues) = videos.filterNot { it.id in ids }.sortedWith(porNombre).partition { porNombre.compare(it, abierto) < 0 }
        return OrdenDeCarpeta(serie + despues + antes, ids)
    }
}

/** Dentro de una carpeta manda el orden por capítulos; los reels se pasan en el orden de su lista. */
internal fun vaPorCapitulos(videos: List<Video>, abierto: Video) = !abierto.esReel && videos.size > 1 && videos.all { it.carpeta == abierto.carpeta }

/** Lo que se enseña debajo del video: primero lo que viene después del abierto. */
internal class DebajoDelVideo(val siguientes: List<Video>, val anteriores: List<Video>, val demas: List<Video>)

internal fun debajoDelVideo(videos: List<Video>, abierto: Video, serie: Set<Long>, porNombre: Boolean): DebajoDelVideo {
    if (!porNombre) return DebajoDelVideo(emptyList(), emptyList(), videos.filterNot { it.id == abierto.id })
    val i = videos.indexOfFirst { it.id == abierto.id }
    val despues = videos.drop(i + 1)
    val antes = videos.take(i.coerceAtLeast(0))
    return if (serie.isEmpty()) DebajoDelVideo(emptyList(), emptyList(), despues + antes)
    else DebajoDelVideo(despues.filter { it.id in serie }, antes.filter { it.id in serie }, (despues + antes).filterNot { it.id in serie })
}
