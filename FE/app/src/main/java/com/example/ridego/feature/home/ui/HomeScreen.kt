package com.example.ridego.feature.home.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridego.R
import com.example.ridego.core.ui.*
import com.example.ridego.feature.catalog.data.Station
import com.example.ridego.feature.catalog.data.Vehicle
import com.example.ridego.feature.catalog.ui.VEHICLE_TYPES
import com.example.ridego.feature.catalog.ui.VehicleArtwork
import com.example.ridego.feature.catalog.ui.formatDistance
import com.example.ridego.feature.catalog.ui.formatVnd
import com.example.ridego.feature.catalog.ui.vehicleImageRes
import com.example.ridego.feature.catalog.ui.vehicleTypeLabel
import com.example.ridego.feature.reservation.data.Reservation
import com.example.ridego.feature.trip.data.Trip
import java.util.Calendar

private const val HOME_TITLE = "Trang chủ"
private const val MAX_NEAREST_STATIONS = 6
private const val MAX_SUGGESTIONS = 4

private val HomeHeroColor = Color(0xFF00695C)
private val ScreenPadding = Modifier.padding(horizontal = 16.dp)

@Composable
fun HomeScreen(
    userName: String = "Nguyễn Văn An",
    vehicles: List<Vehicle> = emptyList(),
    stations: List<Station> = emptyList(),
    isLoadingVehicles: Boolean = false,
    activeReservation: Reservation? = null,
    ongoingTrip: Trip? = null,
    onOpenOngoingTrip: () -> Unit = {},
    onOpenActiveReservation: () -> Unit = {},
    onVehicleClick: (Vehicle) -> Unit = { logScreenClick(HOME_TITLE, it.displayName) },
    onStationClick: (Station) -> Unit = { logScreenClick(HOME_TITLE, it.name) },
    onViewVehicles: (vehicleType: String?) -> Unit = { logScreenClick(HOME_TITLE, "Xem xe $it") },
    onScanQrClick: () -> Unit = { logScreenClick(HOME_TITLE, "Quét QR để thuê xe") },
    onSelectTab: (String) -> Unit = { logScreenClick(HOME_TITLE, it) }
) {
    val nearestStations = remember(stations) {
        stations.sortedBy { it.distanceMeters ?: Int.MAX_VALUE }.take(MAX_NEAREST_STATIONS)
    }
    val suggestions = remember(vehicles, stations) {
        vehicles.sortedByNearestStation(stations).distinctBy { it.displayName }.take(MAX_SUGGESTIONS)
    }

    Scaffold(
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            Box(
                Modifier
                    .background(ScreenTint)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
            ) {
                RideBottomBar(selected = HOME_TITLE, onSelectTab = onSelectTab)
            }
        }
    ) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets),
            contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { HomeGreeting(userName = userName) }

            if (ongoingTrip != null) {
                item {
                    ActiveStatusBanner(
                        title = "Đang trong chuyến đi · ${ongoingTrip.vehicle.vehicleCode}",
                        subtitle = "${ongoingTrip.vehicle.displayName} · Bấm để xem đồng hồ & trả xe",
                        containerColor = Color(0xFF004D40),
                        onClick = onOpenOngoingTrip
                    )
                }
            } else if (activeReservation != null) {
                item {
                    ActiveStatusBanner(
                        title = "Đang giữ xe · ${activeReservation.vehicle.vehicleCode}",
                        subtitle = "${activeReservation.station.name} · Bấm để xem mã & quét QR",
                        containerColor = Color(0xFFEF6C00),
                        onClick = onOpenActiveReservation
                    )
                }
            }

            item { ScanHeroCard(onClick = onScanQrClick) }

            item { SectionHeader("Chọn loại xe") }
            item {
                Row(
                    modifier = ScreenPadding.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VEHICLE_TYPES.forEach { type ->
                        VehicleTypeTile(
                            vehicleType = type,
                            minPriceVnd = vehicles.filter { it.vehicleType == type }.minOfOrNull { it.ratePerUnitVnd },
                            isLoading = isLoadingVehicles,
                            onClick = { onViewVehicles(type) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (nearestStations.isNotEmpty()) {
                item { SectionHeader("Trạm gần bạn", "Xem bản đồ") { onSelectTab("Trạm") } }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(nearestStations, key = { it.id }) { station ->
                            NearbyStationCard(station = station, onClick = { onStationClick(station) })
                        }
                    }
                }
            }

            item { SectionHeader("Gợi ý cho bạn", "Xem tất cả") { onViewVehicles(null) } }
            when {
                suggestions.isNotEmpty() -> items(suggestions, key = { it.id }) { vehicle ->
                    SuggestedVehicleCard(vehicle = vehicle, onClick = { onVehicleClick(vehicle) })
                }
                isLoadingVehicles -> item {
                    Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ScreenTeal)
                    }
                }
                else -> item {
                    Text(
                        text = "Hiện chưa có xe sẵn sàng",
                        color = ScreenMuted,
                        fontSize = 14.sp,
                        modifier = ScreenPadding.padding(vertical = 12.dp)
                    )
                }
            }
        }
    }
}

