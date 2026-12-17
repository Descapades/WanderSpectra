package com.wanderspectra.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object ElopementNotifier {
    private const val CHANNEL_ID = "elopement"
    private const val NOTIFICATION_ID = 1001

    private fun hasNotificationPermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val channel = NotificationChannel(
                CHANNEL_ID, "Elopement alerts", NotificationManager.IMPORTANCE_HIGH
            )

            manager.createNotificationChannel(channel)
        }
    }

    fun show(context: Context, childName: String) {
        if (!hasNotificationPermission(context)) return

        createNotificationChannel(context)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle("Child is missing")
            .setContentText("$childName entered Elopement Mode")
            .setPriority(NotificationCompat.PRIORITY_HIGH).build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    fun showFoundSafe(context: Context, childName: String) {
        val manager = NotificationManagerCompat.from(context)

        manager.cancel(NOTIFICATION_ID)

        if (!hasNotificationPermission(context)) return

        createNotificationChannel(context)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Child Found Safe")
            .setContentText("$childName has been found safe.")
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setOngoing(false)
            .build()

        manager.notify(NOTIFICATION_ID, notification)
    }
}