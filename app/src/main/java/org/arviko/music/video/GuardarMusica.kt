package org.arviko.music.video

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arviko.music.App
import org.arviko.music.data.DeVideos
import org.arviko.music.telegram.DestinoMediaStore
import org.arviko.music.ui.*
import java.io.File

data class Guardando(val titulo: String, val parte: Float, val numero: Int, val total: Int)

internal enum class Guardado { Si, YaEstaba, SinSonido, SinEspacio, No }

private const val LETRAS_DEL_NOMBRE = 80
private const val ESPACIO_MINIMO = 30_000_000L

/** Android cuenta bytes, no letras, y un nombre con muchos emojis o acentos se pasaba del tope. */
internal fun nombreDeCancion(tituloVideo: String): String {
    val limpio = tituloVideo.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().trim('.').trim()
    val puntos = limpio.codePointCount(0, limpio.length).coerceAtMost(LETRAS_DEL_NOMBRE)
    var corto = limpio.substring(0, limpio.offsetByCodePoints(0, puntos))
    while (corto.toByteArray().size > 200) corto = corto.substring(0, corto.offsetByCodePoints(corto.length, -1))
    return corto.trim().ifBlank { "Audio de video" } + ".m4a"
}

internal fun resumenDeGuardado(titulo: String, r: List<Guardado>): String {
    fun cuantos(g: Guardado) = r.count { it == g }
    if (r.size == 1) return when (r[0]) {
        Guardado.Si -> "«$titulo» ya está en tu música"
        Guardado.YaEstaba -> "Ese video ya lo tenías en tu música"
        Guardado.SinSonido -> "Ese video no tiene sonido"
        Guardado.SinEspacio -> "No queda espacio en el teléfono para guardarlo"
        Guardado.No -> "No se pudo sacar el sonido de ese video"
    }
    return listOfNotNull(
        plural(cuantos(Guardado.Si), "guardado en tu música", "guardados en tu música"),
        cuantos(Guardado.YaEstaba).takeIf { it > 0 }?.let { plural(it, "ya estaba", "ya estaban") },
        cuantos(Guardado.SinSonido).takeIf { it > 0 }?.let { "$it sin sonido" },
        (cuantos(Guardado.No) + cuantos(Guardado.SinEspacio)).takeIf { it > 0 }?.let { "$it no se ${if (it == 1) "pudo" else "pudieron"}" + if (Guardado.SinEspacio in r) " (falta espacio)" else "" },
    ).joinToString(" · ")
}

/** Vive fuera de las pantallas: cerrar el video o girar el teléfono no corta lo que se está guardando. */
object GuardarMusica {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var trabajo: Job? = null
    private val _estado = MutableStateFlow<Guardando?>(null)
    val estado: StateFlow<Guardando?> = _estado
    val visible = MutableStateFlow(false)

    fun cancelar() { trabajo?.cancel() }

    fun guardar(context: Context, videos: List<Video>) {
        val app = context.applicationContext as App
        if (videos.isEmpty()) return
        if (trabajo?.isActive == true) {
            visible.value = true
            return Toast.makeText(app, "Espera a que acabe el que se está guardando", Toast.LENGTH_SHORT).show()
        }
        trabajo = ambito.launch {
            _estado.value = Guardando(videos[0].titulo, 0f, 1, videos.size)
            // Casi todos se copian al instante: enseñar la ventana solo un parpadeo molestaba.
            val aviso = launch { delay(500); visible.value = true }
            val hechos = mutableListOf<Guardado>()
            // Si se cancela justo al terminar, la canción ya está guardada aunque su resultado no llegue a «hechos».
            var hayNuevas = false
            try {
                videos.forEachIndexed { i, v ->
                    _estado.value = Guardando(v.titulo, 0f, i + 1, videos.size)
                    hechos += guardarUno(app, v) { hayNuevas = true }
                }
                Toast.makeText(app, resumenDeGuardado(videos[0].titulo, hechos), Toast.LENGTH_LONG).show()
            } finally {
                aviso.cancel()
                visible.value = false
                _estado.value = null
                if (hayNuevas) withContext(NonCancellable) { runCatching { app.library.refresh() } }
            }
        }
    }

    private suspend fun guardarUno(app: App, v: Video, alGuardar: () -> Unit): Guardado = withContext(Dispatchers.IO) {
        val memoria = DeVideos(app)
        if (memoria.yaGuardada(v.clave)) return@withContext Guardado.YaEstaba
        val carpeta = File(app.cacheDir, "audio-de-video").apply { deleteRecursively(); mkdirs() }
        val temporal = File(carpeta, "audio.m4a")
        try {
            sacarAudio(app, v.uri, temporal) { parte ->
                ensureActive()
                val antes = _estado.value
                if (antes != null && parte - antes.parte >= 0.01f) _estado.value = antes.copy(parte = parte)
            }
            // Desde aquí ya no se corta: a medias quedaría en la música una canción que la persona creía cancelada.
            withContext(NonCancellable) {
                memoria.anotar(v.clave, DestinoMediaStore(app).guardar(nombreDeCancion(v.titulo), "audio/mp4", v.titulo, "", temporal))
                alGuardar()
            }
            Guardado.Si
        } catch (e: CancellationException) {
            throw e
        } catch (_: VideoSinSonido) {
            Guardado.SinSonido
        } catch (e: Exception) {
            android.util.Log.w("GuardarMusica", "No se pudo sacar el sonido", e)
            if (app.cacheDir.usableSpace < ESPACIO_MINIMO + temporal.length()) Guardado.SinEspacio else Guardado.No
        } finally {
            carpeta.deleteRecursively()
        }
    }
}

/** Antes de Android 10, escribir en la carpeta de música pide permiso. */
@Composable
fun guardaComoMusica(): (List<Video>) -> Unit {
    val context = LocalContext.current
    var esperando by remember { mutableStateOf<List<Video>>(emptyList()) }
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { si ->
        if (si) GuardarMusica.guardar(context, esperando) else Toast.makeText(context, "Sin ese permiso no puedo guardar la canción", Toast.LENGTH_LONG).show()
        esperando = emptyList()
    }
    return { videos ->
        if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            esperando = videos
            permiso.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else GuardarMusica.guardar(context, videos)
    }
}

@Composable
fun VentanaGuardando() {
    val estado by GuardarMusica.estado.collectAsState()
    val visible by GuardarMusica.visible.collectAsState()
    estado?.takeIf { visible }?.let { DialogoGuardando(it, { GuardarMusica.visible.value = false }, GuardarMusica::cancelar) }
}

@Composable
internal fun DialogoGuardando(g: Guardando, ocultar: () -> Unit, cancelar: () -> Unit) = AlertDialog(
    onDismissRequest = ocultar,
    title = { Text("Guardando como música") },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(g.titulo, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator({ g.parte }, Modifier.fillMaxWidth().padding(vertical = 12.dp), color = ArvikoBlueLight, trackColor = CardTop)
            Text(listOfNotNull("${(g.parte * 100).toInt()} %", if (g.total > 1) "${g.numero} de ${g.total}" else null).joinToString(" · "), color = TextSoft, style = MaterialTheme.typography.bodySmall)
        }
    },
    confirmButton = { TextButton(ocultar) { Text("Ocultar") } },
    dismissButton = { TextButton(cancelar) { Text("Cancelar") } },
)
