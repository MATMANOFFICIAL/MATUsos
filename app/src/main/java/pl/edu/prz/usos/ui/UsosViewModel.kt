package pl.edu.prz.usos.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.edu.prz.usos.data.local.AppSettingsPreferences
import pl.edu.prz.usos.data.local.SyncSettings
import pl.edu.prz.usos.data.local.UsosRepository
import pl.edu.prz.usos.data.model.ScheduleEvent
import pl.edu.prz.usos.data.model.TestItem
import pl.edu.prz.usos.data.remote.AuthPreferences
import pl.edu.prz.usos.data.remote.IcalParser
import pl.edu.prz.usos.data.remote.PeiClassItem
import pl.edu.prz.usos.data.remote.PeiGeneralTimetableParser
import pl.edu.prz.usos.data.remote.UsosApiClient
import pl.edu.prz.usos.notifications.UsosSyncWorker
import java.time.LocalDate
import java.util.UUID

class UsosViewModel(application: Application) : AndroidViewModel(application) {

    val repository = UsosRepository(application)
    val authPrefs = AuthPreferences(application)
    val settingsPrefs = AppSettingsPreferences(application)
    private val apiClient = UsosApiClient(authPrefs)

    val schedule = repository.schedule
    val grades = repository.grades
    val tests = repository.tests
    val groups = repository.groups
    val syncInfo = repository.syncInfo

    init {
        UsosSyncWorker.schedulePeriodic(application)
    }

