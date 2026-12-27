package com.example.ridego.feature.history.data

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface HistoryApi {
    @GET("history")
    suspend fun getHistory(
        @Query("filter") filter: String? = null
    ): List<HistoryItem>

    @GET("history/trips/{id}")
    suspend fun getTripDetail(
        @Path("id") tripId: String
    ): HistoryTripDetail
}
