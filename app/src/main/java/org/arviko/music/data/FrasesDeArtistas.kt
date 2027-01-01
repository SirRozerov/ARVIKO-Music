package org.arviko.music.data

/** Para añadir un artista basta otra línea: sus nombres y sus frases. Los nombres se comparan sin mayúsculas, acentos ni símbolos. */
class FrasesDeArtista(val nombres: List<String>, val frases: List<String>)

val FRASES_DE_ARTISTAS = listOf(
    FrasesDeArtista(listOf("Aranda"), listOf("Aranda, qué enfermo estás")),
    FrasesDeArtista(listOf("Chezca Zana", "Checa Zana"), listOf("El Repa es el nuevo Phonk")),
    FrasesDeArtista(listOf("Maxxo"), listOf("Dragón negro de ojos rojos", "¿Sabes qué es el dolor?", "¿Quién es Max? 👀", "Sigo buscando mi fe")),
    // «𖤐» es una letra para Unicode (bamum), no un símbolo: no se quita al limpiar el nombre y hay que escribirla.
    FrasesDeArtista(listOf("Shxn", "Shxn 𖤐", "Shxn𖤐", "𖤐 Shxn", "𖤐 Shxn 𖤐", "𖤐Shxn𖤐"), listOf("Las Baladas de un Alma Triste", "Ya mi cora no es tan fuerte", "El Ángel De Mi Infierno")),
    FrasesDeArtista(listOf("TIGUEREKE", "UNEDUKATED", "UNEDUCATED"), listOf("El Ghostemane de Cuba", "MANZANEO MANZANEO MANZANEO", "*****/Insomnia", "Sálvame", "Siempre mentí")),
)

private val INVITADOS = Regex("""\b(?:feat|ft|featuring)\b\.?\s+([^)\]]+)""", RegexOption.IGNORE_CASE)
private val Y_CON = Regex("""\s(?:y|con|and|vs\.?)\s""", RegexOption.IGNORE_CASE)

/** Los nombres limpios de quienes cantan, empezando por el principal. */
fun artistasDeCancion(song: Song): List<String> {
    val conocido = song.artist.takeUnless { it.isBlank() || it == "Artista desconocido" || it == "<unknown>" }
    val campo = conocido ?: song.title.substringBefore(" - ", "")
    return (separarArtistas(campo) + INVITADOS.findAll(song.title).flatMap { separarArtistas(it.groupValues[1]) }).map(::nombreLimpio).filter { it.isNotEmpty() }.distinct()
}

fun frasesDe(song: Song): List<FrasesDeArtista> {
    val cantan = artistasDeCancion(song).toSet() + (listOf(song.artist) + separarArtistas(song.artist)).flatMap { it.split(Y_CON) }.map(::nombreLimpio)
    return FRASES_DE_ARTISTAS.filter { a -> a.nombres.any { nombreLimpio(it) in cantan } }
}

const val DESCANSO_DE_FRASE_MS = 10 * 60_000L

/** Reparte las frases: no repite la última de cada artista y, sin que lo toquen, habla de cada uno como mucho cada diez minutos. */
class DiceDeArtistas(private val azar: kotlin.random.Random = kotlin.random.Random.Default) {
    private val cuando = HashMap<FrasesDeArtista, Long>()
    private val ultima = HashMap<FrasesDeArtista, String>()

    fun alSonar(song: Song, ahoraMs: Long): String? {
        val a = frasesDe(song).filter { x -> cuando[x]?.let { ahoraMs - it >= DESCANSO_DE_FRASE_MS } != false }.randomOrNull(azar) ?: return null
        cuando[a] = ahoraMs
        return posibles(a).random(azar).also { ultima[a] = it }
    }

    /** Las que puede decir cuando lo tocan. La que salga hay que contársela a [dijo]. */
    fun alTocar(song: Song): List<String> = frasesDe(song).flatMap(::posibles)

    fun dijo(frase: String) { FRASES_DE_ARTISTAS.firstOrNull { frase in it.frases }?.let { ultima[it] = frase } }

    private fun posibles(a: FrasesDeArtista) = a.frases.filter { it != ultima[a] }.ifEmpty { a.frases }
}
