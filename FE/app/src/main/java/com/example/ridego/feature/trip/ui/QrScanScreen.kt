package com.example.ridego.feature.trip.ui

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.ridego.R
import com.example.ridego.core.location.PreciseLocation
import com.example.ridego.core.ui.*
import com.example.ridego.ui.theme.RideGoTheme
import kotlinx.coroutines.delay

private const val QrScanTag = "QrScanScreen"
private val QrScanBackground = Color(0xFF10201D)

private const val QR_PREFIX = "RIDEGO-QR-"

private const val FRAME_FRACTION = 0.72f

private const val MAX_LOCATION_ERROR_METERS = 100f
private const val LOCATION_TIMEOUT_MS = 15_000L

@Composable
fun QrScanScreen(
    isLoading: Boolean = false,
    suggestedCode: String? = null,
    onClose: () -> Unit = { logScreenClick(QrScanTag, "Đóng máy quét") },
    onSubmitCode: (code: String, latitude: Double, longitude: Double) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    val haptic = LocalHapticFeedback.current

    fun cameraGranted() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

    var hasPermission by remember { mutableStateOf(!isPreview && cameraGranted()) }
    var askedFromButton by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (!granted && askedFromButton) openAppSettings(context)
        askedFromButton = false
    }
    LaunchedEffect(Unit) {
        if (!hasPermission && !isPreview) permissionLauncher.launch(Manifest.permission.CAMERA)
    }
    LifecycleResumeEffect(Unit) {
        if (!isPreview) hasPermission = cameraGranted()
        onPauseOrDispose { }
    }

    val hasFlash = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) }
    var isTorchOn by remember { mutableStateOf(false) }
    var cameraFailed by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var manualCode by remember(suggestedCode) { mutableStateOf(suggestedCode.orEmpty()) }

    var notice by remember { mutableStateOf<String?>(null) }
    var noticeCount by remember { mutableIntStateOf(0) }
    fun showNotice(message: String) {
        notice = message
        noticeCount++
    }
    LaunchedEffect(noticeCount) {
        delay(3000L)
        notice = null
    }

    fun Location.isAccurateEnough() = !hasAccuracy() || accuracy <= MAX_LOCATION_ERROR_METERS
    var location by remember { mutableStateOf(PreciseLocation.recent?.takeIf { it.isAccurateEnough() }) }
    LifecycleResumeEffect(Unit) {
        val listener = LocationListenerCompat { fix ->
            if (fix.isAccurateEnough()) location = fix
        }
        if (!isPreview) PreciseLocation.start(context, listener, intervalMs = 1000L, useNetworkFallback = true)
        onPauseOrDispose { PreciseLocation.stop(context, listener) }
    }

    var pendingCode by remember { mutableStateOf<String?>(null) }
    var isSubmitted by remember { mutableStateOf(false) }

    fun accept(code: String) {
        if (hasPreciseLocationPermission(context)) {
            pendingCode = code
        } else {
            showNotice("Hãy cho phép Vị trí chính xác để thuê xe")
            openAppSettings(context)
        }
    }

    LaunchedEffect(pendingCode, location) {
        val code = pendingCode ?: return@LaunchedEffect
        val current = location ?: return@LaunchedEffect
        if (isSubmitted) return@LaunchedEffect
        isSubmitted = true
        onSubmitCode(code, current.latitude, current.longitude)
    }
    LaunchedEffect(pendingCode) {
        if (pendingCode == null) return@LaunchedEffect
        delay(LOCATION_TIMEOUT_MS)
        if (!isSubmitted) {
            pendingCode = null
            showNotice("Chưa xác định được vị trí. Hãy bật GPS rồi quét lại")
        }
    }

    fun onScanned(text: String) {
        if (pendingCode != null || isLoading || showManualDialog || notice != null) return
        val code = text.trim()
        if (!code.startsWith(QR_PREFIX, ignoreCase = true)) {
            showNotice("Đây không phải mã xe RideGo")
            return
        }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        accept(code)
    }

    val isBusy = isLoading || pendingCode != null

    Box(modifier = Modifier.fillMaxSize().background(QrScanBackground)) {
        val showCamera = hasPermission && !cameraFailed
        if (showCamera) {
            QrCameraPreview(
                isTorchOn = isTorchOn,
                onCode = ::onScanned,
                onCameraError = { cameraFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        }
        ScanFrameOverlay(isScanning = showCamera && !isBusy, modifier = Modifier.fillMaxSize())

        if (!showCamera) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(FRAME_FRACTION)
                    .aspectRatio(1f)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (cameraFailed) {
                        "Không mở được camera. Hãy đóng app khác đang dùng camera hoặc nhập mã xe bên dưới."
                    } else {
                        "RideGo cần quyền camera để quét mã trên xe."
                    },
                    color = Color.White,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )
                TextButton(
                    onClick = {
                        if (cameraFailed) {
                            cameraFailed = false
                        } else {
                            askedFromButton = true
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    }
                ) {
                    Text(
                        text = if (cameraFailed) "Thử lại" else "Cho phép camera",
                        color = Color(0xFF80CBC4),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        QrScanTopBar(onClose = onClose, modifier = Modifier.align(Alignment.TopCenter).systemBarsPadding()) {
            if (hasFlash && showCamera) {
                IconButton(
                    onClick = { isTorchOn = !isTorchOn },
                    modifier = Modifier.background(
                        if (isTorchOn) Color.White.copy(alpha = 0.3f) else Color.Transparent,
                        CircleShape
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ridego_scan_flash),
                        contentDescription = if (isTorchOn) "Tắt đèn pin" else "Bật đèn pin",
                        tint = if (isTorchOn) Color(0xFFFFD54F) else Color.White
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .systemBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = when {
                    isLoading || isSubmitted -> "Đang kiểm tra xe..."
                    pendingCode != null -> "Đang xác định vị trí của bạn..."
                    notice != null -> notice.orEmpty()
                    else -> "Đưa mã QR trên tay lái vào khung"
                },
                color = if (notice != null && !isBusy) Color(0xFFFFAB91) else Color.White,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (!suggestedCode.isNullOrBlank()) {
                Text(
                    text = "Xe bạn đang giữ: $suggestedCode",
                    color = Color(0xFF80CBC4),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }
            Box(modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                if (isBusy) {
                    CircularProgressIndicator(color = Color.White)
                } else {
                    Button(
                        onClick = { showManualDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xE62F3D3B),
                            contentColor = Color.White
                        )
                    ) {
                        Text("Nhập mã xe", fontSize = 14.sp)
                    }
                }
            }
        }
    }

    if (showManualDialog) {
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            title = { Text("Nhập mã xe", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Mã in ngay dưới hình QR trên tay lái, ví dụ EV-0012.",
                        fontSize = 13.sp,
                        color = ScreenMuted
                    )
                    OutlinedTextField(
                        value = manualCode,
                        onValueChange = { manualCode = it },
                        singleLine = true,
                        placeholder = { Text("EV-0012") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = manualCode.trim()
                        if (trimmed.isNotEmpty() && pendingCode == null) {
                            showManualDialog = false
                            accept(trimmed)
                        }
                    }
                ) {
                    Text("Xác nhận", color = ScreenTeal, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualDialog = false }) {
                    Text("Hủy", color = ScreenMuted)
                }
            }
        )
    }
}

@Composable
private fun ScanFrameOverlay(isScanning: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "qr_laser")
    val laserProgress by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laser_y"
    )

    Canvas(modifier = modifier) {
        val side = size.width * FRAME_FRACTION
        val topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f)
        val frame = Rect(topLeft, Size(side, side))
        val corner = CornerRadius(20.dp.toPx())

        val shade = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addRoundRect(RoundRect(frame, corner))
        }
        drawPath(shade, Color(0x99000000))
        drawRoundRect(
            color = Color.White,
            topLeft = topLeft,
            size = frame.size,
            cornerRadius = corner,
            style = Stroke(width = 3.dp.toPx())
        )
        if (isScanning) {
            val y = frame.top + side * laserProgress
            drawLine(
                color = Color(0xFF4DB6AC),
                start = Offset(frame.left + 16.dp.toPx(), y),
                end = Offset(frame.right - 16.dp.toPx(), y),
                strokeWidth = 3.dp.toPx()
            )
        }
    }
}

@Composable
private fun QrScanTopBar(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().height(60.dp).padding(horizontal = 4.dp)
    ) {
        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Đóng máy quét",
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
        Text(
            text = "Quét mã QR",
            color = Color.White,
            fontSize = 22.sp,
            lineHeight = 26.sp,
            modifier = Modifier.weight(1f)
        )
        actions()
    }
}

@Composable
internal fun QrScanFrame(
    screen: String,
    onClose: () -> Unit = { logScreenClick(screen, "Đóng máy quét") },
    content: @Composable ColumnScope.() -> Unit = {}
) {
    Column(
        modifier = Modifier.fillMaxSize().background(QrScanBackground).systemBarsPadding()
    ) {
        QrScanTopBar(onClose = onClose)
        content()
    }
}

@Preview(name = "10 Quét mã QR", widthDp = 360, heightDp = 800)
@Composable
private fun QrScanPreview() {
    RideGoTheme(darkTheme = false, dynamicColor = false) {
        QrScanScreen()
    }
}
