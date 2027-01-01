package org.arviko.music.ui

import org.arviko.music.data.Accesorio
import org.arviko.music.data.Baile
import org.arviko.music.data.Monedas
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import org.arviko.music.R
import org.arviko.music.clip.TemaClip
import org.arviko.music.data.Logro
import org.arviko.music.data.Periodo
import org.arviko.music.data.Resumen
import org.arviko.music.data.Song
import org.arviko.music.data.formatDuration
import java.io.File

private const val ESCALA = 3f

internal fun pincelInter(context: Context, tam: Float, peso: Int, color: Int, junta: Float = 0f) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = runCatching { ResourcesCompat.getFont(context, R.font.inter) }.getOrNull()
    fontVariationSettings = "'wght' $peso"
    textSize = tam; this.color = color; letterSpacing = junta
}

/** Lienzo de 360x640 unidades, el tamaño de los bocetos, que sale en 1080x1920. */
private class Lamina(private val context: Context) {
    val imagen: Bitmap = Bitmap.createBitmap((360 * ESCALA).toInt(), (640 * ESCALA).toInt(), Bitmap.Config.ARGB_8888)
    val lienzo = Canvas(imagen).apply { scale(ESCALA, ESCALA) }

    fun pincel(tam: Float, peso: Int, color: Int, junta: Float = 0f) = pincelInter(context, tam, peso, color, junta)

    /** Escribe desde arriba ([y] es el borde superior) y devuelve dónde termina. */
    fun texto(t: String, x: Float, y: Float, ancho: Float, p: TextPaint, lineas: Int = 1, espacio: Float = 1.15f): Float {
        val caja = StaticLayout.Builder.obtain(t, 0, t.length, p, ancho.toInt()).setMaxLines(lineas).setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(0f, espacio).setIncludePad(false).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        lienzo.save(); lienzo.translate(x, y); caja.draw(lienzo); lienzo.restore()
        return y + caja.height
    }

