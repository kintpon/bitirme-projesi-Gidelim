package com.gidelim.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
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
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Kullanıcının konumu ve etkinliklere olan mesafe.
// İki kaynak var: telefonun konumu (Android'in LocationManager'ı, ek kütüphane yok)
// ya da kullanıcının elle seçtiği ilçe. İlçe seçiliyse o kullanılır.
object LocationRepository {

    private var prefs: SharedPreferences? = null

    // Elle seçilen ilçe; null ise telefonun konumu kullanılır.
    var district by mutableStateOf<District?>(null)
        private set

    // Mesafe hesaplanabiliyor mu (telefon konumu ya da ilçe var mı)
    val hasLocation: Boolean get() = district != null || userLocation != null

    // Uygulama açılırken bir kez (MainActivity): kayıtlı ilçeyi yükler.
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("gidelim", Context.MODE_PRIVATE)
        prefs = p
        val saved = p.getString("district", null)
        district = DISTRICTS.find { it.name == saved }
    }

    fun chooseDistrict(newDistrict: District) {
        district = newDistrict
        prefs?.edit()?.putString("district", newDistrict.name)?.apply()
    }

    fun clearDistrict() {
        district = null
        prefs?.edit()?.remove("district")?.apply()
    }

    // "Konumumu kullan" seçilip izin verildi: ilçe seçimini bırak, telefonun konumunu al.
    fun useDeviceLocation(context: Context) {
        clearDistrict()
        refresh(context)
    }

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

    // "Yakınımdakiler" aramasında sunucuya gönderilen nokta: ilçe seçiliyse ilçe merkezi,
    // değilse telefonun konumu; ikisi de yoksa null. Sunucu bunu sadece o aramada kullanır, kaydetmez.
    fun origin(): Pair<Double, Double>? =
        district?.let { it.lat to it.lng } ?: userLocation?.let { it.latitude to it.longitude }

    // Kullanıcıdan bir noktaya kuş uçuşu mesafe (km). Konum bilinmiyorsa null.
    // İlçe seçiliyse ilçe merkezinden, değilse telefonun konumundan ölçülür.
    fun distanceKm(lat: Double, lng: Double): Double? {
        district?.let { return haversineKm(it.lat, it.lng, lat, lng) }
        val user = userLocation ?: return null
        return haversineKm(user.latitude, user.longitude, lat, lng)
    }

    // İki nokta arası kuş uçuşu mesafe (km), dünyayı küre sayarak.
    fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2) * sin(dLng / 2)
        return 2 * 6371.0 * asin(sqrt(a))
    }

    // 0,85 → "850 m", 2,34 → "2,3 km"
    fun distanceText(km: Double): String =
        if (km < 1) "${(km * 1000).roundToInt()} m"
        else String.format(if (SettingsRepository.uiEnglish) Locale.ENGLISH else Locale.forLanguageTag("tr"), "%.1f km", km)
}
