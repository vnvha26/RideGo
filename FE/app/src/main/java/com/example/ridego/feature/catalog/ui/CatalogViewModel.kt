package com.example.ridego.feature.catalog.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ridego.feature.catalog.data.CatalogRepository
import com.example.ridego.feature.catalog.data.Station
import com.example.ridego.feature.catalog.data.Vehicle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CatalogUiState(
    val stations: List<Station> = emptyList(),
    val isLoadingStations: Boolean = false,
    val stationsError: String? = null,

    val vehicles: List<Vehicle> = emptyList(),
    val isLoadingVehicles: Boolean = false,
    val vehiclesError: String? = null,

    val selectedStation: Station? = null,
    val selectedVehicle: Vehicle? = null
)

class CatalogViewModel(
    private val repository: CatalogRepository = CatalogRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(CatalogUiState())
    val uiState: StateFlow<CatalogUiState> = _uiState

    fun loadStations(lat: Double? = null, lng: Double? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingStations = true, stationsError = null) }
            repository.getStations(lat, lng)
                .onSuccess { list ->
                    _uiState.update { it.copy(isLoadingStations = false, stations = list) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoadingStations = false, stationsError = err.message) }
                }
        }
    }

    fun selectStation(station: Station) {
        _uiState.update { it.copy(selectedStation = station) }
        loadVehicles(stationId = station.id)
    }

    fun clearStation() {
        _uiState.update { it.copy(selectedStation = null, vehicles = emptyList()) }
    }

    fun loadVehicles(
        stationId: String? = _uiState.value.selectedStation?.id,
        vehicleType: String? = null,
        onlyAvailable: Boolean? = null
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingVehicles = true, vehiclesError = null) }
            repository.getVehicles(
                stationId = stationId,
                vehicleType = vehicleType,
                onlyAvailable = onlyAvailable
            )
                .onSuccess { list ->
                    _uiState.update { it.copy(isLoadingVehicles = false, vehicles = list) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoadingVehicles = false, vehiclesError = err.message) }
                }
        }
    }

    fun selectVehicle(vehicle: Vehicle) {
        _uiState.update { it.copy(selectedVehicle = vehicle) }
    }

    fun clearVehicle() {
        _uiState.update { it.copy(selectedVehicle = null) }
    }
}