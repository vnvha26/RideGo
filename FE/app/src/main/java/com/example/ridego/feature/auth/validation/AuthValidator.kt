package com.example.ridego.feature.auth.validation

import android.util.Patterns

fun validateEmail(email: String): String? {
    val cleanedEmail = email.trim()

    return when {
        cleanedEmail.isBlank() ->
            "Vui lòng nhập Email"

        !Patterns.EMAIL_ADDRESS
            .matcher(cleanedEmail)
            .matches() ->
            "Email không hợp lệ"

        else -> null
    }
}

fun validatePassword(password: String): String? {
    return if (password.isEmpty()) {
        "Vui lòng nhập mật khẩu"
    } else {
        null
    }
}

fun validateRegisterPassword(registerPassword: String): String? {
    return when {
        registerPassword.isBlank() -> "Vui lòng nhập mật khẩu"
        registerPassword.length < 8 -> "Mật khẩu phải có ít nhất 8 ký tự"
        !registerPassword.any { it.isUpperCase() } -> "Mật khẩu phải chứa ít nhất một chữ in hoa"
        !registerPassword.any { it.isLowerCase() } -> "Mật khẩu phải chứa ít nhất một chữ thường"
        !registerPassword.any { it.isDigit() } -> "Mật khẩu phải chứa ít nhất một chữ số"
        registerPassword.any { it.isWhitespace() } -> "Mật khẩu không được chứa khoảng trắng"
        else -> null
    }
}

fun validateRegisterPasswordAgain(registerPasswordAgain: String, registerPassword: String): String? {
    return if(registerPasswordAgain != registerPassword){"Mật khẩu bạn nhập không khớp"}
    else null
}

private val phoneRegex = Regex("^(\\+84|84|0)[35789][0-9]{8}$")

fun validateNumberPhone(numberPhone: String): String? {
    val digits = numberPhone.replace(Regex("[\\s.()-]"), "")

    return when {
        digits.isBlank() -> "Vui lòng nhập số điện thoại"
        !phoneRegex.matches(digits) -> "Số điện thoại không hợp lệ (ví dụ 0912345678)"
        else -> null
    }
}
