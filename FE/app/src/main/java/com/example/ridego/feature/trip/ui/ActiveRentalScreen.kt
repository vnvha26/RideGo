package com.example.ridego.feature.trip.ui

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ridego.core.location.PreciseLocation
import com.example.ridego.core.ui.*
import com.example.ridego.core.util.FormatUtils
import com.example.ridego.feature.catalog.data.Station
import com.example.ridego.feature.catalog.ui.VehicleArtwork
import com.example.ridego.feature.catalog.ui.formatDistance
import com.example.ridego.feature.trip.data.Trip
import com.example.ridego.feature.trip.tracking.TripTrack
import kotlinx.coroutines.delay
import org.osmdroid.util.GeoPoint
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
fun ActiveRentalScreen(
    trip: Trip,
    startedAt: Long,
    stations: List<Station> = emptyList(),
    track: TripTrack? = null,
    isCompleting: Boolean = false,
    errorMessage: String? = null,
    onBack: (() -> Unit)? = null,
    onCompleteTrip: (latitude: Double, longitude: Double) -> Unit = { _, _ -> }
) {
    var elapsedSeconds by remember(startedAt) { mutableIntStateOf(secondsSince(startedAt)) }
    var showReturnDialog by remember { mutableStateOf(false) }
    var userLocation by remember { mutableStateOf(PreciseLocation.recent?.takeIf { it.isAccurateEnough() }) }
    var pickedStationId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(startedAt) {
        while (true) {
            elapsedSeconds = secondsSince(startedAt)
            delay(1000L)
        }
    }

    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(trip.id) {
        fun granted(name: String) =
            ContextCompat.checkSelfPermission(context, name) == PackageManager.PERMISSION_GRANTED
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            granted(Manifest.permission.ACCESS_FINE_LOCATION) &&
            !granted(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val traveledPoints = remember(track?.points) {
        track?.points.orEmpty().map { GeoPoint(it.latitude, it.longitude) }
    }

    val liveMinutes = maxOf(1, ceil(elapsedSeconds / 60.0).toInt())
    val estimatedFee = calculateLiveFee(
        durationMinutes = liveMinutes,
        holdFeeVnd = trip.holdFeeVnd,
        ratePerUnitVnd = trip.ratePerUnitVnd,
        unitMinutes = trip.billingUnitMinutes
    )
    val estimatedBattery = trip.pickupBatteryPercent?.let { start ->
        (start - minOf(25, liveMinutes / 5)).coerceAtLeast(5)
    }

    val nearest = userLocation?.let { loc ->
        stations.minByOrNull { loc.distanceTo(it) }?.let { it to loc.distanceTo(it) }
    }
    val canReturn = nearest != null && nearest.second <= trip.returnRadiusMeters
    val pickedStation = stations.firstOrNull { it.id == pickedStationId }
    val shownStation = if (canReturn) nearest?.first else pickedStation ?: nearest?.first

    var panelHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current

    Box(modifier = Modifier.fillMaxSize().background(ScreenBackground)) {
        OsmStationMap(
            stations = stations,
            selectedStationId = shownStation?.id,
            traveledPoints = traveledPoints,
            onMarkerSelected = { station -> pickedStationId = station.id },
            onLiveLocation = { loc ->
                if (loc.isAccurateEnough()) userLocation = loc
            },
            controlsBottomPadding = panelHeight + 14.dp,
            attributionBottomPadding = panelHeight + 6.dp,
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                Surface(shape = CircleShape, color = Color.White, shadowElevation = 6.dp) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Quay lại",
                            tint = ScreenInk
                        )
                    }
                }
            }
            RentalTimerCard(
                elapsedSeconds = elapsedSeconds,
                startedAtIso = trip.startedAt,
                distanceMeters = track?.distanceMeters?.roundToInt(),
                modifier = Modifier.weight(1f)
            )
        }

        ActiveTripPanel(
            trip = trip,
            estimatedFeeVnd = estimatedFee,
            batteryPercent = estimatedBattery,
            returnStation = shownStation,
            returnDistanceMeters = shownStation?.let { station -> userLocation?.distanceTo(station) },
            isNearestStation = shownStation?.id == nearest?.first?.id,
            canReturn = canReturn,
            isCompleting = isCompleting,
            errorMessage = errorMessage,
            onReturnClick = { showReturnDialog = true },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .onSizeChanged { size -> panelHeight = with(density) { size.height.toDp() } }
        )
    }

    val location = userLocation
    if (showReturnDialog && canReturn && location != null) {
        AlertDialog(
            onDismissRequest = { showReturnDialog = false },
            title = { Text("Trả xe tại đây?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Xe ${trip.vehicle.vehicleCode} sẽ được trả tại ${nearest?.first?.name.orEmpty()}. " +
                        "Tạm tính ${FormatUtils.vnd(estimatedFee)}.",
                    color = ScreenMuted,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReturnDialog = false
                        onCompleteTrip(location.latitude, location.longitude)
                    }
                ) {
                    Text("Xác nhận trả xe", color = Color(0xFFC62828), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReturnDialog = false }) {
                    Text("Tiếp tục đi", color = ScreenMuted)
                }
            }
        )
    }
}

