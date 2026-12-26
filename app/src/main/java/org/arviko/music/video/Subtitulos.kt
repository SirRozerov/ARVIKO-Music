package org.arviko.music.video

import androidx.media3.common.MimeTypes

internal const val MAXIMO_SUBTITULOS = 5 * 1024 * 1024

internal fun tipoDeSubtitulo(nombre: String): String? = when (nombre.substringAfterLast('.', "").lowercase()) {
    "srt" -> MimeTypes.APPLICATION_SUBRIP
    "vtt" -> MimeTypes.TEXT_VTT
    "ass", "ssa" -> MimeTypes.TEXT_SSA
    else -> null
}

internal fun java.io.InputStream.leerHasta(tope: Int): ByteArray {
    val salida = java.io.ByteArrayOutputStream()
    val trozo = ByteArray(16 * 1024)
    while (salida.size() < tope) {
        val leidos = read(trozo)
        if (leidos < 0) break
        salida.write(trozo, 0, leidos)
    }
    return salida.toByteArray()
}

// Muchos .srt en español vienen en la codificación vieja de Windows y los acentos salían rotos.
internal fun aUtf8(bytes: ByteArray): ByteArray {
    val utf16 = bytes.size >= 2 && ((bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) || (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()))
    if (utf16) return String(bytes, Charsets.UTF_16).toByteArray()
    if (runCatching { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)) }.isSuccess) return bytes
    return String(bytes, charset("windows-1252")).toByteArray()
}

private val MARCA = Regex("""(?:(\d{1,2}):)?(\d{1,2}):(\d{2})([,.])(\d{1,3})""")

/** Mueve los tiempos de un .srt, .vtt o .ass; con [ms] positivo el texto sale más tarde. */
internal fun desplazarSubtitulos(texto: String, ms: Long): String {
    if (ms == 0L) return texto
    return texto.split('\n').joinToString("\n") { linea ->
        val cuantas = if ("-->" in linea || linea.startsWith("Dialogue:")) 2 else 0
        var hechas = 0
        if (cuantas == 0) linea else MARCA.replace(linea) { m ->
            if (hechas++ >= cuantas) return@replace m.value
            val (horas, min, seg, coma, fraccion) = m.destructured
            val t = ((horas.toLongOrNull() ?: 0) * 3_600_000 + min.toLong() * 60_000 + seg.toLong() * 1_000 + fraccion.padEnd(3, '0').toLong() + ms).coerceAtLeast(0)
            val resto = (t % 1000).toString().padStart(3, '0').take(fraccion.length)
            val reloj = "%02d:%02d".format(t / 60_000 % 60, t / 1000 % 60)
            val delante = if (horas.isNotEmpty() || t >= 3_600_000) (t / 3_600_000).toString().padStart(horas.length.coerceAtLeast(1), '0') + ":" else ""
            "$delante$reloj$coma$resto"
        }
    }
}

class GustosDeSubtitulos(context: android.content.Context) {
    private val prefs = context.getSharedPreferences("videos_subtitulos", android.content.Context.MODE_PRIVATE)
    var conSubtitulos: Boolean
        get() = prefs.getBoolean("con", true)
        set(v) = prefs.edit().putBoolean("con", v).apply()
    var letra: LetraSubtitulos
        get() = LetraSubtitulos.entries.firstOrNull { it.name == prefs.getString("letra", null) } ?: LetraSubtitulos.Normal
        set(v) = prefs.edit().putString("letra", v.name).apply()
}

private val ESPANOL = Regex("(^|[^a-z])(es|esp|spa|spanish|espanol|castellano|latino|lat|es-(419|la|mx|es))([^a-z]|$)")

/** El que se llama como el video; si hay varios, el que está en español. También vale el del mismo capítulo escrito de otra forma. */
internal fun elegirSubtitulo(tituloVideo: String, archivos: List<String>): String? {
    val video = sinAcentos(tituloVideo)
    val capitulo = capitulosPosibles(tituloVideo).singleOrNull()?.takeIf { it.seguro }
    fun puntos(archivo: String): Int {
        val nombre = sinAcentos(archivo.substringBeforeLast('.'))
        val resto = nombre.removePrefix(video)
        val delMismo = nombre.startsWith(video) && (resto.isEmpty() || !resto[0].isLetterOrDigit())
        val suyo = if (delMismo || capitulo == null) null else capitulosPosibles(archivo.substringBeforeLast('.')).singleOrNull()
        val delCapitulo = suyo != null && suyo.seguro && suyo.antes == capitulo!!.antes && suyo.temporada == capitulo.temporada && suyo.numero == capitulo.numero
        return when {
            delMismo && resto.isEmpty() -> 5
            delMismo && ESPANOL.containsMatchIn(resto) -> 4
            delMismo -> 3
            delCapitulo && ESPANOL.containsMatchIn(suyo!!.despues) -> 2
            delCapitulo -> 1
            else -> 0
        }
    }
    return archivos.filter { tipoDeSubtitulo(it) != null }.map { it to puntos(it) }.filter { it.second > 0 }.sortedBy { it.first }.maxByOrNull { it.second }?.first
}

internal class SubtituloHallado(val nombre: String, val texto: ByteArray)

/** Busca junto al video y en una carpeta «Subs». Con el permiso de videos, Android deja leer los archivos que reconoce como subtítulos. */
internal fun subtituloDe(context: android.content.Context, v: Video): SubtituloHallado? {
    if (v.externa != null || v.carpeta.isBlank()) return null
    val archivos = android.provider.MediaStore.Files.getContentUri("external")
    val conRuta = android.os.Build.VERSION.SDK_INT >= 29
    @Suppress("DEPRECATION")
    val ruta = if (conRuta) android.provider.MediaStore.Files.FileColumns.RELATIVE_PATH else android.provider.MediaStore.Files.FileColumns.DATA
    val nombre = android.provider.MediaStore.Files.FileColumns.DISPLAY_NAME
    val hallados = HashMap<String, Long>()
    for (carpeta in listOf("", "/Subs", "/Subtitles", "/Subtitulos", "/Subtítulos").map { v.carpeta + it }) {
        val (filtro, valores) = if (conRuta) "$ruta = ?" to arrayOf("$carpeta/") else "$ruta LIKE ? AND $ruta NOT LIKE ?" to arrayOf("$carpeta/%", "$carpeta/%/%")
        val esSubtitulo = listOf("srt", "vtt", "ass", "ssa").joinToString(" OR ") { "${if (conRuta) nombre else ruta} LIKE '%.$it'" }
        context.contentResolver.query(archivos, arrayOf(android.provider.MediaStore.Files.FileColumns._ID, nombre, ruta), "$filtro AND ($esSubtitulo)", valores, null)?.use { c ->
            while (c.moveToNext()) (c.getString(1) ?: c.getString(2).orEmpty().substringAfterLast('/')).let { if (it !in hallados) hallados[it] = c.getLong(0) }
        }
    }
    val elegido = elegirSubtitulo(v.titulo, hallados.keys.toList()) ?: return null
    val bytes = context.contentResolver.openInputStream(android.content.ContentUris.withAppendedId(archivos, hallados.getValue(elegido)))!!.use { it.leerHasta(MAXIMO_SUBTITULOS + 1) }
    return if (bytes.size > MAXIMO_SUBTITULOS) null else SubtituloHallado(elegido, aUtf8(bytes))
}
