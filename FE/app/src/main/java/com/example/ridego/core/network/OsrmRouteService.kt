package com.example.ridego.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.osmdroid.util.GeoPoint
import java.util.concurrent.TimeUnit
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class WalkingRoute(
    val points: List<GeoPoint>,
    val distanceMeters: Int,
    val durationSeconds: Int,
    val isFallback: Boolean = false
)

object OsrmRouteService {
    // Tốc độ đi bộ trung bình trong phố (4.5 km/h = 1.25 m/s = 75 m/phút).
    // Server demo công cộng của OSRM chỉ chạy profile ô tô nên trả về duration quá nhỏ,
    // vì vậy tự tính thời gian đi bộ từ quãng đường thực tế theo đường phố.
    private const val WALKING_SPEED_MPS = 1.25

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    /**
     * Gọi OSRM public API lấy tuyến đi bộ thực tế theo đường phố.
     * Nếu mạng lỗi hoặc khoảng cách quá xa (> 50 km), tự động fallback về đường thẳng nét đứt.
     */
    suspend fun fetchWalkingRoute(
        from: GeoPoint,
        to: GeoPoint
    ): WalkingRoute = withContext(Dispatchers.IO) {
        val straightMeters = haversineMeters(from, to)
        if (straightMeters > 50_000) {
            return@withContext fallbackRoute(from, to, straightMeters)
        }

        val url = "https://router.project-osrm.org/route/v1/foot/" +
            "${from.longitude},${from.latitude};${to.longitude},${to.latitude}" +
            "?overview=full&geometries=geojson"

        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "RideGoHustApp/1.0")
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string()
                if (!response.isSuccessful || body.isNullOrBlank()) {
                    return@withContext fallbackRoute(from, to, straightMeters)
                }

                val root = JSONObject(body)
                if (root.optString("code") != "Ok") {
                    return@withContext fallbackRoute(from, to, straightMeters)
                }

                val routes = root.optJSONArray("routes")
                if (routes == null || routes.length() == 0) {
                    return@withContext fallbackRoute(from, to, straightMeters)
                }

                val firstRoute = routes.getJSONObject(0)
                val distance = firstRoute.optDouble("distance", straightMeters.toDouble()).roundToInt()
                val duration = (distance / WALKING_SPEED_MPS).roundToInt().coerceAtLeast(60)
                val coordinates = firstRoute
                    .getJSONObject("geometry")
                    .getJSONArray("coordinates")

                val points = ArrayList<GeoPoint>(coordinates.length())
                for (i in 0 until coordinates.length()) {
                    val pair = coordinates.getJSONArray(i)
                    val lng = pair.getDouble(0)
                    val lat = pair.getDouble(1)
                    points.add(GeoPoint(lat, lng))
                }

                if (points.size < 2) {
                    return@withContext fallbackRoute(from, to, straightMeters)
                }

                WalkingRoute(
                    points = points,
                    distanceMeters = distance,
                    durationSeconds = duration,
                    isFallback = false
                )
            }
        } catch (_: Exception) {
            fallbackRoute(from, to, straightMeters)
        }
    }

    /**
     * Khoảng cách theo đường phố từ một điểm tới nhiều điểm, chỉ tốn một lần gọi.
     * Phần tử null là không tính được; lỗi mạng thì trả về danh sách rỗng.
     */
    suspend fun fetchRoadDistances(from: GeoPoint, to: List<GeoPoint>): List<Int?> = withContext(Dispatchers.IO) {
        if (to.isEmpty()) return@withContext emptyList()
        val coordinates = (listOf(from) + to).joinToString(";") { "${it.longitude},${it.latitude}" }
        val request = Request.Builder()
            .url("https://router.project-osrm.org/table/v1/driving/$coordinates?sources=0&annotations=distance")
            .header("User-Agent", "RideGoHustApp/1.0")
            .build()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string()
                if (!response.isSuccessful || body.isNullOrBlank()) return@withContext emptyList()
                // distances[0] là khoảng cách từ điểm đầu tới từng điểm, phần tử 0 là chính nó
                val row = JSONObject(body).getJSONArray("distances").getJSONArray(0)
                List(to.size) { i -> if (row.isNull(i + 1)) null else row.getDouble(i + 1).roundToInt() }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun fallbackRoute(from: GeoPoint, to: GeoPoint, meters: Int): WalkingRoute {
        val estimatedSeconds = (meters / WALKING_SPEED_MPS).roundToInt().coerceAtLeast(60)
        return WalkingRoute(
            points = listOf(from, to),
            distanceMeters = meters,
            durationSeconds = estimatedSeconds,
            isFallback = true
        )
    }

    private fun haversineMeters(a: GeoPoint, b: GeoPoint): Int {
        val earthRadius = 6_371_000.0
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLng = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLng / 2) * sin(dLng / 2)
        return (2 * earthRadius * atan2(sqrt(h), sqrt(1 - h))).roundToInt()
    }
}
