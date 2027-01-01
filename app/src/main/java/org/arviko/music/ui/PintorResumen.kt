package org.arviko.music.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import org.arviko.music.data.Accesorio
import org.arviko.music.data.ArtistaOido
import org.arviko.music.data.Monedas
import org.arviko.music.data.Periodo
import org.arviko.music.data.Recuento
import org.arviko.music.data.Song
import org.arviko.music.data.tiempoDicho
import org.arviko.music.widget.colorDePortada
import org.arviko.music.widget.mezclar
import java.util.Locale
import kotlin.math.sin

internal enum class Imagen { Portada, Minutos, Reproducciones, Cancion, Canciones, Artista, Artistas, Hora, Todo }

/** El de la semana es corto a propósito: nadie quiere pasar nueve imágenes cada lunes. */
internal fun imagenesDe(r: Recuento): List<Imagen> = when (r.lapso.periodo) {
    Periodo.Semana -> listOf(Imagen.Portada, Imagen.Reproducciones, Imagen.Cancion, Imagen.Artista, Imagen.Todo)
    Periodo.Mes -> listOf(Imagen.Portada, Imagen.Minutos, Imagen.Reproducciones, Imagen.Cancion, Imagen.Canciones, Imagen.Artista, Imagen.Todo)
    Periodo.Anio -> Imagen.entries
}.filter {
    when (it) {
        Imagen.Minutos -> r.minutos > 0
        Imagen.Cancion -> r.canciones.isNotEmpty()
        Imagen.Canciones -> r.canciones.size > 1
        Imagen.Artista -> r.artistas.isNotEmpty()
        Imagen.Artistas -> r.artistas.size > 1
        else -> true
    }
}

internal fun conPuntos(n: Number): String = "%,d".format(Locale.forLanguageTag("es"), n.toLong())

private fun veces(n: Int) = if (n == 1) "1 vez" else "${conPuntos(n)} veces"
private fun reproducciones(n: Int) = if (n == 1) "1 reproducción" else "${conPuntos(n)} reproducciones"
private fun minutos(n: Long) = if (n == 1L) "1 minuto" else "${conPuntos(n)} minutos"

private fun detalleDelArtista(a: ArtistaOido) = "${reproducciones(a.veces)}${if (a.minutos > 0) " y ${minutos(a.minutos)}" else ""}.\nLo que más pusiste: ${a.masPuesta.title}"

private fun deNoche(hora: Int) = hora >= 19 || hora < 5
private fun momento(hora: Int) = when (hora) {
    in 5..11 -> "Empiezas el día con música"
    in 12..18 -> "La tarde es tu momento para la música"
    in 19..23 -> "Cuando cae la noche, pones música"
    else -> "De madrugada tu música sigue sonando"
}

private fun rachaDicha(r: Recuento) = when {
    r.racha > 1 -> "${conPuntos(r.racha)} días seguidos" to "fue tu racha más larga"
    r.diasConMusica == 1 -> "1 día con música" to "y los que vienen"
    else -> "${conPuntos(r.diasConMusica)} días con música" to "en todo el ${if (r.lapso.periodo == Periodo.Anio) "año" else "mes"}"
}

