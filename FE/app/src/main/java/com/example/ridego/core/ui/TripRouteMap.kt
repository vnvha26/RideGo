package com.example.ridego.core.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ridego.R
import com.example.ridego.core.util.FormatUtils
import com.example.ridego.feature.catalog.ui.formatDistance
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

/**
 * Thẻ "Quãng đường đã đi" dùng ở màn trả xe và chi tiết lịch sử: số km và bản đồ nhỏ, chạm để xem toàn màn hình.
 * route là danh sách [vĩ độ, kinh độ]; không hiện gì với chuyến không ghi được GPS.
 */
@Composable
internal fun TraveledRouteCard(distanceMeters: Int?, durationMinutes: Int?, route: List<List<Double>>?) {
    if (distanceMeters == null) return
    val points = remember(route) {
        route.orEmpty().filter { it.size == 2 }.map { GeoPoint(it[0], it[1]) }
    }
    val distanceText = "khoảng ${formatDistance(distanceMeters)}"
    var isExpanded by remember { mutableStateOf(false) }

    RentalCard {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Quãng đường đã đi", color = ScreenInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(distanceText, color = ScreenTeal, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            if (points.size >= 2) {
                Box(modifier = Modifier.fillMaxWidth().height(180.dp).clipToBounds()) {
                    RouteMap(points = points, interactive = false, modifier = Modifier.fillMaxSize())
                    MapAttribution(Modifier.align(Alignment.BottomStart).padding(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.92f),
                        shadowElevation = 2.dp,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ridego_icon_expand),
                            contentDescription = null,
                            tint = ScreenInk,
                            modifier = Modifier.padding(6.dp).size(18.dp)
                        )
                    }
                    // Lớp trong suốt nhận chạm, vuốt trên bản đồ vẫn cuộn được trang
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(role = Role.Button, onClickLabel = "Xem bản đồ toàn màn hình") {
                                isExpanded = true
                            }
                    )
                }
            }
        }
    }

    if (isExpanded) {
        FullScreenRouteMap(
            points = points,
            caption = listOfNotNull(
                distanceText,
                durationMinutes?.let { FormatUtils.durationMinutes(it) }
            ).joinToString(" · "),
            onClose = { isExpanded = false }
        )
    }
}

@Composable
private fun FullScreenRouteMap(points: List<GeoPoint>, caption: String, onClose: () -> Unit) {
    // Nút Quay lại của điện thoại cũng gọi onDismissRequest
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(modifier = Modifier.fillMaxSize().background(ScreenTint)) {
            RouteMap(points = points, interactive = true, modifier = Modifier.fillMaxSize())
            Box(modifier = Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 6.dp,
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Đóng bản đồ", tint = ScreenInk)
                    }
                }
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(shape = CircleShape, color = ScreenTeal, shadowElevation = 6.dp) {
                        Text(
                            text = caption,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                        )
                    }
                    MapAttribution()
                }
            }
        }
    }
}

@Composable
private fun MapAttribution(modifier: Modifier = Modifier) {
    Text(
        text = "© OpenStreetMap contributors",
        color = ScreenInk,
        fontSize = 9.sp,
        modifier = modifier
            .background(Color.White.copy(alpha = 0.8f), CircleShape)
            .padding(horizontal = 6.dp, vertical = 1.dp)
    )
}

@Composable
private fun RouteMap(points: List<GeoPoint>, interactive: Boolean, modifier: Modifier = Modifier) {
    if (LocalInspectionMode.current) {
        Box(modifier.background(ScreenTint))
        return
    }
    key(points) {
        AndroidView(
            factory = { context -> createRouteMapView(context, points, interactive) },
            onRelease = { it.onDetach() },
            modifier = modifier
        )
    }
}

private fun createRouteMapView(context: Context, points: List<GeoPoint>, interactive: Boolean): MapView =
    createRideGoMapView(context, interactive).apply {
        // Bản đồ lớn cho phóng sâu hơn để thấy rõ từng ngõ
        if (interactive) maxZoomLevel = 18.5
        overlays.addAll(createTraveledLines(this, points))
        overlays.add(createDot(this, points.first(), 0xFF00796B.toInt()))
        overlays.add(createDot(this, points.last(), 0xFFC62828.toInt()))
        // Chỉ căn được khung hình sau khi bản đồ đã có kích thước
        addOnFirstLayoutListener { _, _, _, _, _ ->
            val borderDp = if (interactive) 72 else 28
            val border = (borderDp * resources.displayMetrics.density).toInt()
            zoomToBoundingBox(BoundingBox.fromGeoPoints(points), false, border, 16.9, null)
        }
    }

private fun createDot(view: MapView, point: GeoPoint, colorInt: Int): Marker {
    val density = view.resources.displayMetrics.density
    return Marker(view).apply {
        position = point
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        infoWindow = null
        // Chỉ để đánh dấu, chạm vào không mở bong bóng hay kéo bản đồ
        setOnMarkerClickListener { _, _ -> true }
        icon = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(colorInt)
            setStroke((2.5f * density).toInt(), android.graphics.Color.WHITE)
            setSize((16 * density).toInt(), (16 * density).toInt())
        }
    }
}
