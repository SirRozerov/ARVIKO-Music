package org.arviko.music.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

val FondoCampo = Color(0xFF141A26)
val CampoEnDialogo = Color(0xFF222B3D)
private val TextoVacio = Color(0xFF7F8DB0)

/** Campo de texto liso de ARVIKO: sin borde hasta que se toca. [pista] es lo que se lee cuando está vacío. */
@Composable
fun CampoTexto(
    valor: String, alCambiar: (String) -> Unit, pista: String, modifier: Modifier = Modifier, icono: ImageVector? = null, lineas: Int = 1, nombre: String = pista,
    fondo: Color = FondoCampo, teclado: KeyboardOptions = KeyboardOptions.Default, tapar: VisualTransformation = VisualTransformation.None, alFinal: (@Composable () -> Unit)? = null,
) {
    val dedo = remember { MutableInteractionSource() }
    val activo by dedo.collectIsFocusedAsState()
    val borde by animateColorAsState(if (activo) ArvikoBlueLight else Color.Transparent, label = "borde")
    BasicTextField(
        valor, alCambiar, modifier.semantics { contentDescription = nombre }, textStyle = MaterialTheme.typography.titleSmall.copy(color = TextMain), singleLine = lineas == 1, maxLines = lineas,
        cursorBrush = SolidColor(ArvikoBlueLight), interactionSource = dedo, keyboardOptions = teclado, visualTransformation = tapar,
    ) { dentro ->
        Row(
            Modifier.fillMaxWidth().background(fondo, FormaFila).border(1.5.dp, borde, FormaFila).heightIn(min = if (lineas == 1) 48.dp else (22 * lineas).dp)
                .padding(start = 14.dp, end = if (alFinal != null) 0.dp else 14.dp),
            verticalAlignment = if (lineas == 1) Alignment.CenterVertically else Alignment.Top,
        ) {
            if (icono != null) Icon(icono, null, tint = TextSoft, modifier = Modifier.padding(end = 12.dp).size(19.dp))
            Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                if (valor.isEmpty()) TextoAjustado(pista, MaterialTheme.typography.bodyMedium, color = TextoVacio)
                dentro()
            }
            alFinal?.invoke()
        }
    }
}

/** Barra para ajustar un valor. Con [desdeElMedio] el azul sale del centro, para valores que suben o bajan desde cero. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Deslizador(valor: Float, alCambiar: (Float) -> Unit, rango: ClosedFloatingPointRange<Float>, pasos: Int, nombre: String, modifier: Modifier = Modifier, desdeElMedio: Boolean = false) {
    val dedo = remember { MutableInteractionSource() }
    val moviendo by dedo.collectIsDraggedAsState()
    val escala by animateFloatAsState(if (moviendo) 1.25f else 1f, label = "bolita")
    val estado = remember(pasos, rango.start, rango.endInclusive) { SliderState(valor, pasos, rango) }
    estado.value = valor
    Slider(
        estado, alCambiar, modifier.semantics { contentDescription = nombre }, interactionSource = dedo,
        thumb = { Box(Modifier.size(20.dp).graphicsLayer { scaleX = escala; scaleY = escala }.background(Color.White, CircleShape)) },
        track = { s ->
            Canvas(Modifier.fillMaxWidth().height(5.dp)) {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(Color(0xFF28303F), cornerRadius = r)
                val x = size.width * (s.value - rango.start) / (rango.endInclusive - rango.start)
                val desde = if (desdeElMedio) size.width / 2 else 0f
                drawRoundRect(ArvikoBlueLight, Offset(minOf(desde, x), 0f), Size(kotlin.math.abs(x - desde), size.height), r)
            }
        },
    )
}