/** Lo mismo que enseña la imagen, para quien usa el lector de pantalla. */
internal fun textoDe(i: Imagen, r: Recuento): String = when (i) {
    Imagen.Portada -> "${r.lapso.titulo} en música"
    Imagen.Minutos -> listOfNotNull("Escuchaste ${minutos(r.minutos)} de música", tiempoDicho(r.minutos)).joinToString(". ")
    Imagen.Reproducciones -> listOfNotNull(reproducciones(r.reproducciones), r.fraseDelMejor()).joinToString(". ")
    Imagen.Cancion -> r.canciones[0].let { "Tu canción ${r.lapso.delPeriodo}: ${it.song.title}, de ${it.song.artist}. La pusiste ${veces(it.veces)}" }
    Imagen.Canciones -> "Tus canciones: " + r.canciones.joinToString("; ") { "${it.song.title}, de ${it.song.artist}, ${veces(it.veces)}" }
    Imagen.Artista -> r.artistas[0].let { "Tu artista ${r.lapso.delPeriodo}: ${it.nombre}. ${detalleDelArtista(it)}" }
    Imagen.Artistas -> "Tus artistas: " + r.artistas.joinToString("; ") { "${it.nombre}, ${reproducciones(it.veces)}" }
    Imagen.Hora -> listOfNotNull(r.horaFavorita?.let { "Tu hora favorita: ${horaTexto(it)}. ${momento(it)}" }, rachaDicha(r).let { "${it.first} ${it.second}" }).joinToString(". ")
    Imagen.Todo -> "Todo en una: ${minutos(r.minutos)}, ${reproducciones(r.reproducciones)}. Canciones: ${r.canciones.take(3).joinToString { it.song.title }}. Artistas: ${r.artistas.take(3).joinToString { it.nombre }}"
}

// El color medio de una portada sale apagado; una gris se deja gris.
private fun avivar(color: Int): Int = FloatArray(3).let { Color.colorToHSV(color, it); it[1] = (it[1] * 1.3f).coerceAtMost(0.88f); Color.HSVToColor(it) }
private fun conBrillo(color: Int, brillo: Float): Int = FloatArray(3).let { Color.colorToHSV(color, it); it[2] = brillo; Color.HSVToColor(it) }

