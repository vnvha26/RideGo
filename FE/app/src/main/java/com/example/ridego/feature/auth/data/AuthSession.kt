package com.example.ridego.feature.auth.data

import android.content.Context
import com.example.ridego.core.network.AuthTokenHolder

object AuthSession {
    private const val PREF_NAME = "ridego_auth_prefs"
    private const val KEY_TOKEN = "access_token"

    fun saveToken(context: Context, token: String) {
        AuthTokenHolder.accessToken = token
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TOKEN, token)
            .apply()
    }

    fun loadToken(context: Context): String? {
        val token = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TOKEN, null)
        AuthTokenHolder.accessToken = token
        return token
    }

    fun clear(context: Context) {
        AuthTokenHolder.accessToken = null
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_TOKEN)
            .apply()
    }
}
