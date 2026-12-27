package com.example.ridego

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ridego.feature.trip.tracking.TripTracker
import com.example.ridego.navigation.RideGoApp
import com.example.ridego.ui.theme.RideGoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TripTracker.init(filesDir)
        enableEdgeToEdge()
        setContent {
            RideGoTheme(darkTheme = false, dynamicColor = false) {
                RideGoApp()
            }
        }
    }
}
