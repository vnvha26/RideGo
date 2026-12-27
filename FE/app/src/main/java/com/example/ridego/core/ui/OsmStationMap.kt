package com.example.ridego.core.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ridego.R
import com.example.ridego.core.location.MapLocationProvider
import com.example.ridego.feature.catalog.data.Station
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourcePolicy
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.mylocation.IMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

internal const val DEFAULT_HUST_LAT = 21.0044
internal const val DEFAULT_HUST_LNG = 105.8450

internal fun stationAvailabilityColorInt(available: Int): Int = when {
    available >= 4 -> 0xFF00796B.toInt() // Xanh ngọc: còn nhiều xe
    available >= 1 -> 0xFFEF6C00.toInt() // Cam: sắp hết, còn 1-3 xe
    else -> 0xFF78909C.toInt()           // Xám: hết xe
}

// QUAN TRỌNG: không đổi lại thành TileSourceFactory.MAPNIK, bản đồ sẽ bị "403 Access blocked".
// MAPNIK có cờ FLAG_USER_AGENT_NORMALIZED nên bỏ qua userAgentValue và gửi "com.example.ridego/1".
// Tên "RideGoOsm" riêng để không dùng lại các ô bản đồ lỗi đã lưu trong cache của "Mapnik".
private val RideGoTileSource = XYTileSource(
    "RideGoOsm",
    0,
    19,
    256,
    ".png",
    arrayOf("https://tile.openstreetmap.org/"),
    "© OpenStreetMap contributors",
    TileSourcePolicy(
        2,
        TileSourcePolicy.FLAG_NO_BULK or
            TileSourcePolicy.FLAG_NO_PREVENTIVE or
            TileSourcePolicy.FLAG_USER_AGENT_MEANINGFUL
    )
)

