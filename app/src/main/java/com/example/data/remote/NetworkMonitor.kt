package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

data class SystemConnectivity(
    val isConnected: Boolean,
    val isMetered: Boolean,
    val transportType: String = "None"
)

class NetworkMonitor(private val context: Context) {

    private val refreshTick = MutableStateFlow(0L)

    companion object {
        fun evaluateConnectivity(
            hasInternet: Boolean,
            isValidated: Boolean,
            isNotMetered: Boolean,
            isWifi: Boolean,
            isCellular: Boolean,
            isEthernet: Boolean,
            isVpn: Boolean,
            isBlocked: Boolean = false
        ): SystemConnectivity {
            val connected = hasInternet && isValidated && !isBlocked
            val metered = !isNotMetered
            val transport = when {
                !connected -> "None"
                isWifi -> "Wi-Fi"
                isCellular -> "Cellular"
                isEthernet -> "Ethernet"
                isVpn -> "VPN"
                else -> "Network"
            }
            return SystemConnectivity(connected, metered, transport)
        }
    }

    fun refresh() {
        refreshTick.value = System.nanoTime()
    }

    private fun evaluateCapabilities(
        caps: NetworkCapabilities?,
        isBlocked: Boolean = false
    ): SystemConnectivity {
        if (caps == null) return SystemConnectivity(false, false, "None")
        return evaluateConnectivity(
            hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            isNotMetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
            isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),
            isEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET),
            isVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
            isBlocked = isBlocked
        )
    }

    fun currentConnectivity(): SystemConnectivity {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return SystemConnectivity(isConnected = false, isMetered = false, transportType = "None")
        val network = cm.activeNetwork ?: return SystemConnectivity(false, false, "None")
        val caps = cm.getNetworkCapabilities(network) ?: return SystemConnectivity(false, false, "None")
        return evaluateCapabilities(caps)
    }

    private val rawConnectivityFlow: Flow<SystemConnectivity> = callbackFlow {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            trySend(SystemConnectivity(false, false))
            close()
            return@callbackFlow
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val state = evaluateCapabilities(cm.getNetworkCapabilities(network))
                trySend(if (state.isConnected) state else currentConnectivity())
            }

            override fun onLost(network: Network) {
                trySend(currentConnectivity())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(evaluateCapabilities(networkCapabilities))
            }

            override fun onBlockedStatusChanged(network: Network, blocked: Boolean) {
                // Critical on Android 12–16 OEM ROMs (e.g. post package-replace or standby unblock)
                // where onAvailable does not re-fire once the UID firewall clears.
                trySend(evaluateCapabilities(cm.getNetworkCapabilities(network), isBlocked = blocked))
            }
        }

        trySend(currentConnectivity())
        val registeredDefault = runCatching {
            cm.registerDefaultNetworkCallback(callback)
        }.isSuccess
        if (!registeredDefault) {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            runCatching { cm.registerNetworkCallback(request, callback) }
        }

        awaitClose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }

    val connectivityFlow: Flow<SystemConnectivity> = combine(
        rawConnectivityFlow,
        refreshTick
    ) { callbackState, _ ->
        val live = currentConnectivity()
        // Prefer the fresher live snapshot whenever activeNetwork reports validated connectivity
        // so stale callback states after standby/package-replace self-heal immediately.
        if (live.isConnected || !callbackState.isConnected) live else callbackState
    }.distinctUntilChanged()
}
