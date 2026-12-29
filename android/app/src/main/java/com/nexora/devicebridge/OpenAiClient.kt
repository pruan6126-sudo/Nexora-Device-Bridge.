package com.nexora.devicebridge

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class NexoraChatTurn(val role: String, val text: String)

object OpenAiClient {
    private const val ENDPOINT = "https://api.openai.com/v1/responses"
    private const val MODEL = "gpt-6.3-astra"
    private const val MAX_TOOL_ROUNDS = 2

    suspend fun reply(context: Context, apiKey: String, history: List<NexoraChatTurn>): String =
        withContext(Dispatchers.IO) {
            require(history.isNotEmpty()) { "Escreva uma mensagem primeiro." }
            val input = JSONArray()
            history.forEach { turn ->
                input.put(JSONObject().put("role", turn.role)
                    .put("content", JSONArray().put(JSONObject()
                        .put("type", if (turn.role == "user") "input_text" else "output_text")
                        .put("text", turn.text))))
            }

            var response = request(apiKey, input)
            repeat(MAX_TOOL_ROUNDS) {
                val output = response.optJSONArray("output") ?: JSONArray()
                val calls = mutableListOf<JSONObject>()
                for (i in 0 until output.length()) {
                    val item = output.optJSONObject(i) ?: continue
                    if (item.optString("type") == "function_call") calls += item
                }
                if (calls.isEmpty()) return@withContext extractText(response)

                for (call in calls) {
                    input.put(call)
                    val result = runLocalTool(context, call.optString("name"))
                    input.put(JSONObject()
                        .put("type", "function_call_output")
                        .put("call_id", call.optString("call_id"))
                        .put("output", result))
                }
                response = request(apiKey, input)
            }
            val finalText = extractText(response)
            if (finalText.isBlank()) "A IA solicitou mais operações do que o limite desta versão permite. Tente dividir o pedido." else finalText
        }

    private fun request(apiKey: String, input: JSONArray): JSONObject {
        val tools = JSONArray()
            .put(functionTool("nexora_device_status",
                "Consulta informações básicas e somente de leitura do aparelho: modelo, Android, bateria e armazenamento."))
            .put(functionTool("nexora_health",
                "Verifica se o serviço local Nexora Device Bridge está ativo."))
        val body = JSONObject()
            .put("model", MODEL)
            .put("instructions", "Você é a assistente integrada ao Nexora Device Bridge. Responda em português brasileiro, com clareza. Use as ferramentas do Nexora somente quando forem necessárias. Elas são estritamente de leitura; nunca afirme que realizou ações que não executou.")
            .put("input", input)
            .put("tools", tools)
            .put("max_output_tokens", 500)
            .put("store", false)

        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 45000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val result = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
            if (status !in 200..299) {
                val message = result.optJSONObject("error")?.optString("message")
                    ?: "A API retornou HTTP $status."
                throw IllegalStateException(message)
            }
            return result
        } finally {
            connection.disconnect()
        }
    }

    private fun functionTool(name: String, description: String): JSONObject =
        JSONObject()
            .put("type", "function")
            .put("name", name)
            .put("description", description)
            .put("strict", true)
            .put("parameters", JSONObject()
                .put("type", "object")
                .put("properties", JSONObject())
                .put("required", JSONArray())
                .put("additionalProperties", false))

    private fun extractText(response: JSONObject): String {
        val output = response.optJSONArray("output") ?: return ""
        val parts = mutableListOf<String>()
        for (i in 0 until output.length()) {
            val item = output.optJSONObject(i) ?: continue
            if (item.optString("type") != "message") continue
            val content = item.optJSONArray("content") ?: continue
            for (j in 0 until content.length()) {
                val part = content.optJSONObject(j) ?: continue
                if (part.optString("type") == "output_text") {
                    parts += part.optString("text")
                }
            }
        }
        return parts.joinToString("\n").trim()
    }

    private fun runLocalTool(context: Context, name: String): String {
        return when (name) {
            "nexora_health" -> JSONObject()
                .put("service", "Nexora Device Bridge")
                .put("status", if (context.getSharedPreferences(LocalBridgeService.PREFS, Context.MODE_PRIVATE)
                    .getBoolean(LocalBridgeService.KEY_RUNNING, false)) "online" else "offline")
                .toString()
            "nexora_device_status" -> {
                val batteryIntent = context.registerReceiver(null,
                    IntentFilterCompat.batteryChanged())
                val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                val battery = if (level >= 0 && scale > 0) level * 100 / scale else -1
                val stat = StatFs(Environment.getDataDirectory().path)
                JSONObject()
                    .put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
                    .put("android_version", Build.VERSION.RELEASE)
                    .put("battery_percent", battery)
                    .put("storage_total_bytes", stat.totalBytes)
                    .put("storage_available_bytes", stat.availableBytes)
                    .put("storage_used_bytes", stat.totalBytes - stat.availableBytes)
                    .toString()
            }
            else -> JSONObject().put("error", "Ferramenta desconhecida").toString()
        }
    }
}

/** Keeps the battery broadcast intent creation in one place. */
private object IntentFilterCompat {
    fun batteryChanged() = android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)
}