    fun portada(b: Bitmap?, x: Float, y: Float, lado: Float, radio: Float) {
        val sitio = RectF(x, y, x + lado, y + lado)
        lienzo.save()
        lienzo.clipPath(Path().apply { addRoundRect(sitio, radio, radio, Path.Direction.CW) })
        if (b == null) { lienzo.drawColor(0xFF0C0F16.toInt()); arviko(x + lado * 0.15f, y + lado * 0.15f, lado * 0.7f) }
        else {
            val corte = minOf(b.width, b.height)
            lienzo.drawBitmap(b, Rect((b.width - corte) / 2, (b.height - corte) / 2, (b.width + corte) / 2, (b.height + corte) / 2), sitio, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        lienzo.restore()
    }

    fun arviko(x: Float, y: Float, lado: Float, baile: Baile = Baile.Normal, accesorios: Set<Accesorio> = Monedas.accesorios.value) {
        lienzo.save(); lienzo.translate(x, y); lienzo.scale(lado / LADO_DE_ARVIKO, lado / LADO_DE_ARVIKO)
        val pintor = PintorArviko().apply { vestir(null, accesorios.map(PRENDAS::getValue)) }
        if (baile == Baile.Normal) pintor.pintar(lienzo, MascotMood.Headphones, MascotMood.Headphones.quieto) else pintor.pintar(lienzo, MascotMood.Dancing, baile.quieto, baile)
        lienzo.restore()
    }

    /** ARVIKO con los pies justo en [suelo]: el dibujo trae aire debajo y sin esto se vería flotando. */
    fun arvikoDePie(x: Float, suelo: Float, lado: Float, baile: Baile = Baile.Normal, accesorios: Set<Accesorio> = Monedas.accesorios.value) = arviko(x, suelo - lado * PIES_DE_ARVIKO, lado, baile, accesorios)

    /** Cada cuadro del QR ocupa un número entero de puntos: a medias saldría borroso y no se leería. */
    fun qr(qr: org.arviko.music.telegram.Qr, x: Float, y: Float, lado: Float) {
        val total = (lado * ESCALA).toInt()
        val celda = total / (qr.tamano + 8)
        val margen = (total - celda * qr.tamano) / 2
        lienzo.drawRoundRect(RectF(x, y, x + lado, y + lado), 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BLANCO })
        lienzo.save(); lienzo.setMatrix(null)
        val ox = (x * ESCALA).toInt() + margen; val oy = (y * ESCALA).toInt() + margen
        val negro = Paint().apply { color = Color.BLACK }
        for (f in 0 until qr.tamano) for (c in 0 until qr.tamano) if (qr.oscuro(c, f)) lienzo.drawRect(Rect(ox + c * celda, oy + f * celda, ox + (c + 1) * celda, oy + (f + 1) * celda), negro)
        lienzo.restore()
    }
}

private const val BLANCO = Color.WHITE
private const val SUAVE = 0xFF98A5C4.toInt()

/** Imagen de una canción para mandar a los amigos: portada grande y, si se eligió, un pedacito de letra. El fondo sale de la portada o, con un aspecto puesto, de sus colores. */
fun laminaDeCancion(context: Context, song: Song, portada: Bitmap?, letra: List<String>, tema: TemaClip = TemaClip.DePortada, baile: Baile = Baile.Normal, accesorios: Set<Accesorio> = Monedas.accesorios.value): Bitmap {
    // Una portada en memoria gráfica no se puede pintar en un lienzo normal.
    val foto = portada?.let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }
    val l = Lamina(context)
    if (tema.fondo != null) l.lienzo.drawRect(0f, 0f, 360f, 640f, Paint().apply { shader = LinearGradient(0f, 0f, 0f, 640f, tema.fondo.first, tema.fondo.second, Shader.TileMode.CLAMP) })
    else {
        l.lienzo.drawColor(Color.BLACK)
        if (foto == null) l.lienzo.drawColor(0xFF0A3A8C.toInt())
        else l.lienzo.drawBitmap(manchaDe(foto), null, RectF(-160f, -20f, 520f, 660f), Paint(Paint.FILTER_BITMAP_FLAG))
        l.lienzo.drawRect(0f, 0f, 360f, 640f, Paint().apply { shader = LinearGradient(0f, 0f, 0f, 640f, intArrayOf(0x2E000000, 0x4D000000, 0xA8000000.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP) })
    }
    l.lienzo.drawRoundRect(RectF(42f, 118f, 318f, 398f), 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x73000000; maskFilter = BlurMaskFilter(26f, BlurMaskFilter.Blur.NORMAL) })
    l.portada(foto, 36f, 95f, 288f, 18f)
    l.arvikoDePie(46f, 97f, 88f, baile, accesorios)
    val conLetra = letra.isNotEmpty()
    var y = l.texto(song.title, 36f, 406f, 288f, l.pincel(if (song.title.length > 26) 23f else 28f, 750, tema.texto, -0.025f), lineas = 2, espacio = 1.02f)
    y = l.texto(song.artist, 36f, y + 6f, 288f, l.pincel(16f, 450, tema.suave))
    if (conLetra) {
        val sitio = 578f - (y + 16f)
        l.texto(letra.joinToString("\n"), 36f, y + 16f, 288f, l.pincel(15f, 500, tema.texto), lineas = (sitio / 21f).toInt().coerceIn(1, 5), espacio = 1.2f)
    }
    l.texto("ARVIKO Music", 36f, 589f, 200f, l.pincel(14f, 650, tema.texto))
    val dura = formatDuration(song.durationMs); val fina = l.pincel(14f, 500, if (tema.fondo == null) 0xFFD5DDF0.toInt() else tema.suave)
    l.texto(dura, 324f - fina.measureText(dura), 589f, 80f, fina)
    return l.imagen
}

