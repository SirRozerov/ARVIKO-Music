package org.arviko.music.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import org.arviko.music.EstadoCopia
import org.arviko.music.MusicViewModel
import org.arviko.music.data.ResultadoCopia

@Composable
fun CopiaAjustes(vm: MusicViewModel) {
    val context = LocalContext.current
    val estado by vm.copia.collectAsState()
    var sinSelector by remember { mutableStateOf(false) }
    val guardar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let(vm::guardarCopia) }
    val abrir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::recuperarCopia) }
    val trabajando = estado == EstadoCopia.Trabajando
    SettingsRow(Ico.Download, "Guardar una copia", if (trabajando) "Un momento…" else "Listas, favoritas, historial, letras, cambios en tus canciones, monedas, bailes, lo que ocultaste y fotos que pusiste, en un archivo") {
        if (!trabajando) runCatching { guardar.launch("ARVIKO-Music-copia-${java.time.LocalDate.now()}.zip") }.onFailure { sinSelector = true }
    }
    SettingsRow(Ico.Folder, "Recuperar una copia", "Elige el archivo que guardaste. Se suma a lo que ya tienes, no borra nada") {
        // Muchos administradores de archivos no saben que es un zip y lo dejarían gris.
        if (!trabajando) runCatching { abrir.launch(arrayOf("*/*")) }.onFailure { sinSelector = true }
    }
    val texto = when (val e = estado) {
        EstadoCopia.Guardada -> "Copia guardada" to "Guárdala también fuera del teléfono: si se pierde o se rompe, con ella recuperas tus listas. Las canciones no van dentro."
        is EstadoCopia.Recuperada -> "Copia recuperada" to textoDeCopia(e.r)
        is EstadoCopia.Fallo -> "No se pudo" to e.texto
        else -> if (sinSelector) "No se pudo" to "Este teléfono no tiene una app de archivos para elegir dónde." else null
    } ?: return
    AlertDialog(
        onDismissRequest = { vm.cerrarCopia(); sinSelector = false }, containerColor = CardHigh,
        title = { Text(texto.first) }, text = { Text(texto.second) },
        confirmButton = { TextButton({ vm.cerrarCopia(); sinSelector = false }) { Text("Entendido") } },
    )
}

internal fun textoDeCopia(r: ResultadoCopia): String {
    val sumado = listOfNotNull(
        r.listas.takeIf { it > 0 }?.let { plural(it, "lista", "listas") },
        r.favoritas.takeIf { it > 0 }?.let { plural(it, "favorita", "favoritas") },
        r.reproducciones.takeIf { it > 0 }?.let { plural(it, "reproducción", "reproducciones") },
        r.cambios.takeIf { it > 0 }?.let { plural(it, "canción editada", "canciones editadas") },
        r.letras.takeIf { it > 0 }?.let { plural(it, "letra", "letras") },
        r.bailes.takeIf { it > 0 }?.let { plural(it, "baile", "bailes") },
        r.monedas.takeIf { it > 0 }?.let { plural(it, "moneda", "monedas") },
        r.ocultas.takeIf { it > 0 }?.let { plural(it, "canción oculta", "canciones ocultas") },
        r.carpetasOcultas.takeIf { it > 0 }?.let { plural(it, "carpeta oculta", "carpetas ocultas") },
        "tu foto de fondo".takeIf { r.fondo },
    )
    val base = if (sumado.isEmpty()) "Ya tenías todo lo que se pudo recuperar." else "Recuperé ${sumado.joinToString(", ")}."
    return base + if (r.faltan > 0) "\n\n${if (r.faltan == 1) "Una canción de la copia no está" else "${r.faltan} canciones de la copia no están"} en este teléfono. Cuando las tengas, recupera la copia otra vez y se añaden." else ""
}
