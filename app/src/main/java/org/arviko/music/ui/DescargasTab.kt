package org.arviko.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.flowOf
import org.arviko.music.App
import org.arviko.music.Progreso
import org.arviko.music.TelegramViewModel
import org.arviko.music.data.Settings
import org.arviko.music.descargas.Descarga
import org.arviko.music.descargas.EstadoBajada
import org.arviko.music.telegram.*

@Composable
fun DescargasTab(vm: TelegramViewModel, onOpen: (Dest) -> Unit) {
    val descargas = (LocalContext.current.applicationContext as App).descargas
    val fichas by vm.fichas.collectAsState()
    val novedades by vm.novedades.collectAsState()
    val progreso by vm.progreso.collectAsState()
    val enCurso by vm.enCurso.collectAsState()
    val recibidas by remember(descargas) { descargas.lista() }.collectAsState(emptyList())
    val soloWifi by Settings.descargasSoloWifi.collectAsState()
    val hayNovedades = novedades.isNotEmpty()
    val ya by remember(vm, hayNovedades) { if (hayNovedades) vm.tg.descargadas() else flowOf(emptySet()) }.collectAsState(emptySet())
    val nuevasPorChat = remember(novedades, ya) { novedades.associate { c -> c.resultado.chatId to c.resultado.audios.count { claveDe(it) !in ya } } }
    val nuevas = nuevasPorChat.values.sum()
    val hayCuenta = remember(fichas) { vm.hayCuenta }
    val conexion by remember(vm, hayCuenta) { vm.conexion() }.collectAsState(Conexion.Conectando.takeIf { hayCuenta })
    val alLado = anchoUtil() >= 385f
    LaunchedEffect(Unit) { vm.mostrarElegidos() }

    Descargador(vm) { pedir ->
        LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            item {
                Column(Modifier.sinMargen(8.dp)) {
                    Cabecera("Descargas") {
                        if (alLado) conexion?.let { EstadoTelegram(it, Modifier.padding(end = 4.dp)) }
                        if (hayCuenta) BotonCabecera(Ico.Repeat, "Revisar ahora") { vm.revisarAhora() }
                        BotonCabecera(Ico.Settings, "Ajustes") { onOpen(Dest.Settings) }
                    }
                    if (!alLado) conexion?.let { EstadoTelegram(it, Modifier.padding(start = 18.dp, bottom = 6.dp)) }
                    AvisoBanner(vm)
                }
            }
            if (!hayCuenta) item { TarjetaAzul("Baja música de Telegram", "Conectar Telegram", MascotMood.Greeting, "De los canales y grupos que ya sigues.") { onOpen(Dest.Telegram) } }
            else if (nuevas > 0) item { TarjetaAzul(plural(nuevas, "canción nueva", "canciones nuevas"), "Ver y elegir", MascotMood.Celebrate) { vm.verNovedades() } }
            if (hayCuenta) {
                item { SectionTitle("Tus grupos y canales") }
                if (fichas.isEmpty()) item {
                    Text("Elige tus grupos y canales con música. Se quedan aquí y ARVIKO te avisa cuando tengan canciones nuevas.", Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp), color = TextSoft, style = MaterialTheme.typography.bodyMedium)
                }
                items(fichas, key = { "chat${it.chat.id}" }, contentType = { "chat" }) { f -> FilaGrupo(vm, f, nuevasPorChat[f.chat.id] ?: 0, Modifier.animateItem()) { onOpen(Dest.TelegramChat(f.chat.id, f.chat.titulo)) } }
                item { BotonMasGrupos(if (fichas.isEmpty()) "Seleccionar grupos" else "Seleccionar más grupos") { onOpen(Dest.Telegram) } }
            }
            val bajando = progreso.entries.mapNotNull { (clave, p) -> enCurso[clave]?.let { it to p } }
            if (bajando.isNotEmpty() || recibidas.isNotEmpty()) item { SectionTitle("Bajando ahora") }
            items(bajando, key = { (a, _) -> "tg${a.chatId}:${a.mensajeId}" }, contentType = { "bajada" }) { (a, p) -> FilaDeTelegram(a, p, Modifier.animateItem(), { pedir(listOf(a)) }) { if (p is Progreso.Fallo) vm.descartarFallo(claveDe(a)) else vm.cancelar(claveDe(a)) } }
            items(recibidas, key = { it.pedido.id }, contentType = { "recibida" }) { d -> FilaRecibida(d, Modifier.animateItem(), { descargas.reintentar(d.pedido.id) }) { if (d.estado == EstadoBajada.HECHA) descargas.limpiar(listOf(d)) else descargas.cancelar(d.pedido.id) } }
            if (hayCuenta) item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 17.dp).clip(FormaFila).background(Card).clickable { Settings.setDescargasSoloWifi(!soloWifi) }.heightIn(min = 54.dp).padding(start = 16.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextoQueCabe("Bajar solo con Wi-Fi", MaterialTheme.typography.titleSmall, Modifier.weight(1f))
                    Interruptor(soloWifi, "Bajar solo con Wi-Fi") { Settings.setDescargasSoloWifi(it) }
                }
            }
        }
    }
}

