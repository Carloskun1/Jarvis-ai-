package com.dcm.jarvis.system.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class PlaceFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val address: String?
) {
    val coordinatesText: String
        get() = "%.5f, %.5f".format(latitude, longitude)

    val mapsUrl: String
        get() = "https://www.google.com/maps/search/?api=1&query=$latitude,$longitude"
}

/** Ubicación real mediante Fused Location Provider. */
class LocationProvider(private val context: Context) {

    private val client: FusedLocationProviderClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun currentFix(timeoutMs: Long = 15_000): PlaceFix? {
        if (!hasPermission()) return null
        val location = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Location?> { cont ->
                val request = CurrentLocationRequest.Builder()
                    .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                    .setDurationMillis(timeoutMs)
                    .build()
                client.getCurrentLocation(request, null)
                    .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            }
        } ?: return null
        return PlaceFix(
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = location.accuracy,
            address = reverseGeocode(location)
        )
    }

    private fun reverseGeocode(location: Location): String? = runCatching {
        @Suppress("DEPRECATION")
        Geocoder(context, java.util.Locale.getDefault()).getFromLocation(location.latitude, location.longitude, 1)
            ?.firstOrNull()
            ?.let { address ->
                listOfNotNull(
                    address.thoroughfare,
                    address.locality,
                    address.adminArea,
                    address.countryName
                ).distinct().joinToString(", ")
            }
    }.getOrNull()
}
