package com.bipsave.app.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Snapshot of current device connectivity for download policy enforcement.
 */
data class NetworkStatus(
  val isConnected: Boolean = true,
  val isMetered: Boolean = false,
)

/**
 * Reactive connectivity observer backed by [ConnectivityManager.NetworkCallback]
 * (zero polling loops). Safe in Robolectric/offline environments.
 */
class NetworkPolicyMonitor(context: Context) {
  private val connectivityManager: ConnectivityManager? =
    context.applicationContext.getSystemService(ConnectivityManager::class.java)

  private val _status = MutableStateFlow(readCurrentStatus())
  val status: StateFlow<NetworkStatus> = _status.asStateFlow()

  private var registered = false

  private val callback =
    object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        _status.value = readCurrentStatus()
      }

      override fun onLost(network: Network) {
        _status.value = readCurrentStatus()
      }

      override fun onCapabilitiesChanged(
        network: Network,
        networkCapabilities: NetworkCapabilities,
      ) {
        _status.value = readCurrentStatus()
      }
    }

  fun startObserving() {
    if (registered) return
    val cm = connectivityManager ?: return
    val request =
      NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .build()
    runCatching {
      cm.registerNetworkCallback(request, callback)
      registered = true
      _status.value = readCurrentStatus()
    }
  }

  fun stopObserving() {
    if (!registered) return
    val cm = connectivityManager ?: return
    runCatching { cm.unregisterNetworkCallback(callback) }
    registered = false
  }

  fun isTransferAllowed(allowMobileData: Boolean): Boolean {
    val current = _status.value
    if (!current.isConnected) return false
    if (current.isMetered && !allowMobileData) return false
    return true
  }

  fun refresh(): NetworkStatus {
    val latest = readCurrentStatus()
    _status.value = latest
    return latest
  }

  private fun readCurrentStatus(): NetworkStatus {
    val cm = connectivityManager ?: return NetworkStatus(isConnected = false, isMetered = false)
    val network = cm.activeNetwork ?: return NetworkStatus(isConnected = false, isMetered = false)
    val caps = cm.getNetworkCapabilities(network)
      ?: return NetworkStatus(isConnected = false, isMetered = false)
    val connected =
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    val metered = cm.isActiveNetworkMetered
    return NetworkStatus(isConnected = connected, isMetered = metered)
  }
}
