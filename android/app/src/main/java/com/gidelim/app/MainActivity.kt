package com.gidelim.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FriendRepository
import com.gidelim.app.data.ProfileRepository
import com.gidelim.app.data.SettingsRepository
import com.gidelim.app.ui.GidelimApp
import com.gidelim.app.ui.theme.GidelimTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        EventRepository.init(this) // kayıtlı ilgi alanlarını yükle
        SettingsRepository.init(this) // kayıtlı temayı yükle
        ProfileRepository.init(this) // kayıtlı profil bilgileri
        AuthRepository.init(this) // giriş yapılmış mı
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

    // gidelim://davet/kullaniciadi bağlantısıyla açıldıysa daveti ekrana bırak (GidelimApp sorar)
    private fun handleInvite(intent: Intent?) {
        val link = intent?.data?.toString() ?: return
        FriendRepository.parseInvite(link)?.let { FriendRepository.pendingInvite = it }
    }
}
