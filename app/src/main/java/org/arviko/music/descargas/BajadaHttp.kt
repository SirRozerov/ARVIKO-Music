package org.arviko.music.descargas

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class ErrorHttp(val codigo: Int) : IOException("El servidor respondió $codigo")

/** Un 404, un 403 o una clave mala no se arreglan esperando: no tiene sentido reintentar. */
fun esPermanente(e: Throwable) = e is ErrorRed || sinEspacio(e) || e is SecurityException || e is IllegalArgumentException || e is ErrorHttp && e.codigo in 400..499 && e.codigo != 408 && e.codigo != 429

fun sinEspacio(e: Throwable): Boolean = generateSequence(e) { it.cause }.take(5).any { it.message?.contains("ENOSPC") == true }

object BajadaHttp {
    private const val AGENTE = "ARVIKO-Music (Android)"
    private const val MAX_SALTOS = 6

    /**
     * Abre [url] siguiendo redirecciones a mano: HttpURLConnection no salta de http a https.
     */
    fun abrir(url: String, metodo: String = "GET", desde: Long = 0L, cabeceras: Map<String, String> = emptyMap()): HttpURLConnection {
        var actual = URL(url)
        repeat(MAX_SALTOS) {
            if (actual.protocol != "https" && actual.protocol != "http") throw ErrorRed("Dirección no válida")
            // Sin cifrado solo dentro de casa: en internet todo va por https aunque un servidor redirija a http.
            if (actual.protocol == "http" && !RedLocal.esDeCasa(actual.host)) throw ErrorRed("El servidor no usa cifrado y no está en tu casa")
            val con = (actual.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = metodo
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", AGENTE)
                setRequestProperty("Accept-Encoding", "identity")
                if (desde > 0) setRequestProperty("Range", "bytes=$desde-")
                // Las cabeceras privadas no se mandan a otro servidor aunque este redirija allí.
                if (mismoServidor(URL(url), actual)) cabeceras.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val codigo = con.responseCode
            if (codigo in 300..399 && codigo != 304) {
                val destino = con.getHeaderField("Location") ?: throw ErrorHttp(codigo)
                con.disconnect()
                actual = URL(actual, destino)
                return@repeat
            }
            return con
        }
        throw IOException("Demasiadas redirecciones")
    }

    private fun puerto(u: URL) = if (u.port > 0) u.port else u.defaultPort

    /** Mismo equipo y mismo puerto, o el paso de http a https en ese mismo equipo; nunca de https a http. */
    fun mismoServidor(original: URL, destino: URL): Boolean =
        original.host.equals(destino.host, ignoreCase = true) &&
            (original.protocol == destino.protocol && puerto(original) == puerto(destino) || original.protocol == "http" && destino.protocol == "https")

    suspend fun texto(url: String, maxBytes: Int = 8 * 1024 * 1024, cabeceras: Map<String, String> = emptyMap()): String = withContext(Dispatchers.IO) {
        val con = abrir(url, cabeceras = cabeceras)
        try {
            if (con.responseCode !in 200..299) throw ErrorHttp(con.responseCode)
            val bytes = con.inputStream.use { leerHasta(it, maxBytes) }
            String(bytes, Charsets.UTF_8)
        } finally { con.disconnect() }
    }

    /** Tamaño en bytes sin bajar el archivo; -1 si el servidor no lo dice. */
    suspend fun tamano(url: String, cabeceras: Map<String, String> = emptyMap()): Long = withContext(Dispatchers.IO) {
        runCatching {
            val con = abrir(url, "HEAD", cabeceras = cabeceras)
            try { if (con.responseCode in 200..299) con.contentLengthLong else -1L } finally { con.disconnect() }
        }.getOrDefault(-1L)
    }

    /**
     * Baja [url] a [destino]. Si [destino] ya tiene un trozo, pide solo lo que falta.
     * Si la conexión se corta lanza IOException y el trozo queda para la próxima vez.
     * [alProgreso] recibe bytes bajados y total (-1 si no se sabe).
     */
    suspend fun bajar(url: String, destino: File, cabeceras: Map<String, String> = emptyMap(), alProgreso: (Long, Long) -> Unit = { _, _ -> }): Long = withContext(Dispatchers.IO) {
        destino.parentFile?.mkdirs()
        val ya = if (destino.exists()) destino.length() else 0L
        val con = abrir(url, desde = ya, cabeceras = cabeceras)
        try {
            val codigo = con.responseCode
            if (codigo == 416 && ya > 0) {
                // Si el servidor dice su tamaño y no es el del trozo guardado, ese trozo está mal (sin el dato, se da por bueno como antes).
                val real = totalDe(con.getHeaderField("Content-Range"))
                if (real != null && real != ya) {
                    destino.delete()
                    throw IOException("El trozo guardado no cuadra con el servidor")
                }
                alProgreso(ya, ya)
                return@withContext ya
            }
            if (codigo !in 200..299) throw ErrorHttp(codigo)
            val seguir = codigo == 206 && ya > 0
            // Si el servidor devuelve otro trozo que el pedido, pegarlo dejaría el archivo roto: se empieza de cero.
            if (seguir && inicioDe(con.getHeaderField("Content-Range")) != ya) {
                destino.delete()
                throw IOException("El servidor mandó otro trozo")
            }
            var bajado = if (seguir) ya else 0L
            val total = totalDe(con.getHeaderField("Content-Range"))
                ?: con.contentLengthLong.takeIf { it >= 0 }?.let { it + bajado }
                ?: -1L
            alProgreso(bajado, total)
            con.inputStream.use { entrada ->
                FileOutputStream(destino, seguir).use { salida ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = entrada.read(buf)
                        if (n < 0) break
                        salida.write(buf, 0, n)
                        bajado += n
                        alProgreso(bajado, total)
                    }
                }
            }
            if (total > 0 && bajado < total) throw IOException("La conexión se cortó")
            if (total > 0 && bajado > total) { destino.delete(); throw IOException("Llegaron más datos de los anunciados") }
            bajado
        } finally { con.disconnect() }
    }

    fun inicioDe(contentRange: String?): Long? =
        contentRange?.trim()?.removePrefix("bytes")?.trim()?.substringBefore('-')?.trim()?.toLongOrNull()

    fun totalDe(contentRange: String?): Long? =
        contentRange?.substringAfterLast('/', "")?.trim()?.toLongOrNull()

    private fun leerHasta(entrada: java.io.InputStream, max: Int): ByteArray {
        val salida = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = entrada.read(buf)
            if (n < 0) break
            salida.write(buf, 0, n)
            if (salida.size() > max) throw IOException("Respuesta demasiado grande")
        }
        return salida.toByteArray()
    }
}
