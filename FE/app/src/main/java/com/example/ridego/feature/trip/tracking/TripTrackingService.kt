package com.example.ridego.feature.trip.tracking

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.IBinder
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import com.example.ridego.R
import com.example.ridego.core.location.PreciseLocation
import com.example.ridego.core.util.FormatUtils
import com.example.ridego.feature.catalog.ui.formatDistance
import com.example.ridego.feature.trip.data.Trip
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Dịch vụ chạy nền trong lúc thuê xe: nhận GPS cả khi khách tắt màn hình hoặc mở app khác.
 * Android bắt buộc hiện thông báo cố định khi app dùng vị trí ở chế độ nền.
 * Tự dừng khi TripTracker.clear() được gọi (trả xe xong).
 */
class TripTrackingService : Service(), LocationListenerCompat {
    private val scope = MainScope()
    private var isTracking = false
    private var vehicleName = ""
    private var startedAtMillis = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        vehicleName = intent?.getStringExtra(EXTRA_VEHICLE).orEmpty()
        startedAtMillis = intent?.getLongExtra(EXTRA_STARTED_AT, 0L) ?: 0L

        // Bị từ chối nếu khách vừa tắt quyền vị trí; khi đó chỉ không đếm km, vẫn thuê và trả xe bình thường
        val inForeground = runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(TripTracker.track.value),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        }.isSuccess
        if (!inForeground) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!isTracking) {
            isTracking = true
            // Không dùng định vị theo sóng di động vì lệch cả trăm mét, cộng vào sẽ sai km
            PreciseLocation.start(this, this, UPDATE_INTERVAL_MS, useNetworkFallback = false)
            scope.launch {
                TripTracker.track.collect { track ->
                    if (track == null) {
                        stopSelf()
                    } else {
                        getSystemService(NotificationManager::class.java)
                            .notify(NOTIFICATION_ID, buildNotification(track))
                    }
                }
            }
        }
        // Nếu bị hệ thống tắt thì không tự bật lại (Android cấm lấy vị trí khi app không mở);
        // lần sau khách mở app, RideGoApp sẽ bật lại và ghi tiếp
        return START_NOT_STICKY
    }

    override fun onLocationChanged(location: Location) {
        PreciseLocation.remember(location)
        val accuracy = if (location.hasAccuracy()) location.accuracy else 0f
        TripTracker.onLocation(
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = accuracy,
            fixNanos = location.elapsedRealtimeNanos
        )
    }

    override fun onDestroy() {
        PreciseLocation.stop(this, this)
        scope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(track: TripTrack?): Notification {
        val channel = NotificationChannelCompat
            .Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName("Chuyến đi đang diễn ra")
            .build()
        NotificationManagerCompat.from(this).createNotificationChannel(channel)

        // Chạm thông báo để quay lại app đang mở
        val openApp = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.settings_location)
            .setColor(0xFF00796B.toInt())
            .setContentTitle("Đang thuê $vehicleName")
            .setContentText("Đã đi ${formatDistance((track?.distanceMeters ?: 0.0).roundToInt())}")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(startedAtMillis > 0)
            .setWhen(startedAtMillis)
            .setUsesChronometer(startedAtMillis > 0)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "ongoing_trip"
        private const val NOTIFICATION_ID = 1
        private const val UPDATE_INTERVAL_MS = 2000L
        private const val EXTRA_VEHICLE = "vehicle"
        private const val EXTRA_STARTED_AT = "startedAt"

        /** Gọi khi app đang mở. Gọi nhiều lần cho cùng một chuyến không sao. */
        fun start(context: Context, trip: Trip) {
            val permission = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
            if (permission != PackageManager.PERMISSION_GRANTED) return

            TripTracker.start(trip.id)
            val intent = Intent(context, TripTrackingService::class.java)
                .putExtra(EXTRA_VEHICLE, trip.vehicle.displayName)
                .putExtra(EXTRA_STARTED_AT, FormatUtils.isoToMillis(trip.startedAt) ?: 0L)
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, TripTrackingService::class.java))
        }
    }
}
