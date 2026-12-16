// pluralStringResource eski Compose sürümlerinde "deneysel" işaretliydi; yenilerinde bu satır zararsız.
@file:OptIn(ExperimentalComposeUiApi::class)

package com.gidelim.app.ui.screens

import com.gidelim.app.data.GroupInvite
import com.gidelim.app.data.ServerErrors
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.launch
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.CircularProgressIndicator

// ---------------- Gruplar listesi (alt menüdeki sekme) ----------------

@Composable
fun GroupsScreen(
    onOpenGroup: (Int) -> Unit,
    onCreateGroup: () -> Unit,
    onOpenFriends: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Gruplar ve arkadaşlar sunucudan (ilk açılışta bekleme; sonra eldeki liste görünürken yenilenir)
    var retry by remember { mutableStateOf(0) }
    var loadFailed by remember { mutableStateOf(false) }
    LaunchedEffect(retry) {
        try {
            GroupRepository.refresh()
            loadFailed = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadFailed = true
        }
        FriendRepository.refreshQuietly()
    }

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
                    Text(stringResource(R.string.nav_groups), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = stringResource(R.string.groups_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(onClick = onCreateGroup) { Text(stringResource(R.string.groups_new_button)) }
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
                        Text(stringResource(R.string.friends_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (requestCount > 0) pluralStringResource(R.plurals.friend_count, friendCount, friendCount) + " · " + pluralStringResource(R.plurals.new_request_count, requestCount, requestCount)
                                   else pluralStringResource(R.plurals.friend_count, friendCount, friendCount) + " · " + stringResource(R.string.groups_friends_hint),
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
        // Bana gelen grup davetleri: Katıl / Reddet (kabulde gruplar listesi yenilenir)
        val myInvites = GroupRepository.invitesForMe()
        if (myInvites.isNotEmpty()) {
            item { Text(stringResource(R.string.groups_invites_for_me), style = MaterialTheme.typography.titleMedium) }
            items(myInvites, key = { "inv${it.id}" }) { invite -> GroupInviteCard(invite) }
        }
        if (!GroupRepository.loaded) {
            item { if (loadFailed) ErrorView(onRetry = { retry++ }) else LoadingView() }
        } else if (groups.isEmpty() && myInvites.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.groups_empty),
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
                        text = pluralStringResource(R.plurals.people_count, group.memberIds.size, group.memberIds.size) + " · " + pluralStringResource(R.plurals.plan_count, planCount, planCount),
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
    var selected by remember { mutableStateOf(setOf<String>()) }
    val action = rememberServerAction()
    LaunchedEffect(Unit) { FriendRepository.refreshQuietly() } // arkadaş listesi güncel olsun

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BackButton(onClick = onBack)
        Text(stringResource(R.string.groups_new_title), style = MaterialTheme.typography.headlineSmall)

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.groups_name)) },
            placeholder = { Text(stringResource(R.string.groups_name_hint)) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Text(stringResource(R.string.groups_your_friends), style = MaterialTheme.typography.titleMedium)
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
            onClick = {
                var newId = 0
                action.run(onSuccess = { onCreated(newId) }, errors = INVITE_ERRORS) {
                    newId = GroupRepository.createGroup(name, selected.toList())
                }
            },
            enabled = name.isNotBlank() && selected.isNotEmpty() && !action.busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (action.busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text(stringResource(R.string.groups_create))
        }
        if (name.isBlank() || selected.isEmpty()) {
            Text(
                text = stringResource(R.string.groups_create_hint),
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
    // Açılınca ve uygulamaya geri dönülünce (arka plandan, bildirimden) grubu sunucudan yenile:
    // başka üyelerin yeni önerileri / oyları görünsün. Gözlemci eklenince uygulama açıksa hemen bir kez çalışır.
    val lifecycleOwner = LocalContext.current as? LifecycleOwner
    val resumeScope = rememberCoroutineScope()
    DisposableEffect(lifecycleOwner, groupId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeScope.launch { GroupRepository.refreshQuietly() }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    val group = GroupRepository.getGroup(groupId)
    if (group == null || ME !in group.memberIds) {
        Column(modifier = modifier.padding(16.dp)) {
            BackButton(onClick = onBack)
            Text(stringResource(R.string.groups_not_found))
        }
        return
    }

    // Plan kartlarındaki etkinlikler telefonda yoksa sunucudan getir (gelmezse o kart görünmez)
    val planEventIds = GroupRepository.plansFor(groupId).map { it.eventId }
    LaunchedEffect(planEventIds) {
        planEventIds.forEach { id ->
            try {
                EventRepository.loadEvent(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // internet yoksa o plan kartı gösterilmez
            }
        }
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
    val plans = GroupRepository.plansFor(groupId)
    val members = group.memberIds.sortedBy { if (it == ME) 0 else 1 } // önce "Sen", sonra katılma sırası

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { BackButton(onClick = onBack) }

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
                        text = pluralStringResource(R.plurals.member_count, group.memberIds.size, group.memberIds.size) + " · " +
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

        // Planlar (etkinlik önerme artık etkinliğin kendi sayfasından: "Gruba öner")
        item { Text(stringResource(R.string.groups_plans), style = MaterialTheme.typography.titleMedium) }
        if (plans.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.groups_no_plans),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
        }
        items(plans, key = { it.id }) { plan ->
            PlanCard(
                plan = plan,
                memberCount = group.memberIds.size,
                onEventClick = onEventClick
            )
        }
    }
}

// ---------------- Grup bilgisi: üyeler + yönetim ----------------
// Yönetici: kişi ekler, çıkarır, grubu siler. Herkes gruptan ayrılabilir
// (yönetici ayrılırsa yönetim en eski üyeye geçer).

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
    var memberToRemove by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    val action = rememberServerAction()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { BackButton(onClick = onBack) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.groups_info), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                Text(group.name, style = MaterialTheme.typography.headlineSmall)
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = pluralStringResource(R.plurals.member_count, group.memberIds.size, group.memberIds.size),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (isAdmin) {
                    TextButton(onClick = { showAddMembers = true }) {
                        Text(stringResource(R.string.groups_add_people), color = colors.tertiary)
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
                    group.memberIds.sortedBy { if (it == group.adminId) 0 else 1 }.forEach { id ->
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
                                    Text(stringResource(R.string.common_remove), color = colors.error)
                                }
                            }
                        }
                    }
                }
            }
        }
        // Bekleyen davetler (sadece yönetici görür): "Davet edildi" + İptal et
        val pendingInvites = if (isAdmin) GroupRepository.pendingInvites(groupId) else emptyList()
        if (pendingInvites.isNotEmpty()) {
            item { Text(stringResource(R.string.groups_pending_invites), style = MaterialTheme.typography.titleMedium) }
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        pendingInvites.forEach { invite ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                            ) {
                                Avatar(invite.inviteeId)
                                Column(
                                    modifier = Modifier
                                        .padding(start = 12.dp)
                                        .weight(1f)
                                ) {
                                    Text(invite.inviteeName, style = MaterialTheme.typography.bodyLarge)
                                    Text(stringResource(R.string.groups_invited), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                }
                                TextButton(enabled = !action.busy, onClick = { action.run { GroupRepository.cancelInvite(invite.id) } }) {
                                    Text(stringResource(R.string.groups_cancel_invite), color = colors.error)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                TextButton(onClick = { confirmLeave = true }) {
                    Text(stringResource(R.string.groups_leave), color = colors.error)
                }
                if (isAdmin) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(stringResource(R.string.groups_delete), color = colors.error)
                    }
                }
            }
        }
    }

    // --- Onay pencereleri ---
    memberToRemove?.let { id ->
        AlertDialog(
            onDismissRequest = { memberToRemove = null },
            title = { Text(stringResource(R.string.groups_remove_member)) },
            text = { Text(stringResource(R.string.groups_remove_member_q, GroupRepository.nameOf(id))) },
            confirmButton = {
                TextButton(enabled = !action.busy, onClick = {
                    action.run(onSuccess = { memberToRemove = null }) { GroupRepository.removeMember(groupId, id) }
                }) { Text(stringResource(R.string.common_remove), color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { memberToRemove = null }) { Text(stringResource(R.string.common_cancel)) } }
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.groups_delete)) },
            text = { Text(stringResource(R.string.groups_delete_q, group.name)) },
            confirmButton = {
                TextButton(enabled = !action.busy, onClick = {
                    action.run(onSuccess = { confirmDelete = false; onLeftGroup() }) { GroupRepository.deleteGroup(groupId) }
                }) { Text(stringResource(R.string.common_delete), color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.common_cancel)) } }
        )
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(R.string.groups_leave)) },
            text = {
                Text(
                    if (isAdmin) stringResource(R.string.groups_leave_admin_q, group.name)
                    else stringResource(R.string.groups_leave_q, group.name)
                )
            },
            confirmButton = {
                TextButton(enabled = !action.busy, onClick = {
                    action.run(onSuccess = { confirmLeave = false; onLeftGroup() }) { GroupRepository.leaveGroup(groupId) }
                }) { Text(stringResource(R.string.groups_leave_short), color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(stringResource(R.string.common_cancel)) } }
        )
    }

    // --- Kişi ekleme paneli (sadece yönetici) ---
    if (showAddMembers) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val candidates = GroupRepository.friends.filter { it.id !in group.memberIds && !GroupRepository.isInvited(groupId, it.id) }
        var picked by remember { mutableStateOf(setOf<String>()) }
        ModalBottomSheet(onDismissRequest = { showAddMembers = false }, sheetState = sheetState) {
            Column(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(stringResource(R.string.groups_add_who), style = MaterialTheme.typography.titleMedium)
                if (candidates.isEmpty()) {
                    Text(
                        text = stringResource(R.string.groups_all_in),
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
                            action.run(onSuccess = { showAddMembers = false }, errors = INVITE_ERRORS) { GroupRepository.inviteMembers(groupId, picked.toList()) }
                        },
                        enabled = picked.isNotEmpty() && !action.busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) { Text(if (picked.isEmpty()) stringResource(R.string.groups_invite_button) else pluralStringResource(R.plurals.add_n_people, picked.size, picked.size)) }
                }
            }
        }
    }
}

