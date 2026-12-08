package com.gidelim.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gidelim.app.R
import com.gidelim.app.data.District
import com.gidelim.app.data.LocationRepository
import com.gidelim.app.data.searchDistricts

// İlçe seçme ekranı (tam sayfa): üstte arama, altta İstanbul ilçeleri.
// message: üstte gösterilecek bilgi (ör. izin verilmediyse).
@Composable
fun DistrictPickerScreen(message: String?, onPick: (District) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    val selected = LocationRepository.district
    val results = searchDistricts(query)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp)
                ) {
                    BackButton(onClick = onDismiss)
                    Text(stringResource(R.string.district_title), style = MaterialTheme.typography.headlineSmall)
                }

                if (message != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.secondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSecondaryContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.district_search)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )

                if (results.isEmpty()) {
                    Text(
                        text = stringResource(R.string.district_no_match, query.trim()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }

                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(results, key = { it.name }) { district ->
                        val isSelected = district == selected
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(district) }
                                .padding(horizontal = 24.dp, vertical = 16.dp)
                        ) {
                            Text(
                                text = district.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) colors.primary else colors.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Text(stringResource(R.string.district_selected), style = MaterialTheme.typography.labelLarge, color = colors.primary)
                            }
                        }
                        HorizontalDivider(color = colors.outline, modifier = Modifier.padding(horizontal = 16.dp))
                    }
                }
            }
        }
    }
}
