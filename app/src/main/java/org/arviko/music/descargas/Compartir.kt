package org.arviko.music.descargas

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLEncoder
import java.security.SecureRandom

data class ArchivoCompartido(val titulo: String, val artista: String, val nombre: String, val mime: String, val tamano: Long)

/** De dónde sale cada canción. En el teléfono es MediaStore; en las pruebas, bytes en memoria. */
interface OrigenArchivos {
    val archivos: List<ArchivoCompartido>
    /** Va la propia app y no música: «Recibir» no debe guardarla como si fuera una canción. */
    val esLaApp: Boolean get() = false
    fun abrir(indice: Int): InputStream
}

private const val LETRAS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

fun codigoNuevo(r: SecureRandom = SecureRandom()) = (1..6).map { LETRAS[r.nextInt(LETRAS.length)] }.joinToString("")

/**
 * Servidor pequeño para pasar canciones a otro teléfono en el mismo Wi-Fi o punto de acceso, sin internet.
 * Solo responde a quien tenga el código. El otro teléfono puede usar ARVIKO o cualquier navegador.
 */
class ServidorCompartir(private val origen: OrigenArchivos, val codigo: String = codigoNuevo()) {
    private val fallos = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(MAX_A_LA_VEZ))
    private var socket: ServerSocket? = null
    private val abiertas = java.util.concurrent.ConcurrentHashMap.newKeySet<Socket>()
    var puerto: Int = 0
        private set
    @Volatile var enviados: Int = 0
        private set

    fun arrancar(): Int {
        val s = ServerSocket(0)
        socket = s
        puerto = s.localPort
        alcance.launch {
            while (isActive) {
                val c = try { s.accept() } catch (_: SocketException) { break }
                // Si el otro teléfono corta a la mitad, escribir falla: sin atraparlo se cerraba la app entera.
                abiertas += c
                launch { runCatching { atender(c) }; abiertas -= c }
            }
        }
        return puerto
    }

    fun parar() {
        runCatching { socket?.close() }
        alcance.cancel()
        // Cancelar no corta un envío a medias: sin cerrarlo, el otro teléfono seguiría bajando después de salir de la pantalla.
        abiertas.forEach { runCatching { it.close() } }
    }

    private fun atender(c: Socket) = c.use {
        // Los navegadores abren conexiones por adelantado y no dicen nada: esperarlas mucho deja sin sitio a quien sí pide.
        c.soTimeout = 5_000
        val quien = c.inetAddress.hostAddress.orEmpty()
        // El puerto se abre en todas las redes del teléfono, también en los datos móviles y la VPN: solo se atiende a los de casa.
        if (!RedLocal.esDeCasa(quien) || (fallos[quien] ?: 0) >= MAX_FALLOS) return
        val entrada = BufferedInputStream(c.getInputStream())
        val primera = linea(entrada) ?: return
        val cabeceras = HashMap<String, String>()
        var lineas = 0
        while (true) {
            val l = linea(entrada) ?: break
            if (l.isEmpty()) break
            if (++lineas > MAX_CABECERAS) return
            val i = l.indexOf(':')
            if (i > 0) cabeceras[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim()
        }
        val partes = primera.split(' ')
        val metodo = partes.getOrNull(0).orEmpty()
        val ruta = partes.getOrNull(1).orEmpty().substringBefore('?').trim('/').split('/')
        val salida = c.getOutputStream()
        if (metodo != "GET" && metodo != "HEAD") return responder(salida, 405, "text/plain", "No".toByteArray())
        // El icono lo piden solos los navegadores y no es un intento de adivinar el código.
        if (ruta.firstOrNull() != codigo && ruta.firstOrNull() != "favicon.ico") fallos.merge(quien, 1, Int::plus)
        if (ruta.firstOrNull() != codigo) return responder(salida, 404, "text/plain; charset=utf-8", "Código incorrecto".toByteArray())
        val cuerpo = metodo == "GET"
        when (ruta.getOrNull(1)) {
            null, "" -> responder(salida, 200, "text/html; charset=utf-8", pagina().toByteArray(), cuerpo)
            "lista.json" -> responder(salida, 200, "application/json; charset=utf-8", listaJson().toByteArray(), cuerpo)
            "c" -> enviarArchivo(salida, ruta.getOrNull(2)?.toIntOrNull(), cabeceras["range"], cuerpo)
            else -> responder(salida, 404, "text/plain", "No".toByteArray(), cuerpo)
        }
    }

    private fun enviarArchivo(salida: OutputStream, indice: Int?, rango: String?, cuerpo: Boolean) {
        val a = indice?.let { origen.archivos.getOrNull(it) } ?: return responder(salida, 404, "text/plain", "No".toByteArray(), cuerpo)
        val pedido = rango?.let { Regex("bytes=(\\d{1,18})-(\\d{0,18})").matchEntire(it.trim()) }
        val desde = pedido?.groupValues?.get(1)?.toLong() ?: 0L
        val hasta = (pedido?.groupValues?.get(2)?.toLongOrNull() ?: Long.MAX_VALUE).coerceAtMost(a.tamano - 1)
        if (desde > 0 && (desde >= a.tamano || hasta < desde)) {
            salida.write("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */${a.tamano}\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
            return salida.flush()
        }
        val parcial = desde > 0 || hasta < a.tamano - 1
        val largo = hasta - desde + 1
        val cab = buildString {
            append(if (parcial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
            append("Content-Type: ${a.mime}\r\n")
            append("Content-Length: $largo\r\n")
            if (parcial) append("Content-Range: bytes $desde-$hasta/${a.tamano}\r\n")
            append("Accept-Ranges: bytes\r\n")
            append("Content-Disposition: attachment; filename*=UTF-8''${URLEncoder.encode(a.nombre, "UTF-8").replace("+", "%20")}\r\n")
            append("Connection: close\r\n\r\n")
        }
        salida.write(cab.toByteArray())
        if (!cuerpo) return salida.flush()
        origen.abrir(indice).use { e ->
            var saltar = desde
            // skip() puede quedarse corto; si no se llega al punto pedido, se leen y tiran bytes hasta llegar.
            while (saltar > 0) {
                val n = e.skip(saltar).takeIf { it > 0 } ?: if (e.read() < 0) throw java.io.IOException("Archivo más corto de lo esperado") else 1L
                saltar -= n
            }
            val trozo = ByteArray(64 * 1024)
            var quedan = largo
            while (quedan > 0) {
                val n = e.read(trozo, 0, minOf(quedan, trozo.size.toLong()).toInt())
                if (n < 0) break
                salida.write(trozo, 0, n)
                quedan -= n
            }
        }
        salida.flush()
        if (!parcial) enviados++
    }

    fun listaJson(): String = Json.escribir(if (origen.esLaApp) emptyList<Any>() else origen.archivos.mapIndexed { i, a ->
        mapOf("n" to i, "titulo" to a.titulo, "artista" to a.artista, "nombre" to a.nombre, "mime" to a.mime, "tamano" to a.tamano)
    })

    private fun pagina(): String {
        fun e(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        val filas = origen.archivos.mapIndexed { i, a ->
            val mb = "%.1f MB".format(a.tamano / 1048576.0)
            """<a class="c" href="/$codigo/c/$i" download="${e(a.nombre)}"><b>${e(a.titulo)}</b><span>${e(a.artista)} · $mb</span></a>"""
        }.joinToString("\n")
        val total = "%.1f MB".format(origen.archivos.sumOf { it.tamano } / 1048576.0)
        return """<!doctype html><html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>ARVIKO Music</title><style>
body{margin:0;background:#000;color:#f3f1ff;font-family:system-ui,sans-serif;padding:16px}
h1{font-size:22px;margin:4px 0}p{color:#ababb6}
.c{display:block;background:#0e0e11;border-radius:16px;padding:14px;margin:8px 0;color:#f3f1ff;text-decoration:none}
.c span{display:block;color:#ababb6;font-size:14px;margin-top:4px}.c:active{background:#0a6cff}
</style></head><body><h1>ARVIKO Music</h1>
<p>${if (origen.esLaApp) "Toca abajo para bajar la app y después ábrela. Android te pedirá permiso para instalarla: es normal en las apps que no vienen de una tienda." else "${if (origen.archivos.size == 1) "1 canción" else "${origen.archivos.size} canciones"} · $total. Toca cada una para guardarla. Si tienes ARVIKO Music, usa «Recibir» y se bajan todas juntas."}</p>
$filas</body></html>"""
    }

    private fun responder(salida: OutputStream, codigo: Int, tipo: String, datos: ByteArray, cuerpo: Boolean = true) {
        val texto = when (codigo) { 200 -> "OK"; 404 -> "Not Found"; 405 -> "Method Not Allowed"; else -> "Error" }
        salida.write("HTTP/1.1 $codigo $texto\r\nContent-Type: $tipo\r\nContent-Length: ${datos.size}\r\nConnection: close\r\n\r\n".toByteArray())
        if (cuerpo) salida.write(datos)
        salida.flush()
    }

    private fun linea(e: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val c = e.read()
            if (c < 0) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(c.toChar())
            if (sb.length > 8192) return null
        }
    }

    companion object {
        internal const val MAX_FALLOS = 30
        private const val MAX_CABECERAS = 100
        // Uno espera llamadas y el resto atiende: sin tope, alguien en el mismo Wi-Fi podía dejar la app sin hilos abriendo conexiones.
        private const val MAX_A_LA_VEZ = 13

        /** Direcciones de este teléfono en el Wi-Fi o en su punto de acceso. */
        fun direcciones(): List<String> = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { i -> i.inetAddresses.toList().filterIsInstance<Inet4Address>().map { i.name to it.hostAddress.orEmpty() } }
                .filter { (_, ip) -> RedLocal.esDeCasa(ip) }
                .sortedBy { (nombre, _) -> if (nombre.startsWith("wlan") || nombre.startsWith("ap") || nombre.startsWith("swlan")) 0 else 1 }
                .map { it.second }
                .distinct()
        }.getOrDefault(emptyList())
    }
}

data class ArchivoRemoto(val indice: Int, val titulo: String, val artista: String, val nombre: String, val mime: String, val tamano: Long)

object RecibirDeTelefono {
    /** Acepta «192.168.43.1:41234/ABC123», con o sin http://, o el enlace completo del código QR. */
    fun base(texto: String): String? {
        val t = texto.trim().removeSuffix("/").let { if ("://" in it) it else "http://$it" }
        val u = runCatching { java.net.URI(t) }.getOrNull() ?: return null
        val host = u.host ?: return null
        if (u.port <= 0 || !RedLocal.esDeCasa(host)) return null
        val codigo = u.path.trim('/').split('/').firstOrNull()?.uppercase()?.takeIf { it.length == 6 } ?: return null
        return "http://$host:${u.port}/$codigo/"
    }

    fun leerLista(json: String): List<ArchivoRemoto> = (Json.leer(json) as? List<*>).orEmpty().mapNotNull { m ->
        ArchivoRemoto(
            indice = m.campo("n").comoLong()?.toInt() ?: return@mapNotNull null,
            titulo = m.campo("titulo").comoTexto().orEmpty(),
            artista = m.campo("artista").comoTexto().orEmpty(),
            nombre = m.campo("nombre").comoTexto() ?: return@mapNotNull null,
            mime = m.campo("mime").comoTexto() ?: "audio/mpeg",
            tamano = m.campo("tamano").comoLong() ?: -1L,
        )
    }

    suspend fun lista(base: String): List<ArchivoRemoto> = withContext(Dispatchers.IO) { leerLista(BajadaHttp.texto(base + "lista.json")) }

    fun pedido(base: String, a: ArchivoRemoto) = Pedido(
        id = "tel:${a.nombre}|${a.tamano}",
        titulo = a.titulo, artista = a.artista,
        url = base + "c/${a.indice}", mime = a.mime, tamano = a.tamano,
        nombreArchivo = a.nombre, origen = Origen.TELEFONO,
    )
}

