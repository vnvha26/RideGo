package com.example.ridego.feature.reservation.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridego.core.ui.*
import com.example.ridego.core.util.FormatUtils
import com.example.ridego.feature.reservation.data.Reservation
import kotlinx.coroutines.delay

private const val BookingSuccessTag = "BookingSuccessScreen"

private fun secondsUntil(time: Long): Int =
    ((time - SystemClock.elapsedRealtime() + 999) / 1000).toInt().coerceAtLeast(0)

@Composable
fun BookingSuccessScreen(
    reservation: Reservation,
    holdEndsAt: Long,
    isCancelling: Boolean = false,
    errorMessage: String? = null,
    onBack: () -> Unit = {},
    onScanQrClick: () -> Unit = {},
    onCancelConfirmed: () -> Unit = {},
    onExpired: () -> Unit = {}
) {
    var remainingSeconds by remember(holdEndsAt) { mutableIntStateOf(secondsUntil(holdEndsAt)) }
    var showCancelDialog by remember { mutableStateOf(false) }

    LaunchedEffect(holdEndsAt) {
        while (remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds = secondsUntil(holdEndsAt)
        }
        onExpired()
    }

    ScreenFrame(
        title = "Đặt xe thành công",
        onBack = onBack,
        bottomBar = {
            RentalActions(
                screen = BookingSuccessTag,
                primary = "Quét QR nhận xe",
                secondary = if (isCancelling) "Đang hủy..." else "Hủy đặt xe",
                secondaryColor = Color(0xFFC62828),
                onPrimaryClick = onScanQrClick,
                onSecondaryClick = { if (!isCancelling) showCancelDialog = true }
            )
        }
    ) { insets ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 24.dp, end = 16.dp, bottom = 8.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(88.dp).background(RentalSuccessBackground, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = RentalSuccess,
                    modifier = Modifier.size(46.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Đã giữ xe cho bạn",
                color = ScreenInk,
                fontSize = 24.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Đến trạm và quét QR trên xe để bắt đầu",
                color = ScreenMuted,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = FormatUtils.countdownMmSs(remainingSeconds),
                color = if (remainingSeconds <= 120) Color(0xFFC62828) else ScreenTeal,
                fontSize = 50.sp,
                lineHeight = 58.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "thời gian giữ xe còn lại",
                color = ScreenMuted,
                fontSize = 13.sp,
                lineHeight = 16.sp
            )
            Spacer(Modifier.height(16.dp))
            RentalCard {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    RentalDetailRow("Xe", "${reservation.vehicle.displayName} · ${reservation.vehicle.vehicleCode}")
                    RentalDetailRow("Trạm", reservation.station.name)
                    RentalDetailRow("Mã đặt", reservation.reservationCode)
                    if (reservation.holdFeeVnd > 0) {
                        RentalDetailRow("Phí giữ xe", FormatUtils.vnd(reservation.holdFeeVnd))
                    }
                    RentalDetailRow("Pin xe", "${reservation.vehicle.batteryPercent ?: "--"}%")
                }
            }
            if (!errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = errorMessage,
                    color = Color(0xFFC62828),
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("Hủy lượt giữ xe?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Bạn có chắc chắn muốn hủy giữ xe ${reservation.vehicle.vehicleCode}? " +
                        (if (reservation.holdFeeVnd > 0) "Phí giữ xe ${FormatUtils.vnd(reservation.holdFeeVnd)} vẫn phải trả. " else "") +
                        "Lưu ý: hủy hoặc để hết hạn 3 lần trong 24 giờ sẽ bị tạm khóa đặt chỗ.",
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelDialog = false
                        onCancelConfirmed()
                    }
                ) {
                    Text("Xác nhận hủy", color = Color(0xFFC62828), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) {
                    Text("Giữ lại", color = ScreenTeal)
                }
            }
        )
    }
}
