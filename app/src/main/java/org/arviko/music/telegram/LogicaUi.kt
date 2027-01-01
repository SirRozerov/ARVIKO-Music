package org.arviko.music.telegram

import java.text.Normalizer
import org.arviko.music.descargas.sinEspacio
import kotlin.math.ceil

/** Texto corto para una cuenta atrás: «45 s», «1 min 05 s», «2 h 03 min». */
fun textoEspera(segundos: Int): String {
    val s = segundos.coerceAtLeast(0)
    return when {
        s < 60 -> "$s s"
        s < 3600 -> "${s / 60} min %02d s".format(s % 60)
        else -> "${s / 3600} h %02d min".format(s % 3600 / 60)
    }
}

/** Segundos que faltan hasta [finMs], redondeando hacia arriba para no mostrar 0 s con la espera aún activa. */
fun segundosRestantes(finMs: Long, ahoraMs: Long): Int = ceil((finMs - ahoraMs) / 1000.0).toInt().coerceAtLeast(0)

fun bytesLegibles(bytes: Long): String = when {
    bytes < 1024 * 1024 -> "${maxOf(1L, (bytes + 1023) / 1024)} KB"
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(java.util.Locale.forLanguageTag("es"), bytes / 1048576.0)
    else -> "%.2f GB".format(java.util.Locale.forLanguageTag("es"), bytes / 1073741824.0)
}

/** «2,1 de 3,4 MB», con la misma unidad en los dos números. */
fun avanceLegible(bajado: Long, total: Long): String {
    if (total <= 0L) return bytesLegibles(bajado)
    val (divisor, unidad) = if (total >= 1024 * 1024) 1048576.0 to "MB" else 1024.0 to "KB"
    val forma = if (unidad == "MB") "%.1f de %.1f %s" else "%.0f de %.0f %s"
    return forma.format(java.util.Locale.forLanguageTag("es"), bajado / divisor, total / divisor, unidad)
}

fun tamanoTotal(audios: Collection<AudioTg>): Long = audios.sumOf { it.tamanoBytes.coerceAtLeast(0L) }

/** «≈ 12,3 MB»; si algún audio no dice su tamaño se avisa de que el total es mínimo. */
fun textoTamanoTotal(audios: Collection<AudioTg>): String {
    val base = "≈ ${bytesLegibles(tamanoTotal(audios))}"
    return if (audios.any { it.tamanoBytes <= 0L }) "$base o más" else base
}

private fun sinAcentos(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

fun filtrarChats(chats: List<ChatTg>, texto: String): List<ChatTg> {
    val q = sinAcentos(texto.trim())
    return if (q.isEmpty()) chats else chats.filter { sinAcentos(it.titulo).contains(q) }
}

/** Cada palabra puede estar en el título, el artista o el nombre del archivo, en cualquier orden. */
fun filtrarAudios(audios: List<AudioTg>, texto: String): List<AudioTg> {
    val palabras = sinAcentos(texto).split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (palabras.isEmpty()) return audios
    return audios.filter { a -> sinAcentos("${a.titulo} ${a.artista} ${a.nombreArchivo}").let { donde -> palabras.all(donde::contains) } }
}

fun juntarAudios(unos: List<AudioTg>, otros: List<AudioTg>): List<AudioTg> =
    (unos + otros).distinctBy(::claveDe).sortedByDescending { it.mensajeId }

fun inicialDe(titulo: String): String =
    titulo.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "#"

/** Solo se puede elegir lo que aún no está en la biblioteca. */
fun elegiblesParaBajar(audios: List<AudioTg>, descargadas: Set<ClaveAudio>): List<AudioTg> =
    audios.filter { ClaveAudio(it.chatId, it.mensajeId) !in descargadas }

fun claveDe(a: AudioTg) = ClaveAudio(a.chatId, a.mensajeId)

/** Un corte de red o un fallo del servidor se arregla solo; un error de la cuenta o del archivo, no. */
fun valeReintentar(e: Throwable, intento: Int, maximo: Int = 5): Boolean =
    intento < maximo && !sinEspacio(e) && (e is java.io.IOException || (e is ErrorTelegram && e.segundosEspera == null && (e.codigo == 0 || e.codigo >= 500)))

enum class AntesDeBajar { BAJAR, PEDIR_CONFIRMACION_DATOS }

fun antesDeBajar(hayWifi: Boolean, datosConfirmados: Boolean) =
    if (hayWifi || datosConfirmados) AntesDeBajar.BAJAR else AntesDeBajar.PEDIR_CONFIRMACION_DATOS

// Entre Android 8 y 9 guardar en la carpeta Música pide permiso en ejecución; desde 10 lo hace MediaStore sin permiso.
fun hacePermisoDeEscritura(sdk: Int, concedido: Boolean) = sdk in 26..28 && !concedido

/** null si no parece un número de teléfono. Devuelve «+» y dígitos. */
fun normalizarTelefono(texto: String): String? {
    val digitos = texto.filter { it.isDigit() }
    if (digitos.length !in 7..15) return null
    if (texto.any { !(it.isDigit() || it in "+ -()") }) return null
    return "+$digitos"
}

data class ErrorUi(val texto: String, val segundosEspera: Int? = null)

fun errorParaMostrar(e: Throwable): ErrorUi {
    val t = e as? ErrorTelegram
    val m = e.message.orEmpty().uppercase()
    val espera = t?.segundosEspera
    return when {
        sinEspacio(e) -> ErrorUi("No queda espacio en el teléfono. Libera un poco y prueba otra vez.")
        e is TelegramNoContesta -> ErrorUi("Telegram está tardando en contestar. Revisa tu internet y toca «Continuar» otra vez.")
        "VERIFICATION_FAILED" in m -> ErrorUi("Telegram pide una comprobación que solo tienen sus apps. Prueba a entrar con el código QR.")
        espera != null -> ErrorUi("Telegram pide esperar un poco antes de volver a intentar.", espera)
        "PHONE_NUMBER_INVALID" in m -> ErrorUi("Ese número no es válido. Escríbelo con el código del país, por ejemplo +53.")
        "PHONE_NUMBER_BANNED" in m -> ErrorUi("Telegram no deja usar ese número.")
        "PHONE_CODE_EXPIRED" in m -> ErrorUi("El código venció. Vuelve a empezar para pedir otro.")
        "CODE_INVALID" in m || "CODE_EMPTY" in m -> ErrorUi("El código no es correcto.")
        "PASSWORD_HASH_INVALID" in m || "PASSWORD_INVALID" in m -> ErrorUi("La clave no es correcta.")
        t?.codigo == 429 -> ErrorUi("Demasiados intentos. Espera un rato y prueba otra vez.")
        "CHAT NOT FOUND" in m || "CHANNEL_PRIVATE" in m || "CHANNEL_INVALID" in m || "CAN'T ACCESS" in m || "HAVE NO ACCESS" in m ->
            ErrorUi("Este chat ya no sale en tu Telegram. Puede que hayas salido de él o que lo hayan borrado.")
        t?.codigo == 401 -> ErrorUi("Tu sesión de Telegram se cerró. Entra otra vez a tu cuenta.")
        t != null && t.codigo >= 500 -> ErrorUi("Telegram está fallando ahora mismo. Prueba otra vez en un rato.")
        t != null && t.codigo != 0 -> ErrorUi("Telegram no lo permitió: «${e.message.orEmpty().take(80)}» (${t.codigo}).")
        else -> ErrorUi("No se pudo. Revisa tu internet y prueba otra vez.")
    }
}
