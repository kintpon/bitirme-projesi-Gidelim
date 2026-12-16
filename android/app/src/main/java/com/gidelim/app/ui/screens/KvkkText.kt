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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.SettingsRepository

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
        "Hesap bilgileri: ad soyad, kullanıcı adı, e-posta adresi, şifren ve doğum tarihin. Şifren açık hâliyle saklanmaz.\n" +
            "Profil bilgileri: isteğe bağlı olarak eklediğin profil fotoğrafı ve \"Hakkımda\" yazısı.\n" +
            "Tercihler: seçtiğin ilgi alanları ve tema; konum izni yerine seçtiğin ilçe; isteğe bağlı olarak " +
            "verdiğin bütçe aralığı, sevmediğin etkinlik türleri ve boş zaman dilimlerin; isteğe bağlı " +
            "\"Öğrenciyim\" ve \"Erişilebilir mekânları öne çıkar\" tercihleri.\n" +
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
        "4. Konum, tercihler ve fotoğraflar",
        "Konum iznini verirsen konumun, etkinliklere olan uzaklığı göstermek ve \"Yakınımdakiler\" aramasını yapmak " +
            "için kullanılır. \"Yakınımdakiler\"i seçtiğinde konumun yalnızca o arama sırasında sunucuya gönderilir; " +
            "kaydedilmez ve saklanmaz. İzni istediğin zaman telefonunun ayarlarından kapatabilirsin. " +
            "Konum izni vermek yerine ilçeni seçebilirsin; bu durumda konumun yerine ilçenin merkezi kullanılır.\n" +
            "Doğum tarihin kayıtta sorulur ve zorunludur; en az 13 yaşında olduğunu doğrulamak ve yaşına uygun " +
            "olmayan (yaş sınırlı) etkinlikleri sana göstermemek için kullanılır. Yanlış girdiysen Ayarlar'dan " +
            "düzeltebilirsin. Bütçe aralığın, sevmediğin türler ve " +
            "boş zaman dilimlerin isteğe bağlıdır ve sana uygun etkinlikleri önermek için kullanılır.\n" +
            "\"Öğrenciyim\" ve \"Erişilebilir mekânları öne çıkar\" isteğe bağlı tercihlerdir ve yalnızca sana " +
            "uygun etkinlikleri öne çıkarmak için kullanılır. Senden öğrenci belgesi, engellilik durumu ya da sağlıkla " +
            "ilgili herhangi bir bilgi istenmez; bu seçenekler yalnızca hangi etkinliklerin öne çıkmasını istediğini " +
            "gösteren tercihlerdir.\n" +
            "Bu tercihleri istediğin zaman Ayarlar > Tercihlerin'den değiştirebilir ya da boş bırakabilirsin.\n" +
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

// İngilizce çeviri: bilgilendirme amaçlı. Hukuken geçerli olan Türkçe metindir (bu, metnin başında da yazıyor).
const val KVKK_TITLE_EN = "Personal Data Protection Notice"
const val KVKK_UPDATED_EN = "Last updated: [date]"