/** Lista para compartir. Con [enlace] lleva un QR; sin él, más canciones. */
fun laminaDeLista(context: Context, nombre: String, canciones: List<Song>, portadas: List<Bitmap?>, enlace: String?): Bitmap {
    val l = Lamina(context)
    val fotos = portadas.map { b -> b?.let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) } }
    l.lienzo.drawColor(Color.BLACK)
    l.lienzo.drawRect(0f, 0f, 360f, 180f, Paint().apply { color = 0xFF0A6CFF.toInt() })
    if (fotos.size < 4) l.portada(fotos.firstOrNull(), 28f, 28f, 128f, 14f)
    else fotos.take(4).forEachIndexed { i, b -> l.portada(b, 28f + 66f * (i % 2), 28f + 66f * (i / 2), 62f, 10f) }
    l.arvikoDePie(186f, 180f, 146f)
    var y = l.texto(nombre, 28f, 198f, 304f, l.pincel(if (nombre.length > 22) 23f else 28f, 750, BLANCO, -0.025f), lineas = 2, espacio = 1.02f)
    y = l.texto(plural(canciones.size, "canción", "canciones") + " · " + formatTotal(canciones.sumOf { it.durationMs }), 28f, y + 4f, 304f, l.pincel(14f, 450, SUAVE)) + 14f
    val qr = enlace?.let { org.arviko.music.telegram.Qr.codificar(it, denso = true) }
    val hasta = if (qr != null) 424f else 566f
    val titulo = l.pincel(14f, 600, BLANCO); val artista = l.pincel(13f, 450, SUAVE)
    val caben = ((hasta - y) / 23f).toInt()
    val van = if (canciones.size <= caben) canciones.size else caben - 1
    canciones.take(van).forEach { s ->
        val t = TextUtils.ellipsize(s.title, titulo, 196f, TextUtils.TruncateAt.END).toString()
        val x = 28f + titulo.measureText(t) + 8f
        l.texto(t, 28f, y, 220f, titulo); l.texto(s.artist, x, y + 1f, 332f - x, artista)
        y += 23f
    }
    if (van < canciones.size) l.texto("y ${canciones.size - van} más", 28f, y, 300f, artista)
    if (qr != null) {
        l.qr(qr, 28f, 436f, 168f)
        l.texto("Escanéame y mira cuáles tienes", 212f, 448f, 124f, l.pincel(16f, 650, BLANCO), lineas = 4, espacio = 1.1f)
    }
    l.texto("ARVIKO Music", if (qr != null) 212f else 28f, 588f, 124f, l.pincel(14f, 650, BLANCO))
    return l.imagen
}

fun laminaDeLogro(context: Context, logro: Logro): Bitmap {
    val l = Lamina(context)
    l.lienzo.drawColor(Color.BLACK)
    l.lienzo.drawRect(0f, 0f, 360f, 430f, Paint().apply { color = 0xFF0A6CFF.toInt() })
    l.texto("Logro conseguido", 28f, 30f, 304f, l.pincel(17f, 650, BLANCO))
    val grande = l.pincel(58f, 800, BLANCO, -0.045f)
    while (logro.titulo.split(' ').any { grande.measureText(it) > 304f }) grande.textSize -= 2f
    l.texto(logro.titulo, 28f, 60f, 304f, grande, lineas = 3, espacio = 0.94f)
    l.arvikoDePie(96f, 430f, 190f)
    l.texto(logro.dicho, 28f, 456f, 304f, l.pincel(24f, 650, BLANCO, -0.015f), lineas = 3, espacio = 1.08f)
    l.texto("ARVIKO Music", 28f, 592f, 200f, l.pincel(14f, 650, BLANCO))
    return l.imagen
}

