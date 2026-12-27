package com.example.ridego.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridego.R
import com.example.ridego.ui.theme.RideGoTheme

@Composable
fun NetworkErrorScreen(onRetry: () -> Unit = { logScreenClick("Lỗi mạng", "Thử lại") }) {
    ScreenFrame(title = "RideGo") { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .background(ScreenTint, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ridego_icon_wifi_off),
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = ScreenMuted
                    )
                }
                Text(
                    text = "Không có kết nối mạng",
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Kiểm tra Wi-Fi hoặc dữ liệu di động. RideGo sẽ tự kết nối lại khi có mạng.",
                    modifier = Modifier.widthIn(max = 265.dp),
                    color = ScreenMuted,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )
                ScreenButton(
                    text = "Thử lại",
                    onClick = onRetry,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .widthIn(min = 175.dp)
                )
            }
        }
    }
}

@Preview(name = "17 Lỗi mạng", showBackground = true, widthDp = 393, heightDp = 873)
@Composable
private fun NetworkErrorScreenPreview() {
    RideGoTheme(darkTheme = false, dynamicColor = false) {
        NetworkErrorScreen()
    }
}
