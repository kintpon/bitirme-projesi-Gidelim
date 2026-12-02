package com.gidelim.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.GroupPlan
import com.gidelim.app.data.GroupRepository
import com.gidelim.app.data.FriendRepository
import com.gidelim.app.data.ME

// ---------------- Gruplar listesi (alt menüdeki sekme) ----------------

@Composable
fun GroupsScreen(
    onOpenGroup: (Int) -> Unit,
    onCreateGroup: () -> Unit,
    onOpenFriends: () -> Unit,
    modifier: Modifier = Modifier
) {
    val requestCount = FriendRepository.incomingRequests().size
    val friendCount = FriendRepository.friends().size
    val groups = GroupRepository.myGroups()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Gruplar", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "Arkadaşlarınla etkinlik planla.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(onClick = onCreateGroup) { Text("+ Yeni grup") }
            }
        }
        // Arkadaşlar satırı: kaç arkadaş var, yeni istek var mı; basınca Arkadaşlar ekranı
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenFriends)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_person_add),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Arkadaşlar", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (requestCount > 0) "$friendCount arkadaş · $requestCount yeni istek"
                                   else "$friendCount arkadaş · ara ya da davet et",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (requestCount > 0) MaterialTheme.colorScheme.tertiary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (groups.isEmpty()) {
            item {
                Text(
                    text = "Henüz bir grubun yok. \"Yeni grup\" ile arkadaşlarını ekleyebilirsin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(groups, key = { it.id }) { group ->
            val planCount = GroupRepository.plansFor(group.id).size
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenGroup(group.id) }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = group.name,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        if (GroupRepository.isAdmin(group)) AdminBadge()
                    }
                    Text(
                        text = "${group.memberIds.size} kişi · $planCount plan",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AvatarRow(ids = group.memberIds)
                }
            }
        }
    }
}

// ---------------- Yeni grup oluşturma ----------------

