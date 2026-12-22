package org.arviko.music.acerca

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class VersionPublicada(val codigo: Int, val nombre: String, val url: String, val notas: String, val sha256: String)

sealed interface EstadoActualizacion {
    data class Nueva(val v: VersionPublicada) : EstadoActualizacion
    data object AlDia : EstadoActualizacion
    data object SinPublicar : EstadoActualizacion
    data class NoSePudo(val motivo: String) : EstadoActualizacion
}

/** Un GET por HTTPS al version.json, sin datos de la persona. No descarga ni instala: abre el enlace en el navegador. */
object Actualizacion {
    const val MAX_RESPUESTA = 64 * 1024
    private val SHA = Regex("[0-9a-fA-F]{64}")

    fun enlaceSeguro(url: String): Boolean {
        if (url.any { it.isWhitespace() } || ".." in url || '@' in url) return false
        return Enlaces.PREFIJOS_DESCARGA.any(url::startsWith)
    }

    fun interpretar(http: Int, cuerpo: String?, codigoInstalado: Int): EstadoActualizacion {
        if (http == 404) return EstadoActualizacion.SinPublicar
        if (http !in 200..299 || cuerpo == null) return EstadoActualizacion.NoSePudo("la web respondió algo inesperado ($http)")
        val j = runCatching { JSONObject(cuerpo) }.getOrNull() ?: return EstadoActualizacion.NoSePudo("el archivo de versión no se entiende")
        val codigo = j.optInt("versionCode", -1)
        val nombre = j.optString("versionName").take(40)
        val url = j.optString("url")
        val sha = j.optString("sha256").lowercase()
        if (codigo <= 0 || nombre.isBlank()) return EstadoActualizacion.NoSePudo("el archivo de versión está incompleto")
        if (codigo <= codigoInstalado) return EstadoActualizacion.AlDia
        if (!enlaceSeguro(url) || !SHA.matches(sha)) return EstadoActualizacion.NoSePudo("la versión publicada no trae un enlace seguro")
        return EstadoActualizacion.Nueva(VersionPublicada(codigo, nombre, url, j.optString("notas").take(2000), sha))
    }

    suspend fun buscar(urlVersion: String, codigoInstalado: Int): EstadoActualizacion = withContext(Dispatchers.IO) {
        if (urlVersion.isBlank()) return@withContext EstadoActualizacion.SinPublicar
        if (!urlVersion.startsWith("https://")) return@withContext EstadoActualizacion.NoSePudo("dirección no segura")
        runCatching {
            val con = URL(urlVersion).openConnection() as HttpsURLConnection
            try {
                con.connectTimeout = 10_000; con.readTimeout = 10_000
                con.instanceFollowRedirects = false; con.useCaches = false
                con.setRequestProperty("User-Agent", "ARVIKO-Music")
                con.setRequestProperty("Accept", "application/json")
                val http = con.responseCode
                val cuerpo = if (http in 200..299) con.inputStream.use { ent ->
                    val salida = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    while (salida.size() <= MAX_RESPUESTA) { val n = ent.read(buf); if (n < 0) break; salida.write(buf, 0, n) }
                    if (salida.size() > MAX_RESPUESTA) null else salida.toString("UTF-8")
                } else null
                interpretar(http, cuerpo, codigoInstalado)
            } finally { con.disconnect() }
        }.getOrElse { EstadoActualizacion.NoSePudo("sin conexión con la web de ARVIKO") }
    }
}

/** Versión nueva vista al abrir la app o con el botón. Al abrir se mira como mucho cada 3 h y sin molestar si falla. */
object VersionNueva {
    const val HORAS_ENTRE_APERTURAS = 3
    private fun prefs(c: Context) = c.getSharedPreferences("version_nueva", Context.MODE_PRIVATE)

    fun tocaMirar(ultimaMs: Long, ahora: Long) = ultimaMs <= 0 || ahora < ultimaMs || ahora - ultimaMs >= HORAS_ENTRE_APERTURAS * 3_600_000L

    fun guardar(c: Context, v: VersionPublicada) {
        prefs(c).edit().putInt("codigo", v.codigo).putString("nombre", v.nombre).putString("url", v.url).apply()
    }

    fun pendiente(c: Context, instalada: Int): Pair<String, String>? {
        val p = prefs(c)
        val codigo = p.getInt("codigo", 0)
        if (codigo <= instalada || codigo <= p.getInt("descartada", 0)) return null
        val url = p.getString("url", null)?.takeIf(Actualizacion::enlaceSeguro) ?: return null
        return (p.getString("nombre", null) ?: return null) to url
    }

    fun descartar(c: Context) { prefs(c).edit().putInt("descartada", prefs(c).getInt("codigo", 0)).apply() }

    suspend fun alAbrir(c: Context, codigoInstalado: Int, activo: Boolean, redPermitida: Boolean, ahora: Long = System.currentTimeMillis()): Boolean {
        if (!activo || Enlaces.URL_VERSION.isBlank() || !redPermitida) return false
        if (!tocaMirar(prefs(c).getLong("ultima_ms", 0L), ahora)) return false
        prefs(c).edit().putLong("ultima_ms", ahora).apply()
        val r = Actualizacion.buscar(Enlaces.URL_VERSION, codigoInstalado) as? EstadoActualizacion.Nueva ?: return false
        guardar(c, r.v)
        return true
    }
}
