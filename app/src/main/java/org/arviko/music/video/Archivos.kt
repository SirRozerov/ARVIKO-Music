package org.arviko.music.video

import android.Manifest
import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arviko.music.ui.*
import java.io.File

private const val MAX_ENVIO = 100
private const val PROHIBIDOS = "/\\:*?\"<>|"

/** El nombre escrito, con la extensión de siempre; null si no sirve como nombre de archivo. */
fun nombreNuevo(actual: String, escrito: String): String? {
    val extension = actual.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
    var base = escrito.trim()
    if (extension.isNotEmpty() && base.endsWith(extension, ignoreCase = true)) base = base.dropLast(extension.length).trim()
    if (base.isEmpty() || base.startsWith('.') || base.any { it in PROHIBIDOS || it.isISOControl() }) return null
    if ((base + extension).toByteArray().size > 240) return null
    return base + extension
}

fun enviarVideos(context: Context, videos: List<Video>) {
    val propios = videos.filter { it.externa == null }
    if (propios.isEmpty()) return
    if (propios.size > MAX_ENVIO) return Toast.makeText(context, "Se pueden enviar hasta $MAX_ENVIO videos a la vez", Toast.LENGTH_LONG).show()
    val enviar = if (propios.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, propios[0].uri)
    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(propios.map { it.uri }))
    enviar.setType("video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    enviar.clipData = ClipData.newRawUri("Videos", propios[0].uri).apply { propios.drop(1).forEach { addItem(ClipData.Item(it.uri)) } }
    runCatching { context.startActivity(Intent.createChooser(enviar, if (propios.size == 1) "Enviar video" else "Enviar ${propios.size} videos")) }
}

fun detallesDe(v: Video): List<Pair<String, String>> = listOfNotNull(
    "Nombre" to v.nombre,
    "Carpeta" to v.carpeta.ifBlank { nombreDeCarpeta(v.carpeta) },
    "Tamaño" to tamanoLegible(v.tamano),
    ("Duración" to tiempoVideo(v.duracionMs)).takeIf { v.duracionMs > 0 },
    ("Resolución" to "${v.anchoVisto} × ${v.altoVisto}").takeIf { v.ancho > 0 && v.alto > 0 },
    ("Fecha" to java.text.SimpleDateFormat("d MMM yyyy, h:mm a", java.util.Locale("es")).format(java.util.Date(v.fechaSeg * 1000))).takeIf { v.fechaSeg > 0 },
)

