package com.gidelim.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

// Dil dosyaları: Türkçe (values) ve İngilizce (values-en) aynı anahtarlara sahip olmalı,
// %1$s gibi yer tutucular iki dilde de aynı olmalı, çevrilmiş ekranlarda kodun içinde yazı kalmamalı.
class StringsTest {

    // Testler app/ klasöründe çalışır (Android Studio / Gradle)
    private val res = File("src/main/res")
    private val screens = File("src/main/java/com/gidelim/app/ui/screens")

    private fun strings(folder: String): Map<String, String> {
        val text = File(res, "$folder/strings.xml").readText()
        return Regex("""<string name="([a-z0-9_]+)"(?: translatable="false")?>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(text).associate { it.groupValues[1] to it.groupValues[2] }
    }

    private fun placeholders(s: String) = Regex("""%\d\$[sd]""").findAll(s).map { it.value }.sorted().toList()

    @Test
    fun ikiDildeAyniAnahtarlar() {
        val tr = strings("values") - "app_name"
        val en = strings("values-en")
        assertEquals("Sadece Türkçede olanlar", emptySet<String>(), tr.keys - en.keys)
        assertEquals("Sadece İngilizcede olanlar", emptySet<String>(), en.keys - tr.keys)
    }

    @Test
    fun yerTutucularAyni_veBosYazıYok() {
        val tr = strings("values")
        val en = strings("values-en")
        for ((key, value) in en) {
            assertTrue("$key boş", value.isNotBlank() && tr.getValue(key).isNotBlank())
            assertEquals("$key yer tutucuları", placeholders(tr.getValue(key)), placeholders(value))
        }
    }

    @Test
    fun dilKodlari() {
        assertEquals("tr", strings("values")["lang_code"])
        assertEquals("en", strings("values-en")["lang_code"])
    }

    private fun plurals(folder: String): Set<String> =
        Regex("""<plurals name="([a-z0-9_]+)">""").findAll(File(res, "$folder/strings.xml").readText())
            .map { it.groupValues[1] }.toSet()

    @Test
    fun cogulYazilarIkiDildeDeVar() {
        assertEquals(plurals("values"), plurals("values-en"))
    }

    // Ekran kodunda yazı kalmasın: hepsi strings.xml'den gelmeli. İzin verilenler: marka, dil adları,
    // dosya adları gibi.
    // KvkkText ve Formatting iki dili kendi içinde tutuyor, onlara bakılmıyor.
    @Test
    fun ekranlardaSabitYaziYok() {
        val allowed = setOf(
            "Gidelim", "Türkçe", "English", "Türkçe (2 Ara, Cumartesi)", "English (Dec 2, Saturday)",
            "dot", "google", "@", "text/plain", "profile.jpg", " ", "tr", "en"
        )
        val skip = setOf("KvkkText.kt", "Formatting.kt")
        val files = screens.listFiles()!!.filter { it.name.endsWith(".kt") && it.name !in skip } +
            File("src/main/java/com/gidelim/app/ui/GidelimApp.kt")
        for (file in files) {
            val code = file.readLines()
                .filterNot { it.trim().startsWith("import ") || it.trim().startsWith("//") }
                .joinToString("\n") { it.substringBefore(" // ") }
            val literals = Regex(""""((?:\\.|[^"\\])*)"""").findAll(code).map { it.groupValues[1] }
                .filter { lit ->
                    // ${...} ve $isim kalıpları çıkınca harf kalıyorsa yazıdır
                    val bare = lit.replace(Regex("""\$\{[^}]*\}"""), "").replace(Regex("""\$[A-Za-z_]\w*"""), "")
                    // "r${it.id}" gibi liste anahtarları yazı sayılmaz
                    val isKey = lit.contains("\${") && Regex("[a-z-]*").matches(bare)
                    bare.any { it.isLetter() } && !isKey
                }
                .filterNot { it in allowed }
                .toList()
            assertTrue("${file.name} içinde çevrilmemiş yazı: $literals", literals.isEmpty())
        }
    }
}
