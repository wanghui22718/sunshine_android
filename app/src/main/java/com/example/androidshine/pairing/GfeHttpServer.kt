package com.example.androidshine.pairing

import android.content.Context
import android.util.Log
import fi.iki.elonen.NanoHTTPD
import java.io.IOException

/**
 * GFE-compatible HTTP server on ports 47989 (HTTP) and 47984 (HTTPS).
 * Moonlight clients discover and pair through these endpoints.
 */
class GfeHttpServer(
    private val context: Context,
    private val pairingManager: PairingManager,
    private val pairedClientStore: PairedClientStore,
    port: Int = 47989
) : NanoHTTPD(port) {

    companion object {
        private const val TAG = "GfeHttpServer"
        const val HTTP_PORT = 47989
        const val HTTPS_PORT = 47984
    }

    var onPairingStarted: ((uniqueId: String, pin: String) -> Unit)? = null

    override fun serve(session: IHTTPSession): Response {
        val uri = session.uri
        val params = session.parameters
        Log.d(TAG, "Request: $uri params=$params")

        return try {
            when {
                uri == "/serverinfo" -> handleServerInfo(params)
                uri.startsWith("/pair") -> handlePair(params)
                uri == "/applist" -> handleAppList(params)
                uri.startsWith("/applaunch") -> handleAppLaunch(params)
                uri.startsWith("/appterminate") -> handleAppTerminate(params)
                uri.startsWith("/appresume") -> handleAppResume(params)
                else -> xmlResponse("<root status_code=\"404\"><error>Not found</error></root>")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error handling $uri", e)
            xmlResponse("<root status_code=\"400\"><error>${e.message}</error></root>")
        }
    }

    private fun handleServerInfo(params: Map<String, List<String>>): Response {
        val uniqueId = params["uniqueid"]?.firstOrNull() ?: ""
        val paired = if (pairedClientStore.isPaired(uniqueId)) "1" else "0"
        val xml = """<?xml version="1.0" encoding="utf-8"?>
<root status_code="200">
  <hostname>${pairingManager.hostname}</hostname>
  <appversion>7.1.431.-1</appversion>
  <GfeVersion>3.23.0.74</GfeVersion>
  <uniqueid>${pairingManager.hostUuid}</uniqueid>
  <HttpsPort>$HTTPS_PORT</HttpsPort>
  <ExternalPort>$HTTP_PORT</ExternalPort>
  <mac>${pairingManager.macAddress}</mac>
  <LocalIP>${pairingManager.localIp}</LocalIP>
  <PairStatus>$paired</PairStatus>
  <currentgame>0</currentgame>
  <state>SUNSHINE_SERVER_FREE</state>
  <ServerCodecModeSupport>3</ServerCodecModeSupport>
  <MaxLumaPixelsHEVC>1869449984</MaxLumaPixelsHEVC>
  <SupportedDisplayMode>
    <DisplayMode><Width>1920</Width><Height>1080</Height><RefreshRate>60</RefreshRate></DisplayMode>
    <DisplayMode><Width>1280</Width><Height>720</Height><RefreshRate>60</RefreshRate></DisplayMode>
  </SupportedDisplayMode>
</root>"""
        return xmlResponse(xml)
    }

    private fun handlePair(params: Map<String, List<String>>): Response {
        val uniqueId = params["uniqueid"]?.firstOrNull() ?: return errorXml("Missing uniqueid")
        val phrase = params["phrase"]?.firstOrNull()
        val clientChallenge = params["clientchallenge"]?.firstOrNull()
        val serverChallengeResp = params["serverchallengeresp"]?.firstOrNull()
        val clientPairingSecret = params["clientpairingsecret"]?.firstOrNull()

        return when {
            phrase == "getservercert" -> {
                val salt = params["salt"]?.firstOrNull() ?: return errorXml("Missing salt")
                val clientCertHex = params["clientcert"]?.firstOrNull() ?: return errorXml("Missing clientcert")
                val pin = pairedClientStore.getPairingPin(uniqueId)
                onPairingStarted?.invoke(uniqueId, pin)
                val result = pairingManager.handleGetServerCert(uniqueId, salt, clientCertHex)
                xmlResponse(result)
            }
            clientChallenge != null -> {
                val result = pairingManager.handleClientChallenge(uniqueId, clientChallenge)
                xmlResponse(result)
            }
            serverChallengeResp != null -> {
                val result = pairingManager.handleServerChallengeResp(uniqueId, serverChallengeResp)
                xmlResponse(result)
            }
            clientPairingSecret != null -> {
                val result = pairingManager.handleClientPairingSecret(uniqueId, clientPairingSecret)
                xmlResponse(result)
            }
            else -> errorXml("Unknown pair phase")
        }
    }

    private fun handleAppList(params: Map<String, List<String>>): Response {
        val uniqueId = params["uniqueid"]?.firstOrNull() ?: ""
        if (!pairedClientStore.isPaired(uniqueId)) return errorXml("Not paired")
        val xml = """<?xml version="1.0" encoding="utf-8"?>
<root status_code="200">
  <App>
    <IsHdrSupported>0</IsHdrSupported>
    <AppTitle>Desktop</AppTitle>
    <ID>1</ID>
  </App>
</root>"""
        return xmlResponse(xml)
    }

    private fun handleAppLaunch(params: Map<String, List<String>>): Response {
        val uniqueId = params["uniqueid"]?.firstOrNull() ?: ""
        if (!pairedClientStore.isPaired(uniqueId)) return errorXml("Not paired")
        val rikeyHex = params["rikey"]?.firstOrNull() ?: ""
        val rikeyId = params["rikeyid"]?.firstOrNull()?.toIntOrNull() ?: 0
        pairingManager.setSessionKey(rikeyHex, rikeyId)
        return xmlResponse("""<?xml version="1.0" encoding="utf-8"?>
<root status_code="200"><sessionUrl0>rtsp://${pairingManager.localIp}:48010</sessionUrl0><gamesession>1</gamesession></root>""")
    }

    private fun handleAppTerminate(params: Map<String, List<String>>): Response {
        pairingManager.clearSession()
        return xmlResponse("""<?xml version="1.0" encoding="utf-8"?><root status_code="200"/>""")
    }

    private fun handleAppResume(params: Map<String, List<String>>): Response {
        val rikeyHex = params["rikey"]?.firstOrNull() ?: ""
        val rikeyId = params["rikeyid"]?.firstOrNull()?.toIntOrNull() ?: 0
        pairingManager.setSessionKey(rikeyHex, rikeyId)
        return xmlResponse("""<?xml version="1.0" encoding="utf-8"?><root status_code="200"><sessionUrl0>rtsp://${pairingManager.localIp}:48010</sessionUrl0><gamesession>1</gamesession></root>""")
    }

    private fun errorXml(msg: String) =
        xmlResponse("""<?xml version="1.0" encoding="utf-8"?><root status_code="400"><error>$msg</error></root>""")

    private fun xmlResponse(xml: String): Response =
        newFixedLengthResponse(Response.Status.OK, "text/xml", xml)
}
