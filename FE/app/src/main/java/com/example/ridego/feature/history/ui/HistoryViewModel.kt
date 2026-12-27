package com.example.ridego.feature.history.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ridego.core.network.isConnectionError
import com.example.ridego.feature.history.data.HistoryItem
import com.example.ridego.feature.history.data.HistoryRepository
import com.example.ridego.feature.history.data.HistoryTripDetail
import com.example.ridego.feature.trip.data.TripRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryUiState(
    val items: List<HistoryItem> = emptyList(),
    val selectedFilter: String = "all",
    val unpaidItems: List<HistoryItem> = emptyList(),
    val unpaidLoadFailed: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val selectedDetail: HistoryTripDetail? = null,
    val isLoadingDetail: Boolean = false,
    val detailError: String? = null,
    val isUpdatingDetail: Boolean = false,
    val isPayingHoldFee: Boolean = false,
    val holdFeeError: String? = null
)

class HistoryViewModel(
    private val repository: HistoryRepository = HistoryRepository(),
    private val tripRepository: TripRepository = TripRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState

    fun loadHistory(filter: String = _uiState.value.selectedFilter) {
        loadUnpaidItems()
        viewModelScope.launch {
            _uiState.update { it.copy(selectedFilter = filter, isLoading = true, errorMessage = null) }
            val queryFilter = if (filter == "all") null else filter
            repository.getHistory(queryFilter)
                .onSuccess { list ->
                    _uiState.update { it.copy(isLoading = false, items = list, errorMessage = null) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun loadUnpaidItems() {
        viewModelScope.launch {
            repository.getHistory("unpaid")
                .onSuccess { list -> _uiState.update { it.copy(unpaidItems = list, unpaidLoadFailed = false) } }
                .onFailure { err -> _uiState.update { it.copy(unpaidLoadFailed = err.isConnectionError) } }
        }
    }

    fun loadTripDetail(tripId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDetail = true, detailError = null, selectedDetail = null) }
            repository.getTripDetail(tripId)
                .onSuccess { detail ->
                    _uiState.update { it.copy(isLoadingDetail = false, selectedDetail = detail, detailError = null) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoadingDetail = false, detailError = err.message) }
                }
        }
    }

    fun payTrip(tripId: String, method: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingDetail = true, detailError = null) }
            tripRepository.createAndMockConfirmPayment(tripId, method, "succeeded")
                .onSuccess {
                    refreshDetailAndList(tripId)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isUpdatingDetail = false, detailError = err.message) }
                }
        }
    }

    fun payHoldFee(reservationId: String, method: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isPayingHoldFee = true, holdFeeError = null) }
            tripRepository.payHoldFee(reservationId, method)
                .onSuccess {
                    _uiState.update { it.copy(isPayingHoldFee = false) }
                    loadHistory()
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isPayingHoldFee = false, holdFeeError = err.message) }
                    loadHistory()
                }
        }
    }

    fun clearHoldFeeError() {
        _uiState.update { it.copy(holdFeeError = null) }
    }

    fun reviewTrip(tripId: String, rating: Int, comment: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingDetail = true, detailError = null) }
            tripRepository.submitReview(tripId, rating, comment)
                .onSuccess {
                    refreshDetailAndList(tripId)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isUpdatingDetail = false, detailError = err.message) }
                }
        }
    }

    private suspend fun refreshDetailAndList(tripId: String) {
        repository.getTripDetail(tripId)
            .onSuccess { detail ->
                _uiState.update { it.copy(isUpdatingDetail = false, selectedDetail = detail) }
            }
            .onFailure {
                _uiState.update { it.copy(isUpdatingDetail = false) }
            }
        loadHistory(_uiState.value.selectedFilter)
    }

    fun clearDetail() {
        _uiState.update { it.copy(selectedDetail = null, detailError = null, isLoadingDetail = false) }
    }

    fun reset() {
        _uiState.value = HistoryUiState()
    }
}
