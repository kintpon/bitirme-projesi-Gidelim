package com.gidelim.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.Event
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.Review

// Puan karşılığında görünen kısa açıklama (0: henüz seçilmedi)
private val RATING_LABELS = listOf(
    R.string.rating_0, R.string.rating_1, R.string.rating_2, R.string.rating_3, R.string.rating_4, R.string.rating_5
)

// Yorum yazma / düzenleme paneli: 1-5 yıldız (zorunlu) + yorum (isteğe bağlı).
// existing doluysa düzenleme: panel eski yorumla açılır, "Kaydet" ile güncellenir.
// Yorum sunucuya gider; gönderilince/kaydedilince ortalama puan da güncellenir.
// Olmazsa panel açık kalır ve kısa bir "yapılamadı" mesajı çıkar.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewSheet(event: Event, onDismiss: () -> Unit, existing: Review? = null) {
    var rating by remember { mutableIntStateOf(existing?.rating ?: 0) }
    var text by remember { mutableStateOf(existing?.text ?: "") }
    val colors = MaterialTheme.colorScheme
    val action = rememberServerAction()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existing != null) stringResource(R.string.review_edit_title) else stringResource(R.string.review_new_title, event.title),
                style = MaterialTheme.typography.titleMedium
            )

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 1..5) {
                    Icon(
                        painter = painterResource(if (i <= rating) R.drawable.ic_star else R.drawable.ic_star_border),
                        contentDescription = stringResource(R.string.review_star_n, i),
                        tint = colors.primary,
                        modifier = Modifier
                            .size(40.dp)
                            .clickable { rating = i }
                    )
                }
            }
            Text(
                text = stringResource(RATING_LABELS[rating]),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant
            )

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(stringResource(R.string.review_hint)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    action.run(onSuccess = onDismiss) {
                        if (existing != null) EventRepository.updateReview(event.id, rating, text)
                        else EventRepository.addReview(event.id, rating, text)
                    }
                },
                enabled = rating > 0 && !action.busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (action.busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text(if (existing != null) stringResource(R.string.common_save) else stringResource(R.string.common_send))
            }
        }
    }
}
