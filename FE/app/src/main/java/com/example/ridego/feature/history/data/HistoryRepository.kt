package com.example.ridego.feature.history.data

import com.example.ridego.core.network.RetrofitClient
import com.example.ridego.core.network.safeApiCall

class HistoryRepository(
    private val api: HistoryApi = RetrofitClient.retrofit.create(HistoryApi::class.java)
) {
    suspend fun getHistory(filter: String? = null): Result<List<HistoryItem>> = safeApiCall {
        api.getHistory(filter)
    }

    suspend fun getTripDetail(tripId: String): Result<HistoryTripDetail> = safeApiCall {
        api.getTripDetail(tripId)
    }
}
