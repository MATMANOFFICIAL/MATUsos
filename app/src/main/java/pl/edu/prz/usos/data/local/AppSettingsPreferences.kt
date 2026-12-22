package pl.edu.prz.usos.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PrzFaculty(
    val shortName: String,
    val fullName: String,
    val usosId: String,
    val schedulePageUrl: String
) {
    WEII("WEiI", "Wydział Elektrotechniki i Informatyki", "W-EI", "https://weii.prz.edu.pl/studenci/rozklady-zajec"),
    WMIFS("WMiFS", "Wydział Matematyki i Fizyki Stosowanej", "W-MiFS", "https://wmifs.prz.edu.pl/studenci/rozklady-zajec"),
    WZ("WZ", "Wydział Zarządzania", "W-Z", "https://wz.prz.edu.pl/studenci/rozklad-zajec"),
    WBMIL("WBMiL", "Wydział Budowy Maszyn i Lotnictwa", "W-BMiL", "https://wbmil.prz.edu.pl/dla-studentow/rozklady-zajec"),
    WBISIA("WBIŚiA", "Wydział Budownictwa, Inż. Środowiska i Architektury", "W-BIŚiA", "https://wbisia.prz.edu.pl/studenci/rozklady-zajec"),
    WCH("WCh", "Wydział Chemiczny", "W-Ch", "https://wch.prz.edu.pl/studenci/plan-zajec"),
    WMT("WMT", "Wydział Mechaniczno-Technologiczny (Stalowa Wola)", "W-MT", "https://wmt.prz.edu.pl/studenci/rozklad-zajec")
}

enum class ModulePlacement(val label: String) {
    TAB("Zakładka"),
    TILE("Kafelek"),
    HIDDEN("Ukryty")
}

enum class AppModule(
    val id: String,
    val label: String,
    val subtitle: String,
    val apiPath: String?,
    val defaultPlacement: ModulePlacement,
    val allowTile: Boolean = true,
    val canHide: Boolean = true
) {
    PLAN("plan", "Plan", "Twój lokalny plan zajęć", null, ModulePlacement.TAB),
    GENERAL("general", "Plan Ogólny", "Rozkład zajęć WEiI (pei.prz.edu.pl)", null, ModulePlacement.TILE),
    GROUPS("groups", "Grupy", "Twoje grupy zajęciowe", null, ModulePlacement.TAB),
    GRADES("grades", "Oceny", "Oceny, średnia i ECTS", null, ModulePlacement.TAB),
    TESTS("tests", "Sprawdziany", "Kolokwia, egzaminy i punkty", null, ModulePlacement.TAB),
    MORE("more", "Więcej", "Ekran z kafelkami usług", null, ModulePlacement.TAB, allowTile = false),
    ACCOUNT("account", "Ustawienia", "Konto, sync i motyw", null, ModulePlacement.TAB, allowTile = false, canHide = false),

    CALENDAR("calendar", "Kalendarz akademicki", "Dni wolne, sesje i terminy PRz", "services/calendar/search", ModulePlacement.TILE),
    PAYMENTS("payments", "Płatności i czesne", "Należności, opłaty za warunek i akademik", "services/payments/user_payments", ModulePlacement.TILE),
    SURVEYS("surveys", "Ankiety studenckie", "Ocena zajęć i prowadzących", "services/surveys/surveys_to_fill2", ModulePlacement.TILE),
    NEWS("news", "Aktualności PRz", "Komunikaty i ogłoszenia uczelni", "services/news/search", ModulePlacement.TILE),
    COURSES("courses", "Katalog przedmiotów", "Sylabusy, opisy i punkty ECTS", "services/courses/search", ModulePlacement.TILE),
    PEOPLE("people", "Katalog osób", "Wyszukiwarka pracowników i studentów", "services/users/search2", ModulePlacement.TILE),
    BUILDINGS("buildings", "Budynki i sale", "Mapa kampusów PRz i indeks sal", "services/geo/building_index", ModulePlacement.TILE),
    BUILDINGS_MAP("buildings_map", "Mapa budynków PRz", "Interaktywna mapa kampusów i budynków", "services/geo/building_index", ModulePlacement.TILE),
    PROGRAMS("programs", "Programy studiów", "Twoje kierunki, specjalności i etapy", "services/progs/student", ModulePlacement.TILE),
    THESES("theses", "Prace dyplomowe", "Tematy prac inżynierskich i magisterskich", "services/theses/user", ModulePlacement.TILE)
}

data class ModuleConfig(
    val module: AppModule,
    val placement: ModulePlacement
)

