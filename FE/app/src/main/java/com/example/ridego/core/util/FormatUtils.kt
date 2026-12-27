package com.example.ridego.core.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object FormatUtils {
    private val vnTimeZone: TimeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
    private val vnLocale: Locale = Locale.forLanguageTag("vi-VN")

    fun vnd(amount: Long): String {
        val formatted = String.format(Locale.US, "%,d", amount).replace(',', '.')
        return "${formatted}đ"
    }

    fun countdownMmSs(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val mins = safe / 60
        val secs = safe % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    fun elapsedHhMmSs(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val mins = (safe % 3600) / 60
        val secs = safe % 60
        return String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs)
    }

    fun durationMinutes(minutes: Int?): String {
        if (minutes == null) return "—"
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0 -> "$m phút"
            m == 0 -> "$h giờ"
            else -> "$h giờ $m phút"
        }
    }

    fun vehicleTypeVi(vehicleType: String): String = when (vehicleType.trim().lowercase()) {
        "electric_motorbike" -> "Xe máy điện"
        "electric_bike" -> "Xe đạp điện"
        else -> "Xe đạp"
    }

    fun paymentMethodVi(method: String?): String = when (method?.lowercase()) {
        "vnpay" -> "VNPay"
        "momo" -> "Ví MoMo"
        else -> "Chưa thanh toán"
    }

    fun paymentStatusVi(status: String?): String = when (status?.lowercase()) {
        "succeeded" -> "Đã thanh toán"
        "pending" -> "Chờ thanh toán"
        "failed" -> "Thanh toán thất bại"
        else -> "Chưa thanh toán"
    }

    fun formatDateTimeShort(iso: String?): String {
        val date = parseIso(iso) ?: return "—"
        val fmt = SimpleDateFormat("dd/MM/yyyy · HH:mm", vnLocale).apply { timeZone = vnTimeZone }
        return fmt.format(date)
    }

    fun formatTimeDate(iso: String?): String {
        val date = parseIso(iso) ?: return "—"
        val fmt = SimpleDateFormat("HH:mm · dd/MM/yyyy", vnLocale).apply { timeZone = vnTimeZone }
        return fmt.format(date)
    }

    fun formatTimeOnly(iso: String?): String {
        val date = parseIso(iso) ?: return "—"
        val fmt = SimpleDateFormat("HH:mm", vnLocale).apply { timeZone = vnTimeZone }
        return fmt.format(date)
    }

    fun formatDateOnly(iso: String?): String {
        val date = parseIso(iso) ?: return "—"
        val fmt = SimpleDateFormat("dd/MM/yyyy", vnLocale).apply { timeZone = vnTimeZone }
        return fmt.format(date)
    }

    fun phoneVi(phone: String): String {
        val local = phone.replaceFirst("+84", "0")
        return if (local.length == 10) "${local.take(4)} ${local.substring(4, 7)} ${local.drop(7)}" else local
    }

    fun isoToMillis(iso: String?): Long? = parseIso(iso)?.time

    private fun parseIso(iso: String?): Date? {
        if (iso.isNullOrBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (pattern in patterns) {
            try {
                val parser = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                return parser.parse(iso)
            } catch (_: Exception) {
            }
        }
        return null
    }
}
