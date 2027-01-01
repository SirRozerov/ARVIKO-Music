package org.arviko.music.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.runtime.mutableLongStateOf
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arviko.music.App
import org.arviko.music.clip.EnGaleria
import org.arviko.music.clip.EstadoClip
import org.arviko.music.clip.TemaClip
import org.arviko.music.data.Galeria
import org.arviko.music.data.Letra
import org.arviko.music.data.Letras
import org.arviko.music.data.Song
import org.arviko.music.data.TipoGaleria
import java.io.File

private const val MAX_LINEAS = 4
private const val VOLVIENDO_MS = 700L

internal enum class Pestana(val nombre: String) { Foto("Foto"), Video("Video"), Edit("Edit") }

/** Hoja para mandar una canción a los amigos: como foto, como video corto o como edit. [tienda] se abre encima y avisa al cerrarse. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompartirCancion(song: Song, letra: Letra?, posicionMs: Long, tienda: (@Composable (() -> Unit) -> Unit)? = null, onCerrar: () -> Unit) {
    val context = LocalContext.current
    val taller = remember { (context.applicationContext as App).clips }
    val estado by taller.estado.collectAsState()
    val ahora by rememberUpdatedState(estado)
    // Un roce hacia abajo tiraría el video a medio crear, y con el video listo se perdería lo elegido: ahí la hoja no se cierra.
    // En un mismo gesto la hoja pregunta varias veces: tras volver al editor, la segunda ya lo encontraría abierto y lo cerraría.
    var volvioEn by remember { mutableLongStateOf(-VOLVIENDO_MS) }
    fun seCierra() = when {
        ahora is EstadoClip.Creando || SystemClock.uptimeMillis() - volvioEn < VOLVIENDO_MS -> false
        ahora is EstadoClip.Listo -> { volvioEn = SystemClock.uptimeMillis(); taller.volver(); false }
        else -> true
    }
    val hoja = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != SheetValue.Hidden || seCierra() })
    fun cerrar() { taller.soltar(); onCerrar() }
    Hoja({ if (seCierra()) cerrar() }, hoja, liso = FondoFormulario) {
        BackHandler(estado is EstadoClip.Creando || estado is EstadoClip.Listo) { taller.volver() }
        // Con la búsqueda automática apagada puede haber una letra guardada de antes: se usa sin salir a internet.
        val cambios by Letras.cambios.collectAsState()
        val guardada by produceState(letra, letra, song.id, cambios) { value = letra ?: Letras.alPonerCancion(context, song, false) }
        ContenidoCompartir(song, guardada, posicionMs, tienda, ::cerrar)
    }
}

@Composable
fun ContenidoCompartir(song: Song, letra: Letra?, posicionMs: Long, tienda: (@Composable (() -> Unit) -> Unit)? = null, onCerrar: () -> Unit) {
    val context = LocalContext.current
    val taller = remember { (context.applicationContext as App).clips }
    val delTaller by taller.estado.collectAsState()
    // Si la canción desaparece del teléfono, su hoja se cierra sin avisar al taller: lo suyo no debe salir al compartir otra.
    val estado = delTaller.takeIf { it.songId == null || it.songId == song.id } ?: EstadoClip.Eligiendo
    LaunchedEffect(song.id) { if (taller.estado.value.songId.let { it != null && it != song.id }) taller.soltar() }
    var pestana by rememberSaveable { mutableStateOf(Pestana.Foto) }
    var enTienda by rememberSaveable { mutableStateOf(false) }
    var poniendoLetra by rememberSaveable { mutableStateOf(false) }
    if (pestana != Pestana.Foto) MusicaApartada()
    // Al volver del video, el editor sigue como se dejó: trozo, duración, forma y sitio de la lista.
    val editor = rememberSaveableStateHolder()
    when (val e = estado) {
        is EstadoClip.Creando -> CreandoVideo(e.avance, if (e.edit) "Creando tu edit" else "Creando tu video", e.conVideo, taller.muestra.collectAsState().value, taller::cancelar)
        is EstadoClip.Listo -> VideoListo(e) { taller.volver() }
        // El editor y la letra harían sonar la canción a la vez: mientras se pone la letra o se mira la tienda, el editor espera guardado.
        else -> if (poniendoLetra) { Box(Modifier.fillMaxWidth().height(320.dp)); PonerLetra(song, devuelveLaMusica = pestana == Pestana.Foto) { poniendoLetra = false } }
        else if (enTienda && tienda != null) { Box(Modifier.fillMaxWidth().height(320.dp)); tienda { enTienda = false } } else {
            val fallo = (e as? EstadoClip.Fallo)?.texto
            val pestanas: @Composable () -> Unit = {
                Text("Compartir canción", style = MaterialTheme.typography.titleLarge)
                PestanasDeCompartir(pestana) { pestana = it; if (estado is EstadoClip.Fallo) taller.volver() }
            }
            when (pestana) {
                Pestana.Foto -> FotoDeCancion(song, letra, posicionMs, onCerrar, pestanas)
                Pestana.Video -> editor.SaveableStateProvider(song.id) { ConSuDuracion(song, pestanas) { EditorDeVideo(it, letra, posicionMs, fallo, { poniendoLetra = true }, pestanas) } }
                Pestana.Edit -> editor.SaveableStateProvider("edit-${song.id}") { ConSuDuracion(song, pestanas) { ElegirEdit(it, letra, posicionMs, fallo, { poniendoLetra = true }, tienda?.let { { enTienda = true } }, pestanas) } }
            }
        }
    }
}

/** Lo que sonaba espera mientras se elige y se mira el video, y sigue al cerrar la hoja o pasar a «Foto». */
@Composable
private fun MusicaApartada() {
    val jugador = (LocalContext.current.applicationContext as App).player
    val actividad = LocalActivity.current
    DisposableEffect(Unit) { onDispose { if (actividad?.isChangingConfigurations != true) jugador.devolver() } }
}

