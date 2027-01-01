package org.arviko.music.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.arviko.music.acerca.Actualizacion
import org.arviko.music.acerca.ArtistasRecomendados
import org.arviko.music.acerca.Enlaces
import org.arviko.music.acerca.EstadoActualizacion
import org.arviko.music.acerca.VersionNueva
import org.arviko.music.data.Settings
import org.arviko.music.telegram.RedWifi

object NovedadUi { var cambios by mutableIntStateOf(0) }

/** Nulo si no se pudo leer: con un 0 cualquier versión publicada parecería nueva. */
fun codigoInstalado(c: Context): Int? =
    runCatching { PackageInfoCompat.getLongVersionCode(c.packageManager.getPackageInfo(c.packageName, 0)).toInt() }.getOrNull()

fun versionInstalada(c: Context): String = listOfNotNull(nombreInstalado(c).ifEmpty { null }, codigoInstalado(c)?.let { "($it)" }).joinToString(" ")

fun nombreInstalado(c: Context): String =
    runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName.orEmpty() }.getOrDefault("")

private fun abrirWeb(c: Context, url: String) {
    runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Toast.makeText(c, "Instala un navegador para abrir este enlace.", Toast.LENGTH_LONG).show() }
}

fun reportarPorCorreo(c: Context) = escribirCorreo(c)

private fun escribirCorreo(c: Context) {
    val cuerpo = "Cuéntanos qué pasó o qué te gustaría:\n\n\n---\nARVIKO Music ${nombreInstalado(c)} · Android ${android.os.Build.VERSION.SDK_INT} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n(No pongas contraseñas ni datos privados.)"
    val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_EMAIL, arrayOf(Enlaces.CORREO))
        .putExtra(Intent.EXTRA_SUBJECT, "ARVIKO Music ${nombreInstalado(c)}: fallo o sugerencia").putExtra(Intent.EXTRA_TEXT, cuerpo)
    runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Toast.makeText(c, "No hay app de correo. Escribe a ${Enlaces.CORREO}", Toast.LENGTH_LONG).show() }
}

/** Síguenos, ayuda y actualizaciones: mismas ideas que ARVIKO Shop y Connect, con el estilo de Music. Los enlaces vacíos no se muestran. */
fun LazyListScope.acercaItems(onActualizaciones: () -> Unit) {
    item { SettingsHeader("Síguenos y ayuda") }
    item { SettingsRow(Ico.Download, "Actualizaciones", "Buscar versión nueva y avisos al abrir", onActualizaciones) }
    item { val c = LocalContext.current; SettingsRow(Ico.Person, "Instagram", "@arviko.app") { abrirWeb(c, Enlaces.INSTAGRAM) } }
    item { val c = LocalContext.current; SettingsRow(Ico.Queue, "Canal de ARVIKO", "Novedades y avisos") { abrirWeb(c, Enlaces.CANAL) } }
    item { val c = LocalContext.current; SettingsRow(Ico.Home, "Página web", "arviko-app.github.io") { abrirWeb(c, Enlaces.WEB) } }
    if (Enlaces.GITHUB.isNotBlank()) item { val c = LocalContext.current; SettingsRow(Ico.Folder, "Código en GitHub", "Ver el proyecto") { abrirWeb(c, Enlaces.GITHUB) } }
    item { val c = LocalContext.current; SettingsRow(Ico.Info, "Reportar un fallo o sugerir", "Abre tu correo con el mensaje a la vista; tú decides si lo envías") { escribirCorreo(c) } }
    // El aviso va dentro de la app: sin internet también tiene que poder leerse.
    item {
        var viendo by remember { mutableStateOf(false) }
        SettingsRow(Ico.Info, "Privacidad", "Qué guarda ARVIKO Music y a qué se conecta") { viendo = true }
        if (viendo) AvisoPrivacidad { viendo = false }
    }
    if (Enlaces.TERMINOS.isNotBlank()) item { val c = LocalContext.current; SettingsRow(Ico.Info, "Términos", "Condiciones de uso") { abrirWeb(c, Enlaces.TERMINOS) } }
}

