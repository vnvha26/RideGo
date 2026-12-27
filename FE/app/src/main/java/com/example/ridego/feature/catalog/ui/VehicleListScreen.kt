package com.example.ridego.feature.catalog.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridego.R
import com.example.ridego.core.ui.*
import com.example.ridego.feature.catalog.data.Station
import com.example.ridego.feature.catalog.data.Vehicle

internal val VEHICLE_TYPES = listOf("electric_motorbike", "electric_bike", "bicycle")

@Composable
fun VehicleListScreen(
    station: Station? = null,
    vehicles: List<Vehicle> = emptyList(),
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onRetry: () -> Unit = {},
    onVehicleClick: (Vehicle) -> Unit = {},
    onBack: (() -> Unit)? = null,
    initialType: String? = null
) {
    val title = "Danh sách xe"
    var onlyAvailable by remember { mutableStateOf(false) }
    var selectedType by remember { mutableStateOf(initialType) }

    val filteredVehicles = remember(vehicles, onlyAvailable, selectedType) {
        vehicles.filter { v ->
            (!onlyAvailable || v.liveStatus == "available") &&
                    (selectedType == null || v.vehicleType == selectedType)
        }
    }

    ScreenFrame(
        title = title,
        subtitle = station?.name ?: "Tất cả trạm · gần bạn trước",
        onBack = onBack
    ) { insets ->
        Column(
            modifier = Modifier.fillMaxSize().padding(insets).padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VehicleFilter(
                    label = "Khả dụng",
                    screen = title,
                    selected = onlyAvailable,
                    onClick = { onlyAvailable = !onlyAvailable }
                )
                VEHICLE_TYPES.forEach { type ->
                    VehicleFilter(
                        label = vehicleTypeLabel(type),
                        screen = title,
                        selected = selectedType == type,
                        onClick = { selectedType = if (selectedType == type) null else type }
                    )
                }
            }

            when {
                isLoading && vehicles.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ScreenTeal)
                    }
                }
                errorMessage != null && vehicles.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(errorMessage, color = Color(0xFFC62828), fontSize = 14.sp)
                        TextButton(onClick = onRetry) {
                            Text("Thử lại", color = ScreenTeal, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                filteredVehicles.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Không có xe phù hợp", color = ScreenMuted, fontSize = 14.sp)
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredVehicles, key = { it.id }) { vehicle ->
                            val typeLabel = vehicleTypeLabel(vehicle.vehicleType)
                            VehicleCard(
                                vehicle = vehicle,
                                subtitle = "$typeLabel · ${vehicle.vehicleCode}",
                                priceText = "${formatVnd(vehicle.ratePerUnitVnd)} / ${vehicle.billingUnitMinutes} phút",
                                onClick = { onVehicleClick(vehicle) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun VehicleFilter(
    label: String,
    screen: String,
    selected: Boolean = false,
    onClick: () -> Unit = { logScreenClick(screen, label) }
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 13.sp) },
        leadingIcon = if (selected) {
            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
        } else null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.White,
            labelColor = ScreenInk,
            selectedContainerColor = Color(0xFFB2DFDB),
            selectedLabelColor = Color(0xFF004D40),
            selectedLeadingIconColor = Color(0xFF004D40)
        ),
        border = if (selected) null else BorderStroke(1.dp, ScreenBorder)
    )
}

@Composable
internal fun VehicleCard(
    vehicle: Vehicle,
    subtitle: String,
    priceText: String = "",
    statusLabel: String? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().cardShadow(),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, ScreenBorder)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VehicleArtwork(vehicle.vehicleType, Modifier.size(84.dp), vehicle.modelName)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = vehicle.displayName,
                        modifier = Modifier.weight(1f),
                        color = ScreenInk,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    VehicleStatus(vehicle.liveStatus, statusLabel)
                }
                Text(
                    text = subtitle,
                    color = ScreenMuted,
                    fontSize = 12.sp,
                    lineHeight = 15.sp
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (vehicle.batteryPercent != null) {
                        Icon(
                            painter = painterResource(R.drawable.ridego_battery),
                            contentDescription = "Pin",
                            modifier = Modifier.size(14.dp),
                            tint = ScreenMuted
                        )
                        Text(
                            text = "${vehicle.batteryPercent}%",
                            modifier = Modifier.padding(end = 5.dp),
                            color = ScreenMuted,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = "📍 ${vehicle.station.name}",
                        color = ScreenMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = priceText,
                    color = ScreenTeal,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
internal fun VehicleStatus(liveStatus: String, customLabel: String? = null) {
    val (defaultLabel, bgColor, textColor) = when (liveStatus) {
        "available" -> Triple("Khả dụng", Color(0xFFE0F2E1), Color(0xFF2E7D32))
        "reserved" -> Triple("Đã giữ chỗ", Color(0xFFFFF2CA), Color(0xFF855700))
        "in_use" -> Triple("Đang thuê", Color(0xFFE3F2FD), Color(0xFF1565C0))
        else -> Triple("Bảo trì", Color(0xFFECEFF1), Color(0xFF546E7A))
    }

    Text(
        text = customLabel ?: defaultLabel,
        modifier = Modifier
            .background(bgColor, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        color = textColor,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Bold
    )
}

@Composable
internal fun VehicleArtwork(bicycle: Boolean, modifier: Modifier = Modifier) {
    VehicleArtwork(
        vehicleType = if (bicycle) "bicycle" else "electric_motorbike",
        modifier = modifier
    )
}

@Composable
internal fun VehicleArtwork(vehicleType: String, modifier: Modifier = Modifier, modelName: String = "") {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFCDE9E5), Color(0xFFE8F5F3)))),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(vehicleImageRes(vehicleType, modelName)),
            contentDescription = null,
            modifier = Modifier.fillMaxWidth(.84f).fillMaxHeight(.84f)
        )
    }
}

@DrawableRes
internal fun vehicleImageRes(vehicleType: String, modelName: String = ""): Int =
    when (vehicleType.trim().lowercase()) {
        "electric_motorbike" ->
            if (modelName.trim().equals("S3", ignoreCase = true)) R.drawable.ridego_vehicle_s3
            else R.drawable.ridego_vehicle_s1
        "electric_bike" -> R.drawable.ridego_vehicle_c2
        else -> R.drawable.ridego_vehicle_bicycle
    }

internal fun vehicleTypeLabel(vehicleType: String): String = when (vehicleType.trim().lowercase()) {
    "electric_motorbike" -> "Xe máy điện"
    "electric_bike" -> "Xe đạp điện"
    else -> "Xe đạp"
}

internal fun formatVnd(amount: Long): String {
    val formatted = String.format(java.util.Locale.US, "%,d", amount).replace(',', '.')
    return "${formatted}đ"
}

@Preview(name = "05 Danh sách xe", showSystemUi = true, widthDp = 360, heightDp = 800)
@Composable
private fun VehicleListPreview() {
    VehicleListScreen()
}
