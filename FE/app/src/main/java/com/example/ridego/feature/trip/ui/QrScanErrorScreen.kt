package com.example.ridego.feature.trip.ui

import com.example.ridego.core.ui.*

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ridego.R
import com.example.ridego.ui.theme.RideGoTheme

private const val QrScanErrorTag = "QrScanErrorScreen"

@Composable
fun QrScanErrorScreen(
    errorMessage: String = "Mã vừa quét không phải mã xe EcoRide hoặc xe không thuộc đặt chỗ của bạn.",
    onClose: () -> Unit = { logScreenClick(QrScanErrorTag, "Đóng thông báo") },
    onRetry: () -> Unit = { logScreenClick(QrScanErrorTag, "Quét lại") }
) {
    QrScanFrame(screen = QrScanErrorTag, onClose = onClose)

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().padding(horizontal = 32.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, top = 24.dp, end = 16.dp, bottom = 8.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ridego_scan_warning),
                    contentDescription = null,
                    tint = Color(0xFFC62828),
                    modifier = Modifier.padding(end = 8.dp).size(36.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Không thể mở khóa xe",
                    color = ScreenInk,
                    fontSize = 23.sp,
                    lineHeight = 28.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = errorMessage,
                    color = ScreenMuted,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onClose) {
                        Text("Đóng", color = ScreenTeal, fontSize = 16.sp)
                    }
                    TextButton(onClick = onRetry) {
                        Text("Quét lại", color = ScreenTeal, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}

@Preview(name = "12 Mã QR không hợp lệ", widthDp = 360, heightDp = 800)
@Composable
private fun QrScanErrorPreview() {
    RideGoTheme(darkTheme = false, dynamicColor = false) {
        QrScanErrorScreen()
    }
}
