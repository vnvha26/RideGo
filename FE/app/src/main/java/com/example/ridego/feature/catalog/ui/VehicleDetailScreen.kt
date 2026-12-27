package com.example.ridego.feature.catalog.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridego.R
import com.example.ridego.core.ui.*
import com.example.ridego.feature.catalog.data.Vehicle
import com.example.ridego.feature.catalog.data.VehicleStation

@Composable
fun VehicleDetailScreen(
    vehicle: Vehicle,
    onBack: () -> Unit = { logScreenClick("Chi tiết xe", "Quay lại") },
    onReserveClick: (Vehicle) -> Unit = { logScreenClick("Chi tiết xe", "Đặt xe ${it.vehicleCode}") }
) {
    val isAvailable = vehicle.liveStatus == "available"
    val subtitleParts = buildList {
        add("Mã xe ${vehicle.vehicleCode}")
        add(vehicleTypeLabel(vehicle.vehicleType))
        if (!vehicle.licensePlate.isNullOrBlank()) {
            add(vehicle.licensePlate)
        }
    }.joinToString(" · ")

    ScreenFrame(
        title = "Chi tiết xe",
        subtitle = vehicle.station.name,
        onBack = onBack,
        bottomBar = {
            ScreenButton(
                text = if (isAvailable) "Đặt giữ chỗ (10 phút)" else "Xe hiện không khả dụng",
                onClick = { onReserveClick(vehicle) },
                enabled = isAvailable,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            VehicleArtwork(vehicle.vehicleType, Modifier.fillMaxWidth().height(200.dp), vehicle.modelName)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = vehicle.displayName,
                    modifier = Modifier.weight(1f),
                    color = ScreenInk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp
                )
                VehicleStatus(vehicle.liveStatus)
            }

            Text(
                text = subtitleParts,
                color = ScreenMuted,
                fontSize = 14.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VehicleSpec(
                    icon = R.drawable.ridego_battery,
                    value = if (vehicle.batteryPercent != null) "${vehicle.batteryPercent}%" else "--",
                    label = "Pin",
                    modifier = Modifier.weight(1f)
                )
                VehicleSpec(
                    icon = R.drawable.ridego_range,
                    value = if (vehicle.maxRangeKm != null) "${vehicle.maxRangeKm} km" else "--",
                    label = "Quãng đường",
                    modifier = Modifier.weight(1f)
                )
                VehicleSpec(
                    icon = R.drawable.ridego_speed,
                    value = if (vehicle.maxSpeedKmh != null) "${vehicle.maxSpeedKmh} km/h" else "--",
                    label = "Tốc độ",
                    modifier = Modifier.weight(1f)
                )
            }

            VehicleStationDetails(
                stationName = vehicle.station.name,
                stationAddress = vehicle.station.address,
                holdFee = formatVnd(vehicle.holdFeeVnd),
                price = "${formatVnd(vehicle.ratePerUnitVnd)} / ${vehicle.billingUnitMinutes} phút"
            )

            if (!vehicle.description.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().cardShadow(),
                    color = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ScreenBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Thông tin thêm",
                            color = ScreenInk,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = vehicle.description,
                            color = ScreenMuted,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VehicleSpec(@DrawableRes icon: Int, value: String, label: String, modifier: Modifier) {
    Surface(
        modifier = modifier.cardShadow(),
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ScreenBorder)
    ) {
        Column(
            modifier = Modifier.heightIn(min = 88.dp).padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = ScreenTeal,
                modifier = Modifier.size(23.dp)
            )
            Text(
                text = value,
                color = ScreenInk,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                textAlign = TextAlign.Center
            )
            Text(
                text = label,
                color = ScreenMuted,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun VehicleStationDetails(
    stationName: String,
    stationAddress: String,
    holdFee: String,
    price: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth().cardShadow(),
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ScreenBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.padding(vertical = 4.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = ScreenTeal)
                Column {
                    Text(stationName, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = ScreenInk)
                    Text(stationAddress, fontSize = 13.sp, color = ScreenMuted)
                }
            }
            HorizontalDivider(color = ScreenBorder)
            VehiclePriceRow("Phí giữ xe (nếu đặt trước)", holdFee)
            VehiclePriceRow("Giá thuê", price)
        }
    }
}

@Composable
private fun VehiclePriceRow(label: String, price: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = ScreenMuted, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(price, color = ScreenInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Preview(name = "06 Chi tiết xe", showSystemUi = true, widthDp = 360, heightDp = 800)
@Composable
private fun VehicleDetailPreview() {
    VehicleDetailScreen(
        vehicle = Vehicle(
            id = "demo-1",
            vehicleCode = "EV-0012",
            qrCode = "RIDEGO-EV-0012",
            licensePlate = "29MĐ-101.12",
            batteryPercent = 92,
            liveStatus = "available",
            brand = "VinFast",
            modelName = "Evo200",
            displayName = "VinFast Evo200",
            vehicleType = "electric_motorbike",
            description = "Xe máy điện nhỏ gọn, phù hợp di chuyển trong khu vực nội thành.",
            maxRangeKm = 120,
            maxSpeedKmh = 49,
            holdFeeVnd = 5000,
            ratePerUnitVnd = 4000,
            billingUnitMinutes = 15,
            station = VehicleStation(
                id = "st-1",
                code = "ST-B1",
                name = "Trạm Tòa B1 - HUST",
                address = "Số 1 Đại Cồ Việt, Phường Bách Khoa, Hà Nội"
            )
        )
    )
}