@Composable
fun DetallesVideo(v: Video, cerrar: () -> Unit) = AlertDialog(
    onDismissRequest = cerrar,
    title = { Text("Detalles") },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            detallesDe(v).forEach { (que, valor) ->
                Text(que, color = TextSoft, style = MaterialTheme.typography.labelSmall)
                Text(valor, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
    },
    confirmButton = { TextButton(cerrar) { Text("Cerrar") } },
)

private sealed interface Hecho {
    data object Si : Hecho
    data object No : Hecho
    class Permiso(val pedido: IntentSenderRequest) : Hecho
}

private fun intentar(accion: () -> Boolean): Hecho = try {
    if (accion()) Hecho.Si else Hecho.No
} catch (e: SecurityException) {
    if (Build.VERSION.SDK_INT >= 29 && e is RecoverableSecurityException) Hecho.Permiso(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build()) else Hecho.No
} catch (e: Exception) {
    Hecho.No
}

private fun renombrarEnElSistema(context: Context, v: Video, nombre: String): Boolean {
    val resolver = context.contentResolver
    val cambios = ContentValues().apply { put(MediaStore.Video.Media.DISPLAY_NAME, nombre) }
    if (Build.VERSION.SDK_INT >= 29) return resolver.update(v.uri, cambios, null, null) > 0
    // Antes de Android 10, cambiar el nombre en la biblioteca no cambiaba el del archivo.
    @Suppress("DEPRECATION")
    val ruta = resolver.query(v.uri, arrayOf(MediaStore.Video.Media.DATA), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: return false
    val nuevo = File(File(ruta).parentFile, nombre)
    if (nuevo.exists() || !File(ruta).renameTo(nuevo)) return false
    @Suppress("DEPRECATION")
    cambios.put(MediaStore.Video.Media.DATA, nuevo.path)
    resolver.update(v.uri, cambios, null, null)
    MediaScannerConnection.scanFile(context, arrayOf(nuevo.path), null, null)
    return true
}

// Al girar, Android rehace la pantalla y entrega la respuesta a quien esté: sin guardar a la vez de qué video era, caía en el siguiente elegido.
internal val GuardaVideos = androidx.compose.runtime.saveable.Saver<List<Video>?, Bundle>(
    save = { videos ->
        videos?.takeIf { it.isNotEmpty() }?.let { l ->
            Bundle().apply {
                putLongArray("ids", LongArray(l.size) { l[it].id })
                putLongArray("tamanos", LongArray(l.size) { l[it].tamano })
                putString("nombre", l[0].nombre)
            }
        }
    },
    restore = { b ->
        val tamanos = b.getLongArray("tamanos")!!
        b.getLongArray("ids")!!.mapIndexed { i, id -> Video(id, if (i == 0) b.getString("nombre").orEmpty() else "", 0, 0, tamanos[i], 0, 0) }
    },
)

private fun yaNoEsta(context: Context, v: Video) =
    context.contentResolver.query(v.uri, arrayOf(MediaStore.Video.Media._ID), null, null, null)?.use { it.count == 0 } ?: false

private fun pedidoDe(pendiente: android.app.PendingIntent) = IntentSenderRequest.Builder(pendiente.intentSender).build()

/**
 * Pide borrar [videos]. Desde Android 11 confirma la ventana del sistema; antes, un aviso propio.
 * [alTerminar] recibe los que de verdad se borraron, vacío si la persona se arrepintió.
 */
@Composable
fun BorrarVideos(videos: List<Video>, alTerminar: (List<Video>) -> Unit) {
    val context = LocalContext.current
    val ambito = rememberCoroutineScope()
    var indice by rememberSaveable { mutableIntStateOf(0) }
    var confirmado by rememberSaveable { mutableStateOf(false) }
    var esperando by rememberSaveable { mutableStateOf(false) }
    var trabajo by remember { mutableStateOf<Job?>(null) }
    val borrados = rememberSaveable(saver = listSaver<MutableList<Long>, Long>({ it.toList() }, { it.toMutableList() })) { mutableListOf() }
    val pedidos = remember { HashSet<Long>() }
    var pedir: (IntentSenderRequest) -> Unit = {}
    fun terminar() = borrados.toSet().let { si -> alTerminar(videos.filter { it.id in si }) }
    // En Android 10 el permiso se da video por video y no borra nada: hay que volver a intentarlo con el mismo.
    fun unoPorUno() {
        trabajo = ambito.launch {
            while (indice < videos.size) {
                val v = videos[indice]
                val h = withContext(Dispatchers.IO) { intentar { context.contentResolver.delete(v.uri, null, null) > 0 || yaNoEsta(context, v) } }
                if (h is Hecho.Permiso && pedidos.add(v.id)) { esperando = true; pedir(h.pedido); return@launch }
                if (h == Hecho.Si) borrados += v.id
                indice++
            }
            terminar()
        }
    }
    val reintento = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r -> esperando = false; if (r.resultCode == Activity.RESULT_OK) unoPorUno() else terminar() }
    pedir = reintento::launch
    val sistema = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r -> alTerminar(if (r.resultCode == Activity.RESULT_OK) videos else emptyList()) }
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { si -> esperando = false; if (si) unoPorUno() else alTerminar(emptyList()) }
    if (Build.VERSION.SDK_INT >= 30) {
        LaunchedEffect(Unit) {
            if (confirmado) return@LaunchedEffect
            confirmado = true
            runCatching { sistema.launch(pedidoDe(MediaStore.createDeleteRequest(context.contentResolver, videos.map { it.uri }))) }.onFailure {
                Toast.makeText(context, "No se pudo borrar. Prueba con menos videos a la vez.", Toast.LENGTH_LONG).show()
                alTerminar(emptyList())
            }
        }
    } else if (!confirmado) AlertDialog(
        onDismissRequest = { alTerminar(emptyList()) },
        title = { Text(if (videos.size == 1) "¿Borrar este video?" else "¿Borrar ${videos.size} videos?") },
        text = { Text((if (videos.size == 1) "«${videos[0].nombre}» se borra" else "Se borran") + " del teléfono para siempre. No se puede recuperar.") },
        confirmButton = {
            TextButton({ confirmado = true; if (Build.VERSION.SDK_INT == 29) unoPorUno() else { esperando = true; permiso.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) } }) { Text("Borrar", color = RojoAviso) }
        },
        dismissButton = { TextButton({ alTerminar(emptyList()) }) { Text("Cancelar") } },
    ) else LaunchedEffect(Unit) {
        // Girar corta el borrado por la mitad: si no se espera ninguna respuesta, hay que seguir donde iba.
        if (!esperando && trabajo == null) unoPorUno()
    }
}

