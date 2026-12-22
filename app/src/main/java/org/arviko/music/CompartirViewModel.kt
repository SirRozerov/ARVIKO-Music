package org.arviko.music

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arviko.music.data.Song
import org.arviko.music.descargas.ArchivoCompartido
import org.arviko.music.descargas.ArchivoRemoto
import org.arviko.music.descargas.OrigenArchivos
import org.arviko.music.descargas.RecibirDeTelefono
import org.arviko.music.descargas.ServidorCompartir
import org.arviko.music.descargas.mimeDeNombre
import java.io.InputStream

private class OrigenMediaStore(private val context: Context, private val canciones: List<Song>, override val archivos: List<ArchivoCompartido>) : OrigenArchivos {
    override fun abrir(indice: Int): InputStream =
        context.contentResolver.openInputStream(canciones[indice].uri) ?: error("No se pudo abrir la canción")
}

private class OrigenApp(private val apk: java.io.File, version: String) : OrigenArchivos {
    override val archivos = listOf(ArchivoCompartido("ARVIKO Music", "Versión $version", "ARVIKO-Music-$version.apk", "application/vnd.android.package-archive", apk.length()))
    override val esLaApp get() = true
    override fun abrir(indice: Int): InputStream = apk.inputStream()
}

sealed interface Envio {
    data object Eligiendo : Envio
    data object Preparando : Envio
    data class Activo(val enlaces: List<String>, val canciones: Int, val bytes: Long, val enviadas: Int, val esLaApp: Boolean = false) : Envio
    data class Fallo(val texto: String) : Envio
}

data class Recepcion(
    val direccion: String = "",
    val base: String? = null,
    val archivos: List<ArchivoRemoto> = emptyList(),
    val cargando: Boolean = false,
    val error: String? = null,
)

class CompartirViewModel(app: Application) : AndroidViewModel(app) {
    val descargas = (app as App).descargas
    val elegidas = MutableStateFlow<Set<Long>>(emptySet())
    val envio = MutableStateFlow<Envio>(Envio.Eligiendo)
    val recepcion = MutableStateFlow(Recepcion())
    val elegidasRecibir = MutableStateFlow<Set<Int>>(emptySet())
    val aviso = MutableStateFlow<String?>(null)
    private var servidor: ServidorCompartir? = null
    private var empezando: kotlinx.coroutines.Job? = null
    private var buscando: kotlinx.coroutines.Job? = null

    fun alternar(id: Long) = elegidas.update { if (id in it) it - id else it + id }
    fun elegirTodas(ids: List<Long>) = elegidas.update { if (ids.all { id -> id in it }) it - ids.toSet() else it + ids }

    fun compartir(canciones: List<Song>) {
        if (canciones.isEmpty()) return
        servir("No pude leer esas canciones.") { ctx ->
            val archivos = canciones.map { s ->
                val tam = runCatching { ctx.contentResolver.openFileDescriptor(s.uri, "r")?.use { it.statSize } }.getOrNull() ?: -1L
                val nombre = s.path.substringAfterLast('/').ifBlank { "${s.title}.mp3" }
                ArchivoCompartido(s.title, s.artist, nombre, mimeDeNombre(nombre), tam)
            }
            val validas = archivos.indices.filter { archivos[it].tamano > 0 }
            if (validas.isEmpty()) null else OrigenMediaStore(ctx, validas.map { canciones[it] }, validas.map { archivos[it] })
        }
    }

    /** La APK instalada es el archivo original con su firma: el amigo recibe lo mismo que en la web. */
    fun compartirApp() = servir("No pude leer la app. Descárgala desde la web de ARVIKO.") { ctx ->
        // Si Android la guarda en varios trozos, uno solo no se puede instalar.
        val partida = !ctx.applicationInfo.splitSourceDirs.isNullOrEmpty()
        val apk = java.io.File(ctx.applicationInfo.sourceDir)
        if (partida || !apk.canRead()) null else OrigenApp(apk, ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty())
    }

    /** [preparar] corre fuera del hilo de la pantalla; si devuelve null no hay nada que pasar y se dice [vacio]. */
    private fun servir(vacio: String, preparar: (Context) -> OrigenArchivos?) {
        envio.value = Envio.Preparando
        empezando?.cancel()
        empezando = viewModelScope.launch {
            var nuevo: ServidorCompartir? = null
            try {
                val origen = withContext(Dispatchers.IO) { preparar(getApplication()) }
                if (origen == null) { envio.value = Envio.Fallo(vacio); return@launch }
                val s = ServidorCompartir(origen)
                nuevo = s
                withContext(Dispatchers.IO) { s.arrancar() }
                servidor?.parar()
                servidor = s
                vigilar(s, origen)
            } catch (e: CancellationException) { nuevo?.parar(); throw e } catch (e: Exception) {
                nuevo?.parar()
                envio.value = Envio.Fallo("No pude empezar a compartir. Prueba otra vez.")
            }
        }
    }

    // La dirección cambia si se enciende el punto de acceso después de empezar: se vuelve a mirar cada poco.
    private fun vigilar(s: ServidorCompartir, origen: OrigenArchivos) {
        viewModelScope.launch {
            while (isActive && servidor === s) {
                val enlaces = withContext(Dispatchers.IO) { ServidorCompartir.direcciones() }.map { "http://$it:${s.puerto}/${s.codigo}/" }
                if (servidor !== s) break
                envio.value = Envio.Activo(enlaces, origen.archivos.size, origen.archivos.sumOf { it.tamano }, s.enviados, origen.esLaApp)
                delay(3000)
            }
        }
    }

    fun parar() {
        empezando?.cancel()
        servidor?.parar()
        servidor = null
        envio.value = Envio.Eligiendo
    }

    fun cambiarDireccion(t: String) = recepcion.update { it.copy(direccion = t, error = null) }

    fun buscar() {
        val base = RecibirDeTelefono.base(recepcion.value.direccion)
        if (base == null) {
            recepcion.update { it.copy(error = "Escribe la dirección tal como sale en el otro teléfono, por ejemplo 192.168.43.1:41234/ABC123.") }
            return
        }
        recepcion.update { it.copy(base = base, cargando = true, error = null, archivos = emptyList()) }
        buscando?.cancel()
        buscando = viewModelScope.launch {
            try {
                val lista = RecibirDeTelefono.lista(base)
                val ya = descargas.hechas.value
                elegidasRecibir.value = lista.filter { RecibirDeTelefono.pedido(base, it).id !in ya }.map { it.indice }.toSet()
                recepcion.update { it.copy(archivos = lista, cargando = false) }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                recepcion.update { it.copy(cargando = false, error = "No encuentro el otro teléfono. ¿Están los dos en el mismo Wi-Fi o punto de acceso?") }
            }
        }
    }

    fun alternarRecibir(i: Int) = elegidasRecibir.update { if (i in it) it - i else it + i }

    fun recibir() {
        val r = recepcion.value
        val base = r.base ?: return
        val lista = r.archivos.filter { it.indice in elegidasRecibir.value }
        if (lista.isEmpty()) return
        val ya = descargas.hechas.value
        descargas.encolar(lista.map { RecibirDeTelefono.pedido(base, it) }.filter { it.id !in ya })
        elegidasRecibir.value = emptySet()
        aviso.value = "Recibiendo ${lista.size}. Míralo en la pestaña Descargas."
    }

    override fun onCleared() { servidor?.parar() }
}
