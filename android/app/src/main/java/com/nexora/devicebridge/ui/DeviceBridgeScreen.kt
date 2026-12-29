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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.nexora.devicebridge.LocalApiServer
import com.nexora.devicebridge.LocalBridgeService
import com.nexora.devicebridge.ui.theme.NexoraPurple
import kotlinx.coroutines.delay

@Composable
fun DeviceBridgeScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var battery by remember { mutableIntStateOf(readBattery(context)) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var serverRunning by remember { mutableStateOf(isServerRunning(context)) }
    var serverError by remember { mutableStateOf("") }
    var ipAddress by remember { mutableStateOf(LocalApiServer.localIpv4Address()) }
    var pairingToken by remember { mutableStateOf(readPairingToken(context)) }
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
                ipAddress = LocalApiServer.localIpv4Address()
            }
            serverRunning = runningNow
            pairingToken = readPairingToken(context)
            serverError = context.getSharedPreferences(LocalBridgeService.PREFS, Context.MODE_PRIVATE)
                .getString(LocalBridgeService.KEY_ERROR, "") ?: ""
            delay(1500)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(22.dp),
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
                Text("Servidor Wi-Fi local", fontWeight = FontWeight.SemiBold)
                Text(
                    if (serverRunning) "Servidor ativo" else "Servidor desligado",
                    color = if (serverRunning) NexoraPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
                if (serverRunning) {
                    Text("Endereço: http://${ipAddress ?: "IP indisponível"}:${LocalBridgeService.PORT}")
                    Text("Chave de acesso: $pairingToken", style = MaterialTheme.typography.bodySmall)
                    Text("Endpoint: /v1/device", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("Inicie o servidor para permitir acesso de dispositivos na mesma rede Wi-Fi.",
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

        Text(
            "Acesso limitado à rede local • Inicialização manual • Versão 0.2.0",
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

private fun readPairingToken(context: Context): String =
    context.getSharedPreferences(LocalBridgeService.PREFS, Context.MODE_PRIVATE)
        .getString(LocalBridgeService.KEY_TOKEN, "Será criado ao iniciar")
        ?: "Será criado ao iniciar"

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
