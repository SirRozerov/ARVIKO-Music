package org.arviko.music.acerca

/** Único archivo con los enlaces de ARVIKO Music. */
object Enlaces {
    /**
     * En false, para versiones sin publicar, la app no enseña estos enlaces, no busca
     * versiones, no pone el QR en las listas y no ofrece pasar la app a un amigo.
     */
    const val PUBLICADA = true
    internal var publicada = PUBLICADA

    // Los mismos de ARVIKO Shop y Connect.
    const val WEB = "https://arviko-app.github.io/"
    const val INSTAGRAM = "https://www.instagram.com/arviko.app"
    const val CANAL = "https://whatsapp.com/channel/0029Vb9UwaRF6sn1kFGo6n2e"
    const val CORREO = "arviko.app@gmail.com"

    val GITHUB get() = alPublicar("https://github.com/SirRozerov/ARVIKO-Music")
    val PAGINA get() = alPublicar(WEB + "music/")
    val PRIVACIDAD get() = alPublicar(WEB + "music/privacidad.html")
    val TERMINOS get() = alPublicar(WEB + "music/terminos.html")
    /** Archivo version.json con versionCode, versionName, url, sha256 y notas. */
    val URL_VERSION get() = alPublicar(WEB + "music/version.json")
    val URL_ARTISTAS get() = alPublicar(WEB + "music/artistas.json")
    /** Página que abre una lista compartida; el AndroidManifest tiene esta misma dirección. */
    const val LISTA = WEB + "music/lista/"
    /** Dónde puede estar alojada la descarga (la app solo abre enlaces que empiecen así). */
    val PREFIJOS_DESCARGA = listOf("https://arviko-app.github.io/", "https://github.com/SirRozerov/")

    private fun alPublicar(url: String) = if (publicada) url else ""
}
