package org.arviko.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.arviko.music.App
import org.arviko.music.data.AUTOMATICO
import org.arviko.music.data.Baile
import org.arviko.music.data.Bailes
import org.arviko.music.data.Song
import org.arviko.music.data.artistasDeCancion
import org.arviko.music.data.queBaile

/** El género de la canción; vacío si no lo dice y nulo mientras se lee. */
@Composable
internal fun rememberEtiqueta(song: Song): String? {
    val app = LocalContext.current.applicationContext as? App ?: return ""
    val cambios by app.library.dao.songEditsFlow().collectAsState(null)
    val suyo = cambios?.firstOrNull { it.songId == song.id }?.genre
    return produceState<String?>(null, song.id, suyo) { value = null; value = Bailes.etiqueta(app, app.library.dao, song) }.value
}

@Composable
internal fun rememberBaile(song: Song): Baile {
    val elegidos by Bailes.elegidos.collectAsState()
    val etiqueta = rememberEtiqueta(song)
    return remember(song, elegidos, etiqueta) { queBaile(song, elegidos, etiqueta) }
}

/** Los bailes de ARVIKO, cada uno moviéndose. Elegir uno se nota al momento y la hoja sigue abierta para probar otro. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun HojaDeBailes(song: Song, delArchivo: Baile, alCerrar: () -> Unit) {
    val elegidos by Bailes.elegidos.collectAsState()
    val conArtista = remember(song) { artistasDeCancion(song).isNotEmpty() }
    var soloEsta by rememberSaveable(song.id) { mutableStateOf(!conArtista || song.id in elegidos.canciones) }
    val suyo = elegidos.canciones[song.id]
    val automatico = if (suyo != null) suyo == AUTOMATICO else artistasDeCancion(song).none { it in elegidos.artistas }
    val puesto = queBaile(song, elegidos, delArchivo.nombre)
    Hoja(alCerrar) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 14.dp)) {
            Text("Cómo baila ARVIKO", style = MaterialTheme.typography.titleLarge)
            Text(if (soloEsta) "Solo con «${song.title}»" else "Con todo lo de ${song.artist}", Modifier.padding(top = 2.dp, bottom = 10.dp), color = TextSoft, style = MaterialTheme.typography.bodyMedium)
            val opciones = listOf<Baile?>(null) + Baile.entries
            BoxWithConstraints {
                val columnas = if (maxWidth >= 560.dp) 4 else if (maxWidth >= 300.dp && letraGrande() < 1.35f) 3 else 2
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    opciones.chunked(columnas).forEach { fila ->
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            fila.forEach { b ->
                                val si = if (b == null) automatico else !automatico && b == puesto
                                Column(
                                    Modifier.weight(1f).fillMaxHeight().clip(FormaFila).background(if (si) AzulHondo else Barra).then(if (si) Modifier.border(2.dp, ArvikoBlueLight, FormaFila) else Modifier)
                                        .selectable(si, role = Role.RadioButton) { Bailes.elegir(song, b, soloEsta) }.padding(horizontal = 4.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Mascot(MascotMood.Dancing, 58.dp, Modifier.padding(top = 8.dp).clearAndSetSemantics { }, b ?: delArchivo)
                                    Text(b?.nombre ?: "Automático", Modifier.padding(top = 4.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                                    if (b == null) Text("Según el género", textAlign = TextAlign.Center, color = TextSoft, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            repeat(columnas - fila.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            if (conArtista) Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(FormaFila).toggleable(soloEsta, role = Role.Checkbox) { soloEsta = it }.heightIn(min = 48.dp).padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(soloEsta, null, Modifier.padding(12.dp), colors = CheckboxDefaults.colors(checkedColor = ArvikoBlue, uncheckedColor = TextSoft))
                Text("Solo esta canción")
            }
        }
    }
}
