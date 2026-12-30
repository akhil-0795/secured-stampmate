package com.example.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat

data class SimpleCoordinates(
    val latitude: Double,
    val longitude: Double,
)

/**
 * Reads the device's best cached approximate location using Android's built-in
 * LocationManager (foreground only, zero paid Maps/Play Services SDKs).
 */
fun readApproximateLocation(context: Context): SimpleCoordinates? {
    val hasCoarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    if (!hasCoarse) return null

    val manager = context.getSystemService(LocationManager::class.java) ?: return null
    return try {
        val providers = manager.getProviders(true)
        var best: Location? = null
        for (provider in providers) {
            val loc = try {
                manager.getLastKnownLocation(provider)
            } catch (_: SecurityException) {
                null
            } ?: continue
            if (best == null || loc.accuracy < best.accuracy) {
                best = loc
            }
        }
        best?.let { SimpleCoordinates(it.latitude, it.longitude) }
    } catch (_: Exception) {
        null
    }
}

fun hasCoarseLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
