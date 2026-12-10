package com.fabricioarce.cronos

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

private const val CHANNEL = "timer"
private const val NOTIFICATION_ID = 1

internal fun hasTimerNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

fun updateTimerNotification(context: Context, document: Backup) {
    val manager = context.getSystemService(NotificationManager::class.java)
    val running = document.sessions.filter { it.endTime == null }
    if (!document.preferences.notification || running.isEmpty()) {
        manager.cancel(NOTIFICATION_ID)
        return
    }
    if (!hasTimerNotificationPermission(context)) return
    manager.createNotificationChannel(NotificationChannel(CHANNEL, "Cronómetros activos", NotificationManager.IMPORTANCE_LOW))
    val lead = running.minBy { it.startTime }
    val caption = if (running.size == 1) document.activities.firstOrNull { it.id == lead.activityId }?.name
        ?: "Actividad en curso" else "${running.size} actividades en curso"
    val launch = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
    manager.notify(NOTIFICATION_ID, Notification.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_cronos)
        .setContentTitle(caption)
        .setContentText("Toca para abrir Cronos")
        .setWhen(lead.startTime)
        .setUsesChronometer(true)
        .setOnlyAlertOnce(true)
        .setOngoing(true)
        .setContentIntent(launch)
        .build())
}