@Composable
fun CreateGroupScreen(
    onBack: () -> Unit,
    onCreated: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var name by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<Int>()) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack) { Text("← Geri", color = MaterialTheme.colorScheme.tertiary) }
        Text("Yeni grup", style = MaterialTheme.typography.headlineSmall)

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Grup adı") },
            placeholder = { Text("Örn: Kampüs Ekibi") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Text("Arkadaşların", style = MaterialTheme.typography.titleMedium)
        GroupRepository.friends.forEach { friend ->
            val checked = friend.id in selected
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { selected = if (checked) selected - friend.id else selected + friend.id }
                    .padding(vertical = 4.dp)
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { selected = if (it) selected + friend.id else selected - friend.id }
                )
                Avatar(id = friend.id)
                Text(
                    text = friend.name,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = { onCreated(GroupRepository.createGroup(name, selected.sorted())) },
            enabled = name.isNotBlank() && selected.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Grubu oluştur")
        }
        if (name.isBlank() || selected.isEmpty()) {
            Text(
                text = "Grup adı yaz ve en az 1 arkadaş seç.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ---------------- Grup sayfası: üst kısımda grup adı + üye özeti, altta planlar ----------------
// Üye özetine dokununca "Grup bilgisi" açılır (WhatsApp'taki gibi).

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDetailScreen(
    groupId: Int,
    onBack: () -> Unit,
    onEventClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val group = GroupRepository.getGroup(groupId)
    if (group == null || ME !in group.memberIds) {
        Column(modifier = modifier.padding(16.dp)) {
            TextButton(onClick = onBack) { Text("← Geri") }
            Text("Grup bulunamadı.")
        }
        return
    }

    var showInfo by rememberSaveable { mutableStateOf(false) }
    if (showInfo) {
        // Telefonun geri tuşu: grup bilgisinden grup sayfasına
        BackHandler { showInfo = false }
        GroupInfoScreen(
            groupId = groupId,
            onBack = { showInfo = false },
            onLeftGroup = onBack, // grup silinince / gruptan ayrılınca listeye dön
            modifier = modifier
        )
        return
    }

    val colors = MaterialTheme.colorScheme
    var showEventPicker by remember { mutableStateOf(false) }
    val plans = GroupRepository.plansFor(groupId)
    val members = group.memberIds.sortedBy { if (it == ME) -1 else it }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { TextButton(onClick = onBack) { Text("← Geri", color = colors.tertiary) } }

        // Grup adı + dokunulabilir üye özeti
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showInfo = true }
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(group.name, style = MaterialTheme.typography.headlineSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AvatarRow(ids = members.take(4))
                    Text(
                        text = "${group.memberIds.size} üye · " +
                            members.joinToString(", ") { GroupRepository.nameOf(it) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .weight(1f)
                    )
                    Text("›", style = MaterialTheme.typography.titleLarge, color = colors.onSurfaceVariant)
                }
            }
        }

        // Planlar
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Planlar",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { showEventPicker = true }) {
                    Text("+ Etkinlik öner", color = colors.tertiary)
                }
            }
        }
        if (plans.isEmpty()) {
            item {
                Text(
                    text = "Henüz plan yok. \"Etkinlik öner\" ile gruba bir etkinlik öner.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
        }
        items(plans, key = { it.id }) { plan ->
            PlanCard(plan = plan, memberCount = group.memberIds.size, onEventClick = onEventClick)
        }
    }

    // Etkinlik seçme paneli
    if (showEventPicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val alreadyPlanned = plans.map { it.eventId }.toSet()
        val options = EventRepository.getEvents().filter { it.id !in alreadyPlanned }
        ModalBottomSheet(onDismissRequest = { showEventPicker = false }, sheetState = sheetState) {
            Text(
                text = "Gruba hangi etkinliği önermek istersin?",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            if (options.isEmpty()) {
                Text(
                    text = "Önerilebilecek yeni etkinlik yok; hepsi zaten bu grupta.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp)
                )
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(options, key = { it.id }) { event ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                GroupRepository.proposeEvent(groupId, event.id)
                                showEventPicker = false
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Text(event.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${shortDate(event.date)} · ${event.time} · ${event.district}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

// ---------------- Grup bilgisi: üyeler + yönetim ----------------
// Yönetici: kişi ekler, çıkarır, grubu siler. Diğer üyeler: sadece gruptan ayrılır.

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupInfoScreen(
    groupId: Int,
    onBack: () -> Unit,
    onLeftGroup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val group = GroupRepository.getGroup(groupId) ?: return
    val isAdmin = GroupRepository.isAdmin(group)
    val colors = MaterialTheme.colorScheme
    var showAddMembers by remember { mutableStateOf(false) }
    var memberToRemove by remember { mutableStateOf<Int?>(null) }
    var confirmDeleteOrLeave by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { TextButton(onClick = onBack) { Text("← Geri", color = colors.tertiary) } }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Grup bilgisi", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                Text(group.name, style = MaterialTheme.typography.headlineSmall)
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${group.memberIds.size} üye",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (isAdmin) {
                    TextButton(onClick = { showAddMembers = true }) {
                        Text("+ Kişi ekle", color = colors.tertiary)
                    }
                }
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    // Yönetici en üstte
                    group.memberIds.sortedBy { if (it == group.adminId) -1 else it }.forEach { id ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        ) {
                            Avatar(id)
                            Text(
                                text = GroupRepository.nameOf(id),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier
                                    .padding(start = 12.dp)
                                    .weight(1f)
                            )
                            if (id == group.adminId) AdminBadge()
                            // Sadece yönetici, kendisi dışındakileri çıkarabilir
                            if (isAdmin && id != group.adminId) {
                                TextButton(onClick = { memberToRemove = id }) {
                                    Text("Çıkar", color = colors.error)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            TextButton(
                onClick = { confirmDeleteOrLeave = true },
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Text(if (isAdmin) "Grubu sil" else "Gruptan ayrıl", color = colors.error)
            }
        }
    }

    // --- Onay pencereleri ---
    memberToRemove?.let { id ->
        AlertDialog(
            onDismissRequest = { memberToRemove = null },
            title = { Text("Üyeyi çıkar") },
            text = { Text("${GroupRepository.nameOf(id)} gruptan çıkarılsın mı?") },
            confirmButton = {
                TextButton(onClick = {
                    GroupRepository.removeMember(groupId, id)
                    memberToRemove = null
                }) { Text("Çıkar", color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { memberToRemove = null }) { Text("Vazgeç") } }
        )
    }
    if (confirmDeleteOrLeave) {
        AlertDialog(
            onDismissRequest = { confirmDeleteOrLeave = false },
            title = { Text(if (isAdmin) "Grubu sil" else "Gruptan ayrıl") },
            text = {
                Text(
                    if (isAdmin) "\"${group.name}\" grubu ve içindeki tüm planlar silinsin mi? Bu işlem geri alınamaz."
                    else "\"${group.name}\" grubundan ayrılmak istediğine emin misin?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (isAdmin) GroupRepository.deleteGroup(groupId) else GroupRepository.leaveGroup(groupId)
                    confirmDeleteOrLeave = false
                    onLeftGroup()
                }) { Text(if (isAdmin) "Sil" else "Ayrıl", color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteOrLeave = false }) { Text("Vazgeç") } }
        )
    }

    // --- Kişi ekleme paneli (sadece yönetici) ---
    if (showAddMembers) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val candidates = GroupRepository.friends.filter { it.id !in group.memberIds }
        var picked by remember { mutableStateOf(setOf<Int>()) }
        ModalBottomSheet(onDismissRequest = { showAddMembers = false }, sheetState = sheetState) {
            Column(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Gruba kimi eklemek istersin?", style = MaterialTheme.typography.titleMedium)
                if (candidates.isEmpty()) {
                    Text(
                        text = "Bütün arkadaşların zaten bu grupta.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
                candidates.forEach { friend ->
                    val checked = friend.id in picked
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { picked = if (checked) picked - friend.id else picked + friend.id }
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { picked = if (it) picked + friend.id else picked - friend.id }
                        )
                        Avatar(friend.id)
                        Text(friend.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                    }
                }
                if (candidates.isNotEmpty()) {
                    Button(
                        onClick = {
                            GroupRepository.addMembers(groupId, picked.sorted())
                            showAddMembers = false
                        },
                        enabled = picked.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) { Text(if (picked.isEmpty()) "Ekle" else "${picked.size} kişiyi ekle") }
                }
            }
        }
    }
}

// Tek plan: etkinlik bilgisi, kimlerin geldiği, Varım / Yokum butonları.
@Composable
private fun PlanCard(plan: GroupPlan, memberCount: Int, onEventClick: (Int) -> Unit) {
    val event = EventRepository.getEvent(plan.eventId) ?: return
    val colors = MaterialTheme.colorScheme
    val myAnswer: Boolean? = when (ME) {
        in plan.going -> true
        in plan.notGoing -> false
        else -> null // henüz cevap vermedi
    }
    val pending = memberCount - plan.going.size - plan.notGoing.size

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.clickable { onEventClick(event.id) }) {
                Text(event.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${shortDate(event.date)} · ${event.time} · ${event.venue}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (plan.going.isNotEmpty()) {
                    AvatarRow(ids = plan.going.sortedBy { if (it == ME) -1 else it })
                }
                // "3 kişi varım · 1 kişi yokum · 1 kişi cevap vermedi"
                val summary = buildList {
                    add("${plan.going.size} kişi varım")
                    if (plan.notGoing.isNotEmpty()) add("${plan.notGoing.size} kişi yokum")
                    if (pending > 0) add("$pending kişi cevap vermedi")
                }.joinToString(" · ")
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = if (plan.going.isNotEmpty()) 10.dp else 0.dp)
                )
            }
            // Varım / Yokum: seçili olan dolu, diğeri çerçeveli
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VoteButton(
                    text = "Varım",
                    selected = myAnswer == true,
                    onClick = { GroupRepository.setMyVote(plan.id, going = true) },
                    modifier = Modifier.weight(1f)
                )
                VoteButton(
                    text = "Yokum",
                    selected = myAnswer == false,
                    onClick = { GroupRepository.setMyVote(plan.id, going = false) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun VoteButton(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    if (selected) {
        Button(onClick = onClick, modifier = modifier) { Text(text) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) {
            Text(text, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

// ---------------- Küçük yardımcılar ----------------

// "Yönetici" etiketi
@Composable
private fun AdminBadge() {
    Box(
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = "Yönetici",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// Baş harfli yuvarlak avatar
@Composable
private fun Avatar(id: Int) {
    val colors = MaterialTheme.colorScheme
    val isMe = id == ME
    Box(
        modifier = Modifier
            .size(32.dp)
            .border(2.dp, colors.surface, CircleShape)
            .background(if (isMe) colors.primary else colors.secondaryContainer, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = GroupRepository.nameOf(id).take(1),
            style = MaterialTheme.typography.labelLarge,
            color = if (isMe) colors.onPrimary else colors.onSecondaryContainer
        )
    }
}

// Üst üste binen avatarlar
@Composable
private fun AvatarRow(ids: List<Int>) {
    Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
        ids.forEach { Avatar(it) }
    }
}
