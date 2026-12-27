package com.example.ridego.feature.auth.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ridego.core.ui.ScreenInk
import com.example.ridego.core.ui.ScreenMuted
import com.example.ridego.core.ui.ScreenTeal
import com.example.ridego.core.ui.ScreenTint
import com.example.ridego.ui.theme.BorderColor
import kotlinx.coroutines.delay

const val OTP_LENGTH = 6

@Composable
fun OtpSentText(prefix: String, email: String) {
    Text(
        text = buildAnnotatedString {
            append(prefix)
            append(" ")
            withStyle(SpanStyle(color = ScreenInk, fontWeight = FontWeight.Bold)) { append(email) }
            append(". Không thấy thì hãy xem cả mục Thư rác.")
        },
        color = ScreenMuted,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
}

@Composable
fun OtpField(code: String, onCodeChange: (String) -> Unit, isError: Boolean = false, isLast: Boolean = true) {
    OutlinedTextField(
        value = code,
        onValueChange = { text -> onCodeChange(text.filter { it in '0'..'9' }.take(OTP_LENGTH)) },
        placeholder = {
            Text(
                text = "000000",
                color = ScreenMuted.copy(alpha = 0.35f),
                fontSize = 28.sp,
                letterSpacing = 10.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        isError = isError,
        singleLine = true,
        textStyle = TextStyle(
            color = ScreenInk,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 10.sp,
            textAlign = TextAlign.Center
        ),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = if (isLast) ImeAction.Done else ImeAction.Next
        ),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = ScreenTint,
            unfocusedContainerColor = ScreenTint,
            focusedBorderColor = ScreenTeal,
            unfocusedBorderColor = BorderColor
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun ResendCodeButton(canResendAt: Long, isLoading: Boolean, onResend: () -> Unit, modifier: Modifier = Modifier) {
    var secondsLeft by remember(canResendAt) { mutableIntStateOf(secondsUntil(canResendAt)) }
    LaunchedEffect(canResendAt) {
        while (secondsLeft > 0) {
            delay(1000L)
            secondsLeft = secondsUntil(canResendAt)
        }
    }
    TextButton(onClick = onResend, enabled = secondsLeft == 0 && !isLoading, modifier = modifier) {
        Text(
            text = if (secondsLeft > 0) "Gửi lại mã sau ${secondsLeft}s" else "Gửi lại mã",
            color = if (secondsLeft > 0) ScreenMuted else ScreenTeal,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun secondsUntil(time: Long): Int =
    ((time - System.currentTimeMillis() + 999) / 1000).toInt().coerceAtLeast(0)
