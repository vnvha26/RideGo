package com.example.ridego.navigation

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ridego.core.ui.LocalHasUnpaid
import com.example.ridego.core.ui.NetworkErrorScreen
import com.example.ridego.core.ui.PayHoldFeeDialog
import com.example.ridego.core.ui.PaymentSuccessDialog
import com.example.ridego.core.ui.SplashScreen
import com.example.ridego.core.ui.UnpaidDialog
import com.example.ridego.core.util.FormatUtils
import com.example.ridego.feature.auth.ui.AuthViewModel
import com.example.ridego.feature.auth.ui.ForgotPasswordScreen
import com.example.ridego.feature.auth.ui.LoginScreen
import com.example.ridego.feature.auth.ui.RegisterScreen
import com.example.ridego.feature.catalog.data.Vehicle
import com.example.ridego.feature.catalog.ui.CatalogViewModel
import com.example.ridego.feature.catalog.ui.StationMapScreen
import com.example.ridego.feature.catalog.ui.VehicleDetailScreen
import com.example.ridego.feature.catalog.ui.VehicleListScreen
import com.example.ridego.feature.history.data.HistoryItem
import com.example.ridego.feature.history.ui.HistoryViewModel
import com.example.ridego.feature.history.ui.RentalHistoryDetailScreen
import com.example.ridego.feature.history.ui.RentalHistoryScreen
import com.example.ridego.feature.reservation.ui.BookingScreen
import com.example.ridego.feature.reservation.ui.BookingSuccessScreen
import com.example.ridego.feature.reservation.ui.ReservationViewModel
import com.example.ridego.feature.settings.ui.SettingsScreen
import com.example.ridego.feature.settings.ui.TermsScreen
import com.example.ridego.feature.trip.tracking.TripTracker
import com.example.ridego.feature.trip.tracking.TripTrackingService
import com.example.ridego.feature.trip.ui.ActiveRentalScreen
import com.example.ridego.feature.trip.ui.ConfirmRentalScreen
import com.example.ridego.feature.trip.ui.QrScanErrorScreen
import com.example.ridego.feature.trip.ui.QrScanScreen
import com.example.ridego.feature.trip.ui.ReturnSummaryScreen
import com.example.ridego.feature.trip.ui.TripViewModel
import kotlinx.coroutines.delay

private enum class AuthScreenMode {
    LOGIN, REGISTER, FORGOT_PASSWORD
}

private sealed interface AppScreen {
    data object Stations : AppScreen
    data object History : AppScreen
    data object Settings : AppScreen
    data object ChangePassword : AppScreen
    data object Terms : AppScreen
    data object VehicleList : AppScreen
    data class VehicleDetail(val vehicle: Vehicle, val returnTo: AppScreen) : AppScreen
    data class Booking(val vehicle: Vehicle, val returnTo: AppScreen) : AppScreen
    data object BookingSuccess : AppScreen
    data class QrScan(val returnTo: AppScreen) : AppScreen
    data class QrScanError(val message: String, val returnTo: AppScreen) : AppScreen
    data class ConfirmRental(val returnTo: AppScreen) : AppScreen
    data object ActiveRental : AppScreen
    data object ReturnSummary : AppScreen
    data object HistoryDetail : AppScreen
}

private const val RETRY_INTERVAL_MS = 5000L

