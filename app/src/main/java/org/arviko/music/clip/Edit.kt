package org.arviko.music.clip

import android.graphics.Bitmap
import org.arviko.music.data.LetraApp
import org.arviko.music.data.Letras
import org.arviko.music.data.Linea
import kotlin.math.exp

enum class SaleLetra(val nombre: String, val oscuro: Float) { Suave("Suave", 0.28f), Golpe("De golpe", 0.42f), Karaoke("Karaoke", 0.55f) }

const val ZOOM_MAXIMO = 4f

/** Cómo queda la foto o el video dentro de la forma. [x] e [y] van de -1 a 1: son la parte de lo que sobra por cada lado, y así valen igual de pie que en cuadrado. */
data class Encuadre(val zoom: Float = 1f, val x: Float = 0f, val y: Float = 0f) {
    fun dentro() = Encuadre(zoom.coerceIn(1f, ZOOM_MAXIMO), x.coerceIn(-1f, 1f), y.coerceIn(-1f, 1f))

    private fun escala(w: Int, h: Int, ancho: Float, alto: Float) = maxOf(ancho / w, alto / h) * zoom

    /** Izquierda, arriba, derecha y abajo. Siempre llena la forma. */
    fun sitio(w: Int, h: Int, ancho: Float, alto: Float): FloatArray {
        val s = escala(w, h, ancho, alto)
        val izquierda = (ancho - w * s) / 2 * (1 - x); val arriba = (alto - h * s) / 2 * (1 - y)
        return floatArrayOf(izquierda, arriba, izquierda + w * s, arriba + h * s)
    }

    fun mover(dx: Float, dy: Float, acerca: Float, w: Int, h: Int, ancho: Float, alto: Float): Encuadre {
        val z = (zoom * acerca).coerceIn(1f, ZOOM_MAXIMO)
        val s = maxOf(ancho / w, alto / h)
        // Al acercar, el centro de lo que se ve se queda donde estaba.
        fun eje(v: Float, mide: Int, hueco: Float, d: Float): Float {
            val antes = (mide * s * zoom - hueco) / 2; val sobra = (mide * s * z - hueco) / 2
            return if (sobra < 0.5f) 0f else ((v * antes * z / zoom + d) / sobra).coerceIn(-1f, 1f)
        }
        return Encuadre(z, eje(x, w, ancho, dx), eje(y, h, alto, dy))
    }
}

// La foto se mueve entera en cada cuadro: con lo que gasta un video de fondo quieto se vería a cuadritos.
internal const val BITS_CON_FOTO = 2.2f
internal const val BITS_CON_VIDEO = 3.3f

/** [quien] es de dónde salió: distingue uno de otro sin comparar sus puntos. Las medidas son ya del derecho. */
sealed interface FondoDelEdit { val quien: String; val ancho: Int; val alto: Int }

class FotoDelEdit(override val quien: String, val imagen: Bitmap) : FondoDelEdit { override val ancho get() = imagen.width; override val alto get() = imagen.height }

/** [giro]: cuánto hay que girarlo hacia la derecha para verlo del derecho. */
class VideoDelEdit(override val quien: String, override val ancho: Int, override val alto: Int, val giro: Int, val duraMs: Long) : FondoDelEdit

/** [videoInicioMs]: por dónde empieza la parte del video, que dura lo mismo que la de la canción. */
class PedidoEdit(val fondo: FondoDelEdit?, val encuadre: Encuadre, val oscurecer: Float, val sale: SaleLetra, val letra: LetraApp?, val videoInicioMs: Long = 0) {
    val foto get() = fondo as? FotoDelEdit
    val video get() = fondo as? VideoDelEdit
    val bitsPorPunto get() = if (fondo is VideoDelEdit) BITS_CON_VIDEO else BITS_CON_FOTO

    fun igualQue(o: PedidoEdit) = fondo?.quien == o.fondo?.quien && videoInicioMs == o.videoInicioMs && encuadre == o.encuadre && oscurecer == o.oscurecer && sale == o.sale && letra == o.letra
}

class Palabra(val texto: String, val desde: Long, val hasta: Long)
class LineaCantada(val texto: String, val desde: Long, val hasta: Long, val palabras: List<Palabra>)

