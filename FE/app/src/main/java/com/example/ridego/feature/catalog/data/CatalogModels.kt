package com.example.ridego.feature.catalog.data

data class Station(
    val id: String,
    val code: String,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val phone: String? = null,
    val availableVehicles: Int,
    val totalVehicles: Int,
    val distanceMeters: Int? = null
)

data class VehicleStation(
    val id: String,
    val code: String,
    val name: String,
    val address: String
)

data class Vehicle(
    val id: String,
    val vehicleCode: String,
    val qrCode: String,
    val licensePlate: String? = null,
    val color: String? = null,
    val modelYear: Int? = null,
    val batteryPercent: Int? = null,
    val liveStatus: String,
    val brand: String,
    val modelName: String,
    val displayName: String,
    val vehicleType: String,
    val description: String? = null,
    val maxRangeKm: Int? = null,
    val maxSpeedKmh: Int? = null,
    val holdFeeVnd: Long,
    val ratePerUnitVnd: Long,
    val billingUnitMinutes: Int,
    val coverImage: String? = null,
    val station: VehicleStation,

    val images: List<String> = emptyList(),
    val avgRating: Double? = null,
    val reviewCount: Int = 0
)
