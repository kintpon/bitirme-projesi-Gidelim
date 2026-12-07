// pluralStringResource eski Compose sürümlerinde "deneysel" işaretliydi; yenilerinde bu satır zararsız.
@file:OptIn(ExperimentalComposeUiApi::class)

package com.gidelim.app.ui.screens

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.Event
import com.gidelim.app.data.GroupRepository

// "Gruba öner" ekranı (WhatsApp'taki "ilet" ekranı gibi):
// üstte arama, altında grupların; birden fazla grup seçilip tek seferde önerilebilir.
// Bu etkinlik zaten önerilmiş gruplar seçilemez.
@Composable
fun ProposeToGroupScreen(
    event: Event,
    onBack: () -> Unit,
    onProposed: (String) -> Unit, // "X grubuna önerildi." mesajı
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(listOf<Int>()) }
    val action = rememberServerAction()
    // Gruplar sunucudan (internet yoksa eldeki liste)
    LaunchedEffect(Unit) { GroupRepository.refreshQuietly() }
    val groups = GroupRepository.searchMyGroups(query)
    val hasAnyGroup = GroupRepository.myGroups().isNotEmpty()

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_back), contentDescription = stringResource(R.string.common_back), tint = colors.onSurface)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.propose_title), style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = event.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.propose_search)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.common_clear_search))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (!GroupRepository.loaded) {
                item { LoadingView() }
            } else if (!hasAnyGroup) {
                item {
                    Text(
                        text = stringResource(R.string.propose_no_groups),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            } else if (groups.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.propose_no_match, query.trim()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            }
            items(groups, key = { it.id }) { group ->
                val already = GroupRepository.isProposed(group.id, event.id)
                val checked = group.id in selected
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !already) {
                            selected = if (checked) selected - group.id else selected + group.id
                        }
                        .padding(vertical = 6.dp)
                ) {
                    // Grup baş harfi
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(colors.secondaryContainer, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = group.name.take(1),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSecondaryContainer
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp)
                    ) {
                        Text(group.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (already) stringResource(R.string.propose_already) else pluralStringResource(R.plurals.people_count, group.memberIds.size, group.memberIds.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Checkbox(
                        checked = checked || already,
                        enabled = !already,
                        onCheckedChange = { selected = if (it) selected + group.id else selected - group.id }
                    )
                }
            }
        }

        // Alt buton: seçilen gruplara öner
        Button(
            onClick = {
                val names = selected.mapNotNull { GroupRepository.getGroup(it)?.name }
                val message =
                    if (names.size == 1) context.getString(R.string.proposed_one, names[0])
                    else context.getString(R.string.proposed_many, names.dropLast(1).joinToString(", "), names.last())
                action.run(onSuccess = { onProposed(message) }) {
                    selected.forEach { GroupRepository.proposeEvent(it, event.id) }
                }
            },
            enabled = selected.isNotEmpty() && !action.busy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            Text(if (selected.isEmpty()) stringResource(R.string.propose_pick) else pluralStringResource(R.plurals.propose_to_n, selected.size, selected.size))
        }
    }
}
