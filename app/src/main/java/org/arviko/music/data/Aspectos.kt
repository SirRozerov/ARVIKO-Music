package org.arviko.music.data

/** Lo que se cambia por monedas. [clave] es lo que se guarda: no puede cambiar aunque cambie el nombre. */
sealed interface Premio {
    val clave: String
    val nombre: String
    val precio: Int
}

enum class Aspecto(override val nombre: String, override val precio: Int, val detalle: String, val temporada: Temporada? = null) : Premio {
    Neon("Neón", 400, "Tubos de luz, suelo de cuadros y botones que brillan"),
    Tribal("Tribal", 400, "Negro con láminas tribales y cortes afilados"),
    Gatito("Gatito", 400, "Rosado y tierno: orejitas, huellas y un ovillo de lana"),
    Malecon("Malecón", 400, "Atardecer, palmas y olas que llevan la canción"),
    Consola("Consola", 500, "Pantallita verde de juego viejo, todo en cuadritos"),
    Casete("Casete", 400, "Años 80: franjas de color y la cinta que va pasando"),
    Vinilo("Vinilo", 500, "Tocadiscos de madera y botones de metal dorado"),
    Espacio("Espacio", 500, "Estrellas, planetas y un cohete marcando el minuto"),
    Selva("Selva", 400, "Hojas verdes por los bordes y flores en los detalles"),
    OroNegro("Oro negro", 500, "Negro y dorado elegante, para presumir"),
    Cuaderno("Cuaderno", 400, "Hoja de libreta, bolígrafo azul y cinta adhesiva"),
    Comic("Cómic", 400, "Puntos, bordes negros gruesos y letras de historieta"),

    Enamorados("Enamorados", 800, "Tu portada dentro de un corazón y la flecha de Cupido marcando el minuto", Temporada(2, 7, 2, 15)),
    ParaMama("Para mamá", 800, "Una postal con su sello, claveles y el minuto bordado con hilo y aguja", Temporada(5, 1, 5, 15)),
    Carnaval("Carnaval", 800, "Farolas, serpentinas y un tambor de verdad como botón. Bien de aquí", Temporada(7, 1, 7, 31)),
    Brujas("Noche de brujas", 800, "Luna naranja, murciélagos y baba verde que chorrea por la portada", Temporada(10, 24, 11, 2)),
    Navidad("Navidad", 800, "La portada envuelta de regalo y bombillitas que se encienden con la canción", Temporada(12, 8, 12, 25)),
    Medianoche("Medianoche", 800, "Fuegos artificiales sobre el Malecón y la portada dentro de un reloj a las doce", Temporada(12, 26, 1, 6));

    override val clave get() = "aspecto.$name"
}

/** En cada sitio de ARVIKO cabe una sola prenda: así nunca se ponen dos sombreros. */
enum class Sitio { Cabeza, Cara, Cuerpo }

/** Lo que se pone ARVIKO, con cualquier aspecto. */
enum class Accesorio(override val nombre: String, override val precio: Int, val sitio: Sitio) : Premio {
    Gorra("Gorra", 150, Sitio.Cabeza), Guajiro("Sombrero guajiro", 200, Sitio.Cabeza), Lana("Gorro de lana", 150, Sitio.Cabeza), Copa("Sombrero de copa", 250, Sitio.Cabeza), Flor("Flor", 100, Sitio.Cabeza),
    Redondas("Gafas redondas", 100, Sitio.Cara), TresD("Gafas 3D", 150, Sitio.Cara), Corazones("Gafas de corazones", 200, Sitio.Cara),
    Pajarita("Pajarita", 100, Sitio.Cuerpo), Bufanda("Bufanda", 150, Sitio.Cuerpo), Cadena("Cadena de oro", 300, Sitio.Cuerpo), Capa("Capa", 250, Sitio.Cuerpo);

    override val clave get() = "accesorio.$name"
}

/** La letra de los títulos, el nombre de la canción y la letra cantada. */
enum class LetraApp(override val nombre: String, override val precio: Int) : Premio {
    Redonda("Redonda", 200), Elegante("Elegante", 250), Maquina("Máquina de escribir", 250), Pixel("Pixel", 250),
    Manuscrita("Manuscrita", 250), Urbana("Urbana", 250), Futurista("Futurista", 300), Gruesa("Gruesa", 200);

    override val clave get() = "letra.$name"
}

/** Cómo se dibuja el avance de la canción en el reproductor. */
enum class OndaApp(override val nombre: String, override val precio: Int) : Premio {
    Latido("Latido", 200), Cuerda("Cuerda de guitarra", 200), Piano("Piano", 250), Bloques("Luces de equipo", 200), Burbujas("Burbujas", 200),
    Trenza("Trenza", 200), Fuego("Fuego", 250), Arcoiris("Arcoíris", 250), Surf("ARVIKO surfea", 400), Almendron("Almendrón", 400);

    override val clave get() = "onda.$name"
}

enum class IconoApp(override val nombre: String, override val precio: Int) : Premio {
    Vinilo("Vinilo", 250), Casete("Casete", 250), Neon("Neón", 300), Tribal("Tribal", 300), Gatito("Gatito", 300),
    Malecon("Malecón", 300), Consola("Consola", 350), Astronauta("Astronauta", 350), Selva("Selva", 300), ReyDeOro("Rey de oro", 600),
    Cuaderno("Cuaderno", 250), Superheroe("Superhéroe", 350), Guajiro("Guajiro", 300), Fuego("Fuego", 350), Invierno("Invierno", 300),
    Fantasma("Fantasma", 350), Calavera("Calavera", 400), Pirata("Pirata", 350), Primavera("Primavera", 300), Limpio("Limpio", 150);

    override val clave get() = "icono.$name"
}
