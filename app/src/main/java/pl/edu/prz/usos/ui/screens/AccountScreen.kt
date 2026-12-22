package pl.edu.prz.usos.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import pl.edu.prz.usos.BuildConfig
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pl.edu.prz.usos.data.local.AppModule
import pl.edu.prz.usos.data.local.AppSettingsPreferences
import pl.edu.prz.usos.data.local.ModuleConfig
import pl.edu.prz.usos.data.local.ModulePlacement
import pl.edu.prz.usos.data.local.NotificationSettings
import pl.edu.prz.usos.data.local.PrzFaculty
import pl.edu.prz.usos.data.local.SyncSettings
import pl.edu.prz.usos.data.model.SyncInfo
import pl.edu.prz.usos.data.remote.AuthPreferences
import pl.edu.prz.usos.data.remote.GitHubReleaseInfo
import pl.edu.prz.usos.ui.AppUpdateState
import pl.edu.prz.usos.ui.theme.AccentPalette
import pl.edu.prz.usos.ui.theme.CustomBaseBg
import pl.edu.prz.usos.ui.theme.LocalAppHeaderColors
import pl.edu.prz.usos.ui.theme.PrzBlue
import pl.edu.prz.usos.ui.theme.PrzGoldLight
import pl.edu.prz.usos.ui.theme.PrzNavy
import pl.edu.prz.usos.ui.theme.PrzTeal
import pl.edu.prz.usos.ui.theme.ThemeMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountScreen(
    authPrefs: AuthPreferences,
    isUsosLoggedIn: Boolean = authPrefs.isLoggedIn,
    syncInfo: SyncInfo,
    scheduleCount: Int,
    gradesCount: Int,
    testsCount: Int,
    isSyncing: Boolean,
    onStartOAuth: () -> Unit,
    onSyncUsos: () -> Unit,
    onLogoutUsos: () -> Unit,
    onSyncIcal: (String) -> Unit,
    onOpenGeneralSchedule: () -> Unit,
    onRefreshWidgets: () -> Unit,
    onPinWidget: () -> Unit,
    onClearCache: () -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    customBaseBg: CustomBaseBg,
    onCustomBaseBgChange: (CustomBaseBg) -> Unit,
    customHeaderLong: Long,
    onCustomHeaderChange: (Long) -> Unit,
    customPrimaryLong: Long,
    onCustomPrimaryChange: (Long) -> Unit,
    customSecondaryLong: Long,
    onCustomSecondaryChange: (Long) -> Unit,
    onResetCustomColors: () -> Unit,
    selectedFaculty: PrzFaculty,
    onFacultyChange: (PrzFaculty) -> Unit,
    modulesConfig: List<ModuleConfig>,
    onSetModulePlacement: (AppModule, ModulePlacement) -> Unit,
    onMoveModule: (AppModule, Int) -> Unit,
    onResetModules: () -> Unit,
    notificationSettings: NotificationSettings,
    onUpdateNotification: (NotificationSettings.() -> NotificationSettings) -> Unit,
    syncSettings: SyncSettings,
    onUpdateSyncSettings: (SyncSettings.() -> SyncSettings) -> Unit,
    onCheckNotificationsNow: () -> Unit,
    autoCheckUpdates: Boolean,
    onAutoCheckUpdatesChange: (Boolean) -> Unit,
    appUpdateState: AppUpdateState,
    onCheckUpdatesNow: () -> Unit,
    onDownloadUpdate: (GitHubReleaseInfo) -> Unit,
    onRetryInstallUpdate: () -> Unit,
    startScreenMode: String = AppSettingsPreferences.START_FIRST_TAB,
    onStartScreenModeChange: (String) -> Unit = {},
    showUnreadBadges: Boolean = true,
    onShowUnreadBadgesChange: (Boolean) -> Unit = {}
) {
    var baseUrl by remember { mutableStateOf(authPrefs.baseUrl) }
    var consumerKey by remember { mutableStateOf(authPrefs.consumerKey) }
    var consumerSecret by remember { mutableStateOf(authPrefs.consumerSecret) }
    var icalUrl by remember { mutableStateOf(authPrefs.icalUrl) }
    val hasBundledKeys = BuildConfig.DEFAULT_USOS_CONSUMER_KEY.isNotBlank() &&
        BuildConfig.DEFAULT_USOS_CONSUMER_SECRET.isNotBlank()
    var showAdvancedApiKeys by remember { mutableStateOf(!hasBundledKeys) }
    var showLayoutEditor by remember { mutableStateOf(false) }
    var showStartScreenPicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        val header = LocalAppHeaderColors.current
        Surface(color = header.background, contentColor = header.content, shadowElevation = 4.dp) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                Text(
                    text = "Konto PRz i ustawienia",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (syncInfo.studentName.isNotBlank()) {
                        "${syncInfo.studentName} (${syncInfo.studentIndex}) • ${selectedFaculty.shortName}"
                    } else {
                        "${selectedFaculty.fullName} • tryb offline-first"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = header.subContent
                )
            }
        }

        if (isSyncing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PrzBlue)
        }

        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Theme selector
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Text(
                        "Wygląd aplikacji i motywy",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                    if (themeMode == ThemeMode.CUSTOM) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Kolor tła (${customBaseBg.label}):",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CustomBaseBg.entries.forEach { bg ->
                                val isSelected = customBaseBg == bg
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color(bg.bgLong))
                                        .border(
                                            width = if (isSelected) 3.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                        .clickable { onCustomBaseBgChange(bg) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Kolor paska górnego:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        ColorSwatchRow(selectedLong = customHeaderLong, onSelect = onCustomHeaderChange)
                        Spacer(Modifier.height(8.dp))
                        Text("Kolor główny (przyciski, tytuły):", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        ColorSwatchRow(selectedLong = customPrimaryLong, onSelect = onCustomPrimaryChange)
                        Spacer(Modifier.height(8.dp))
                        Text("Kolor akcentu (chipy, nawigacja, przełączniki):", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        ColorSwatchRow(selectedLong = customSecondaryLong, onSelect = onCustomSecondaryChange)
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onResetCustomColors, modifier = Modifier.fillMaxWidth()) {
                            Text("Przywróć domyślne kolory")
                        }
                    }
                }
            }

            // Local cache summary
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Text("Stan lokalnej bazy danych", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Text("• Zajęcia w planie: $scheduleCount", style = MaterialTheme.typography.bodyMedium)
                    Text("• Zapisane oceny: $gradesCount", style = MaterialTheme.typography.bodyMedium)
                    Text("• Sprawdziany i punkty: $testsCount", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOpenGeneralSchedule,
                            colors = ButtonDefaults.buttonColors(containerColor = PrzTeal, contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Import z Planu Ogólnego")
                        }
                        OutlinedButton(
                            onClick = onRefreshWidgets,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Odśwież widżet")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onPinWidget,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Dodaj widżet planu na ekran główny")
                    }
                }
            }

            // USOS API OAuth 1.0a
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Oficjalne USOS API (Politechnika Rzeszowska)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(
                        if (hasBundledKeys) {
                            "Połącz swoje konto studenckie przez logowanie USOS PRz, aby pobierać plan, oceny i sprawdziany do kopii lokalnej."
                        } else {
                            "Wpisz klucze z usosapps.prz.edu.pl/developers/api/, aby pobierać plan, oceny i sprawdziany prosto do kopii lokalnej."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF546E7A)
                    )
                    if (showAdvancedApiKeys) {
                        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = {
                                baseUrl = it
                                authPrefs.baseUrl = it
                            },
                            label = { Text("Adres USOS API") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = consumerKey,
                            onValueChange = {
                                consumerKey = it
                                authPrefs.consumerKey = it
                            },
                            label = { Text("Consumer Key") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = consumerSecret,
                            onValueChange = {
                                consumerSecret = it
                                authPrefs.consumerSecret = it
                            },
                            label = { Text("Consumer Secret") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                    if (hasBundledKeys) {
                        TextButton(
                            onClick = { showAdvancedApiKeys = !showAdvancedApiKeys },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text(
                                if (showAdvancedApiKeys) "Ukryj własne klucze API" else "Użyj własnych kluczy API (opcjonalnie)",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!isUsosLoggedIn) {
                            Button(
                                onClick = onStartOAuth,
                                enabled = !isSyncing,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.size(8.dp))
                                    Text("Łączenie...")
                                } else {
                                    Text("Zaloguj przez USOS PRz")
                                }
                            }
                        } else {
                            Button(
                                onClick = onSyncUsos,
                                enabled = !isSyncing,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.size(8.dp))
                                    Text("Synchronizuję...")
                                } else {
                                    Text("Synchronizuj wszystko")
                                }
                            }
                            OutlinedButton(
                                onClick = onLogoutUsos,
                                enabled = !isSyncing
                            ) {
                                Text("Wyloguj")
                            }
                        }
                    }
                }
            }

            // iCal sync
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Import planu iCal (.ics) z USOSweb", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "Alternatywa bez klucza OAuth: wklej link eksportu iCal z usosweb.prz.edu.pl.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF546E7A)
                    )
                    OutlinedTextField(
                        value = icalUrl,
                        onValueChange = { icalUrl = it },
                        label = { Text("URL pliku .ics") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        onClick = { if (icalUrl.isNotBlank()) onSyncIcal(icalUrl) },
                        enabled = !isSyncing && icalUrl.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = PrzBlue, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Pobierz plan z iCal do kopii lokalnej")
                    }
                }
            }

            // Auto-sync settings
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Text(
                        "Automatyczna synchronizacja",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("Częstotliwość w tle:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    val intervals = listOf(0 to "Wyłączona", 15 to "15 min", 30 to "30 min", 60 to "1 godz.", 180 to "3 godz.", 360 to "6 godz.")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        intervals.forEach { (mins, label) ->
                            FilterChip(
                                selected = syncSettings.intervalMinutes == mins,
                                onClick = { onUpdateSyncSettings { copy(intervalMinutes = mins) } },
                                label = { Text(label) }
                            )
                        }
                    }
                    SettingSwitchRow("Tylko przez Wi-Fi", syncSettings.wifiOnly) { v ->
                        onUpdateSyncSettings { copy(wifiOnly = v) }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Co synchronizować:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SettingSwitchRow("Plan zajęć", syncSettings.syncSchedule) { v ->
                        onUpdateSyncSettings { copy(syncSchedule = v) }
                    }
                    SettingSwitchRow("Oceny", syncSettings.syncGrades) { v ->
                        onUpdateSyncSettings { copy(syncGrades = v) }
                    }
                    SettingSwitchRow("Sprawdziany i punkty", syncSettings.syncTests) { v ->
                        onUpdateSyncSettings { copy(syncTests = v) }
                    }
                    SettingSwitchRow("Grupy zajęciowe", syncSettings.syncGroups) { v ->
                        onUpdateSyncSettings { copy(syncGroups = v) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = onCheckNotificationsNow,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Odśwież teraz (jednorazowo)")
                    }
                }
            }

            // Notifications settings
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Text(
                        "Powiadomienia",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    SettingSwitchRow("Nowe oceny", notificationSettings.notifyGrades) { v ->
                        onUpdateNotification { copy(notifyGrades = v) }
                    }
                    SettingSwitchRow("Nowe sprawdziany i punkty", notificationSettings.notifyTests) { v ->
                        onUpdateNotification { copy(notifyTests = v) }
                    }
                    if (notificationSettings.notifyTests) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Tylko z wpisaną oceną lub punktami",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            Switch(
                                checked = notificationSettings.notifyTestsOnlyGraded,
                                onCheckedChange = { v -> onUpdateNotification { copy(notifyTestsOnlyGraded = v) } }
                            )
                        }
                    }
                    SettingSwitchRow("Zmiany w planie (najbliższe 2 tyg.)", notificationSettings.notifyScheduleChange) { v ->
                        onUpdateNotification { copy(notifyScheduleChange = v) }
                    }
                    SettingSwitchRow("USOS nie odpowiada (raz na awarię)", notificationSettings.notifyUsosDown) { v ->
                        onUpdateNotification { copy(notifyUsosDown = v) }
                    }
                    SettingSwitchRow("USOS znów działa (raz na powrót)", notificationSettings.notifyUsosUp) { v ->
                        onUpdateNotification { copy(notifyUsosUp = v) }
                    }
                    Spacer(Modifier.height(4.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(4.dp))
                    SettingSwitchRow("Kropki przy nowych ocenach i sprawdzianach", showUnreadBadges) { v ->
                        onShowUnreadBadgesChange(v)
                    }
                    Text(
                        text = "Wyłączenie ukrywa kropki nowości oraz przyciski „Oznacz jako przeczytane”.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = onCheckNotificationsNow, modifier = Modifier.fillMaxWidth()) {
                        Text("Sprawdź teraz status USOS i zmiany")
                    }
                }
            }

            // Unified Tabs, Tiles & Order customization
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Text(
                        "Zakładki, kafelki i kolejność",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    val tabCount = modulesConfig.count { it.placement == ModulePlacement.TAB }
                    val tileCount = modulesConfig.count { it.placement == ModulePlacement.TILE }
                    Text(
                        "Aktywne zakładki: $tabCount • Kafelki w „Więcej”: $tileCount",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { showLayoutEditor = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Dostosuj układ i kolejność")
                    }
                    Spacer(Modifier.height(8.dp))
                    val startLabel = when (startScreenMode) {
                        AppSettingsPreferences.START_FIRST_TAB -> "Pierwsza widoczna zakładka"
                        AppSettingsPreferences.START_LAST_VISITED -> "Ostatnio otwarty ekran"
                        else -> AppModule.entries.firstOrNull { it.id == startScreenMode }?.label ?: "Pierwsza widoczna zakładka"
                    }
                    Text(
                        "Ekran startowy: $startLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { showStartScreenPicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Zmień ekran startowy aplikacji")
                    }
                }
            }

            // GitHub auto-update card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Text(
                        "Aktualizacje (GitHub)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Zainstalowana wersja: v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    SettingSwitchRow(
                        label = "Automatycznie sprawdzaj nowe wydania",
                        checked = autoCheckUpdates,
                        onCheckedChange = onAutoCheckUpdatesChange
                    )
                    Spacer(Modifier.height(6.dp))

                    when (appUpdateState) {
                        is AppUpdateState.Checking -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Sprawdzanie GitHub Releases...", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        is AppUpdateState.UpToDate -> {
                            Text(
                                "Masz najnowszą wersję (v${appUpdateState.currentVersion}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = PrzTeal
                            )
                        }
                        is AppUpdateState.Available -> {
                            Text(
                                "Dostępna nowa wersja: ${appUpdateState.release.tagName} (${appUpdateState.release.apkName})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PrzTeal
                            )
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = { onDownloadUpdate(appUpdateState.release) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Pobierz i zainstaluj ${appUpdateState.release.tagName}")
                            }
                        }
                        is AppUpdateState.Downloading -> {
                            val pct = (appUpdateState.progress * 100).toInt()
                            Text(
                                "Pobieranie ${appUpdateState.release.tagName}: $pct%",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { appUpdateState.progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        is AppUpdateState.ReadyToInstall -> {
                            Text(
                                if (appUpdateState.needsPermission) {
                                    "Zezwól aplikacji na instalację z nieznanych źródeł, a potem kliknij poniżej."
                                } else {
                                    "Pobrano ${appUpdateState.release.tagName}. Jeśli instalator nie otworzył się automatycznie, kliknij poniżej."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = PrzTeal
                            )
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = onRetryInstallUpdate,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Zainstaluj ${appUpdateState.release.tagName}")
                            }
                        }
                        is AppUpdateState.Error -> {
                            Text(
                                appUpdateState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        AppUpdateState.Idle -> Unit
                    }

                    if (appUpdateState !is AppUpdateState.Checking &&
                        appUpdateState !is AppUpdateState.Downloading
                    ) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = onCheckUpdatesNow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Sprawdź aktualizacje teraz")
                        }
                    }
                }
            }

            // Danger zone
            OutlinedButton(
                onClick = onClearCache,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC62828))
            ) {
                Text("Wyczyść całą lokalną kopię")
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showLayoutEditor) {
        LayoutEditorDialog(
            modulesConfig = modulesConfig,
            onSetPlacement = onSetModulePlacement,
            onMove = onMoveModule,
            onReset = onResetModules,
            onDismiss = { showLayoutEditor = false }
        )
    }

    if (showStartScreenPicker) {
        val selectableModules = modulesConfig
            .filter { it.placement != ModulePlacement.HIDDEN }
            .map { it.module }
        AlertDialog(
            onDismissRequest = { showStartScreenPicker = false },
            title = { Text("Domyślny ekran startowy", fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(modifier = Modifier.height(360.dp)) {
                    item {
                        StartScreenOptionRow(
                            title = "Pierwsza widoczna zakładka",
                            subtitle = "Domyślnie pierwsza zakładka z paska dolnego",
                            selected = startScreenMode == AppSettingsPreferences.START_FIRST_TAB,
                            onClick = {
                                onStartScreenModeChange(AppSettingsPreferences.START_FIRST_TAB)
                                showStartScreenPicker = false
                            }
                        )
                        HorizontalDivider()
                    }
                    item {
                        StartScreenOptionRow(
                            title = "Ostatnio otwarty ekran",
                            subtitle = "Wznawia ekran, na którym ostatnio zakończono",
                            selected = startScreenMode == AppSettingsPreferences.START_LAST_VISITED,
                            onClick = {
                                onStartScreenModeChange(AppSettingsPreferences.START_LAST_VISITED)
                                showStartScreenPicker = false
                            }
                        )
                        HorizontalDivider()
                    }
                    itemsIndexed(selectableModules, key = { _, m -> m.id }) { _, mod ->
                        StartScreenOptionRow(
                            title = mod.label,
                            subtitle = mod.subtitle,
                            selected = startScreenMode == mod.id,
                            onClick = {
                                onStartScreenModeChange(mod.id)
                                showStartScreenPicker = false
                            }
                        )
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStartScreenPicker = false }) { Text("Zamknij") }
            }
        )
    }
}

