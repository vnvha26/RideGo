package com.example.ridego.feature.catalog.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridego.R
import com.example.ridego.core.network.OsrmRouteService
import com.example.ridego.core.network.WalkingRoute
import com.example.ridego.core.ui.*
import com.example.ridego.feature.catalog.data.Station
import com.example.ridego.feature.history.data.HistoryItem
import com.example.ridego.feature.reservation.data.Reservation
import com.example.ridego.feature.trip.data.Trip
import org.osmdroid.util.GeoPoint
import kotlin.math.roundToInt

private val SHEET_PEEK_HEIGHT = 244.dp
private const val NEARBY_RADIUS_METERS = 2000
private const val MAX_ROAD_DISTANCE_STATIONS = 50
private val RouteBlue = Color(0xFF1565C0)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationMapScreen(
    stations: List<Station> = emptyList(),
    isLoading: Boolean = false,
    errorMessage: String? = null,
    activeReservation: Reservation? = null,
    ongoingTrip: Trip? = null,
    unpaidItems: List<HistoryItem> = emptyList(),
    isOffline: Boolean = false,
    onOpenUnpaid: () -> Unit = {},
    onOpenOngoingTrip: () -> Unit = {},
    onOpenActiveReservation: () -> Unit = {},
    onScanQrClick: () -> Unit = {},
    onRetry: () -> Unit = {},
    onLocationUpdate: (lat: Double, lng: Double) -> Unit = { _, _ -> },
    onViewVehicles: (Station) -> Unit = {},
    onSelectTab: (String) -> Unit = { logScreenClick("Trạm", it) }
) {
    var highlightedStationId by remember { mutableStateOf<String?>(null) }
    var userLocation by remember { mutableStateOf<GeoPoint?>(null) }
    var activeRoute by remember { mutableStateOf<WalkingRoute?>(null) }
    var isLoadingRoute by remember { mutableStateOf(false) }

    val scaffoldState = rememberBottomSheetScaffoldState()
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current

    var query by remember { mutableStateOf("") }
    val filteredStations = remember(stations, query) {
        val keyword = query.trim().removeAccents()
        if (keyword.isEmpty()) stations
        else stations.filter {
            it.name.removeAccents().contains(keyword) || it.address.removeAccents().contains(keyword)
        }
    }

    var roadDistances by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    LaunchedEffect(userLocation, stations) {
        val targets = stations.sortedBy { it.distanceMeters ?: Int.MAX_VALUE }.take(MAX_ROAD_DISTANCE_STATIONS)
        val distances = OsrmRouteService.fetchRoadDistances(
            from = userLocation ?: GeoPoint(DEFAULT_HUST_LAT, DEFAULT_HUST_LNG),
            to = targets.map { GeoPoint(it.latitude, it.longitude) }
        )
        roadDistances = targets.zip(distances)
            .mapNotNull { (station, meters) -> meters?.let { station.id to it } }
            .toMap()
    }

    val sheetStations = remember(filteredStations, query, roadDistances) {
        filteredStations
            .map { it.copy(distanceMeters = roadDistances[it.id] ?: it.distanceMeters) }
            .filter { query.isNotBlank() || (it.distanceMeters != null && it.distanceMeters < NEARBY_RADIUS_METERS) }
            .sortedBy { it.distanceMeters ?: Int.MAX_VALUE }
    }

    val selectedStation = remember(highlightedStationId, filteredStations) {
        filteredStations.firstOrNull { it.id == highlightedStationId }
    }

    fun clearSelection() {
        highlightedStationId = null
        activeRoute = null
    }

    BackHandler(enabled = selectedStation != null) { clearSelection() }

    LaunchedEffect(selectedStation?.id) {
        if (selectedStation != null) scaffoldState.bottomSheetState.partialExpand()
    }

    LaunchedEffect(selectedStation?.id, userLocation) {
        val target = selectedStation
        if (target == null) {
            activeRoute = null
            isLoadingRoute = false
            return@LaunchedEffect
        }
        val origin = userLocation ?: GeoPoint(DEFAULT_HUST_LAT, DEFAULT_HUST_LNG)
        isLoadingRoute = true
        activeRoute = OsrmRouteService.fetchWalkingRoute(
            from = origin,
            to = GeoPoint(target.latitude, target.longitude)
        )
        isLoadingRoute = false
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
                RideBottomBar(selected = "Trạm", onSelectTab = onSelectTab)
            }
        }
    ) { outerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = outerPadding.calculateBottomPadding())
        ) {
            BottomSheetScaffold(
                scaffoldState = scaffoldState,
                sheetPeekHeight = SHEET_PEEK_HEIGHT,
                sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                sheetContainerColor = Color.White,
                sheetShadowElevation = 10.dp,
                sheetDragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFFC5D2D0)) },
                sheetContent = {
                    if (selectedStation != null) {
                        SelectedStationPanel(
                            station = selectedStation,
                            route = activeRoute,
                            isLoadingRoute = isLoadingRoute,
                            onViewVehicles = { onViewVehicles(selectedStation) },
                            onClose = { clearSelection() }
                        )
                    } else {
                        StationSheetContent(
                            stations = sheetStations,
                            estimatedIds = sheetStations.map { it.id }.toSet() - roadDistances.keys,
                            isSearching = query.isNotBlank(),
                            isLoading = isLoading,
                            errorMessage = errorMessage,
                            listState = listState,
                            onRetry = onRetry,
                            onStationCardClick = { station ->
                                focusManager.clearFocus()
                                highlightedStationId = station.id
                            }
                        )
                    }
                }
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    OsmStationMap(
                        stations = filteredStations,
                        selectedStationId = highlightedStationId,
                        routePoints = activeRoute?.points.orEmpty(),
                        isRouteFallback = activeRoute?.isFallback == true,
                        onMarkerSelected = { station ->
                            focusManager.clearFocus()
                            highlightedStationId = station.id
                        },
                        onUserLocationChanged = { lat, lng ->
                            userLocation = GeoPoint(lat, lng)
                            onLocationUpdate(lat, lng)
                        },
                        controlsBottomPadding = SHEET_PEEK_HEIGHT + 30.dp,
                        attributionBottomPadding = SHEET_PEEK_HEIGHT + 6.dp,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (ongoingTrip == null) {
                        ScanQrButton(
                            onClick = onScanQrClick,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = SHEET_PEEK_HEIGHT + 28.dp)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                modifier = Modifier.weight(1f).shadow(6.dp, CircleShape),
                                placeholder = { Text("Tìm trạm, địa chỉ...") },
                                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (query.isNotEmpty()) {
                                        IconButton(onClick = { query = "" }) {
                                            Icon(Icons.Outlined.Close, contentDescription = "Xóa tìm kiếm")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = CircleShape,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White,
                                    focusedBorderColor = ScreenTeal,
                                    unfocusedBorderColor = ScreenBorder
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = {
                                    if (query.isNotBlank()) {
                                        sheetStations.firstOrNull()?.let { highlightedStationId = it.id }
                                    }
                                    focusManager.clearFocus()
                                })
                            )

                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.94f),
                                shadowElevation = 4.dp,
                                border = BorderStroke(1.dp, ScreenBorder)
                            ) {
                                IconButton(onClick = onRetry) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = "Làm mới trạm",
                                        tint = ScreenInk
                                    )
                                }
                            }
                        }

                        when {
                            ongoingTrip != null -> ActiveStatusBanner(
                                title = "Đang thuê xe · ${ongoingTrip.vehicle.vehicleCode}",
                                action = "Xem",
                                color = Color(0xFF004D40),
                                onClick = onOpenOngoingTrip
                            )
                            isOffline -> ActiveStatusBanner(
                                title = "Mất kết nối, đang thử lại...",
                                action = "Thử lại",
                                color = Color(0xFF455A64),
                                onClick = onRetry
                            )
                            activeReservation != null -> ActiveStatusBanner(
                                title = "Đang giữ xe · ${activeReservation.vehicle.vehicleCode}",
                                action = "Xem",
                                color = Color(0xFFB34A00),
                                onClick = onOpenActiveReservation
                            )
                            unpaidItems.isNotEmpty() -> ActiveStatusBanner(
                                title = "Chưa thanh toán " + formatVnd(unpaidItems.sumOf { it.totalFeeVnd }),
                                action = "Trả ngay",
                                color = RentalUnpaid,
                                onClick = onOpenUnpaid
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StationSheetContent(
    stations: List<Station>,
    estimatedIds: Set<String>,
    isSearching: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onRetry: () -> Unit,
    onStationCardClick: (Station) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 210.dp, max = 460.dp)
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isSearching) "Kết quả tìm kiếm" else "Trạm gần bạn",
                color = ScreenInk,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (isSearching) "${stations.size} trạm" else "${stations.size} trạm (< 2 km)",
                color = ScreenMuted,
                fontSize = 13.sp
            )
        }

        when {
            isLoading && stations.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = ScreenTeal)
                }
            }
            errorMessage != null && stations.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(errorMessage, color = Color(0xFFC62828), fontSize = 14.sp)
                    TextButton(onClick = onRetry) {
                        Text("Thử lại", color = ScreenTeal, fontWeight = FontWeight.Bold)
                    }
                }
            }
            stations.isEmpty() -> {
                Text(
                    text = if (isSearching) "Không tìm thấy trạm phù hợp" else "Không có trạm nào cách bạn dưới 2 km",
                    color = ScreenMuted,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp)
                )
            }
            else -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(stations, key = { it.id }) { station ->
                        StationCard(
                            station = station,
                            isEstimated = station.id in estimatedIds,
                            onClick = { onStationCardClick(station) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StationCard(
    station: Station,
    isEstimated: Boolean,
    onClick: () -> Unit
) {
    val countColor = Color(stationAvailabilityColorInt(station.availableVehicles))
    val shortAddress = station.address.substringBefore(",").trim()

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().cardShadow(),
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ScreenBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(60.dp)
                    .background(
                        color = ScreenTint,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = (if (isEstimated) "~" else "") + formatDistance(station.distanceMeters),
                    color = ScreenTeal,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = station.name,
                    color = ScreenInk,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = shortAddress,
                    color = ScreenMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = station.availableVehicles.toString(),
                    color = countColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text("xe trống", color = ScreenMuted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun ScanQrButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        color = Color(0xFF00695C),
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ridego_qr),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
            Text("Quét QR", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ActiveStatusBanner(title: String, action: String, color: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = color,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.heightIn(min = 44.dp).padding(start = 14.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(action, color = Color.White, fontSize = 13.sp)
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SelectedStationPanel(
    station: Station,
    route: WalkingRoute?,
    isLoadingRoute: Boolean,
    onViewVehicles: () -> Unit,
    onClose: () -> Unit
) {
    val count = station.availableVehicles
    val routeText = when {
        isLoadingRoute -> "Đang tìm đường đi bộ..."
        route != null -> {
            val prefix = if (route.isFallback) "ước tính " else ""
            "${formatDistance(route.distanceMeters)} · $prefix${formatWalkingDuration(route.durationSeconds)} đi bộ"
        }
        else -> formatDistance(station.distanceMeters)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 210.dp)
            .padding(horizontal = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = station.name,
                    color = ScreenInk,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = station.address,
                    color = ScreenMuted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.Close, contentDescription = "Bỏ chọn trạm", tint = ScreenMuted)
            }
        }
        Row(
            modifier = Modifier.padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (count > 0) "$count xe trống" else "Hết xe",
                color = Color(stationAvailabilityColorInt(count)),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = routeText,
                color = RouteBlue,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        ScreenButton(
            text = if (count > 0) "Xem $count xe ở trạm này" else "Trạm đang hết xe",
            onClick = onViewVehicles,
            enabled = count > 0,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun String.removeAccents(): String =
    java.text.Normalizer.normalize(lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace('đ', 'd')

private fun formatWalkingDuration(seconds: Int): String {
    val totalMins = (seconds / 60.0).roundToInt().coerceAtLeast(1)
    val hours = totalMins / 60
    val mins = totalMins % 60
    return when {
        hours == 0 -> "$totalMins phút"
        mins == 0 -> "$hours giờ"
        else -> "$hours giờ $mins phút"
    }
}

internal fun formatDistance(meters: Int?): String = when {
    meters == null -> "—"
    meters < 1000 -> "$meters m"
    else -> String.format(java.util.Locale.US, "%.1f km", meters / 1000.0)
}

@Preview(name = "07 Bản đồ trạm", showSystemUi = true, widthDp = 360, heightDp = 800)
@Composable
private fun StationMapPreview() {
    StationMapScreen()
}
