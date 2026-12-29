package com.nexora.devicebridge

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.util.Base64
import fi.iki.elonen.NanoHTTPD
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.Collections

class LocalApiServer(private val context: Context) :
    NanoHTTPD("0.0.0.0", LocalBridgeService.PORT) {

    private val prefs = context.getSharedPreferences(LocalBridgeService.PREFS, Context.MODE_PRIVATE)

    override fun serve(session: IHTTPSession): Response {
        if (session.method == Method.OPTIONS) {
            return newFixedLengthResponse(Response.Status.NO_CONTENT, "text/plain", "")
        }

        if (session.uri == "/health" && session.method == Method.GET) {
            return json(Response.Status.OK, JSONObject()
                .put("service", "Nexora Device Bridge")
                .put("status", "online")
                .put("version", "0.3.0")
                .put("pairing", "available"))
        }

        if (session.uri == "/v1/pair/exchange" && session.method == Method.POST) {
            return exchangePairingCode(session)
        }

        if (session.uri != "/v1/device" || session.method != Method.GET) {
            return json(Response.Status.NOT_FOUND, JSONObject().put("error", "not_found"))
        }

        val supplied = session.headers["authorization"]?.removePrefix("Bearer ")?.trim()
        val currentToken = prefs.getString(LocalBridgeService.KEY_TOKEN, null)
        if (currentToken.isNullOrBlank() || supplied != currentToken) {
            return json(Response.Status.UNAUTHORIZED, JSONObject().put("error", "unauthorized"))
        }

        val batteryIntent = context.registerReceiver(
            null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val battery = if (level >= 0 && scale > 0) level * 100 / scale else JSONObject.NULL

        val stat = StatFs(Environment.getDataDirectory().path)
        val storage = JSONObject()
            .put("total_bytes", stat.totalBytes)
            .put("available_bytes", stat.availableBytes)
            .put("used_bytes", stat.totalBytes - stat.availableBytes)

        val payload = JSONObject()
            .put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
            .put("android_version", Build.VERSION.RELEASE)
            .put("battery_percent", battery)
            .put("storage", storage)
        return json(Response.Status.OK, payload)
    }

    private fun exchangePairingCode(session: IHTTPSession): Response {
        return try {
            val body = HashMap<String, String>()
            session.parseBody(body)
            val request = JSONObject(body["postData"] ?: "{}")
            val suppliedCode = request.optString("code").uppercase()
            val storedCode = prefs.getString(LocalBridgeService.KEY_PAIR_CODE, null)
            val expiresAt = prefs.getLong(LocalBridgeService.KEY_PAIR_EXPIRY, 0L)
            val now = System.currentTimeMillis()

            if (suppliedCode.isBlank() || storedCode.isNullOrBlank() ||
                now > expiresAt || suppliedCode != storedCode) {
                return json(Response.Status.UNAUTHORIZED, JSONObject()
                    .put("error", "invalid_or_expired_pairing_code"))
            }

            val newToken = createToken()
            prefs.edit()
                .putString(LocalBridgeService.KEY_TOKEN, newToken)
                .remove(LocalBridgeService.KEY_PAIR_CODE)
                .remove(LocalBridgeService.KEY_PAIR_EXPIRY)
                .apply()

            json(Response.Status.OK, JSONObject()
                .put("status", "paired")
                .put("access_token", newToken)
                .put("token_type", "Bearer")
                .put("scope", "device.read")
                .put("message", "Store this token securely. The pairing code is now invalid."))
        } catch (_: Exception) {
            json(Response.Status.BAD_REQUEST, JSONObject().put("error", "invalid_request"))
        }
    }

    private fun json(status: Response.IStatus, body: JSONObject): Response {
        return newFixedLengthResponse(status, "application/json; charset=utf-8", body.toString())
    }

    private fun createToken(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    companion object {
        fun localIpv4Address(): String? {
            return try {
                val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
                for (network in interfaces) {
                    if (!network.isUp || network.isLoopback) continue
                    for (address in Collections.list(network.inetAddresses)) {
                        if (address is Inet4Address && !address.isLoopbackAddress && !address.isLinkLocalAddress) {
                            return address.hostAddress
                        }
                    }
                }
                null
            } catch (_: Exception) {
                null
            }
        }
    }
}
