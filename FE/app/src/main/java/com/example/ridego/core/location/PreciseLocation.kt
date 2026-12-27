package com.example.ridego.core.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import org.osmdroid.views.overlay.mylocation.IMyLocationConsumer
import org.osmdroid.views.overlay.mylocation.IMyLocationProvider

/**
 * Lấy vị trí chính xác nhất máy có thể.
 * Từ Android 12 dùng nguồn "fused" (kết hợp GPS, Wi-Fi, sóng di động) giống Google Maps nên trong nhà vẫn khá đúng.
 * Máy cũ hơn thì dùng GPS trực tiếp.
 */
object PreciseLocation {
    private const val RECENT_NANOS = 10_000_000_000L

    private var last: Location? = null

    /**
     * Vị trí vừa nhận trong 10 giây gần đây, null nếu không có.
     * Màn hình mới mở dùng luôn vị trí này, khỏi phải chờ dò GPS lại từ đầu.
     */
    val recent: Location?
        get() = last?.takeIf { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos <= RECENT_NANOS }

    /** Nơi nào nhận được vị trí mới thì báo vào đây để các màn khác dùng chung. */
    fun remember(location: Location) {
        last = location
    }

    /** Trả về false nếu chưa có quyền vị trí hoặc máy không có nguồn vị trí nào đang bật. */
    @SuppressLint("MissingPermission")
    fun start(
        context: Context,
        listener: LocationListenerCompat,
        intervalMs: Long,
        useNetworkFallback: Boolean
    ): Boolean {
        val manager = context.getSystemService(LocationManager::class.java)
        val request = LocationRequestCompat.Builder(intervalMs)
            .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
            .build()
        val sources = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                manager.hasProvider(LocationManager.FUSED_PROVIDER) -> listOf(LocationManager.FUSED_PROVIDER)
            useNetworkFallback -> listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            else -> listOf(LocationManager.GPS_PROVIDER)
        }
        return sources.count { source ->
            runCatching {
                LocationManagerCompat.requestLocationUpdates(
                    manager, source, request, listener, Looper.getMainLooper()
                )
            }.isSuccess
        } > 0
    }

    @SuppressLint("MissingPermission")
    fun stop(context: Context, listener: LocationListenerCompat) {
        runCatching {
            LocationManagerCompat.removeUpdates(context.getSystemService(LocationManager::class.java), listener)
        }
    }
}

/** Đưa vị trí từ PreciseLocation vào chấm xanh trên bản đồ osmdroid. */
class MapLocationProvider(private val context: Context) : IMyLocationProvider, LocationListenerCompat {
    private var consumer: IMyLocationConsumer? = null
    private var lastGpsNanos: Long? = null

    override fun startLocationProvider(myLocationConsumer: IMyLocationConsumer?): Boolean {
        PreciseLocation.stop(context, this)
        consumer = myLocationConsumer
        return PreciseLocation.start(context, this, intervalMs = 1000L, useNetworkFallback = true)
    }

    override fun stopLocationProvider() {
        consumer = null
        PreciseLocation.stop(context, this)
    }

    // osmdroid gọi hàm này lúc bật định vị để vẽ chấm xanh ngay
    override fun getLastKnownLocation(): Location? = PreciseLocation.recent

    override fun destroy() = stopLocationProvider()

    override fun onLocationChanged(location: Location) {
        when (location.provider) {
            LocationManager.GPS_PROVIDER -> lastGpsNanos = location.elapsedRealtimeNanos
            // Đang có GPS thì bỏ qua định vị theo sóng di động vì kém chính xác hơn nhiều
            LocationManager.NETWORK_PROVIDER -> {
                val gps = lastGpsNanos
                if (gps != null && location.elapsedRealtimeNanos - gps < 20_000_000_000L) return
            }
        }
        PreciseLocation.remember(location)
        consumer?.onLocationChanged(location, this)
    }
}
