package org.arviko.music.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.arviko.music.descargas.Json
import org.arviko.music.descargas.campo
import org.arviko.music.descargas.comoLong
import org.arviko.music.descargas.comoTexto
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Las canciones se apuntan por su archivo y su nombre: el número que les da Android cambia de un teléfono a otro. */
data class CancionCopia(val ruta: String, val titulo: String, val artista: String, val duracionMs: Long)

/** En listas, favoritas, reproducciones, cambios y ocultas, cada número es la posición de la canción en [canciones]. */
data class DatosCopia(
    val canciones: List<CancionCopia>,
    val listas: List<Pair<String, List<Int>>>,
    val favoritas: List<Pair<Int, Long>>,
    val reproducciones: List<Play>,
    val cambios: List<SongEdit>,
    /** Vacío en las copias hechas antes de que hubiera monedas. */
    val monedas: Cuenta? = null,
    /** Cómo baila ARVIKO en cada canción, por su posición, y con cada artista. */
    val bailes: Map<Int, String> = emptyMap(),
    val bailesDeArtistas: Map<String, String> = emptyMap(),
    /** Cuánto se oscurece y se difumina la foto de fondo; null si no había foto. */
    val fondo: Pair<Int, Int>? = null,
    val ocultas: List<Int> = emptyList(),
    val carpetasOcultas: CarpetasOcultas = CarpetasOcultas(),
    /** De canciones que ya no estaban en el teléfono: van con su nombre, para los resúmenes. Las versiones de antes de la 0.14 no las leen. */
    val reproduccionesBorradas: List<Play> = emptyList(),
)

data class ResultadoCopia(val listas: Int, val favoritas: Int, val reproducciones: Int, val cambios: Int, val faltan: Int, val monedas: Int = 0, val letras: Int = 0, val bailes: Int = 0, val fondo: Boolean = false, val ocultas: Int = 0, val carpetasOcultas: Int = 0)

class CopiaNoValida(mensaje: String) : Exception(mensaje)

private const val VERSION = 1
private const val MAX_DATOS = 48L * 1024 * 1024
private const val MAX_FOTO = 8L * 1024 * 1024
private const val MAX_LETRA = 512L * 1024
private const val MAX_ADJUNTOS = 512L * 1024 * 1024
private const val MAX_ENTRADAS = 100_000

object FormatoCopia {
    fun escribir(d: DatosCopia): String = Json.escribir(
        mapOf(
            "app" to "arviko-music", "version" to VERSION,
            "canciones" to d.canciones.map { listOf(it.ruta, it.titulo, it.artista, it.duracionMs) },
            "listas" to d.listas.map { (n, c) -> mapOf("nombre" to n, "canciones" to c) },
            "favoritas" to d.favoritas.map { listOf(it.first, it.second) },
            "reproducciones" to d.reproducciones.map { listOf(it.songId, it.playedAt, it.listenedMs) },
            "cambios" to d.cambios.map { listOf(it.songId, it.title, it.artist, it.album, it.genre, it.year, it.track, it.composer, it.comment) },
        ) + (if (d.reproduccionesBorradas.isEmpty()) emptyMap() else mapOf("reproduccionesBorradas" to d.reproduccionesBorradas.map { listOf(it.titulo, it.artista, it.playedAt, it.listenedMs) })) + (d.fondo?.let { mapOf("fondo" to listOf(it.first, it.second)) } ?: emptyMap()) + (d.monedas?.let { mapOf("monedas" to mapOf("ganadoMs" to it.ganadoMs, "compras" to it.compras, "regalado" to it.regalado, "generales" to it.generales)) } ?: emptyMap()) +
            (if (d.bailes.isEmpty() && d.bailesDeArtistas.isEmpty()) emptyMap() else mapOf("bailes" to mapOf("canciones" to d.bailes.map { listOf(it.key, it.value) }, "artistas" to d.bailesDeArtistas.map { listOf(it.key, it.value) }))) +
            if (d.ocultas.isEmpty() && d.carpetasOcultas.todas.isEmpty()) emptyMap() else mapOf("ocultos" to mapOf("canciones" to d.ocultas, "carpetas" to d.carpetasOcultas.enteras, "carpetasSueltas" to d.carpetasOcultas.sueltas)),
    )

