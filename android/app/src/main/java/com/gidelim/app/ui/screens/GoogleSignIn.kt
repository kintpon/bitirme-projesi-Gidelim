package com.gidelim.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.remote.GoogleIdResult
import com.gidelim.app.data.remote.requestGoogleIdToken
import kotlinx.coroutines.launch

// "Google ile devam et" butonu (giriş ve kayıt ekranında).
// Önce KVKK bilgilendirmesi, sonra telefonun Google hesap seçicisi, sonra sunucuya giriş.
// onError: ekranda gösterilecek hata (null = hata yok). Kullanıcı hesap seçiciyi kapatırsa hata gösterilmez.
@Composable
fun GoogleSignInButton(onError: (String?) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showNotice by remember { mutableStateOf(false) }
    var showKvkk by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val noAccount = stringResource(R.string.google_no_account)
    val failed = stringResource(R.string.google_error)

    OutlinedButton(
        onClick = { onError(null); showNotice = true },
        enabled = !busy,
        modifier = modifier.fillMaxWidth()
    ) {
        if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        else Text(stringResource(R.string.auth_google), color = MaterialTheme.colorScheme.onSurface)
    }

    // KVKK: Google ile ilk girişte de hesap açıldığı için aydınlatma metni önce gösterilir
    if (showNotice) {
        AlertDialog(
            onDismissRequest = { showNotice = false },
            title = { Text(stringResource(R.string.google_kvkk_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.google_kvkk_text), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { showKvkk = true }) {
                        Text(stringResource(R.string.google_kvkk_read), color = MaterialTheme.colorScheme.tertiary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showNotice = false
                    scope.launch {
                        busy = true
                        when (val result = requestGoogleIdToken(context)) {
                            is GoogleIdResult.Success -> onError(AuthRepository.loginWithGoogle(result.idToken, result.rawNonce))
                            GoogleIdResult.Cancelled -> onError(null)
                            GoogleIdResult.NoAccount -> onError(noAccount)
                            GoogleIdResult.Failed -> onError(failed)
                        }
                        busy = false
                    }
                }) { Text(stringResource(R.string.common_continue)) }
            },
            dismissButton = {
                TextButton(onClick = { showNotice = false }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
    if (showKvkk) KvkkDialog(onClose = { showKvkk = false })
}
