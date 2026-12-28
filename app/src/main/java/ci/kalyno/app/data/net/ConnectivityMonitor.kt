package ci.kalyno.app.data.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * État de la connexion Internet. « En ligne » veut dire un réseau qui sort réellement sur Internet
 * (capacité VALIDATED) : un Wi-Fi sans accès ne compte pas, c'est le cas fréquent des forfaits épuisés.
 */
object ConnectivityMonitor {

    private fun manager(context: Context) =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    fun isOnline(context: Context): Boolean {
        val cm = manager(context) ?: return true // inconnu : on laisse tenter
        val capabilities = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /** Émet à chaque changement de connexion. */
    fun observe(context: Context): Flow<Boolean> = callbackFlow {
        val cm = manager(context)
        if (cm == null) {
            trySend(true)
            awaitClose { }
            return@callbackFlow
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(isOnline(context)) }
            override fun onLost(network: Network) { trySend(isOnline(context)) }
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                trySend(isOnline(context))
            }
        }
        trySend(isOnline(context))
        if (android.os.Build.VERSION.SDK_INT >= 24) cm.registerDefaultNetworkCallback(callback)
        else cm.registerNetworkCallback(android.net.NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), callback)
        awaitClose { cm.unregisterNetworkCallback(callback) }
    }.distinctUntilChanged()
}
