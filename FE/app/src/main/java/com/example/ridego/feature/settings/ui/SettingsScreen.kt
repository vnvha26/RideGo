package com.example.ridego.feature.settings.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.ridego.R
import com.example.ridego.core.ui.*
import com.example.ridego.core.util.FormatUtils
import com.example.ridego.ui.theme.RideGoTheme

private const val SETTINGS_TITLE = "Cài đặt"

@Composable
fun SettingsScreen(
    userName: String = "Nguyễn Văn An",
    userEmail: String = "an.nguyen@email.com",
    userPhone: String? = "+84912345678",
    onSelectTab: (String) -> Unit = { logScreenClick(SETTINGS_TITLE, it) },
    onChangePassword: () -> Unit = {},
    onOpenTerms: () -> Unit = {},
    onLogout: () -> Unit = { logScreenClick(SETTINGS_TITLE, "Đăng xuất") }
) {
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    var showLogoutDialog by remember { mutableStateOf(false) }

    var locationStatus by remember { mutableStateOf("Đã cho phép") }
    var notificationStatus by remember { mutableStateOf("Đang bật") }
    LifecycleResumeEffect(Unit) {
        if (!isPreview) {
            locationStatus = locationStatusOf(context)
            notificationStatus =
                if (NotificationManagerCompat.from(context).areNotificationsEnabled()) "Đang bật" else "Đang tắt"
        }
        onPauseOrDispose { }
    }

    ScreenFrame(
        title = SETTINGS_TITLE,
        bottomBar = { RideBottomBar(selected = SETTINGS_TITLE, onSelectTab = onSelectTab) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsProfile(userName = userName, userEmail = userEmail, userPhone = userPhone)
                SettingsCard {
                    SettingsRow(
                        label = "Đổi mật khẩu",
                        icon = rememberVectorPainter(Icons.Outlined.Lock),
                        onClick = onChangePassword
                    )
                    SettingsRow(
                        label = "Vị trí",
                        icon = painterResource(R.drawable.settings_location),
                        value = locationStatus,
                        onClick = { openAppSettings(context) }
                    )
                    SettingsRow(
                        label = "Thông báo",
                        icon = painterResource(R.drawable.settings_notifications),
                        value = notificationStatus,
                        onClick = { openNotificationSettings(context) }
                    )
                }
                SettingsCard {
                    SettingsRow(
                        label = "Điều khoản & bảo mật",
                        icon = painterResource(R.drawable.settings_privacy),
                        onClick = onOpenTerms
                    )
                    SettingsRow(label = "Phiên bản 1.0", icon = painterResource(R.drawable.settings_info))
                }
            }
            LogoutButton(onLogout = { showLogoutDialog = true })
        }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Đăng xuất?", fontWeight = FontWeight.Bold) },
            text = { Text("Bạn có chắc muốn đăng xuất khỏi tài khoản $userEmail?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        onLogout()
                    }
                ) {
                    Text("Đăng xuất", color = Color(0xFFC62828), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("Hủy", color = ScreenMuted)
                }
            }
        )
    }
}

private fun locationStatusOf(context: Context): String {
    fun granted(name: String) =
        ContextCompat.checkSelfPermission(context, name) == PackageManager.PERMISSION_GRANTED
    return when {
        granted(Manifest.permission.ACCESS_FINE_LOCATION) -> "Đã cho phép"
        granted(Manifest.permission.ACCESS_COARSE_LOCATION) -> "Chỉ gần đúng"
        else -> "Chưa cho phép"
    }
}

@Composable
private fun SettingsProfile(userName: String, userEmail: String, userPhone: String?) {
    val initial = userName.trim().split(" ").lastOrNull()?.firstOrNull()?.uppercase() ?: "U"
    SettingsCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(56.dp).background(Color(0xFFB2DFDB), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(initial, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF004D40))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(userName, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = ScreenInk)
                Text(
                    text = userEmail,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    color = ScreenMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!userPhone.isNullOrBlank()) {
                    Text(FormatUtils.phoneVi(userPhone), fontSize = 13.sp, lineHeight = 17.sp, color = ScreenMuted)
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().cardShadow(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ScreenBorder),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        content = content
    )
}

@Composable
private fun SettingsRow(
    label: String,
    icon: Painter,
    value: String? = null,
    onClick: (() -> Unit)? = null
) {
    val clickModifier = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(clickModifier)
            .padding(start = 20.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painter = icon, contentDescription = null, tint = ScreenTeal, modifier = Modifier.size(22.dp))
        Text(
            text = label,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
            color = ScreenInk,
            fontSize = 16.sp,
            lineHeight = 20.sp
        )
        if (value != null) {
            Text(value, fontSize = 13.sp, color = ScreenMuted)
        }
        if (onClick != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = ScreenMuted,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun LogoutButton(onLogout: () -> Unit) {
    val logoutColor = Color(0xFFC62828)
    OutlinedButton(
        onClick = onLogout,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 48.dp),
        shape = CircleShape,
        border = BorderStroke(1.dp, logoutColor)
    ) {
        Icon(
            painter = painterResource(R.drawable.settings_logout),
            contentDescription = null,
            tint = logoutColor,
            modifier = Modifier.size(20.dp)
        )
        Text("Đăng xuất", color = logoutColor, fontSize = 16.sp, modifier = Modifier.padding(start = 16.dp))
    }
}

@Preview(name = "16 Cài đặt", showBackground = true, showSystemUi = true, widthDp = 360, heightDp = 800)
@Composable
private fun SettingsPreview() {
    RideGoTheme(darkTheme = false, dynamicColor = false) {
        SettingsScreen()
    }
}
