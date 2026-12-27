package com.example.ridego.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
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
import com.example.ridego.ui.theme.RideGoTheme

@Composable
fun EmptyLoadingScreen() {
    ScreenFrame(
        title = "Danh sách xe",
        actions = { VehicleFilterButton() },
        bottomBar = { RideBottomBar(selected = "Trạm") }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(3) {
                VehicleLoadingCard()
            }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 36.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ridego_bicycle),
                        contentDescription = null,
                        modifier = Modifier.size(width = 58.dp, height = 44.dp),
                        tint = Color(0xFF879C98)
                    )
                    Text(
                        text = "Không có xe phù hợp",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Thử bỏ bớt bộ lọc để xem thêm xe",
                        color = ScreenMuted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun VehicleLoadingCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, ScreenBorder)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(90.dp)
                    .background(Color(0xFFE3ECEA), RoundedCornerShape(14.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(0.6f)
                        .height(15.dp)
                        .background(Color(0xFFE3ECEA), RoundedCornerShape(8.dp))
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.85f)
                        .height(10.dp)
                        .background(Color(0xFFECF3F1), RoundedCornerShape(5.dp))
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.4f)
                        .height(10.dp)
                        .background(Color(0xFFECF3F1), RoundedCornerShape(5.dp))
                )
            }
        }
    }
}

@Preview(name = "18 Trống và đang tải", showBackground = true, widthDp = 393, heightDp = 873)
@Composable
private fun EmptyLoadingScreenPreview() {
    RideGoTheme(darkTheme = false, dynamicColor = false) {
        EmptyLoadingScreen()
    }
}