/** Tạo bản đồ theo kiểu chung của RideGo. interactive = false: không nhận chạm, dùng cho bản đồ chỉ để xem. */
internal fun createRideGoMapView(context: Context, interactive: Boolean = true): MapView {
    val prefs = context.getSharedPreferences("osmdroid_prefs", Context.MODE_PRIVATE)
    Configuration.getInstance().load(context, prefs)
    Configuration.getInstance().userAgentValue = "RideGoHustApp/1.0"

    val mapView = object : MapView(context) {
        override fun dispatchTouchEvent(event: MotionEvent): Boolean =
            interactive && super.dispatchTouchEvent(event)
    }
    return mapView.apply {
        setTileSource(RideGoTileSource)
        // Tên đường to, sắc nét theo mật độ màn hình
        isTilesScaledToDpi = true
        setMultiTouchControls(true)
        // Ẩn nút zoom +/- mặc định của osmdroid
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        // Phóng ô bản đồ thêm 25%: chữ to hơn và mật độ chi tiết thưa hơn
        tilesScaleFactor = 1.25f
        // Làm nhạt màu và giảm tương phản để tên quán, ngõ nhỏ chìm xuống, marker nổi lên
        val mutedMatrix = ColorMatrix().apply { setSaturation(0.15f) }
        val softenMatrix = ColorMatrix(
            floatArrayOf(
                0.68f, 0f, 0f, 0f, 80f,
                0f, 0.68f, 0f, 0f, 80f,
                0f, 0f, 0.68f, 0f, 80f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        mutedMatrix.postConcat(softenMatrix)
        overlayManager.tilesOverlay.setColorFilter(ColorMatrixColorFilter(mutedMatrix))

        // OSM chỉ vẽ dày đặc tên cửa hàng từ mức 17 trở lên, nên dừng ngay trước mức đó
        minZoomLevel = 11.5
        maxZoomLevel = 16.9
        controller.setZoom(13.0)
        controller.setCenter(GeoPoint(DEFAULT_HUST_LAT, DEFAULT_HUST_LNG))
    }
}

/** Đường khách đã đi: viền trắng phía dưới, nét xanh ngọc phía trên. */
internal fun createTraveledLines(view: MapView, points: List<GeoPoint>): List<Polyline> {
    val density = view.resources.displayMetrics.density
    return listOf(0xDDFFFFFF.toInt() to 8.5f, 0xFF00796B.toInt() to 5f).map { (lineColor, widthDp) ->
        Polyline(view).apply {
            setPoints(points)
            infoWindow = null
            outlinePaint.color = lineColor
            outlinePaint.strokeWidth = widthDp * density
            outlinePaint.strokeCap = Paint.Cap.ROUND
            outlinePaint.strokeJoin = Paint.Join.ROUND
        }
    }
}

@Composable
fun OsmStationMap(
    stations: List<Station>,
    selectedStationId: String? = null,
    routePoints: List<GeoPoint> = emptyList(),
    isRouteFallback: Boolean = false,
    // Đường khách đã đi trong chuyến hiện tại
    traveledPoints: List<GeoPoint> = emptyList(),
    onMarkerSelected: (Station) -> Unit = {},
    onUserLocationChanged: (lat: Double, lng: Double) -> Unit = { _, _ -> },
    // Gọi liên tục mỗi khi GPS có vị trí mới (khác onUserLocationChanged chỉ gọi khi mở bản đồ / bấm nút)
    onLiveLocation: (Location) -> Unit = {},
    controlsBottomPadding: Dp = 16.dp,
    attributionBottomPadding: Dp = controlsBottomPadding,
    modifier: Modifier = Modifier
) {
    if (LocalInspectionMode.current) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(ScreenTint),
            contentAlignment = Alignment.Center
        ) {
            Text("Bản đồ OpenStreetMap (chạy trên máy ảo để xem)", color = ScreenMuted, fontSize = 13.sp)
        }
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCenteredOnInitialLoad by remember { mutableStateOf(false) }

    var hasLocationPermission by remember { mutableStateOf(hasPreciseLocationPermission(context)) }
    // Khách bấm nút vị trí khi chưa cấp quyền: bị từ chối thì mở Cài đặt để khách tự bật
    var askedFromButton by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasLocationPermission = hasPreciseLocationPermission(context)
        if (!hasLocationPermission && askedFromButton) {
            showToast(context, "Hãy cho phép RideGo dùng Vị trí và bật \"Vị trí chính xác\"")
            openAppSettings(context)
        }
        askedFromButton = false
    }

    LaunchedEffect(Unit) {
        if (!hasLocationPermission) permissionLauncher.launch(LOCATION_PERMISSIONS)
    }

    val mapView = remember { createRideGoMapView(context) }

    val currentOnLiveLocation by rememberUpdatedState(onLiveLocation)
    val currentOnUserLocationChanged by rememberUpdatedState(onUserLocationChanged)
    var hasLiveLocation by remember { mutableStateOf(false) }
    // Đã bấm nút vị trí nhưng chưa bắt được GPS: có vị trí là đưa bản đồ tới
    var centerOnNextLocation by remember { mutableStateOf(false) }
    val myLocationOverlay = remember(mapView) {
        object : MyLocationNewOverlay(MapLocationProvider(context), mapView) {
            override fun onLocationChanged(location: Location?, source: IMyLocationProvider?) {
                super.onLocationChanged(location, source)
                if (location == null) return
                // Android có thể gọi hàm này ngoài luồng giao diện
                mapView.post {
                    currentOnLiveLocation(location)
                    if (!hasLiveLocation) {
                        // Vị trí thật đầu tiên: tính lại khoảng cách tới các trạm
                        hasLiveLocation = true
                        currentOnUserLocationChanged(location.latitude, location.longitude)
                    }
                    if (centerOnNextLocation) {
                        centerOnNextLocation = false
                        mapView.controller.animateTo(GeoPoint(location), 15.0, 450L)
                    }
                }
            }
        }.apply {
            val blueDot = createBlueLocationDotBitmap(context)
            val blueArrow = createBlueLocationArrowBitmap(context)
            setPersonIcon(blueDot)
            setDirectionIcon(blueArrow)
            setPersonAnchor(0.5f, 0.5f)
            setDirectionAnchor(0.5f, 0.5f)
        }
    }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            if (!mapView.overlays.contains(myLocationOverlay)) {
                mapView.overlays.add(myLocationOverlay)
            }
            myLocationOverlay.enableMyLocation()
            getLastKnownGeoPoint(context)?.let { pt ->
                onUserLocationChanged(pt.latitude, pt.longitude)
            }
        }
    }

    // Khi có đường đi bộ -> tự động căn khung camera để thấy trọn lộ trình phía trên bottom sheet
    LaunchedEffect(routePoints) {
        if (routePoints.size >= 2) {
            val rawBox = BoundingBox.fromGeoPoints(routePoints)
            val latSpan = (rawBox.latNorth - rawBox.latSouth).coerceAtLeast(0.0025)
            val lonSpan = (rawBox.lonEast - rawBox.lonWest).coerceAtLeast(0.0025)
            if (latSpan < 1.0 && lonSpan < 1.0) {
                // Đẩy khung xuống phía nam một chút để lộ trình nằm gọn ở phần bản đồ phía trên bottom sheet
                val paddedBox = BoundingBox(
                    rawBox.latNorth + latSpan * 0.25,
                    rawBox.lonEast + lonSpan * 0.20,
                    rawBox.latSouth - latSpan * 0.65,
                    rawBox.lonWest - lonSpan * 0.20
                )
                val borderPx = (36 * context.resources.displayMetrics.density).toInt()
                mapView.zoomToBoundingBox(paddedBox, true, borderPx)
            }
        }
    }

    // Khi chọn trạm mà chưa có đường đi -> đưa camera về trạm đó
    LaunchedEffect(selectedStationId, stations) {
        if (routePoints.size >= 2) return@LaunchedEffect
        val target = stations.firstOrNull { it.id == selectedStationId } ?: return@LaunchedEffect
        mapView.controller.animateTo(GeoPoint(target.latitude, target.longitude))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    mapView.onResume()
                    // osmdroid tắt định vị khi rời app mà không tự bật lại, nên phải bật lại ở đây
                    hasLocationPermission = hasPreciseLocationPermission(context)
                    if (hasLocationPermission) myLocationOverlay.enableMyLocation()
                }
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            update = { view ->
                view.overlays.removeAll { it is Marker || it is Polyline }

                // Chèn xuống dưới cùng để chấm vị trí của khách và các marker nổi lên trên
                if (traveledPoints.size >= 2) {
                    view.overlays.addAll(0, createTraveledLines(view, traveledPoints))
                }

                // Vẽ đường đi bộ trước để nằm dưới các marker trạm
                if (routePoints.size >= 2) {
                    val density = context.resources.displayMetrics.density
                    val casingLine = Polyline(view).apply {
                        setPoints(routePoints)
                        infoWindow = null
                        outlinePaint.color = 0xDDFFFFFF.toInt()
                        outlinePaint.strokeWidth = 8.5f * density
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                        outlinePaint.strokeJoin = Paint.Join.ROUND
                    }
                    val routeLine = Polyline(view).apply {
                        setPoints(routePoints)
                        infoWindow = null
                        outlinePaint.color = 0xFF1976D2.toInt()
                        outlinePaint.strokeWidth = 5f * density
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                        outlinePaint.strokeJoin = Paint.Join.ROUND
                        if (isRouteFallback) {
                            outlinePaint.pathEffect = DashPathEffect(
                                floatArrayOf(14f * density, 10f * density),
                                0f
                            )
                        }
                    }
                    view.overlays.add(casingLine)
                    view.overlays.add(routeLine)
                }

                // Vẽ marker không chọn trước, marker đang chọn sau cùng để luôn nổi lên trên
                val ordered = stations.sortedBy { it.id == selectedStationId }
                ordered.forEach { station ->
                    val isSelected = station.id == selectedStationId
                    val markerIcon = createStationMarkerDrawable(
                        context = context,
                        count = station.availableVehicles,
                        isSelected = isSelected
                    )
                    // Dưới mũi nhọn còn một khoảng trống cho bóng đổ, trừ đi để mũi chỉ đúng vị trí trạm
                    val tipPadding = markerHaloPadding(context, isSelected)
                    val marker = Marker(view).apply {
                        position = GeoPoint(station.latitude, station.longitude)
                        setAnchor(Marker.ANCHOR_CENTER, 1f - tipPadding / markerIcon.intrinsicHeight)
                        // Tắt bong bóng InfoWindow cũ của osmdroid -> nối thẳng vào card bên dưới
                        infoWindow = null
                        icon = markerIcon
                        setOnMarkerClickListener { _, _ ->
                            onMarkerSelected(station)
                            true
                        }
                    }
                    view.overlays.add(marker)
                }

                if (!hasCenteredOnInitialLoad && stations.isNotEmpty()) {
                    hasCenteredOnInitialLoad = true
                    val first = stations.first()
                    view.controller.setCenter(GeoPoint(first.latitude, first.longitude))
                }
                view.invalidate()
            },
            modifier = Modifier.fillMaxSize()
        )

        // Ghi nguồn bản đồ (OSM bắt buộc), đặt phía trên bottom sheet để không bị che
        Text(
            text = "© OpenStreetMap contributors",
            color = ScreenInk,
            fontSize = 10.sp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = attributionBottomPadding)
                .background(Color.White.copy(alpha = 0.8f), CircleShape)
                .padding(horizontal = 8.dp, vertical = 2.dp)
        )

        // Nút "Vị trí của tôi" ở góc phải phía trên bottom sheet
        Surface(
            onClick = {
                val locationManager = context.getSystemService(LocationManager::class.java)
                when {
                    !hasLocationPermission -> {
                        askedFromButton = true
                        permissionLauncher.launch(LOCATION_PERMISSIONS)
                    }
                    !LocationManagerCompat.isLocationEnabled(locationManager) -> {
                        showToast(context, "Hãy bật Vị trí (GPS) trên điện thoại")
                        openSettings(context, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    }
                    else -> {
                        // Bật lại phòng khi GPS vừa được mở từ thanh cài đặt nhanh
                        if (!hasLiveLocation) myLocationOverlay.enableMyLocation()
                        val known = myLocationOverlay.myLocation ?: getLastKnownGeoPoint(context)
                        if (known != null) {
                            mapView.controller.animateTo(known, 15.0, 450L)
                            onUserLocationChanged(known.latitude, known.longitude)
                        } else {
                            showToast(context, "Đang tìm vị trí của bạn...")
                        }
                        centerOnNextLocation = !hasLiveLocation
                    }
                }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = controlsBottomPadding)
                .size(46.dp),
            shape = CircleShape,
            color = Color.White,
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, ScreenBorder)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.settings_location),
                    contentDescription = "Vị trí của tôi",
                    tint = ScreenTeal,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

