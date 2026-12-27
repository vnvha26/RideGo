package com.example.ridego.feature.auth.data

data class LoginRequest(
    val email: String,
    val password: String
)

data class RegisterRequest(
    val fullName: String,
    val email: String,
    val phone: String,
    val password: String,
    val code: String
)

data class SendRegisterCodeRequest(
    val email: String,
    val phone: String
)

data class ForgotPasswordRequest(
    val email: String
)

data class ResetPasswordRequest(
    val email: String,
    val code: String,
    val password: String
)

data class SendCodeResponse(
    val resendAfterSeconds: Int = 60
)

data class AuthUser(
    val id: String,
    val email: String,
    val phone: String? = null,
    val fullName: String,
    val accountStatus: String = "active",
    val reserveBlockedUntil: String? = null,
    val createdAt: String? = null
)

data class AuthResponse(
    val accessToken: String,
    val user: AuthUser
)