data class NotificationSettings(
    val notifyGrades: Boolean = true,
    val notifyTests: Boolean = true,
    val notifyTestsOnlyGraded: Boolean = true,
    val notifyScheduleChange: Boolean = true,
    val notifyUsosDown: Boolean = false,
    val notifyUsosUp: Boolean = false
)

data class SyncSettings(
    val intervalMinutes: Int = 30, // 0 = disabled, 15, 30, 60, 180, 360
    val wifiOnly: Boolean = false,
    val syncSchedule: Boolean = true,
    val syncGrades: Boolean = true,
    val syncTests: Boolean = true,
    val syncGroups: Boolean = true
)

class AppSettingsPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("matusos_settings", Context.MODE_PRIVATE)

    private val _modulesConfig = MutableStateFlow(loadModulesConfig())
    val modulesConfig: StateFlow<List<ModuleConfig>> = _modulesConfig.asStateFlow()

    private val _notifications = MutableStateFlow(loadNotifications())
    val notifications: StateFlow<NotificationSettings> = _notifications.asStateFlow()

    private val _syncSettings = MutableStateFlow(loadSyncSettings())
    val syncSettings: StateFlow<SyncSettings> = _syncSettings.asStateFlow()

    private val _faculty = MutableStateFlow(loadFaculty())
    val faculty: StateFlow<PrzFaculty> = _faculty.asStateFlow()

    private val _autoCheckUpdates = MutableStateFlow(prefs.getBoolean("auto_check_updates", true))
    val autoCheckUpdates: StateFlow<Boolean> = _autoCheckUpdates.asStateFlow()

    fun setAutoCheckUpdates(enabled: Boolean) {
        prefs.edit().putBoolean("auto_check_updates", enabled).apply()
        _autoCheckUpdates.value = enabled
    }

    private val _showUnreadBadges = MutableStateFlow(prefs.getBoolean("show_unread_badges", true))
    val showUnreadBadges: StateFlow<Boolean> = _showUnreadBadges.asStateFlow()

    fun setShowUnreadBadges(enabled: Boolean) {
        prefs.edit().putBoolean("show_unread_badges", enabled).apply()
        _showUnreadBadges.value = enabled
    }

    private val _hideUngradedTests = MutableStateFlow(prefs.getBoolean("hide_ungraded_tests", true))
    val hideUngradedTests: StateFlow<Boolean> = _hideUngradedTests.asStateFlow()

    fun setHideUngradedTests(hidden: Boolean) {
        prefs.edit().putBoolean("hide_ungraded_tests", hidden).apply()
        _hideUngradedTests.value = hidden
    }

    private val _startScreenMode = MutableStateFlow(prefs.getString("start_screen_mode", START_FIRST_TAB) ?: START_FIRST_TAB)
    val startScreenMode: StateFlow<String> = _startScreenMode.asStateFlow()

    fun setStartScreenMode(mode: String) {
        prefs.edit().putString("start_screen_mode", mode).apply()
        _startScreenMode.value = mode
    }

    fun setLastActiveModule(module: AppModule) {
        prefs.edit().putString("last_active_module", module.id).apply()
    }

    fun resolveInitialModule(visibleTabs: List<AppModule>, modulesConfig: List<ModuleConfig>): AppModule {
        val fallback = visibleTabs.firstOrNull() ?: AppModule.ACCOUNT
        val mode = _startScreenMode.value
        val targetId = when (mode) {
            START_FIRST_TAB -> return fallback
            START_LAST_VISITED -> prefs.getString("last_active_module", null) ?: return fallback
            else -> mode
        }
        val target = AppModule.entries.firstOrNull { it.id == targetId } ?: return fallback
        val isVisible = modulesConfig.any {
            it.module == target && it.placement != ModulePlacement.HIDDEN
        }
        return if (isVisible) target else fallback
    }

    fun describeStartScreenMode(mode: String): String = when (mode) {
        START_FIRST_TAB -> "Pierwsza widoczna zakładka"
        START_LAST_VISITED -> "Ostatnio otwarty ekran"
        else -> AppModule.entries.firstOrNull { it.id == mode }?.label ?: "Pierwsza widoczna zakładka"
    }

    companion object {
        const val START_FIRST_TAB = "FIRST_TAB"
        const val START_LAST_VISITED = "LAST_VISITED"
    }

    private fun loadFaculty(): PrzFaculty {
        val name = prefs.getString("selected_faculty", PrzFaculty.WEII.name)
        return runCatching { PrzFaculty.valueOf(name ?: PrzFaculty.WEII.name) }.getOrDefault(PrzFaculty.WEII)
    }

    fun setFaculty(faculty: PrzFaculty) {
        prefs.edit().putString("selected_faculty", faculty.name).apply()
        _faculty.value = faculty
    }

    private fun loadModulesConfig(): List<ModuleConfig> {
        val raw = prefs.getString("modules_order_v3", null)
        if (raw.isNullOrBlank()) {
            return AppModule.entries.map { ModuleConfig(it, it.defaultPlacement) }
        }
        val parsed = mutableListOf<ModuleConfig>()
        val seen = mutableSetOf<AppModule>()
        for (token in raw.split(",")) {
            val parts = token.split(":")
            if (parts.size != 2) continue
            val mod = AppModule.entries.firstOrNull { it.id == parts[0] } ?: continue
            val pl = runCatching { ModulePlacement.valueOf(parts[1]) }.getOrNull() ?: mod.defaultPlacement
            val safePlacement = when {
                !mod.canHide && pl == ModulePlacement.HIDDEN -> ModulePlacement.TAB
                !mod.allowTile && pl == ModulePlacement.TILE -> ModulePlacement.TAB
                else -> pl
            }
            if (seen.add(mod)) {
                parsed.add(ModuleConfig(mod, safePlacement))
            }
        }
        for (mod in AppModule.entries) {
            if (seen.add(mod)) {
                parsed.add(ModuleConfig(mod, mod.defaultPlacement))
            }
        }
        return parsed
    }

    private fun saveModulesConfig(list: List<ModuleConfig>) {
        val encoded = list.joinToString(",") { "${it.module.id}:${it.placement.name}" }
        prefs.edit().putString("modules_order_v3", encoded).apply()
        _modulesConfig.value = list
    }

    fun setModulePlacement(module: AppModule, placement: ModulePlacement) {
        if (!module.canHide && placement == ModulePlacement.HIDDEN) return
        if (!module.allowTile && placement == ModulePlacement.TILE) return
        val next = _modulesConfig.value.map {
            if (it.module == module) it.copy(placement = placement) else it
        }
        saveModulesConfig(next)
    }

    fun moveModule(module: AppModule, delta: Int) {
        val list = _modulesConfig.value.toMutableList()
        val idx = list.indexOfFirst { it.module == module }
        if (idx < 0) return
        val target = idx + delta
        if (target !in list.indices) return
        val item = list.removeAt(idx)
        list.add(target, item)
        saveModulesConfig(list)
    }

    fun resetModulesDefault() {
        saveModulesConfig(AppModule.entries.map { ModuleConfig(it, it.defaultPlacement) })
    }

    private fun loadNotifications() = NotificationSettings(
        notifyGrades = prefs.getBoolean("notify_grades", true),
        notifyTests = prefs.getBoolean("notify_tests", true),
        notifyTestsOnlyGraded = prefs.getBoolean("notify_tests_only_graded", true),
        notifyScheduleChange = prefs.getBoolean("notify_schedule", true),
        notifyUsosDown = prefs.getBoolean("notify_usos_down", false),
        notifyUsosUp = prefs.getBoolean("notify_usos_up", false)
    )

    private fun loadSyncSettings() = SyncSettings(
        intervalMinutes = prefs.getInt("sync_interval_min", 30),
        wifiOnly = prefs.getBoolean("sync_wifi_only", false),
        syncSchedule = prefs.getBoolean("sync_schedule", true),
        syncGrades = prefs.getBoolean("sync_grades", true),
        syncTests = prefs.getBoolean("sync_tests", true),
        syncGroups = prefs.getBoolean("sync_groups", true)
    )

    fun updateSyncSettings(update: SyncSettings.() -> SyncSettings) {
        val next = _syncSettings.value.update()
        prefs.edit()
            .putInt("sync_interval_min", next.intervalMinutes)
            .putBoolean("sync_wifi_only", next.wifiOnly)
            .putBoolean("sync_schedule", next.syncSchedule)
            .putBoolean("sync_grades", next.syncGrades)
            .putBoolean("sync_tests", next.syncTests)
            .putBoolean("sync_groups", next.syncGroups)
            .apply()
        _syncSettings.value = next
    }

    fun updateNotification(update: NotificationSettings.() -> NotificationSettings) {
        val next = _notifications.value.update()
        prefs.edit()
            .putBoolean("notify_grades", next.notifyGrades)
            .putBoolean("notify_tests", next.notifyTests)
            .putBoolean("notify_tests_only_graded", next.notifyTestsOnlyGraded)
            .putBoolean("notify_schedule", next.notifyScheduleChange)
            .putBoolean("notify_usos_down", next.notifyUsosDown)
            .putBoolean("notify_usos_up", next.notifyUsosUp)
            .apply()
        _notifications.value = next
    }

    var isUsosDown: Boolean
        get() = prefs.getBoolean("usos_is_down", false)
        set(value) = prefs.edit().putBoolean("usos_is_down", value).apply()
}
