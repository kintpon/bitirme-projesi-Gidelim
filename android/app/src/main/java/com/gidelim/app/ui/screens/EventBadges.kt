package com.gidelim.app.ui.screens

import com.gidelim.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.gidelim.app.data.Event

// "Öğrenci indirimi" / "Erişilebilir" etiketleri (kart ve etkinlik sayfası). İkisi de yoksa hiçbir şey çizmez.
@Composable
fun EventBadges(event: Event, color: Color, modifier: Modifier = Modifier) {
    val student = stringResource(R.string.badge_student)
    val accessibleLabel = stringResource(R.string.badge_accessible)
    val labels = buildList {
        if (event.studentDiscount) add(student)
        if (event.accessible) add(accessibleLabel)
    }
    if (labels.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        labels.forEach { label ->
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                modifier = Modifier
                    .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}