@Composable
fun TarjetaActualizar() {
    val c = LocalContext.current
    val alcance = rememberCoroutineScope()
    var buscando by remember { mutableStateOf(false) }
    var resultado by remember { mutableStateOf<EstadoActualizacion?>(null) }
    Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AzulHondo).aparecer(0).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MascotTocable(when {
                        buscando -> MascotMood.Loading
                        resultado is EstadoActualizacion.Nueva || resultado == EstadoActualizacion.AlDia -> MascotMood.Clapping
                        resultado is EstadoActualizacion.NoSePudo -> MascotMood.Sad
                        else -> MascotMood.Greeting
                    }, 72.dp)
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text("ARVIKO Music", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Fuerte)
                        Text("Versión ${nombreInstalado(c)}", color = TextoBoton)
                        Text(
                            when {
                                buscando -> "Estoy mirando si hay algo nuevo…"
                                resultado is EstadoActualizacion.Nueva -> "¡Tengo novedades para ti!"
                                resultado == EstadoActualizacion.AlDia -> "¡Estás al día!"
                                resultado == EstadoActualizacion.SinPublicar -> "Aún no hay versiones publicadas."
                                resultado is EstadoActualizacion.NoSePudo -> "Hoy no pude mirar. Prueba otra vez."
                                else -> "¿Quieres ver si hay una versión nueva? Tu música siempre se queda."
                            },
                            style = MaterialTheme.typography.bodySmall, color = Cyan, modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                BotonPildora(if (buscando) "Comprobando…" else "Buscar actualizaciones", Modifier.fillMaxWidth(), Ico.Download) {
                    if (buscando) return@BotonPildora
                    buscando = true
                    alcance.launch {
                        resultado = Actualizacion.buscar(Enlaces.URL_VERSION, codigoInstalado(c)).also { r -> if (r is EstadoActualizacion.Nueva) { VersionNueva.guardar(c, r.v); NovedadUi.cambios++ } }
                        launch { ArtistasRecomendados.ponerAlDia(c) }
                        buscando = false
                    }
                }
                (resultado as? EstadoActualizacion.NoSePudo)?.let { Text("No se pudo comprobar: ${it.motivo}.", color = RojoAviso) }
            }
    (resultado as? EstadoActualizacion.Nueva)?.let { r ->
        AlertDialog(
            onDismissRequest = { resultado = null }, containerColor = CardHigh,
            title = { Text("Versión ${r.v.nombre} disponible") },
            text = { Text(r.v.notas.ifBlank { "Hay una versión nueva de ARVIKO Music." } + "\n\nSe abrirá la descarga en tu navegador; Android te pedirá permiso para instalarla. Tu música se queda.") },
            confirmButton = { TextButton({ abrirWeb(c, r.v.url); resultado = null }) { Text("Descargar") } },
            dismissButton = { TextButton({ resultado = null }) { Text("Ahora no") } },
        )
    }
}

@Composable
fun ActualizacionesScreen(onBack: () -> Unit) {
    val auto by Settings.updAuto.collectAsState()
    val soloWifi by Settings.updWifi.collectAsState()
    Column {
        BackHeader("Actualizaciones", onBack = onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = finDeLista()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TarjetaActualizar()
            SettingsSwitch(Ico.Clock, "Buscar al abrir la app", "Y al volver a ella. Mira la web de ARVIKO; no envía datos tuyos", auto) { Settings.setUpdAuto(it) }
            if (auto) SettingsSwitch(Ico.Info, "Solo con Wi-Fi", "Para no gastar datos del móvil", soloWifi) { Settings.setUpdWifi(it) }
        }
    }
}

@Composable
fun TarjetaVersionNueva() {
    val c = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val cambios = NovedadUi.cambios
    val (nombre, url) = VersionNueva.pendiente(c, codigoInstalado(c)) ?: return
    Column(
        Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(AzulHondo).aparecer(0).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Hay una versión nueva: $nombre", fontWeight = FontWeight.Bold, color = Fuerte)
        Text("Se descarga desde la web de ARVIKO. Al instalarla encima, tu música se queda.", color = TextoBoton, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Descargar") { abrirWeb(c, url) }
            TextButton({ VersionNueva.descartar(c); NovedadUi.cambios++ }) { Text("Ahora no") }
        }
    }
}

suspend fun buscarAlAbrir(c: Context) = buscarAlAbrir(c, { Actualizacion.buscar(Enlaces.URL_VERSION, codigoInstalado(c)) }, { ArtistasRecomendados.ponerAlDia(c) })

private val turnoAlAbrir = Mutex()

internal suspend fun buscarAlAbrir(c: Context, buscar: suspend () -> EstadoActualizacion, artistas: suspend () -> Unit) = turnoAlAbrir.withLock {
    val red = RedWifi(c)
    val permitida = if (Settings.updWifi.value) red.hayWifi() else red.hayRed()
    if (!VersionNueva.vaAMirar(c, Settings.updAuto.value, permitida)) return@withLock
    if (VersionNueva.alAbrir(c, codigoInstalado(c), Settings.updAuto.value, permitida, buscar = buscar)) NovedadUi.cambios++
    artistas()
}