@Composable
private fun PestanasDeCompartir(elegida: Pestana, alCambiar: (Pestana) -> Unit) {
    Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(FormaCaja).background(CardHigh).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        @Composable fun una(p: Pestana, icono: ImageVector) = Row(
            Modifier.weight(1f).clip(FormaBoton).background(if (elegida == p) ArvikoBlue else CardHigh).selectable(elegida == p, role = Role.Tab) { alCambiar(p) }.heightIn(min = 44.dp).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            val color = if (elegida == p) SobreBoton else TextSoft
            Icon(icono, null, tint = color, modifier = Modifier.size(18.dp))
            TextoAjustado(p.nombre, MaterialTheme.typography.labelLarge, Modifier.padding(start = 8.dp), color)
        }
        una(Pestana.Foto, Ico.Gallery)
        una(Pestana.Video, Ico.Video)
        una(Pestana.Edit, Ico.Tijeras)
    }
}

/** Antes de Android 10, guardar en la galería pide permiso. */
@Composable
internal fun guardaEnGaleria(guardar: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val ahora by rememberUpdatedState(guardar)
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { si ->
        if (si) ahora() else Toast.makeText(context, "Sin ese permiso no puedo guardar en la galería", Toast.LENGTH_LONG).show()
    }
    return {
        if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) permiso.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        else ahora()
    }
}

internal fun textoDeGaleria(e: EnGaleria) = when (e) { EnGaleria.No -> "Guardar en la galería"; EnGaleria.Guardando -> "Guardando…"; EnGaleria.Si -> "Guardado en la galería" }

