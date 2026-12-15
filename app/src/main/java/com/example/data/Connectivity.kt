package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/** Emits whether the default network currently has validated internet access. */
fun observeOnline(context: Context): Flow<Boolean> = callbackFlow {
    val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java)

    fun NetworkCapabilities?.isOnline(): Boolean =
        this != null &&
            hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            trySend(networkCapabilities.isOnline())
        }

        override fun onLost(network: Network) {
            trySend(false)
        }
    }
    val registered = runCatching {
        trySend(manager.getNetworkCapabilities(manager.activeNetwork).isOnline())
        manager.registerDefaultNetworkCallback(callback)
    }.isSuccess

    awaitClose { if (registered) runCatching { manager.unregisterNetworkCallback(callback) } }
}.conflate().distinctUntilChanged()
