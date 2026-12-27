package com.example.ridego.feature.trip.ui

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ridego.core.network.isConnectionError
import com.example.ridego.feature.trip.data.CompleteTripRequest
import com.example.ridego.feature.trip.data.Payment
import com.example.ridego.feature.trip.data.ReviewResponse
import com.example.ridego.feature.trip.data.Trip
import com.example.ridego.feature.trip.data.TripRepository
import com.example.ridego.feature.trip.data.VerifyQrResponse
import com.example.ridego.feature.trip.tracking.TripTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class TripUiState(
    val ongoingTrip: Trip? = null,
    val ongoingStartedAt: Long = 0L,
    val verifiedQr: VerifyQrResponse? = null,
    val verifyError: String? = null,
    val completedTrip: Trip? = null,
    val completedRoute: List<List<Double>>? = null,
    val completedPayment: Payment? = null,
    val completedReview: ReviewResponse? = null,
    val isLoading: Boolean = false,
    val isPaying: Boolean = false,
    val isReviewing: Boolean = false,
    val errorMessage: String? = null,
    val loadFailed: Boolean = false
)

class TripViewModel(
    private val repository: TripRepository = TripRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(TripUiState())
    val uiState: StateFlow<TripUiState> = _uiState

    private var tripVersion = 0
    private var scanLocation: Pair<Double, Double>? = null

    fun loadOngoingTrip() {
        val version = tripVersion
        viewModelScope.launch {
            repository.getOngoingTrip()
                .onSuccess { trip ->
                    if (version != tripVersion || _uiState.value.isLoading) return@onSuccess
                    _uiState.update { it.copy(ongoingTrip = trip, ongoingStartedAt = startedAtOf(trip), loadFailed = false) }
                    if (trip == null) TripTracker.clear()
                }
                .onFailure { err -> _uiState.update { it.copy(loadFailed = err.isConnectionError) } }
        }
    }

    fun verifyQr(
        code: String,
        latitude: Double,
        longitude: Double,
        onSuccess: (VerifyQrResponse) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, verifyError = null, errorMessage = null) }
            repository.verifyQr(code, latitude, longitude)
                .onSuccess { res ->
                    scanLocation = latitude to longitude
                    _uiState.update { it.copy(isLoading = false, verifiedQr = res, verifyError = null) }
                    onSuccess(res)
                }
                .onFailure { err ->
                    val msg = err.message ?: "Không thể xác thực mã QR"
                    _uiState.update { it.copy(isLoading = false, verifiedQr = null, verifyError = msg) }
                    onError(msg)
                }
        }
    }

    private fun startedAtOf(trip: Trip?): Long =
        SystemClock.elapsedRealtime() - (trip?.elapsedSeconds ?: 0).coerceAtLeast(0) * 1000L

    fun startTrip(vehicleId: String, onSuccess: (Trip) -> Unit) {
        val (latitude, longitude) = scanLocation ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.startTrip(vehicleId, latitude, longitude)
                .onSuccess { trip ->
                    tripVersion++
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            ongoingTrip = trip,
                            ongoingStartedAt = startedAtOf(trip),
                            verifiedQr = null,
                            verifyError = null,
                            errorMessage = null
                        )
                    }
                    onSuccess(trip)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun completeTrip(tripId: String, latitude: Double, longitude: Double, onSuccess: (Trip) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val track = TripTracker.track.value?.takeIf { it.tripId == tripId && it.points.isNotEmpty() }
            val request = CompleteTripRequest(
                latitude = latitude,
                longitude = longitude,
                distanceMeters = track?.distanceMeters?.roundToInt(),
                route = track?.let { TripTracker.routeForUpload(it) }
            )
            repository.completeTrip(tripId, request)
                .onSuccess { trip ->
                    tripVersion++
                    TripTracker.clear()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            ongoingTrip = null,
                            completedTrip = trip,
                            completedRoute = request.route,
                            completedPayment = null,
                            completedReview = null,
                            errorMessage = null
                        )
                    }
                    onSuccess(trip)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun simulatePayment(tripId: String, method: String, result: String = "succeeded", onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isPaying = true, errorMessage = null) }
            repository.createAndMockConfirmPayment(tripId, method, result)
                .onSuccess { payment ->
                    _uiState.update { it.copy(isPaying = false, completedPayment = payment, errorMessage = null) }
                    onDone()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isPaying = false, errorMessage = err.message) }
                }
        }
    }

    fun submitReview(tripId: String, rating: Int, comment: String?, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isReviewing = true, errorMessage = null) }
            repository.submitReview(tripId, rating, comment)
                .onSuccess { review ->
                    _uiState.update { it.copy(isReviewing = false, completedReview = review, errorMessage = null) }
                    onDone()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isReviewing = false, errorMessage = err.message) }
                }
        }
    }

    fun clearVerifyState() {
        _uiState.update { it.copy(verifiedQr = null, verifyError = null, errorMessage = null) }
    }

    fun clearCompletedTrip() {
        _uiState.update { it.copy(completedTrip = null, completedRoute = null, completedPayment = null, completedReview = null, errorMessage = null) }
    }

    fun reset() {
        _uiState.value = TripUiState()
    }
}
