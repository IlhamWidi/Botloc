package com.botloc.tracker

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

class LocationForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        serviceScope.launch {
            try {
                fetchAndSendLocation()
            } finally {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
            }
        }

        return START_NOT_STICKY
    }

    private suspend fun fetchAndSendLocation() {
        // 1. Prioritas tinggi (GPS) dengan timeout 25 detik
        // Catatan: Doze mode atau GPS cold start di dalam ruangan dapat memperlambat fix >10 detik.
        var location = requestSingleLocation(
            priority = Priority.PRIORITY_HIGH_ACCURACY,
            timeoutMs = HIGH_ACCURACY_TIMEOUT_MS
        )

        // 2. Fallback ke network-based location jika GPS timeout / null
        if (location == null) {
            Log.w(TAG, "High accuracy timeout/null, fallback ke balanced power accuracy")
            location = requestSingleLocation(
                priority = Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                timeoutMs = BALANCED_TIMEOUT_MS
            )
        }

        val message = if (location != null) {
            val accMeters = location.accuracy.roundToInt()
            "📍 Lokasi: https://maps.google.com/?q=${location.latitude},${location.longitude} (akurasi ~${accMeters}m)"
        } else {
            "Lokasi tidak bisa diambil saat ini (GPS tidak tersedia, coba lagi di area terbuka)."
        }

        TelegramSender.sendMessage(message)
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleLocation(priority: Int, timeoutMs: Long): Location? {
        val fusedClient = LocationServices.getFusedLocationProviderClient(this)
        val cts = CancellationTokenSource()
        return try {
            withTimeoutOrNull(timeoutMs) {
                fusedClient.getCurrentLocation(priority, cts.token).await()
            }.also { result ->
                if (result == null) cts.cancel()
            }
        } catch (e: Exception) {
            cts.cancel()
            Log.e(TAG, "Gagal mengambil lokasi (priority=$priority)", e)
            null
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Lokasi On-Demand",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Muncul sesaat saat mengambil lokasi GPS"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Botloc")
            .setContentText("Mengambil lokasi...")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "LocationFgService"
        private const val CHANNEL_ID = "botloc_location_channel"
        private const val NOTIFICATION_ID = 1001
        private const val HIGH_ACCURACY_TIMEOUT_MS = 25_000L
        private const val BALANCED_TIMEOUT_MS = 10_000L
    }
}
