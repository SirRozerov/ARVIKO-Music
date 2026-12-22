package org.arviko.music.telegram

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Clave aleatoria de la base de TDLib, guardada cifrada con una llave del Keystore que no sale del teléfono. */
object CifradoClave {
    private const val ALIAS = "arviko-music-telegram"
    private const val PREFS = "telegram"
    private const val CLAVE = "clave_base"

    fun claveBase(c: Context): ByteArray {
        val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(CLAVE, null)?.let { guardada ->
            runCatching { descifrar(guardada) }.getOrNull()?.let { return it }
            // La llave del Keystore se perdió: la sesión vieja es ilegible. Se aparta sin borrarla y se entra de nuevo.
            val dir = c.filesDir.resolve("tdlib")
            if (dir.exists()) dir.renameTo(c.filesDir.resolve("tdlib-no-legible-${System.currentTimeMillis()}"))
        }
        val nueva = ByteArray(32).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString(CLAVE, cifrar(nueva)).apply()
        return nueva
    }

    fun olvidar(c: Context) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(CLAVE).apply()
    }

    fun cifrarTexto(texto: String): String = cifrar(texto.toByteArray(Charsets.UTF_8))
    fun descifrarTexto(s: String): String? = runCatching { String(descifrar(s), Charsets.UTF_8) }.getOrNull()

    private fun llave(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build(),
        )
        return g.generateKey()
    }

    private fun cifrar(datos: ByteArray): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, llave()) }
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(c.doFinal(datos), Base64.NO_WRAP)
    }

    private fun descifrar(s: String): ByteArray {
        val (iv, datos) = s.split(':', limit = 2)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, llave(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        return c.doFinal(Base64.decode(datos, Base64.NO_WRAP))
    }
}
