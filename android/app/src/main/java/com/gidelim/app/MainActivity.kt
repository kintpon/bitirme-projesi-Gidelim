package com.gidelim.app

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FriendRepository
import com.gidelim.app.data.GroupRepository
import com.gidelim.app.data.LocationRepository
import com.gidelim.app.data.ProfileRepository
import com.gidelim.app.data.SettingsRepository
import com.gidelim.app.data.remote.SupabaseAuthApi
import com.gidelim.app.data.remote.SupabaseEventApi
import com.gidelim.app.data.remote.SupabaseFriendApi
import com.gidelim.app.data.remote.SupabaseGroupApi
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
        val authApi = SupabaseAuthApi()
        AuthRepository.api = authApi
        AuthRepository.waitForSession() // telefonda kayıtlı oturum var mı, bakılana kadar bekleme göster
        authApi.observeSession(lifecycleScope)
        LocationRepository.init(this) // elle seçilen ilçe
        handleInvite(intent)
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
    }

    // Davet bağlantısıyla (gidelim://davet/<kod>, web sayfası açar) açıldıysa kodu ekrana bırak (GidelimApp sorar)
    private fun handleInvite(intent: Intent?) {
        val link = intent?.data?.toString() ?: return
        FriendRepository.parseInvite(link)?.let { FriendRepository.pendingInvite = it }
    }
}