private val VerdeConectado = Color(0xFF4ADE9A)

@Composable
internal fun EstadoTelegram(c: Conexion, modifier: Modifier = Modifier) {
    val color = when (c) { Conexion.Conectado -> VerdeConectado.legibleSobre(Black, 3.2f); Conexion.Conectando -> Oro; Conexion.SinConexion -> RojoAviso; Conexion.SesionCerrada -> TextSoft }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(7.dp).background(color, androidx.compose.foundation.shape.CircleShape))
        Text(c.texto, color = color, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun TarjetaAzul(titulo: String, boton: String, animo: MascotMood, detalle: String? = null, alTocar: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(16.dp)).background(ArvikoBlue).aparecer(0)) {
        if (!estrecha()) Mascot(animo, 96.dp, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp).offset(y = 9.dp))
        Column(Modifier.padding(start = 16.dp, end = if (estrecha()) 16.dp else 116.dp, top = 13.dp, bottom = 7.dp)) {
            TextoQueCabe(titulo, MaterialTheme.typography.titleLarge.copy(fontSize = 17.sp), color = SobreBoton, maxLineas = 2)
            if (detalle != null) Text(detalle, Modifier.padding(top = 2.dp), color = SobreBoton.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium)
            Button(
                alTocar, Modifier.padding(top = 4.dp).heightIn(min = 34.dp).pulsable(), shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = androidx.compose.ui.graphics.lerp(ArvikoBlue, Color.Black, 0.4f)),
            ) { TextoAjustado(boton, MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp)) }
        }
    }
}

@Composable
private fun FilaGrupo(vm: TelegramViewModel, f: FichaChat, nuevas: Int, modifier: Modifier, alTocar: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(FormaFila).background(Card).pulsable().clickable(onClick = alTocar).heightIn(min = 58.dp).padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarChat(vm, f.chat, 42.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(f.chat.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            val tipo = when (f.chat.tipo) { TipoChat.CANAL -> "Canal"; TipoChat.GRUPO -> "Grupo"; TipoChat.BOT -> "Bot" }
            Text(tipo + (f.canciones?.let { " · " + plural(it, "canción", "canciones") } ?: ""), Modifier.padding(top = 1.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextSoft, style = MaterialTheme.typography.bodySmall)
        }
        if (nuevas > 0) Text(
            plural(nuevas, "nueva", "nuevas"), Modifier.background(ArvikoBlue, RoundedCornerShape(11.dp)).padding(horizontal = 9.dp, vertical = 3.dp),
            color = SobreBoton, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp), maxLines = 1, softWrap = false,
        ) else Icon(Ico.ArrowRight, null, tint = TextSoft, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun BotonMasGrupos(texto: String, alTocar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 3.dp).clip(FormaFila).background(AzulHondo).pulsable().clickable(onClick = alTocar).heightIn(min = 48.dp).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ico.Plus, null, tint = ArvikoBlueSoft, modifier = Modifier.size(17.dp))
        TextoAjustado(texto, MaterialTheme.typography.labelLarge, Modifier.padding(start = 8.dp), color = ArvikoBlueSoft)
    }
}

