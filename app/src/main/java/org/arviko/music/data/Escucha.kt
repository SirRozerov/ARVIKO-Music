package org.arviko.music.data

// Cuenta solo el tiempo que de verdad sonó cada canción (sin pausas ni la parte no oída) y la apunta cuando pasa de unos segundos.
class Escucha<T : Any>(
    private val umbralMs: Long = 10_000,
    private val abrir: (songId: Long, inicio: Long, escuchadoMs: Long) -> T,
    private val actualizar: (marca: T, escuchadoMs: Long) -> Unit,
) {
    private var cancion: Long? = null
    private var suena = false
    private var desde = 0L
    private var inicio = 0L
    private var acumulado = 0L
    private var marca: T? = null

    fun cambio(songId: Long?, suenaAhora: Boolean, ahora: Long, reinicio: Boolean = false) {
        if (suena && cancion != null) acumulado += (ahora - desde).coerceAtLeast(0)
        if (songId != cancion || reinicio) {
            apuntar()
            cancion = songId; acumulado = 0; marca = null; inicio = ahora
        }
        suena = suenaAhora && songId != null
        desde = ahora
        apuntar()
    }

    private fun apuntar() {
        val id = cancion ?: return
        if (acumulado < umbralMs) return
        val m = marca
        if (m == null) marca = abrir(id, inicio, acumulado) else actualizar(m, acumulado)
    }
}

// La escucha se mide con el reloj que no salta (tiempo desde que se encendió el teléfono); la fecha se saca de ahí al guardar.
fun fechaDe(inicio: Long, ahoraMonotono: Long, ahora: Long): Long = ahora - (ahoraMonotono - inicio).coerceAtLeast(0)

fun minutosEscuchados(plays: List<Play>, duracion: (Long) -> Long): Long =
    plays.sumOf { if (it.listenedMs >= 0) it.listenedMs else duracion(it.songId) } / 60_000
