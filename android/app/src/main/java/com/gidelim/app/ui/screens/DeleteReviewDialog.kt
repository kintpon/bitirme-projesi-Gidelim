package com.gidelim.app.ui.screens

import com.gidelim.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.gidelim.app.data.EventRepository

// "Yorum silinsin mi?" onayı (etkinlik sayfası ve Profil > Yorumlarım ortak kullanır)
@Composable
fun DeleteReviewDialog(eventId: Int, onClose: () -> Unit) {
    val action = rememberServerAction()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.review_delete_q)) },
        text = { Text(stringResource(R.string.review_delete_text)) },
        confirmButton = {
            TextButton(enabled = !action.busy, onClick = {
                action.run(onSuccess = onClose) { EventRepository.deleteReview(eventId) }
            }) { Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.common_cancel)) } }
    )
}
