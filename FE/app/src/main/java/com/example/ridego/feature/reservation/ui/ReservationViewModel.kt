package com.example.ridego.feature.reservation.ui

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ridego.feature.reservation.data.Reservation
import com.example.ridego.feature.reservation.data.ReservationRepository
import com.example.ridego.core.network.isConnectionError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReservationUiState(
    val activeReservation: Reservation? = null,
    val holdEndsAt: Long = 0L,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val loadFailed: Boolean = false
)

class ReservationViewModel(
    private val repository: ReservationRepository = ReservationRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReservationUiState())
    val uiState: StateFlow<ReservationUiState> = _uiState

    fun loadActiveReservation() {
        viewModelScope.launch {
            repository.getActiveReservation()
                .onSuccess { res ->
                    _uiState.update { it.copy(activeReservation = res, holdEndsAt = endOf(res), loadFailed = false) }
                }
                .onFailure { err -> _uiState.update { it.copy(loadFailed = err.isConnectionError) } }
        }
    }

    private fun endOf(reservation: Reservation?): Long =
        SystemClock.elapsedRealtime() + (reservation?.remainingSeconds ?: 0) * 1000L

    fun createReservation(vehicleId: String, onSuccess: (Reservation) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.createReservation(vehicleId)
                .onSuccess { res ->
                    _uiState.update { it.copy(isLoading = false, activeReservation = res, holdEndsAt = endOf(res), errorMessage = null) }
                    onSuccess(res)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun cancelReservation(reservationId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.cancelReservation(reservationId)
                .onSuccess {
                    _uiState.update { it.copy(isLoading = false, activeReservation = null, errorMessage = null) }
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                    loadActiveReservation()
                }
        }
    }

    fun clearActiveLocal() {
        _uiState.update { it.copy(activeReservation = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun reset() {
        _uiState.value = ReservationUiState()
    }
}