/** «Tus números» para compartir. [portadas] va en el mismo orden que las canciones del resumen. */
fun laminaDeNumeros(context: Context, periodo: Periodo, r: Resumen, portadas: List<Bitmap?>): Bitmap {
    val l = Lamina(context)
    l.lienzo.drawColor(Color.BLACK)
    l.lienzo.drawRect(0f, 0f, 360f, 290f, Paint().apply { color = 0xFF0A6CFF.toInt() })
    l.texto(periodo.titulo, 28f, 30f, 300f, l.pincel(17f, 650, BLANCO))
    val minutos = "%,d".format(java.util.Locale.forLanguageTag("es"), r.minutos)
    val grande = l.pincel(148f, 800, BLANCO, -0.06f)
    while (grande.measureText(minutos) > 306f) grande.textSize -= 4f
    val base = 52f + 74f + grande.textSize * 0.36f
    l.lienzo.drawText(minutos, 22f, base, grande)
    l.texto(if (r.minutos == 1L) "minuto de música" else "minutos de música", 28f, 204f, 150f, l.pincel(17f, 600, BLANCO), lineas = 2, espacio = 1.05f)
    l.arvikoDePie(190f, 290f, 158f)
    var fila = 316f
    r.canciones.take(3).forEachIndexed { i, (s, n) ->
        l.portada(portadas.getOrNull(i), 28f, fila, 46f, 9f)
        val letraTitulo = l.pincel(14.5f, 650, BLANCO); val letraArtista = l.pincel(12f, 450, SUAVE)
        val arriba = if (letraTitulo.measureText(s.title) > 246f) 0f else 6f
        val y = l.texto(s.title, 86f, fila + arriba, 246f, letraTitulo, lineas = 2, espacio = 1f)
        // El nombre largo se recorta él, para que las veces se lean siempre.
        val veces = " · ${plural(n, "vez", "veces")}"
        val artista = TextUtils.ellipsize(s.artist, letraArtista, 244f - letraArtista.measureText(veces), TextUtils.TruncateAt.END)
        fila = maxOf(fila + 46f, l.texto("$artista$veces", 86f, y + 2f, 250f, letraArtista)) + 12f
    }
    val datos = listOf("${r.reproducciones}" to if (r.reproducciones == 1) "reproducción" else "reproducciones", "${r.racha}" to if (r.racha == 1) "día seguido" else "días seguidos", horaTexto(r.horaFavorita) to "hora favorita")
    val cifra = l.pincel(19f, 700, BLANCO); val pie = l.pincel(12f, 450, SUAVE)
    val anchos = datos.map { (v, t) -> maxOf(cifra.measureText(v), pie.measureText(t)) + 2f }
    val aire = (304f - anchos.sum()) / 2
    var x = 28f
    datos.forEachIndexed { i, (v, t) -> l.texto(v, x, 508f, anchos[i] + 1f, cifra); l.texto(t, x, 532f, anchos[i] + 1f, pie); x += anchos[i] + aire }
    l.texto("ARVIKO Music", 28f, 592f, 200f, l.pincel(14f, 650, BLANCO))
    return l.imagen
}

fun compartirLamina(context: Context, imagen: Bitmap, nombre: String, texto: String? = null) {
    val carpeta = File(context.cacheDir, "compartir").apply { mkdirs() }
    val archivo = File(carpeta, "$nombre.png")
    archivo.outputStream().use { imagen.compress(Bitmap.CompressFormat.PNG, 100, it) }
    compartirArchivo(context, archivo, "image/png", texto)
}

/** [archivo] tiene que estar en la carpeta «compartir» de la caché: es la única que las otras apps pueden leer. */
fun compartirArchivo(context: Context, archivo: File, mime: String, texto: String? = null) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.compartir", archivo)
    val enviar = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if (texto != null) enviar.putExtra(Intent.EXTRA_TEXT, texto)
    // Sin esto la hoja de compartir de Android 10 o más no enseña la miniatura.
    enviar.clipData = android.content.ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(enviar, "Compartir").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
