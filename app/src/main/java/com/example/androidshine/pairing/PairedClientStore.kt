package com.example.androidshine.pairing

import android.content.Context
import android.content.SharedPreferences
import java.util.UUID

/**
 * Persists paired client certificates and host UUID across app restarts.
 */
class PairedClientStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("sunshine_paired_clients", Context.MODE_PRIVATE)

    fun getOrCreateHostUuid(): String {
        return prefs.getString("host_uuid", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("host_uuid", it).apply()
        }
    }

    fun getPairingPin(uniqueId: String): String {
        // Generate a random 4-digit PIN for this pairing session
        val existing = prefs.getString("pin_$uniqueId", null)
        if (existing != null) return existing

        val pin = (1000..9999).random().toString()
        prefs.edit().putString("pin_$uniqueId", pin).apply()
        return pin
    }

    fun setPairingPin(uniqueId: String, pin: String) {
        prefs.edit().putString("pin_$uniqueId", pin).apply()
    }

    fun storePairedClient(uniqueId: String, certDer: ByteArray) {
        prefs.edit()
            .putString("client_cert_$uniqueId", certDer.joinToString(",") { it.toString() })
            .putStringSet("paired_ids", getPairedIds() + uniqueId)
            .apply()
    }

    fun isPaired(uniqueId: String): Boolean = uniqueId in getPairedIds()

    fun getClientCert(uniqueId: String): ByteArray? {
        val str = prefs.getString("client_cert_$uniqueId", null) ?: return null
        return str.split(",").map { it.toByte() }.toByteArray()
    }

    fun unpairClient(uniqueId: String) {
        prefs.edit()
            .remove("client_cert_$uniqueId")
            .putStringSet("paired_ids", getPairedIds() - uniqueId)
            .apply()
    }

    fun getPairedIds(): Set<String> = prefs.getStringSet("paired_ids", emptySet()) ?: emptySet()
}