// Davet hatalarının ekranda görünecek mesajları. BLOCKED'da kimin kimi engellediği söylenmez.
private val INVITE_ERRORS = mapOf(
    ServerErrors.ALREADY_MEMBER to R.string.error_already_member,
    ServerErrors.NOT_FRIEND to R.string.error_not_friend,
    ServerErrors.BLOCKED to R.string.error_invite_blocked
)

// Bana gelen grup daveti: "Elif seni davet etti" + Katıl / Reddet.
// Bildirimler sekmesinden de aynı kart kullanılır.
@Composable
fun GroupInviteCard(invite: GroupInvite, onJoined: (Int) -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    val action = rememberServerAction()
    val notFound = mapOf(ServerErrors.INVITE_NOT_FOUND to R.string.error_invite_not_found)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(invite.groupName, style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.groups_invite_from, invite.inviterName),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    enabled = !action.busy,
                    onClick = { action.run(errors = notFound) { GroupRepository.respondInvite(invite.id, accept = false) } },
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.groups_invite_decline), color = colors.onSurface) }
                Button(
                    enabled = !action.busy,
                    onClick = {
                        action.run(onSuccess = { onJoined(invite.groupId) }, errors = notFound) {
                            GroupRepository.respondInvite(invite.id, accept = true)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.groups_invite_join)) }
            }
        }
    }
}

