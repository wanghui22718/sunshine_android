package com.example.androidshine.pairing

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.net.InetAddress
import java.net.NetworkInterface
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Date
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Implements the GFE pairing protocol:
 * 1. getservercert: exchange certs, derive AES key from salt+PIN
 * 2. clientchallenge: decrypt challenge, respond with server challenge
 * 3. serverchallengeresp: verify client response
 * 4. clientpairingsecret: verify RSA signature, store client as paired
 */
class PairingManager(private val context: Context, private val store: PairedClientStore) {

    companion object {
        private const val TAG = "PairingManager"
    }

    val hostUuid: String = store.getOrCreateHostUuid()
    val hostname: String = android.os.Build.MODEL.replace(" ", "_")
    val macAddress: String = readMacAddress()
    val localIp: String get() = getLocalIpAddress()

    // Host RSA key pair + self-signed cert
    private val hostKeyPair = generateRsaKeyPair()
    val hostCert: X509Certificate = generateSelfSignedCert(hostKeyPair)
    private val hostCertDer: ByteArray = hostCert.encoded

    // Per-pairing session state (keyed by uniqueid)
    private val pendingSessions = mutableMapOf<String, PairingSession>()

    // Streaming session key
    var sessionKey: ByteArray = ByteArray(16)
        private set
    var sessionKeyId: Int = 0
        private set

    fun setSessionKey(rikeyHex: String, rikeyId: Int) {
        sessionKey = hexToBytes(rikeyHex)
        sessionKeyId = rikeyId
    }

    fun clearSession() {
        sessionKey = ByteArray(16)
        sessionKeyId = 0
    }

    // Phase 1: client sends salt + clientcert
    fun handleGetServerCert(uniqueId: String, saltHex: String, clientCertHex: String): String {
        val salt = hexToBytes(saltHex)
        val clientCertDer = hexToBytes(clientCertHex)

        // Derive AES key: SHA256(salt + PIN)[0:16]
        // PIN is "0000" by default; real impl shows PIN to user
        val pin = store.getPairingPin(uniqueId)
        val aesKey = deriveAesKey(salt, pin)

        val session = PairingSession(
            uniqueId = uniqueId,
            aesKey = aesKey,
            clientCertDer = clientCertDer,
            pin = pin
        )
        pendingSessions[uniqueId] = session

        // Encrypt host cert with AES-128-ECB
        val encryptedCert = aesEcbEncrypt(hostCertDer, aesKey)
        return """<?xml version="1.0" encoding="utf-8"?>
<root status_code="200">
  <paired>0</paired>
  <plaincert>${bytesToHex(hostCertDer)}</plaincert>
  <certdata>${bytesToHex(encryptedCert)}</certdata>
</root>"""
    }

    // Phase 2: client sends AES-ECB encrypted challenge
    fun handleClientChallenge(uniqueId: String, clientChallengeHex: String): String {
        val session = pendingSessions[uniqueId] ?: return errorXml("No pending session")
        val clientChallenge = aesEcbDecrypt(hexToBytes(clientChallengeHex), session.aesKey)

        // Server challenge response: SHA256(clientChallenge + hostCertSignature + serverChallenge)
        val serverChallenge = ByteArray(16).also { SecureRandom().nextBytes(it) }
        session.serverChallenge = serverChallenge

        val hostCertSig = hostCert.signature
        val combined = clientChallenge + hostCertSig + serverChallenge
        val hash = sha256(combined)
        val encryptedResp = aesEcbEncrypt(hash, session.aesKey)

        return """<?xml version="1.0" encoding="utf-8"?>
<root status_code="200"><paired>0</paired><challengeresponse>${bytesToHex(encryptedResp)}</challengeresponse></root>"""
    }

    // Phase 3: client sends its challenge response
    fun handleServerChallengeResp(uniqueId: String, serverChallengeRespHex: String): String {
        val session = pendingSessions[uniqueId] ?: return errorXml("No pending session")
        val decrypted = aesEcbDecrypt(hexToBytes(serverChallengeRespHex), session.aesKey)

        // Expected: SHA256(serverChallenge + clientCertSignature)
        val clientCert = decodeCert(session.clientCertDer)
        val clientCertSig = clientCert?.signature ?: ByteArray(0)
        val expected = sha256(session.serverChallenge!! + clientCertSig)

        session.serverChallengeRespValid = decrypted.contentEquals(expected)

        // Send server secret: SHA256(serverChallenge + hostCertSignature)
        val hostCertSig = hostCert.signature
        val serverSecret = sha256(session.serverChallenge!! + hostCertSig)
        val encryptedSecret = aesEcbEncrypt(serverSecret, session.aesKey)

        return """<?xml version="1.0" encoding="utf-8"?>
<root status_code="200"><paired>0</paired><pairingsecret>${bytesToHex(encryptedSecret)}</pairingsecret></root>"""
    }

