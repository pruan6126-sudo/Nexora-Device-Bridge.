package com.nexora.devicebridge

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

class LocalBridgeService : Service() {
    private var api: LocalApiServer? = null
    @Volatile private var tunnelContext: Long = 0L
    @Volatile private var tunnelStarting = false
    @Volatile private var stopping = false

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Servidor MCP Nexora", NotificationManager.IMPORTANCE_LOW)
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("Nexora Device Bridge ativo")
            .setContentText("API MCP protegida ativa no próprio aparelho")
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (api == null) {
            try {
                api = LocalApiServer(applicationContext).also {
                    it.start(SOCKET_READ_TIMEOUT, false)
                }
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putBoolean(KEY_RUNNING, true)
                    .putString(KEY_ERROR, "")
                    .putString(KEY_TUNNEL_STATUS, "connecting")
                    .putString(KEY_TUNNEL_URL, "")
                    .apply()
                startPublicTunnel()
            } catch (error: Exception) {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putBoolean(KEY_RUNNING, false)
                    .putString(KEY_ERROR, error.message ?: "Falha ao iniciar o servidor")
                    .apply()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startPublicTunnel() {
        if (tunnelStarting || tunnelContext != 0L) return
        tunnelStarting = true
        stopping = false

        Thread {
            var contextHandle = 0L
            try {
                contextHandle = CloudflareTunnel.start(PORT)
                if (contextHandle == 0L) {
                    throw IllegalStateException("O cliente Cloudflare não conseguiu iniciar o túnel.")
                }
                val publicUrl = CloudflareTunnel.url(contextHandle)
                    ?: throw IllegalStateException("O túnel iniciou, mas não retornou um endereço público.")

                if (stopping) {
                    CloudflareTunnel.stop(contextHandle)
                    return@Thread
                }

                tunnelContext = contextHandle
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString(KEY_TUNNEL_URL, publicUrl)
                    .putString(KEY_TUNNEL_STATUS, "connected")
                    .putString(KEY_ERROR, "")
                    .apply()
                updateNotification("MCP disponível em HTTPS")
            } catch (error: Throwable) {
                if (contextHandle != 0L) {
                    try { CloudflareTunnel.stop(contextHandle) } catch (_: Throwable) {}
                }
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString(KEY_TUNNEL_URL, "")
                    .putString(KEY_TUNNEL_STATUS, "error")
                    .putString(KEY_ERROR, error.message ?: "Falha ao iniciar o túnel externo")
                    .apply()
                updateNotification("Túnel externo indisponível")
            } finally {
                tunnelStarting = false
            }
        }.start()
    }

    private fun updateNotification(message: String) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("Nexora Device Bridge ativo")
            .setContentText(message)
            .setOngoing(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        stopping = true
        val activeTunnel = tunnelContext
        tunnelContext = 0L
        if (activeTunnel != 0L) {
            Thread {
                try { CloudflareTunnel.stop(activeTunnel) } catch (_: Throwable) {}
            }.start()
        }
        api?.stop()
        api = null
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(KEY_RUNNING, false)
            .putString(KEY_TUNNEL_URL, "")
            .putString(KEY_TUNNEL_STATUS, "stopped")
            .apply()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "nexora_local_bridge"
        const val NOTIFICATION_ID = 42
        const val PREFS = "nexora_bridge"
        const val KEY_RUNNING = "server_running"
        const val KEY_ERROR = "server_error"
        const val KEY_TOKEN = "pairing_token"
        const val KEY_PAIR_CODE = "pairing_code"
        const val KEY_PAIR_EXPIRY = "pairing_code_expiry"
        const val KEY_TUNNEL_URL = "public_tunnel_url"
        const val KEY_TUNNEL_STATUS = "public_tunnel_status"
        const val PORT = 8765
        const val SOCKET_READ_TIMEOUT = 10_000
    }
}
