package com.example.ridego.feature.reservation.data

import com.example.ridego.core.network.RetrofitClient
import com.example.ridego.core.network.safeApiCall

class ReservationRepository(
    private val api: ReservationApi = RetrofitClient.retrofit.create(ReservationApi::class.java)
) {
    suspend fun createReservation(vehicleId: String): Result<Reservation> = safeApiCall {
        api.createReservation(CreateReservationRequest(vehicleId = vehicleId))
    }

    suspend fun getActiveReservation(): Result<Reservation?> = safeApiCall {
        api.getActiveReservation().reservation
    }

    suspend fun cancelReservation(id: String): Result<CancelReservationResponse> = safeApiCall {
        api.cancelReservation(id)
    }
}
