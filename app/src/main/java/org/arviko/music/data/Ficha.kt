package org.arviko.music.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** Lo que se ve al editar una canción: lo que ya cambió la persona o, si no, lo que trae el archivo. */
data class FichaCancion(val datos: SongEdit, val yaEditada: Boolean, val archivo: String, val detalle: String, val letra: String)

suspend fun leerFicha(context: Context, dao: MusicDao, song: Song): FichaCancion = withContext(Dispatchers.IO) {
    val guardado = dao.songEdit(song.id)
    val datos = guardado ?: delArchivo(context, song)
    FichaCancion(datos, guardado != null, song.path.substringAfterLast('/'), detalle(context, song), Letras.texto(context, song.id))
}

private fun delArchivo(context: Context, song: Song): SongEdit {
    val lector = MediaMetadataRetriever()
    fun dato(clave: Int) = runCatching { lector.extractMetadata(clave) }.getOrNull()?.trim().orEmpty()
    return try {
        runCatching { lector.setDataSource(context, song.uri) }
        SongEdit(
            song.id, song.title, song.artist, song.album, genre = dato(MediaMetadataRetriever.METADATA_KEY_GENRE),
            year = dato(MediaMetadataRetriever.METADATA_KEY_YEAR).ifBlank { dato(MediaMetadataRetriever.METADATA_KEY_DATE).take(4) }.takeIf { it != "0" }.orEmpty(),
            track = dato(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER).substringBefore('/').takeIf { it != "0" }.orEmpty(),
            composer = dato(MediaMetadataRetriever.METADATA_KEY_COMPOSER), comment = "", coverPath = null,
        )
    } finally { runCatching { lector.release() } }
}

private fun detalle(context: Context, song: Song): String {
    val bytes = runCatching { context.contentResolver.openAssetFileDescriptor(song.uri, "r")?.use { it.length } }.getOrNull()?.takeIf { it > 0 }
    var kbps: Int? = null; var khz: Int? = null
    val lector = MediaExtractor()
    runCatching {
        lector.setDataSource(context, song.uri, null)
        val f = (0 until lector.trackCount).map(lector::getTrackFormat).first { it.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/") }
        if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) khz = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        if (f.containsKey(MediaFormat.KEY_BIT_RATE)) kbps = f.getInteger(MediaFormat.KEY_BIT_RATE) / 1000
    }
    runCatching { lector.release() }
    if (kbps == null && bytes != null && song.durationMs > 0) kbps = (bytes * 8 / song.durationMs).toInt()
    val es = Locale.forLanguageTag("es")
    return listOfNotNull(
        formatDuration(song.durationMs), bytes?.let { "%.2f MB".format(es, it / 1048576.0) },
        kbps?.takeIf { it > 0 }?.let { "$it kbps" }, khz?.let { "%.1f kHz".format(es, it / 1000.0) },
    ).joinToString(" · ")
}

private const val LADO_FOTO = 1000

/** Copia la foto elegida dentro de la app, ya reducida; null si no se pudo leer. */
suspend fun guardarFoto(context: Context, songId: Long, foto: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(foto)!!.use { BitmapFactory.decodeStream(it, null, medidas) }
        var paso = 1
        while (minOf(medidas.outWidth, medidas.outHeight) / (paso * 2) >= LADO_FOTO) paso *= 2
        val imagen = context.contentResolver.openInputStream(foto)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = paso }) }!!
        val lado = minOf(imagen.width, imagen.height)
        val cuadrada = Bitmap.createBitmap(imagen, (imagen.width - lado) / 2, (imagen.height - lado) / 2, lado, lado)
        val final = if (lado > LADO_FOTO) Bitmap.createScaledBitmap(cuadrada, LADO_FOTO, LADO_FOTO, true) else cuadrada
        val carpeta = File(context.filesDir, "fotos").apply { mkdirs() }
        // Nombre nuevo cada vez: con el mismo, las portadas ya cargadas en memoria seguirían enseñando la foto anterior.
        File(carpeta, "${songId}_${System.currentTimeMillis()}.jpg").also { f -> f.outputStream().use { final.compress(Bitmap.CompressFormat.JPEG, 90, it) } }.path
    }.getOrNull()
}

fun borrarFotosViejas(context: Context, songId: Long, menos: String?) {
    File(context.filesDir, "fotos").listFiles { f -> f.name.startsWith("${songId}_") && f.path != menos }?.forEach { it.delete() }
}
