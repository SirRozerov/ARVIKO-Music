package org.arviko.music.telegram.oficial

import android.content.Context
import org.arviko.music.BuildConfig

/** Puente con la biblioteca nativa que guarda la clave de Telegram. Solo existe en las versiones que la llevan. */
internal object N {
    private val cargada: Boolean by lazy { BuildConfig.TG_OFICIAL && runCatching { System.loadLibrary("arvk") }.isSuccess }

    /** Registrado en JNI_OnLoad: «api_id:api_hash», o null si el APK no es el original. */
    @JvmStatic private external fun k(c: Context): String?

    fun clave(c: Context): String? = if (cargada) runCatching { k(c) }.getOrNull() else null
}
