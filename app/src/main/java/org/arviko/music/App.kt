package org.arviko.music

import android.app.Application
import org.arviko.music.data.Library

class App : Application() {
    override fun onCreate() { super.onCreate(); org.arviko.music.data.Settings.init(this); org.arviko.music.widget.WidgetMusic.cambiarSuena(this, false) }

    val library by lazy { Library(this) }
    // Uno solo para toda la app: si cada pantalla creara el suyo, el temporizador de sueño se perdería al volver a abrirla.
    val player by lazy { org.arviko.music.player.PlayerController(this) }
    val descargas by lazy { org.arviko.music.descargas.Descargas(this) }
    val telegram by lazy { org.arviko.music.telegram.TelegramMusic(this, library) }
}
