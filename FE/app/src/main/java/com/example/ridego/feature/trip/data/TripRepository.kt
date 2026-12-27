package com.example.ridego.feature.trip.data

import com.example.ridego.core.network.RetrofitClient
import com.example.ridego.core.network.safeApiCall

class TripRepository(
    private val api: TripApi = RetrofitClient.retrofit.create(TripApi::class.java)
) {
    suspend fun verifyQr(code: String, latitude: Double, longitude: Double): Result<VerifyQrResponse> = safeApiCall {
        api.verifyQr(VerifyQrRequest(code = code, latitude = latitude, longitude = longitude))
    }

    suspend fun startTrip(vehicleId: String, latitude: Double, longitude: Double): Result<Trip> = safeApiCall {
        api.startTrip(StartTripRequest(vehicleId = vehicleId, latitude = latitude, longitude = longitude))
    }

    suspend fun getOngoingTrip(): Result<Trip?> = safeApiCall {
        api.getOngoingTrip().trip
    }

    suspend fun completeTrip(tripId: String, request: CompleteTripRequest): Result<Trip> = safeApiCall {
        api.completeTrip(tripId, request)
    }

    suspend fun createAndMockConfirmPayment(
        tripId: String,
        method: String,
        result: String
    ): Result<Payment> {
        val paid = safeApiCall {
            val created = api.createPayment(CreatePaymentRequest(tripId = tripId, method = method))
            api.mockConfirmPayment(created.id, MockConfirmPaymentRequest(result = result))
        }
        if (paid.isSuccess) return paid
        val existing = getTripPayment(tripId).getOrNull()
        return if (existing?.status == "succeeded") Result.success(existing) else paid
    }

    suspend fun payHoldFee(reservationId: String, method: String): Result<Payment> = safeApiCall {
        val created = api.createPayment(CreatePaymentRequest(reservationId = reservationId, method = method))
        api.mockConfirmPayment(created.id, MockConfirmPaymentRequest(result = "succeeded"))
    }

    suspend fun getTripPayment(tripId: String): Result<Payment?> = safeApiCall {
        api.getTripPayment(tripId).payment
    }

    suspend fun submitReview(tripId: String, rating: Int, comment: String?): Result<ReviewResponse> =
        safeApiCall {
            api.submitReview(CreateReviewRequest(tripId = tripId, rating = rating, comment = comment))
        }
}
