package com.example.ridego.feature.trip.data

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface TripApi {
    @POST("trips/verify-qr")
    suspend fun verifyQr(@Body body: VerifyQrRequest): VerifyQrResponse

    @POST("trips/start")
    suspend fun startTrip(@Body body: StartTripRequest): Trip

    @GET("trips/ongoing")
    suspend fun getOngoingTrip(): OngoingTripResponse

    @POST("trips/{id}/complete")
    suspend fun completeTrip(
        @Path("id") tripId: String,
        @Body body: CompleteTripRequest
    ): Trip

    @POST("payments")
    suspend fun createPayment(@Body body: CreatePaymentRequest): Payment

    @POST("payments/{id}/mock-confirm")
    suspend fun mockConfirmPayment(
        @Path("id") paymentId: String,
        @Body body: MockConfirmPaymentRequest
    ): Payment

    @GET("payments/trip/{tripId}")
    suspend fun getTripPayment(@Path("tripId") tripId: String): TripPaymentResponse

    @POST("reviews")
    suspend fun submitReview(@Body body: CreateReviewRequest): ReviewResponse
}
