package org.arviko.music.acerca

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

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

    fun interpretar(http: Int, cuerpo: String?, codigoInstalado: Int?): EstadoActualizacion {
        if (http == 404) return EstadoActualizacion.SinPublicar
        if (http !in 200..299 || cuerpo == null) return EstadoActualizacion.NoSePudo("la web respondió algo inesperado ($http)")
        val j = runCatching { JSONObject(cuerpo) }.getOrNull() ?: return EstadoActualizacion.NoSePudo("el archivo de versión no se entiende")
        val codigo = j.optInt("versionCode", -1)
        val nombre = j.optString("versionName").take(40)
        val url = j.optString("url")
        val sha = j.optString("sha256").lowercase()
        if (codigo <= 0 || nombre.isBlank()) return EstadoActualizacion.NoSePudo("el archivo de versión está incompleto")
        if (codigoInstalado == null) return EstadoActualizacion.NoSePudo("no pude leer qué versión tienes instalada")
        if (codigo <= codigoInstalado) return EstadoActualizacion.AlDia
        if (!enlaceSeguro(url) || !SHA.matches(sha)) return EstadoActualizacion.NoSePudo("la versión publicada no trae un enlace seguro")
        return EstadoActualizacion.Nueva(VersionPublicada(codigo, nombre, url, j.optString("notas").take(2000), sha))
    }

    suspend fun buscar(urlVersion: String, codigoInstalado: Int?): EstadoActualizacion = withContext(Dispatchers.IO) {
        if (urlVersion.isBlank()) return@withContext EstadoActualizacion.SinPublicar
        if (!urlVersion.startsWith("https://")) return@withContext EstadoActualizacion.NoSePudo("dirección no segura")
        runCatching {
            val r = Web.pedir(urlVersion, MAX_RESPUESTA)
            interpretar(r.http, r.texto, codigoInstalado)
        }.getOrElse { EstadoActualizacion.NoSePudo("sin conexión con la web de ARVIKO") }
    }
}

/** Versión nueva vista al abrir la app, al volver a ella o con el botón. Sin el botón se mira como mucho cada 3 h y sin molestar si falla. */
object VersionNueva {
    const val HORAS_ENTRE_APERTURAS = 3
    const val MINUTOS_TRAS_FALLO = 5
    const val DIAS_ESCONDIDA = 3
    private fun prefs(c: Context) = c.getSharedPreferences("version_nueva", Context.MODE_PRIVATE)

    // Una marca del futuro es un reloj que se atrasó: si contara, la espera podría durar años.
    private fun yaPaso(espera: Long, desde: Long, ahora: Long) = desde <= 0 || ahora < desde || ahora - desde >= espera

    fun tocaMirar(ultimaMs: Long, ahora: Long) = yaPaso(HORAS_ENTRE_APERTURAS * 3_600_000L, ultimaMs, ahora)

    fun guardar(c: Context, v: VersionPublicada) {
        prefs(c).edit().putInt("codigo", v.codigo).putString("nombre", v.nombre).putString("url", v.url).apply()
    }

    fun pendiente(c: Context, instalada: Int?, ahora: Long = System.currentTimeMillis()): Pair<String, String>? {
        val p = prefs(c)
        val codigo = p.getInt("codigo", 0)
        if (instalada == null || codigo <= instalada) return null
        if (codigo <= p.getInt("descartada", 0) && !yaPaso(DIAS_ESCONDIDA * 86_400_000L, p.getLong("descartada_ms", 0L), ahora)) return null
        val url = p.getString("url", null)?.takeIf(Actualizacion::enlaceSeguro) ?: return null
        return (p.getString("nombre", null) ?: return null) to url
    }

    fun descartar(c: Context, ahora: Long = System.currentTimeMillis()) {
        prefs(c).edit().putInt("descartada", prefs(c).getInt("codigo", 0)).putLong("descartada_ms", ahora).apply()
    }

    fun vaAMirar(c: Context, activo: Boolean, redPermitida: Boolean, ahora: Long = System.currentTimeMillis()) =
        activo && redPermitida && Enlaces.URL_VERSION.isNotBlank() && tocaMirar(prefs(c).getLong("ultima_ms", 0L), ahora) &&
            yaPaso(MINUTOS_TRAS_FALLO * 60_000L, prefs(c).getLong("fallo_ms", 0L), ahora)

    suspend fun alAbrir(c: Context, codigoInstalado: Int?, activo: Boolean, redPermitida: Boolean, ahora: Long = System.currentTimeMillis(), buscar: suspend () -> EstadoActualizacion = { Actualizacion.buscar(Enlaces.URL_VERSION, codigoInstalado) }): Boolean {
        if (!vaAMirar(c, activo, redPermitida, ahora)) return false
        val r = buscar()
        if (r is EstadoActualizacion.Nueva) guardar(c, r.v)
        prefs(c).edit().putLong(if (r is EstadoActualizacion.NoSePudo) "fallo_ms" else "ultima_ms", ahora).apply()
        return r is EstadoActualizacion.Nueva
    }
}
