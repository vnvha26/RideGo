package com.example.ridego.core.network

import org.json.JSONArray
import org.json.JSONObject
import retrofit2.HttpException
import java.io.IOException

class ApiException(message: String, val code: Int?) : Exception(message)

val Throwable.isConnectionError: Boolean
    get() = this is ApiException && (code == null || code >= 500)

suspend fun <T> safeApiCall(block: suspend () -> T): Result<T> {
    return try {
        Result.success(block())
    } catch (e: HttpException) {
        val raw = e.response()?.errorBody()?.string().orEmpty()
        Result.failure(ApiException(parseErrorMessage(raw, e.code()), e.code()))
    } catch (e: IOException) {
        Result.failure(ApiException("Không có kết nối. Hãy kiểm tra mạng rồi thử lại.", null))
    } catch (e: Exception) {
        Result.failure(Exception(e.message ?: "Đã xảy ra lỗi"))
    }
}

private fun parseErrorMessage(raw: String, code: Int): String {
    if (raw.isBlank()) return "Yêu cầu thất bại (HTTP $code)"
    return try {
        val json = JSONObject(raw)
        when (val msg = json.opt("message")) {
            is String -> msg
            is JSONArray -> (0 until msg.length()).joinToString("\n") { msg.getString(it) }
            else -> "Yêu cầu thất bại (HTTP $code)"
        }
    } catch (_: Exception) {
        "Yêu cầu thất bại (HTTP $code)"
    }
}