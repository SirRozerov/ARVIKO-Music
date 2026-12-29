package org.arviko.music.ui

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arviko.music.MusicViewModel
import org.arviko.music.acerca.Enlaces
import org.arviko.music.data.CancionDeLista
import org.arviko.music.data.EnlaceLista
import org.arviko.music.data.ListaCompartida
import org.arviko.music.data.Song
import org.arviko.music.data.buscarEnBiblioteca

// El QR con más de esto sale con cuadros tan pequeños que muchas cámaras no lo leen de la pantalla de otro teléfono.
internal const val MAX_QR_LISTA = 458
// WhatsApp y Telegram parten los mensajes de unos 4000 caracteres, y un enlace partido no abre.
private const val MAX_ENLACE_LISTA = 3500

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompartirListaHoja(nombre: String, canciones: List<Song>, onCerrar: () -> Unit) = Hoja(onCerrar) {
    val context = LocalContext.current
    val ambito = rememberCoroutineScope()
    val lista = remember(nombre, canciones) { ListaCompartida(nombre, canciones.map { CancionDeLista(it.title, it.artist) }) }
    val qr = remember(lista) { if (Enlaces.publicada) EnlaceLista.escribir(Enlaces.LISTA, lista, MAX_QR_LISTA) else null }
    val enlace = remember(lista) { if (Enlaces.publicada) EnlaceLista.escribir(Enlaces.LISTA, lista, MAX_ENLACE_LISTA) else null }
    val imagen by produceState<Bitmap?>(null, lista, qr) {
        value = withContext(Dispatchers.IO) { laminaDeLista(context, nombre, canciones, canciones.take(4).map { leerPortada(context, it, 360) }, qr?.first) }
    }
    val alto = (LocalConfiguration.current.screenHeightDp * 0.52f).dp.coerceIn(150.dp, 460.dp)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Compartir lista", Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge)
        Box(Modifier.padding(vertical = 14.dp).height(alto), contentAlignment = Alignment.Center) {
            Crossfade(imagen, label = "lamina") { b ->
                val m = Modifier.height(alto).aspectRatio(9f / 16f).clip(RoundedCornerShape(16.dp))
                if (b != null) Image(b.asImageBitmap(), "Así se verá la imagen", m) else Box(m.background(Card))
            }
        }
        val aviso = when {
            qr == null || enlace == null -> "Lleva los nombres de las canciones, no los archivos."
            enlace.second < canciones.size -> "Es una lista muy larga: el enlace lleva las primeras ${enlace.second} canciones y el código, ${qr.second}. Van los nombres, no los archivos."
            qr.second < canciones.size -> "El código lleva las primeras ${qr.second} canciones; el enlace que va con la imagen las lleva todas. Van los nombres, no los archivos."
            else -> "Quien la abra en ARVIKO Music verá cuáles tiene ya. Van los nombres, no los archivos."
        }
        Text(aviso, color = TextSoft, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        PrimaryButton("Compartir imagen", Ico.Share, Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp).heightIn(min = 48.dp)) {
            imagen?.let { b -> ambito.launch { withContext(Dispatchers.IO) { compartirLamina(context, b, "lista", enlace?.let { "Mi lista «$nombre» en ARVIKO Music:\n${it.first}" }) }; onCerrar() } }
        }
    }
}

@Composable
fun ListaRecibidaScreen(vm: MusicViewModel, lista: ListaCompartida, onAbrir: (Dest) -> Unit, onBack: () -> Unit) {
    val songs by vm.songs.collectAsState()
    val mias by produceState<List<Song?>?>(null, songs, lista) { value = withContext(Dispatchers.Default) { buscarEnBiblioteca(lista, songs) } }
    val ambito = rememberCoroutineScope()
    val tengo = mias.orEmpty().filterNotNull()
    Column {
        BackHeader("Lista compartida", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(lista.nombre, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (mias != null) Text(
                        when (tengo.size) {
                            0 -> "Todavía no tienes ninguna de sus ${lista.canciones.size} canciones en este teléfono."
                            lista.canciones.size -> "Tienes todas sus canciones."
                            else -> "Tienes ${tengo.size} de ${lista.canciones.size} canciones."
                        }, color = TextSoft, style = MaterialTheme.typography.bodyMedium,
                    )
                    if (tengo.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton("Guardar lista", Ico.Plus) { ambito.launch { val id = vm.crearLista(lista.nombre, tengo); onBack(); onAbrir(Dest.Playlist(id)) } }
                        SecondaryButton("Reproducir", Ico.Play) { vm.player.play(tengo, 0) }
                    }
                }
            }
            items(lista.canciones.size) { i ->
                val c = lista.canciones[i]
                val mia = mias?.getOrNull(i)
                Row(
                    Modifier.fillMaxWidth().clip(FormaFila).background(Card).then(if (mia != null) Modifier.clickable { vm.player.play(listOf(mia), 0) } else Modifier)
                        .heightIn(min = 54.dp).padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (mia != null) TextMain else TextSoft, style = MaterialTheme.typography.titleSmall)
                        Text(c.artista, maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextSoft, style = MaterialTheme.typography.bodySmall)
                    }
                    if (mia != null) Icon(Ico.Check, "La tienes", tint = ArvikoBlueSoft, modifier = Modifier.padding(start = 10.dp).size(18.dp))
                    else if (mias != null) Text("No la tienes", Modifier.padding(start = 10.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun AbrirListaDialogo(onDismiss: () -> Unit, onOk: (ListaCompartida) -> Unit) {
    var enlace by remember { mutableStateOf("") }
    var mal by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss, modifier = Modifier.imePadding(), properties = DialogoConTeclado, containerColor = CardHigh,
        title = { Text("Abrir lista compartida") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pega el enlace que te mandaron.", color = TextSoft)
                CampoTexto(enlace, { enlace = it; mal = false }, "Enlace", Modifier.fillMaxWidth(), fondo = CampoEnDialogo)
                if (mal) Text("Ese enlace no trae una lista. Cópialo entero y prueba otra vez.", color = RojoAviso, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton({ EnlaceLista.buscar(enlace)?.let(onOk) ?: run { mal = true } }, enabled = enlace.isNotBlank()) { Text("Abrir") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}