@Composable
private fun FilaDeTelegram(a: AudioTg, p: Progreso, modifier: Modifier, alReintentar: () -> Unit, alQuitar: () -> Unit) {
    val estado = when (p) {
        Progreso.Esperando -> "En espera"
        Progreso.EsperandoWifi -> "Esperando el Wi-Fi"
        is Progreso.Bajando -> avanceLegible(p.bajado, p.total)
        is Progreso.Fallo -> p.texto
    }
    FilaBajada(
        a.titulo, if (p is Progreso.Fallo) estado else listOf(a.artista, estado).filter { it.isNotBlank() }.joinToString(" · "),
        (p as? Progreso.Bajando)?.let { if (it.total > 0) it.bajado.toFloat() / it.total else null }, p is Progreso.Fallo, false,
        { PortadaArchivo(a.portadaRuta, 42.dp, RoundedCornerShape(9.dp)) }, modifier, alReintentar, alQuitar,
    )
}

@Composable
private fun FilaRecibida(d: Descarga, modifier: Modifier, alReintentar: () -> Unit, alQuitar: () -> Unit) {
    val estado = when (d.estado) {
        EstadoBajada.EN_COLA -> "En espera"
        EstadoBajada.BAJANDO -> avanceLegible(d.bajado, d.total)
        EstadoBajada.FALLO -> d.error ?: "No se pudo recibir"
        EstadoBajada.HECHA -> "Ya está en tu música"
    }
    FilaBajada(
        d.pedido.titulo, "Del otro teléfono · $estado", if (d.estado == EstadoBajada.BAJANDO && d.total > 0) d.bajado.toFloat() / d.total else null,
        d.estado == EstadoBajada.FALLO, d.estado == EstadoBajada.HECHA, { PortadaArchivo(null, 42.dp, RoundedCornerShape(9.dp)) }, modifier, alReintentar, alQuitar,
    )
}

@Composable
private fun FilaBajada(
    titulo: String, detalle: String, avance: Float?, fallo: Boolean, hecha: Boolean, portada: @Composable () -> Unit, modifier: Modifier, alReintentar: () -> Unit, alQuitar: () -> Unit,
) {
    val bajado = ArvikoBlueLight
    Row(
        modifier.fillMaxWidth().clip(FormaFila).background(Card).drawWithContent {
            drawContent()
            if (avance != null) { val alto = 2.dp.toPx(); drawRect(bajado, Offset(0f, size.height - alto), Size(size.width * avance.coerceIn(0f, 1f), alto)) }
        }.heightIn(min = 58.dp).padding(start = 8.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        portada()
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(detalle, Modifier.padding(top = 1.dp), maxLines = if (fallo) 3 else 1, overflow = TextOverflow.Ellipsis, color = if (fallo) RojoAviso else TextSoft, style = MaterialTheme.typography.bodySmall)
        }
        if (fallo) IconButton(alReintentar, Modifier.size(44.dp, 48.dp)) { Icon(Ico.Repeat, "Probar otra vez", tint = ArvikoBlueSoft, modifier = Modifier.size(18.dp)) }
        IconButton(alQuitar, Modifier.size(44.dp, 48.dp)) { Icon(if (hecha) Ico.Check else Ico.Close, if (hecha || fallo) "Quitar de la lista" else "Cancelar", tint = if (hecha) Cyan else TenueIcono, modifier = Modifier.size(17.dp)) }
    }
}
