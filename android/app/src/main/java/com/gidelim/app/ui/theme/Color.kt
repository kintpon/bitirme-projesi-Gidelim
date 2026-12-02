package com.gidelim.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.gidelim.app.data.AppTheme

// Figma'daki "Tema" renkleriyle birebir aynı.
// Figma adı → Material rolü:
//   arka-plan → background      yuzey → surface (kartlar, alt menü, panel)
//   ana → primary (butonlar)    ana-uzeri → onPrimary
//   ikincil → secondaryContainer (seçili çip, görsel alanı)
//   metin → onSurface           metin-soluk → onSurfaceVariant
//   vurgu → tertiary (kategori yazısı, bağlantılar)   cizgi → outline

private fun scheme(
    dark: Boolean,
    arkaPlan: Long, yuzey: Long, ana: Long, anaUzeri: Long,
    ikincil: Long, ikincilUzeri: Long, metin: Long, metinSoluk: Long,
    vurgu: Long, cizgi: Long
): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        background = Color(arkaPlan), onBackground = Color(metin),
        surface = Color(yuzey), onSurface = Color(metin),
        surfaceVariant = Color(yuzey), onSurfaceVariant = Color(metinSoluk),
        surfaceContainerLowest = Color(yuzey), surfaceContainerLow = Color(yuzey),
        surfaceContainer = Color(yuzey), surfaceContainerHigh = Color(yuzey),
        surfaceContainerHighest = Color(yuzey),
        primary = Color(ana), onPrimary = Color(anaUzeri),
        primaryContainer = Color(ikincil), onPrimaryContainer = Color(ikincilUzeri),
        secondary = Color(ikincil), onSecondary = Color(ikincilUzeri),
        secondaryContainer = Color(ikincil), onSecondaryContainer = Color(ikincilUzeri),
        tertiary = Color(vurgu),
        outline = Color(cizgi), outlineVariant = Color(cizgi)
    )
}

val ObsidyenColors = scheme(
    dark = true,
    arkaPlan = 0xFF151311, yuzey = 0xFF261B1D, ana = 0xFFEED3BA, anaUzeri = 0xFF151311,
    ikincil = 0xFF4B262F, ikincilUzeri = 0xFFEED3BA, metin = 0xFFF5E9DD, metinSoluk = 0xFFB8A79A,
    vurgu = 0xFFD79AA8, cizgi = 0xFF3A2A2E
)

val KadifeColors = scheme(
    dark = false,
    arkaPlan = 0xFFFFEDD5, yuzey = 0xFFFFF8EE, ana = 0xFF470B24, anaUzeri = 0xFFFFEDD5,
    ikincil = 0xFFB5BEDD, ikincilUzeri = 0xFF2A0A16, metin = 0xFF2A0A16, metinSoluk = 0xFF6E5560,
    vurgu = 0xFF470B24, cizgi = 0xFFE3CDB3
)

val MercanColors = scheme(
    dark = false,
    arkaPlan = 0xFFFFEAF4, yuzey = 0xFFFFFFFF, ana = 0xFFF8769C, anaUzeri = 0xFF3B1A2A,
    ikincil = 0xFF8E93CB, ikincilUzeri = 0xFFFFFFFF, metin = 0xFF3B2A4A, metinSoluk = 0xFF7A6A86,
    vurgu = 0xFF6E73B5, cizgi = 0xFFF3C4DA
)

// Gece: colorhunt paleti 131B2B · 2F4A63 · 5B91A3 · CFEAE0
val GeceColors = scheme(
    dark = true,
    arkaPlan = 0xFF131B2B, yuzey = 0xFF1E2A3F, ana = 0xFFCFEAE0, anaUzeri = 0xFF131B2B,
    ikincil = 0xFF2F4A63, ikincilUzeri = 0xFFCFEAE0, metin = 0xFFE8F3EF, metinSoluk = 0xFF9FB3BE,
    vurgu = 0xFF5B91A3, cizgi = 0xFF2A3A50
)

fun colorsFor(theme: AppTheme): ColorScheme = when (theme) {
    AppTheme.OBSIDYEN -> ObsidyenColors
    AppTheme.KADIFE -> KadifeColors
    AppTheme.MERCAN -> MercanColors
    AppTheme.GECE -> GeceColors
}

fun isDarkTheme(theme: AppTheme): Boolean = theme == AppTheme.OBSIDYEN || theme == AppTheme.GECE

// Görünüm ekranındaki 3 renk dairesi (paletin kendi renkleri).
fun swatchesFor(theme: AppTheme): List<Color> = when (theme) {
    AppTheme.OBSIDYEN -> listOf(Color(0xFF151311), Color(0xFF4B262F), Color(0xFFEED3BA))
    AppTheme.KADIFE -> listOf(Color(0xFF470B24), Color(0xFFB5BEDD), Color(0xFFFFEDD5))
    AppTheme.MERCAN -> listOf(Color(0xFF8E93CB), Color(0xFFF8769C), Color(0xFFFFDBED))
    AppTheme.GECE -> listOf(Color(0xFF131B2B), Color(0xFF2F4A63), Color(0xFF5B91A3), Color(0xFFCFEAE0))
}

// Etkinlik kartlarının renkleri. Obsidyen'de kartlar zeminden ayrışsın diye
// bej zemin + koyu yazı (Kübra'nın Figma'da seçtiği renkler).
// Diğer temalarda kartlar temanın yüzey rengini kullanıyor.
data class CardPalette(
    val container: Color, // kartın alt kısmı
    val text: Color,      // başlık
    val muted: Color,     // mekân, tarih
    val category: Color   // KATEGORİ yazısı
)

fun cardPaletteFor(theme: AppTheme, scheme: ColorScheme): CardPalette = when (theme) {
    AppTheme.OBSIDYEN -> CardPalette(
        container = Color(0xFFEED3BA),
        text = Color(0xFF3B1A2A),
        muted = Color(0xFF3B1A2A),
        category = Color(0xFF151311)
    )
    AppTheme.GECE -> CardPalette( // Obsidyen gibi açık kart: mint zemin + lacivert yazı
        container = Color(0xFFCFEAE0),
        text = Color(0xFF131B2B),
        muted = Color(0xFF2F4A63),
        category = Color(0xFF131B2B)
    )
    else -> CardPalette(
        container = scheme.surface,
        text = scheme.onSurface,
        muted = scheme.onSurfaceVariant,
        category = scheme.tertiary
    )
}
