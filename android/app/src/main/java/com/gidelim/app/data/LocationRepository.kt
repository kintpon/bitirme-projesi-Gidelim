package com.gidelim.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.roundToInt

// Kullanıcının konumu ve etkinliklere olan mesafe.
// Android'in kendi konum servisi (LocationManager) kullanılıyor; ek kütüphane yok.
object LocationRepository {

    // Bilinen son konum; izin yoksa ya da henüz bulunamadıysa null.
    // mutableStateOf: konum gelince mesafeler ekranda kendiliğinden görünür.
    var userLocation by mutableStateOf<Location?>(null)
        private set

    val permissions = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    fun hasPermission(context: Context): Boolean = permissions.any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    // İzin varsa konumu tazeler: önce bilinen son konumu alır, sonra bir kez taze konum ister.
    @SuppressLint("MissingPermission") // izin kontrolü hasPermission ile yapılıyor
    fun refresh(context: Context) {
        if (!hasPermission(context)) return
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = manager.getProviders(true)

        // Telefonun hatırladığı en yeni konum (anında gelir)
        providers
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
            ?.let { userLocation = it }

        // Taze konum için tek seferlik istek (ağ konumu daha hızlı, yoksa GPS)
        val provider = when {
            LocationManager.NETWORK_PROVIDER in providers -> LocationManager.NETWORK_PROVIDER
            LocationManager.GPS_PROVIDER in providers -> LocationManager.GPS_PROVIDER
            else -> return
        }
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                userLocation = location
                manager.removeUpdates(this) // bir kez yeterli, pil harcamasın
            }
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("Eski Android sürümleri için")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        runCatching {
            manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
        }
    }

    // Kullanıcıdan bir noktaya kuş uçuşu mesafe (km). Konum bilinmiyorsa null.
    fun distanceKm(lat: Double, lng: Double): Double? {
        val user = userLocation ?: return null
        val result = FloatArray(1)
        Location.distanceBetween(user.latitude, user.longitude, lat, lng, result)
        return result[0] / 1000.0
    }

    // 0,85 → "850 m", 2,34 → "2,3 km"
    fun distanceText(km: Double): String =
        if (km < 1) "${(km * 1000).roundToInt()} m"
        else String.format(Locale.forLanguageTag("tr"), "%.1f km", km)
}
