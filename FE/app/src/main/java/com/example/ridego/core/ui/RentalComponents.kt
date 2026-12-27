package com.example.ridego.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val RentalSuccess = Color(0xFF2E7D32)
internal val RentalSuccessBackground = Color(0xFFDCEFDD)
internal val RentalUnpaid = Color(0xFFC62828)
internal val RentalUnpaidBackground = Color(0xFFFBDAD9)

@Composable
internal fun UnpaidMark(modifier: Modifier = Modifier, size: Dp = 20.dp) {
    Box(
        modifier = modifier.size(size).background(RentalUnpaid, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "!",
            color = Color.White,
            fontSize = (size.value * 0.7f).sp,
            lineHeight = (size.value * 0.8f).sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
internal fun UnpaidDialog(onPay: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        icon = { UnpaidMark(size = 48.dp) },
        title = { Text("Bạn còn khoản chưa thanh toán", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) },
        text = {
            Text(
                text = "Vui lòng thanh toán trước rồi mới đặt hoặc thuê xe mới.",
                color = ScreenMuted,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = onPay) {
                Text("Thanh toán", color = ScreenTeal, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Để sau", color = ScreenMuted)
            }
        }
    )
}

@Composable
internal fun RentalCard(color: Color = Color.White, content: @Composable () -> Unit) {
    val base = Modifier.fillMaxWidth()
    Surface(
        modifier = if (color == Color.White) base.cardShadow() else base,
        color = color,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ScreenBorder),
        content = content
    )
}

@Composable
internal fun RentalDetailRow(
    label: String,
    value: String,
    labelColor: Color = ScreenMuted,
    labelWeight: FontWeight = FontWeight.Normal,
    valueColor: Color = ScreenInk,
    valueWeight: FontWeight = FontWeight.Bold
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            color = labelColor,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = labelWeight,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = valueWeight,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.4f)
        )
    }
}

@Composable
internal fun RentalActions(
    screen: String,
    primary: String,
    secondary: String,
    secondaryColor: Color = ScreenTeal,
    onPrimaryClick: () -> Unit = { logScreenClick(screen, primary) },
    onSecondaryClick: () -> Unit = { logScreenClick(screen, secondary) }
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        ScreenButton(
            text = primary,
            onClick = onPrimaryClick,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(
            onClick = onSecondaryClick,
            border = BorderStroke(1.dp, secondaryColor),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            Text(secondary, color = secondaryColor, fontSize = 16.sp)
        }
    }
}

@Composable
internal fun PaymentSuccessDialog(amount: String, method: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        icon = {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = RentalSuccess,
                modifier = Modifier.size(56.dp)
            )
        },
        title = { Text("Thanh toán thành công", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) },
        text = {
            Text(
                text = "Bạn đã thanh toán $amount qua $method.\nCảm ơn bạn đã sử dụng RideGo!",
                color = ScreenMuted,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Đóng", color = ScreenTeal, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
internal fun TripReviewCard(
    tripId: String,
    sentRating: Int?,
    sentComment: String?,
    isSending: Boolean,
    onSubmit: (rating: Int, comment: String?) -> Unit
) {
    var rating by remember(tripId) { mutableIntStateOf(0) }
    var comment by remember(tripId) { mutableStateOf("") }
    val isSent = sentRating != null
    val shownRating = sentRating ?: rating

    RentalCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isSent) "Cảm ơn bạn đã đánh giá!" else "Chuyến đi của bạn thế nào?",
                color = ScreenInk,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Row {
                for (star in 1..5) {
                    IconButton(onClick = { rating = star }, enabled = !isSent && !isSending) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = "$star sao",
                            tint = if (star <= shownRating) Color(0xFFFFB300) else ScreenBorder,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }
            if (isSent) {
                if (!sentComment.isNullOrBlank()) {
                    Text("\"$sentComment\"", color = ScreenMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            } else if (rating > 0) {
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    placeholder = { Text("Góp ý cho RideGo (không bắt buộc)", fontSize = 14.sp) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
                OutlinedButton(
                    onClick = { onSubmit(rating, comment.trim().ifBlank { null }) },
                    enabled = !isSending,
                    border = BorderStroke(1.dp, ScreenTeal),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                ) {
                    Text(if (isSending) "Đang gửi..." else "Gửi đánh giá", color = ScreenTeal, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
internal fun PayHoldFeeDialog(
    vehicleText: String,
    amount: String,
    isPaying: Boolean,
    errorMessage: String?,
    onPay: (method: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedMethod by remember { mutableStateOf("vnpay") }
    AlertDialog(
        onDismissRequest = { if (!isPaying) onDismiss() },
        containerColor = Color.White,
        title = { Text("Thanh toán phí giữ xe", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RentalDetailRow("Xe đã giữ", vehicleText)
                RentalDetailRow("Phí giữ xe", amount, valueColor = ScreenTeal)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("vnpay" to "VNPay", "momo" to "Ví MoMo").forEach { (key, label) ->
                        val active = selectedMethod == key
                        Surface(
                            onClick = { selectedMethod = key },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) ScreenTint else Color.White,
                            border = BorderStroke(if (active) 2.dp else 1.dp, if (active) ScreenTeal else ScreenBorder)
                        ) {
                            Text(
                                text = label,
                                color = if (active) ScreenTeal else ScreenInk,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                    }
                }
                if (!errorMessage.isNullOrBlank()) {
                    Text(errorMessage, color = RentalUnpaid, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPay(selectedMethod) }, enabled = !isPaying) {
                Text(if (isPaying) "Đang xử lý..." else "Thanh toán ngay", color = ScreenTeal, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isPaying) {
                Text("Để sau", color = ScreenMuted)
            }
        }
    )
}
