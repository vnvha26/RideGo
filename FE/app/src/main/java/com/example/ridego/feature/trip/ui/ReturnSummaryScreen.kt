package com.example.ridego.feature.trip.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.example.ridego.feature.trip.data.Payment
import com.example.ridego.feature.trip.data.ReviewResponse
import com.example.ridego.feature.trip.data.Trip

@Composable
fun ReturnSummaryScreen(
    trip: Trip,
    payment: Payment? = null,
    review: ReviewResponse? = null,
    route: List<List<Double>>? = null,
    isPaying: Boolean = false,
    isReviewing: Boolean = false,
    errorMessage: String? = null,
    onPay: (method: String) -> Unit = {},
    onSubmitReview: (rating: Int, comment: String?) -> Unit = { _, _ -> },
    onGoHome: () -> Unit = {},
    onViewHistory: () -> Unit = {}
) {
    val totalFee = trip.totalFeeVnd ?: trip.estimatedFeeVnd
    var selectedMethod by remember { mutableStateOf("vnpay") }

    val isPaid = payment?.status == "succeeded" || totalFee <= 0
    val screenTitle = if (isPaid) "Hoàn thành chuyến đi" else "Thanh toán chuyến đi"

    var payRequested by remember(trip.id) { mutableStateOf(false) }
    if (payRequested && payment?.status == "succeeded") {
        PaymentSuccessDialog(
            amount = FormatUtils.vnd(totalFee),
            method = FormatUtils.paymentMethodVi(payment.method),
            onDismiss = { payRequested = false }
        )
    }

    ScreenFrame(
        title = screenTitle,
        bottomBar = {
            if (isPaid) {
                RentalActions(
                    screen = screenTitle,
                    primary = "Về bản đồ trạm",
                    secondary = "Xem lịch sử chuyến đi",
                    onPrimaryClick = onGoHome,
                    onSecondaryClick = onViewHistory
                )
            } else {
                RentalActions(
                    screen = screenTitle,
                    primary = if (isPaying) "Đang xử lý..." else "Thanh toán ngay",
                    secondary = "Thanh toán sau",
                    onPrimaryClick = {
                        if (!isPaying) {
                            payRequested = true
                            onPay(selectedMethod)
                        }
                    },
                    onSecondaryClick = { if (!isPaying) onGoHome() }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isPaid) {
                Box(
                    modifier = Modifier.size(64.dp).background(RentalSuccessBackground, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(36.dp),
                        tint = RentalSuccess
                    )
                }
            } else {
                UnpaidMark(size = 64.dp)
            }
            Text(
                text = if (isPaid) "Chuyến đi đã hoàn thành" else "Đã trả xe · Chờ thanh toán",
                color = ScreenInk,
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            RentalCard(color = ScreenTint) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Tổng tiền", color = ScreenMuted, fontSize = 14.sp, lineHeight = 20.sp)
                    Text(
                        text = FormatUtils.vnd(totalFee),
                        color = ScreenTeal,
                        fontSize = 38.sp,
                        lineHeight = 46.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (isPaid) {
                TripReviewCard(
                    tripId = trip.id,
                    sentRating = review?.rating,
                    sentComment = review?.comment,
                    isSending = isReviewing,
                    onSubmit = onSubmitReview
                )
            }

            TraveledRouteCard(trip.distanceMeters, trip.durationMinutes, route)

            ReturnDetailsCard(trip = trip)

            RentalCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Thanh toán", color = ScreenInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        if (payment?.status == "succeeded") {
                            Text(
                                text = "Đã thanh toán",
                                color = RentalSuccess,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(RentalSuccessBackground, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (payment?.status == "succeeded") {
                        RentalDetailRow("Phương thức", FormatUtils.paymentMethodVi(payment.method))
                        RentalDetailRow("Mã giao dịch", payment.providerTransactionId ?: payment.providerOrderId)
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            listOf("vnpay" to "VNPay", "momo" to "Ví MoMo").forEach { (key, label) ->
                                val active = selectedMethod == key
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { selectedMethod = key },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) ScreenTint else Color.White,
                                    border = BorderStroke(
                                        width = if (active) 2.dp else 1.dp,
                                        color = if (active) ScreenTeal else ScreenBorder
                                    )
                                ) {
                                    Text(
                                        text = label,
                                        color = if (active) ScreenTeal else ScreenInk,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 10.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Bạn cần thanh toán chuyến này trước khi thuê xe mới.",
                            color = ScreenMuted,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    color = Color(0xFFC62828),
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ReturnDetailsCard(trip: Trip) {
    val units = trip.billableUnits ?: 1
    val blockCost = units * trip.ratePerUnitVnd

    RentalCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReturnDetail("Mã chuyến", trip.tripCode, FontWeight.Bold)
            ReturnDetail("Xe", "${trip.vehicle.displayName} (${trip.vehicle.vehicleCode})", FontWeight.Bold)
            ReturnDetail("Nhận xe", trip.pickupStation.name, FontWeight.Bold)
            ReturnDetail("Trả xe", trip.returnStation?.name ?: trip.pickupStation.name, FontWeight.Bold)
            ReturnDetail("Thời lượng", FormatUtils.durationMinutes(trip.durationMinutes), FontWeight.Bold)
            HorizontalDivider(color = ScreenBorder)
            if (trip.holdFeeVnd > 0) {
                ReturnDetail("Phí giữ xe", FormatUtils.vnd(trip.holdFeeVnd))
            }
            ReturnDetail("Thuê $units × ${trip.billingUnitMinutes} phút", FormatUtils.vnd(blockCost))
            if (trip.surchargeVnd > 0) {
                ReturnDetail("Phụ phí làm tròn", FormatUtils.vnd(trip.surchargeVnd))
            }
        }
    }
}

@Composable
private fun ReturnDetail(label: String, value: String, weight: FontWeight = FontWeight.Normal) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(label, modifier = Modifier.weight(1f), color = ScreenMuted, fontSize = 14.sp, lineHeight = 18.sp)
        Text(
            text = value,
            modifier = Modifier.weight(1.2f),
            textAlign = TextAlign.End,
            color = ScreenInk,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = weight
        )
    }
}
