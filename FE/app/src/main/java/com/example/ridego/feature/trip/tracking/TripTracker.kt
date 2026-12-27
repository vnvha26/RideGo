package com.example.ridego.feature.trip.tracking

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class RoutePoint(val latitude: Double, val longitude: Double)

data class TripTrack(
    val tripId: String,
    val distanceMeters: Double = 0.0,
    val points: List<RoutePoint> = emptyList()
)

object TripTracker {
    private const val FILE_NAME = "trip_track.txt"

    private const val MAX_ERROR_METERS = 30f

    private const val MIN_STEP_METERS = 10.0

    private const val MAX_SPEED_MPS = 25.0

    private const val JUMPS_TO_ACCEPT = 5

    private const val MAX_UPLOAD_POINTS = 500

    private val _track = MutableStateFlow<TripTrack?>(null)
    val track: StateFlow<TripTrack?> = _track

    private var file: File? = null
    private var lastFixNanos: Long? = null
    private var jumpCount = 0

    fun init(filesDir: File) {
        file = File(filesDir, FILE_NAME)
    }

    fun start(tripId: String) {
        if (_track.value?.tripId == tripId) return
        lastFixNanos = null
        jumpCount = 0
        _track.value = readSaved(tripId) ?: TripTrack(tripId).also { rewriteFile(it) }
    }

    fun clear() {
        _track.value = null
        runCatching { file?.delete() }
    }

    fun onLocation(latitude: Double, longitude: Double, accuracyMeters: Float, fixNanos: Long) {
        val current = _track.value ?: return
        if (accuracyMeters > MAX_ERROR_METERS) return

        val point = RoutePoint(latitude, longitude)
        val last = current.points.lastOrNull()
        if (last == null) {
            lastFixNanos = fixNanos
            addPoint(current, point, 0.0)
            return
        }

        val moved = metersBetween(last, point)
        val seconds = lastFixNanos?.let { ((fixNanos - it) / 1e9).coerceAtLeast(0.1) }
        if (moved >= MIN_STEP_METERS && seconds != null && moved / seconds > MAX_SPEED_MPS) {
            jumpCount++
            if (jumpCount < JUMPS_TO_ACCEPT) return
            jumpCount = 0
            lastFixNanos = fixNanos
            if (current.distanceMeters < 100) {
                val restarted = TripTrack(current.tripId, points = listOf(point))
                _track.value = restarted
                rewriteFile(restarted)
            } else {
                addPoint(current, point, 0.0)
            }
            return
        }

        jumpCount = 0
        lastFixNanos = fixNanos
        if (moved >= maxOf(MIN_STEP_METERS, accuracyMeters.toDouble())) {
            addPoint(current, point, moved)
        }
    }

    private fun addPoint(current: TripTrack, point: RoutePoint, moved: Double) {
        val updated = current.copy(
            distanceMeters = current.distanceMeters + moved,
            points = current.points + point
        )
        _track.value = updated
        runCatching { file?.appendText(lineOf(point, updated.distanceMeters)) }
    }

    private fun lineOf(point: RoutePoint, total: Double) = "${point.latitude},${point.longitude},$total\n"

    private fun rewriteFile(track: TripTrack) {
        runCatching {
            file?.writeText(
                "${track.tripId}\n" + track.points.joinToString("") { lineOf(it, track.distanceMeters) }
            )
        }
    }

    private fun readSaved(tripId: String): TripTrack? = runCatching {
        val lines = file?.takeIf { it.exists() }?.readLines().orEmpty()
        if (lines.firstOrNull() != tripId) return null
        val rows = lines.drop(1).mapNotNull { line ->
            line.split(',').mapNotNull { it.toDoubleOrNull() }.takeIf { it.size == 3 }
        }
        TripTrack(
            tripId = tripId,
            distanceMeters = rows.lastOrNull()?.get(2) ?: 0.0,
            points = rows.map { RoutePoint(it[0], it[1]) }
        )
    }.getOrNull()

    fun routeForUpload(track: TripTrack): List<List<Double>> {
        val points = track.points
        val picked = if (points.size <= MAX_UPLOAD_POINTS) {
            points
        } else {
            val step = (points.size - 1).toDouble() / (MAX_UPLOAD_POINTS - 1)
            List(MAX_UPLOAD_POINTS) { i -> points[(i * step).roundToInt()] }
        }
        return picked.map { listOf(round5(it.latitude), round5(it.longitude)) }
    }

    private fun round5(value: Double) = Math.round(value * 100_000) / 100_000.0

    private fun metersBetween(a: RoutePoint, b: RoutePoint): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLat = lat2 - lat1
        val dLng = Math.toRadians(b.longitude - a.longitude)
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLng / 2).pow(2)
        return 2 * 6_371_000 * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }
}
