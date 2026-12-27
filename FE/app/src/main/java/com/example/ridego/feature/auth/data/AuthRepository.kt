package com.example.ridego.feature.auth.data

import com.example.ridego.core.network.RetrofitClient
import com.example.ridego.core.network.safeApiCall

class AuthRepository(
    private val api: AuthApi = RetrofitClient.retrofit.create(AuthApi::class.java)
) {
    suspend fun login(email: String, password: String): Result<AuthResponse> = safeApiCall {
        api.login(LoginRequest(email = email, password = password))
    }

    suspend fun register(
        fullName: String,
        email: String,
        phone: String,
        password: String,
        code: String
    ): Result<AuthResponse> = safeApiCall {
        api.register(
            RegisterRequest(
                fullName = fullName,
                email = email,
                phone = phone,
                password = password,
                code = code
            )
        )
    }

    suspend fun sendRegisterCode(email: String, phone: String): Result<SendCodeResponse> = safeApiCall {
        api.sendRegisterCode(SendRegisterCodeRequest(email = email, phone = phone))
    }

    suspend fun forgotPassword(email: String): Result<SendCodeResponse> = safeApiCall {
        api.forgotPassword(ForgotPasswordRequest(email = email))
    }

    suspend fun resetPassword(email: String, code: String, password: String): Result<AuthResponse> = safeApiCall {
        api.resetPassword(ResetPasswordRequest(email = email, code = code, password = password))
    }

    suspend fun getMe(): Result<AuthUser> = safeApiCall {
        api.getMe()
    }
}
