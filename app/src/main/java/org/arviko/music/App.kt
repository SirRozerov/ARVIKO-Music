package org.arviko.music

import android.app.Application
import org.arviko.music.data.Library

class App : Application() {
    override fun onCreate() { super.onCreate(); org.arviko.music.data.Settings.init(this); org.arviko.music.data.Monedas.init(this); org.arviko.music.widget.WidgetMusic.cambiarSuena(this, false) }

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
