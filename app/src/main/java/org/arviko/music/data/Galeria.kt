package org.arviko.music.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class TipoGaleria(val mime: String, val extension: String) { Foto("image/png", "png"), Video("video/mp4", "mp4") }

object Galeria {
    private const val CARPETA = "ARVIKO Music"

    internal fun nombre(titulo: String, tipo: TipoGaleria, cuando: Date): String {
        val limpio = titulo.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim(' ', '.').take(60).ifBlank { "Canción" }
        return "$limpio ${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(cuando)}.${tipo.extension}"
    }

    /** Copia [origen] a la galería del teléfono. Si algo falla a la mitad no deja nada empezado. */
    suspend fun guardar(context: Context, origen: File, titulo: String, tipo: TipoGaleria): Uri = withContext(Dispatchers.IO) {
        val nombre = nombre(titulo, tipo, Date())
        if (Build.VERSION.SDK_INT >= 29) conMediaStore(context, origen, nombre, tipo) else enCarpetaPublica(context, origen, nombre, tipo)
    }

    private fun conMediaStore(context: Context, origen: File, nombre: String, tipo: TipoGaleria): Uri {
        val resolver = context.contentResolver
        val coleccion = if (tipo == TipoGaleria.Video) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val carpeta = if (tipo == TipoGaleria.Video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
        val uri = resolver.insert(coleccion, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, nombre)
            put(MediaStore.MediaColumns.MIME_TYPE, tipo.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$carpeta/$CARPETA")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }) ?: error("La galería no dejó crear el archivo")
        try {
            (resolver.openOutputStream(uri) ?: error("La galería no dejó escribir")).use { salida -> origen.inputStream().use { it.copyTo(salida) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return uri
    }

    // Antes de Android 10 no hay RELATIVE_PATH: se escribe en la carpeta pública y se avisa al sistema para que la galería lo enseñe.
    @Suppress("DEPRECATION")
    private fun enCarpetaPublica(context: Context, origen: File, nombre: String, tipo: TipoGaleria): Uri {
        val dir = File(Environment.getExternalStoragePublicDirectory(if (tipo == TipoGaleria.Video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES), CARPETA)
        dir.mkdirs()
        val destino = File(dir, nombre)
        try { origen.copyTo(destino, overwrite = true) } catch (e: Exception) { destino.delete(); throw e }
        MediaScannerConnection.scanFile(context, arrayOf(destino.absolutePath), arrayOf(tipo.mime), null)
        return Uri.fromFile(destino)
    }
}
