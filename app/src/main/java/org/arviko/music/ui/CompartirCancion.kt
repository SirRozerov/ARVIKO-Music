package org.arviko.music.ui

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arviko.music.data.Letra
import org.arviko.music.data.Letras
import org.arviko.music.data.Song

private const val MAX_LINEAS = 4

/** Hoja con la imagen lista para mandar. Si la canción tiene letra guardada, deja elegir qué líneas salen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompartirCancion(song: Song, letra: Letra?, posicionMs: Long, onCerrar: () -> Unit) {
    Hoja(onCerrar, liso = FondoFormulario) {
        val context = LocalContext.current
        // Con la búsqueda automática apagada puede haber una letra guardada de antes: se usa sin salir a internet.
        val guardada by produceState(letra, letra, song.id) { value = letra ?: Letras.alPonerCancion(context, song, false) }
        ContenidoCompartir(song, guardada, posicionMs, onCerrar)
    }
}

@Composable
fun ContenidoCompartir(song: Song, letra: Letra?, posicionMs: Long, onCerrar: () -> Unit) {
    val context = LocalContext.current
    val ambito = rememberCoroutineScope()
    val lineas = remember(letra) { letra?.lineas?.map { it.texto }?.filter { it.isNotBlank() }.orEmpty() }
    var elegidas by remember(lineas) {
        val ahora = letra?.takeIf { it.sincronizada }?.let { l -> l.lineas.getOrNull(Letras.indiceActual(l.lineas, posicionMs))?.texto }
        mutableStateOf(lineas.indexOf(ahora).takeIf { it >= 0 }?.let { setOf(it) } ?: emptySet())
    }
    val portada by produceState<Bitmap?>(null, song.id, song.coverPath) { value = withContext(Dispatchers.IO) { leerPortada(context, song, 900) } }
    val imagen by produceState<Bitmap?>(null, portada, elegidas) { value = withContext(Dispatchers.Default) { laminaDeCancion(context, song, portada, elegidas.sorted().map { lineas[it] }) } }
    val altoImagen = (LocalConfiguration.current.screenHeightDp * if (lineas.isEmpty()) 0.56f else 0.42f).dp.coerceIn(150.dp, 460.dp)

    val poco = cabeceraEstorba()
    val vista: @Composable () -> Unit = {
        Text("Compartir canción", style = MaterialTheme.typography.titleLarge)
        Box(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 14.dp).height(altoImagen), contentAlignment = Alignment.Center) {
            Crossfade(imagen, label = "lamina") { b ->
                if (b != null) Image(b.asImageBitmap(), "Así se verá la imagen", Modifier.height(altoImagen).aspectRatio(9f / 16f).clip(RoundedCornerShape(16.dp)))
                else Box(Modifier.height(altoImagen).aspectRatio(9f / 16f).clip(RoundedCornerShape(16.dp)).background(Card))
            }
        }
        if (lineas.isNotEmpty()) Text("Toca las líneas de la letra que quieras poner (hasta $MAX_LINEAS)", Modifier.padding(bottom = 5.dp), color = TextSoft, style = MaterialTheme.typography.bodySmall)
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
        PrimaryButton("Compartir imagen", Ico.Share, Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp).heightIn(min = 48.dp)) {
            imagen?.let { b -> ambito.launch { withContext(Dispatchers.IO) { compartirLamina(context, b, "cancion") }; onCerrar() } }
        }
    }
}
