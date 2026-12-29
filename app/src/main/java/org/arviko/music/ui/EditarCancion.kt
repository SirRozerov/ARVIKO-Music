package org.arviko.music.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.arviko.music.MusicViewModel
import org.arviko.music.data.FichaCancion
import org.arviko.music.data.Song
import org.arviko.music.data.SongEdit
import org.arviko.music.data.guardarFoto


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditarCancion(song: Song, vm: MusicViewModel, onHecho: (() -> Unit)? = null, onCerrar: () -> Unit) {
    val hoja = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ambito = rememberCoroutineScope()
    fun cerrar(luego: () -> Unit = onCerrar) { ambito.launch { hoja.hide() }.invokeOnCompletion { luego() } }
    val hecho = onHecho ?: onCerrar
    val ficha by produceState<FichaCancion?>(null, song.id) { value = vm.ficha(song) }
    Hoja(onCerrar, hoja, FondoFormulario) {
        ficha?.let { f ->
            FormularioCancion(song, f, alCancelar = { cerrar() }, alRestaurar = { vm.quitarCambios(song.id); cerrar(hecho) }) { cambio, letra -> vm.guardarCambios(cambio, letra); cerrar(hecho) }
        } ?: Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = ArvikoBlueLight) }
    }
}

@Composable
fun FormularioCancion(song: Song, ficha: FichaCancion, alCancelar: () -> Unit, alRestaurar: () -> Unit, alGuardar: (SongEdit, String?) -> Unit) {
    val context = LocalContext.current
    val ambito = rememberCoroutineScope()
    var d by remember(ficha) { mutableStateOf(ficha.datos) }
    var letra by remember(ficha) { mutableStateOf(ficha.letra) }
    var mas by remember { mutableStateOf(false) }
    var errorFoto by remember { mutableStateOf(false) }
    val elegirFoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) ambito.launch { val ruta = guardarFoto(context, song.id, uri); errorFoto = ruta == null; if (ruta != null) d = d.copy(coverPath = ruta) }
    }
    Column(Modifier.imePadding()) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Text("Editar canción", style = MaterialTheme.typography.titleLarge)
            val foto: @Composable () -> Unit = { FotoEditable(song, d.coverPath) { elegirFoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }
            val principales: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Campo("Título", d.title, song.title) { d = d.copy(title = it) }
                    Campo("Artista", d.artist, song.artist) { d = d.copy(artist = it) }
                }
            }
            if (estrecha()) Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { foto(); principales(Modifier.fillMaxWidth()) }
            else Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) { Box(Modifier.padding(top = 21.dp)) { foto() }; principales(Modifier.weight(1f)) }
            if (errorFoto) Text("No pude abrir esa foto. Prueba con otra.", Modifier.padding(top = 8.dp), color = RojoAviso, style = MaterialTheme.typography.bodySmall)
            Campo("Álbum", d.album, "Sin álbum", Modifier.padding(top = 14.dp)) { d = d.copy(album = it) }
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Campo("Género", d.genre, "Sin género", Modifier.weight(1.8f)) { d = d.copy(genre = it) }
                Campo("Año", d.year, "Sin año", Modifier.weight(1f), numeros = true) { d = d.copy(year = it.filter(Char::isDigit).take(4)) }
            }
            BotonMas(mas) { mas = !mas }
            AnimatedVisibility(mas, enter = if (sinAnimaciones()) EnterTransition.None else expandVertically() + fadeIn(), exit = if (sinAnimaciones()) ExitTransition.None else shrinkVertically() + fadeOut()) {
                Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Campo("Pista", d.track, "N.º", Modifier.weight(1f), numeros = true) { d = d.copy(track = it.filter(Char::isDigit).take(3)) }
                        Campo("Compositor", d.composer, "Sin compositor", Modifier.weight(2.4f)) { d = d.copy(composer = it) }
                    }
                    Campo("Comentario", d.comment, "Lo que quieras apuntar", lineas = 3) { d = d.copy(comment = it) }
                    Campo("Letra", letra, "Pega aquí la letra", lineas = 8) { letra = it }
                }
            }
            Text(
                listOf(ficha.archivo, ficha.detalle).filter { it.isNotBlank() }.joinToString("\n") + "\nLos cambios se guardan en ARVIKO Music. El archivo no se toca.",
                Modifier.padding(top = 14.dp, bottom = 6.dp, start = 2.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
            )
            if (ficha.yaEditada) TextButton(alRestaurar, contentPadding = PaddingValues(horizontal = 2.dp)) { Text("Volver a los datos del archivo", color = ArvikoBlueSoft) }
        }
        val guardar = {
            alGuardar(d.copy(title = d.title.trim(), artist = d.artist.trim(), album = d.album.trim(), genre = d.genre.trim(), composer = d.composer.trim(), comment = d.comment.trim()), letra.takeIf { it != ficha.letra })
        }
        val hueco = Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 14.dp)
        if (anchoUtil() < 290f) Column(hueco, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PrimaryButton("Guardar cambios", modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), onClick = guardar)
            SecondaryButton("Cancelar", modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), onClick = alCancelar)
        } else Row(hueco, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Cancelar", modifier = Modifier.weight(1f).heightIn(min = 48.dp), onClick = alCancelar)
            PrimaryButton("Guardar cambios", modifier = Modifier.weight(1.6f).heightIn(min = 48.dp), onClick = guardar)
        }
    }
}

@Composable
private fun FotoEditable(song: Song, nueva: String?, alTocar: () -> Unit) {
    Box(Modifier.size(123.dp).clip(RoundedCornerShape(14.dp)).pulsable().clickable(onClickLabel = "Cambiar la foto", onClick = alTocar)) {
        val b = rememberFileBitmap(nueva, 400)
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else CoverFill(song, 400, Modifier.fillMaxSize())
        Text(
            "Cambiar foto", Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.72f)).padding(vertical = 8.dp), color = Color.White,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1, style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun BotonMas(abierto: Boolean, alTocar: () -> Unit) {
    val giro by animateFloatAsState(if (abierto) 180f else 0f, label = "mas")
    Row(
        Modifier.fillMaxWidth().padding(top = 18.dp).clip(FormaFila).background(Barra).clickable(onClick = alTocar).heightIn(min = 58.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Más", style = MaterialTheme.typography.titleSmall)
            Text("Número de pista, compositor, comentario, letra", color = TextSoft, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Ico.Down, null, tint = TextSoft, modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = giro })
    }
}

@Composable
private fun Campo(nombre: String, valor: String, vacio: String, modifier: Modifier = Modifier, lineas: Int = 1, numeros: Boolean = false, alCambiar: (String) -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Text(nombre, Modifier.padding(start = 2.dp, bottom = 5.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        CampoTexto(
            valor, alCambiar, vacio, Modifier.fillMaxWidth(), lineas = lineas, nombre = nombre,
            teclado = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, keyboardType = if (numeros) KeyboardType.Number else KeyboardType.Text),
        )
    }
}
