package org.arviko.music.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import org.arviko.music.acerca.ArtistasRecomendados
import java.io.File

/** Lo que se lee de fuera del teléfono: las muestras vienen de la web de ARVIKO y todo lo demás es de Telegram. */
@OptIn(UnstableApi::class)
class FuenteDeFuera(private val telegram: DataSource, private val muestras: () -> DataSource) : DataSource {
    private var usada: DataSource? = null
    private val oyentes = ArrayList<TransferListener>()

    override fun addTransferListener(l: TransferListener) { oyentes += l; telegram.addTransferListener(l) }

    override fun open(dataSpec: DataSpec): Long {
        val deLaWeb = dataSpec.uri.scheme.equals("https", ignoreCase = true)
        if (deLaWeb && !ArtistasRecomendados.esMuestra(dataSpec.uri.toString())) throw DataSourceException(PlaybackException.ERROR_CODE_IO_NO_PERMISSION)
        val f = if (deLaWeb) muestras().also { m -> oyentes.forEach(m::addTransferListener) } else telegram
        usada = f
        return f.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int) = usada!!.read(buffer, offset, length)
    override fun getUri(): Uri? = usada?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = usada?.responseHeaders.orEmpty()
    override fun close() { try { usada?.close() } finally { usada = null } }
}

/** Si la web manda a otra dirección que no es una muestra de ARVIKO, no se oye ni se guarda nada de allí. */
@OptIn(UnstableApi::class)
internal class SinDesvios(private val de: DataSource) : DataSource by de {
    override fun open(dataSpec: DataSpec): Long {
        val largo = de.open(dataSpec)
        if (de.uri?.toString()?.let(ArtistasRecomendados::esMuestra) == true) return largo
        de.close()
        throw DataSourceException(PlaybackException.ERROR_CODE_IO_NO_PERMISSION)
    }
    override fun getResponseHeaders(): Map<String, List<String>> = de.responseHeaders
}

@OptIn(UnstableApi::class)
object CacheDeMuestras {
    private const val TOPE = 40L * 1024 * 1024
    private var cache: SimpleCache? = null

    // Media3 no deja abrir dos veces la misma carpeta: una sola para toda la app.
    @Synchronized private fun cache(c: Context) = cache ?: SimpleCache(File(c.cacheDir, "muestras"), LeastRecentlyUsedCacheEvictor(TOPE), StandaloneDatabaseProvider(c)).also { cache = it }

    fun guardada(context: Context, url: String, bytes: Long) = bytes > 0 && cache(context.applicationContext).isCached(url, 0, bytes)

    fun fuente(context: Context): DataSource = CacheDataSource.Factory().setCache(cache(context.applicationContext))
        .setUpstreamDataSourceFactory { SinDesvios(DefaultHttpDataSource.Factory().setUserAgent("ARVIKO-Music").createDataSource()) }
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR).createDataSource()
}