internal fun List<Vehicle>.sortedByNearestStation(stations: List<Station>): List<Vehicle> {
    val distanceByStation = stations.associate { it.id to (it.distanceMeters ?: Int.MAX_VALUE) }
    return sortedBy { distanceByStation[it.station.id] ?: Int.MAX_VALUE }
}

private fun Modifier.softShadow(shape: Shape, elevation: Dp = 6.dp): Modifier = shadow(
    elevation = elevation,
    shape = shape,
    ambientColor = Color(0xFF004D40),
    spotColor = Color(0xFF004D40)
)

@Composable
private fun HomeCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.softShadow(shape),
        shape = shape,
        color = Color.White,
        content = content
    )
}

@Composable
private fun SectionHeader(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(
        modifier = ScreenPadding.fillMaxWidth().height(36.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = ScreenInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        if (action != null) {
            TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text(action, color = ScreenTeal, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun HomeGreeting(userName: String) {
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 4..10 -> "Chào buổi sáng,"
            in 11..12 -> "Chào buổi trưa,"
            in 13..17 -> "Chào buổi chiều,"
            else -> "Chào buổi tối,"
        }
    }
    val initial = userName.trim().substringAfterLast(' ').take(1).uppercase()

    Row(
        modifier = ScreenPadding.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(44.dp).background(Color(0xFFB2DFDB), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(initial, color = Color(0xFF004D40), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(greeting, color = ScreenMuted, fontSize = 13.sp)
            Text(
                text = userName,
                color = ScreenInk,
                fontSize = 20.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = { logScreenClick(HOME_TITLE, "Thông báo") }) {
            Icon(Icons.Outlined.Notifications, contentDescription = "Thông báo", tint = ScreenInk)
        }
    }
}

@Composable
private fun ActiveStatusBanner(
    title: String,
    subtitle: String,
    containerColor: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        onClick = onClick,
        modifier = ScreenPadding.fillMaxWidth().softShadow(shape),
        shape = shape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = Color.White.copy(alpha = 0.88f), fontSize = 12.sp)
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = Color.White
            )
        }
    }
}

@Composable
private fun ScanHeroCard(onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        onClick = onClick,
        modifier = ScreenPadding.fillMaxWidth().softShadow(shape, elevation = 10.dp),
        shape = shape,
        color = HomeHeroColor
    ) {
        Row(
            modifier = Modifier.padding(start = 18.dp, end = 10.dp, top = 18.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Sẵn sàng lên đường?",
                    color = Color.White,
                    fontSize = 18.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Quét mã trên tay lái hoặc nhập mã xe",
                    color = Color(0xFFD5EFEC),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
                )
                Row(
                    modifier = Modifier
                        .background(Color.White, CircleShape)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ridego_qr),
                        contentDescription = null,
                        tint = HomeHeroColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Quét QR", color = HomeHeroColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            Image(
                painter = painterResource(R.drawable.ridego_home_scooter),
                contentDescription = null,
                modifier = Modifier.width(140.dp).height(112.dp)
            )
        }
    }
}

@Composable
private fun VehicleTypeTile(
    vehicleType: String,
    minPriceVnd: Long?,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    HomeCard(onClick = onClick, modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(vehicleImageRes(vehicleType)),
                contentDescription = null,
                modifier = Modifier.width(72.dp).height(58.dp)
            )
            Text(
                text = vehicleTypeLabel(vehicleType),
                color = ScreenInk,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(
                text = when {
                    minPriceVnd != null -> "từ ${formatVnd(minPriceVnd)}"
                    isLoading -> "..."
                    else -> "Hết xe"
                },
                color = ScreenMuted,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun NearbyStationCard(station: Station, onClick: () -> Unit) {
    HomeCard(onClick = onClick, modifier = Modifier.width(152.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = station.name.removePrefix("Trạm ").trim(),
                color = ScreenInk,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(formatDistance(station.distanceMeters), color = ScreenMuted, fontSize = 12.sp)
            Text(
                text = if (station.availableVehicles > 0) "${station.availableVehicles} xe trống" else "Hết xe",
                color = Color(stationAvailabilityColorInt(station.availableVehicles)),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun SuggestedVehicleCard(vehicle: Vehicle, onClick: () -> Unit) {
    val firstInfo = vehicle.batteryPercent?.let { "Pin $it%" } ?: vehicle.vehicleCode
    val stationName = vehicle.station.name.removePrefix("Trạm ").trim()

    HomeCard(onClick = onClick, modifier = ScreenPadding.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            VehicleArtwork(
                vehicleType = vehicle.vehicleType,
                modifier = Modifier.width(72.dp).height(58.dp),
                modelName = vehicle.modelName
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = vehicle.displayName,
                    color = ScreenInk,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$firstInfo · $stationName",
                    color = ScreenMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatVnd(vehicle.ratePerUnitVnd),
                    color = ScreenTeal,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text("/ ${vehicle.billingUnitMinutes} phút", color = ScreenMuted, fontSize = 11.sp)
            }
        }
    }
}
