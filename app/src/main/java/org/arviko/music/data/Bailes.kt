package org.arviko.music.data

import android.content.Context
import android.content.SharedPreferences
import android.media.MediaMetadataRetriever
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** Con qué baile se mueve ARVIKO mientras suena la música. El nombre de cada uno se guarda: no puede cambiar. */
enum class Baile(val nombre: String, val descripcion: String, val duraMs: Int, internal val quieto: Float) {
    Normal("Normal", "ARVIKO baila al ritmo de la música", 4000, .05f),
    Rap("Rap", "ARVIKO rapea con su coro", 4200, .19f),
    Reggaeton("Reggaetón", "ARVIKO baila reggaetón de lado a lado", 4000, .44f),
    Electronica("Electrónica", "ARVIKO salta con dos barras de luz", 3200, .12f),
    Rock("Rock", "ARVIKO toca la guitarra eléctrica", 3000, .72f),
    Balada("Balada", "ARVIKO se mece con una vela", 5600, .22f),
    Salsa("Salsa", "ARVIKO toca las maracas", 3200, .11f),
}

private val PALABRAS = listOf(
    Baile.Rap to listOf("rap", "hip hop", "hiphop", "trap", "drill", "gangsta", "gangsta rap", "boom bap", "freestyle rap"),
    Baile.Reggaeton to listOf("reggaeton", "regueton", "reggueton", "reguetton", "reggaetton", "reparto", "repa", "cubaton", "urbano", "urbano latino", "latin urban", "dembow", "perreo"),
    Baile.Electronica to listOf("electronica", "electronic", "electronico", "electro", "house", "techno", "tecno", "edm", "trance", "dance", "eurodance", "dubstep", "drum and bass", "drum bass", "dnb", "rave", "phonk", "hardstyle", "synthwave", "electropop", "club"),
    Baile.Rock to listOf("rock", "metal", "punk", "grunge", "alternative", "alternativo", "alternativa", "alternrock", "metalcore", "hardcore", "britpop", "rockabilly", "rocanrol"),
    Baile.Balada to listOf("balada", "baladas", "ballad", "ballads", "bolero", "boleros", "romantica", "romantico", "romanticas", "romantic", "slow jam"),
    Baile.Salsa to listOf("salsa", "son", "son cubano", "timba", "merengue", "bachata", "cumbia", "rumba", "mambo", "guaguanco", "chachacha", "cha cha cha"),
)

/** Los números con que los MP3 viejos guardan el género. */
private val NUMEROS_ID3 = mapOf(
    Baile.Rap to listOf(7, 15, 59, 61, 136),
    Baile.Electronica to listOf(3, 18, 25, 31, 35, 51, 52, 54, 68, 112, 124, 126, 127, 128),
    Baile.Rock to listOf(1, 6, 9, 17, 20, 22, 40, 43, 47, 56, 78, 79, 81, 91, 92, 93, 94, 95, 121, 129, 132, 133, 134, 137, 138, 141, 144),
    Baile.Balada to listOf(111, 116, 117),
    Baile.Salsa to listOf(142, 143),
).flatMap { (b, n) -> n.map { it to b } }.toMap()

private val ENTRE_GENEROS = Regex("[;,/|\\\\\u0000]+")
private val NUMERO_ID3 = Regex("\\((\\d{1,3})\\)|^\\s*(\\d{1,3})\\s*$")

/** El baile de la primera parte de la etiqueta que se reconozca: «Pop/Rock» es rock. Pop o algo desconocido, el de siempre. */
fun baileDeGenero(etiqueta: String?): Baile {
    for (trozo in etiqueta.orEmpty().split(ENTRE_GENEROS)) {
        val limpio = " ${nombreLimpio(trozo.replace(Regex("\\(\\d{1,3}\\)"), " "))} "
        PALABRAS.firstOrNull { (_, palabras) -> palabras.any { " $it " in limpio } }?.let { return it.first }
        NUMERO_ID3.findAll(trozo).firstNotNullOfOrNull { m -> NUMEROS_ID3[m.groupValues.drop(1).first { it.isNotEmpty() }.toInt()] }?.let { return it }
    }
    return Baile.Normal
}

/** Lo que eligió la persona. En una canción, [AUTOMATICO] sirve para no seguir lo elegido para su artista. */
data class BailesElegidos(val canciones: Map<Long, String> = emptyMap(), val artistas: Map<String, String> = emptyMap())

const val AUTOMATICO = "Automatico"
private fun baileDe(guardado: String?) = Baile.entries.firstOrNull { it.name == guardado }

