package com.noorzzz.nhspectrum.app

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.noorzzz.nhspectrum.MainActivity
import com.noorzzz.nhspectrum.R
import com.noorzzz.nhspectrum.data.models.ScanSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

/** Foreground UI companion. There is no background scanner or service. */
internal class MonitorNotification(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val channelId = "scan_totals"
    private val id = 7007
    fun clear() { manager?.cancel(id) }

    suspend fun display(snapshot: StateFlow<ScanSnapshot>) {
        val notifications = manager ?: return
        val channel = NotificationChannel(channelId, "RF monitor", NotificationManager.IMPORTANCE_LOW).apply {
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        notifications.createNotificationChannel(channel)
        val open = PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        var previous = ""
        var age = 0
        try {
            while (true) {
                if ((Build.VERSION.SDK_INT < 33 ||
                        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
                    notifications.areNotificationsEnabled()) {
                    val counts = snapshot.value.run {
                        "Wi-Fi ${wifi.size}  ·  BLE ${ble.size}  ·  Serving ${cell.count { it.registered && !it.signalOnly }}  ·  ID ${drones.size}"
                    }
                    if (counts != previous || age >= 12) {
                        val notification = Notification.Builder(context, channelId)
                            .setSmallIcon(R.drawable.ic_monitor)
                            .setContentTitle("NHSpectrum · RF monitor")
                            .setContentText(counts)
                            .setVisibility(Notification.VISIBILITY_PRIVATE)
                            .setContentIntent(open).setOnlyAlertOnce(true).setShowWhen(false)
                            .setOngoing(true).setTimeoutAfter(30_000L).build()
                        try {
                            notifications.notify(id, notification)
                        } catch (_: SecurityException) {
                            return
                        }
                        previous = counts
                        age = 0
                    }
                }
                delay(1000)
                age++
            }
        } finally {
            clear()
        }
    }
}
