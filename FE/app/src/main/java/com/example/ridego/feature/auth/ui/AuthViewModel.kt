package com.example.ridego.feature.auth.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ridego.core.network.ApiException
import com.example.ridego.feature.auth.data.AuthRepository
import com.example.ridego.feature.auth.data.AuthResponse
import com.example.ridego.feature.auth.data.AuthSession
import com.example.ridego.feature.auth.data.AuthUser
import com.example.ridego.feature.auth.data.SendCodeResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val isCheckingSession: Boolean = true,
    val isServerUnreachable: Boolean = false,
    val isSubmitting: Boolean = false,
    val user: AuthUser? = null,
    val isEnteringCode: Boolean = false,
    val codeSentTo: String? = null,
    val canResendAt: Long = 0L,
    val errorMessage: String? = null
)

class AuthViewModel(
    private val repository: AuthRepository = AuthRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState

    fun restoreSession(context: Context, silent: Boolean = false) {
        val appContext = context.applicationContext
        val token = AuthSession.loadToken(appContext)
        if (token.isNullOrBlank()) {
            _uiState.update { it.copy(isCheckingSession = false, isServerUnreachable = false, user = null) }
            return
        }

        viewModelScope.launch {
            if (!silent) _uiState.update { it.copy(isCheckingSession = true, errorMessage = null) }
            repository.getMe()
                .onSuccess { user ->
                    _uiState.update { it.copy(isCheckingSession = false, isServerUnreachable = false, user = user) }
                }
                .onFailure { err ->
                    if (err is ApiException && err.code == 401) {
                        AuthSession.clear(appContext)
                        _uiState.update { it.copy(isCheckingSession = false, isServerUnreachable = false, user = null) }
                    } else {
                        _uiState.update { it.copy(isCheckingSession = false, isServerUnreachable = true) }
                    }
                }
        }
    }

    fun login(context: Context, email: String, password: String) =
        submitAuth(context) { repository.login(email, password) }

    fun register(
        context: Context,
        fullName: String,
        email: String,
        phone: String,
        password: String,
        code: String
    ) = submitAuth(context) { repository.register(fullName, email, phone, password, code) }

    fun resetPassword(
        context: Context,
        email: String,
        code: String,
        password: String,
        onSuccess: () -> Unit = {}
    ) = submitAuth(context, onSuccess) { repository.resetPassword(email, code, password) }

    private fun submitAuth(
        context: Context,
        onSuccess: () -> Unit = {},
        call: suspend () -> Result<AuthResponse>
    ) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            call()
                .onSuccess { res ->
                    AuthSession.saveToken(appContext, res.accessToken)
                    _uiState.update { AuthUiState(isCheckingSession = false, user = res.user) }
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = err.message) }
                }
        }
    }

    fun sendRegisterCode(email: String, phone: String) =
        sendCode(email) { repository.sendRegisterCode(email, phone) }

    fun sendResetCode(email: String) =
        sendCode(email) { repository.forgotPassword(email) }

    private fun sendCode(email: String, call: suspend () -> Result<SendCodeResponse>) {
        val state = _uiState.value
        if (state.codeSentTo == email && System.currentTimeMillis() < state.canResendAt) {
            _uiState.update { it.copy(isEnteringCode = true, errorMessage = null) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            call()
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            isEnteringCode = true,
                            codeSentTo = email,
                            canResendAt = System.currentTimeMillis() + res.resendAfterSeconds * 1000L
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = err.message) }
                }
        }
    }

    fun backToForm() {
        _uiState.update { it.copy(isEnteringCode = false, errorMessage = null) }
    }

    fun startOver() {
        _uiState.update {
            it.copy(isEnteringCode = false, codeSentTo = null, canResendAt = 0L, errorMessage = null)
        }
    }

    fun logout(context: Context) {
        AuthSession.clear(context.applicationContext)
        _uiState.update { AuthUiState(isCheckingSession = false, user = null) }
    }
}