    fun leer(texto: String): DatosCopia {
        val r = runCatching { Json.leer(texto) }.getOrNull()
        if (r.campo("app") != "arviko-music") throw CopiaNoValida("Ese archivo no es una copia de ARVIKO Music.")
        if ((r.campo("version").comoLong() ?: 0) > VERSION) throw CopiaNoValida("Esa copia es de una versión más nueva. Actualiza ARVIKO Music y prueba otra vez.")
        fun filas(nombre: String) = (r.campo(nombre) as? List<*>).orEmpty().mapNotNull { it as? List<*> }
        val canciones = filas("canciones").map { f -> CancionCopia(f.texto(0), f.texto(1), f.texto(2), f.getOrNull(3).comoLong() ?: 0) }
        fun vale(i: Any?) = i.comoLong()?.toInt()?.takeIf { it in canciones.indices }
        return DatosCopia(
            canciones,
            (r.campo("listas") as? List<*>).orEmpty().mapNotNull { l ->
                val nombre = l.campo("nombre").comoTexto()?.trim()?.ifBlank { null } ?: return@mapNotNull null
                nombre to (l.campo("canciones") as? List<*>).orEmpty().mapNotNull(::vale)
            },
            filas("favoritas").mapNotNull { f -> vale(f.getOrNull(0))?.let { it to (f.getOrNull(1).comoLong() ?: 0) } },
            filas("reproducciones").mapNotNull { f -> vale(f.getOrNull(0))?.let { Play(songId = it.toLong(), playedAt = f.getOrNull(1).comoLong() ?: return@mapNotNull null, listenedMs = f.getOrNull(2).comoLong() ?: -1) } },
            filas("cambios").mapNotNull { f -> vale(f.getOrNull(0))?.let { SongEdit(it.toLong(), f.texto(1), f.texto(2), f.texto(3), f.texto(4), f.texto(5), f.texto(6), f.texto(7), f.texto(8), null) } },
            (r.campo("monedas") as? Map<*, *>)?.let { runCatching { Cuenta.deJson(org.json.JSONObject(it)) }.getOrNull() },
            (r.campo("bailes").campo("canciones") as? List<*>).orEmpty().mapNotNull { f -> (f as? List<*>)?.let { vale(it.getOrNull(0))?.to(it.texto(1)) } }.toMap(),
            (r.campo("bailes").campo("artistas") as? List<*>).orEmpty().mapNotNull { f -> (f as? List<*>)?.let { it.texto(0) to it.texto(1) } }.toMap(),
            (r.campo("fondo") as? List<*>)?.let { f -> (f.getOrNull(0).comoLong() ?: return@let null).toInt() to (f.getOrNull(1).comoLong() ?: 0).toInt() },
            (r.campo("ocultos").campo("canciones") as? List<*>).orEmpty().mapNotNull(::vale),
            CarpetasOcultas(carpetas(r.campo("ocultos").campo("carpetas")), carpetas(r.campo("ocultos").campo("carpetasSueltas"))),
            filas("reproduccionesBorradas").mapNotNull { f -> if (f.texto(0).isBlank()) null else Play(songId = idDeBorrada(f.texto(0), f.texto(1)), playedAt = f.getOrNull(2).comoLong() ?: return@mapNotNull null, listenedMs = f.getOrNull(3).comoLong() ?: -1, titulo = f.texto(0), artista = f.texto(1)) },
        )
    }

    // Sin la barra final, «Musica» taparía también «Musica2», y una vacía, el teléfono entero.
    private fun carpetas(l: Any?) = (l as? List<*>).orEmpty().mapNotNull { f -> f.comoTexto()?.takeIf { it.endsWith("/") } }.toSet()

    private fun List<*>.texto(i: Int) = getOrNull(i).comoTexto().orEmpty()
}

