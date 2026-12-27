package com.example.ridego.feature.trip.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridego.core.ui.*
import com.example.ridego.core.util.FormatUtils
import com.example.ridego.feature.catalog.ui.VehicleArtwork
import com.example.ridego.feature.trip.data.VerifyQrResponse

private const val ConfirmRentalTag = "ConfirmRentalScreen"

@Composable
fun ConfirmRentalScreen(
    verified: VerifyQrResponse,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onBack: () -> Unit = {},
    onConfirmStart: () -> Unit = {},
    onCancel: () -> Unit = {}
) {
    ScreenFrame(
        title = "Xác nhận thuê xe",
        onBack = onBack,
        bottomBar = {
            RentalActions(
                screen = ConfirmRentalTag,
                primary = if (isLoading) "Đang mở khóa..." else "Bắt đầu thuê xe",
                secondary = "Hủy",
                onPrimaryClick = { if (!isLoading) onConfirmStart() },
                onSecondaryClick = onCancel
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RentalSuccessBackground, RoundedCornerShape(16.dp))
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = RentalSuccess)
                Column {
                    Text(
                        text = "Quét QR hợp lệ",
                        color = RentalSuccess,
                        fontSize = 18.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (verified.isReservedByMe) {
                            "Xe khớp với lượt giữ chỗ ${verified.matchedReservationCode.orEmpty()}"
                        } else {
                            "Xe sẵn sàng mở khóa trực tiếp tại trạm"
                        },
                        color = ScreenMuted,
                        fontSize = 13.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            VehicleArtwork(
                vehicleType = verified.vehicleType,
                modifier = Modifier.fillMaxWidth().height(150.dp)
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = verified.displayName,
                    color = ScreenInk,
                    fontSize = 22.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (verified.isReservedByMe) "Đã giữ chỗ" else "Khả dụng",
                    color = if (verified.isReservedByMe) Color(0xFF875A00) else RentalSuccess,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(
                            if (verified.isReservedByMe) Color(0xFFFFF0C8) else RentalSuccessBackground,
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            RentalCard {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    RentalDetailRow("Mã xe", verified.vehicleCode)
                    RentalDetailRow("Trạm nhận", verified.station.name)
                    RentalDetailRow("Pin", "${verified.batteryPercent ?: "--"}%")
                    HorizontalDivider(color = ScreenBorder)
                    if (verified.holdFeeVnd > 0) {
                        RentalDetailRow("Phí giữ xe", FormatUtils.vnd(verified.holdFeeVnd))
                    }
                    RentalDetailRow(
                        "Giá thuê",
                        "${FormatUtils.vnd(verified.ratePerUnitVnd)} / ${verified.billingUnitMinutes} phút"
                    )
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
