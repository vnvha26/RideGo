package com.example.ridego.feature.reservation.data

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface ReservationApi {
    @POST("reservations")
    suspend fun createReservation(@Body body: CreateReservationRequest): Reservation

    @GET("reservations/active")
    suspend fun getActiveReservation(): ActiveReservationResponse

    @DELETE("reservations/{id}")
    suspend fun cancelReservation(@Path("id") id: String): CancelReservationResponse
}
