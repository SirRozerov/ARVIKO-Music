package org.arviko.music.ui

import android.content.Intent
import android.provider.Settings as AjustesSistema
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.arviko.music.CompartirViewModel
import org.arviko.music.Envio
import org.arviko.music.MusicViewModel
import org.arviko.music.data.Catalogo
import org.arviko.music.descargas.RecibirDeTelefono
import org.arviko.music.telegram.bytesLegibles

@Composable
fun CompartirScreen(vm: CompartirViewModel, music: MusicViewModel, onDescargas: () -> Unit, onBack: () -> Unit) {
    var parte by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(ENVIAR) }
    fun ir(a: Int) { if (a != parte) vm.parar(); parte = a }
    val actividad = LocalContext.current as? android.app.Activity
    // Al girar el teléfono la pantalla se vuelve a crear, pero no se está saliendo: el envío debe seguir.
    DisposableEffect(Unit) { onDispose { if (actividad?.isChangingConfigurations != true) vm.parar() } }
    val vista = LocalView.current
    val envio by vm.envio.collectAsState()
    // Si la pantalla se apaga, muchos teléfonos cortan el Wi-Fi y el otro deja de recibir.
    DisposableEffect(envio is Envio.Activo) { vista.keepScreenOn = envio is Envio.Activo; onDispose { vista.keepScreenOn = false } }

    CabeceraQueSeVa({
        BackHeader(if (parte == LA_APP) "Pasar la app sin internet" else "Pasar canciones sin internet", onBack = onBack)
        FlowRow(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Enviar", parte == ENVIAR) { ir(ENVIAR) }
            Pill("Recibir", parte == RECIBIR) { ir(RECIBIR) }
            if (org.arviko.music.acerca.Enlaces.publicada) Pill("Pasar la app", parte == LA_APP) { ir(LA_APP) }
        }
    }) {
        when (parte) {
            RECIBIR -> Recibir(vm, onDescargas)
            LA_APP -> PasarLaApp(vm)
            else -> Enviar(vm, music)
        }
    }
}

private const val ENVIAR = 0
private const val RECIBIR = 1
private const val LA_APP = 2

@Composable
private fun PasarLaApp(vm: CompartirViewModel) {
    val envio by vm.envio.collectAsState()
    (envio as? Envio.Activo)?.let { return Compartiendo(vm, it) }
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        item { MascotTocable(MascotMood.Greeting, 96.dp) }
        (envio as? Envio.Fallo)?.let { f -> item { Text(f.texto, color = RojoAviso, textAlign = TextAlign.Center) } }
        item {
            if (envio == Envio.Preparando) CircularProgressIndicator(color = ArvikoBlueLight)
            else PrimaryButton("Empezar", Ico.Share, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { vm.compartirApp() }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(FormaCaja).background(Card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Regálale ARVIKO Music a un amigo", style = MaterialTheme.typography.titleMedium)
                listOf(
                    "1. Enciende el punto de acceso de este teléfono y que tu amigo se conecte a él. No gasta datos.",
                    "2. Toca «Empezar» y que tu amigo escanee el código con su cámara.",
                    "3. Se baja en su navegador. Al abrirla, Android le pide permiso para instalarla.",
                ).forEach { Text(it, color = TextSoft, style = MaterialTheme.typography.bodySmall) }
                TextButton({ runCatching { context.startActivity(Intent(AjustesSistema.ACTION_WIRELESS_SETTINGS)) } }, contentPadding = PaddingValues(0.dp)) { Text("Abrir ajustes del punto de acceso") }
            }
        }
    }
}