@Composable
fun RideGoApp() {
    val context = LocalContext.current
    val authVm: AuthViewModel = viewModel()
    val catalogVm: CatalogViewModel = viewModel()
    val reservationVm: ReservationViewModel = viewModel()
    val tripVm: TripViewModel = viewModel()
    val historyVm: HistoryViewModel = viewModel()

    val authState by authVm.uiState.collectAsState()
    val catalogState by catalogVm.uiState.collectAsState()
    val reservationState by reservationVm.uiState.collectAsState()
    val tripState by tripVm.uiState.collectAsState()
    val historyState by historyVm.uiState.collectAsState()

    var authMode by remember { mutableStateOf(AuthScreenMode.LOGIN) }
    var currentScreen by remember { mutableStateOf<AppScreen>(AppScreen.Stations) }
    var showUnpaidDialog by remember { mutableStateOf(false) }
    var holdFeeToPay by remember { mutableStateOf<HistoryItem?>(null) }
    var holdFeePaid by remember { mutableStateOf<Pair<String, String>?>(null) }
    var lastLat by remember { mutableStateOf(21.0044) }
    var lastLng by remember { mutableStateOf(105.8450) }

    LaunchedEffect(Unit) {
        authVm.restoreSession(context)
    }

    fun refreshAllData() {
        catalogVm.loadStations(lastLat, lastLng)
        reservationVm.loadActiveReservation()
        tripVm.loadOngoingTrip()
        historyVm.loadHistory()
    }

    LaunchedEffect(authState.user?.id) {
        if (authState.user != null) currentScreen = AppScreen.Stations
    }

    LifecycleResumeEffect(authState.user?.id) {
        if (authState.user != null) refreshAllData()
        onPauseOrDispose { }
    }

    val isOffline = tripState.loadFailed || reservationState.loadFailed || historyState.unpaidLoadFailed
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(isOffline) {
        while (isOffline) {
            delay(RETRY_INTERVAL_MS)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                catalogVm.loadStations(lastLat, lastLng)
                reservationVm.loadActiveReservation()
                tripVm.loadOngoingTrip()
                historyVm.loadUnpaidItems()
            }
        }
    }

    LifecycleResumeEffect(tripState.ongoingTrip?.id) {
        tripState.ongoingTrip?.let { TripTrackingService.start(context, it) }
        onPauseOrDispose { }
    }

    fun selectTab(tab: String) {
        currentScreen = when (tab) {
            "Lịch sử" -> {
                historyVm.loadHistory()
                AppScreen.History
            }
            "Cài đặt" -> AppScreen.Settings
            else -> AppScreen.Stations
        }
    }

    fun openUnpaid() {
        val item = historyState.unpaidItems.firstOrNull() ?: return
        if (item.isReservation) {
            holdFeeToPay = item
        } else {
            historyVm.loadTripDetail(item.id)
            currentScreen = AppScreen.HistoryDetail
        }
    }

    fun ifAllPaid(action: () -> Unit) {
        if (historyState.unpaidItems.isNotEmpty()) showUnpaidDialog = true else action()
    }

    fun switchAuthMode(mode: AuthScreenMode) {
        authVm.startOver()
        authMode = mode
    }

    if (authState.isCheckingSession) {
        SplashScreen()
        return
    }

    if (authState.isServerUnreachable) {
        LaunchedEffect(Unit) {
            while (true) {
                delay(RETRY_INTERVAL_MS)
                authVm.restoreSession(context, silent = true)
            }
        }
        NetworkErrorScreen(onRetry = { authVm.restoreSession(context) })
        return
    }

    val currentUser = authState.user
    if (currentUser == null) {
        when (authMode) {
            AuthScreenMode.LOGIN -> {
                LoginScreen(
                    isLoading = authState.isSubmitting,
                    serverError = authState.errorMessage,
                    onLoginSubmit = { email, password ->
                        authVm.login(context, email, password)
                    },
                    onNavigateToRegister = { switchAuthMode(AuthScreenMode.REGISTER) },
                    onNavigateToForgotPassword = { switchAuthMode(AuthScreenMode.FORGOT_PASSWORD) }
                )
            }
            AuthScreenMode.REGISTER -> {
                BackHandler {
                    if (authState.isEnteringCode) authVm.backToForm() else switchAuthMode(AuthScreenMode.LOGIN)
                }
                RegisterScreen(
                    isLoading = authState.isSubmitting,
                    serverError = authState.errorMessage,
                    isEnteringCode = authState.isEnteringCode,
                    canResendAt = authState.canResendAt,
                    onSendCode = authVm::sendRegisterCode,
                    onRegisterSubmit = { fullName, email, phone, password, code ->
                        authVm.register(context, fullName, email, phone, password, code)
                    },
                    onBackToForm = authVm::backToForm,
                    onBackToLogin = { switchAuthMode(AuthScreenMode.LOGIN) }
                )
            }
            AuthScreenMode.FORGOT_PASSWORD -> {
                val goBack = {
                    if (authState.isEnteringCode) authVm.backToForm() else switchAuthMode(AuthScreenMode.LOGIN)
                }
                BackHandler(onBack = goBack)
                ForgotPasswordScreen(
                    isEnteringCode = authState.isEnteringCode,
                    canResendAt = authState.canResendAt,
                    isLoading = authState.isSubmitting,
                    serverError = authState.errorMessage,
                    onSendCode = authVm::sendResetCode,
                    onResetPassword = { email, code, password ->
                        authVm.resetPassword(context, email, code, password)
                    },
                    onBack = goBack
                )
            }
        }
        return
    }

    CompositionLocalProvider(LocalHasUnpaid provides historyState.unpaidItems.isNotEmpty()) {
        when (val screen = currentScreen) {
            AppScreen.Stations -> {
                StationMapScreen(
                    stations = catalogState.stations,
                    isLoading = catalogState.isLoadingStations,
                    errorMessage = catalogState.stationsError,
                    activeReservation = reservationState.activeReservation,
                    ongoingTrip = tripState.ongoingTrip,
                    onOpenOngoingTrip = { currentScreen = AppScreen.ActiveRental },
                    onOpenActiveReservation = { currentScreen = AppScreen.BookingSuccess },
                    unpaidItems = historyState.unpaidItems,
                    onOpenUnpaid = ::openUnpaid,
                    onScanQrClick = {
                        ifAllPaid {
                            tripVm.clearVerifyState()
                            currentScreen = AppScreen.QrScan(returnTo = AppScreen.Stations)
                        }
                    },
                    isOffline = isOffline,
                    onRetry = ::refreshAllData,
                    onLocationUpdate = { lat, lng ->
                        lastLat = lat
                        lastLng = lng
                        catalogVm.loadStations(lat, lng)
                    },
                    onViewVehicles = { station ->
                        catalogVm.selectStation(station)
                        currentScreen = AppScreen.VehicleList
                    },
                    onSelectTab = ::selectTab
                )
            }

            AppScreen.VehicleList -> {
                BackHandler {
                    catalogVm.clearStation()
                    currentScreen = AppScreen.Stations
                }
                VehicleListScreen(
                    station = catalogState.selectedStation,
                    vehicles = catalogState.vehicles,
                    isLoading = catalogState.isLoadingVehicles,
                    errorMessage = catalogState.vehiclesError,
                    onRetry = {
                        catalogState.selectedStation?.let { catalogVm.loadVehicles(stationId = it.id) }
                    },
                    onVehicleClick = { vehicle ->
                        currentScreen = AppScreen.VehicleDetail(vehicle = vehicle, returnTo = screen)
                    },
                    onBack = {
                        catalogVm.clearStation()
                        currentScreen = AppScreen.Stations
                    }
                )
            }

            is AppScreen.VehicleDetail -> {
                BackHandler { currentScreen = screen.returnTo }
                VehicleDetailScreen(
                    vehicle = screen.vehicle,
                    onBack = { currentScreen = screen.returnTo },
                    onReserveClick = { vehicle ->
                        ifAllPaid {
                            reservationVm.clearError()
                            currentScreen = AppScreen.Booking(vehicle = vehicle, returnTo = screen)
                        }
                    }
                )
            }

            is AppScreen.Booking -> {
                BackHandler { currentScreen = screen.returnTo }
                BookingScreen(
                    vehicle = screen.vehicle,
                    isLoading = reservationState.isLoading,
                    errorMessage = reservationState.errorMessage,
                    onBack = { currentScreen = screen.returnTo },
                    onConfirmReserve = {
                        reservationVm.createReservation(screen.vehicle.id) {
                            catalogVm.loadStations(lastLat, lastLng)
                            currentScreen = AppScreen.BookingSuccess
                        }
                    }
                )
            }

            AppScreen.BookingSuccess -> {
                val active = reservationState.activeReservation
                if (active == null) {
                    LaunchedEffect(Unit) { currentScreen = AppScreen.Stations }
                } else {
                    BackHandler { currentScreen = AppScreen.Stations }
                    BookingSuccessScreen(
                        reservation = active,
                        holdEndsAt = reservationState.holdEndsAt,
                        isCancelling = reservationState.isLoading,
                        errorMessage = reservationState.errorMessage,
                        onBack = { currentScreen = AppScreen.Stations },
                        onScanQrClick = {
                            tripVm.clearVerifyState()
                            currentScreen = AppScreen.QrScan(returnTo = AppScreen.BookingSuccess)
                        },
                        onCancelConfirmed = {
                            reservationVm.cancelReservation(active.id) {
                                refreshAllData()
                                currentScreen = AppScreen.Stations
                            }
                        },
                        onExpired = {
                            reservationVm.clearActiveLocal()
                            refreshAllData()
                            currentScreen = AppScreen.Stations
                        }
                    )
                }
            }

            is AppScreen.QrScan -> {
                BackHandler { currentScreen = screen.returnTo }
                val reservedCode = reservationState.activeReservation?.vehicle?.vehicleCode
                QrScanScreen(
                    isLoading = tripState.isLoading,
                    suggestedCode = reservedCode,
                    onClose = { currentScreen = screen.returnTo },
                    onSubmitCode = { code, latitude, longitude ->
                        tripVm.verifyQr(
                            code = code,
                            latitude = latitude,
                            longitude = longitude,
                            onSuccess = {
                                currentScreen = AppScreen.ConfirmRental(returnTo = screen.returnTo)
                            },
                            onError = { msg ->
                                reservationVm.loadActiveReservation()
                                historyVm.loadHistory()
                                currentScreen = AppScreen.QrScanError(message = msg, returnTo = screen.returnTo)
                            }
                        )
                    }
                )
            }

            is AppScreen.QrScanError -> {
                BackHandler { currentScreen = screen.returnTo }
                QrScanErrorScreen(
                    errorMessage = screen.message,
                    onClose = { currentScreen = screen.returnTo },
                    onRetry = {
                        tripVm.clearVerifyState()
                        currentScreen = AppScreen.QrScan(returnTo = screen.returnTo)
                    }
                )
            }

            is AppScreen.ConfirmRental -> {
                val verified = tripState.verifiedQr
                if (verified == null) {
                    LaunchedEffect(Unit) { currentScreen = screen.returnTo }
                } else {
                    BackHandler { currentScreen = screen.returnTo }
                    ConfirmRentalScreen(
                        verified = verified,
                        isLoading = tripState.isLoading,
                        errorMessage = tripState.errorMessage,
                        onBack = { currentScreen = screen.returnTo },
                        onCancel = {
                            tripVm.clearVerifyState()
                            currentScreen = screen.returnTo
                        },
                        onConfirmStart = {
                            tripVm.startTrip(verified.vehicleId) {
                                reservationVm.clearActiveLocal()
                                catalogVm.loadStations(lastLat, lastLng)
                                currentScreen = AppScreen.ActiveRental
                            }
                        }
                    )
                }
            }

            AppScreen.ActiveRental -> {
                val ongoing = tripState.ongoingTrip
                if (ongoing == null) {
                    LaunchedEffect(Unit) { currentScreen = AppScreen.Stations }
                } else {
                    BackHandler { currentScreen = AppScreen.Stations }
                    val track by TripTracker.track.collectAsState()
                    ActiveRentalScreen(
                        trip = ongoing,
                        startedAt = tripState.ongoingStartedAt,
                        stations = catalogState.stations,
                        track = track?.takeIf { it.tripId == ongoing.id },
                        isCompleting = tripState.isLoading,
                        errorMessage = tripState.errorMessage,
                        onBack = { currentScreen = AppScreen.Stations },
                        onCompleteTrip = { latitude, longitude ->
                            tripVm.completeTrip(ongoing.id, latitude, longitude) {
                                refreshAllData()
                                currentScreen = AppScreen.ReturnSummary
                            }
                        }
                    )
                }
            }

            AppScreen.ReturnSummary -> {
                val completed = tripState.completedTrip
                if (completed == null) {
                    LaunchedEffect(Unit) { currentScreen = AppScreen.Stations }
                } else {
                    BackHandler {
                        tripVm.clearCompletedTrip()
                        currentScreen = AppScreen.Stations
                    }
                    ReturnSummaryScreen(
                        trip = completed,
                        payment = tripState.completedPayment,
                        review = tripState.completedReview,
                        route = tripState.completedRoute,
                        isPaying = tripState.isPaying,
                        isReviewing = tripState.isReviewing,
                        errorMessage = tripState.errorMessage,
                        onPay = { method ->
                            tripVm.simulatePayment(completed.id, method) {
                                historyVm.loadHistory()
                            }
                        },
                        onSubmitReview = { rating, comment ->
                            tripVm.submitReview(completed.id, rating, comment) {
                                historyVm.loadHistory()
                            }
                        },
                        onGoHome = {
                            tripVm.clearCompletedTrip()
                            refreshAllData()
                            currentScreen = AppScreen.Stations
                        },
                        onViewHistory = {
                            val tripId = completed.id
                            tripVm.clearCompletedTrip()
                            historyVm.loadHistory()
                            historyVm.loadTripDetail(tripId)
                            currentScreen = AppScreen.HistoryDetail
                        }
                    )
                }
            }

            AppScreen.History -> {
                BackHandler { currentScreen = AppScreen.Stations }
                RentalHistoryScreen(
                    items = historyState.items,
                    selectedFilter = historyState.selectedFilter,
                    isLoading = historyState.isLoading,
                    errorMessage = historyState.errorMessage,
                    onSelectFilter = { filter -> historyVm.loadHistory(filter) },
                    onRefresh = { historyVm.loadHistory() },
                    onTripClick = { item ->
                        historyVm.loadTripDetail(item.id)
                        currentScreen = AppScreen.HistoryDetail
                    },
                    onPayHoldFee = { item -> holdFeeToPay = item },
                    onSelectTab = ::selectTab
                )
            }

            AppScreen.HistoryDetail -> {
                BackHandler {
                    historyVm.clearDetail()
                    currentScreen = AppScreen.History
                }
                RentalHistoryDetailScreen(
                    detail = historyState.selectedDetail,
                    isLoading = historyState.isLoadingDetail,
                    isUpdating = historyState.isUpdatingDetail,
                    errorMessage = historyState.detailError,
                    onBack = {
                        historyVm.clearDetail()
                        currentScreen = AppScreen.History
                    },
                    onPayTrip = { tripId, method ->
                        historyVm.payTrip(tripId, method)
                    },
                    onReviewTrip = { tripId, rating, comment ->
                        historyVm.reviewTrip(tripId, rating, comment)
                    }
                )
            }

            AppScreen.Terms -> {
                BackHandler { currentScreen = AppScreen.Settings }
                TermsScreen(onBack = { currentScreen = AppScreen.Settings })
            }

            AppScreen.ChangePassword -> {
                val goBack = {
                    if (authState.isEnteringCode) {
                        authVm.backToForm()
                    } else {
                        authVm.startOver()
                        currentScreen = AppScreen.Settings
                    }
                }
                BackHandler(onBack = goBack)
                ForgotPasswordScreen(
                    accountEmail = currentUser.email,
                    isEnteringCode = authState.isEnteringCode,
                    canResendAt = authState.canResendAt,
                    isLoading = authState.isSubmitting,
                    serverError = authState.errorMessage,
                    onSendCode = authVm::sendResetCode,
                    onResetPassword = { email, code, password ->
                        authVm.resetPassword(context, email, code, password) {
                            Toast.makeText(context, "Đã đổi mật khẩu", Toast.LENGTH_LONG).show()
                            currentScreen = AppScreen.Settings
                        }
                    },
                    onBack = goBack
                )
            }

            AppScreen.Settings -> {
                BackHandler { currentScreen = AppScreen.Stations }
                SettingsScreen(
                    userName = currentUser.fullName,
                    userEmail = currentUser.email,
                    userPhone = currentUser.phone,
                    onSelectTab = ::selectTab,
                    onChangePassword = {
                        authVm.startOver()
                        currentScreen = AppScreen.ChangePassword
                    },
                    onOpenTerms = { currentScreen = AppScreen.Terms },
                    onLogout = {
                        authVm.logout(context)
                        TripTrackingService.stop(context)
                        reservationVm.reset()
                        tripVm.reset()
                        historyVm.reset()
                        authMode = AuthScreenMode.LOGIN
                        currentScreen = AppScreen.Stations
                    }
                )
            }
        }
    }

    if (showUnpaidDialog) {
        UnpaidDialog(
            onPay = {
                showUnpaidDialog = false
                openUnpaid()
            },
            onDismiss = { showUnpaidDialog = false }
        )
    }

    holdFeeToPay?.let { item ->
        PayHoldFeeDialog(
            vehicleText = "${item.vehicleName} · ${item.vehicleCode}",
            amount = FormatUtils.vnd(item.totalFeeVnd),
            isPaying = historyState.isPayingHoldFee,
            errorMessage = historyState.holdFeeError,
            onPay = { method ->
                historyVm.payHoldFee(item.id, method) {
                    holdFeeToPay = null
                    holdFeePaid = FormatUtils.vnd(item.totalFeeVnd) to FormatUtils.paymentMethodVi(method)
                }
            },
            onDismiss = {
                historyVm.clearHoldFeeError()
                holdFeeToPay = null
            }
        )
    }

    holdFeePaid?.let { (amount, method) ->
        PaymentSuccessDialog(amount = amount, method = method, onDismiss = { holdFeePaid = null })
    }
}