/** Primero lo elegido para la canción, después lo del artista y al final la etiqueta del archivo. */
fun queBaile(song: Song, elegidos: BailesElegidos, etiqueta: String?): Baile {
    val suyo = elegidos.canciones[song.id]
    baileDe(suyo)?.let { return it }
    if (suyo != AUTOMATICO) artistasDeCancion(song).firstNotNullOfOrNull { baileDe(elegidos.artistas[it]) }?.let { return it }
    return baileDeGenero(etiqueta)
}

object Bailes {
    private lateinit var prefs: SharedPreferences
    private val _elegidos = MutableStateFlow(BailesElegidos())
    val elegidos: StateFlow<BailesElegidos> = _elegidos

    fun init(context: Context) {
        prefs = context.getSharedPreferences("bailes", Context.MODE_PRIVATE)
        val todo = prefs.all
        _elegidos.value = BailesElegidos(
            todo.filterKeys { it.startsWith("cancion.") }.mapNotNull { (k, v) -> k.removePrefix("cancion.").toLongOrNull()?.takeIf(::seRecuerda)?.let { it to v.toString() } }.toMap(),
            todo.filterKeys { it.startsWith("artista.") }.map { (k, v) -> k.removePrefix("artista.") to v.toString() }.toMap(),
        )
    }

    /** [baile] vacío es «Automático». Sin artista conocido se guarda solo para la canción. */
    @Synchronized fun elegir(song: Song, baile: Baile?, soloEsta: Boolean) {
        val artista = artistasDeCancion(song).firstOrNull()
        val e = _elegidos.value
        _elegidos.value = if (soloEsta || artista == null) e.copy(canciones = e.canciones + (song.id to (baile?.name ?: AUTOMATICO)))
        else BailesElegidos(e.canciones - song.id, if (baile == null) e.artistas - artista else e.artistas + (artista to baile.name))
        guardar(e)
    }

    /** De una copia: lo que ya eligió la persona en este teléfono se queda. Dice cuántos bailes no estaban. */
    @Synchronized fun sumar(canciones: Map<Long, String>, artistas: Map<String, String>): Int {
        fun vale(v: String) = v == AUTOMATICO || baileDe(v) != null
        val e = _elegidos.value
        _elegidos.value = BailesElegidos(canciones.filterValues(::vale) + e.canciones, artistas.filterValues { baileDe(it) != null } + e.artistas)
        guardar(e)
        return _elegidos.value.run { this.canciones.size + this.artistas.size } - e.canciones.size - e.artistas.size
    }

    // Los números negativos se reparten de nuevo cada vez que se abre la app: guardados, el baile pasaría a otra canción.
    private fun seRecuerda(id: Long) = id > 0

    private fun guardar(antes: BailesElegidos) {
        val e = _elegidos.value
        prefs.edit().apply {
            (antes.canciones.keys - e.canciones.keys).forEach { remove("cancion.$it") }
            (antes.artistas.keys - e.artistas.keys).forEach { remove("artista.$it") }
            e.canciones.forEach { (id, v) -> if (seRecuerda(id)) putString("cancion.$id", v) }
            e.artistas.forEach { (a, v) -> putString("artista.$a", v) }
        }.apply()
    }

    /** El género que puso la persona al editar la canción o, si no, el del archivo, que se lee una vez y se recuerda. */
    suspend fun etiqueta(context: Context, dao: MusicDao, song: Song): String = withContext(Dispatchers.IO) {
        runCatching { dao.songEdit(song.id)?.genre }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        // Lo que se oye desde Telegram sin guardar habría que bajarlo solo para mirar su etiqueta.
        if (song.sinGuardar && !Abiertas.es(song.id)) return@withContext ""
        val clave = "genero.${song.id}"
        prefs.getString(clave, null)?.split('|', limit = 2)?.takeIf { it.size == 2 && it[0] == "${song.modifiedAt}" }?.let { return@withContext it[1] }
        val lector = MediaMetadataRetriever()
        try {
            lector.setDataSource(context, song.uri)
            lector.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE).orEmpty().trim().also { if (!song.sinGuardar) prefs.edit().putString(clave, "${song.modifiedAt}|$it").apply() }
        } catch (_: Exception) { "" } finally { runCatching { lector.release() } }
    }

    /** Verdadero una sola vez en la vida de la app. */
    fun tocaEnsenarElAviso(): Boolean = !prefs.getBoolean("aviso", false) && true.also { prefs.edit().putBoolean("aviso", true).apply() }
}
