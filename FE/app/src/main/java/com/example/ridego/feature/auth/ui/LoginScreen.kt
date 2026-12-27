package com.example.ridego.feature.auth.ui

import android.util.Log
import com.example.ridego.ui.theme.LabelColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import com.example.ridego.R
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.example.ridego.feature.auth.ui.components.RegularTextFiled
import com.example.ridego.feature.auth.validation.validateEmail
import com.example.ridego.feature.auth.validation.validatePassword
import com.example.ridego.ui.theme.BorderColor
import com.example.ridego.ui.theme.PrimaryColor

@Composable
fun LoginScreen(
    isLoading: Boolean = false,
    serverError: String? = null,
    onLoginSubmit: (email: String, password: String) -> Unit = { _, _ -> },
    onNavigateToRegister: () -> Unit = {},
    onNavigateToForgotPassword: () -> Unit = {}
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    var emailError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }

    val isKeyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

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
            .padding(24.dp)
    ) {
        LoginHeader(compact = isKeyboardOpen)

        LoginSpace(
            email = email,
            onEmailChange = {
                email = it
                emailError = null
            },
            isEmailError = emailError,

            password = password,
            onPasswordChange = {
                password = it
                passwordError = null
            },
            isPasswordError = passwordError,
        )

        if (!serverError.isNullOrBlank()) {
            Text(
                text = serverError,
                color = Color(0xFFC62828),
                fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth()
            )
        }

        LoginButton(
            isLoading = isLoading,
            onForgotPasswordClick = onNavigateToForgotPassword,
            onLoginClick = {
                if (isLoading) return@LoginButton
                emailError = validateEmail(email)
                passwordError = validatePassword(password)
                if (emailError == null && passwordError == null) {
                    onLoginSubmit(email.trim(), password)
                }
            }
        )

        SignUp(onSignUpClick = onNavigateToRegister)
    }
}

@Composable
fun LoginHeader(compact: Boolean = false){
    Column(
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(
            space = 8.dp,
            alignment = Alignment.CenterVertically
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (compact) 0.dp else 66.dp)
    ){
        if (!compact) {
            Image (
                painter = painterResource(R.drawable.logo_project),
                contentDescription = "Logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(120.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
        }
        Text(
            text = stringResource(R.string.login_title),
            fontSize = 40.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.Black,
            textAlign = TextAlign.Start,
            modifier = Modifier
                .fillMaxWidth()
        )

        Text(
            text = stringResource(R.string.login_to_rent_vehicle),
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            color = Color.Gray,
            textAlign = TextAlign.Start,
            modifier = Modifier
                .fillMaxWidth()
        )
    }
}

@Composable
fun LoginSpace(
    email: String,
    onEmailChange: (String) -> Unit,
    isEmailError: String? = null,

    password: String,
    onPasswordChange: (String) -> Unit,
    isPasswordError: String? = null,
){
    RegularTextFiled(
        content = email,
        onTextChange = onEmailChange,
        label = "Email",
        icon = Icons.Default.Email,
        placeHolder = "Nhập email",
        isPassword = false,
        keyBoardType = KeyboardType.Email,
        errorMessage = isEmailError
    )

    RegularTextFiled(
        content = password,
        onTextChange = onPasswordChange,
        label = "Password",
        icon = Icons.Default.Lock,
        placeHolder = "Nhập mật khẩu",
        isPassword = true,
        keyBoardType = KeyboardType.Password,
        isLast = true,
        errorMessage = isPasswordError
    )
}

@Composable
fun LoginButton(
    isLoading: Boolean = false,
    onForgotPasswordClick: () -> Unit = {},
    onLoginClick: () -> Unit
){
    Box(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier.fillMaxWidth()
    ){
        Text(
            text = stringResource(R.string.forget_the_password),
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            color = LabelColor,
            textAlign = TextAlign.End,
            modifier = Modifier
                .clickable{
                    onForgotPasswordClick()
                }
        )
    }
    Spacer(modifier = Modifier.height(14.dp))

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

    ){
        Text(
            text = if (isLoading) "Đang đăng nhập..." else stringResource(R.string.login),
            fontSize = 18.sp,
            fontWeight = FontWeight.Normal,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
        )
    }
}

@Composable
fun SignUp(onSignUpClick: () -> Unit = {}){
    Spacer(modifier = Modifier.height(48.dp))
    Text(
        text = "Chưa có tài khoản? ${stringResource(R.string.sign_up)}",
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        color = LabelColor,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .padding(vertical = 8.dp)
            .clickable{
                onSignUpClick()
            }
    )
}