/** La imagen lista para mandar. Si la canción tiene letra guardada, deja elegir qué líneas salen. */
@Composable
private fun FotoDeCancion(song: Song, letra: Letra?, posicionMs: Long, onCerrar: () -> Unit, pestanas: @Composable () -> Unit) {
    val context = LocalContext.current
    val ambito = rememberCoroutineScope()
    val lineas = remember(letra) { letra?.lineas?.map { it.texto }?.filter { it.isNotBlank() }.orEmpty() }
    var elegidas by remember(lineas) {
        val ahora = letra?.takeIf { it.sincronizada }?.let { l -> l.lineas.getOrNull(Letras.indiceActual(l.lineas, posicionMs))?.texto }
        mutableStateOf(lineas.indexOf(ahora).takeIf { it >= 0 }?.let { setOf(it) } ?: emptySet())
    }
    val aspecto by org.arviko.music.data.Monedas.aspecto.collectAsState()
    val portada by produceState<Bitmap?>(null, song.id, song.coverPath) { value = withContext(Dispatchers.IO) { leerPortada(context, song, 900) } }
    val baile = rememberBaile(song)
    val accesorios by org.arviko.music.data.Monedas.accesorios.collectAsState()
    val imagen by produceState<Bitmap?>(null, portada, elegidas, aspecto, baile, accesorios) { value = withContext(Dispatchers.Default) { laminaDeCancion(context, song, portada, elegidas.sorted().map { lineas[it] }, TemaClip.deLaApp(), baile, accesorios) } }
    var enGaleria by remember(imagen) { mutableStateOf(EnGaleria.No) }
    val altoImagen = (LocalConfiguration.current.screenHeightDp * if (lineas.isEmpty()) 0.48f else 0.36f).dp.coerceIn(150.dp, 460.dp)

    val poco = cabeceraEstorba()
    val vista: @Composable () -> Unit = {
        pestanas()
        Box(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 14.dp).height(altoImagen), contentAlignment = Alignment.Center) {
            Crossfade(imagen, label = "lamina") { b ->
                if (b != null) Image(b.asImageBitmap(), "Así se verá la imagen", Modifier.height(altoImagen).aspectRatio(9f / 16f).clip(RoundedCornerShape(16.dp)))
                else Box(Modifier.height(altoImagen).aspectRatio(9f / 16f).clip(RoundedCornerShape(16.dp)).background(Card))
            }
        }
        if (lineas.isNotEmpty()) Text("Toca las líneas de la letra que quieras poner (hasta $MAX_LINEAS)", Modifier.padding(bottom = 5.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall)
    }
    val guardar = guardaEnGaleria {
        val b = imagen
        if (b != null && enGaleria == EnGaleria.No) {
            enGaleria = EnGaleria.Guardando
            ambito.launch {
                val bien = withContext(Dispatchers.IO) {
                    val temporal = File(File(context.cacheDir, "compartir").apply { mkdirs() }, "foto-galeria.png")
                    runCatching { temporal.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; Galeria.guardar(context, temporal, song.title, TipoGaleria.Foto) }.isSuccess.also { temporal.delete() }
                }
                enGaleria = if (bien) EnGaleria.Si else EnGaleria.No
                Toast.makeText(context, if (bien) "Foto guardada en tu galería" else "No se pudo guardar la foto. Mira si queda espacio.", Toast.LENGTH_LONG).show()
            }
        }
    }
    Column(Modifier.padding(horizontal = 18.dp)) {
        if (!poco) vista()
        val lista = rememberLazyListState(if (poco) 0 else (elegidas.minOrNull() ?: 0).let { (it - 1).coerceAtLeast(0) })
        LazyColumn(Modifier.weight(1f, fill = false), lista, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (poco) item { Column { vista() } }
            items(lineas.size) { i ->
                val si = i in elegidas
                Row(
                    Modifier.fillMaxWidth().clip(FormaFila).background(if (si) AzulHondo else Barra)
                        .clickable { elegidas = if (si) elegidas - i else if (elegidas.size < MAX_LINEAS) elegidas + i else elegidas }.heightIn(min = 44.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(lineas[i], Modifier.weight(1f), color = if (si) ArvikoBlueSoft else TextMain, style = MaterialTheme.typography.bodyMedium)
                    if (si) Icon(Ico.Check, "Elegida", tint = ArvikoBlueSoft, modifier = Modifier.size(17.dp))
                }
            }
        }
        PrimaryButton("Compartir imagen", Ico.Share, Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp)) {
            imagen?.let { b -> ambito.launch { withContext(Dispatchers.IO) { compartirLamina(context, b, "cancion") }; onCerrar() } }
        }
        SecondaryButton(textoDeGaleria(enGaleria), if (enGaleria == EnGaleria.Si) Ico.Check else Ico.Download, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp).heightIn(min = 48.dp), guardar)
    }
}
