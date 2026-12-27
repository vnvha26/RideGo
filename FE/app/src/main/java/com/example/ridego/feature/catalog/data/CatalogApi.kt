package com.example.ridego.feature.catalog.data

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface CatalogApi {
    @GET("stations")
    suspend fun getStations(
        @Query("lat") lat: Double? = null,
        @Query("lng") lng: Double? = null
    ): List<Station>

    @GET("vehicles")
    suspend fun getVehicles(
        @Query("stationId") stationId: String? = null,
        @Query("vehicleType") vehicleType: String? = null,
        @Query("onlyAvailable") onlyAvailable: Boolean? = null,
        @Query("search") search: String? = null
    ): List<Vehicle>

    @GET("vehicles/{vehicleId}")
    suspend fun getVehicleDetail(
        @Path("vehicleId") vehicleId: String
    ): Vehicle
}