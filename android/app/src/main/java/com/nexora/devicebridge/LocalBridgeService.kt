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
                    .apply()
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

    override fun onDestroy() {
        api?.stop()
        api = null
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(KEY_RUNNING, false)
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
        const val PORT = 8765
        const val SOCKET_READ_TIMEOUT = 10_000
    }
}