private const val MS_POR_LETRA = 130L
private const val MIN_GRUPO_MS = 180L
private const val MAX_GRUPO = 12

/** Las líneas que se cantan, con lo que duran en pantalla y el momento calculado de cada palabra: la letra solo trae cuándo empieza cada línea. */
fun lineasCantadas(lineas: List<Linea>): List<LineaCantada> {
    val juntas = lineas.sortedBy { it.ms }.groupBy { it.ms }.map { (ms, l) -> Linea(ms, l.map { it.texto.trim() }.filter { it.isNotEmpty() }.joinToString("\n")) }
    return juntas.mapIndexedNotNull { i, l ->
        if (!Letras.tieneVoz(l.texto)) return@mapIndexedNotNull null
        val sigue = juntas.getOrNull(i + 1)?.ms
        val cabe = (sigue ?: Long.MAX_VALUE) - l.ms
        val enPantalla = (1_500L + l.texto.length * 110L).coerceIn(3_000L, 9_000L)
        val hasta = l.ms + if (cabe < enPantalla + 3_000L) cabe else enPantalla
        LineaCantada(l.texto, l.ms, hasta, repartir(l.texto, l.ms, (l.texto.length * MS_POR_LETRA).coerceIn(1_200L, 9_000L).coerceAtMost(cabe)))
    }
}

private fun repartir(texto: String, desde: Long, dura: Long): List<Palabra> {
    val palabras = texto.split(Regex("\\s+")).filter { it.isNotEmpty() }
    // El 2 es por la pausa entre palabras: sin él, las de una letra pasarían sin verse.
    val pesos = palabras.map { it.length + 2 }
    val total = pesos.sum().toLong()
    var van = 0L
    return palabras.mapIndexed { i, p -> val a = desde + dura * van / total; van += pesos[i]; Palabra(p, a, desde + dura * van / total) }
}

/** De una en una o de dos en dos: las palabras cortas van con la que sigue, y si se canta muy rápido se juntan más para que no parpadeen. */
fun enGrupos(l: LineaCantada): List<Palabra> {
    val grupos = ArrayList<Palabra>()
    fun unir(a: Palabra, b: Palabra) = Palabra("${a.texto} ${b.texto}", a.desde, b.hasta)
    for (p in l.palabras) {
        val antes = grupos.lastOrNull()
        if (antes != null && antes.texto.substringAfterLast(' ').length <= 3 && antes.texto.length + p.texto.length < MAX_GRUPO) grupos[grupos.lastIndex] = unir(antes, p) else grupos += p
    }
    if (grupos.size > 1 && grupos.last().texto.length <= 3) { val u = grupos.removeAt(grupos.lastIndex); grupos[grupos.lastIndex] = unir(grupos.last(), u) }
    while (grupos.size > 1) {
        val i = grupos.indices.minBy { grupos[it].run { hasta - desde } }
        if (grupos[i].run { hasta - desde } >= MIN_GRUPO_MS) break
        val con = if (i == 0) 0 else i - 1
        val b = grupos.removeAt(con + 1); grupos[con] = unir(grupos[con], b)
    }
    return grupos
}

class Movimiento(val zoom: Float, val sube: Float)

private const val CRECE_COMO_MUCHO = 0.12f

/** La foto se acerca muy despacio. [desdeElGolpe] son los milisegundos desde que entró la última palabra, o negativo si no hay. [Movimiento.sube] es una parte del alto y nunca descubre el borde. */
fun movimientoDeFoto(sale: SaleLetra, t: Float, duraMs: Long, desdeElGolpe: Long): Movimiento {
    val s = t / 1000f
    val tope = CRECE_COMO_MUCHO / (duraMs / 1000f).coerceAtLeast(1f)
    if (sale == SaleLetra.Golpe) return Movimiento(1.06f + minOf(0.004f, tope) * s + pulso(desdeElGolpe), 0f)
    val crece = minOf(0.007f, tope)
    return Movimiento(1.03f + crece * s, if (sale == SaleLetra.Suave) -minOf(0.0025f, crece / 2) * s else 0f)
}

internal fun pulso(desdeElGolpe: Long) = if (desdeElGolpe < 0) 0f else 0.022f * exp(-12f * desdeElGolpe / 1000f)
