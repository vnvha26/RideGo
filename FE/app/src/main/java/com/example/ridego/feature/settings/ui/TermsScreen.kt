package com.example.ridego.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridego.core.ui.*
import com.example.ridego.ui.theme.RideGoTheme

private val TERMS = listOf(
    "Thuê xe" to listOf(
        "Bạn cần đứng gần xe (trong khoảng 50 m) để quét mã và mở khóa.",
        "Mỗi tài khoản thuê một xe tại một thời điểm.",
        "Tiền thuê tính theo block thời gian, phần lẻ tính tròn một block. Giá từng xe hiện trước khi bạn xác nhận."
    ),
    "Giữ xe trước" to listOf(
        "Xe được giữ trong 10 phút.",
        "Phí giữ xe tính ngay khi bạn xác nhận, kể cả khi hủy hoặc để hết giờ.",
        "Bạn không mất phí nếu xe chuyển sang bảo trì trong lúc giữ.",
        "Vừa hủy hoặc để hết giờ một chiếc xe thì sau 30 phút mới giữ lại được chính xe đó.",
        "Hủy hoặc để hết giờ từ 3 lần trong 24 giờ thì tạm thời không giữ xe trước được trong 24 giờ."
    ),
    "Trả xe và thanh toán" to listOf(
        "Trả xe tại bất kỳ trạm RideGo nào, trong vòng 30 m quanh trạm.",
        "Thanh toán sau khi trả xe. Còn khoản chưa trả thì chưa đặt hoặc thuê xe mới được."
    ),
    "Dữ liệu của bạn" to listOf(
        "Vị trí được dùng để tìm trạm gần bạn, kiểm tra bạn đang đứng cạnh xe hoặc trạm, và ghi lại quãng đường trong chuyến đi.",
        "Khi đang thuê xe, RideGo vẫn ghi vị trí lúc bạn tắt màn hình và luôn có thông báo cho biết. Trả xe xong thì dừng.",
        "Đường đã đi được lưu cùng chuyến đi để bạn xem lại trong Lịch sử.",
        "Để tính khoảng cách và chỉ đường, vị trí của bạn được gửi tới dịch vụ bản đồ OSRM.",
        "Camera chỉ dùng để quét mã QR, không lưu ảnh.",
        "Email dùng để đăng nhập và nhận mã xác thực."
    )
)

@Composable
fun TermsScreen(onBack: () -> Unit = {}) {
    ScreenFrame(title = "Điều khoản & bảo mật", onBack = onBack) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TERMS.forEach { (title, rules) ->
                RentalCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(title, color = ScreenInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        rules.forEach { rule ->
                            Text("•  $rule", color = ScreenMuted, fontSize = 14.sp, lineHeight = 20.sp)
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Điều khoản", widthDp = 360, heightDp = 800)
@Composable
private fun TermsPreview() {
    RideGoTheme(darkTheme = false, dynamicColor = false) {
        TermsScreen()
    }
}
