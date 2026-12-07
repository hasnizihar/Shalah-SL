package com.example.feature.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.domain.model.GpsFailure
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

sealed class DeviceLocationOutcome {
    data class Coordinates(val lat: Double, val lng: Double) : DeviceLocationOutcome()
    data class Failed(val failure: GpsFailure) : DeviceLocationOutcome()
}

class LocationHelper(private val context: Context) {

    fun hasCoarseLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isLocationEnabled(): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return LocationManagerCompat.isLocationEnabled(lm)
    }

    fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        @Suppress("DEPRECATION")
        return cm.activeNetworkInfo?.isConnected == true
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCoarseCoordinates(): DeviceLocationOutcome {
        if (!hasCoarseLocationPermission()) {
            return DeviceLocationOutcome.Failed(GpsFailure.PermissionDenied)
        }
        if (!isLocationEnabled()) {
            return DeviceLocationOutcome.Failed(GpsFailure.LocationServicesDisabled)
        }
        if (!isNetworkConnected()) {
            return DeviceLocationOutcome.Failed(GpsFailure.NetworkUnavailable)
        }

        val fusedClient = LocationServices.getFusedLocationProviderClient(context)
        val freshLocation = withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<Location?> { cont ->
                val cts = CancellationTokenSource()
                cont.invokeOnCancellation { cts.cancel() }
                fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                    .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            }
        }

        val location = freshLocation ?: withTimeoutOrNull(3_000L) {
            suspendCancellableCoroutine<Location?> { cont ->
                fusedClient.lastLocation
                    .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            }
        }

        return if (location != null) {
            DeviceLocationOutcome.Coordinates(location.latitude, location.longitude)
        } else {
            DeviceLocationOutcome.Failed(GpsFailure.LocationUnavailable)
        }
    }
}
