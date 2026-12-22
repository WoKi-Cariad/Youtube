package de.woki92.ytwrapper

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper

/** F10: tells the activity when the device goes offline and when it is back online. */
class ConnectivityController(context: Context, private val onOnlineChanged: (Boolean) -> Unit) {

    private val connectivityManager = context.getSystemService(ConnectivityManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val validNetworks = mutableSetOf<Network>()
    private var online: Boolean? = null

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val ok = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            mainHandler.post {
                if (ok) validNetworks.add(network) else validNetworks.remove(network)
                publish()
            }
        }

        override fun onLost(network: Network) {
            mainHandler.post {
                validNetworks.remove(network)
                publish()
            }
        }
    }

    val isOnline: Boolean get() = online ?: true

    fun start() {
        connectivityManager.registerDefaultNetworkCallback(callback)
        if (connectivityManager.activeNetwork == null) publish()
    }

    fun stop() {
        runCatching { connectivityManager.unregisterNetworkCallback(callback) }
    }

    private fun publish() {
        val now = validNetworks.isNotEmpty()
        if (now != online) {
            online = now
            onOnlineChanged(now)
        }
    }
}
