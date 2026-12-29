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
    NanoHTTPD("127.0.0.1", LocalBridgeService.PORT) {

    private val prefs = context.getSharedPreferences(LocalBridgeService.PREFS, Context.MODE_PRIVATE)

    override fun serve(session: IHTTPSession): Response {
        if (session.method == Method.OPTIONS) {
            return newFixedLengthResponse(Response.Status.NO_CONTENT, "text/plain", "")
        }

        if (session.uri == "/mcp" && session.method == Method.POST) {
            return handleMcp(session)
        }

        if (session.uri == "/health" && session.method == Method.GET) {
            return json(Response.Status.OK, JSONObject()
                .put("service", "Nexora Device Bridge")
                .put("status", "online")
                .put("version", "0.4.0")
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


    /**
     * Stateless MCP Streamable HTTP endpoint.
     * The reverse tunnel terminates public HTTPS; this listener remains local
     * to the Android process and is never intended to be exposed directly.
     */
    private fun handleMcp(session: IHTTPSession): Response {
        val supplied = session.headers["authorization"]?.removePrefix("Bearer ")?.trim()
        val currentToken = prefs.getString(LocalBridgeService.KEY_TOKEN, null)
        if (currentToken.isNullOrBlank() || supplied != currentToken) {
            return json(Response.Status.UNAUTHORIZED, JSONObject().put("error", "unauthorized"))
        }

        return try {
            val body = HashMap<String, String>()
            session.parseBody(body)
            val request = JSONObject(body["postData"] ?: "{}")
            val method = request.optString("method")
            val id = request.opt("id")

            // MCP notifications do not receive JSON-RPC responses.
            if (method == "notifications/initialized" || method.startsWith("notifications/")) {
                return newFixedLengthResponse(Response.Status.ACCEPTED, "application/json", "")
            }

            if (request.optString("jsonrpc") != "2.0" || id == null) {
                return json(Response.Status.BAD_REQUEST, rpcError(id, -32600, "Invalid Request"))
            }

            val result = when (method) {
                "initialize" -> {
                    val requested = request.optJSONObject("params")?.optString("protocolVersion")
                    val supported = setOf("2025-03-26", "2024-11-05")
                    JSONObject()
                        .put("protocolVersion", if (requested in supported) requested else "2025-03-26")
                        .put("capabilities", JSONObject().put("tools", JSONObject().put("listChanged", false)))
                        .put("serverInfo", JSONObject().put("name", "nexora-device-bridge").put("version", "0.4.0"))
                }
                "ping" -> JSONObject()
                "tools/list" -> mcpTools()
                "tools/call" -> callMcpTool(request.optJSONObject("params") ?: JSONObject())
                else -> return json(Response.Status.OK, rpcError(id, -32601, "Method not found: $method"))
            }

            json(Response.Status.OK, JSONObject()
                .put("jsonrpc", "2.0")
                .put("id", id)
                .put("result", result))
        } catch (_: Exception) {
            json(Response.Status.BAD_REQUEST, rpcError(JSONObject.NULL, -32700, "Parse error"))
        }
    }

    private fun rpcError(id: Any?, code: Int, message: String): JSONObject =
        JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", id ?: JSONObject.NULL)
            .put("error", JSONObject().put("code", code).put("message", message))

    private fun mcpTools(): JSONObject {
        val emptySchema = JSONObject()
            .put("type", "object")
            .put("properties", JSONObject())
            .put("additionalProperties", false)

        val tools = org.json.JSONArray()
            .put(JSONObject()
                .put("name", "nexora_device_status")
                .put("description", "Returns read-only Android device information: model, Android version, battery and storage.")
                .put("inputSchema", emptySchema))
            .put(JSONObject()
                .put("name", "nexora_health")
                .put("description", "Checks whether the Nexora Device Bridge service is running.")
                .put("inputSchema", emptySchema))

        return JSONObject().put("tools", tools)
    }

    private fun callMcpTool(params: JSONObject): JSONObject {
        val name = params.optString("name")
        val payload = when (name) {
            "nexora_device_status" -> deviceStatusPayload()
            "nexora_health" -> JSONObject()
                .put("service", "Nexora Device Bridge")
                .put("status", "online")
                .put("version", "0.4.0")
            else -> return JSONObject()
                .put("content", org.json.JSONArray().put(JSONObject()
                    .put("type", "text").put("text", "Unknown tool: $name")))
                .put("isError", true)
        }

        return JSONObject()
            .put("content", org.json.JSONArray().put(JSONObject()
                .put("type", "text")
                .put("text", payload.toString())))
            .put("structuredContent", payload)
            .put("isError", false)
    }

    private fun deviceStatusPayload(): JSONObject {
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

        return JSONObject()
            .put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
            .put("android_version", Build.VERSION.RELEASE)
            .put("battery_percent", battery)
            .put("storage", storage)
    }

    private fun exchangePairingCode(session: IHTTPSession): Response {
        if (!consumePairingAttempt()) {
            return json(Response.Status.TOO_MANY_REQUESTS, JSONObject()
                .put("error", "pairing_rate_limited")
                .put("message", "Too many pairing attempts. Try again in 15 minutes."))
        }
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
                .remove(KEY_PAIR_ATTEMPTS)
                .remove(KEY_PAIR_WINDOW_START)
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

    /**
     * A device-wide limit is intentional: requests arriving through a reverse
     * tunnel may all appear to originate from the same proxy address.
     */
    private fun consumePairingAttempt(): Boolean = synchronized(pairingAttemptLock) {
        val now = System.currentTimeMillis()
        val windowStart = prefs.getLong(KEY_PAIR_WINDOW_START, 0L)
        val attempts = prefs.getInt(KEY_PAIR_ATTEMPTS, 0)
        val windowExpired = windowStart == 0L || now < windowStart ||
            now - windowStart >= PAIRING_RATE_WINDOW_MS

        val currentStart = if (windowExpired) now else windowStart
        val currentAttempts = if (windowExpired) 0 else attempts
        if (currentAttempts >= MAX_PAIRING_ATTEMPTS) return@synchronized false

        prefs.edit()
            .putLong(KEY_PAIR_WINDOW_START, currentStart)
            .putInt(KEY_PAIR_ATTEMPTS, currentAttempts + 1)
            .commit()
    }

    private fun createToken(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    companion object {
        private const val MAX_PAIRING_ATTEMPTS = 5
        private const val PAIRING_RATE_WINDOW_MS = 15 * 60 * 1000L
        private const val KEY_PAIR_ATTEMPTS = "pairing_attempt_count"
        private const val KEY_PAIR_WINDOW_START = "pairing_attempt_window_start"
        private val pairingAttemptLock = Any()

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