/** Busca cada canción de la copia en este teléfono: por su archivo o, si cambió de sitio, por nombre, artista y duración. */
fun emparejar(copia: List<CancionCopia>, songs: List<Song>): Map<Int, Song> {
    val porRuta = songs.associateBy { it.path.lowercase() }
    val porArchivo = songs.groupBy { it.path.substringAfterLast('/').lowercase() }
    val porNombre = songs.groupBy { nombreLimpio(it.title) to nombreLimpio(it.artist) }
    fun parecida(s: Song, c: CancionCopia, margenMs: Long) = kotlin.math.abs(s.durationMs - c.duracionMs) <= margenMs
    val r = HashMap<Int, Song>()
    copia.forEachIndexed { i, c ->
        val s = porRuta[c.ruta.lowercase()]?.takeIf { parecida(it, c, 3000) }
            ?: porArchivo[c.ruta.substringAfterLast('/').lowercase()]?.firstOrNull { parecida(it, c, 2000) }
            ?: porNombre[nombreLimpio(c.titulo) to nombreLimpio(c.artista)]?.firstOrNull { parecida(it, c, 3000) }
        if (s != null) r[i] = s
    }
    return r
}

/** Una oculta no se ve: si se escondiera otra que solo se parece, la persona no sabría por qué le falta. */
internal fun esSinDuda(c: CancionCopia, s: Song, songs: List<Song>): Boolean =
    ('/' in c.ruta && s.path.equals(c.ruta, ignoreCase = true)) ||
        (nombreLimpio(s.title) == nombreLimpio(c.titulo) && songs.count { it.path.substringAfterLast('/').equals(s.path.substringAfterLast('/'), ignoreCase = true) && kotlin.math.abs(it.durationMs - c.duracionMs) <= 3000 } == 1)

class Copia(private val context: Context, private val library: Library) {
    private val dao = library.dao

    // Con todas las canciones, también las que la biblioteca oculta, y con sus nombres de fábrica: los cambios de la persona van aparte.
    private suspend fun enTelefono() = Library.withTelegramData(Scanner.scan(context, todo = true), dao.telegramSongs())

    suspend fun guardar(destino: Uri) = withContext(Dispatchers.IO) {
        val salida = context.contentResolver.openOutputStream(destino, "wt") ?: error("No se pudo abrir el archivo")
        salida.use { escribir(it, enTelefono()) }
    }

    internal suspend fun escribir(salida: OutputStream, songs: List<Song>) {
        val porId = songs.associateBy { it.id }
        val orden = LinkedHashMap<Long, Int>()
        fun numero(id: Long): Int? = if (id in porId) orden.getOrPut(id) { orden.size } else null
        val listas = dao.todasLasListas()
        val puestos = dao.todoLoDeLasListas().groupBy { it.playlistId }
        val cambios = dao.songEdits()
        val oculto = Ocultos.estado.value
        val oidas = dao.todasLasReproducciones()
        val datos = DatosCopia(
            canciones = emptyList(),
            listas = listas.map { l -> l.name to puestos[l.id].orEmpty().mapNotNull { numero(it.songId) } },
            favoritas = dao.todasLasFavoritas().mapNotNull { f -> numero(f.songId)?.let { it to f.addedAt } },
            reproducciones = oidas.mapNotNull { p -> numero(p.songId)?.let { p.copy(songId = it.toLong()) } },
            cambios = cambios.mapNotNull { e -> numero(e.songId)?.let { e.copy(songId = it.toLong()) } },
            monedas = Monedas.cuenta.value,
            bailes = Bailes.elegidos.value.canciones.mapNotNull { (id, b) -> numero(id)?.let { it to b } }.toMap(),
            bailesDeArtistas = Bailes.elegidos.value.artistas,
            fondo = Settings.fotoFondo.value?.let { Settings.fondoOscurecer.value to Settings.fondoDifuminar.value },
            ocultas = encontrarOcultas(oculto.canciones, songs).values.mapNotNull { numero(it.id) },
            carpetasOcultas = oculto.carpetas,
            reproduccionesBorradas = oidas.filter { it.songId !in porId && it.titulo.isNotBlank() },
        )
        val letras = File(context.filesDir, "letras").listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull { f -> f.nameWithoutExtension.toLongOrNull()?.let(::numero)?.let { it to f } }
        val canciones = orden.keys.map { id -> porId.getValue(id).let { CancionCopia(it.path, it.title, it.artist, it.durationMs) } }
        ZipOutputStream(salida.buffered()).use { zip ->
            fun poner(nombre: String, bytes: ByteArray) { zip.putNextEntry(ZipEntry(nombre)); zip.write(bytes); zip.closeEntry() }
            poner("datos.json", FormatoCopia.escribir(datos.copy(canciones = canciones)).toByteArray())
            listas.forEachIndexed { i, l -> l.coverPath?.let(::File)?.takeIf(::cabe)?.let { poner("listas/$i.jpg", it.readBytes()) } }
            listas.forEachIndexed { i, l -> l.foto?.let(::File)?.takeIf(::cabe)?.let { poner("propias/$i.jpg", it.readBytes()) } }
            Settings.fotoFondo.value?.let(::File)?.takeIf(::cabe)?.let { poner("fondo.jpg", it.readBytes()) }
            cambios.forEach { e -> val n = numero(e.songId); e.coverPath?.let(::File)?.takeIf(::cabe)?.let { if (n != null) poner("fotos/$n.jpg", it.readBytes()) } }
            letras.forEach { (n, f) -> if (f.length() <= MAX_LETRA) poner("letras/$n.json", f.readBytes()) }
        }
    }

