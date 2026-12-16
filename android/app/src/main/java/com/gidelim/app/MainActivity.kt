package com.gidelim.app

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FriendRepository
import com.gidelim.app.data.GroupRepository
import com.gidelim.app.data.LocationRepository
import com.gidelim.app.data.NotificationRepository
import com.gidelim.app.data.ProfileRepository
import com.gidelim.app.data.SettingsRepository
import com.gidelim.app.data.remote.SupabaseAuthApi
import com.gidelim.app.data.remote.SupabaseEventApi
import com.gidelim.app.data.remote.SupabaseFriendApi
import com.gidelim.app.data.remote.SupabaseGroupApi
import com.gidelim.app.data.remote.GidelimMessagingService
import com.gidelim.app.data.remote.SupabaseNotificationApi
import com.gidelim.app.ui.GidelimApp
import com.gidelim.app.ui.theme.GidelimTheme

// AppCompatActivity: uygulama içi dil seçimi (AppCompatDelegate) bunu istiyor; Compose aynen çalışır.
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Ekran yazıları hangi dilde açıldı? ("Dile göre" tarih biçimi ve fiyat yazısı buna bakar)
        SettingsRepository.uiEnglish = getString(R.string.lang_code) == "en"
        EventRepository.init(this) // kayıtlı ilgi alanlarını yükle
        SettingsRepository.init(this) // kayıtlı temayı yükle
        ProfileRepository.init(this) // kayıtlı profil bilgileri
        // Veriler sunucudan (Supabase): etkinlikler, hesap ve profil, arkadaşlar, gruplar
        EventRepository.api = SupabaseEventApi()
        FriendRepository.api = SupabaseFriendApi()
        GroupRepository.api = SupabaseGroupApi()
        NotificationRepository.api = SupabaseNotificationApi()
        val authApi = SupabaseAuthApi()
        AuthRepository.api = authApi
        AuthRepository.waitForSession() // telefonda kayıtlı oturum var mı, bakılana kadar bekleme göster
        authApi.observeSession(lifecycleScope)
        LocationRepository.init(this) // elle seçilen ilçe
        // Push bildirimleri: kanal, bu telefonun token'ı; giriş yapılınca token hesaba bağlanır, rozet güncellenir
        GidelimMessagingService.createChannel(this)
        GidelimMessagingService.fetchToken()
        lifecycleScope.launch {
            snapshotFlow { AuthRepository.isLoggedIn }.collect { loggedIn ->
                if (loggedIn) {
                    NotificationRepository.registerDevice()
                    NotificationRepository.refreshCountQuietly()
                }
            }
        }
        handleInvite(intent)
        handlePush(intent)
        enableEdgeToEdge()
        setContent {
            GidelimTheme {
                GidelimApp()
            }
        }
    }

    // Uygulama açıkken bir davet bağlantısı açılırsa (launchMode="singleTask")
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleInvite(intent)
        handlePush(intent)
    }

    // Push bildirimine dokunularak açıldıysa: data alanları intent'te (type, notification_id, event_id ...).
    // İlgili ekranı GidelimApp açar (NotificationRepository.pendingTarget).
    private fun handlePush(intent: Intent?) {
        val extras = intent?.extras ?: return
        val type = extras.getString("type") ?: return
        val data = extras.keySet().mapNotNull { key -> extras.getString(key)?.let { key to it } }.toMap()
        intent.removeExtra("type") // ekran döndürülünce tekrar açılmasın
        lifecycleScope.launch { NotificationRepository.openFromPush(type, data) }
    }

    // Davet bağlantısıyla (gidelim://davet/<kod>, web sayfası açar) açıldıysa kodu ekrana bırak (GidelimApp sorar)
    private fun handleInvite(intent: Intent?) {
        val link = intent?.data?.toString() ?: return
        FriendRepository.parseInvite(link)?.let { FriendRepository.pendingInvite = it }
    }
}
