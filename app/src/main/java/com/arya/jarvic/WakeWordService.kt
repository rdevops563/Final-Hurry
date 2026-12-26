package com.arya.jarvic

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

class WakeWordService : Service() {
    companion object {
        const val ACTION_START = "com.arya.jarvic.WAKE_START"
        const val ACTION_STOP = "com.arya.jarvic.WAKE_STOP"
        private const val CHANNEL = "hurry_wake"
        private const val NOTIFICATION_ID = 7401
    }

    private var engine: WakeWordEngine? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "HURRY voice activation", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { stopListening(); stopSelf(); return START_NOT_STICKY }
            ACTION_START, null -> startListening()
        }
        return START_STICKY
    }

    private fun startListening() {
        val launch = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("hurry_verify_voice", true)
        }
        val pending = PendingIntent.getActivity(
            this, 7402, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("HURRY is listening")
            .setContentText("Say “HURRY” to activate. Tap to verify your voice and speak.")
            .setContentIntent(pending)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (engine == null) {
            engine = WakeWordEngine(assets).also { wake ->
                wake.onWake = {
                    engine = null
                    val activated = NotificationCompat.Builder(this, CHANNEL)
                        .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                        .setContentTitle("HURRY activated")
                        .setContentText("Tap to verify your voice and open HURRY.")
                        .setContentIntent(pending)
                        .setAutoCancel(true)
                        .build()
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, activated)
                }
                wake.start()
            }
        }
    }

    private fun stopListening() {
        engine?.stop()
        engine = null
        stopForeground(true)
    }

    override fun onDestroy() {
        stopListening()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