    private val _selectedDate = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
    }

    fun shiftDate(days: Long) {
        _selectedDate.value = _selectedDate.value.plusDays(days)
    }

    fun clearStatus() {
        _statusMessage.value = null
    }

    fun importFromPeiGeneral(
        groupName: String,
        classes: List<PeiClassItem>,
        currentWeekType: String
    ) {
        viewModelScope.launch {
            val events = PeiGeneralTimetableParser.buildSemesterEvents(groupName, classes, currentWeekType)
            repository.importPeiSchedule(events)
            _statusMessage.value = "Zaimportowano ${events.size} zajęć grupy $groupName na bieżący semestr (aktualny tydzień: $currentWeekType)."
        }
    }

    fun addManualClass(
        dateYmd: String,
        startTime: String,
        endTime: String,
        courseName: String,
        classType: String,
        room: String,
        building: String,
        lecturer: String
    ) {
        viewModelScope.launch {
            val event = UsosRepository.newManualScheduleEvent(
                dateYmd = dateYmd,
                startTime = startTime,
                endTime = endTime,
                courseName = courseName,
                classType = classType,
                room = room,
                building = building,
                lecturer = lecturer
            )
            repository.upsertScheduleEvent(event)
            _statusMessage.value = "Dodano zajęcia do lokalnej kopii i zaktualizowano widżet."
        }
    }

    fun deleteScheduleEvent(id: String) {
        viewModelScope.launch {
            repository.deleteScheduleEvent(id)
        }
    }

    fun addManualTest(
        courseName: String,
        title: String,
        type: String,
        dateYmd: String,
        maxPoints: Double?,
        description: String
    ) {
        viewModelScope.launch {
            val test = TestItem(
                id = "manual_${UUID.randomUUID()}",
                nodeId = "manual",
                courseId = "MANUAL",
                courseName = courseName,
                title = title,
                type = type,
                points = null,
                maxPoints = maxPoints,
                grade = null,
                dateYmd = dateYmd,
                description = description,
                isCompleted = false,
                updatedAt = System.currentTimeMillis()
            )
            repository.upsertTest(test)
            _statusMessage.value = "Zapisano sprawdzian w kopii lokalnej."
        }
    }

    fun toggleTestCompleted(test: TestItem) {
        viewModelScope.launch {
            repository.upsertTest(
                test.copy(
                    isCompleted = !test.isCompleted,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteTest(id: String) {
        viewModelScope.launch {
            repository.deleteTest(id)
        }
    }

    fun startOAuth(onAuthorizeUrl: (String) -> Unit) {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val url = apiClient.startOAuthFlow()
                onAuthorizeUrl(url)
            } catch (e: Exception) {
                _statusMessage.value = "Błąd logowania USOS: ${e.message}"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun handleOAuthCallback(uri: Uri) {
        val token = uri.getQueryParameter("oauth_token")
        val verifier = uri.getQueryParameter("oauth_verifier")
        if (token.isNullOrBlank() || verifier.isNullOrBlank()) return

        viewModelScope.launch {
            _isSyncing.value = true
            try {
                apiClient.finishOAuthFlow(token, verifier)
                _statusMessage.value = "Połączono z USOS PRz! Pobieram dane do kopii lokalnej..."
                syncAllFromUsosInternal()
            } catch (e: Exception) {
                _statusMessage.value = "Błąd autoryzacji OAuth: ${e.message}"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun syncAllFromUsos() {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                syncAllFromUsosInternal()
            } catch (e: Exception) {
                _statusMessage.value = "Synchronizacja nie powiodła się (używam kopii lokalnej): ${e.message}"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun autoSyncOnResume() {
        if (_isSyncing.value) return
        val syncCfg = settingsPrefs.syncSettings.value
        if (syncCfg.intervalMinutes <= 0) {
            repository.reloadFromLocalDb()
            return
        }
        val hasUsos = authPrefs.isLoggedIn
        val hasIcal = authPrefs.icalUrl.isNotBlank()
        if (!hasUsos && !hasIcal) {
            repository.reloadFromLocalDb()
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                if (hasUsos) {
                    runCatching { syncAllFromUsosInternal() }
                }
                if (hasIcal && syncCfg.syncSchedule) {
                    runCatching {
                        val events = IcalParser.fetchAndParse(authPrefs.icalUrl)
                        repository.saveSchedule("ical", events)
                    }
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun updateSyncSettings(update: SyncSettings.() -> SyncSettings) {
        settingsPrefs.updateSyncSettings(update)
        UsosSyncWorker.schedulePeriodic(getApplication())
    }

    private suspend fun syncAllFromUsosInternal() {
        val syncCfg = settingsPrefs.syncSettings.value
        val profile = apiClient.fetchUserProfile()
        repository.saveUserProfile(profile.fullName, profile.studentNumber, "Politechnika Rzeszowska")

        var schedCount = 0
        var gradesCount = 0
        var testsCount = 0
        var groupsCount = 0

        if (syncCfg.syncSchedule) {
            val sched = apiClient.fetchSchedule(daysBack = 7, daysForward = 49)
            repository.saveSchedule("usos_api", sched)
            schedCount = sched.size
        }
        if (syncCfg.syncGrades) {
            val fetchedGrades = apiClient.fetchGrades()
            repository.saveGrades(fetchedGrades)
            gradesCount = fetchedGrades.size
        }
        if (syncCfg.syncTests) {
            val fetchedTests = runCatching { apiClient.fetchTests() }.getOrDefault(emptyList())
            if (fetchedTests.isNotEmpty()) {
                repository.saveSyncedTests(fetchedTests)
                testsCount = fetchedTests.size
            }
        }
        if (syncCfg.syncGroups) {
            val fetchedGroups = runCatching { apiClient.fetchGroups() }.getOrDefault(emptyList())
            if (fetchedGroups.isNotEmpty()) {
                repository.saveGroups(fetchedGroups)
                groupsCount = fetchedGroups.size
            }
        }

        _statusMessage.value = "Zsynchronizowano z USOS PRz: $schedCount zajęć, $gradesCount ocen, $testsCount sprawdzianów, $groupsCount grup."
    }

    fun syncFromIcal(url: String) {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                authPrefs.icalUrl = url
                val events = IcalParser.fetchAndParse(url)
                repository.saveSchedule("ical", events)
                _statusMessage.value = "Zaimportowano ${events.size} zajęć z pliku iCal do kopii lokalnej."
            } catch (e: Exception) {
                _statusMessage.value = "Błąd importu iCal: ${e.message}"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun logoutUsos() {
        authPrefs.logout()
        _statusMessage.value = "Wylogowano z konta USOS (kopia lokalna zachowana)."
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            repository.clearAllLocalData()
            _statusMessage.value = "Wyczyszczono lokalną kopię danych."
        }
    }
}
