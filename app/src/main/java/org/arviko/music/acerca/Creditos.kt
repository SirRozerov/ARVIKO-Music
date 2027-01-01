package org.arviko.music.acerca

/** [archivo] es el texto completo de la licencia, dentro de assets/licencias. */
data class Credito(val nombre: String, val para: String, val licencia: String, val autor: String, val archivo: String, val nota: String = "")

val CREDITOS = listOf(
    Credito("Solar Icon Set", "Los iconos de la app", "Creative Commons BY 4.0", "480 Design", "cc-by-4.0.txt", "Se usan los estilos Bold y Broken, pasados al formato de la app. ARVIKO dibujó aparte los de compartir, nube y carro."),
    Credito("Inter", "La letra, recortada", "SIL Open Font License 1.1", "The Inter Project Authors", "ofl-1.1-inter.txt"),
    Credito("Letras de los aspectos", "Los títulos de los aspectos y las letras de la Tienda", "SIL Open Font License 1.1", "The Tilt Project Authors, Pablo Impallari, EkType, Soytutype, The VT323 Project Authors, Astigmatic, Sorkin Type, The Exo 2 Project Authors, The Cinzel Project Authors, Patrick Wagesreiter, The Bangers Project Authors, Font Diner, The Fredoka Project Authors, The Great Vibes Pro Project Authors, The Lobster Project Authors, The Pacifico Project Authors, The Pixelify Sans Project Authors, The Playfair Display Project Authors, The Poiret One Project Authors, LatinoType, Jonny Pinhorn y Rodrigo Fuenzalida", "ofl-1.1-letras.txt", "Tilt Neon, New Rocker, Baloo 2, Oleo Script, VT323, Righteous, Limelight, Exo 2, Cinzel, Patrick Hand, Bangers, Audiowide, Creepster, Fredoka, Great Vibes, Lobster, Pacifico, Pixelify Sans, Playfair Display, Poiret One, Sail, Shrikhand y Titan One. Van recortadas y con otro nombre interno."),
    Credito("Chewy", "Los títulos del aspecto Selva", "Apache 2.0", "Sideshow (Font Diner)", "apache-2.0.txt", "Va recortada y con otro nombre interno."),
    Credito("Special Elite y Permanent Marker", "Las letras «Máquina de escribir» y «Urbana»", "Apache 2.0", "Astigmatic y Font Diner", "apache-2.0.txt", "Van recortadas y con otro nombre interno."),
    Credito("AndroidX, Jetpack Compose y Media3", "Las pantallas, el reproductor y los datos guardados", "Apache 2.0", "The Android Open Source Project", "apache-2.0.txt"),
    Credito("Kotlin y kotlinx.coroutines", "El lenguaje de la app", "Apache 2.0", "JetBrains s.r.o. y colaboradores", "apache-2.0.txt"),
    Credito("Guava", "Piezas que usa el reproductor", "Apache 2.0", "Google LLC", "apache-2.0.txt"),
    Credito("TDLib", "La conexión con Telegram", "Boost Software License 1.0", "Aliaksei Levin y Arseny Smirnov", "bsl-1.0.txt"),
    Credito("OpenSSL", "El cifrado de la conexión con Telegram", "Apache 2.0", "The OpenSSL Project Authors", "apache-2.0.txt"),
    Credito("SQLCipher", "Guarda cifrada la sesión de Telegram", "BSD de 3 cláusulas", "ZETETIC LLC", "bsd-3-sqlcipher.txt", "Se basa en SQLite, que es de dominio público."),
)
