package com.nexora.devicebridge.ui

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nexora.devicebridge.LocalBridgeService
import com.nexora.devicebridge.ApiKeyVault
import com.nexora.devicebridge.NexoraChatTurn
import com.nexora.devicebridge.OpenAiClient
import com.nexora.devicebridge.ui.theme.NexoraPurple
import kotlinx.coroutines.delay
import java.security.SecureRandom

@Composable
fun DeviceBridgeScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var battery by remember { mutableIntStateOf(readBattery(context)) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var serverRunning by remember { mutableStateOf(isServerRunning(context)) }
    var serverError by remember { mutableStateOf("") }
    var pairingCode by remember { mutableStateOf(readPairingCode(context)) }
    var publicUrl by remember { mutableStateOf(readTunnelUrl(context)) }
    var tunnelStatus by remember { mutableStateOf(readTunnelStatus(context)) }
    val storage = remember(refreshKey) { readStorage() }
    val deviceName = remember { "${Build.MANUFACTURER} ${Build.MODEL}" }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                battery = readBattery(context)
                refreshKey++
                serverRunning = isServerRunning(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            val runningNow = isServerRunning(context)
            if (runningNow && !serverRunning) {
                refreshKey++
            }
            serverRunning = runningNow
            pairingCode = readPairingCode(context)
            publicUrl = readTunnelUrl(context)
            tunnelStatus = readTunnelStatus(context)
            serverError = context.getSharedPreferences(LocalBridgeService.PREFS, Context.MODE_PRIVATE)
                .getString(LocalBridgeService.KEY_ERROR, "") ?: ""
            delay(1500)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("NEXORA", color = NexoraPurple, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text("Device Bridge", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Monitoramento do dispositivo", color = MaterialTheme.colorScheme.onSurfaceVariant)

        InfoCard(title = "Bateria", value = "$battery%", detail = "Nível atual informado pelo Android")
        InfoCard(title = "Armazenamento", value = storage.first, detail = storage.second)
        InfoCard(title = "Dispositivo", value = deviceName, detail = "Android ${Build.VERSION.RELEASE}")

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Servidor MCP do dispositivo", fontWeight = FontWeight.SemiBold)
                Text(
                    if (serverRunning) "Servidor ativo" else "Servidor desligado",
                    color = if (serverRunning) NexoraPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
                if (serverRunning) {
                    if (tunnelStatus == "connected" && publicUrl.isNotBlank()) {
                        Text("Endpoint MCP público: $publicUrl/mcp")
                        Text("HTTPS ativo • acessível pela internet", color = NexoraPurple, style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("Túnel externo: ${if (tunnelStatus == "connecting") "conectando..." else if (tunnelStatus == "error") "indisponível" else "iniciando"}")
                        Text("O servidor MCP está protegido e aguardando o túnel HTTPS.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    if (pairingCode.isNotBlank()) {
                        Text("Código de pareamento: $pairingCode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Válido por até 5 minutos • uso único", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("Gere um código temporário para autorizar um cliente.", style = MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick = {
                        val code = createPairingCode()
                        context.getSharedPreferences(LocalBridgeService.PREFS, Context.MODE_PRIVATE).edit()
                            .remove(LocalBridgeService.KEY_TOKEN)
                            .putString(LocalBridgeService.KEY_PAIR_CODE, code)
                            .putLong(LocalBridgeService.KEY_PAIR_EXPIRY, System.currentTimeMillis() + 5 * 60 * 1000L)
                            .apply()
                        pairingCode = code
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("Gerar código de pareamento")
                    }
                    Text("Pareamento: POST /v1/pair/exchange • MCP: /mcp", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("Inicie o servidor MCP interno. O acesso pela internet será ativado quando o túnel seguro estiver integrado.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                }
                if (serverError.isNotBlank()) {
                    Text("Erro: $serverError", color = MaterialTheme.colorScheme.error)
                }
                if (!serverRunning) {
                    Button(onClick = {
                        serverError = ""
                        context.startForegroundService(Intent(context, LocalBridgeService::class.java))
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("Iniciar servidor")
                    }
                } else {
                    OutlinedButton(onClick = {
                        context.stopService(Intent(context, LocalBridgeService::class.java))
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("Parar servidor")
                    }
                }
            }
        }

        ApiChatCard(context)

        Text(
            "MCP • Responses API • Versão 0.5.0",
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center
        )
    }
}

private fun isServerRunning(context: Context): Boolean =
    context.getSharedPreferences(LocalBridgeService.PREFS, Context.MODE_PRIVATE)
        .getBoolean(LocalBridgeService.KEY_RUNNING, false)

private fun readPairingCode(context: Context): String {
    val prefs = context.getSharedPreferences(LocalBridgeService.PREFS, Context.MODE_PRIVATE)
    val expires = prefs.getLong(LocalBridgeService.KEY_PAIR_EXPIRY, 0L)
    if (System.currentTimeMillis() > expires) return ""
    return prefs.getString(LocalBridgeService.KEY_PAIR_CODE, "") ?: ""
}

private fun readTunnelUrl(context: Context): String =
    context.getSharedPreferences(LocalBridgeService.PREFS, Context.MODE_PRIVATE)
        .getString(LocalBridgeService.KEY_TUNNEL_URL, "") ?: ""

private fun readTunnelStatus(context: Context): String =
    context.getSharedPreferences(LocalBridgeService.PREFS, Context.MODE_PRIVATE)
        .getString(LocalBridgeService.KEY_TUNNEL_STATUS, "stopped") ?: "stopped"

private fun createPairingCode(): String {
    val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    val random = SecureRandom()
    return buildString {
        repeat(9) { append(alphabet[random.nextInt(alphabet.length)]) }
    }
}

@Composable
private fun InfoCard(title: String, value: String, detail: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, color = NexoraPurple, style = MaterialTheme.typography.labelLarge)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun readBattery(context: Context): Int {
    val intent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    return if (level >= 0 && scale > 0) (level * 100) / scale else 0
}

private fun readStorage(): Pair<String, String> {
    val stat = StatFs(Environment.getDataDirectory().path)
    val total = stat.totalBytes
    val free = stat.availableBytes
    val used = total - free
    val usedGb = used / 1_000_000_000.0
    val totalGb = total / 1_000_000_000.0
    val freeGb = free / 1_000_000_000.0
    val percent = if (total > 0) (used * 100 / total).toInt() else 0
    return String.format(java.util.Locale("pt", "BR"), "%.1f GB usados", usedGb) to
        String.format(java.util.Locale("pt", "BR"), "%d%% utilizado • %.1f GB livres de %.1f GB", percent, freeGb, totalGb)
}


@Composable
private fun ApiChatCard(context: Context) {
    val scope = rememberCoroutineScope()
    var apiKeyInput by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(runCatching { ApiKeyVault.read(context) != null }.getOrDefault(false)) }
    var chatInput by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val messages = remember { mutableStateListOf<NexoraChatTurn>() }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("IA do Nexora", fontWeight = FontWeight.SemiBold)
            Text(if (saved) "Chave de API salva com criptografia do Android." else "Adicione uma chave de API para ativar a IA.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = apiKeyInput, onValueChange = { apiKeyInput = it },
                modifier = Modifier.fillMaxWidth(), label = { Text("Chave da API OpenAI") },
                placeholder = { Text("sk-...") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )
            Button(onClick = {
                try {
                    ApiKeyVault.save(context, apiKeyInput.trim())
                    apiKeyInput = ""
                    saved = true
                    status = "Chave salva neste aparelho."
                } catch (error: Exception) { status = error.message ?: "Não foi possível salvar a chave." }
            }, enabled = apiKeyInput.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth()) {
                Text("Salvar chave com segurança")
            }
            OutlinedButton(onClick = {
                ApiKeyVault.clear(context)
                apiKeyInput = ""
                saved = false
                status = "Chave removida deste aparelho."
            }, enabled = saved && !busy, modifier = Modifier.fillMaxWidth()) {
                Text("Apagar chave salva")
            }
            if (messages.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    messages.takeLast(8).forEach { turn ->
                        Text((if (turn.role == "user") "Você: " else "Nexora: ") + turn.text,
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            OutlinedTextField(
                value = chatInput, onValueChange = { chatInput = it },
                modifier = Modifier.fillMaxWidth(), label = { Text("Mensagem para o Nexora") },
                minLines = 2, maxLines = 4
            )
            Button(onClick = {
                val key = runCatching { ApiKeyVault.read(context) }.getOrNull()
                if (key.isNullOrBlank()) {
                    status = "Salve uma chave de API antes de conversar."
                } else {
                    val prompt = chatInput.trim()
                    chatInput = ""
                    messages.add(NexoraChatTurn("user", prompt))
                    val history = messages.toList()
                    busy = true
                    status = "Consultando a IA..."
                    scope.launch {
                        try {
                            val answer = OpenAiClient.reply(context, key, history)
                            messages.add(NexoraChatTurn("assistant", answer))
                            status = "Resposta recebida."
                        } catch (error: Exception) {
                            status = error.message ?: "Falha ao consultar a API."
                        } finally { busy = false }
                    }
                }
            }, enabled = chatInput.isNotBlank() && saved && !busy, modifier = Modifier.fillMaxWidth()) {
                Text(if (busy) "Aguarde..." else "Enviar mensagem")
            }
            if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
            Text("A API pode gerar cobranças. As mensagens são enviadas à OpenAI. A chave fica criptografada no aparelho, mas este modo pessoal ainda não é adequado para distribuição pública.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}