// Từ Android 12 phải xin cả hai quyền cùng lúc thì hệ thống mới hỏi được vị trí chính xác
private val LOCATION_PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION
)

internal fun hasPreciseLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

/** Mở trang quyền của RideGo trong Cài đặt, dùng khi khách đã từ chối nên hệ thống không hỏi lại nữa. */
internal fun openAppSettings(context: Context) = openSettings(
    context,
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
)

/** Mở trang thông báo của RideGo trong Cài đặt. */
internal fun openNotificationSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        openSettings(
            context,
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        )
    } else {
        openAppSettings(context)
    }
}

private fun showToast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}

private fun openSettings(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent) }
}

@SuppressLint("MissingPermission")
private fun getLastKnownGeoPoint(context: Context): GeoPoint? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = lm.getProviders(true)
    val best = providers.mapNotNull { provider ->
        try {
            lm.getLastKnownLocation(provider)
        } catch (_: Exception) {
            null
        }
    }.maxByOrNull { it.time } ?: return null
    return GeoPoint(best.latitude, best.longitude)
}

private fun markerHaloPadding(context: Context, isSelected: Boolean): Float =
    (if (isSelected) 7f else 3f) * context.resources.displayMetrics.density

private fun createStationMarkerDrawable(
    context: Context,
    count: Int,
    isSelected: Boolean
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val scale = if (isSelected) 1.18f else 1.0f
    val circleRadius = 17f * density * scale
    val pointerHeight = 9f * density * scale
    val haloPad = markerHaloPadding(context, isSelected)

    val width = ((circleRadius + haloPad) * 2f).toInt().coerceAtLeast(1)
    val height = (haloPad * 2f + circleRadius * 2f + pointerHeight).toInt().coerceAtLeast(1)

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val cx = width / 2f
    val cy = haloPad + circleRadius
    val fillColor = stationAvailabilityColorInt(count)

    // Vòng sáng khi marker đang được chọn
    if (isSelected) {
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (fillColor and 0x00FFFFFF) or 0x44000000
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, circleRadius + 5f * density, haloPaint)
    }

    // Mũi nhọn phía dưới giọt nước
    val tipY = cy + circleRadius + pointerHeight
    val pointerPath = Path().apply {
        moveTo(cx - circleRadius * 0.48f, cy + circleRadius * 0.70f)
        lineTo(cx, tipY)
        lineTo(cx + circleRadius * 0.48f, cy + circleRadius * 0.70f)
        close()
    }

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
        setShadowLayer(3f * density, 0f, 1.5f * density, 0x40000000)
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
    }

    canvas.drawPath(pointerPath, fillPaint)
    canvas.drawCircle(cx, cy, circleRadius, fillPaint)
    canvas.drawCircle(cx, cy, circleRadius - 1f * density, strokePaint)

    // Số xe trống in đậm màu trắng ở giữa
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 14f * density * scale
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(count.toString(), cx, textY, textPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createBlueLocationDotBitmap(context: Context): Bitmap {
    val d = context.resources.displayMetrics.density
    val size = (32f * d).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val c = size / 2f

    // Vòng hào quang xanh dương nhạt
    canvas.drawCircle(
        c, c, 14f * d,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x331976D2 }
    )
    // Viền trắng
    canvas.drawCircle(
        c, c, 9f * d,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    )
    // Chấm xanh dương ở giữa
    canvas.drawCircle(
        c, c, 6.5f * d,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1976D2.toInt() }
    )
    return bitmap
}

private fun createBlueLocationArrowBitmap(context: Context): Bitmap {
    val d = context.resources.displayMetrics.density
    val size = (36f * d).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val c = size / 2f

    val arrow = Path().apply {
        moveTo(c, 4f * d)
        lineTo(size - 6f * d, size - 6f * d)
        lineTo(c, size - 12f * d)
        lineTo(6f * d, size - 6f * d)
        close()
    }
    canvas.drawPath(
        arrow,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1976D2.toInt()
            style = Paint.Style.FILL
        }
    )
    canvas.drawPath(
        arrow,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2f * d
            strokeJoin = Paint.Join.ROUND
        }
    )
    return bitmap
}