    private fun cabe(f: File) = f.isFile && f.length() in 1..MAX_FOTO

    suspend fun recuperar(origen: Uri): ResultadoCopia = withContext(Dispatchers.IO) {
        val entrada = context.contentResolver.openInputStream(origen) ?: throw CopiaNoValida("No se pudo abrir el archivo.")
        entrada.use { leer(it, enTelefono()) }.also { library.refresh() }
    }

    /** Solo suma: lo que ya hay en el teléfono se queda como está, y repetir la misma copia no duplica nada. */
    internal suspend fun leer(entrada: InputStream, songs: List<Song>): ResultadoCopia {
        val trabajo = File(context.cacheDir, "recuperar").apply { deleteRecursively(); mkdirs() }
        try {
            val datos = FormatoCopia.leer(desempacar(entrada, trabajo))
            val son = emparejar(datos.canciones, songs)
            fun id(n: Int) = son[n]?.id
            val r = library.db.withTransaction { sumar(datos, trabajo, ::id) }
            val letras = ponerLetras(trabajo, ::id)
            val fondo = Settings.fotoFondo.value == null && deLaCopia(trabajo, "fondo.jpg") { f ->
                ponerFotoDeFondo(context) { f.inputStream() }
                datos.fondo?.let { (oscurecer, difuminar) -> Settings.setFondoOscurecer(oscurecer); Settings.setFondoDifuminar(difuminar) }
            }
            val habia = Monedas.cuenta.value.saldo
            datos.monedas?.let(Monedas::restaurar)
            val bailes = Bailes.sumar(datos.bailes.mapNotNull { (n, b) -> id(n)?.let { it to b } }.toMap(), datos.bailesDeArtistas)
            val (ocultas, carpetas) = ocultarLoDeLaCopia(datos, son, songs)
            return r.copy(ocultas = ocultas, carpetasOcultas = carpetas, letras = letras, bailes = bailes, fondo = fondo, monedas = (Monedas.cuenta.value.saldo - habia).coerceAtLeast(0), faltan = datos.canciones.size - son.size)
        } finally { trabajo.deleteRecursively() }
    }

