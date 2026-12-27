package com.example.ridego.feature.reservation.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridego.R
import com.example.ridego.core.ui.*
import com.example.ridego.core.util.FormatUtils
import com.example.ridego.feature.catalog.data.Vehicle
import com.example.ridego.feature.catalog.ui.VehicleArtwork

@Composable
fun BookingScreen(
    vehicle: Vehicle,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onBack: () -> Unit = {},
    onConfirmReserve: () -> Unit = {}
) {
    val rateText = "${FormatUtils.vnd(vehicle.ratePerUnitVnd)} / ${vehicle.billingUnitMinutes} phút"

    ScreenFrame(
        title = "Đặt giữ xe",
        subtitle = vehicle.station.name,
        onBack = onBack,
        bottomBar = {
            ScreenButton(
                text = if (isLoading) "Đang giữ xe..." else "Xác nhận giữ xe (10 phút)",
                onClick = onConfirmReserve,
                enabled = !isLoading,
                color = if (isLoading) ScreenTeal.copy(alpha = 0.6f) else ScreenTeal,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    ) { insets ->
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            RentalCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    VehicleArtwork(vehicleType = vehicle.vehicleType, modifier = Modifier.size(72.dp))
                    Column {
                        Text(
                            text = vehicle.displayName,
                            color = ScreenInk,
                            fontSize = 18.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${vehicle.vehicleCode} · Pin ${vehicle.batteryPercent ?: "--"}%",
                            color = ScreenMuted,
                            fontSize = 13.sp,
                            lineHeight = 16.sp
                        )
                        Text(
                            text = rateText,
                            color = ScreenTeal,
                            fontSize = 16.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            BookingOption(
                label = "Trạm nhận xe",
                value = vehicle.station.name,
                icon = rememberVectorPainter(Icons.Outlined.LocationOn)
            )
            BookingOption(
                label = "Thời gian giữ chỗ",
                value = "10 phút",
                icon = painterResource(R.drawable.ridego_booking_clock)
            )

            RentalCard(color = ScreenTint) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = ScreenTeal)
                    Text(
                        text = "Bấm xác nhận là tính phí giữ xe ${FormatUtils.vnd(vehicle.holdFeeVnd)}. Nếu bạn hủy hoặc quá 10 phút không nhận xe, phí này vẫn phải trả.",
                        color = ScreenMuted,
                        fontSize = 13.sp,
                        lineHeight = 17.sp
                    )
                }
            }

            RentalCard {
                Column(
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    RentalDetailRow("Phí giữ xe", FormatUtils.vnd(vehicle.holdFeeVnd), valueWeight = FontWeight.Normal)
                    RentalDetailRow("Giá thuê", rateText, valueWeight = FontWeight.Normal)
                    HorizontalDivider(color = ScreenBorder)
                    RentalDetailRow(
                        label = "Tạm tính ${vehicle.billingUnitMinutes} phút đầu",
                        value = FormatUtils.vnd(vehicle.holdFeeVnd + vehicle.ratePerUnitVnd),
                        labelColor = ScreenInk,
                        labelWeight = FontWeight.Bold,
                        valueColor = ScreenTeal
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    color = Color(0xFFC62828),
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun BookingOption(
    label: String,
    value: String,
    icon: Painter
) {
    val shape = RoundedCornerShape(8.dp)
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(top = 7.dp)
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(shape)
                .background(Color.White)
                .border(1.dp, Color(0xFF8AA19D), shape)
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = ScreenMuted, modifier = Modifier.size(22.dp))
            Text(value, color = ScreenInk, fontSize = 16.sp, modifier = Modifier.weight(1f))
        }
        Text(
            text = label,
            color = ScreenTeal,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            modifier = Modifier.padding(start = 12.dp).background(ScreenBackground).padding(horizontal = 4.dp)
        )
    }
}