@Composable
private fun Instrucciones() {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(FormaCaja).background(Card).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("Cómo funciona", style = MaterialTheme.typography.titleSmall)
        Text("1. Los dos teléfonos en el mismo Wi-Fi. Si no hay Wi-Fi, enciende el punto de acceso de este teléfono y conecta el otro a él. No gasta datos.", color = TextSoft, style = MaterialTheme.typography.bodySmall)
        Text("2. Elige canciones y toca «Compartir».", color = TextSoft, style = MaterialTheme.typography.bodySmall)
        Text("3. En el otro teléfono: con ARVIKO Music, ve a Recibir y escribe la dirección. Sin ARVIKO, escanea el código con la cámara.", color = TextSoft, style = MaterialTheme.typography.bodySmall)
        TextButton({ runCatching { context.startActivity(Intent(AjustesSistema.ACTION_WIRELESS_SETTINGS)) } }, contentPadding = PaddingValues(0.dp)) { Text("Abrir ajustes del punto de acceso") }
    }
}

@Composable
private fun Enviar(vm: CompartirViewModel, music: MusicViewModel) {
    val envio by vm.envio.collectAsState()
    when (val e = envio) {
        is Envio.Activo -> Compartiendo(vm, e)
        Envio.Preparando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = ArvikoBlueLight) }
        else -> ElegirCanciones(vm, music, (e as? Envio.Fallo)?.texto)
    }
}

