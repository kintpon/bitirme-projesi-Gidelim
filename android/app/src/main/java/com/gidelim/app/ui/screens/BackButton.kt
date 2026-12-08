package com.gidelim.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import com.gidelim.app.R

// Ekranların sol üstündeki geri butonu (Material geri ikonu); her ekranda aynı görünsün diye tek yerde.
@Composable
fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            painter = painterResource(R.drawable.ic_back),
            contentDescription = stringResource(R.string.common_back),
            tint = MaterialTheme.colorScheme.onSurface
        )
    }
}
