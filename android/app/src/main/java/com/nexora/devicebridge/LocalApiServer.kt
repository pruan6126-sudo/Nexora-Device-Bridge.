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
    private val token: String = getOrCreateToken()

    override fun serve(session: IHTTPSession): Response {
        if (session.method == Method.OPTIONS) {
            return newFixedLengthResponse(Response.Status.NO_CONTENT, "text/plain", "")
        }

        if (session.uri == "/health" && session.method == Method.GET) {
            return json(Response.Status.OK, JSONObject()
                .put("service", "Nexora Device Bridge")
                .put("status", "online")
                .put("version", "0.2.0"))
        }

        if (session.uri != "/v1/device" || session.method != Method.GET) {
            return json(Response.Status.NOT_FOUND, JSONObject().put("error", "not_found"))
        }

        val supplied = session.headers["authorization"]?.removePrefix("Bearer ")?.trim()
        if (supplied != token) {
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

    private fun json(status: Response.IStatus, body: JSONObject): Response {
        return newFixedLengthResponse(status, "application/json; charset=utf-8", body.toString())
    }

    private fun getOrCreateToken(): String {
        val existing = prefs.getString(LocalBridgeService.KEY_TOKEN, null)
        if (!existing.isNullOrBlank()) return existing
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        val created = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        prefs.edit().putString(LocalBridgeService.KEY_TOKEN, created).apply()
        return created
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
