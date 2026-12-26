package org.arviko.music.video

enum class Zona { Atras, Centro, Adelante }

fun zonaDe(x: Float, ancho: Float) = when {
    x < ancho * 0.4f -> Zona.Atras
    x > ancho * 0.6f -> Zona.Adelante
    else -> Zona.Centro
}

/** Valor de 0 a 1 tras deslizar [dy] píxeles (hacia arriba es negativo); media pantalla cambia la mitad. */
fun trasDeslizar(valor: Float, dy: Float, alto: Float): Float = if (alto <= 0) valor else (valor - dy / alto).coerceIn(0f, 1f)

/** Deslizar de lado a lado de la pantalla recorre como mucho dos minutos, para poder afinar. */
fun trasArrastrar(desde: Long, dx: Float, ancho: Float, duracion: Long): Long =
    if (ancho <= 0 || duracion <= 0) desde else (desde + (dx / ancho * minOf(duracion, 120_000L)).toLong()).coerceIn(0, duracion)

enum class Ajuste(val nombre: String) { Ajustar("Ajustado"), Rellenar("Llenar pantalla"), Estirar("Estirado") }

/** Tamaño en píxeles del cuadro del video dentro de la pantalla. */
fun cuadro(ajuste: Ajuste, anchoVideo: Int, altoVideo: Int, ancho: Int, alto: Int): Pair<Int, Int> {
    if (ajuste == Ajuste.Estirar || anchoVideo <= 0 || altoVideo <= 0) return ancho to alto
    val porAncho = ancho.toFloat() / anchoVideo
    val porAlto = alto.toFloat() / altoVideo
    val escala = if (ajuste == Ajuste.Ajustar) minOf(porAncho, porAlto) else maxOf(porAncho, porAlto)
    // El cálculo con decimales deja 999,99 donde son 1000 y queda una raya negra.
    return (anchoVideo * escala + 0.01f).toInt() to (altoVideo * escala + 0.01f).toInt()
}

/** Cómo se reparte la pantalla del reproductor. */
enum class Forma { DePie, Encima, Vertical, Flotante }

fun formaDe(vertical: Boolean, ancho: Int, alto: Int, completa: Boolean, flotante: Boolean): Forma = when {
    flotante -> Forma.Flotante
    ancho > alto -> Forma.Encima
    vertical -> Forma.Vertical
    completa -> Forma.Encima
    else -> Forma.DePie
}

private const val RECORTE_MAXIMO = 0.3f

/** Un vertical llena la pantalla si solo se recorta un poco; uno casi cuadrado perdería media imagen y se muestra entero. */
fun ajusteDeReel(anchoVideo: Int, altoVideo: Int, ancho: Int, alto: Int): Ajuste {
    if (anchoVideo <= 0 || altoVideo <= 0 || ancho <= 0 || alto <= 0) return Ajuste.Rellenar
    val video = anchoVideo.toFloat() / altoVideo
    val pantalla = ancho.toFloat() / alto
    return if (1 - minOf(video, pantalla) / maxOf(video, pantalla) <= RECORTE_MAXIMO) Ajuste.Rellenar else Ajuste.Ajustar
}

/** A dónde se va al soltar tras deslizar [corrido] píxeles (hacia arriba es negativo): 1 el siguiente, -1 el anterior, 0 se queda. */
fun pasoAlSoltar(corrido: Float, porSegundo: Float, alto: Float, hayAnterior: Boolean, haySiguiente: Boolean): Int = when {
    alto <= 0 -> 0
    haySiguiente && corrido < 0 && (corrido < -alto * 0.2f || porSegundo < -alto) && porSegundo < alto -> 1
    hayAnterior && corrido > 0 && (corrido > alto * 0.2f || porSegundo > alto) && porSegundo > -alto -> -1
    else -> 0
}

/** Cuánto se mueve la imagen con el dedo; en el primero y el último apenas cede, para que se note que no hay más. */
fun corridoDe(dedo: Float, alto: Float, hayAnterior: Boolean, haySiguiente: Boolean): Float =
    if ((dedo < 0 && haySiguiente) || (dedo > 0 && hayAnterior)) dedo.coerceIn(-alto, alto) else (dedo * 0.15f).coerceIn(-alto * 0.06f, alto * 0.06f)

/** Con el dedo no se cruza de 100 al amplificado de una vez: hay que soltar y volver a deslizar, igual que con los botones. */
fun nivelAlDeslizar(sitio: Float, nivelAlEmpezar: Int): Int =
    org.arviko.music.data.Volumen.nivelEnSitio(sitio).coerceAtMost(if (nivelAlEmpezar >= 100) org.arviko.music.data.Volumen.MAXIMO_EXTRA else 100)

/** Si el teléfono ya está en la postura que se le pidió a la pantalla. [grados] es -1 cuando está sobre la mesa. */
fun yaEstaAsi(grados: Int, seQuiereAcostado: Boolean): Boolean = when {
    grados < 0 -> false
    seQuiereAcostado -> grados in 60..120 || grados in 240..300
    else -> grados <= 30 || grados >= 330
}
