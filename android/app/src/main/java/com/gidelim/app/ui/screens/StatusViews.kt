package com.gidelim.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.ServerErrors

// Sunucudan veri beklenirken: ortada dönen gösterge
@Composable
fun LoadingView(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

// Sunucuya ulaşılamadı: "Bağlantı yok, tekrar dene"
@Composable
fun ErrorView(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.error_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.error_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Button(onClick = onRetry, modifier = Modifier.padding(top = 4.dp)) {
            Text(stringResource(R.string.error_retry))
        }
    }
}

// Sunucuya giden bir işlem (istek gönder, gruba ekle, oy ver...): sürerken busy = true,
// olmazsa kısa bir "yapılamadı" mesajı (Toast). Aynı anda ikinci işlem başlatılmaz (çift tıklama).
class ServerAction(private val scope: CoroutineScope, private val context: Context) {
    var busy by mutableStateOf(false)
        private set

    // errors: sunucu hata kodu → gösterilecek mesaj (ör. "BLOCKED" → "Bu kişi davet edilemiyor.").
    // Listede olmayan hatalarda genel "yapılamadı" mesajı çıkar.
    fun run(onSuccess: () -> Unit = {}, errors: Map<String, Int> = emptyMap(), block: suspend () -> Unit) {
        if (busy) return
        scope.launch {
            busy = true
            try {
                block()
                onSuccess()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = ServerErrors.codeOf(e)?.let { errors[it] } ?: R.string.error_action
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            } finally {
                busy = false
            }
        }
    }
}

@Composable
fun rememberServerAction(): ServerAction {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    return remember(scope, context) { ServerAction(scope, context) }
}
