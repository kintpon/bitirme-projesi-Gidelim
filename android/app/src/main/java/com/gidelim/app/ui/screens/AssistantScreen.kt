package com.gidelim.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.AssistantRepository
import com.gidelim.app.data.ChatMessage
import com.gidelim.app.data.EventRepository

// Hazır soru önerileri (kullanıcı dokununca gönderilir)
private val SUGGESTIONS = listOf(
    "Bu hafta sonu ne var?",
    "Ücretsiz etkinlikler",
    "Yakınımdaki konserler",
    "Bugün ne yapsam?"
)

// Asistan ekranı: sohbet balonları + önerilen etkinlik kartları + yazma alanı.
@Composable
fun AssistantScreen(onEventClick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val messages = AssistantRepository.messages
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    // Yeni mesaj gelince en alta kaydır
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    fun send(text: String) {
        AssistantRepository.send(text)
        input = ""
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Başlık
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
            Text("Asistan", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Ne yapmak istediğini yaz, sana etkinlik önereyim.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Mesajlar
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(messages) { _, message ->
                MessageItem(message = message, onEventClick = onEventClick)
            }
        }

        // Hazır sorular
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(SUGGESTIONS) { s ->
                AssistChip(onClick = { send(s) }, label = { Text(s) })
            }
        }

        // Yazma alanı (klavye açılınca yukarı kayar)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Örn: Bu hafta sonu konser var mı?") },
                shape = RoundedCornerShape(24.dp),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedBorderColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { send(input) },
                enabled = input.isNotBlank(),
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_send),
                    contentDescription = "Gönder",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}

// Tek mesaj: kullanıcınınki sağda (ana renk), asistanınki solda (yüzey rengi).
// Asistan etkinlik önerdiyse altında yana kaydırılan kartlar çıkar.
@Composable
private fun MessageItem(message: ChatMessage, onEventClick: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.fromUser) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp, topEnd = 18.dp,
                bottomStart = if (message.fromUser) 18.dp else 4.dp,
                bottomEnd = if (message.fromUser) 4.dp else 18.dp
            ),
            color = if (message.fromUser) colors.primary else colors.surface,
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.fromUser) colors.onPrimary else colors.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
        val events = message.eventIds.mapNotNull { EventRepository.getEvent(it) }
        if (events.isNotEmpty()) {
            Box(modifier = Modifier.fillMaxWidth()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(events, key = { it.id }) { event ->
                        RecommendationCard(event = event, onClick = { onEventClick(event.id) })
                    }
                }
            }
        }
    }
}
