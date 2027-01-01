package org.arviko.music.ui

import android.Manifest
import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arviko.music.MusicViewModel
import org.arviko.music.data.Song

private const val MAX_ENVIO = 100

/** Devuelve si se pudo abrir el menú de Android para elegir a dónde van. */
fun enviarCanciones(context: Context, songs: List<Song>): Boolean {
    if (songs.isEmpty()) return false
    if (songs.size == 1) { enviarCancion(context, songs[0]); return true }
    if (songs.size > MAX_ENVIO) { Toast.makeText(context, "Se pueden enviar hasta $MAX_ENVIO canciones a la vez", Toast.LENGTH_LONG).show(); return false }
    val enviar = Intent(Intent.ACTION_SEND_MULTIPLE).setType("audio/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(songs.map { it.uri })).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    enviar.clipData = ClipData.newRawUri("Canciones", songs[0].uri).apply { songs.drop(1).forEach { addItem(ClipData.Item(it.uri)) } }
    context.startActivity(Intent.createChooser(enviar, "Enviar ${songs.size} canciones").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    return true
}

fun enviarCancion(context: Context, song: Song) {
    val enviar = Intent(Intent.ACTION_SEND).setType(context.contentResolver.getType(song.uri) ?: "audio/*").putExtra(Intent.EXTRA_STREAM, song.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    enviar.clipData = ClipData.newRawUri(song.title, song.uri)
    context.startActivity(Intent.createChooser(enviar, "Enviar «${song.title}»").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Borrar no tiene vuelta atrás: siempre se pregunta aquí, y Android 10 o más vuelve a preguntar por su cuenta. */
class BorrarCancion internal constructor(val activo: Boolean, val preguntar: () -> Unit, val Aviso: @Composable () -> Unit)

private sealed interface Borrado {
    data object Listo : Borrado
    data object Fallo : Borrado
    class Permiso(val pedido: IntentSenderRequest) : Borrado
}

private fun borrar(context: Context, song: Song): Borrado = try {
    if (context.contentResolver.delete(song.uri, null, null) > 0) Borrado.Listo else Borrado.Fallo
} catch (e: SecurityException) {
    if (Build.VERSION.SDK_INT >= 29 && e is RecoverableSecurityException) Borrado.Permiso(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build()) else Borrado.Fallo
}

/** [alCancelar] si la persona se arrepiente antes de borrar nada; [alTerminar] después de intentarlo. */
@Composable
fun rememberBorrar(songs: List<Song>, vm: MusicViewModel, alCancelar: () -> Unit, alTerminar: () -> Unit = alCancelar): BorrarCancion {
    val context = LocalContext.current
    val ambito = rememberCoroutineScope()
    var activo by remember { mutableStateOf(false) }
    var esperando by remember { mutableStateOf(false) }
    val faltan = remember { ArrayDeque(songs) }
    val borradas = remember { mutableListOf<Song>() }
    val yaPedidas = remember { HashSet<Long>() }
    fun cancelar() { activo = false; alCancelar() }
    fun terminar() {
        vm.porBorrar = emptyList()
        if (borradas.isNotEmpty()) vm.trasBorrar(borradas.toList())
        Toast.makeText(context, textoBorradas(songs, borradas.size), Toast.LENGTH_SHORT).show()
        alTerminar()
    }
    var pedir: (IntentSenderRequest) -> Unit = {}
    // En Android 10 el permiso se da canción por canción y no borra nada: hay que volver a intentarlo con la misma.
    fun directo() {
        ambito.launch {
            while (faltan.isNotEmpty()) {
                val s = faltan.first()
                val b = withContext(Dispatchers.IO) { borrar(context, s) }
                if (b is Borrado.Permiso && yaPedidas.add(s.id)) { pedir(b.pedido); return@launch }
                if (b == Borrado.Listo) borradas += s
                faltan.removeFirst()
            }
            terminar()
        }
    }
    val reintento = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r -> if (r.resultCode == Activity.RESULT_OK) directo() else terminar() }
    pedir = reintento::launch
    val sistema = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r -> if (r.resultCode == Activity.RESULT_OK) borradas += songs; terminar() }
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { si -> if (si) directo() else terminar() }
    return BorrarCancion(activo, { activo = true }) {
        if (!esperando) AlertDialog(
            onDismissRequest = ::cancelar, containerColor = CardHigh,
            title = { Text(if (songs.size == 1) "¿Borrar esta canción?" else "¿Borrar ${songs.size} canciones?") },
            text = {
                Text(
                    if (songs.size == 1) "«${songs[0].title}» se borra del teléfono para siempre, no solo de ARVIKO Music. No se puede recuperar."
                    else "${nombresCortos(songs)} se borran del teléfono para siempre, no solo de ARVIKO Music. No se pueden recuperar.",
                )
            },
            confirmButton = {
                TextButton({
                    esperando = true
                    vm.porBorrar = songs
                    when {
                        Build.VERSION.SDK_INT >= 30 -> runCatching { sistema.launch(IntentSenderRequest.Builder(MediaStore.createDeleteRequest(context.contentResolver, songs.map { it.uri }).intentSender).build()) }.onFailure { terminar() }
                        Build.VERSION.SDK_INT == 29 -> directo()
                        else -> permiso.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    }
                }) { Text("Borrar", color = RojoAviso) }
            },
            dismissButton = { TextButton(::cancelar) { Text("Cancelar") } },
        )
    }
}

internal fun nombresCortos(songs: List<Song>): String {
    val vistas = songs.take(if (songs.size == 3) 3 else 2).map { "«${it.title}»" }
    val resto = songs.size - vistas.size
    return if (resto > 0) vistas.joinToString(", ") + " y $resto más" else vistas.dropLast(1).joinToString(", ") + " y " + vistas.last()
}

internal fun textoBorradas(songs: List<Song>, borradas: Int): String = when {
    borradas == 0 -> if (songs.size == 1) "No se borró" else "No se borró ninguna"
    songs.size == 1 -> "«${songs[0].title}» borrada"
    borradas < songs.size -> "Se borraron $borradas de ${songs.size}"
    else -> "$borradas canciones borradas"
}

/** Aviso con vuelta atrás que se va solo. */
@Composable
fun AvisoDeshacer(vm: MusicViewModel) {
    val aviso by vm.deshacer.collectAsState()
    LaunchedEffect(aviso) { if (aviso != null) { kotlinx.coroutines.delay(6_000); vm.deshacer.value = null } }
    aviso?.let { a -> FilaDeshacer(a.texto) { a.hacer(); vm.deshacer.value = null } }
}

@Composable
private fun FilaDeshacer(texto: String, alDeshacer: () -> Unit) {
    Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth().clip(FormaCaja).background(CardTop).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextoQueCabe(texto, MaterialTheme.typography.titleSmall, Modifier.weight(1f), TextMain)
        TextButton(alDeshacer) { Text("Deshacer", color = ArvikoBlueSoft) }
    }
}
