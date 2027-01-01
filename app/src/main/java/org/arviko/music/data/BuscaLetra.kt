package org.arviko.music.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

private val ADORNO = Regex("""[(\[][^)\]]*\b(feat|ft|featuring|with|con|prod|official|oficial|video|audio|visualizer|lyrics?|letra|remaster(ed)?|remasterizad[oa]|hd|hq|4k|explicit)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
private val INVITADO = Regex("""\s(feat|ft|featuring)\b\.?.*$""", RegexOption.IGNORE_CASE)
private val PROPAGANDA = Regex("""@\w+|\b(https?://|www\.|t\.me/)\S+""", RegexOption.IGNORE_CASE)
private val NUMERO_DE_PISTA = Regex("""^\d{1,3}\s*[.\-_]\s+""")
private val ENTRE_ARTISTAS = Regex("""\s*(,|;|/|&|\bfeat\b\.?|\bft\b\.?|\bfeaturing\b|\sx\s)\s*""", RegexOption.IGNORE_CASE)

internal fun separarArtistas(texto: String): List<String> = texto.replace(PROPAGANDA, " ").split(ENTRE_ARTISTAS).map { it.trim(' ', '(', ')', '[', ']') }.filter { it.isNotEmpty() }

/** Con más diferencia que esta, la grabación es otra y las marcas de tiempo irían descolocadas. */
private const val MISMA_GRABACION_S = 3.0

internal class BuscaLetra(private val pedir: (String) -> Pair<Int, String>) {
    sealed interface Hallazgo { class Si(val json: JSONObject) : Hallazgo; data object No : Hallazgo; data object SinRespuesta : Hallazgo }

    fun buscar(song: Song): Hallazgo = try {
        val (titulo, artista) = nombres(song)
        exacta(song) ?: (if (artista.isEmpty()) null else entre("track_name" to titulo, "artist_name" to artista, song = song)) ?: entre("q" to "$artista $titulo".trim(), song = song)
            ?: Hallazgo.No
    } catch (_: java.io.IOException) { Hallazgo.SinRespuesta } catch (_: org.json.JSONException) { Hallazgo.SinRespuesta }

    private fun exacta(song: Song): Hallazgo? =
        respuesta("get", "artist_name" to song.artist, "track_name" to song.title, "album_name" to song.album, "duration" to "${song.durationMs / 1000}")
            ?.let(::JSONObject)?.takeIf(::conTexto)?.let(Hallazgo::Si)

    private fun entre(vararg datos: Pair<String, String>, song: Song): Hallazgo? =
        respuesta("search", *datos)?.let { mejor(JSONArray(it), song) }?.let(Hallazgo::Si)

    /** null si el servicio dice que no existe; lanza si no se pudo preguntar. */
    private fun respuesta(donde: String, vararg datos: Pair<String, String>): String? {
        val (codigo, cuerpo) = pedir("https://lrclib.net/api/$donde?" + datos.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" })
        return when (codigo) { 200 -> cuerpo; 400, 404 -> null; else -> throw java.io.IOException("código $codigo") }
    }

    companion object {
        private fun JSONObject.letra(clave: String) = optString(clave).takeIf { it.isNotBlank() && it != "null" }
        private fun conTexto(j: JSONObject) = j.letra("syncedLyrics") != null || j.letra("plainLyrics") != null

        fun tituloLimpio(t: String) = t.replace(PROPAGANDA, " ").replace(ADORNO, " ").replace(INVITADO, "").replace(NUMERO_DE_PISTA, "").trim(' ', '-', '_', '|').ifEmpty { t }

        /** Título y artista principal. Muchos archivos llevan «Artista - Canción» en el título y nada en el artista. */
        fun nombres(song: Song): Pair<String, String> {
            val titulo = tituloLimpio(song.title)
            val conocido = song.artist.takeUnless { it.isBlank() || it == "Artista desconocido" }?.replace(PROPAGANDA, " ")?.split(ENTRE_ARTISTAS)?.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
            val partes = titulo.split(" - ", limit = 2).map { it.trim() }
            if (partes.size < 2 || partes.any { it.isEmpty() }) return titulo to conocido
            if (conocido.isEmpty()) return partes[1] to partes[0].split(ENTRE_ARTISTAS).first()
            return (if (nombreLimpio(conocido) in nombreLimpio(partes[0])) partes[1] else titulo) to conocido
        }

        fun mejor(lista: JSONArray, song: Song): JSONObject? {
            val (titulo, artista) = nombres(song).let { (t, a) -> nombreLimpio(t) to nombreLimpio(a) }
            val dura = song.durationMs / 1000.0
            fun lejos(j: JSONObject) = if (dura <= 0) Double.MAX_VALUE else abs(j.optDouble("duration", 0.0) - dura)
            val elegida = (0 until lista.length()).mapNotNull(lista::optJSONObject).filter { j ->
                val suArtista = nombreLimpio(j.optString("artistName"))
                conTexto(j) && nombreLimpio(tituloLimpio(j.optString("trackName"))) == titulo &&
                    (if (artista.isEmpty()) lejos(j) <= MISMA_GRABACION_S else " $artista " in " $suArtista " || suArtista.isNotEmpty() && " $suArtista " in " $artista ") &&
                    (dura <= 0 || lejos(j) <= maxOf(30.0, dura / 4))
            }.minWithOrNull(compareBy({ !(lejos(it) <= MISMA_GRABACION_S && it.letra("syncedLyrics") != null) }, ::lejos)) ?: return null
            if (lejos(elegida) <= MISMA_GRABACION_S) return elegida
            val texto = elegida.letra("plainLyrics") ?: Letras.parsear(elegida.letra("syncedLyrics")!!).joinToString("\n") { it.texto }
            return JSONObject().put("plainLyrics", texto)
        }

        private const val MAX_RESPUESTA = 4 * 1024 * 1024

        internal fun leer(entrada: java.io.InputStream): String {
            val salida = java.io.ByteArrayOutputStream(); val trozo = ByteArray(16 * 1024)
            while (true) {
                val n = entrada.read(trozo)
                if (n < 0) return salida.toString("UTF-8")
                salida.write(trozo, 0, n)
                if (salida.size() > MAX_RESPUESTA) throw java.io.IOException("Respuesta demasiado grande")
            }
        }

        fun porInternet(url: String): Pair<Int, String> {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", "ARVIKO-Music")
            return try { c.responseCode.let { it to if (it == 200) c.inputStream.use(::leer) else "" } } finally { c.disconnect() }
        }
    }
}
