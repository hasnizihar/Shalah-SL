package com.example.feature.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.domain.model.GpsFailure
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs

sealed class DeviceLocationOutcome {
    data class Coordinates(val lat: Double, val lng: Double) : DeviceLocationOutcome()
    data class Failed(val failure: GpsFailure) : DeviceLocationOutcome()
}

class LocationHelper(private val context: Context) {

    fun requiredPermissions(): Array<String> = arrayOf(
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.ACCESS_FINE_LOCATION,
    )

    fun hasFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasCoarseLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasAnyLocationPermission(): Boolean =
        hasFineLocationPermission() || hasCoarseLocationPermission()

    fun isLocationEnabled(): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return runCatching { LocationManagerCompat.isLocationEnabled(lm) }.getOrDefault(false)
    }

    /**
     * Acquires device coordinates using a resilient multi-stage fallback pipeline:
     * 1. Play Services FusedLocationProviderClient.getCurrentLocation (with active duration)
     * 2. Play Services FusedLocationProviderClient.lastLocation
     * 3. Play Services one-shot requestLocationUpdates
     * 4. Android native LocationManager active fix (GPS / Fused / Network)
     * 5. Android native LocationManager getLastKnownLocation across enabled/passive providers
     */
    suspend fun fetchCoarseCoordinates(): DeviceLocationOutcome {
        if (!hasAnyLocationPermission()) {
            return DeviceLocationOutcome.Failed(GpsFailure.PermissionDenied)
        }
        if (!isLocationEnabled()) {
            return DeviceLocationOutcome.Failed(GpsFailure.LocationServicesDisabled)
        }

        val hasFine = hasFineLocationPermission()
        val primaryPriority = if (hasFine) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        // Stage 1: Fused current location with explicit wait duration
        var location = fetchFusedCurrentLocation(primaryPriority, timeoutMs = 6_000L)

        // Stage 2: Fused cached lastLocation
        if (!location.isUsable()) {
            location = fetchFusedLastLocation(timeoutMs = 2_000L)
        }

        // Stage 3: Fused one-shot active location update (helps cold GPS/emulator fixes)
        if (!location.isUsable()) {
            location = fetchFusedSingleUpdate(primaryPriority, timeoutMs = 4_500L)
        }

        // Stage 4: Native LocationManager active fix (works even without Google Play Services)
        if (!location.isUsable()) {
            location = fetchNativeCurrentLocation(hasFine = hasFine, timeoutMs = 4_500L)
        }

        // Stage 5: Native LocationManager lastKnownLocation across all available providers
        if (!location.isUsable()) {
            location = fetchBestNativeLastKnownLocation(hasFine = hasFine)
        }

        return if (location != null && location.isUsable()) {
            DeviceLocationOutcome.Coordinates(location.latitude, location.longitude)
        } else {
            Log.w(TAG, "All location stages returned null/unusable (hasFine=$hasFine)")
            DeviceLocationOutcome.Failed(GpsFailure.LocationUnavailable)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFusedCurrentLocation(priority: Int, timeoutMs: Long): Location? {
        if (!hasAnyLocationPermission()) return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Location?> { cont ->
                val cts = CancellationTokenSource()
                cont.invokeOnCancellation { cts.cancel() }
                try {
                    val fusedClient = LocationServices.getFusedLocationProviderClient(context)
                    val request = CurrentLocationRequest.Builder()
                        .setPriority(priority)
                        .setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL)
                        .setMaxUpdateAgeMillis(MAX_CACHED_AGE_MS)
                        .setDurationMillis((timeoutMs - 500L).coerceAtLeast(1_500L))
                        .build()

                    fusedClient.getCurrentLocation(request, cts.token)
                        .addOnSuccessListener { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                        .addOnFailureListener { e ->
                            Log.w(TAG, "Fused getCurrentLocation failed: ${e.message}")
                            if (cont.isActive) cont.resume(null)
                        }
                        .addOnCanceledListener {
                            if (cont.isActive) cont.resume(null)
                        }
                } catch (e: SecurityException) {
                    Log.w(TAG, "Fused getCurrentLocation SecurityException: ${e.message}")
                    if (cont.isActive) cont.resume(null)
                } catch (e: Exception) {
                    Log.w(TAG, "Fused getCurrentLocation unavailable: ${e.message}")
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFusedLastLocation(timeoutMs: Long): Location? {
        if (!hasAnyLocationPermission()) return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Location?> { cont ->
                try {
                    val fusedClient = LocationServices.getFusedLocationProviderClient(context)
                    fusedClient.lastLocation
                        .addOnSuccessListener { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                        .addOnFailureListener { e ->
                            Log.w(TAG, "Fused lastLocation failed: ${e.message}")
                            if (cont.isActive) cont.resume(null)
                        }
                        .addOnCanceledListener {
                            if (cont.isActive) cont.resume(null)
                        }
                } catch (e: SecurityException) {
                    if (cont.isActive) cont.resume(null)
                } catch (e: Exception) {
                    Log.w(TAG, "Fused lastLocation unavailable: ${e.message}")
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFusedSingleUpdate(priority: Int, timeoutMs: Long): Location? {
        if (!hasAnyLocationPermission()) return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Location?> { cont ->
                try {
                    val fusedClient = LocationServices.getFusedLocationProviderClient(context)
                    val request = LocationRequest.Builder(priority, 500L)
                        .setMinUpdateIntervalMillis(250L)
                        .setMaxUpdates(1)
                        .setDurationMillis((timeoutMs - 400L).coerceAtLeast(1_500L))
                        .build()

                    val callback = object : LocationCallback() {
                        override fun onLocationResult(result: LocationResult) {
                            fusedClient.removeLocationUpdates(this)
                            val loc = result.lastLocation ?: result.locations.firstOrNull()
                            if (cont.isActive) cont.resume(loc)
                        }
                    }

                    cont.invokeOnCancellation {
                        runCatching { fusedClient.removeLocationUpdates(callback) }
                    }

                    fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                        .addOnFailureListener { e ->
                            Log.w(TAG, "Fused requestLocationUpdates failed: ${e.message}")
                            runCatching { fusedClient.removeLocationUpdates(callback) }
                            if (cont.isActive) cont.resume(null)
                        }
                } catch (e: SecurityException) {
                    if (cont.isActive) cont.resume(null)
                } catch (e: Exception) {
                    Log.w(TAG, "Fused requestLocationUpdates unavailable: ${e.message}")
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchNativeCurrentLocation(hasFine: Boolean, timeoutMs: Long): Location? {
        if (!hasAnyLocationPermission()) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null

        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (hasFine) {
                add(LocationManager.GPS_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
        }.filter { provider ->
            runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)
        }

        if (candidates.isEmpty()) return null

        val perProviderTimeout = (timeoutMs / candidates.size).coerceAtLeast(1_800L)
        for (provider in candidates) {
            val loc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                requestNativeCurrentLocationApi30(lm, provider, perProviderTimeout)
            } else {
                requestNativeSingleUpdateLegacy(lm, provider, perProviderTimeout)
            }
            if (loc.isUsable()) return loc
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestNativeCurrentLocationApi30(
        lm: LocationManager,
        provider: String,
        timeoutMs: Long,
    ): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !hasAnyLocationPermission()) return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Location?> { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                try {
                    lm.getCurrentLocation(
                        provider,
                        signal,
                        ContextCompat.getMainExecutor(context),
                    ) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                } catch (e: SecurityException) {
                    if (cont.isActive) cont.resume(null)
                } catch (e: Exception) {
                    Log.w(TAG, "Native getCurrentLocation($provider) failed: ${e.message}")
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestNativeSingleUpdateLegacy(
        lm: LocationManager,
        provider: String,
        timeoutMs: Long,
    ): Location? {
        if (!hasAnyLocationPermission()) return null
        return withContext(Dispatchers.Main.immediate) {
            withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            runCatching { lm.removeUpdates(this) }
                            if (cont.isActive) cont.resume(location)
                        }

                        @Deprecated("Deprecated in Android API 29")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

                        override fun onProviderDisabled(provider: String) {
                            runCatching { lm.removeUpdates(this) }
                            if (cont.isActive) cont.resume(null)
                        }
                    }

                    cont.invokeOnCancellation {
                        runCatching { lm.removeUpdates(listener) }
                    }

                    try {
                        lm.requestLocationUpdates(
                            provider,
                            0L,
                            0f,
                            listener,
                            Looper.getMainLooper(),
                        )
                    } catch (e: SecurityException) {
                        if (cont.isActive) cont.resume(null)
                    } catch (e: Exception) {
                        Log.w(TAG, "Native requestLocationUpdates($provider) failed: ${e.message}")
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchBestNativeLastKnownLocation(hasFine: Boolean): Location? {
        if (!hasAnyLocationPermission()) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null

        val providers = buildList {
            if (hasFine) add(LocationManager.GPS_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (hasFine) add(LocationManager.PASSIVE_PROVIDER)
        }

        val candidates = providers.mapNotNull { provider ->
            try {
                lm.getLastKnownLocation(provider)
            } catch (_: SecurityException) {
                null
            } catch (_: Exception) {
                null
            }
        }.filter { it.isUsable() }

        return candidates.maxByOrNull { it.time }
    }

    private fun Location?.isUsable(): Boolean {
        if (this == null) return false
        if (latitude.isNaN() || longitude.isNaN()) return false
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return false
        // Ignore uninitialized (0.0, 0.0) "Null Island" coordinates
        if (abs(latitude) < 0.0001 && abs(longitude) < 0.0001) return false
        return true
    }

    companion object {
        private const val TAG = "SalahSlLocationHelper"
        private const val MAX_CACHED_AGE_MS = 60_000L
    }
}
