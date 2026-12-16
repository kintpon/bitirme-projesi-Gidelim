package com.gidelim.app.ui

import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.gidelim.app.R
import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.EventRepository
import com.gidelim.app.data.FriendRepository
import com.gidelim.app.data.SettingsRepository
import com.gidelim.app.ui.screens.AssistantScreen
import com.gidelim.app.ui.screens.AuthScreen
import com.gidelim.app.ui.screens.OnboardingScreen
import com.gidelim.app.ui.screens.CreateGroupScreen
import com.gidelim.app.ui.screens.EditProfileScreen
import com.gidelim.app.ui.screens.EventDetailScreen
import com.gidelim.app.ui.screens.FriendsScreen
import com.gidelim.app.ui.screens.InviteDialog
import com.gidelim.app.ui.screens.GroupDetailScreen
import com.gidelim.app.ui.screens.GroupsScreen
import com.gidelim.app.ui.screens.HomeScreen
import com.gidelim.app.ui.screens.InterestsScreen
import com.gidelim.app.ui.screens.LoadingView
import com.gidelim.app.data.ProfileRepository
import com.gidelim.app.ui.screens.PreferencesScreen
import com.gidelim.app.ui.screens.BirthYearScreen
import com.gidelim.app.ui.screens.ProfileScreen
import com.gidelim.app.ui.screens.SettingsScreen
import com.gidelim.app.ui.screens.ThemeScreen
import com.gidelim.app.ui.screens.searchTag
import kotlinx.coroutines.launch

// Uygulamanın iskeleti: alt menü + hangi ekranın gösterileceği.
// selectedTab: alt menüde seçili sekme (TAB_HOME, TAB_ASSISTANT, TAB_GROUPS, TAB_PROFILE)
// openGroupId / creatingGroup: Gruplar sekmesindeki alt ekranlar (grup detayı / yeni grup)
// openEventId: bir etkinliğe tıklanınca onun id'si; null ise detay ekranı kapalı.
// editingInterests: Profil'den "Düzenle"ye basılınca true.
// showSettings: Profil'de sağ üstteki ayarlar ikonuna basılınca true.
// editingProfile: Profil'de "Profili düzenle"ye basılınca true.
// showTheme: Ayarlar'da "Görünüm"e basılınca true.
// Açılış sırası: giriş yapılmamışsa Giriş/Kayıt → ilgi alanı seçilmemişse seçim ekranı → ana sayfa.
private const val TAB_HOME = 0
private const val TAB_ASSISTANT = 1
private const val TAB_GROUPS = 2
private const val TAB_PROFILE = 3

