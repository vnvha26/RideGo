package com.example.ridego.feature.trip.data

data class VerifyQrRequest(
    val code: String,
    val latitude: Double,
    val longitude: Double
)

data class VerifyQrStation(
    val id: String,
    val name: String,
    val address: String
)

data class VerifyQrResponse(
    val vehicleId: String,
    val vehicleCode: String,
    val qrCode: String,
    val displayName: String,
    val vehicleType: String,
    val batteryPercent: Int? = null,
    val holdFeeVnd: Long,
    val ratePerUnitVnd: Long,
    val billingUnitMinutes: Int,
    val station: VerifyQrStation,
    val matchedReservationId: String? = null,
    val matchedReservationCode: String? = null,
    val isReservedByMe: Boolean = false
)

data class StartTripRequest(
    val vehicleId: String,
    val latitude: Double,
    val longitude: Double
)

data class CompleteTripRequest(
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Int? = null,
    val route: List<List<Double>>? = null
)

data class TripVehicle(
    val id: String,
    val vehicleCode: String,
    val displayName: String,
    val vehicleType: String
)

data class TripStation(
    val id: String,
    val name: String
)

data class Trip(
    val id: String,
    val tripCode: String,
    val status: String,
    val startedAt: String,
    val endedAt: String? = null,
    val elapsedSeconds: Int = 0,
    val durationMinutes: Int? = null,
    val pickupBatteryPercent: Int? = null,
    val returnBatteryPercent: Int? = null,
    val distanceMeters: Int? = null,
    val holdFeeVnd: Long,
    val ratePerUnitVnd: Long,
    val billingUnitMinutes: Int,
    val billableUnits: Int? = null,
    val surchargeVnd: Long = 0,
    val totalFeeVnd: Long? = null,
    val estimatedFeeVnd: Long = 0,
    val returnRadiusMeters: Int = 30,
    val vehicle: TripVehicle,
    val pickupStation: TripStation,
    val returnStation: TripStation? = null
)

data class OngoingTripResponse(
    val trip: Trip?
)

data class CreatePaymentRequest(
    val method: String,
    val tripId: String? = null,
    val reservationId: String? = null
)

data class MockConfirmPaymentRequest(
    val result: String
)

data class Payment(
    val id: String,
    val tripId: String? = null,
    val reservationId: String? = null,
    val method: String,
    val amountVnd: Long,
    val status: String,
    val providerOrderId: String,
    val providerTransactionId: String? = null,
    val paidAt: String? = null,
    val createdAt: String? = null
)

data class TripPaymentResponse(
    val payment: Payment?
)

data class CreateReviewRequest(
    val tripId: String,
    val rating: Int,
    val comment: String?
)

data class ReviewResponse(
    val id: String,
    val tripId: String,
    val rating: Int,
    val comment: String? = null,
    val createdAt: String? = null
)
