package com.example.androidshine.discovery

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log

/**
 * Advertises this host via mDNS as _nvstream._tcp so Moonlight clients can discover it.
 */
class MdnsAdvertiser(private val context: Context) {

    companion object {
        private const val TAG = "MdnsAdvertiser"
        private const val SERVICE_TYPE = "_nvstream._tcp."
        private const val SERVICE_NAME = "AndroidSunshine"
        private const val PORT = 47989
    }

    private val nsdManager = context.getSystemService(NsdManager::class.java)
    private var registered = false

    private val registrationListener = object : NsdManager.RegistrationListener {
        override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
            Log.e(TAG, "mDNS registration failed: $errorCode")
        }
        override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {
            Log.e(TAG, "mDNS unregistration failed: $errorCode")
        }
        override fun onServiceRegistered(info: NsdServiceInfo) {
            Log.i(TAG, "mDNS registered: ${info.serviceName}")
            registered = true
        }
        override fun onServiceUnregistered(info: NsdServiceInfo) {
            Log.i(TAG, "mDNS unregistered")
            registered = false
        }
    }

    fun start(hostUuid: String, macAddress: String) {
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = SERVICE_NAME
            serviceType = SERVICE_TYPE
            port = PORT
            setAttribute("uniqueid", hostUuid)
            setAttribute("mac", macAddress)
        }
        nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registrationListener)
        Log.i(TAG, "mDNS advertisement started")
    }

    fun stop() {
        if (registered) {
            try {
                nsdManager.unregisterService(registrationListener)
            } catch (e: Exception) {
                Log.e(TAG, "Error stopping mDNS", e)
            }
        }
    }
}
