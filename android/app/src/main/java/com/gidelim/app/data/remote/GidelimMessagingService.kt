package com.gidelim.app.data.remote

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.gidelim.app.MainActivity
import com.gidelim.app.R
import com.gidelim.app.data.NotificationRepository
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

// Firebase Cloud Messaging: sunucudaki "push" fonksiyonu her yeni bildirimde telefona mesaj yollar
// (başlık + metin, data: type, notification_id ve event_id / group_id / invite_id ...).
// - Uygulama kapalıyken / arka plandayken bildirimi Android kendisi gösterir; dokununca MainActivity
//   bu data alanlarıyla açılır.
// - Uygulama açıkken mesaj buraya gelir: bildirimi biz gösteririz, rozet artar.
// - Token yenilenince sunucuya kaydedilir (giriş yapılmışsa).
class GidelimMessagingService : FirebaseMessagingService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onNewToken(token: String) {
        scope.launch { NotificationRepository.onToken(token) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.notification?.title ?: message.data["title"] ?: return
        val body = message.notification?.body ?: message.data["body"] ?: ""
        scope.launch { NotificationRepository.onPushReceived() }
        show(this, title, body, message.data)
    }

    companion object {
        // Yüksek önemli kanal: bildirim ekranın üstünden açılır pencere olarak iner (heads-up).
        // Android bir kanalın önemini sonradan değiştirmeye izin vermediği için ilk sürümdeki
        // "gidelim_default" (normal önem) kanalı silinip bu yeni kanal kullanılıyor.
        const val CHANNEL_ID = "gidelim_alerts"
        private const val OLD_CHANNEL_ID = "gidelim_default"

        // Bildirim kanalı (Android 8+). Açılışta oluşturulur; arka plandaki bildirimler de bunu kullanır.
        fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.deleteNotificationChannel(OLD_CHANNEL_ID)
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notifications_channel),
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(channel)
        }

        // Bu telefonun token'ını al ve (giriş yapılmışsa) sunucuya kaydet
        fun fetchToken() {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                CoroutineScope(SupervisorJob() + Dispatchers.Main).launch { NotificationRepository.onToken(token) }
            }
        }

        private fun show(context: Context, title: String, body: String, data: Map<String, String>) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return // kullanıcı bildirim iznini vermedi; uygulama içi Bildirimler sekmesinde yine görünür
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                data.forEach { (k, v) -> putExtra(k, v) }
            }
            val requestCode = data["notification_id"]?.toIntOrNull() ?: 0
            val pending = PendingIntent.getActivity(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notifications)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(pending)
                .setPriority(NotificationCompat.PRIORITY_HIGH) // Android 7 ve altı için üstten açılır pencere
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(requestCode, notification)
        }
    }
}
