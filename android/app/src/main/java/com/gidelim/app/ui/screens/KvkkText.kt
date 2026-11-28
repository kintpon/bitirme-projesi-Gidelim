package com.gidelim.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// KVKK aydınlatma metni (6698 sayılı Kanun m.10 ve Aydınlatma Yükümlülüğü Tebliği'ne göre).
// Köşeli parantez [ ] içindeki yerleri ekip dolduracak.
// Not: Aydınlatma metni "kabul edilmez", sadece okunur. Kurul'un 18.02.2026 tarihli
// 2026/347 sayılı ilke kararı gereği kayıt ekranında "okudum ve anladım" yazıyor.
// Uygulama değişirse (ör. konum sunucuya gönderilmeye başlarsa) bu metin de güncellenmeli.

data class KvkkSection(val title: String, val body: String)

const val KVKK_TITLE = "Kişisel Verilerin Korunması Aydınlatma Metni"
const val KVKK_UPDATED = "Son güncelleme: [tarih]"

val KVKK_SECTIONS = listOf(
    KvkkSection(
        "",
        "Bu metin, 6698 sayılı Kişisel Verilerin Korunması Kanunu'nun (KVKK) 10. maddesi uyarınca, " +
            "Gidelim uygulamasını kullanırken kişisel verilerinin nasıl işlendiğini anlatmak için hazırlanmıştır."
    ),
    KvkkSection(
        "1. Veri sorumlusu",
        "Gidelim, İstinye Üniversitesi Bilgisayar Mühendisliği Bölümü'nde bitirme projesi olarak geliştirilmektedir. " +
            "Veri sorumlusu proje ekibidir: [ekip üyelerinin adları]. İletişim: [iletişim e-posta adresi]."
    ),
    KvkkSection(
        "2. Hangi verileri işliyoruz?",
        "Hesap bilgileri: ad soyad, kullanıcı adı, e-posta adresi ve şifren. Şifren açık hâliyle saklanmaz.\n" +
            "Profil bilgileri: isteğe bağlı olarak eklediğin profil fotoğrafı ve \"Hakkımda\" yazısı.\n" +
            "Tercihler: seçtiğin ilgi alanları ve tema.\n" +
            "Uygulama içi işlemler: \"Gidiyorum\" dediğin etkinlikler, \"Katıldın mı?\" cevapların, yorumların ve " +
            "puanların, grupların ve grup oyların, asistana yazdığın mesajlar.\n" +
            "Kullanım kayıtları: görüntülediğin ve tıkladığın etkinlikler."
    ),
    KvkkSection(
        "3. Hangi amaçla ve hangi hukuki sebeple?",
        "Hesabını oluşturmak, giriş yapmanı sağlamak ve uygulamanın özelliklerini (etkinlik listesi, gruplar, " +
            "yorumlar, asistan) sunmak için. Hukuki sebep: KVKK m.5/2-c, bir sözleşmenin kurulması veya ifasıyla " +
            "doğrudan ilgili olması.\n" +
            "İlgi alanlarına ve kullanımına göre sana etkinlik önermek (\"Senin için\" bölümü) için. Hukuki sebep: " +
            "KVKK m.5/2-c.\n" +
            "Öneri sistemini geliştirmek için. Kullanım kayıtların, adın ve e-postan gibi seni doğrudan tanıtan " +
            "bilgilerden ayrılarak kullanılır. Hukuki sebep: KVKK m.5/2-f, meşru menfaat.\n" +
            "Uygulamanın güvenliğini sağlamak ve hataları düzeltmek için. Hukuki sebep: KVKK m.5/2-f.\n" +
            "Yetkili kurumların hukuka uygun taleplerini karşılamak için. Hukuki sebep: KVKK m.5/2-ç, hukuki yükümlülük."
    ),
    KvkkSection(
        "4. Konum ve fotoğraflar",
        "Konum iznini verirsen konumun yalnızca telefonunda, etkinliklere olan uzaklığı hesaplamak için kullanılır. " +
            "Sunucularımıza gönderilmez ve kaydedilmez. İzni istediğin zaman telefonunun ayarlarından kapatabilirsin.\n" +
            "Profil fotoğrafını telefonunun kendi fotoğraf seçicisiyle seçersin. Gidelim galerine erişmez, " +
            "yalnızca seçtiğin fotoğrafı alır."
    ),
    KvkkSection(
        "5. Verilerini kimlere aktarıyoruz?",
        "Diğer kullanıcılar: Adın, kullanıcı adın ve profil fotoğrafın aynı gruptaki üyelere görünür. " +
            "Yorumların ve puanların adınla birlikte etkinliği görüntüleyen kullanıcılara görünür.\n" +
            "Hizmet sağlayıcılar: Verilerin, uygulamanın sunucu ve veritabanı hizmetini sağlayan " +
            "[hizmet sağlayıcının adı] tarafından barındırılır. [Sunucular yurt dışındaysa: Bu aktarım KVKK m.9 " +
            "kapsamında, Kurul'un yayımladığı standart sözleşme imzalanarak yapılır.]\n" +
            "[Asistan dışarıdan bir dil modeli hizmetiyle çalışacaksa: Asistana yazdığın mesajlar cevap üretilmesi " +
            "için [hizmetin adı]'na iletilir.]\n" +
            "Yetkili kamu kurum ve kuruluşları: yalnızca kanunen talep ettiklerinde.\n" +
            "Verilerin reklam veya pazarlama amacıyla üçüncü kişilerle paylaşılmaz."
    ),
    KvkkSection(
        "6. Verilerini nasıl topluyoruz?",
        "Uygulamadaki formlar (kayıt, profil, yorum) aracılığıyla, uygulamayı kullanırken otomatik olarak " +
            "oluşan kayıtlarla ve Google ile giriş yaparsan Google'ın bize ilettiği ad ve e-posta adresiyle; " +
            "elektronik ortamda, otomatik ve kısmen otomatik yollarla toplanır."
    ),
    KvkkSection(
        "7. Ne kadar süre saklıyoruz?",
        "Hesabın açık olduğu sürece. Hesabını sildiğinde verilerin [süre] içinde silinir ya da anonim hâle getirilir."
    ),
    KvkkSection(
        "8. Hakların",
        "KVKK m.11 uyarınca; verilerinin işlenip işlenmediğini öğrenme, bilgi isteme, düzeltilmesini veya " +
            "silinmesini isteme, aktarıldığı kişileri öğrenme, yalnızca otomatik analizle aleyhine bir sonuç " +
            "çıkmasına itiraz etme ve zarara uğradıysan bunun giderilmesini isteme haklarına sahipsin. " +
            "Bu haklar için [iletişim e-posta adresi] adresine yazabilirsin. Başvurun en geç 30 gün içinde ücretsiz " +
            "olarak cevaplanır."
    )
)

// Aydınlatma metni penceresi (Kayıt ekranı ve Ayarlar'dan açılır). Uzun olduğu için kaydırılabilir.
@Composable
fun KvkkDialog(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("Kapat") } },
        title = { Text(KVKK_TITLE) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KVKK_SECTIONS.forEach { section ->
                    if (section.title.isNotEmpty()) {
                        Text(section.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Text(section.body, style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    text = KVKK_UPDATED,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}
