package org.arviko.music.telegram.oficial

import android.content.Context
import org.arviko.music.BuildConfig

/**
 * La clave de Telegram (api_id y api_hash), escondida como en ARVIKO Shop:
 * 1. Nunca está en el proyecto: entra al compilar desde ~/.config/arviko/telegram.properties.
 * 2. Va enmascarada y desordenada en una cabecera C que se genera en cada compilación.
 * 3. Vive en la biblioteca nativa, que solo la da si el APK está firmado con la llave de ARVIKO Music.
 * No la hace imposible de sacar (la app tiene que dársela a Telegram), solo mucho más difícil.
 * En las compilaciones de prueba se usan las claves de local.properties.
 */
object ClaveTelegram {
    data class Par(val apiId: Int, val apiHash: String)

    fun leer(c: Context): Par? = oficial(c) ?: local()

    private fun oficial(c: Context): Par? = N.clave(c)?.split(':')?.takeIf { it.size == 2 }?.let { (id, hash) ->
        val i = id.toIntOrNull()?.takeIf { it > 0 } ?: return null
        hash.takeIf { Regex("[0-9a-f]{32}").matches(it) }?.let { Par(i, it) }
    }

    private fun local(): Par? =
        if (BuildConfig.TG_API_ID == 0 || BuildConfig.TG_API_HASH.isEmpty()) null else Par(BuildConfig.TG_API_ID, BuildConfig.TG_API_HASH)
}