    private fun ocultarLoDeLaCopia(datos: DatosCopia, son: Map<Int, Song>, songs: List<Song>): Pair<Int, Int> {
        val ya = Ocultos.estado.value
        val yaOcultas = encontrarOcultas(ya.canciones, songs).values.mapTo(HashSet()) { it.id }
        val nuevas = datos.ocultas.mapNotNull { n -> son[n]?.takeIf { it.id !in yaOcultas && esSinDuda(datos.canciones[n], it, songs) } }.distinctBy { it.id }
        val enteras = datos.carpetasOcultas.enteras - ya.carpetas.enteras
        val sueltas = datos.carpetasOcultas.sueltas.filterNot(ya.carpetas::oculta)
        Ocultos.ocultar(nuevas.map(::CancionOculta))
        if (enteras.isNotEmpty() || sueltas.isNotEmpty()) Ocultos.poner(Ocultos.estado.value.let { e -> e.copy(carpetas = CarpetasOcultas(e.carpetas.enteras + enteras, e.carpetas.sueltas + sueltas)) })
        return nuevas.size to (enteras + sueltas).size
    }

    private fun desempacar(entrada: InputStream, trabajo: File): String {
        var datos: String? = null
        var total = 0L
        var entradas = 0
        val permitido = Regex("(listas|propias|fotos)/(\\d{1,6})\\.jpg|fondo\\.jpg|letras/(\\d{1,6})\\.json")
        try {
            ZipInputStream(entrada.buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (++entradas > MAX_ENTRADAS) throw CopiaNoValida("Ese archivo es demasiado grande.")
                    if (e.name == "datos.json" && datos != null) throw CopiaNoValida("El archivo de la copia está dañado.")
                    if (e.name == "datos.json") datos = zip.hasta(MAX_DATOS).toString(Charsets.UTF_8)
                    else if (permitido.matches(e.name)) {
                        val bytes = zip.hasta(if (e.name.startsWith("letras")) MAX_LETRA else MAX_FOTO)
                        total += bytes.size
                        if (total > MAX_ADJUNTOS) throw CopiaNoValida("Ese archivo es demasiado grande.")
                        File(trabajo, e.name.replace('/', '_')).writeBytes(bytes)
                    } else { total += zip.hasta(MAX_FOTO).size; if (total > MAX_ADJUNTOS) throw CopiaNoValida("Ese archivo es demasiado grande.") }
                }
            }
        } catch (e: IOException) { throw CopiaNoValida("El archivo de la copia está dañado.") }
        return datos ?: throw CopiaNoValida("Ese archivo no es una copia de ARVIKO Music.")
    }

    private fun InputStream.hasta(max: Long): ByteArray {
        val r = ByteArrayOutputStream(); val trozo = ByteArray(64 * 1024)
        while (true) {
            val n = read(trozo)
            if (n < 0) return r.toByteArray()
            r.write(trozo, 0, n)
            if (r.size() > max) throw CopiaNoValida("Ese archivo es demasiado grande.")
        }
    }

    private suspend fun sumar(d: DatosCopia, trabajo: File, id: (Int) -> Long?): ResultadoCopia {
        // Dos listas pueden llamarse igual: la primera de la copia va con la primera del teléfono, y así.
        val yaListas = dao.todasLasListas().groupBy { it.name }.mapValues { it.value.toMutableList() }
        var listas = 0
        d.listas.forEachIndexed { i, (nombre, canciones) ->
            val ids = canciones.mapNotNull(id)
            val hay = yaListas[nombre]?.removeFirstOrNull()
            if (hay != null) {
                val sobran = dao.songIds(hay.id).toMutableList()
                val faltan = ids.filterNot(sobran::remove)
                if (faltan.isNotEmpty()) dao.appendToPlaylist(hay.id, faltan)
                val conFoto = hay.foto == null && ponerFotoPropia(trabajo, i, hay.id)
                if (faltan.isNotEmpty() || conFoto) listas++
            } else {
                val nueva = dao.insert(PlaylistEntity(name = nombre, coverPath = foto(trabajo, "listas_$i.jpg", "lista-$i")))
                dao.appendToPlaylist(nueva, ids); ponerFotoPropia(trabajo, i, nueva); listas++
            }
        }
        val yaFavoritas = dao.todasLasFavoritas().map { it.songId }.toSet()
        val favoritas = d.favoritas.mapNotNull { (n, cuando) -> id(n)?.takeIf { it !in yaFavoritas }?.let { Favorite(it, cuando) } }.distinctBy { it.songId }
        dao.addFavorites(favoritas)
        val yaPuestas = dao.todasLasReproducciones()
        val porNumero = yaPuestas.mapTo(HashSet()) { it.songId to it.playedAt }
        // La misma copia puede recuperarse antes y después de volver a poner una canción: el nombre evita contarla dos veces.
        val porNombre = yaPuestas.filter { it.titulo.isNotBlank() }.mapTo(HashSet()) { claveDeBorrada(it.titulo, it.artista) to it.playedAt }
        val puestas = (d.reproducciones.mapNotNull { p -> enEsteTelefono(p, d, id) } + d.reproduccionesBorradas)
            .filter { porNumero.add(it.songId to it.playedAt) && (it.titulo.isBlank() || porNombre.add(claveDeBorrada(it.titulo, it.artista) to it.playedAt)) }
        dao.addPlays(puestas)
        val yaCambios = dao.songEdits().map { it.songId }.toSet()
        val cambios = d.cambios.mapNotNull { e -> id(e.songId.toInt())?.takeIf { it !in yaCambios }?.let { e.copy(songId = it, coverPath = foto(trabajo, "fotos_${e.songId}.jpg", "$it")) } }
        dao.addSongEdits(cambios)
        return ResultadoCopia(listas, favoritas.size, puestas.size, cambios.size, 0)
    }

    private fun enEsteTelefono(p: Play, d: DatosCopia, id: (Int) -> Long?): Play? {
        val n = p.songId.toInt()
        val c = d.canciones[n]
        val oculta = n in d.ocultas || carpetaDe(c.ruta)?.let(d.carpetasOcultas::oculta) == true
        val suya = id(n)
        return when {
            suya != null -> p.copy(id = 0, songId = suya, titulo = if (oculta) "" else c.titulo, artista = if (oculta) "" else c.artista)
            oculta || c.titulo.isBlank() -> null
            else -> p.copy(id = 0, songId = idDeBorrada(c.titulo, c.artista), titulo = c.titulo, artista = c.artista)
        }
    }

    private suspend fun ponerFotoPropia(trabajo: File, i: Int, lista: Long) = deLaCopia(trabajo, "propias_$i.jpg") { ponerFotoDeLista(context, dao, lista) { it.inputStream() } }

    /** La foto se dibuja otra vez en vez de copiarla: el archivo puede venir de cualquiera. Si no es una foto, se salta y sigue lo demás. */
    private inline fun deLaCopia(trabajo: File, nombre: String, poner: (File) -> Unit): Boolean {
        val f = File(trabajo, nombre).takeIf { it.isFile } ?: return false
        return try { poner(f); true } catch (e: FotoNoValida) { false }
    }

    private fun foto(trabajo: File, nombre: String, para: String): String? {
        val f = File(trabajo, nombre).takeIf { it.isFile } ?: return null
        val destino = File(File(context.filesDir, "fotos").apply { mkdirs() }, "${para}_${System.currentTimeMillis()}.jpg")
        return f.copyTo(destino, overwrite = true).path
    }

    private fun ponerLetras(trabajo: File, id: (Int) -> Long?): Int {
        var nuevas = 0
        val carpeta = File(context.filesDir, "letras").apply { mkdirs() }
        trabajo.listFiles { f -> f.name.startsWith("letras_") }.orEmpty().forEach { f ->
            val cancion = f.nameWithoutExtension.removePrefix("letras_").toIntOrNull()?.let(id) ?: return@forEach
            val destino = File(carpeta, "$cancion.json")
            if (runCatching { org.json.JSONObject(f.readText()) }.isFailure) return@forEach
            if (destino.exists()) { Letras.sumarAjuste(destino, f); return@forEach }
            f.copyTo(destino); File(carpeta, "$cancion.nada").delete(); nuevas++
        }
        Letras.cambios.value++
        return nuevas
    }
}
