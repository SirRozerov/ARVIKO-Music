package org.arviko.music.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream

class FotoNoValida(mensaje: String) : Exception(mensaje)

/** [cuadrada]: [lado] es el lado del recorte. Si no, es lo más que mide el lado largo. */
enum class TipoFoto(internal val lado: Int, internal val cuadrada: Boolean) { Portada(1000, true), Fondo(2400, false), Edit(2048, false) }

private const val MAX_PUNTOS = 16_000_000L
private const val FONDO = "fondo"

private fun deLista(id: Long) = "mia-$id"
private fun carpetaDeFotos(context: Context) = File(context.filesDir, "fotos").apply { mkdirs() }

/** Android da por buena una foto JPEG cortada a medias y rellena de negro lo que falta: hay que mirar si llega a su final. */
internal fun jpegEntero(entrada: InputStream): Boolean {
    val datos = DataInputStream(entrada.buffered(64 * 1024))
    try {
        if (datos.readUnsignedShort() != 0xFFD8) return true
        var enImagen = false
        while (true) {
            if (datos.readUnsignedByte() != 0xFF) { if (enImagen) continue else return false }
            var marca = datos.readUnsignedByte()
            while (marca == 0xFF) marca = datos.readUnsignedByte()
            when (marca) {
                0xD9 -> return true
                0x00, 0x01, in 0xD0..0xD7 -> Unit
                else -> {
                    val largo = datos.readUnsignedShort() - 2
                    if (largo < 0 || datos.skipBytes(largo) != largo) return false
                    enImagen = marca == 0xDA
                }
            }
        }
    } catch (e: EOFException) { return false }
}

private fun reducir(tipo: TipoFoto, abrir: () -> InputStream): Bitmap {
    val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    abrir().use { BitmapFactory.decodeStream(it, null, medidas) }
    val (ancho, alto) = medidas.outWidth to medidas.outHeight
    require(ancho > 0 && alto > 0 && abrir().use(::jpegEntero))
    val manda = if (tipo.cuadrada) minOf(ancho, alto) else maxOf(ancho, alto)
    var paso = 1
    // El tope de puntos es por las fotos muy alargadas: su lado corto es pequeño, pero enteras no caben en memoria.
    while (manda / (paso * 2) >= tipo.lado || ancho.toLong() * alto / paso / paso > MAX_PUNTOS) paso *= 2
    val imagen = abrir().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = paso }) }!!
    val corto = minOf(imagen.width, imagen.height)
    val w = if (tipo.cuadrada) corto else imagen.width
    val h = if (tipo.cuadrada) corto else imagen.height
    val escala = minOf(1f, tipo.lado.toFloat() / maxOf(w, h))
    val giro = Matrix().apply { postScale(escala, escala); enderezar(orientacion(abrir)) }
    return Bitmap.createBitmap(imagen, (imagen.width - w) / 2, (imagen.height - h) / 2, w, h, giro, true)
}

private fun orientacion(abrir: () -> InputStream) = runCatching { abrir().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) } }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

private fun Matrix.enderezar(orientacion: Int) = when (orientacion) {
    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
    ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
    ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
    ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
    ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
    ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(270f); postScale(-1f, 1f) }
    ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
    else -> true
}

private fun reducida(tipo: TipoFoto, abrir: () -> InputStream): Bitmap =
    try { reducir(tipo, abrir) } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null } ?: throw FotoNoValida("No pude abrir esa foto. Prueba con otra.")

/** Para el edit no se guarda copia: se lee al elegirla y se olvida al cerrar. */
suspend fun leerFotoDelEdit(context: Context, foto: Uri): Bitmap = withContext(Dispatchers.IO) { reducida(TipoFoto.Edit, context.abrir(foto)).let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) } }

/** Guarda en la app una copia reducida y sin los datos de la original (lugar, fecha, cámara). Se llama fuera del hilo de pantalla. */
internal fun copiarFoto(context: Context, de: String, tipo: TipoFoto, abrir: () -> InputStream): String {
    val foto = reducida(tipo, abrir)
    // Nombre nuevo cada vez: con el mismo, las portadas ya cargadas en memoria seguirían enseñando la foto anterior.
    val destino = File(carpetaDeFotos(context), "${de}_${System.currentTimeMillis()}.jpg")
    val aMedias = File(destino.path + ".tmp")
    val guardada = runCatching { aMedias.outputStream().use { foto.compress(Bitmap.CompressFormat.JPEG, 90, it) } && aMedias.renameTo(destino) }.getOrDefault(false)
    if (!guardada) { aMedias.delete(); throw FotoNoValida("No se pudo guardar la foto. Mira si queda espacio en el teléfono.") }
    return destino.path
}

fun borrarFotosViejas(context: Context, de: String, menos: String?) {
    carpetaDeFotos(context).listFiles { f -> f.name.startsWith("${de}_") && f.path != menos }?.forEach { it.delete() }
}

// Dos fotos elegidas muy seguidas: sin turno, la limpieza de una borraba la copia recién hecha de la otra. La copia de seguridad no lo usa: va dentro de una transacción y se esperarían la una a la otra.
private val turno = Mutex()

private fun Context.abrir(foto: Uri): () -> InputStream = { contentResolver.openInputStream(foto)!! }

internal suspend fun ponerFotoDeLista(context: Context, dao: MusicDao, id: Long, abrir: () -> InputStream) {
    val ruta = copiarFoto(context, deLista(id), TipoFoto.Portada, abrir)
    val sigue = dao.ponerFoto(id, ruta) > 0
    borrarFotosViejas(context, deLista(id), ruta.takeIf { sigue })
}

suspend fun ponerFotoDeLista(context: Context, dao: MusicDao, id: Long, foto: Uri) = withContext(Dispatchers.IO) { turno.withLock { ponerFotoDeLista(context, dao, id, context.abrir(foto)) } }

suspend fun quitarFotoDeLista(context: Context, dao: MusicDao, id: Long) = withContext(Dispatchers.IO) { turno.withLock { dao.ponerFoto(id, null); borrarFotosViejas(context, deLista(id), null) } }

suspend fun borrarLista(context: Context, dao: MusicDao, id: Long) = withContext(Dispatchers.IO) { turno.withLock { dao.clearItems(id); dao.deletePlaylist(id); borrarFotosViejas(context, deLista(id), null) } }

internal fun ponerFotoDeFondo(context: Context, abrir: () -> InputStream) {
    val ruta = copiarFoto(context, FONDO, TipoFoto.Fondo, abrir)
    Settings.setFotoFondo(ruta)
    borrarFotosViejas(context, FONDO, ruta)
}

suspend fun ponerFotoDeFondo(context: Context, foto: Uri) = withContext(Dispatchers.IO) { turno.withLock { ponerFotoDeFondo(context, context.abrir(foto)) } }

suspend fun quitarFotoDeFondo(context: Context) = withContext(Dispatchers.IO) { turno.withLock { Settings.setFotoFondo(null); borrarFotosViejas(context, FONDO, null) } }
