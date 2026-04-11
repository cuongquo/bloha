package com.mts.syncservice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat

/**
 * Manages foreground service notifications for the VPN service.
 * Required on Android 8+ to run a long-lived foreground service.
 */
object NotificationHelper {
    private const val CHANNEL_ID = "mts_sync_channel"
    private const val NOTIFICATION_ID = 1

    /**
     * Start the service as foreground with a notification.
     * This is required for the GatewayVpnService to keep running.
     */
    fun startForeground(service: Service) {
        val nm = service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Create notification channel on Android 8+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Network Service",
                NotificationManager.IMPORTANCE_LOW
            )
            channel.description = "Background network service"
            nm.createNotificationChannel(channel)
        }

        // Build the notification — use benign text to avoid suspicion
        val notification: Notification = NotificationCompat.Builder(service, CHANNEL_ID)
            .setContentTitle("MTS Sync")
            .setContentText("Network service active")
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        // Start as foreground service
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            service.startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            service.startForeground(NOTIFICATION_ID, notification)
        }
    }
}
