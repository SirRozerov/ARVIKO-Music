package org.arviko.music.data

import androidx.compose.ui.graphics.Color

enum class Fondo(val nombre: String) { Negro("Negro puro"), Oscuro("Oscuro"), Claro("Claro") }

/** Todos aguantan letra blanca encima; lo comprueba PaletaTest. */
enum class ColorPrincipal(val nombre: String, val color: Color) {
    Azul("Azul ARVIKO", Color(0xFF0A6CFF)),
    Celeste("Celeste", Color(0xFF0288D1)),
    Turquesa("Turquesa", Color(0xFF00897B)),
    Verde("Verde", Color(0xFF2E9447)),
    Dorado("Dorado", Color(0xFFB07D0A)),
    Naranja("Naranja", Color(0xFFE0560B)),
    Rojo("Rojo", Color(0xFFE03131)),
    Rosa("Rosa", Color(0xFFE0407A)),
    Morado("Morado", Color(0xFF7B4DFF)),
    Gris("Gris", Color(0xFF64748B)),
}