// Tek plan: etkinlik bilgisi, kimin önerdiği, kimlerin geldiği, Varım / Yokum butonları.
// Öneren kişi ya da yönetici "Öneriyi kaldır" görür.
@Composable
private fun PlanCard(plan: GroupPlan, memberCount: Int, onEventClick: (Int) -> Unit) {
    val event = EventRepository.getEvent(plan.eventId) ?: return
    val colors = MaterialTheme.colorScheme
    val action = rememberServerAction()
    var confirmDelete by remember { mutableStateOf(false) }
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
                Text(
                    text = if (plan.proposedBy == ME) stringResource(R.string.plan_you_proposed) else stringResource(R.string.plan_proposed_by, GroupRepository.nameOf(plan.proposedBy)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (plan.going.isNotEmpty()) {
                    AvatarRow(ids = plan.going.sortedBy { if (it == ME) 0 else 1 })
                }
                // "3 kişi varım · 1 kişi yokum · 1 kişi cevap vermedi"
                val summary = buildList {
                    add(pluralStringResource(R.plurals.plan_going_n, plan.going.size, plan.going.size))
                    if (plan.notGoing.isNotEmpty()) add(pluralStringResource(R.plurals.plan_not_going_n, plan.notGoing.size, plan.notGoing.size))
                    if (pending > 0) add(pluralStringResource(R.plurals.plan_pending_n, pending, pending))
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
                    text = stringResource(R.string.vote_yes),
                    selected = myAnswer == true,
                    onClick = { if (myAnswer != true) action.run { GroupRepository.setMyVote(plan.id, going = true) } },
                    modifier = Modifier.weight(1f)
                )
                VoteButton(
                    text = stringResource(R.string.vote_no),
                    selected = myAnswer == false,
                    onClick = { if (myAnswer != false) action.run { GroupRepository.setMyVote(plan.id, going = false) } },
                    modifier = Modifier.weight(1f)
                )
            }
            if (GroupRepository.canDeletePlan(plan)) {
                TextButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.align(Alignment.End)
                ) { Text(stringResource(R.string.plan_remove), color = colors.error) }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.plan_remove_q)) },
            text = { Text(stringResource(R.string.plan_remove_text, event.title)) },
            confirmButton = {
                TextButton(enabled = !action.busy, onClick = {
                    action.run(onSuccess = { confirmDelete = false }) { GroupRepository.deletePlan(plan.id) }
                }) { Text(stringResource(R.string.common_remove), color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.common_cancel)) } }
        )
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
            text = stringResource(R.string.groups_admin),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// Baş harfli yuvarlak avatar
@Composable
private fun Avatar(id: String) {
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
private fun AvatarRow(ids: List<String>) {
    Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
        ids.forEach { Avatar(it) }
    }
}
