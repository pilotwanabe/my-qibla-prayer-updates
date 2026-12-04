package com.example.myqiblaprayer.data

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.myqiblaprayer.data.cache.GeoFix
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class PlaceName(
    val city: String = "",
    val countryCode: String = "",
    val countryName: String = "",
)

class LocationDataSource(context: Context) {
    private val appContext = context.applicationContext
    private val client = LocationServices.getFusedLocationProviderClient(appContext)

    fun hasPermission(): Boolean = hasForegroundLocation(appContext)

    fun hasBackgroundLocation(): Boolean =
        com.example.myqiblaprayer.data.hasBackgroundLocation(appContext)

    @SuppressLint("MissingPermission")
    fun requestTravelUpdates(pending: PendingIntent) {
        if (!hasBackgroundLocation()) return
        val request = LocationRequest.Builder(Priority.PRIORITY_PASSIVE, TRAVEL_INTERVAL_MS)
            .setMinUpdateIntervalMillis(TRAVEL_INTERVAL_MS)
            .setMinUpdateDistanceMeters(TRAVEL_DISTANCE_METERS)
            .setWaitForAccurateLocation(false)
            .build()
        try {
            client.requestLocationUpdates(request, pending)
        } catch (_: SecurityException) {
            // Permission can be revoked between the check and the request.
        }
    }

    fun removeTravelUpdates(pending: PendingIntent) {
        runCatching { client.removeLocationUpdates(pending) }
    }

    @SuppressLint("MissingPermission")
    suspend fun latestForTravel(): Location? {
        if (!hasBackgroundLocation()) return null
        val last = lastKnownLocation()
        if (last != null && System.currentTimeMillis() - last.time <= TRAVEL_FIX_MS) return last
        val current = try {
            withTimeoutOrNull(8_000) {
                client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await()
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
        return current ?: last
    }

    @SuppressLint("MissingPermission")
    suspend fun lastKnownLocation(): Location? {
        if (!hasPermission()) return null
        return try {
            withTimeoutOrNull(2_000) { client.lastLocation.await() }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    fun locationUpdates(): Flow<Location> = callbackFlow {
        if (!hasPermission()) {
            close()
            return@callbackFlow
        }
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, UPDATE_INTERVAL_MS)
            .setMinUpdateIntervalMillis(FASTEST_INTERVAL_MS)
            .setMinUpdateDistanceMeters(0f)
            .setWaitForAccurateLocation(false)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { location -> trySend(location) }
            }
        }
        try {
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            close()
            return@callbackFlow
        }
        awaitClose { client.removeLocationUpdates(callback) }
    }.conflate()

    @SuppressLint("MissingPermission")
    suspend fun currentLocation(): Location? = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext null
        try {
            val last = withTimeoutOrNull(4_000) { client.lastLocation.await() }
            if (last != null && System.currentTimeMillis() - last.time <= FRESH_FIX_MS) {
                return@withContext last
            }
            val current = withTimeoutOrNull(12_000) {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
            }
            current ?: last
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun reverseGeocode(latitude: Double, longitude: Double): PlaceName = withContext(Dispatchers.IO) {
        val address = withTimeoutOrNull(8_000) { lookup(latitude, longitude) }
        if (address == null) {
            PlaceName()
        } else {
            val city = listOf(
                address.locality,
                address.subLocality,
                address.subAdminArea,
                address.adminArea,
            ).firstOrNull { !it.isNullOrBlank() }.orEmpty()
            PlaceName(
                city = city,
                countryCode = address.countryCode.orEmpty(),
                countryName = address.countryName.orEmpty(),
            )
        }
    }

    fun toFix(location: Location, place: PlaceName): GeoFix {
        return GeoFix(
            latitude = location.latitude,
            longitude = location.longitude,
            altitudeMeters = if (location.hasAltitude()) location.altitude else 0.0,
            city = place.city,
            countryCode = place.countryCode.uppercase(Locale.US),
            countryName = place.countryName,
        )
    }

    private suspend fun lookup(latitude: Double, longitude: Double): Address? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(appContext, Locale.getDefault())
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { continuation ->
                    geocoder.getFromLocation(
                        latitude,
                        longitude,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (continuation.isActive) continuation.resume(addresses.firstOrNull())
                            }

                            override fun onError(errorMessage: String?) {
                                if (continuation.isActive) continuation.resume(null)
                            }
                        },
                    )
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
            }
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val FRESH_FIX_MS = 2 * 60 * 1000L
        const val UPDATE_INTERVAL_MS = 5_000L
        const val FASTEST_INTERVAL_MS = 2_000L
        const val TRAVEL_INTERVAL_MS = 15 * 60 * 1000L
        const val TRAVEL_FIX_MS = 30 * 60 * 1000L
        const val TRAVEL_DISTANCE_METERS = 2_000f
    }
}

fun hasForegroundLocation(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(
        context,
        android.Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
        context,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
}

fun hasBackgroundLocation(context: Context): Boolean {
    if (!hasForegroundLocation(context)) return false
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
    return ContextCompat.checkSelfPermission(
        context,
        android.Manifest.permission.ACCESS_BACKGROUND_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
}