@Composable
private fun StartScreenOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (selected) {
            Text(
                text = "✓",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun LayoutEditorDialog(
    modulesConfig: List<ModuleConfig>,
    onSetPlacement: (AppModule, ModulePlacement) -> Unit,
    onMove: (AppModule, Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Zakładki, kafelki i kolejność", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(modifier = Modifier.height(430.dp)) {
                itemsIndexed(modulesConfig, key = { _, item -> item.module.id }) { index, item ->
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.module.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onMove(item.module, -1) },
                                enabled = index > 0
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "W górę")
                            }
                            IconButton(
                                onClick = { onMove(item.module, 1) },
                                enabled = index < modulesConfig.lastIndex
                            ) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "W dół")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ModulePlacement.entries.forEach { placement ->
                                val allowed = when (placement) {
                                    ModulePlacement.TAB -> true
                                    ModulePlacement.TILE -> item.module.allowTile
                                    ModulePlacement.HIDDEN -> item.module.canHide
                                }
                                if (allowed) {
                                    FilterChip(
                                        selected = item.placement == placement,
                                        onClick = { onSetPlacement(item.module, placement) },
                                        label = { Text(placement.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Gotowe") }
        },
        dismissButton = {
            TextButton(onClick = onReset) { Text("Domyślne") }
        }
    )
}

@Composable
private fun ColorSwatchRow(
    selectedLong: Long,
    onSelect: (Long) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AccentPalette.forEach { option ->
            val isSelected = option.colorLong == selectedLong
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(option.colorLong))
                    .border(
                        width = if (isSelected) 3.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
                    .clickable { onSelect(option.colorLong) }
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
