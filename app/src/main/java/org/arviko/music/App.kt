package org.arviko.music

import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import android.app.Application
import org.arviko.music.data.Library

class App : Application() {
    override fun onCreate() { super.onCreate(); kotlinx.coroutines.MainScope().launch { org.arviko.music.acerca.ArtistasRecomendados.leer(this@App) }; org.arviko.music.data.Settings.init(this); org.arviko.music.data.Ocultos.init(this); org.arviko.music.data.Monedas.init(this); org.arviko.music.data.Bailes.init(this); org.arviko.music.widget.WidgetMusic.cambiarSuena(this, false)
        kotlinx.coroutines.MainScope().launch { combine(org.arviko.music.data.Monedas.accesorios, org.arviko.music.data.Monedas.aspecto) { a, b -> a to b }.drop(1).collect { org.arviko.music.widget.WidgetMusic.pintar(this@App) } }
    }

    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); org.arviko.music.ui.CoverCache.soltar(level) }

    val library by lazy { Library(this) }
    // Uno solo para toda la app: si cada pantalla creara el suyo, el temporizador de sueño se perdería al volver a abrirla.
    private val creado = lazy { org.arviko.music.player.PlayerController(this) }
    val player by creado
    /** El servicio puede estar sonando con la app cerrada: preguntar no debe crear el reproductor de las pantallas. */
    val musicaApartada get() = creado.isInitialized() && player.apartada
    val descargas by lazy { org.arviko.music.descargas.Descargas(this) }
    val clips by lazy { org.arviko.music.clip.TallerDeClips(this) }
    val telegram by lazy { org.arviko.music.telegram.TelegramMusic(this, library) }
}
