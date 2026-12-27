package com.example.ridego.feature.history.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridego.core.ui.*
import com.example.ridego.core.util.FormatUtils
import com.example.ridego.feature.catalog.ui.VehicleArtwork
import com.example.ridego.feature.history.data.HistoryTripDetail

private const val HISTORY_DETAIL_TITLE = "Chi tiết chuyến đi"

@Composable
fun RentalHistoryDetailScreen(
    detail: HistoryTripDetail?,
    isLoading: Boolean = false,
    isUpdating: Boolean = false,
    errorMessage: String? = null,
    onBack: () -> Unit = {},
    onPayTrip: (tripId: String, method: String) -> Unit = { _, _ -> },
    onReviewTrip: (tripId: String, rating: Int, comment: String?) -> Unit = { _, _, _ -> }
) {
    ScreenFrame(
        title = HISTORY_DETAIL_TITLE,
        subtitle = detail?.tripCode,
        onBack = onBack
    ) { padding ->
        when {
            isLoading -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ScreenTeal)
                }
            }
            detail == null -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Text(
                        text = errorMessage ?: "Không tải được chi tiết chuyến đi",
                        color = Color(0xFFC62828),
                        fontSize = 14.sp
                    )
                }
            }
            else -> {
                var selectedMethod by remember(detail.id) { mutableStateOf("vnpay") }

                var payRequested by remember(detail.id) { mutableStateOf(false) }
                if (payRequested && detail.payment?.status == "succeeded") {
                    PaymentSuccessDialog(
                        amount = FormatUtils.vnd(detail.totalFeeVnd),
                        method = FormatUtils.paymentMethodVi(detail.payment.method),
                        onDismiss = { payRequested = false }
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TripHeader(detail)
                    TripRouteCard(detail)
                    TraveledRouteCard(detail.distanceMeters, detail.durationMinutes, detail.route)
                    TripVehicleCard(detail)
                    TripStatsRow(detail)
                    TripCostCard(
                        detail = detail,
                        selectedMethod = selectedMethod,
                        isUpdating = isUpdating,
                        onSelectMethod = { selectedMethod = it },
                        onPayNow = {
                            payRequested = true
                            onPayTrip(detail.id, selectedMethod)
                        }
                    )
                    if (!detail.isUnpaid) {
                        TripReviewCard(
                            tripId = detail.id,
                            sentRating = detail.review?.rating,
                            sentComment = detail.review?.comment,
                            isSending = isUpdating,
                            onSubmit = { rating, comment -> onReviewTrip(detail.id, rating, comment) }
                        )
                    }
                    if (!errorMessage.isNullOrBlank()) {
                        Text(errorMessage, color = Color(0xFFC62828), fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun TripHeader(detail: HistoryTripDetail) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = FormatUtils.formatDateOnly(detail.startedAt),
                color = ScreenInk,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Mã chuyến: ${detail.tripCode}",
                color = ScreenMuted,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        if (detail.isUnpaid) UnpaidMark()
        Text(
            text = if (detail.isUnpaid) "Chưa thanh toán" else "Hoàn thành",
            color = if (detail.isUnpaid) RentalUnpaid else RentalSuccess,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            modifier = Modifier
                .background(
                    if (detail.isUnpaid) RentalUnpaidBackground else RentalSuccessBackground,
                    RoundedCornerShape(6.dp)
                )
                .padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun TripRouteCard(detail: HistoryTripDetail) {
    RentalCard {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.padding(top = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.size(12.dp).background(ScreenTeal, CircleShape))
                Box(Modifier.width(2.dp).height(40.dp).background(ScreenBorder))
                Box(Modifier.size(12.dp).background(Color(0xFFC62828), CircleShape))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                RouteStop("Nhận xe", detail.pickupStation.name, FormatUtils.formatTimeOnly(detail.startedAt))
                RouteStop(
                    "Trả xe",
                    detail.returnStation?.name ?: detail.pickupStation.name,
                    FormatUtils.formatTimeOnly(detail.endedAt)
                )
            }
        }
    }
}

@Composable
private fun RouteStop(label: String, station: String, time: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = ScreenMuted, fontSize = 12.sp, lineHeight = 16.sp)
            Text(station, color = ScreenInk, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
        }
        Text(time, color = ScreenInk, fontSize = 14.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun TripVehicleCard(detail: HistoryTripDetail) {
    RentalCard {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VehicleArtwork(vehicleType = detail.vehicle.vehicleType, modifier = Modifier.size(56.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(detail.vehicle.displayName, color = ScreenInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "${detail.vehicle.vehicleCode} · ${FormatUtils.vehicleTypeVi(detail.vehicle.vehicleType)}",
                    color = ScreenMuted,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun TripStatsRow(detail: HistoryTripDetail) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TripStat("Thời lượng", FormatUtils.durationMinutes(detail.durationMinutes), Modifier.weight(1f))
        TripStat("Pin lúc nhận", "${detail.pickupBatteryPercent ?: "--"}%", Modifier.weight(1f))
        TripStat("Pin lúc trả", "${detail.returnBatteryPercent ?: "--"}%", Modifier.weight(1f))
    }
}

@Composable
private fun TripStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(ScreenTint, RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = ScreenInk, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, color = ScreenMuted, fontSize = 12.sp, lineHeight = 16.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun TripCostCard(
    detail: HistoryTripDetail,
    selectedMethod: String,
    isUpdating: Boolean,
    onSelectMethod: (String) -> Unit,
    onPayNow: () -> Unit
) {
    val units = detail.billableUnits ?: 1
    val blockCost = units * detail.ratePerUnitVnd
    val isPaid = detail.payment?.status == "succeeded"

    RentalCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Chi phí", color = ScreenInk, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
            if (detail.holdFeeVnd > 0) {
                RentalDetailRow("Phí giữ xe", FormatUtils.vnd(detail.holdFeeVnd), valueWeight = FontWeight.Normal)
            }
            RentalDetailRow(
                "Thuê $units × ${detail.billingUnitMinutes} phút",
                FormatUtils.vnd(blockCost),
                valueWeight = FontWeight.Normal
            )
            if (detail.surchargeVnd > 0) {
                RentalDetailRow("Phụ phí làm tròn", FormatUtils.vnd(detail.surchargeVnd), valueWeight = FontWeight.Normal)
            }
            HorizontalDivider(color = ScreenBorder)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Tổng tiền", color = ScreenInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(FormatUtils.vnd(detail.totalFeeVnd), color = ScreenTeal, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            RentalDetailRow(
                label = "Trạng thái thanh toán",
                value = if (isPaid) {
                    "Đã thanh toán (${FormatUtils.paymentMethodVi(detail.payment?.method)})"
                } else {
                    FormatUtils.paymentStatusVi(detail.payment?.status)
                },
                valueColor = if (isPaid) RentalSuccess else Color(0xFFEF6C00)
            )
            if (!isPaid) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("vnpay" to "VNPay", "momo" to "MoMo").forEach { (key, label) ->
                        val active = selectedMethod == key
                        Surface(
                            modifier = Modifier.weight(1f).clickable { onSelectMethod(key) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) ScreenTint else Color.White,
                            border = BorderStroke(1.dp, if (active) ScreenTeal else ScreenBorder)
                        ) {
                            Text(
                                text = label,
                                color = if (active) ScreenTeal else ScreenInk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }
                ScreenButton(
                    text = if (isUpdating) "Đang thanh toán..." else "Thanh toán ngay",
                    onClick = onPayNow,
                    enabled = !isUpdating,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
