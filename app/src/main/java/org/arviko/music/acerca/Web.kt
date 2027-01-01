package org.arviko.music.acerca

import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Lo que responde la web de ARVIKO. [cuerpo] es null si falló o pesaba más de lo permitido; [fecha], la hora del servidor o 0. */
internal class Respuesta(val http: Int, val cuerpo: ByteArray?, val fecha: Long) { val texto get() = cuerpo?.toString(Charsets.UTF_8) }

/** Pide algo a la web de ARVIKO sin datos de la persona y sin seguir desvíos. Lanza si no hay conexión. */
internal object Web {
    fun pedir(url: String, maximo: Int, acepta: String = "application/json", soloCabecera: Boolean = false): Respuesta {
        require(url.startsWith("https://"))
        val con = URL(url).openConnection() as HttpsURLConnection
        try {
            con.connectTimeout = 10_000; con.readTimeout = 10_000
            con.instanceFollowRedirects = false; con.useCaches = false
            if (soloCabecera) con.requestMethod = "HEAD"
            con.setRequestProperty("User-Agent", "ARVIKO-Music")
            con.setRequestProperty("Accept", acepta)
            con.setRequestProperty("Cache-Control", "no-cache")
            val http = con.responseCode
            val cuerpo = if (http in 200..299 && !soloCabecera) con.inputStream.use { ent ->
                val salida = ByteArrayOutputStream(); val buf = ByteArray(8192)
                while (salida.size() <= maximo) { val n = ent.read(buf); if (n < 0) break; salida.write(buf, 0, n) }
                salida.toByteArray().takeIf { it.size <= maximo }
            } else null
            return Respuesta(http, cuerpo, con.date)
        } finally { con.disconnect() }
    }
}
