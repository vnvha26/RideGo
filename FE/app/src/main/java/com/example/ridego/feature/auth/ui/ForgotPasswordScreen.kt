package com.example.ridego.feature.auth.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridego.core.ui.RentalUnpaid
import com.example.ridego.core.ui.ScreenButton
import com.example.ridego.core.ui.ScreenFrame
import com.example.ridego.core.ui.ScreenMuted
import com.example.ridego.feature.auth.ui.components.OTP_LENGTH
import com.example.ridego.feature.auth.ui.components.OtpField
import com.example.ridego.feature.auth.ui.components.OtpSentText
import com.example.ridego.feature.auth.ui.components.RegularTextFiled
import com.example.ridego.feature.auth.ui.components.ResendCodeButton
import com.example.ridego.feature.auth.validation.validateEmail
import com.example.ridego.feature.auth.validation.validateRegisterPassword
import com.example.ridego.feature.auth.validation.validateRegisterPasswordAgain

@Composable
fun ForgotPasswordScreen(
    accountEmail: String? = null,
    isEnteringCode: Boolean = false,
    canResendAt: Long = 0L,
    isLoading: Boolean = false,
    serverError: String? = null,
    onSendCode: (email: String) -> Unit = {},
    onResetPassword: (email: String, code: String, password: String) -> Unit = { _, _, _ -> },
    onBack: () -> Unit = {}
) {
    var email by remember { mutableStateOf(accountEmail.orEmpty()) }
    var emailError by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var passwordAgain by remember { mutableStateOf("") }
    var passwordAgainError by remember { mutableStateOf<String?>(null) }

    ScreenFrame(
        title = when {
            isEnteringCode -> "Đặt mật khẩu mới"
            accountEmail != null -> "Đổi mật khẩu"
            else -> "Quên mật khẩu"
        },
        onBack = onBack
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!isEnteringCode) {
                Text(
                    text = if (accountEmail != null) {
                        "RideGo sẽ gửi mã 6 số tới $accountEmail để xác nhận là bạn."
                    } else {
                        "Nhập email đã đăng ký, RideGo sẽ gửi mã 6 số để bạn đặt lại mật khẩu."
                    },
                    color = ScreenMuted,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
                if (accountEmail == null) {
                    RegularTextFiled(
                        content = email,
                        onTextChange = {
                            email = it
                            emailError = null
                        },
                        label = "Email",
                        icon = Icons.Default.Email,
                        placeHolder = "Nhập email",
                        keyBoardType = KeyboardType.Email,
                        isLast = true,
                        errorMessage = emailError
                    )
                }
            } else {
                OtpSentText(
                    prefix = if (accountEmail != null) {
                        "Mã 6 số đã được gửi tới"
                    } else {
                        "Nếu email này đã đăng ký, mã 6 số đã được gửi tới"
                    },
                    email = email.trim()
                )
                OtpField(code = code, onCodeChange = { code = it }, isError = !serverError.isNullOrBlank(), isLast = false)
                ResendCodeButton(
                    canResendAt = canResendAt,
                    isLoading = isLoading,
                    onResend = {
                        code = ""
                        onSendCode(email.trim())
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                RegularTextFiled(
                    content = password,
                    onTextChange = {
                        password = it
                        passwordError = null
                    },
                    label = "Mật khẩu mới",
                    icon = Icons.Default.Lock,
                    placeHolder = "Tối thiểu 8 ký tự, có chữ hoa và số",
                    isPassword = true,
                    keyBoardType = KeyboardType.Password,
                    errorMessage = passwordError
                )
                RegularTextFiled(
                    content = passwordAgain,
                    onTextChange = {
                        passwordAgain = it
                        passwordAgainError = null
                    },
                    label = "Nhập lại mật khẩu mới",
                    icon = Icons.Default.Lock,
                    placeHolder = "Nhập lại mật khẩu mới",
                    isPassword = true,
                    keyBoardType = KeyboardType.Password,
                    isLast = true,
                    errorMessage = passwordAgainError
                )
            }

            if (!serverError.isNullOrBlank()) {
                Text(text = serverError, color = RentalUnpaid, fontSize = 14.sp)
            }

            ScreenButton(
                text = when {
                    isLoading -> "Đang xử lý..."
                    isEnteringCode -> "Đổi mật khẩu"
                    else -> "Gửi mã xác thực"
                },
                enabled = !isLoading && (!isEnteringCode || code.length == OTP_LENGTH),
                onClick = {
                    if (isEnteringCode) {
                        passwordError = validateRegisterPassword(password)
                        passwordAgainError = validateRegisterPasswordAgain(passwordAgain, password)
                        if (passwordError == null && passwordAgainError == null) {
                            onResetPassword(email.trim(), code, password)
                        }
                    } else {
                        emailError = validateEmail(email)
                        if (emailError == null) {
                            code = ""
                            onSendCode(email.trim())
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
