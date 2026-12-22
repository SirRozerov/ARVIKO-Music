package org.arviko.music.descargas

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import org.arviko.music.telegram.nombreSeguro
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

enum class EstadoBajada { EN_COLA, BAJANDO, HECHA, FALLO }

data class Descarga(
    val pedido: Pedido,
    val estado: EstadoBajada,
    val bajado: Long,
    val total: Long,
    val intentos: Int,
    val error: String?,
)

internal fun nombreDelId(id: String): String? = id.takeIf { it.startsWith("tel:") }?.removePrefix("tel:")?.substringBeforeLast('|')?.takeIf { it.isNotBlank() }?.let { nombreSeguro(it, "", it) }

/** Si ya había un archivo con ese nombre, Android guarda «Canción (1).mp3» y en los teléfonos viejos la app pone la hora delante. */
internal fun sigueElArchivo(nombre: String?, archivos: Set<String>): Boolean {
    val n = nombre?.lowercase() ?: return false
    if (n in archivos) return true
    val copia = Regex("(\\d{13}-)?" + Regex.escape(n.substringBeforeLast('.')) + "( \\(\\d+\\))?" + Regex.escape("." + n.substringAfterLast('.')))
    return archivos.any(copia::matches)
}

/** Fila única de descargas por internet. WorkManager la guarda: sigue aunque se cierre la app o se apague el teléfono. */
class Descargas(context: Context, private val bajadas: () -> Set<String>? = { org.arviko.music.data.Scanner.bajadas(context.applicationContext, org.arviko.music.telegram.CARPETA_MUSICA) }) {
    private val app = context.applicationContext
    private val wm get() = WorkManager.getInstance(app)
    private val almacen = AlmacenPedidos(app)
    private val _hechas = MutableStateFlow(almacen.hechas())
    val hechas: StateFlow<Set<String>> = _hechas

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { quitarDeOrigenesViejos() }
        (app as? org.arviko.music.App)?.library?.enTelefono?.let { flujo -> CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { flujo.collect { quitarBorradas(it) } } }
    }

    internal fun quitarDeOrigenesViejos() = almacen.ids().filter { almacen.leer(it) == null }.forEach { runCatching { cancelar(it) } }

    /** Una canción borrada del teléfono deja de estar «ya descargada» y se puede volver a bajar. */
    internal fun quitarBorradas(enTelefono: Set<Long>?) {
        if (enTelefono == null) { _hechas.value = almacen.hechas(); return }
        val (conCancion, sinCancion) = almacen.hechas().partition { almacen.cancionDe(it) != null }
        val archivos = if (sinCancion.isEmpty()) emptySet() else bajadas()
        _hechas.value = (conCancion.filter { almacen.cancionDe(it) in enTelefono } + sinCancion.filter { archivos == null || sigueElArchivo(nombreBajado(it), archivos) }).toSet()
    }

    // Hasta la 0.7.0 no se anotaba qué canción era cada descarga: de esas solo queda el nombre del archivo.
    private fun nombreBajado(id: String): String? = almacen.leer(id)?.let { nombreSeguro(it.nombreArchivo, it.mime, it.titulo) } ?: nombreDelId(id)

    fun pedido(id: String): Pedido? = almacen.leer(id)

    fun encolar(pedidos: List<Pedido>) {
        pedidos.forEach { p ->
            almacen.guardar(p)
            wm.enqueueUniqueWork(nombre(p.id), ExistingWorkPolicy.KEEP, peticion(p.id))
        }
    }

    fun reintentar(id: String) {
        if (almacen.leer(id) == null) return
        wm.enqueueUniqueWork(nombre(id), ExistingWorkPolicy.REPLACE, peticion(id))
    }

    fun cancelar(id: String) {
        wm.cancelUniqueWork(nombre(id))
        almacen.borrar(id)
        parcial(app, id).delete()
    }

    /** Quita de la lista las terminadas y las que fallaron. Lo bajado se queda en la biblioteca. */
    fun limpiar(lista: List<Descarga>) {
        lista.filter { it.estado == EstadoBajada.HECHA || it.estado == EstadoBajada.FALLO }.forEach {
            almacen.borrar(it.pedido.id)
            parcial(app, it.pedido.id).delete()
        }
        wm.pruneWork()
    }

    internal fun anotarHecha(id: String, songId: Long) {
        almacen.marcarHecha(id, songId)
        _hechas.value = _hechas.value + id
    }

    fun lista(): Flow<List<Descarga>> = wm.getWorkInfosByTagFlow(TAG).map { infos ->
        infos.mapNotNull { info -> aDescarga(info) }
            .distinctBy { it.pedido.id }
            .sortedWith(compareBy<Descarga> { orden(it.estado) }.thenBy { it.pedido.titulo.lowercase() })
    }

    fun activas(): Flow<Int> = lista().map { l -> l.count { it.estado == EstadoBajada.EN_COLA || it.estado == EstadoBajada.BAJANDO } }

    fun conHechas(): Flow<Pair<List<Descarga>, Set<String>>> = lista().combine(hechas) { l, h -> l to h }

    private fun aDescarga(info: WorkInfo): Descarga? {
        val id = idDe(info) ?: return null
        val p = almacen.leer(id) ?: return null
        val estado = when (info.state) {
            WorkInfo.State.RUNNING -> if (info.progress.getBoolean(ESPERANDO, true)) EstadoBajada.EN_COLA else EstadoBajada.BAJANDO
            WorkInfo.State.SUCCEEDED -> EstadoBajada.HECHA
            WorkInfo.State.FAILED -> EstadoBajada.FALLO
            WorkInfo.State.CANCELLED -> return null
            else -> EstadoBajada.EN_COLA
        }
        val enDisco = parcial(app, id).let { if (it.exists()) it.length() else 0L }
        val bajado = when (estado) {
            EstadoBajada.BAJANDO -> info.progress.getLong(BAJADO, enDisco)
            EstadoBajada.HECHA -> p.tamano.coerceAtLeast(0L)
            else -> enDisco
        }
        val total = info.progress.getLong(TOTAL, -1L).takeIf { it > 0 } ?: p.tamano
        return Descarga(p, estado, bajado, total, info.runAttemptCount, info.outputData.getString(ERROR))
    }

    private fun peticion(id: String): OneTimeWorkRequest {
        // El punto de acceso de otro teléfono muchas veces no tiene internet: no se espera a «hay conexión», se prueba directo.
        val red = NetworkType.NOT_REQUIRED
        return OneTimeWorkRequestBuilder<TrabajoDescarga>()
            .setInputData(workDataOf(ID to id))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(red).setRequiresStorageNotLow(true).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 20, TimeUnit.SECONDS)
            .addTag(TAG)
            .addTag(PREFIJO + id)
            .build()
    }

    companion object {
        const val TAG = "descarga"
        private const val PREFIJO = "d:"
        const val ID = "id"
        const val BAJADO = "bajado"
        const val TOTAL = "total"
        const val ESPERANDO = "esperando"
        const val ERROR = "error"

        fun nombre(id: String) = "descarga:$id"
        private fun idDe(info: WorkInfo) = info.tags.firstOrNull { it.startsWith(PREFIJO) }?.removePrefix(PREFIJO)
        private fun orden(e: EstadoBajada) = when (e) { EstadoBajada.BAJANDO -> 0; EstadoBajada.EN_COLA -> 1; EstadoBajada.FALLO -> 2; EstadoBajada.HECHA -> 3 }

        /** El trozo a medio bajar vive en la memoria propia de la app y se borra al terminar o cancelar. */
        fun parcial(context: Context, id: String): File {
            val hash = MessageDigest.getInstance("SHA-1").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }
            return File(context.noBackupFilesDir, "descargas/$hash.part")
        }
    }
}