@Composable
fun GidelimApp() {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var openEventId by rememberSaveable { mutableStateOf<Int?>(null) }
    var editingInterests by rememberSaveable { mutableStateOf(false) }
    var showTheme by rememberSaveable { mutableStateOf(false) }
    var openGroupId by rememberSaveable { mutableStateOf<Int?>(null) }
    var creatingGroup by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var editingProfile by rememberSaveable { mutableStateOf(false) }
    var showFriends by rememberSaveable { mutableStateOf(false) }
    // "Tercihlerin": kayıttan sonra ilgi alanlarının hemen ardından (prefsStep) ya da Ayarlar / Profili düzenle'den
    var prefsStep by rememberSaveable { mutableStateOf(false) }
    var editingPreferences by rememberSaveable { mutableStateOf(false) }

    val loggedIn = AuthRepository.isLoggedIn
    val scope = rememberCoroutineScope()
    // Profil sunucudan gelirken ilgi alanı ekranı yanlışlıkla açılmasın
    val needsOnboarding = loggedIn && !AuthRepository.syncing && !EventRepository.hasInterests()
    val showInterests = loggedIn && (needsOnboarding || editingInterests)
    // Doğum yılı zorunlu: hesapta yoksa (eski hesap) önce o sorulur
    val needsBirthYear = loggedIn && !AuthRepository.syncing && ProfileRepository.needsBirthYear()

    // Telefonun geri tuşu: düzenleme ekranındaysa Profil'e, detaydaysa listeye döner.
    BackHandler(enabled = editingInterests && !needsOnboarding) { editingInterests = false }
    BackHandler(enabled = openEventId != null && !showInterests) { openEventId = null }
    BackHandler(enabled = showTheme && !showInterests) { showTheme = false }
    BackHandler(enabled = creatingGroup && openEventId == null) { creatingGroup = false }
    BackHandler(enabled = openGroupId != null && openEventId == null && !creatingGroup) { openGroupId = null }
    BackHandler(enabled = editingPreferences && !prefsStep) { editingPreferences = false }
    BackHandler(enabled = editingProfile && !editingPreferences) { editingProfile = false }
    BackHandler(enabled = showFriends && openEventId == null) { showFriends = false }
    BackHandler(enabled = showSettings && !showTheme && !showInterests && !editingPreferences) { showSettings = false }

    Scaffold(
        bottomBar = {
            val onSubScreen = !loggedIn || needsBirthYear || openEventId != null || showInterests || showTheme || openGroupId != null ||
                creatingGroup || showSettings || editingProfile || showFriends || prefsStep || editingPreferences
            if (!onSubScreen) {
                NavigationBar {
                    // Renkleri elle veriyoruz: Material varsayılanı seçili yazıda "ikincil" rengi
                    // kullanıyor, o da Obsidyen'de zemine çok yakın olduğu için okunmuyordu.
                    val navColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    NavigationBarItem(
                        selected = selectedTab == TAB_HOME,
                        onClick = { selectedTab = TAB_HOME },
                        icon = { Icon(painterResource(R.drawable.ic_home), contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_home)) },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = selectedTab == TAB_ASSISTANT,
                        onClick = { selectedTab = TAB_ASSISTANT },
                        icon = { Icon(painterResource(R.drawable.ic_assistant), contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_assistant)) },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = selectedTab == TAB_GROUPS,
                        onClick = { selectedTab = TAB_GROUPS },
                        icon = { Icon(painterResource(R.drawable.ic_groups), contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_groups)) },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = selectedTab == TAB_PROFILE,
                        onClick = { selectedTab = TAB_PROFILE },
                        icon = { Icon(painterResource(R.drawable.ic_profile), contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_profile)) },
                        colors = navColors
                    )
                }
            }
        }
    ) { innerPadding ->
        // consumeWindowInsets: klavye açılınca alt menü boşluğu iki kez sayılmasın (Asistan ekranı)
        val screenModifier = Modifier
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)
        val eventId = openEventId
        val groupId = openGroupId

        when {
            // Açılışta: telefonda kayıtlı oturum okunurken / girişten sonra profil gelirken
            !AuthRepository.sessionChecked || (loggedIn && AuthRepository.syncing && !EventRepository.hasInterests()) ->
                LoadingView(modifier = screenModifier.fillMaxSize())
            !loggedIn && !SettingsRepository.introSeen -> OnboardingScreen(
                onFinish = { SettingsRepository.markIntroSeen() },
                modifier = screenModifier
            )
            !loggedIn -> AuthScreen(modifier = screenModifier)
            needsBirthYear -> BirthYearScreen(modifier = screenModifier)
            showInterests -> InterestsScreen(
                initial = EventRepository.getInterests().toSet(),
                initialSubs = EventRepository.getSubInterests().toSet(),
                isEditing = !needsOnboarding,
                onDone = { categories, subs ->
                    if (needsOnboarding) prefsStep = true // ilk kayıtta: sırada "Tercihlerin" adımı
                    EventRepository.setInterests(categories)
                    EventRepository.setSubInterests(subs)
                    scope.launch { AuthRepository.saveInterests(categories, subs) } // telefonda hemen, sunucuda arka planda
                    editingInterests = false
                },
                onBack = { editingInterests = false },
                modifier = screenModifier
            )
            prefsStep || editingPreferences -> PreferencesScreen(
                isOnboarding = prefsStep,
                onDone = { prefsStep = false; editingPreferences = false },
                onBack = { editingPreferences = false },
                modifier = screenModifier
            )
            showTheme -> ThemeScreen(
                onBack = { showTheme = false },
                modifier = screenModifier
            )
            eventId != null -> EventDetailScreen(
                eventId = eventId,
                onBack = { openEventId = null },
                onTagClick = { tag ->
                    // Etikete basınca: ana sayfaya dön ve o etiketi ara
                    searchTag(tag)
                    openEventId = null
                    openGroupId = null
                    creatingGroup = false
                    showSettings = false
                    editingProfile = false
                    showFriends = false
                    selectedTab = TAB_HOME
                },
                modifier = screenModifier
            )
            creatingGroup -> CreateGroupScreen(
                onBack = { creatingGroup = false },
                onCreated = { newId ->
                    creatingGroup = false
                    openGroupId = newId // oluşturulan grubu hemen aç
                },
                modifier = screenModifier
            )
            groupId != null -> GroupDetailScreen(
                groupId = groupId,
                onBack = { openGroupId = null },
                onEventClick = { openEventId = it },
                modifier = screenModifier
            )
            showFriends -> FriendsScreen(
                onBack = { showFriends = false },
                modifier = screenModifier
            )
            editingProfile -> EditProfileScreen(
                onBack = { editingProfile = false },
                modifier = screenModifier
            )
            showSettings -> SettingsScreen(
                onBack = { showSettings = false },
                onOpenTheme = { showTheme = true },
                onEditInterests = { editingInterests = true },
                onEditPreferences = { editingPreferences = true },
                onLogout = {
                    // Çıkış SettingsScreen'de yapıldı. Tekrar girişte ana sayfadan başlasın
                    showSettings = false
                    selectedTab = TAB_HOME
                },
                onAccountDeleted = {
                    // Veriler AuthRepository.deleteAccount() ile silindi; giriş ekranına dönülür
                    showSettings = false
                    selectedTab = TAB_HOME
                },
                modifier = screenModifier
            )
            selectedTab == TAB_HOME -> HomeScreen(
                onEventClick = { openEventId = it },
                modifier = screenModifier
            )
            selectedTab == TAB_ASSISTANT -> AssistantScreen(
                onEventClick = { openEventId = it },
                modifier = screenModifier
            )
            selectedTab == TAB_GROUPS -> GroupsScreen(
                onOpenGroup = { openGroupId = it },
                onCreateGroup = { creatingGroup = true },
                onOpenFriends = { showFriends = true },
                modifier = screenModifier
            )
            else -> ProfileScreen(
                onEventClick = { openEventId = it },
                onEditProfile = { editingProfile = true },
                onOpenSettings = { showSettings = true },
                onOpenFriends = { showFriends = true },
                modifier = screenModifier
            )
        }
    }
    // Uygulama bir davet bağlantısıyla (QR / paylaşılan bağlantı) açıldıysa: giriş yapıldıktan sonra sor
    val invite = FriendRepository.pendingInvite
    if (invite != null && loggedIn) {
        InviteDialog(code = invite, onClose = { FriendRepository.pendingInvite = null })
    }
}
