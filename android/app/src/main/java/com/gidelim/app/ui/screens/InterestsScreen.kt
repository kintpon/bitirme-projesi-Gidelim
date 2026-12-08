package com.gidelim.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.Category
import com.gidelim.app.data.SubInterest

// İlgi alanı seçim ekranı. Bir kategori seçilince altında türleri açılır (Spor → Futbol, Basketbol...).
// Tür seçmek isteğe bağlı: seçilmezse kategorinin tamamı, seçilirse o türler "Senin için"de öne çıkar.
// İki yerde kullanılıyor:
//  - İlk açılış (isEditing = false): geri butonu yok, buton "Devam".
//  - Ayarlar'dan düzenleme (isEditing = true): geri butonu var, buton "Kaydet".
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InterestsScreen(
    initial: Set<Category>,
    initialSubs: Set<SubInterest>,
    isEditing: Boolean,
    onDone: (Set<Category>, Set<SubInterest>) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Kaydet'e basılana kadar seçimler sadece bu ekranda tutuluyor.
    var selected by remember { mutableStateOf(initial) }
    var selectedSubs by remember { mutableStateOf(initialSubs) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (isEditing) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = stringResource(R.string.common_back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Text(
            text = stringResource(R.string.interests_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.interests_text),
            style = MaterialTheme.typography.bodyLarge
        )

        // Kategoriler + seçilenlerin türleri (liste uzayabilir: kaydırılabilir, buton altta sabit)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Category.entries.forEach { category ->
                    val isSelected = category in selected
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            if (isSelected) {
                                selected = selected - category
                                selectedSubs = selectedSubs.filter { it.category != category }.toSet()
                            } else {
                                selected = selected + category
                            }
                        },
                        label = {
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    )
                }
            }

            // Seçilen her kategorinin türleri (türü olmayan Stand-up gibi kategoriler atlanır)
            Category.entries.filter { it in selected && SubInterest.of(it).isNotEmpty() }.forEach { category ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.interests_sub_title, category.label),
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SubInterest.of(category).forEach { sub ->
                            val isOn = sub in selectedSubs
                            FilterChip(
                                selected = isOn,
                                onClick = { selectedSubs = if (isOn) selectedSubs - sub else selectedSubs + sub },
                                label = { Text(sub.label) }
                            )
                        }
                    }
                }
            }
            if (selected.any { SubInterest.of(it).isNotEmpty() }) {
                Text(
                    text = stringResource(R.string.interests_sub_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (selected.isEmpty()) {
            Text(
                text = stringResource(R.string.interests_hint),
                style = MaterialTheme.typography.bodySmall
            )
        }
        Button(
            onClick = { onDone(selected, selectedSubs.filter { it.category in selected }.toSet()) },
            enabled = selected.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isEditing) stringResource(R.string.common_save) else stringResource(R.string.common_continue))
        }
    }
}
