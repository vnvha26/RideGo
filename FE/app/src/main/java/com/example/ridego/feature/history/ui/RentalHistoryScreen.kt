package com.example.ridego.feature.history.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridego.core.ui.*
import com.example.ridego.core.util.FormatUtils
import com.example.ridego.feature.catalog.ui.formatDistance
import com.example.ridego.feature.history.data.HistoryItem

private const val HISTORY_TITLE = "Lịch sử thuê xe"

@Composable
fun RentalHistoryScreen(
    items: List<HistoryItem> = emptyList(),
    selectedFilter: String = "all",
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onSelectFilter: (String) -> Unit = {},
    onRefresh: () -> Unit = {},
    onTripClick: (HistoryItem) -> Unit = {},
    onPayHoldFee: (HistoryItem) -> Unit = {},
    onSelectTab: (String) -> Unit = { logScreenClick("Lịch sử", it) }
) {
    ScreenFrame(
        title = HISTORY_TITLE,
        actions = {
            IconButton(onClick = onRefresh) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Làm mới", tint = ScreenInk)
            }
        },
        bottomBar = { RideBottomBar(selected = "Lịch sử", onSelectTab = onSelectTab) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            RentalHistoryFilters(
                selectedFilter = selectedFilter,
                onSelectFilter = onSelectFilter
            )

            when {
                isLoading && items.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ScreenTeal)
                    }
                }
                errorMessage != null && items.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(errorMessage, color = Color(0xFFC62828), fontSize = 14.sp, textAlign = TextAlign.Center)
                        TextButton(onClick = onRefresh) {
                            Text("Thử lại", color = ScreenTeal, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                items.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Chưa có lịch sử chuyến đi nào",
                            color = ScreenMuted,
                            fontSize = 14.sp
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(items, key = { "${it.itemType}_${it.id}" }) { item ->
                            RentalHistoryCard(
                                item = item,
                                onClick = {
                                    if (item.isReservation) onPayHoldFee(item) else onTripClick(item)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RentalHistoryFilters(
    selectedFilter: String,
    onSelectFilter: (String) -> Unit
) {
    val filters = listOf(
        "all" to "Tất cả",
        "unpaid" to "Chưa thanh toán",
        "completed" to "Hoàn thành",
        "cancelled" to "Đã hủy"
    )
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for ((key, label) in filters) {
            val selected = selectedFilter == key
            val shape = RoundedCornerShape(8.dp)
            Text(
                text = label,
                color = if (selected) Color(0xFF004D40) else ScreenInk,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier
                    .clip(shape)
                    .background(if (selected) Color(0xFFB2DFDB) else Color.White)
                    .border(1.dp, if (selected) Color.Transparent else ScreenBorder, shape)
                    .clickable(role = Role.Button) { onSelectFilter(key) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun RentalHistoryCard(
    item: HistoryItem,
    onClick: () -> Unit
) {
    val isTrip = item.itemType == "trip"
    val isUnpaid = item.isUnpaid
    val isCompleted = isTrip && item.status == "completed" && !isUnpaid
    val statusLabel = when {
        isUnpaid && item.isReservation -> "Chưa trả phí giữ xe"
        isUnpaid -> "Chưa thanh toán"
        isCompleted -> "Hoàn thành"
        item.cancelledBySystem -> "Xe bảo trì · Miễn phí"
        item.status == "expired" -> "Hết hạn giữ"
        else -> "Đã hủy"
    }
    val routeText = if (item.returnStationName != null) {
        "${item.pickupStationName} → ${item.returnStationName}"
    } else {
        item.pickupStationName
    }

    Card(
        onClick = onClick,
        enabled = isTrip || isUnpaid,
        modifier = Modifier.fillMaxWidth().cardShadow(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (isUnpaid) RentalUnpaid.copy(alpha = 0.5f) else ScreenBorder),
        colors = CardDefaults.cardColors(
            containerColor = Color.White,
            disabledContainerColor = Color.White
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isUnpaid) UnpaidMark()
                Text(
                    text = FormatUtils.formatDateTimeShort(item.occurredAt),
                    modifier = Modifier.weight(1f),
                    color = ScreenMuted,
                    fontSize = 12.sp
                )
                Text(
                    text = statusLabel,
                    color = if (isCompleted) RentalSuccess else Color(0xFFC62828),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier
                        .background(
                            if (isCompleted) RentalSuccessBackground else Color(0xFFFBDAD9),
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            Text(
                text = routeText,
                color = ScreenInk,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${item.vehicleName} · ${item.vehicleCode}",
                    modifier = Modifier.weight(1f),
                    color = ScreenMuted,
                    fontSize = 12.sp
                )
                Text(
                    text = listOfNotNull(
                        FormatUtils.durationMinutes(item.durationMinutes),
                        item.distanceMeters?.let { formatDistance(it) }
                    ).joinToString(" · "),
                    color = ScreenMuted,
                    fontSize = 12.sp
                )
                Text(
                    text = FormatUtils.vnd(item.totalFeeVnd),
                    color = ScreenInk,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