@Composable
private fun ElegirCanciones(vm: CompartirViewModel, music: MusicViewModel, error: String?) {
    val canciones by music.songs.collectAsState()
    val elegidas by vm.elegidas.collectAsState()
    var filtro by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val visibles = remember(canciones, filtro) { if (filtro.isBlank()) canciones else Catalogo.de(canciones).pistas(filtro) }
    CabeceraQueSeVa({
        if (elegidas.isNotEmpty()) Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(FormaCaja).background(AzulHondo).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(plural(elegidas.size, "elegida", "elegidas"), color = ArvikoBlueSoft, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            PrimaryButton("Compartir", Ico.ArrowRight) { vm.compartir(canciones.filter { it.id in elegidas }) }
        }
        error?.let { Text(it, color = RojoAviso, modifier = Modifier.padding(horizontal = 16.dp)) }
        CampoTexto(filtro, { filtro = it }, if (anchoUtil() < 300f) "Buscar" else "Buscar en tu música", Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), Ico.Search)
    }) {
        LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            item { Instrucciones() }
            if (visibles.size > 1) item {
                TextButton({ vm.elegirTodas(visibles.map { it.id }) }) { Text(if (visibles.all { it.id in elegidas }) "Quitar la selección" else "Elegir todas (${visibles.size})") }
            }
            items(visibles, key = { it.id }, contentType = { "cancion" }) { s ->
                val elegida = s.id in elegidas
                Row(
                    Modifier.fillMaxWidth().clip(FormaFila).background(if (elegida) AzulHondo else Card)
                        .clickable { vm.alternar(s.id) }.heightIn(min = 54.dp).padding(start = 14.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.padding(end = 12.dp).size(22.dp).clip(CircleShape).background(if (elegida) ArvikoBlue else Riel), contentAlignment = Alignment.Center) {
                        if (elegida) Icon(Ico.Check, "Elegida", tint = SobreBoton, modifier = Modifier.size(14.dp))
                    }
                    CoverArt(s, 40.dp, RoundedCornerShape(9.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        Text(s.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextSoft, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun Compartiendo(vm: CompartirViewModel, e: Envio.Activo) {
    LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, finDeLista()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Compartiendo ${if (e.esLaApp) "ARVIKO Music" else plural(e.canciones, "canción", "canciones")} · ${bytesLegibles(e.bytes)}", color = ArvikoBlueSoft, fontWeight = FontWeight.SemiBold) }
        if (e.enlaces.isEmpty()) item {
            Text("Este teléfono no está en ningún Wi-Fi. Enciende el punto de acceso o conéctate al Wi-Fi de casa; la dirección aparece sola.", color = TextSoft, textAlign = TextAlign.Center)
        } else {
            item { CodigoQr(e.enlaces.first(), 220.dp) }
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Dirección para el otro teléfono:", color = TextSoft)
                    TextoQueCabe(e.enlaces.first().removePrefix("http://").removeSuffix("/"), MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLineas = 1)
                    e.enlaces.drop(1).forEach { Text("o " + it.removePrefix("http://").removeSuffix("/"), color = TextSoft, style = MaterialTheme.typography.bodySmall) }
                }
            }
            item { Text("Deja esta pantalla abierta hasta que el otro termine.", color = TextSoft, textAlign = TextAlign.Center) }
            if (e.enviadas > 0) item { Text(if (e.esLaApp) "Pasada ${plural(e.enviadas, "vez", "veces")}" else "Enviadas: ${e.enviadas}", color = ArvikoBlueSoft) }
        }
        item { SecondaryButton("Dejar de compartir", Ico.Close, Modifier.fillMaxWidth()) { vm.parar() } }
    }
}

@Composable
private fun Recibir(vm: CompartirViewModel, onDescargas: () -> Unit) {
    val r by vm.recepcion.collectAsState()
    val elegidas by vm.elegidasRecibir.collectAsState()
    val hechas by vm.descargas.hechas.collectAsState()
    val aviso by vm.aviso.collectAsState()
    LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(bottom = 4.dp).clip(FormaCaja).background(Card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Escribe la dirección que sale en el otro teléfono.", color = TextSoft)
                CampoTexto(r.direccion, vm::cambiarDireccion, "192.168.43.1:41234/ABC123", Modifier.fillMaxWidth(), nombre = "Dirección")
                r.error?.let { Text(it, color = RojoAviso) }
                if (r.cargando) CircularProgressIndicator(color = ArvikoBlueLight) else PrimaryButton("Buscar canciones", Ico.Search, Modifier.fillMaxWidth(), vm::buscar)
            }
        }
        aviso?.let { a ->
            item {
                LaunchedEffect(a) { delay(4000); vm.aviso.value = null }
                Text(a, color = ArvikoBlueSoft, modifier = Modifier.fillMaxWidth().clip(FormaFila).background(AzulHondo).clickable(onClick = onDescargas).padding(12.dp))
            }
        }
        val base = r.base
        if (r.archivos.isNotEmpty() && base != null) {
            val aBajar = r.archivos.filter { it.indice in elegidas }
            item {
                Row(Modifier.fillMaxWidth().clip(FormaCaja).background(AzulHondo).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${plural(aBajar.size, "elegida", "elegidas")} · ${bytesLegibles(aBajar.sumOf { it.tamano.coerceAtLeast(0) })}", color = ArvikoBlueSoft, modifier = Modifier.weight(1f))
                    PrimaryButton("Recibir", Ico.Download, onClick = vm::recibir)
                }
            }
            items(r.archivos, key = { it.indice }) { a ->
                val ya = RecibirDeTelefono.pedido(base, a).id in hechas
                val elegida = a.indice in elegidas
                Row(
                    Modifier.fillMaxWidth().clip(FormaFila).background(if (elegida) AzulHondo else Card)
                        .clickable(enabled = !ya) { vm.alternarRecibir(a.indice) }.heightIn(min = 54.dp).padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (ya) Icon(Ico.Check, "Ya la tienes", tint = ArvikoBlueSoft, modifier = Modifier.padding(end = 14.dp).size(22.dp))
                    else Box(Modifier.padding(end = 14.dp).size(22.dp).clip(CircleShape).background(if (elegida) ArvikoBlue else Riel), contentAlignment = Alignment.Center) {
                        if (elegida) Icon(Ico.Check, "Elegida", tint = SobreBoton, modifier = Modifier.size(14.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(a.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        Text(listOf(a.artista, bytesLegibles(a.tamano.coerceAtLeast(1))).filter { it.isNotBlank() }.joinToString(" · ") + if (ya) " · Ya la tienes" else "",
                            maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextSoft, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
