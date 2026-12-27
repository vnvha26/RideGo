package com.example.ridego.feature.auth.ui

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridego.R
import com.example.ridego.core.ui.ScreenButton
import com.example.ridego.core.ui.ScreenFrame
import com.example.ridego.feature.auth.ui.components.OTP_LENGTH
import com.example.ridego.feature.auth.ui.components.OtpField
import com.example.ridego.feature.auth.ui.components.OtpSentText
import com.example.ridego.feature.auth.ui.components.RegularTextFiled
import com.example.ridego.feature.auth.ui.components.ResendCodeButton
import com.example.ridego.feature.auth.validation.validateEmail
import com.example.ridego.feature.auth.validation.validateNumberPhone
import com.example.ridego.feature.auth.validation.validateRegisterPassword
import com.example.ridego.feature.auth.validation.validateRegisterPasswordAgain
import com.example.ridego.ui.theme.LabelColor
import com.example.ridego.ui.theme.PrimaryColor

@Composable
fun RegisterScreen(
    isLoading: Boolean = false,
    serverError: String? = null,
    isEnteringCode: Boolean = false,
    canResendAt: Long = 0L,
    onSendCode: (email: String, phone: String) -> Unit = { _, _ -> },
    onRegisterSubmit: (fullName: String, email: String, phone: String, password: String, code: String) -> Unit =
        { _, _, _, _, _ -> },
    onBackToForm: () -> Unit = {},
    onBackToLogin: () -> Unit = {}
) {
    var fullname by remember { mutableStateOf("") }
    var fullnameError by remember { mutableStateOf<String?>(null) }
    var email by remember { mutableStateOf("") }
    var emailError by remember { mutableStateOf<String?>(null) }
    var phoneNumber by remember { mutableStateOf("") }
    var phoneNumberError by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var passwordAgain by remember { mutableStateOf("") }
    var passwordAgainError by remember { mutableStateOf<String?>(null) }

    if (isEnteringCode) {
        VerifyEmailStep(
            email = email.trim(),
            canResendAt = canResendAt,
            isLoading = isLoading,
            serverError = serverError,
            onSubmit = { code ->
                onRegisterSubmit(fullname.trim(), email.trim(), phoneNumber.trim(), password, code)
            },
            onResend = { onSendCode(email.trim(), phoneNumber.trim()) },
            onBack = onBackToForm
        )
        return
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(
            space = 10.dp,
            alignment = Alignment.CenterVertically
        ),
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(26.dp)
    ) {
        Text(
            text = "Tạo tài khoản",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))

        RegularTextFiled(
            content = fullname,
            onTextChange = { newValue ->
                fullname = newValue
                fullnameError = null
            },
            label = "Họ và tên",
            icon = Icons.Default.AccountCircle,
            placeHolder = "Nhập họ và tên",
            isPassword = false,
            keyBoardType = KeyboardType.Text,
            errorMessage = fullnameError
        )

        RegularTextFiled(
            content = email,
            onTextChange = { newValue ->
                email = newValue
                emailError = null
            },
            label = "Email",
            icon = Icons.Default.Email,
            placeHolder = "Nhập email",
            isPassword = false,
            keyBoardType = KeyboardType.Email,
            errorMessage = emailError
        )

        RegularTextFiled(
            content = phoneNumber,
            onTextChange = { newValue ->
                phoneNumber = newValue
                phoneNumberError = null
            },
            label = "Số điện thoại",
            icon = Icons.Default.Phone,
            placeHolder = "Nhập số điện thoại",
            isPassword = false,
            keyBoardType = KeyboardType.Phone,
            errorMessage = phoneNumberError
        )

        RegularTextFiled(
            content = password,
            onTextChange = { newValue ->
                password = newValue
                passwordError = null
            },
            label = "Mật khẩu",
            icon = Icons.Default.Lock,
            placeHolder = "Nhập mật khẩu (tối thiểu 8 ký tự)",
            isPassword = true,
            keyBoardType = KeyboardType.Password,
            errorMessage = passwordError
        )

        RegularTextFiled(
            content = passwordAgain,
            onTextChange = { newValue ->
                passwordAgain = newValue
                passwordAgainError = null
            },
            label = "Nhập lại mật khẩu",
            icon = Icons.Default.Lock,
            placeHolder = "Nhập lại mật khẩu",
            isPassword = true,
            keyBoardType = KeyboardType.Password,
            isLast = true,
            errorMessage = passwordAgainError
        )

        if (!serverError.isNullOrBlank()) {
            Text(
                text = serverError,
                color = Color(0xFFC62828),
                fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth()
            )
        }

        SignUpButton(
            isLoading = isLoading,
            onLoginClick = {
                if (isLoading) return@SignUpButton
                fullnameError = if (fullname.isBlank()) "Vui lòng nhập họ và tên" else null
                emailError = validateEmail(email)
                phoneNumberError = validateNumberPhone(phoneNumber)
                passwordError = validateRegisterPassword(password)
                passwordAgainError = validateRegisterPasswordAgain(passwordAgain, password)

                if (fullnameError == null && emailError == null && phoneNumberError == null &&
                    passwordError == null && passwordAgainError == null
                ) {
                    onSendCode(email.trim(), phoneNumber.trim())
                }
            }
        )

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Đã có tài khoản? Đăng nhập",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = LabelColor,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(vertical = 8.dp)
                .clickable { onBackToLogin() }
        )
    }
}

@Composable
private fun VerifyEmailStep(
    email: String,
    canResendAt: Long,
    isLoading: Boolean,
    serverError: String?,
    onSubmit: (code: String) -> Unit,
    onResend: () -> Unit,
    onBack: () -> Unit
) {
    var code by remember { mutableStateOf("") }

    ScreenFrame(title = "Xác thực email", onBack = onBack) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            OtpSentText(prefix = "Nhập mã 6 số đã gửi tới", email = email)
            OtpField(code = code, onCodeChange = { code = it }, isError = !serverError.isNullOrBlank())
            if (!serverError.isNullOrBlank()) {
                Text(
                    text = serverError,
                    color = Color(0xFFC62828),
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            ScreenButton(
                text = if (isLoading) "Đang xử lý..." else "Hoàn tất đăng ký",
                onClick = { onSubmit(code) },
                enabled = code.length == OTP_LENGTH && !isLoading,
                modifier = Modifier.fillMaxWidth()
            )
            ResendCodeButton(
                canResendAt = canResendAt,
                isLoading = isLoading,
                onResend = {
                    code = ""
                    onResend()
                }
            )
        }
    }
}

@Composable
fun SignUpButton(
    isLoading: Boolean = false,
    onLoginClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (isLoading) PrimaryColor.copy(alpha = 0.6f) else PrimaryColor)
            .clickable(
                enabled = !isLoading,
                onClick = onLoginClick
            )
    ) {
        Text(
            text = if (isLoading) "Đang gửi mã..." else stringResource(R.string.sign_up),
            fontSize = 18.sp,
            fontWeight = FontWeight.Normal,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}