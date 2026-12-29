package org.arviko.music.clip

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.arviko.music.data.Galeria
import org.arviko.music.data.Song
import org.arviko.music.data.TipoGaleria
import java.io.File
import java.util.concurrent.CancellationException

enum class EnGaleria { No, Guardando, Si }

sealed interface EstadoClip {
    data object Eligiendo : EstadoClip
    data class Creando(val songId: Long, val avance: Float) : EstadoClip
    data class Listo(val songId: Long, val titulo: String, val archivo: File, val duraMs: Long, val forma: FormaClip, val galeria: EnGaleria = EnGaleria.No, val compartido: Boolean = false) : EstadoClip
    data class Fallo(val songId: Long, val texto: String) : EstadoClip
}

/** Todo lo que hace falta para crear un video, fijado al tocar «Crear video»: cambiar de aspecto o de canción después no lo altera. */
class PedidoClip(val song: Song, val escena: EscenaClip, val estilo: EstiloClip, val forma: FormaClip, val tema: TemaClip) {
    /** Si de los dos saldría el mismo video. */
    fun igualQue(o: PedidoClip): Boolean {
        val a = escena; val b = o.escena
        return song.id == o.song.id && song.uri == o.song.uri && estilo == o.estilo && forma == o.forma && tema.igualQue(o.tema) &&
            a.inicioMs == b.inicioMs && a.duraMs == b.duraMs && a.titulo == b.titulo && a.artista == b.artista && a.lineas == b.lineas && a.texto.trim() == b.texto.trim() &&
            (a.portada === b.portada || a.portada != null && b.portada != null && a.portada.sameAs(b.portada))
    }
}

/** Vive en la app y no en la pantalla: girar el teléfono no corta ni repite un video a medio crear. */
class TallerDeClips(private val context: Context, private val crear: (PedidoClip, File, (Float) -> Unit) -> Unit = { p, salida, avance -> crearDeVerdad(context, p, salida, avance) }) {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _estado = MutableStateFlow<EstadoClip>(EstadoClip.Eligiendo)
    val estado: StateFlow<EstadoClip> = _estado
    private val _muestra = MutableStateFlow<Bitmap?>(null)
    /** Un instante del video que se está creando, para enseñarlo mientras se espera. */
    val muestra: StateFlow<Bitmap?> = _muestra
    private var trabajo: Job? = null
    // El último que salió bien: volver al editor y no cambiar nada lo enseña otra vez sin repetirlo.
    private var ultimo: Pair<PedidoClip, EstadoClip.Listo>? = null
    private val carpeta get() = File(context.cacheDir, "compartir").apply { mkdirs() }

    /** Los que se compartieron se quedan un rato: la otra app puede estar leyéndolos todavía. */
    private fun limpiar(antesDe: Long) { carpeta.listFiles { f -> f.name.startsWith("clip-") && f.lastModified() < antesDe }?.forEach { it.delete() } }

    @Synchronized fun crear(p: PedidoClip) {
        if (_estado.value is EstadoClip.Creando) return
        ultimo?.let { (antes, listo) -> if (antes.igualQue(p) && listo.archivo.isFile) { _estado.value = listo; return } }
        olvidarUltimo()
        _estado.value = EstadoClip.Creando(p.song.id, 0f)
        _muestra.value = null
        ServicioClip.empezar(context)
        val este = ambito.launch {
            val salida = File(carpeta, "clip-${System.currentTimeMillis()}.mp4")
            try {
                _muestra.value = runCatching { Bitmap.createBitmap(360, 360 * p.forma.alto / p.forma.ancho, Bitmap.Config.ARGB_8888).also { DibujoClip(context, p.escena, p.estilo, p.forma, p.tema, it.width, it.height).pintar(Canvas(it), p.escena.duraMs / 3) } }.getOrNull()
                limpiar(System.currentTimeMillis() - UNA_HORA_MS)
                crear(p, salida) { a ->
                    if (!isActive) throw CancellationException()
                    _estado.update { if (it is EstadoClip.Creando) it.copy(avance = a) else it }
                }
                if (!isActive) throw CancellationException()
                val listo = EstadoClip.Listo(p.song.id, p.song.title, salida, p.escena.duraMs, p.forma)
                synchronized(this@TallerDeClips) { ultimo = p to listo; _estado.value = listo }
            } catch (e: CancellationException) {
                salida.delete()
                // Lo pone el propio trabajo al irse: hasta entonces no puede empezar otro que use el mismo codificador.
                _estado.value = EstadoClip.Eligiendo
            } catch (e: FalloClip) {
                salida.delete(); _estado.value = EstadoClip.Fallo(p.song.id, e.motivo.texto)
            } catch (e: Throwable) {
                salida.delete(); _estado.value = EstadoClip.Fallo(p.song.id, MotivoClip.Otro.texto)
            }
        }
        // Cancelado antes de que llegara a empezar, el trabajo no corre y nadie más quitaría el «Creando».
        trabajo = este
        este.invokeOnCompletion { synchronized(this) { if (trabajo === este) _estado.update { if (it is EstadoClip.Creando) EstadoClip.Eligiendo else it } } }
    }

    fun cancelar() { trabajo?.cancel() }

    /** Al editor. Lo que se estaba creando se corta y no deja archivos; el que ya estaba listo se guarda por si no se cambia nada. */
    @Synchronized fun volver() { if (_estado.value is EstadoClip.Creando) cancelar() else _estado.value = EstadoClip.Eligiendo }

    /** Se cerró la hoja: lo hecho ya no hace falta. */
    @Synchronized fun soltar() { volver(); olvidarUltimo() }

    @Synchronized fun seCompartio() = retocar { it.copy(compartido = true) }

    // La otra app puede estar leyendo todavía el que se compartió: ese lo borra «limpiar» más tarde.
    private fun olvidarUltimo() {
        ultimo?.second?.let { if (!it.compartido && it.galeria != EnGaleria.Guardando) it.archivo.delete() }
        ultimo = null
    }

    @Synchronized private fun retocar(cambio: (EstadoClip.Listo) -> EstadoClip.Listo) {
        ultimo = ultimo?.let { (p, l) -> p to cambio(l) }
        _estado.update { if (it is EstadoClip.Listo) cambio(it) else it }
    }

    /** Un segundo toque mientras guarda, o después, no hace otra copia. */
    fun guardarEnGaleria(alTerminar: (Boolean) -> Unit) {
        val listo = synchronized(this) {
            val l = _estado.value as? EstadoClip.Listo ?: return
            if (l.galeria != EnGaleria.No) return
            retocar { it.copy(galeria = EnGaleria.Guardando) }
            l
        }
        ambito.launch {
            val bien = runCatching { Galeria.guardar(context, listo.archivo, listo.titulo, TipoGaleria.Video) }.isSuccess
            retocar { if (it.archivo == listo.archivo) it.copy(galeria = if (bien) EnGaleria.Si else EnGaleria.No) else it }
            launch(Dispatchers.Main) { alTerminar(bien) }
        }
    }

    private companion object { const val UNA_HORA_MS = 3_600_000L }
}

private fun crearDeVerdad(context: Context, p: PedidoClip, salida: File, avance: (Float) -> Unit) {
    val e = p.escena
    crearClip(context, p.song.uri, e.inicioMs, e.duraMs, p.forma, salida, { ancho, alto, dura, niveles ->
        DibujoClip(context, EscenaClip(e.titulo, e.artista, e.portada, e.onda, e.lineas, e.inicioMs, dura, e.cancionMs, niveles ?: e.trozo, e.texto), p.estilo, p.forma, p.tema, ancho, alto)
    }, avance)
}
