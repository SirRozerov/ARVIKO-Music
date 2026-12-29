package org.arviko.music.data

/** Lo que se cambia por monedas. [clave] es lo que se guarda: no puede cambiar aunque cambie el nombre. */
sealed interface Premio {
    val clave: String
    val nombre: String
    val precio: Int
}

enum class Aspecto(override val nombre: String, override val precio: Int, val detalle: String) : Premio {
    Neon("Neón", 900, "Tubos de luz, suelo de cuadros y botones que brillan"),
    Tribal("Tribal", 900, "Negro con láminas tribales y cortes afilados"),
    Gatito("Gatito", 900, "Rosado y tierno: orejitas, huellas y un ovillo de lana"),
    Malecon("Malecón", 900, "Atardecer, palmas y olas que llevan la canción"),
    Consola("Consola", 1000, "Pantallita verde de juego viejo, todo en cuadritos"),
    Casete("Casete", 900, "Años 80: franjas de color y la cinta que va pasando"),
    Vinilo("Vinilo", 1100, "Tocadiscos de madera y botones de metal dorado"),
    Espacio("Espacio", 1000, "Estrellas, planetas y un cohete marcando el minuto"),
    Selva("Selva", 900, "Hojas verdes por los bordes y flores en los detalles"),
    OroNegro("Oro negro", 1500, "Negro y dorado elegante. El más caro, para presumir"),
    Cuaderno("Cuaderno", 700, "Hoja de libreta, bolígrafo azul y cinta adhesiva"),
    Comic("Cómic", 900, "Puntos, bordes negros gruesos y letras de historieta");

    override val clave get() = "aspecto.$name"
}

enum class IconoApp(override val nombre: String, override val precio: Int) : Premio {
    Vinilo("Vinilo", 250), Casete("Casete", 250), Neon("Neón", 300), Tribal("Tribal", 300), Gatito("Gatito", 300),
    Malecon("Malecón", 300), Consola("Consola", 350), Astronauta("Astronauta", 350), Selva("Selva", 300), ReyDeOro("Rey de oro", 600),
    Cuaderno("Cuaderno", 250), Superheroe("Superhéroe", 350), Guajiro("Guajiro", 300), Fuego("Fuego", 350), Invierno("Invierno", 300),
    Fantasma("Fantasma", 350), Calavera("Calavera", 400), Pirata("Pirata", 350), Primavera("Primavera", 300), Limpio("Limpio", 150);

    override val clave get() = "icono.$name"
}
