package com.gidelim.app.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.gidelim.app.data.AppTheme
import com.gidelim.app.data.SettingsRepository

// Uygulamanın teması. Varsayılan: kullanıcının Görünüm ekranında seçtiği tema.
@Composable
fun GidelimTheme(
    theme: AppTheme = SettingsRepository.theme,
    content: @Composable () -> Unit
) {
    val dark = isDarkTheme(theme)

    // Saat/pil gibi üst çubuk simgeleri: koyu temada açık renk, açık temada koyu renk.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorsFor(theme),
        typography = Typography,
        content = content
    )
}
