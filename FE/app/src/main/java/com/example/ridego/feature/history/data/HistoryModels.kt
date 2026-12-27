package com.example.ridego.feature.history.data

data class HistoryItem(
    val id: String,
    val itemType: String,
    val code: String,
    val status: String,
    val occurredAt: String,
    val pickupStationName: String,
    val returnStationName: String? = null,
    val vehicleId: String,
    val vehicleCode: String,
    val vehicleName: String,
    val vehicleType: String,
    val durationMinutes: Int? = null,
    val distanceMeters: Int? = null,
    val totalFeeVnd: Long = 0,
    val paymentStatus: String? = null,
    val paymentMethod: String? = null,
    val rating: Int? = null,
    val cancelledBySystem: Boolean = false
) {
    val isUnpaid: Boolean
        get() = totalFeeVnd > 0 && paymentStatus != "succeeded"

    val isReservation: Boolean
        get() = itemType == "reservation"
}

data class HistoryVehicle(
    val id: String,
    val vehicleCode: String,
    val displayName: String,
    val vehicleType: String
)

data class HistoryStation(
    val id: String,
    val name: String,
    val address: String? = null
)

data class HistoryPayment(
    val id: String,
    val method: String,
    val status: String,
    val paidAt: String? = null
)

data class HistoryReview(
    val rating: Int,
    val comment: String? = null
)

data class HistoryTripDetail(
    val id: String,
    val tripCode: String,
    val status: String,
    val startedAt: String,
    val endedAt: String? = null,
    val durationMinutes: Int? = null,
    val distanceMeters: Int? = null,
    val pickupBatteryPercent: Int? = null,
    val returnBatteryPercent: Int? = null,
    val route: List<List<Double>>? = null,
    val holdFeeVnd: Long,
    val ratePerUnitVnd: Long,
    val billingUnitMinutes: Int,
    val billableUnits: Int? = null,
    val surchargeVnd: Long = 0,
    val totalFeeVnd: Long = 0,
    val vehicle: HistoryVehicle,
    val pickupStation: HistoryStation,
    val returnStation: HistoryStation? = null,
    val payment: HistoryPayment? = null,
    val review: HistoryReview? = null
) {
    val isUnpaid: Boolean
        get() = totalFeeVnd > 0 && payment?.status != "succeeded"
}
