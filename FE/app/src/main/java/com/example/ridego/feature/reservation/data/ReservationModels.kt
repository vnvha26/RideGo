package com.example.ridego.feature.reservation.data

data class CreateReservationRequest(
    val vehicleId: String
)

data class ReservationVehicle(
    val id: String,
    val vehicleCode: String,
    val displayName: String,
    val vehicleType: String,
    val batteryPercent: Int? = null
)

data class ReservationStation(
    val id: String,
    val name: String,
    val address: String
)

data class Reservation(
    val id: String,
    val reservationCode: String,
    val status: String,
    val holdMinutes: Int,
    val holdFeeVnd: Long = 0,
    val expiresAt: String,
    val remainingSeconds: Int,
    val createdAt: String,
    val vehicle: ReservationVehicle,
    val station: ReservationStation
)

data class ActiveReservationResponse(
    val reservation: Reservation?
)

data class CancelReservationResponse(
    val id: String,
    val status: String,
    val cancelledAt: String?
)