val KVKK_SECTIONS_EN = listOf(
    KvkkSection(
        "",
        "This English version is provided for information only; the Turkish text is the legally binding one. " +
            "This notice explains, under Article 10 of the Turkish Personal Data Protection Law No. 6698 (KVKK), " +
            "how your personal data is processed when you use the Gidelim app."
    ),
    KvkkSection(
        "1. Data controller",
        "Gidelim is being developed as a graduation project at the İstinye University Department of Computer " +
            "Engineering. The data controller is the project team: [team members' names]. Contact: [contact email address]."
    ),
    KvkkSection(
        "2. What data do we process?",
        "Account information: full name, username, email address, password and date of birth. Your password is never stored in plain text.\n" +
            "Profile information: the profile photo and \"About me\" text you optionally add.\n" +
            "Preferences: the interests and theme you choose; the district you pick instead of sharing your location; " +
            "the optional budget range, event categories you don't like and free time slots you give; " +
            "the optional \"I'm a student\" and \"Show accessible venues first\" preferences.\n" +
            "In-app activity: events you marked \"I'm going\", your \"Did you go?\" answers, your reviews and " +
            "ratings, your groups and group votes, and the messages you write to the assistant.\n" +
            "Usage records: the events you view and tap."
    ),
    KvkkSection(
        "3. For what purpose and on what legal basis?",
        "To create your account, let you log in and provide the app's features (event list, groups, reviews, " +
            "assistant). Legal basis: KVKK Art. 5/2-c, processing directly related to the formation or performance of a contract.\n" +
            "To recommend events based on your interests and usage (the \"For you\" section). Legal basis: KVKK Art. 5/2-c.\n" +
            "To improve the recommendation system. Usage records are used separately from information that directly " +
            "identifies you, such as your name and email. Legal basis: KVKK Art. 5/2-f, legitimate interest.\n" +
            "To keep the app secure and fix errors. Legal basis: KVKK Art. 5/2-f.\n" +
            "To respond to lawful requests from authorised institutions. Legal basis: KVKK Art. 5/2-ç, legal obligation."
    ),
    KvkkSection(
        "4. Location, preferences and photos",
        "If you allow location access, your location is used to show how far events are and to run the \"Nearby\" " +
            "search. When you choose \"Nearby\", your location is sent to the server only for that search; it is not " +
            "recorded or stored. You can turn this permission off at any time in your phone's settings. Instead of " +
            "allowing location access you can pick your district; the centre of that district is then used instead of your location.\n" +
            "Your date of birth is asked at sign-up and is required; it is used only to confirm that you are at least " +
            "13 and to hide age-restricted events that are not suitable for your age. If you entered it wrong, you can " +
            "fix it in Settings. Your budget range, disliked " +
            "categories and free time slots are optional and are used to recommend events that suit you.\n" +
            "The \"I'm a student\" and \"Show accessible venues first\" preferences are optional and are used only to " +
            "highlight events that suit you. You are not asked for a student certificate, a disability status or any " +
            "health information; these options only indicate which events you would like to see first.\n" +
            "You can change these preferences or leave them empty at any time in Settings > Your preferences.\n" +
            "You choose your profile photo with your phone's own photo picker. Gidelim does not access your gallery; " +
            "it only receives the photo you select."
    ),
    KvkkSection(
        "5. Who do we share your data with?",
        "Other users: your name, username and profile photo are visible to members of the same group. Your reviews " +
            "and ratings are visible, with your name, to users viewing the event.\n" +
            "Service providers: your data is hosted by [service provider name], which provides the app's server and " +
            "database. [If the servers are abroad: this transfer is made under KVKK Art. 9 by signing the standard " +
            "contract published by the Board.]\n" +
            "[If the assistant uses an external language model service: messages you write to the assistant are sent " +
            "to [service name] to generate replies.]\n" +
            "Authorised public institutions: only when legally required.\n" +
            "Your data is not shared with third parties for advertising or marketing."
    ),
    KvkkSection(
        "6. How do we collect your data?",
        "Through the forms in the app (sign-up, profile, review), through records created automatically while you " +
            "use the app, and, if you sign in with Google, through the name and email address Google sends us; " +
            "electronically, by automated and partly automated means."
    ),
    KvkkSection(
        "7. How long do we keep it?",
        "For as long as your account is open. When you delete your account, your data is deleted or anonymised within [period]."
    ),
    KvkkSection(
        "8. Your rights",
        "Under KVKK Art. 11 you have the right to learn whether your data is processed, request information, ask for " +
            "it to be corrected or deleted, learn who it has been shared with, object to a result against you that " +
            "arises solely from automated analysis, and claim compensation if you have suffered damage. You can write " +
            "to [contact email address] to use these rights. Your request will be answered free of charge within 30 days at the latest."
    )
)

// Aydınlatma metni penceresi (Kayıt ekranı ve Ayarlar'dan açılır). Uzun olduğu için kaydırılabilir.
@Composable
fun KvkkDialog(onClose: () -> Unit) {
    val english = SettingsRepository.uiEnglish
    val sections = if (english) KVKK_SECTIONS_EN else KVKK_SECTIONS
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.common_close)) } },
        title = { Text(if (english) KVKK_TITLE_EN else KVKK_TITLE) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                sections.forEach { section ->
                    if (section.title.isNotEmpty()) {
                        Text(section.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Text(section.body, style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    text = if (english) KVKK_UPDATED_EN else KVKK_UPDATED,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}