private const val MAX_LOCATION_ERROR_METERS = 100f

private fun Location.isAccurateEnough(): Boolean = !hasAccuracy() || accuracy <= MAX_LOCATION_ERROR_METERS

private fun secondsSince(startedAt: Long): Int =
    ((SystemClock.elapsedRealtime() - startedAt) / 1000).toInt().coerceAtLeast(0)

private fun Location.distanceTo(station: Station): Float {
    val result = FloatArray(1)
    Location.distanceBetween(latitude, longitude, station.latitude, station.longitude, result)
    return result[0]
}

private fun calculateLiveFee(
    durationMinutes: Int,
    holdFeeVnd: Long,
    ratePerUnitVnd: Long,
    unitMinutes: Int
): Long {
    val safeUnit = unitMinutes.coerceAtLeast(1)
    val fullBlocks = durationMinutes / safeUnit
    val hasRemainder = durationMinutes % safeUnit > 0
    return if (fullBlocks == 0) {
        holdFeeVnd + ratePerUnitVnd
    } else {
        holdFeeVnd + fullBlocks * ratePerUnitVnd + if (hasRemainder) ratePerUnitVnd else 0L
    }
}

@Composable
private fun RentalTimerCard(
    elapsedSeconds: Int,
    startedAtIso: String,
    distanceMeters: Int?,
    modifier: Modifier = Modifier
) {
    val labelColor = Color(0xFFD5EFEC)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = ScreenTeal,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Đang thuê xe", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "Từ ${FormatUtils.formatTimeDate(startedAtIso)}",
                    color = labelColor,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = FormatUtils.elapsedHhMmSs(elapsedSeconds),
                    color = Color.White,
                    fontSize = 26.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    maxLines = 1
                )
                if (distanceMeters != null) {
                    Text(
                        text = "Đã đi ${formatDistance(distanceMeters)}",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveTripPanel(
    trip: Trip,
    estimatedFeeVnd: Long,
    batteryPercent: Int?,
    returnStation: Station?,
    returnDistanceMeters: Float?,
    isNearestStation: Boolean,
    canReturn: Boolean,
    isCompleting: Boolean,
    errorMessage: String?,
    onReturnClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = Color.White,
        shadowElevation = 16.dp
    ) {
        Column(
            modifier = Modifier
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VehicleArtwork(
                    vehicleType = trip.vehicle.vehicleType,
                    modifier = Modifier.size(56.dp),
                    modelName = trip.vehicle.displayName.substringAfterLast(' ')
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = trip.vehicle.displayName,
                        color = ScreenInk,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(
                            trip.vehicle.vehicleCode,
                            batteryPercent?.let { "Pin ~$it%" }
                        ).joinToString(" · "),
                        color = ScreenMuted,
                        fontSize = 13.sp
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Tạm tính", color = ScreenMuted, fontSize = 12.sp)
                    Text(
                        text = FormatUtils.vnd(estimatedFeeVnd),
                        color = ScreenTeal,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = if (canReturn) Color(0xFFE0F2E1) else ScreenTint
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = if (canReturn) Color(0xFF2E7D32) else ScreenTeal
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                canReturn -> "Bạn đang ở trạm, có thể trả xe"
                                returnDistanceMeters == null -> "Đang xác định vị trí của bạn..."
                                isNearestStation -> "Trạm gần nhất"
                                else -> "Trạm bạn chọn"
                            },
                            color = if (canReturn) Color(0xFF2E7D32) else ScreenMuted,
                            fontSize = 12.sp
                        )
                        Text(
                            text = returnStation?.name ?: "Hãy bật định vị (GPS)",
                            color = ScreenInk,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (returnDistanceMeters != null) {
                        Text(
                            text = formatDistance(ceil(returnDistanceMeters).toInt()),
                            color = if (canReturn) Color(0xFF2E7D32) else ScreenTeal,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(errorMessage, color = Color(0xFFC62828), fontSize = 13.sp)
            }

            ScreenButton(
                text = when {
                    isCompleting -> "Đang kết thúc..."
                    canReturn -> "Kết thúc & trả xe"
                    else -> "Hãy đến gần trạm để trả xe"
                },
                onClick = onReturnClick,
                enabled = canReturn && !isCompleting,
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFFC62828)
            )
        }
    }
}