/** Cambia el nombre del archivo sin tocar la extensión. */
@Composable
fun RenombrarVideo(v: Video, alTerminar: () -> Unit) {
    val context = LocalContext.current
    val ambito = rememberCoroutineScope()
    var escrito by rememberSaveable { mutableStateOf(v.nombre.substringBeforeLast('.')) }
    var nombre by rememberSaveable { mutableStateOf<String?>(null) }
    var pedir: (IntentSenderRequest) -> Unit = {}
    var yaPedido by rememberSaveable { mutableStateOf(false) }
    var esperando by rememberSaveable { mutableStateOf(false) }
    var trabajo by remember { mutableStateOf<Job?>(null) }
    fun fin(bien: Boolean) {
        if (!bien) Toast.makeText(context, "No se pudo cambiar el nombre. Puede que ya haya otro igual.", Toast.LENGTH_LONG).show()
        alTerminar()
    }
    fun aplicar() {
        val nuevo = nombre ?: return alTerminar()
        trabajo = ambito.launch {
            val h = withContext(Dispatchers.IO) { intentar { renombrarEnElSistema(context, v, nuevo) } }
            if (h is Hecho.Permiso && !yaPedido) { yaPedido = true; esperando = true; pedir(h.pedido) } else fin(h == Hecho.Si)
        }
    }
    val sistema = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r -> esperando = false; if (r.resultCode == Activity.RESULT_OK) aplicar() else alTerminar() }
    pedir = sistema::launch
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { si -> esperando = false; if (si) aplicar() else alTerminar() }
    // Girar mientras se aplicaba deja esto abierto sin ventana; repetir el cambio podría añadir un «(1)».
    LaunchedEffect(Unit) { if (nombre != null && !esperando && trabajo == null) alTerminar() }
    if (nombre == null) {
        val valido = nombreNuevo(v.nombre, escrito)
        AlertDialog(
            onDismissRequest = alTerminar, modifier = Modifier.imePadding(), properties = DialogoConTeclado,
            title = { Text("Cambiar nombre") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { CampoTexto(escrito, { escrito = it }, "Nombre", Modifier.fillMaxWidth(), fondo = CampoEnDialogo) } },
            confirmButton = {
                TextButton({
                    nombre = valido
                    when {
                        valido == v.nombre -> alTerminar()
                        Build.VERSION.SDK_INT >= 30 -> runCatching { esperando = true; sistema.launch(pedidoDe(MediaStore.createWriteRequest(context.contentResolver, listOf(v.uri)))) }.onFailure { fin(false) }
                        Build.VERSION.SDK_INT == 29 -> aplicar()
                        else -> { esperando = true; permiso.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) }
                    }
                }, enabled = valido != null) { Text("Guardar") }
            },
            dismissButton = { TextButton(alTerminar) { Text("Cancelar") } },
        )
    }
}