    // Phase 4: client sends RSA-signed pairing secret
    fun handleClientPairingSecret(uniqueId: String, clientPairingSecretHex: String): String {
        val session = pendingSessions[uniqueId] ?: return errorXml("No pending session")
        if (!session.serverChallengeRespValid) {
            pendingSessions.remove(uniqueId)
            return errorXml("Challenge verification failed")
        }

        val secretBytes = hexToBytes(clientPairingSecretHex)
        // First 16 bytes = client secret, remaining = RSA signature
        val clientSecret = secretBytes.take(16).toByteArray()
        val signature = secretBytes.drop(16).toByteArray()

        // Verify RSA signature of clientSecret using client cert public key
        val clientCert = decodeCert(session.clientCertDer)
        val valid = try {
            val sig = java.security.Signature.getInstance("SHA256withRSA")
            sig.initVerify(clientCert?.publicKey)
            sig.update(clientSecret)
            sig.verify(signature)
        } catch (e: Exception) {
            Log.e(TAG, "Signature verification failed", e)
            false
        }

        return if (valid) {
            store.storePairedClient(uniqueId, session.clientCertDer)
            pendingSessions.remove(uniqueId)
            """<?xml version="1.0" encoding="utf-8"?><root status_code="200"><paired>1</paired></root>"""
        } else {
            pendingSessions.remove(uniqueId)
            errorXml("Signature verification failed")
        }
    }

    private fun deriveAesKey(salt: ByteArray, pin: String): ByteArray {
        val pinBytes = pin.toByteArray(Charsets.UTF_8)
        val combined = salt + pinBytes
        return sha256(combined).take(16).toByteArray()
    }

    private fun aesEcbEncrypt(data: ByteArray, key: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        val keySpec = SecretKeySpec(key, "AES")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec)
        // Pad to block size
        val padded = padToBlockSize(data, 16)
        return cipher.doFinal(padded)
    }

    private fun aesEcbDecrypt(data: ByteArray, key: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        val keySpec = SecretKeySpec(key, "AES")
        cipher.init(Cipher.DECRYPT_MODE, keySpec)
        return cipher.doFinal(data)
    }

    private fun padToBlockSize(data: ByteArray, blockSize: Int): ByteArray {
        val remainder = data.size % blockSize
        return if (remainder == 0) data
        else data + ByteArray(blockSize - remainder)
    }

    private fun sha256(data: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(data)

    private fun generateRsaKeyPair() =
        KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    private fun generateSelfSignedCert(keyPair: java.security.KeyPair): X509Certificate {
        val now = Date()
        val notAfter = Date(now.time + 10L * 365 * 24 * 60 * 60 * 1000)
        val subject = X500Name("CN=AndroidSunshine")
        val builder = JcaX509v3CertificateBuilder(
            subject, BigInteger.valueOf(SecureRandom().nextLong()),
            now, notAfter, subject, keyPair.public
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
        return JcaX509CertificateConverter().getCertificate(builder.build(signer))
    }

    private fun decodeCert(der: ByteArray): X509Certificate? = try {
        val cf = java.security.cert.CertificateFactory.getInstance("X.509")
        cf.generateCertificate(der.inputStream()) as X509Certificate
    } catch (e: Exception) {
        Log.e(TAG, "Failed to decode cert", e)
        null
    }

    private fun readMacAddress(): String {
        return try {
            NetworkInterface.getNetworkInterfaces().toList()
                .firstOrNull { it.name == "wlan0" }
                ?.hardwareAddress
                ?.joinToString(":") { "%02X".format(it) }
                ?: "AA:BB:CC:DD:EE:FF"
        } catch (e: Exception) {
            "AA:BB:CC:DD:EE:FF"
        }
    }

    private fun getLocalIpAddress(): String {
        return try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val ip = wifiManager.connectionInfo.ipAddress
            "${ip and 0xff}.${ip shr 8 and 0xff}.${ip shr 16 and 0xff}.${ip shr 24 and 0xff}"
        } catch (e: Exception) {
            "127.0.0.1"
        }
    }

    fun bytesToHex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace(" ", "")
        return ByteArray(clean.length / 2) { clean.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    private fun errorXml(msg: String) =
        """<?xml version="1.0" encoding="utf-8"?><root status_code="400"><error>$msg</error></root>"""

    private data class PairingSession(
        val uniqueId: String,
        val aesKey: ByteArray,
        val clientCertDer: ByteArray,
        val pin: String,
        var serverChallenge: ByteArray? = null,
        var serverChallengeRespValid: Boolean = false
    )
}
