package org.arviko.music.acerca

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/** Un artista que ARVIKO recomienda. Los enlaces ya vienen comprobados: solo https y solo de esos sitios. */
data class Artista(val nombre: String, val descripcion: String = "", val foto: String? = null, val telegram: String? = null, val youtube: String? = null, val instagram: String? = null, val spotify: String? = null, val muestras: List<Muestra> = emptyList()) {
    /** Nombre público de su canal, sin arroba. */
    val canal: String? get() = telegram?.substringAfterLast('/')
}

/** Una canción que el artista deja oír sin Telegram. [bytes] es 0 si la lista no dice cuánto pesa. */
data class Muestra(val titulo: String, val url: String, val bytes: Long = 0)

/** La lista llega de la web junto a version.json; dentro de la app va una copia para cuando no hay internet. */
object ArtistasRecomendados {
    const val MAX_LISTA = 64 * 1024
    const val MAX_FOTO = 300 * 1024
    const val MAX_ARTISTAS = 40
    const val MAX_MUESTRAS = 3
    private val TELEGRAM = Regex("https://t\\.me/([A-Za-z][A-Za-z0-9_]{3,31})/?")
    private val YOUTUBE = Regex("https://(www\\.|music\\.)?(youtube\\.com|youtu\\.be)/[A-Za-z0-9@_./?=&%-]{1,200}")
    private val INSTAGRAM = Regex("https://(www\\.)?instagram\\.com/[A-Za-z0-9_.]{1,30}/?")
    private val SPOTIFY = Regex("https://open\\.spotify\\.com/artist/[A-Za-z0-9]{22}")
    private val FOTO = Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,60}\\.(jpg|png|webp)")
    private val CARPETA_DE_FOTOS get() = Enlaces.WEB + "music/artistas/"
    private val MUESTRA = Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,80}\\.(mp3|m4a)")
    private val CARPETA_DE_MUESTRAS get() = Enlaces.WEB + "music/muestras/"
    private val turno = Mutex()

    private val _lista = MutableStateFlow<List<Artista>>(emptyList())
    val lista: StateFlow<List<Artista>> = _lista
    /** Sube cuando llega una foto nueva, para volver a mirarlas. */
    val fotos = MutableStateFlow(0)

    /** null si el archivo no se entiende: entonces se queda la lista de antes. Una fila mala se salta sin perder las demás. */
    fun interpretar(texto: String?): List<Artista>? {
        val filas = runCatching { JSONObject(texto.orEmpty()).getJSONArray("artistas") }.getOrNull() ?: return null
        val buenas = (0 until filas.length()).mapNotNull { i ->
            val o = filas.optJSONObject(i) ?: return@mapNotNull null
            val nombre = limpio(o, "nombre", 60)
            val a = Artista(nombre, limpio(o, "descripcion", 600), foto(o.optString("foto")), TELEGRAM.matchEntire(o.optString("telegram"))?.let { "https://t.me/" + it.groupValues[1] },
                o.optString("youtube").takeIf(YOUTUBE::matches), o.optString("instagram").takeIf(INSTAGRAM::matches), o.optString("spotify").takeIf(SPOTIFY::matches), muestras(o))
            a.takeIf { nombre.isNotEmpty() && ((it.telegram ?: it.youtube ?: it.instagram ?: it.spotify) != null || it.muestras.isNotEmpty()) }
        }.distinctBy { it.nombre.lowercase() }.take(MAX_ARTISTAS)
        return if (buenas.isEmpty() && filas.length() > 0) null else buenas
    }

    private fun limpio(o: JSONObject, campo: String, maximo: Int) = o.optString(campo).replace(Regex("[\\p{Cntrl}\\p{Z}]+"), " ").trim().take(maximo)

    /** Vale el nombre del archivo o su dirección completa en la web de ARVIKO; de ningún otro sitio. */
    fun foto(texto: String): String? = texto.removePrefix(CARPETA_DE_FOTOS).takeIf(FOTO::matches)?.let { CARPETA_DE_FOTOS + it }

    private fun muestras(o: JSONObject): List<Muestra> {
        val filas = o.optJSONArray("muestras") ?: return emptyList()
        return (0 until filas.length()).mapNotNull { i ->
            val m = filas.optJSONObject(i) ?: return@mapNotNull null
            val titulo = limpio(m, "titulo", 100)
            val url = CARPETA_DE_MUESTRAS + m.optString("archivo").removePrefix(CARPETA_DE_MUESTRAS)
            Muestra(titulo, url, m.optLong("bytes").coerceAtLeast(0)).takeIf { titulo.isNotEmpty() && esMuestra(url) }
        }.distinctBy { it.url }.take(MAX_MUESTRAS)
    }

    fun esMuestra(url: String) = url.startsWith(CARPETA_DE_MUESTRAS) && MUESTRA.matches(url.removePrefix(CARPETA_DE_MUESTRAS))

    /** La fila de Inicio enseña otras caras cada día; en su pantalla se respeta el orden de la lista. */
    fun delDia(lista: List<Artista>, dia: Long): List<Artista> = lista.shuffled(java.util.Random(dia))

    private fun carpeta(c: Context) = File(c.filesDir, "artistas").apply { mkdirs() }
    private fun guardada(c: Context) = File(carpeta(c), "artistas.json")
    fun archivoDe(c: Context, a: Artista): File? = a.foto?.let { File(carpeta(c), it.substringAfterLast('/')) }

    suspend fun leer(c: Context) = withContext(Dispatchers.IO) {
        _lista.value = interpretar(runCatching { guardada(c).readText() }.getOrNull())
            ?: interpretar(runCatching { c.assets.open("artistas.json").bufferedReader().use { it.readText() } }.getOrNull()).orEmpty()
        // Las fotos que trae la app se copian una vez, para que se vean también sin internet.
        for (a in _lista.value) archivoDe(c, a)?.takeIf { !it.exists() }?.let { f -> runCatching { cambiar(f, c.assets.open("artistas/${f.name}").use { it.readBytes() }); fotos.value++ } }
    }

    /** Se llama solo cuando la app ya mira si hay versión nueva. Si algo falla no se avisa: vale lo que había. */
    suspend fun ponerAlDia(c: Context) = ponerAlDia(c) { url, max, acepta -> Web.pedir(url, max, acepta) }

    internal suspend fun ponerAlDia(c: Context, pedir: (String, Int, String) -> Respuesta) = withContext(Dispatchers.IO) { turno.withLock {
        val url = Enlaces.URL_ARTISTAS
        if (url.isBlank()) return@withLock
        try {
            val texto = pedir(url, MAX_LISTA, "application/json").texto ?: return@withLock
            val nueva = interpretar(texto) ?: return@withLock
            cambiar(guardada(c), texto.toByteArray())
            _lista.value = nueva
            val valen = nueva.mapNotNull { archivoDe(c, it)?.name }.toSet() + guardada(c).name
            carpeta(c).listFiles()?.filter { it.name !in valen }?.forEach { it.delete() }
            for (a in nueva) bajarFoto(c, a, pedir)
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    } }

    private fun bajarFoto(c: Context, a: Artista, pedir: (String, Int, String) -> Respuesta) {
        val f = archivoDe(c, a) ?: return
        if (f.exists()) return
        cambiar(f, runCatching { pedir(a.foto!!, MAX_FOTO, "image/*").cuerpo }.getOrNull() ?: return)
        fotos.value++
    }

    // Se escribe aparte y se cambia de golpe: si se apaga el teléfono a medias, queda la de antes entera.
    private fun cambiar(f: File, datos: ByteArray) {
        val nuevo = File(f.path + ".nuevo"); nuevo.writeBytes(datos)
        if (!nuevo.renameTo(f)) nuevo.delete()
    }
}
