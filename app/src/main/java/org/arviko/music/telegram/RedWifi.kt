package org.arviko.music.telegram

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** WiFi o cable que no sea medida: ahí se puede bajar sin gastar datos móviles. */
fun esRedLibre(wifi: Boolean, ethernet: Boolean, medida: Boolean) = (wifi || ethernet) && !medida

class RedWifi(context: Context) {
    private val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)

    fun hayWifi(): Boolean {
        val red = cm.activeNetwork ?: return false
        return cm.getNetworkCapabilities(red)?.let(::libre) ?: false
    }

    fun hayRed(): Boolean {
        val red = cm.activeNetwork ?: return false
        return cm.getNetworkCapabilities(red)?.let(::conInternet) ?: false
    }

    fun cambios(): Flow<Boolean> = seguir(::hayWifi, ::libre)
    fun cambiosDeRed(): Flow<Boolean> = seguir(::hayRed, ::conInternet)

    private fun seguir(ahora: () -> Boolean, deRed: (NetworkCapabilities) -> Boolean): Flow<Boolean> = callbackFlow {
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { trySend(deRed(caps)) }
            override fun onLost(network: Network) { trySend(ahora()) }
        }
        trySend(ahora())
        cm.registerDefaultNetworkCallback(cb)
        awaitClose { cm.unregisterNetworkCallback(cb) }
    }.distinctUntilChanged()

    private fun conInternet(c: NetworkCapabilities) = c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

    private fun libre(c: NetworkCapabilities) = esRedLibre(
        wifi = c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
        ethernet = c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET),
        medida = !c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
    )
}