/** Una portada ya leída con sus dos colores: el suyo y uno muy oscuro, sobre el que se lee la letra blanca. */
internal class PortadaPintada(val foto: Bitmap?) {
    val claro: Int = foto?.let { avivar(colorDePortada(it)) } ?: AZUL_MEDIO
    val hondo: Int = if (foto == null) AZUL_HONDO else conBrillo(claro, 0.25f)
    val pincel = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { if (foto != null) shader = BitmapShader(foto, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
}

private const val PISO_DE_BARRAS = 636f
internal const val CASI_NEGRO = 0xFF04091A.toInt()
private const val AZUL = 0xFF0A6CFF.toInt()
private const val AZUL_MEDIO = 0xFF1460C4.toInt()
private const val AZUL_HONDO = 0xFF06204C.toInt()
private const val AZUL_SUAVE = 0xFF9DBBE8.toInt()
private const val TURQUESA = 0xFF35D6F0.toInt()
private const val BLANCO = Color.WHITE
private const val CASI_BLANCO = 0xE0FFFFFF.toInt()

/** El lienzo de los bocetos: todo se coloca en estas medidas y la pantalla lo agranda o lo encoge. */
internal const val ANCHO_RESUMEN = 360f
internal const val ALTO_RESUMEN = 740f
/** De aquí para arriba y desde [PIE_RESUMEN] para abajo van la barra de avance y los botones: en la imagen para compartir se recorta. */
internal const val CABEZA_RESUMEN = 64f
internal const val PIE_RESUMEN = 704f

/** Dibuja las imágenes de un resumen en el segundo que se le pida; con [QUIETA] salen terminadas. */
internal class PintorResumen(private val context: Context, private val r: Recuento, private val portadas: Map<Long, PortadaPintada>, accesorios: Set<Accesorio> = Monedas.accesorios.value) {
    private val arviko = PintorArviko().apply { vestir(null, accesorios.map(PRENDAS::getValue)) }
    private val liso = Paint(Paint.ANTI_ALIAS_FLAG)
    private val degradado = Paint(Paint.DITHER_FLAG)
    private val matriz = Matrix()
    private val caja = RectF()
    private val textos = HashMap<String, StaticLayout>()
    private val sinPortada = PortadaPintada(null)
    private lateinit var c: Canvas
    private var t = 0f

    private fun portada(s: Song) = portadas[s.id] ?: sinPortada

    /** [todo] es la superficie entera en las medidas del lienzo: en una pantalla más alta que los bocetos, los fondos llegan hasta los bordes. */
    fun pintar(lienzo: Canvas, imagen: Imagen, segundo: Float, todo: RectF) {
        c = lienzo; t = segundo
        when (imagen) {
            Imagen.Portada -> portada(todo)
            Imagen.Minutos -> minutos(todo)
            Imagen.Reproducciones -> reproducciones(todo)
            Imagen.Cancion -> cancion(todo)
            Imagen.Canciones -> canciones(todo)
            Imagen.Artista -> artista(todo)
            Imagen.Artistas -> artistas(todo)
            Imagen.Hora -> hora(todo)
            Imagen.Todo -> enUna(todo)
        }
    }

    fun marca(lienzo: Canvas) { c = lienzo; texto("ARVIKO Music", 24f, 674f, 200f, 14f, 650) }

    private fun llega(desde: Float, dura: Float = .55f): Float { val x = rampa(t, desde, desde + dura); return conRebote(x) }
    private fun entra(desde: Float, dura: Float = .45f) = tramo(t, desde, desde + dura)

    private fun fondo(todo: RectF, color: Int) { liso.color = color; c.drawRect(todo, liso) }

    private fun velo(todo: RectF, y0: Float, y1: Float, arriba: Int, abajo: Int, hasta: Float = todo.bottom) {
        degradado.shader = LinearGradient(0f, y0, 0f, y1, arriba, abajo, Shader.TileMode.CLAMP)
        c.drawRect(todo.left, if (Color.alpha(arriba) == 0) y0 else todo.top, todo.right, hasta, degradado)
    }

    private fun sinAlfa(color: Int) = color and 0x00FFFFFF

    private fun hoja(texto: String, tam: Float, peso: Int, color: Int, ancho: Float, lineas: Int, espacio: Float, junta: Float): StaticLayout {
        val p = pincelInter(context, tam, peso, color, junta)
        return StaticLayout.Builder.obtain(texto, 0, texto.length, p, ancho.toInt().coerceAtLeast(1)).setMaxLines(lineas).setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(0f, espacio).setIncludePad(false).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
    }

    private fun StaticLayout.cabe(texto: String) = getEllipsisCount(lineCount - 1) == 0 && getLineEnd(lineCount - 1) >= texto.length &&
        (0 until lineCount - 1).all { texto[getLineEnd(it) - 1].let { l -> l == ' ' || l == '\n' || l == '-' || l == '/' } }

    /** Escribe desde arriba y devuelve dónde termina. Un texto largo encoge hasta [min]; si ni así cabe, se corta con puntos. */
    private fun texto(texto: String, x: Float, y: Float, ancho: Float, tam: Float, peso: Int, color: Int = BLANCO, lineas: Int = 1, espacio: Float = 1.06f, junta: Float = -0.012f, min: Float = tam, alfa: Float = 1f): Float {
        val h = textos.getOrPut("$texto|$tam|$peso|$color|$ancho|$lineas") {
            var va = tam
            var hecha = hoja(texto, va, peso, color, ancho, lineas, espacio, junta)
            while (va > min && !hecha.cabe(texto)) { va = maxOf(min, va - 1f); hecha = hoja(texto, va, peso, color, ancho, lineas, espacio, junta) }
            hecha
        }
        if (alfa > .01f) {
            h.paint.alpha = (Color.alpha(color) * alfa.coerceIn(0f, 1f)).toInt()
            c.save(); c.translate(x, y); h.draw(c); c.restore()
        }
        return y + h.height
    }

    private fun sube(desde: Float, pinta: (alfa: Float, baja: Float) -> Unit) { val k = entra(desde); pinta(k, (1f - k) * 18f) }

    private fun foto(p: PortadaPintada, x: Float, y: Float, lado: Float, radio: Float, alfa: Float = 1f) {
        caja.set(x, y, x + lado, y + lado)
        val b = p.foto
        if (b == null) {
            liso.color = mezclar(p.claro, CASI_NEGRO, 0.35f); liso.alpha = (255 * alfa).toInt()
            c.drawRoundRect(caja, radio, radio, liso)
            if (alfa > .5f) { c.save(); c.translate(x + lado * .12f, y + lado * .12f); val u = lado * .76f / LADO_DE_ARVIKO; c.scale(u, u); arviko.pintar(c, MascotMood.Headphones, MascotMood.Headphones.quieto); c.restore() }
            return
        }
        val escala = lado / minOf(b.width, b.height)
        matriz.setScale(escala, escala); matriz.postTranslate(x + (lado - b.width * escala) / 2, y + (lado - b.height * escala) / 2)
        p.pincel.shader.setLocalMatrix(matriz)
        // Cambiar la matriz no basta: el pincel guarda la de antes si no se le vuelve a dar el mismo dibujo.
        p.pincel.shader = p.pincel.shader
        p.pincel.alpha = (255 * alfa.coerceIn(0f, 1f)).toInt()
        c.drawRoundRect(caja, radio, radio, p.pincel)
    }

    /** El desenfoque de Android no funciona en pantalla en los teléfonos viejos: unas capas casi transparentes hacen la misma sombra. */
    private fun sombra(x: Float, y: Float, lado: Float, radio: Float, alfa: Float = 1f) {
        for (i in 5 downTo 1) {
            liso.color = Color.BLACK; liso.alpha = (20 * alfa.coerceIn(0f, 1f)).toInt()
            val e = i * 4f
            caja.set(x - e, y + 12f - e, x + lado + e, y + 12f + lado + e)
            c.drawRoundRect(caja, radio + e, radio + e, liso)
        }
    }

    private fun arviko(x: Float, y: Float, ancho: Float, mood: MascotMood) {
        c.save(); c.translate(x, y); val u = ancho / LADO_DE_ARVIKO; c.scale(u, u)
        arviko.pintar(c, mood, if (t >= QUIETA) mood.quieto else parte(t * 1000f / mood.duraMs)); c.restore()
    }

    private fun portada(todo: RectF) {
        // La canción más oída va al centro; con menos de cinco se repiten las que haya.
        val suyas = (r.canciones.map { portada(it.song) } + r.artistas.map { portada(it.masPuesta) }).ifEmpty { listOf(sinPortada) }
        val centro = suyas[0]
        fondo(todo, AZUL_MEDIO)
        SITIOS_DE_PORTADA.forEachIndexed { i, s ->
            val k = llega(.1f + i * .09f)
            c.save(); c.translate(0f, (1f - k) * 420f); c.rotate(s.giro * k, s.x + s.lado / 2, s.y + s.lado / 2)
            sombra(s.x, s.y, s.lado, 18f)
            foto(if (i == SITIOS_DE_PORTADA.lastIndex) centro else suyas[(i + 1) % suyas.size], s.x, s.y, s.lado, 18f)
            c.restore()
        }
        velo(todo, 340f, 532f, sinAlfa(AZUL_HONDO), 0xF206204C.toInt())
        arviko(112f, 112f, 136f, MascotMood.Greeting)
        sube(.7f) { a, b -> texto("${r.lapso.titulo}\nen música", 24f, 530f + b, 312f, 44f, 800, lineas = 2, espacio = .9f, junta = -.022f, min = 26f, alfa = a) }
    }

    private fun minutos(todo: RectF) {
        val p = r.canciones.getOrNull(1)?.let { portada(it.song) } ?: r.canciones.firstOrNull()?.let { portada(it.song) } ?: sinPortada
        fondo(todo, p.claro)
        val lado = maxOf(720f, todo.bottom - 192f)
        if (p.foto != null) { foto(p, 180f - lado / 2, 192f - 10f * minOf(t, 6f), lado, 0f); velo(todo, 311f, 414f, p.claro, sinAlfa(p.claro), hasta = 414f) }
        velo(todo, 470f, todo.bottom, sinAlfa(p.hondo), p.hondo)
        sube(0f) { a, b -> texto("Escuchaste", 24f, 96f + b, 312f, 18f, 650, alfa = a) }
        cifra(conPuntos((r.minutos * tramo(t, .1f, 1.3f)).toLong()), conPuntos(r.minutos), 20f, 122f, 104f)
        sube(.9f) { a, b ->
            val y = texto(if (r.minutos == 1L) "minuto de música" else "minutos de música", 24f, 232f + b, 312f, 22f, 700, alfa = a)
            tiempoDicho(r.minutos)?.let { texto(it, 24f, y + 8f, 312f, 16f, 500, CASI_BLANCO, min = 13f, alfa = a) }
        }
        arviko(112f, 488f, 136f, MascotMood.Dancing)
    }

    /** Un número enorme, encogido para que su valor final quepa a lo ancho: si no, cambiaría de tamaño mientras sube. */
    private fun cifra(ahora: String, final: String, x: Float, y: Float, tam: Float, ancho: Float = 322f) {
        val p = cifras.getOrPut("$final|$tam") { pincelInter(context, tam, 850, BLANCO, -.035f).apply { while (measureText(final) > ancho) textSize -= 2f } }
        c.drawText(ahora, x, y + tam * .5f + p.textSize * .364f, p)
    }
    private val cifras = HashMap<String, TextPaint>()

    private fun reproducciones(todo: RectF) {
        fondo(todo, AZUL_HONDO)
        val k = entra(0f)
        if (k > 0f) cifra(conPuntos(r.reproducciones), conPuntos(r.reproducciones), 20f, 96f, 84f)
        sube(0f) { a, b -> texto(if (r.reproducciones == 1) "reproducción" else "reproducciones", 24f, 182f + b, 312f, 22f, 700, alfa = a) }
        val mejor = r.mejorBarra
        val mas = r.barras.maxOf { it.ms }.coerceAtLeast(1)
        val paso = 324f / r.barras.size; val ancho = paso * (if (r.barras.size > 12) .78f else 1f) - if (r.barras.size > 12) 0f else 5f
        r.barras.forEachIndexed { i, b ->
            val alto = maxOf(4f, 270f * b.ms / mas) * llega(.3f + i * (.6f / r.barras.size)).coerceAtLeast(0f)
            val x = 18f + i * paso
            liso.color = if (i == mejor) TURQUESA else AZUL_MEDIO
            val radio = minOf(7f, ancho / 2, alto / 2)
            caja.set(x, PISO_DE_BARRAS - alto, x + ancho, PISO_DE_BARRAS); c.drawRoundRect(caja, radio, radio, liso)
            if (alto > 8f) c.drawRect(x, PISO_DE_BARRAS - alto / 2, x + ancho, PISO_DE_BARRAS, liso)
            if (b.letra.isNotEmpty()) {
                val p = letrasDeBarra.getOrPut(i == mejor) { pincelInter(context, 13f, 600, if (i == mejor) BLANCO else AZUL_SUAVE) }
                c.drawText(b.letra, x + ancho / 2 - p.measureText(b.letra) / 2, PISO_DE_BARRAS + 20f, p)
            }
            if (i == mejor) arviko((x + ancho / 2 - 35f).coerceIn(4f, 286f), PISO_DE_BARRAS - alto - 52f, 70f, MascotMood.Celebrate)
        }
        r.fraseDelMejor()?.let { f -> sube(1f) { a, b -> texto(f, 24f, 232f + b, 312f, 16f, 500, CASI_BLANCO, min = 13f, alfa = a) } }
    }
    private val letrasDeBarra = HashMap<Boolean, TextPaint>()

    private fun cancion(todo: RectF) {
        val oida = r.canciones[0]; val p = portada(oida.song)
        fondo(todo, p.hondo)
        velo(todo, todo.top, 440f, p.claro, sinAlfa(p.claro), hasta = 440f)
        sube(0f) { a, b -> texto("Tu canción ${r.lapso.delPeriodo}", 24f, 92f + b, 312f, 22f, 700, alfa = a) }
        val k = llega(.05f)
        c.save(); c.rotate((1f - k) * -8f, 180f, 304f); c.scale(.7f + .3f * k, .7f + .3f * k, 180f, 304f)
        sombra(24f, 148f, 312f, 22f); foto(p, 24f, 148f, 312f, 22f); c.restore()
        if (p.foto != null) arviko(246f, 392f, 96f, MascotMood.Dancing)
        sube(.5f) { a, b ->
            val y = texto(oida.song.title, 24f, 486f + b, 312f, 34f, 800, lineas = 2, junta = -.022f, min = 19f, alfa = a)
            texto(oida.song.artist, 24f, y + 8f, 312f, 16f, 500, CASI_BLANCO, alfa = a)
        }
        sube(.8f) { a, b ->
            val dicho = "La pusiste ${veces(oida.veces)}"
            val p2 = pildora.getOrPut(dicho) { pincelInter(context, 15f, 650, BLANCO) }
            val icono = if (oida.enTelefono) 23f else 0f
            caja.set(24f, 624f + b, 24f + 30f + icono + p2.measureText(dicho), 660f + b)
            liso.color = Color.BLACK; liso.alpha = (110 * a).toInt(); c.drawRoundRect(caja, 20f, 20f, liso)
            p2.alpha = (255 * a).toInt(); c.drawText(dicho, 39f + icono, 647.5f + b, p2)
            if (oida.enTelefono) { liso.color = BLANCO; liso.alpha = (255 * a).toInt(); c.save(); c.translate(39f, 634f + b); c.drawPath(TRIANGULO, liso); c.restore() }
        }
    }
    private val pildora = HashMap<String, TextPaint>()

    /** Dónde está el botón «La pusiste 96 veces», en las medidas del lienzo. */
    val sitioDePoner = RectF(24f, 618f, 250f, 666f)

    private fun canciones(todo: RectF) {
        fondo(todo, portada(r.canciones.last().song).hondo)
        sube(0f) { a, b -> texto("Tus ${r.canciones.size} canciones", 24f, 92f + b, 312f, 32f, 800, junta = -.022f, alfa = a) }
        r.canciones.forEachIndexed { i, oida ->
            val k = entra(.15f + i * .14f); val lado = if (i == 0) 96f else 78f
            val x = 24f + (1f - k) * 60f; val y = if (i == 0) 150f else 258f + (i - 1) * 94f
            foto(portada(oida.song), x, y, lado, if (i == 0) 16f else 13f, k)
            filaDeTexto(x + lado + 14f, y, lado, 312f - lado - 14f, oida.song.title, if (i == 0) 21f else 17f, oida.song.artist, veces(oida.veces), k)
        }
    }

    private fun filaDeTexto(x: Float, y: Float, alto: Float, ancho: Float, titulo: String, tam: Float, artista: String, pie: String, alfa: Float) {
        val lineas = if (alto > 80f) 2 else 1
        val mide = texto(titulo, x, 0f, ancho, tam, 700, lineas = lineas, espacio = 1.1f, min = tam - 3f, alfa = 0f) + 42f
        var va = y + (alto - mide) / 2
        va = texto(titulo, x, va, ancho, tam, 700, lineas = lineas, espacio = 1.1f, min = tam - 3f, alfa = alfa) + 4f
        va = texto(artista, x, va, ancho, 14f, 500, CASI_BLANCO, alfa = alfa) + 4f
        texto(pie, x, va, ancho, 14f, 650, 0xFF9CC2FF.toInt(), alfa = alfa)
    }

    private fun artista(todo: RectF) {
        val a = r.artistas[0]; val p = portada(a.masPuesta)
        fondo(todo, p.claro)
        val k = llega(.05f); val lado = maxOf(440f, todo.width() + 80f)
        c.save(); c.scale(.6f + .4f * k, .6f + .4f * k, 180f, 200f); foto(p, 180f - lado / 2, minOf(-20f, todo.top + 20f), lado, lado / 2); c.restore()
        velo(todo, 200f, 443f, sinAlfa(p.hondo), p.hondo)
        if (p.foto != null) arviko(226f, 346f, 104f, MascotMood.Celebrate)
        sube(.35f) { alfa, b ->
            var y = texto("Tu artista ${r.lapso.delPeriodo}", 24f, 442f + b, 312f, 18f, 650, alfa = alfa) + 4f
            y = texto(a.nombre, 24f, y, 312f, 46f, 800, lineas = 2, junta = -.022f, min = 24f, alfa = alfa) + 10f
            texto(detalleDelArtista(a), 24f, y, 312f, 16f, 500, CASI_BLANCO, lineas = 3, espacio = 1.15f, alfa = alfa)
        }
    }

    private fun artistas(todo: RectF) {
        fondo(todo, r.canciones.firstOrNull()?.let { portada(it.song).hondo } ?: AZUL_HONDO)
        sube(0f) { a, b -> texto("Tus ${r.artistas.size} artistas", 24f, 92f + b, 312f, 32f, 800, junta = -.022f, alfa = a) }
        val mas = r.artistas[0].veces.toFloat()
        r.artistas.forEachIndexed { i, a ->
            val p = portada(a.masPuesta); val y = 162f + i * 88f
            val ancho = maxOf(72f, 312f * a.veces / mas * llega(.15f + i * .12f).coerceAtLeast(0f))
            caja.set(24f, y, 24f + ancho, y + 72f); liso.color = p.claro; c.drawRoundRect(caja, 36f, 36f, liso)
            foto(p, 29f, y + 5f, 62f, 31f)
            val alfa = entra(.5f + i * .12f, .3f)
            val tam = if (i == 0) 19f else 16f
            texto(a.nombre, 101f, y + 15f, 235f, tam, 700, min = tam - 3f, alfa = alfa)
            texto(conPuntos(a.veces), 101f, y + 40f, 235f, 13.5f, 500, CASI_BLANCO, alfa = alfa)
        }
    }

    private fun hora(todo: RectF) {
        val h = r.horaFavorita; val noche = h == null || deNoche(h)
        velo(todo, todo.top, 568f, if (noche) 0xFF0C1E50.toInt() else 0xFF0A4FC4.toInt(), if (noche) 0xFF2A55B8.toInt() else 0xFF3FA4F5.toInt())
        if (noche) ESTRELLAS.forEachIndexed { i, (x, y) -> liso.color = BLANCO; liso.alpha = (255 * (.5f + .5f * sin(t * 3f + i * 1.3f))).toInt(); c.drawRect(x, y, x + 4f, y + 4f, liso) }
        if (h != null) {
            sube(0f) { a, b -> texto("Tu hora favorita", 24f, 96f + b, 312f, 18f, 650, alfa = a) }
            cifra(horaTexto(h), horaTexto(h), 20f, 122f, 104f)
            sube(.2f) { a, b -> texto(momento(h), 24f, 228f + b, 312f, 16f, 500, CASI_BLANCO, min = 13f, alfa = a) }
        }
        arviko(70f, 340f, 220f, if (noche) MascotMood.Sleeping else MascotMood.Singing)
        liso.color = 0xFF0C1E50.toInt(); c.drawRect(todo.left, 568f, todo.right, todo.bottom, liso)
        val (grande, chico) = rachaDicha(r)
        sube(.6f) { a, b -> val y = texto(grande, 24f, 578f + b, 312f, 34f, 800, junta = -.022f, min = 24f, alfa = a); texto(chico, 24f, y + 6f, 312f, 16f, 500, CASI_BLANCO, alfa = a) }
    }

    private fun enUna(todo: RectF) {
        fondo(todo, AZUL_HONDO)
        liso.color = AZUL; c.drawRect(todo.left, todo.top, todo.right, 300f, liso)
        texto("${r.lapso.titulo} en música", 24f, 92f, 312f, 18f, 650)
        cifra(conPuntos(r.minutos), conPuntos(r.minutos), 20f, 116f, 104f, 300f)
        texto(if (r.minutos == 1L) "minuto" else "minutos", 24f, 222f, 190f, 22f, 700)
        arviko(226f, 300f - 108f * PIES_DE_ARVIKO, 108f, MascotMood.Headphones)
        columna("Canciones", 24f, r.canciones.take(3).map { it.song.title to portada(it.song) }, 9f)
        columna("Artistas", 188f, r.artistas.take(3).map { it.nombre to portada(it.masPuesta) }, 22f)
        val datos = listOf(conPuntos(r.reproducciones) to if (r.reproducciones == 1) "reproducción" else "reproducciones", conPuntos(r.racha) to if (r.racha == 1) "día seguido" else "días seguidos", horaTexto(r.horaFavorita) to "hora favorita")
        val anchos = floatArrayOf(112f, 104f, 92f)
        var x = 24f
        datos.forEachIndexed { i, (v, pie) -> texto(v, x, 542f, anchos[i], 21f, 750, min = 15f); texto(pie, x, 569f, anchos[i], 12.5f, 450, AZUL_SUAVE); x += anchos[i] + 4f }
        marca(c)
    }

    private fun columna(titulo: String, x: Float, filas: List<Pair<String, PortadaPintada>>, radio: Float) {
        if (filas.isEmpty()) return
        texto(titulo, x, 326f, 148f, 14f, 450, AZUL_SUAVE)
        filas.forEachIndexed { i, (nombre, p) ->
            val y = 353f + i * 55f
            foto(p, x, y, 44f, radio)
            val mide = texto(nombre, x + 53f, 0f, 95f, 13.5f, 650, lineas = 2, espacio = 1.05f, min = 11.5f, alfa = 0f)
            texto(nombre, x + 53f, y + (44f - mide) / 2, 95f, 13.5f, 650, lineas = 2, espacio = 1.05f, min = 11.5f)
        }
    }

    companion object {
        /** Un momento en el que todo ha entrado ya: así salen las imágenes al compartir y con las animaciones apagadas. */
        const val QUIETA = 100f

        private class Sitio(val x: Float, val y: Float, val lado: Float, val giro: Float)
        private val SITIOS_DE_PORTADA = listOf(Sitio(-60f, 96f, 190f, -9f), Sitio(214f, 70f, 190f, 8f), Sitio(-34f, 410f, 170f, 7f), Sitio(222f, 404f, 176f, -7f), Sitio(74f, 206f, 212f, 0f))
        private val ESTRELLAS = listOf(40f to 300f, 300f to 270f, 80f to 380f, 330f to 400f, 210f to 250f, 140f to 330f)
        private val TRIANGULO = Path().apply { moveTo(1f, 1f); lineTo(14f, 8f); lineTo(1f, 15f); close() }

        /** La imagen de 1080x1920 para mandar: sin barra de avance ni botones, y con el nombre de la app. */
        fun imagen(pintor: PintorResumen, cual: Imagen, ancho: Int = 1080): Bitmap {
            val b = Bitmap.createBitmap(ancho, ancho * 16 / 9, Bitmap.Config.ARGB_8888)
            val lienzo = Canvas(b)
            val e = ancho / ANCHO_RESUMEN
            lienzo.scale(e, e); lienzo.translate(0f, -CABEZA_RESUMEN)
            pintor.pintar(lienzo, cual, QUIETA, RectF(0f, CABEZA_RESUMEN, ANCHO_RESUMEN, PIE_RESUMEN))
            if (cual != Imagen.Todo) pintor.marca(lienzo)
            return b
        }
    }
}
