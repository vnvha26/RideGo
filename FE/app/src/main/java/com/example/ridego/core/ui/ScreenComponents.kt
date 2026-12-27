package com.example.ridego.core.ui

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridego.R

internal val ScreenBackground = Color(0xFFF6FAF9)
internal val ScreenTeal = Color(0xFF00796B)
internal val ScreenInk = Color(0xFF17211F)
internal val ScreenMuted = Color(0xFF5B6B68)
internal val ScreenBorder = Color(0xFFD5E0DE)
internal val ScreenTint = Color(0xFFEAF3F1)

internal fun Modifier.cardShadow(): Modifier = shadow(
    elevation = 5.dp,
    shape = RoundedCornerShape(16.dp),
    ambientColor = Color(0xFF004D40),
    spotColor = Color(0xFF004D40)
)

internal fun logScreenClick(screen: String, action: String) {
    Log.d("RideGo", "$screen - $action")
}

@Composable
internal fun ScreenFrame(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        containerColor = ScreenBackground,
        contentColor = ScreenInk,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                    .heightIn(min = 60.dp)
                    .padding(start = if (onBack == null) 20.dp else 4.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            color = ScreenMuted,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                actions()
            }
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
            ) {
                bottomBar()
            }
        },
        content = content
    )
}

@Composable
internal fun ScreenButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = ScreenTeal,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)
    ) {
        Text(text = text, fontSize = 16.sp)
    }
}

internal val LocalHasUnpaid = compositionLocalOf { false }

@Composable
internal fun RideBottomBar(
    selected: String,
    onSelectTab: (String) -> Unit = { logScreenClick(selected, it) }
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ScreenTint)
            .padding(top = 2.dp)
    ) {
        RideBottomTab("Trạm", selected, rememberVectorPainter(Icons.Outlined.LocationOn), onSelectTab)
        RideBottomTab("Lịch sử", selected, painterResource(R.drawable.ridego_icon_history), onSelectTab)
        RideBottomTab("Cài đặt", selected, rememberVectorPainter(Icons.Outlined.Settings), onSelectTab)
    }
}

@Composable
private fun RowScope.RideBottomTab(
    label: String,
    selected: String,
    icon: Painter,
    onSelectTab: (String) -> Unit
) {
    val isSelected = label == selected
    val tint = if (isSelected) ScreenInk else ScreenMuted
    Column(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 54.dp)
            .clickable(
                role = Role.Tab,
                onClick = {
                    logScreenClick(selected, label)
                    onSelectTab(label)
                }
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 56.dp, height = 28.dp)
                .background(
                    color = if (isSelected) Color(0xFFB2DFDB) else Color.Transparent,
                    shape = RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(painter = icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = tint)
            if (label == "Lịch sử" && LocalHasUnpaid.current) {
                UnpaidMark(modifier = Modifier.align(Alignment.TopEnd).padding(end = 7.dp), size = 15.dp)
            }
        }
        Text(
            text = label,
            color = tint,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            textAlign = TextAlign.Center,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
internal fun VehicleFilterButton() {
    IconButton(onClick = { logScreenClick("Danh sách xe", "Bộ lọc") }) {
        Icon(
            painter = painterResource(R.drawable.ridego_icon_filter),
            contentDescription = "Bộ lọc",
            modifier = Modifier.size(24.dp)
        )
    }
}
