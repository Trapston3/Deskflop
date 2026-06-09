package com.deskflop.app.data.discovery

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton
import dagger.hilt.android.qualifiers.ApplicationContext

@Singleton
class MdnsDiscoveryBrowser @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private val nsdManager: NsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager

    data class DiscoveredDaemon(
        val name: String,
        val host: String,
        val port: Int
    )

    fun discoverDaemons(): Flow<List<DiscoveredDaemon>> = callbackFlow {
        val discoveredServices = mutableMapOf<String, DiscoveredDaemon>()
        
        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                Log.d("MdnsBrowser", "Service discovery started")
            }

            override fun onServiceFound(service: NsdServiceInfo) {
                Log.d("MdnsBrowser", "Service discovery success: $service")
                if (service.serviceType == "_deskflop._tcp.") {
                    nsdManager.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                            Log.e("MdnsBrowser", "Resolve failed: $errorCode")
                        }

                        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                            Log.d("MdnsBrowser", "Resolve Succeeded. $serviceInfo")
                            if (serviceInfo.host != null) {
                                val daemon = DiscoveredDaemon(
                                    name = serviceInfo.serviceName,
                                    host = serviceInfo.host.hostAddress ?: "",
                                    port = serviceInfo.port
                                )
                                discoveredServices[serviceInfo.serviceName] = daemon
                                trySend(discoveredServices.values.toList())
                            }
                        }
                    })
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                Log.e("MdnsBrowser", "service lost: $service")
                discoveredServices.remove(service.serviceName)
                trySend(discoveredServices.values.toList())
            }

            override fun onDiscoveryStopped(serviceType: String) {
                Log.i("MdnsBrowser", "Discovery stopped: $serviceType")
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.e("MdnsBrowser", "Discovery failed: Error code:$errorCode")
                nsdManager.stopServiceDiscovery(this)
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.e("MdnsBrowser", "Discovery failed: Error code:$errorCode")
                nsdManager.stopServiceDiscovery(this)
            }
        }

        nsdManager.discoverServices("_deskflop._tcp.", NsdManager.PROTOCOL_DNS_SD, discoveryListener)

        awaitClose {
            nsdManager.stopServiceDiscovery(discoveryListener)
        }
    }
}
