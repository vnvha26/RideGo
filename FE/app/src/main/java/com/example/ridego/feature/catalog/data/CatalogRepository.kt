package com.example.ridego.feature.catalog.data

import com.example.ridego.core.network.RetrofitClient
import com.example.ridego.core.network.safeApiCall
import retrofit2.HttpException
import java.io.IOException

class CatalogRepository(
    private val api: CatalogApi = RetrofitClient.retrofit.create(CatalogApi::class.java)
) {

    suspend fun getStations(lat: Double? = null, lng: Double? = null): Result<List<Station>> {
        return safeApiCall { api.getStations(lat = lat, lng = lng) }
    }

    suspend fun getVehicles(
        stationId: String? = null,
        vehicleType: String? = null,
        onlyAvailable: Boolean? = null,
        search: String? = null
    ): Result<List<Vehicle>> {
        return safeApiCall {
            api.getVehicles(
                stationId = stationId,
                vehicleType = vehicleType,
                onlyAvailable = onlyAvailable,
                search = search
            )
        }
    }

    suspend fun getVehicleDetail(vehicleId: String): Result<Vehicle> {
        return safeApiCall { api.getVehicleDetail(vehicleId) }
    }
}