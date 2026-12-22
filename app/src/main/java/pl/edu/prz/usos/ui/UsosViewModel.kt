package pl.edu.prz.usos.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.edu.prz.usos.BuildConfig
import pl.edu.prz.usos.data.local.AppSettingsPreferences
import pl.edu.prz.usos.data.local.SyncSettings
import pl.edu.prz.usos.data.local.UsosRepository
import pl.edu.prz.usos.data.model.CourseGroupItem
import pl.edu.prz.usos.data.model.CourseGradeDistribution
import pl.edu.prz.usos.data.model.GradeItem
import pl.edu.prz.usos.data.model.GroupDetails
import pl.edu.prz.usos.data.model.GroupPerson
import pl.edu.prz.usos.data.model.PersonProfile
import pl.edu.prz.usos.data.model.termSortKey
import pl.edu.prz.usos.data.model.ScheduleEvent
import pl.edu.prz.usos.data.model.TestItem
import pl.edu.prz.usos.data.remote.AuthPreferences
import pl.edu.prz.usos.data.remote.GitHubAppUpdater
import pl.edu.prz.usos.data.remote.GitHubReleaseInfo
import pl.edu.prz.usos.data.remote.IcalParser
import pl.edu.prz.usos.data.remote.PeiClassItem
import pl.edu.prz.usos.data.remote.PeiGeneralTimetableParser
import pl.edu.prz.usos.data.remote.PeiGroupEntry
import pl.edu.prz.usos.data.remote.PeiViewType
import pl.edu.prz.usos.data.remote.PrzAcademicCalendarRepository
import pl.edu.prz.usos.data.remote.PrzBusinessCardFetcher
import pl.edu.prz.usos.data.remote.UsosApiClient
import pl.edu.prz.usos.notifications.UsosSyncWorker
import java.io.File
import java.time.LocalDate
import java.util.UUID

sealed class AppUpdateState {
    data object Idle : AppUpdateState()
    data object Checking : AppUpdateState()
    data class UpToDate(val currentVersion: String) : AppUpdateState()
    data class Available(val release: GitHubReleaseInfo, val showDialog: Boolean) : AppUpdateState()
    data class Downloading(val release: GitHubReleaseInfo, val progress: Float) : AppUpdateState()
    data class ReadyToInstall(val release: GitHubReleaseInfo, val apkFile: File, val needsPermission: Boolean) : AppUpdateState()
    data class Error(val message: String) : AppUpdateState()
}

class UsosViewModel(application: Application) : AndroidViewModel(application) {

    val repository = UsosRepository(application)
    val authPrefs = AuthPreferences(application)
    val settingsPrefs = AppSettingsPreferences(application)
    private val apiClient = UsosApiClient(authPrefs)

    val schedule = repository.schedule
    val grades = repository.grades
    val tests = repository.tests
    val unreadGradeIds = repository.unreadGradeIds
    val unreadTestIds = repository.unreadTestIds
    val groups = repository.groups
    val syncInfo = repository.syncInfo

    fun reloadFromLocal() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.reloadFromLocalDb()
        }
    }

    fun markGradesAsRead(items: List<GradeItem>) {
        viewModelScope.launch {
            repository.markGradesAsRead(items)
        }
    }

    fun markTestsAsRead(items: List<TestItem>) {
        viewModelScope.launch {
            repository.markTestsAsRead(items)
        }
    }

    private val _appUpdateState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val appUpdateState: StateFlow<AppUpdateState> = _appUpdateState.asStateFlow()

    init {
        UsosSyncWorker.schedulePeriodic(application)
        if (settingsPrefs.autoCheckUpdates.value) {
            checkForAppUpdates(manual = false)
        }
    }

    private val _selectedDate = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _isUsosLoggedIn = MutableStateFlow(authPrefs.isLoggedIn)
    val isUsosLoggedIn: StateFlow<Boolean> = _isUsosLoggedIn.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _selectedGroup = MutableStateFlow<CourseGroupItem?>(null)
    val selectedGroup: StateFlow<CourseGroupItem?> = _selectedGroup.asStateFlow()

    private val _groupDetails = MutableStateFlow<GroupDetails?>(null)
    val groupDetails: StateFlow<GroupDetails?> = _groupDetails.asStateFlow()

    private val _isLoadingGroupDetails = MutableStateFlow(false)
    val isLoadingGroupDetails: StateFlow<Boolean> = _isLoadingGroupDetails.asStateFlow()

    private val _selectedPersonProfile = MutableStateFlow<PersonProfile?>(null)
    val selectedPersonProfile: StateFlow<PersonProfile?> = _selectedPersonProfile.asStateFlow()

    private val _isLoadingPersonProfile = MutableStateFlow(false)
    val isLoadingPersonProfile: StateFlow<Boolean> = _isLoadingPersonProfile.asStateFlow()

    private val _matchingGeneralTeacher = MutableStateFlow<PeiGroupEntry?>(null)
    val matchingGeneralTeacher: StateFlow<PeiGroupEntry?> = _matchingGeneralTeacher.asStateFlow()

    private val _pendingGeneralTeacher = MutableStateFlow<PeiGroupEntry?>(null)
    val pendingGeneralTeacher: StateFlow<PeiGroupEntry?> = _pendingGeneralTeacher.asStateFlow()

    fun loadPersonProfile(person: GroupPerson) {
        val cleanName = person.displayName.trim()
        if (person.id.isBlank() && cleanName.isBlank()) return
        viewModelScope.launch {
            _matchingGeneralTeacher.value = null
            val cached = if (person.id.isNotBlank()) {
                repository.getCachedPersonProfile(person.id)
            } else {
                repository.findCachedPersonProfileByName(cleanName)
            }

            val initialProfile = cached ?: PersonProfile(
                id = person.id,
                displayName = cleanName.ifBlank { "Osoba" },
                photoUrl = person.photoUrl
            )
            _selectedPersonProfile.value = initialProfile

            // Sprawdź w tle dopasowanie w Planie Ogólnym prowadzących (WEiI)
            launch {
                val matched = findTeacherInGeneralSchedule(initialProfile.displayName)
                if (matched != null) {
                    _matchingGeneralTeacher.value = matched
                }
            }

            _isLoadingPersonProfile.value = true
            try {
                var current = initialProfile
                if (authPrefs.isLoggedIn) {
                    val target = when {
                        person.id.isNotBlank() -> person
                        cached != null && cached.id.isNotBlank() -> GroupPerson(
                            id = cached.id,
                            displayName = cached.displayName,
                            photoUrl = cached.photoUrl
                        )
                        else -> apiClient.searchPersonByName(cleanName)
                    }
                    if (target != null && target.id.isNotBlank()) {
                        current = apiClient.fetchPersonProfile(target)
                        _selectedPersonProfile.value = current
                    }
                }

                val enriched = PrzBusinessCardFetcher.enrichFromBusinessCard(current)
                _selectedPersonProfile.value = enriched
                if (enriched.id.isNotBlank()) {
                    repository.savePersonProfile(enriched)
                }

                if (_matchingGeneralTeacher.value == null) {
                    val matched = findTeacherInGeneralSchedule(enriched.displayName)
                    if (matched != null) {
                        _matchingGeneralTeacher.value = matched
                    }
                }
            } catch (_: Exception) {
                // Keep cached local profile if network fails
            } finally {
                _isLoadingPersonProfile.value = false
            }
        }
    }

    private suspend fun findTeacherInGeneralSchedule(displayName: String): PeiGroupEntry? {
        val cleanTokens = stripAcademicTitlesForMatch(displayName)
        if (cleanTokens.size < 2) return null
        val sem = PeiGeneralTimetableParser.availableSemesters().firstOrNull() ?: return null
        val idx = runCatching {
            PeiGeneralTimetableParser.fetchIndex(
                context = getApplication(),
                cacheKey = "${sem.code}_teachers",
                url = sem.urlFor(PeiViewType.TEACHERS),
                forceRefresh = false
            )
        }.getOrNull() ?: return null

        return idx.groups.firstOrNull { entry ->
            val entryTokens = stripAcademicTitlesForMatch(entry.groupName)
            cleanTokens.all { t -> entryTokens.any { it.equals(t, ignoreCase = true) } }
        }
    }

    private fun stripAcademicTitlesForMatch(raw: String): List<String> {
        val titles = setOf("prof", "dr", "hab", "inż", "inz", "mgr", "lic", "doc", "lek", "ks", "zw", "nadzw")
        return raw.trim()
            .split(Regex("""[\s,]+"""))
            .map { it.trim().trimEnd('.', ',') }
            .filter { it.isNotBlank() && it.lowercase() !in titles }
    }

    fun openTeacherInGeneralSchedule(entry: PeiGroupEntry) {
        _pendingGeneralTeacher.value = entry
        clearPersonProfile()
    }

    fun consumePendingGeneralTeacher() {
        _pendingGeneralTeacher.value = null
    }

    fun clearPersonProfile() {
        _selectedPersonProfile.value = null
        _matchingGeneralTeacher.value = null
        _isLoadingPersonProfile.value = false
    }

    fun openLecturerProfileByName(lecturerName: String) {
        val cleanName = lecturerName.trim()
        if (cleanName.isBlank()) return
        loadPersonProfile(GroupPerson(id = "", displayName = cleanName))
    }

    fun findGroupForEvent(event: ScheduleEvent): CourseGroupItem? {
        fun normName(s: String): String = s.lowercase()
            .replace(Regex("""\s*[-–]\s*(wykład|ćwiczenia|laboratorium|projekt|seminarium|lektorat).*$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()

        fun sameGroupNum(a: String, b: String): Boolean {
            val ta = a.trim()
            val tb = b.trim()
            if (ta.isBlank() || tb.isBlank()) return true
            if (ta.equals(tb, ignoreCase = true)) return true
            val ia = ta.toIntOrNull()
            val ib = tb.toIntOrNull()
            return ia != null && ib != null && ia == ib
        }

        val sortedGroups = groups.value.sortedByDescending { termSortKey(it.termId) }
        val evNorm = normName(event.courseName)
        val evType = event.classType.trim()

        fun nameMatchesExact(g: CourseGroupItem): Boolean =
            g.courseName.equals(event.courseName, ignoreCase = true) ||
                (evNorm.isNotBlank() && normName(g.courseName) == evNorm)

        fun nameMatchesLoose(g: CourseGroupItem): Boolean {
            val gNorm = normName(g.courseName)
            return nameMatchesExact(g) ||
                (evNorm.length >= 4 && gNorm.length >= 4 && (gNorm.contains(evNorm) || evNorm.contains(gNorm)))
        }

        fun typeMatches(g: CourseGroupItem): Boolean =
            evType.isBlank() || g.classType.isBlank() ||
                g.classType.equals(evType, ignoreCase = true) ||
                g.classType.contains(evType, ignoreCase = true) ||
                evType.contains(g.classType, ignoreCase = true)

        return sortedGroups.firstOrNull { g -> nameMatchesExact(g) && sameGroupNum(g.groupNumber, event.groupNumber) && typeMatches(g) }
            ?: sortedGroups.firstOrNull { g -> nameMatchesLoose(g) && sameGroupNum(g.groupNumber, event.groupNumber) && typeMatches(g) }
            ?: sortedGroups.firstOrNull { g -> nameMatchesExact(g) && sameGroupNum(g.groupNumber, event.groupNumber) }
            ?: sortedGroups.firstOrNull { g -> nameMatchesLoose(g) && sameGroupNum(g.groupNumber, event.groupNumber) }
            ?: sortedGroups.firstOrNull { g -> nameMatchesExact(g) && typeMatches(g) }
    }

    fun notifyGroupNotFound() {
        _statusMessage.value = "Nie znaleziono pasującej grupy na liście — wybierz ją ręcznie lub zsynchronizuj grupy w Konto."
    }

    private val _gradeDistribution = MutableStateFlow<CourseGradeDistribution?>(null)
    val gradeDistribution: StateFlow<CourseGradeDistribution?> = _gradeDistribution.asStateFlow()

    private val _isLoadingGradeDistribution = MutableStateFlow(false)
    val isLoadingGradeDistribution: StateFlow<Boolean> = _isLoadingGradeDistribution.asStateFlow()

    fun loadGradeDistribution(grade: GradeItem) {
        viewModelScope.launch {
            _gradeDistribution.value = CourseGradeDistribution(
                courseId = grade.courseId,
                termId = grade.termId,
                courseName = grade.courseName,
                bars = emptyList()
            )
            if (!authPrefs.isLoggedIn) {
                _gradeDistribution.value = _gradeDistribution.value?.copy(
                    note = "Zaloguj się przez USOS OAuth, aby pobrać rozkład ocen."
                )
                return@launch
            }
            _isLoadingGradeDistribution.value = true
            try {
                _gradeDistribution.value = apiClient.fetchGradeDistribution(grade)
            } finally {
                _isLoadingGradeDistribution.value = false
            }
        }
    }

    fun clearGradeDistribution() {
        _gradeDistribution.value = null
        _isLoadingGradeDistribution.value = false
    }

    fun loadGroupDetails(group: CourseGroupItem) {
        _selectedGroup.value = group
        viewModelScope.launch {
            val localMatches = schedule.value.filter { ev ->
                val sameCourse = ev.courseName.equals(group.courseName, ignoreCase = true) ||
                    (group.courseId.isNotBlank() && ev.courseId == group.courseId)
                val sameGroup = group.groupNumber.isBlank() ||
                    ev.groupNumber.isBlank() ||
                    ev.groupNumber == group.groupNumber
                val sameType = group.classType.isBlank() ||
                    ev.classType.isBlank() ||
                    ev.classType.equals(group.classType, ignoreCase = true)
                sameCourse && sameGroup && sameType
            }.sortedWith(compareBy({ it.dateYmd }, { it.startTime }))

            val baseLecturers = group.lecturers
                .split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }

            val cachedDetails = if (group.courseId.isNotBlank() && group.groupNumber.isNotBlank()) {
                repository.getCachedGroupDetails(group.courseId, group.groupNumber)
            } else null

            _groupDetails.value = if (cachedDetails != null) {
                cachedDetails.copy(
                    lecturers = cachedDetails.lecturers.ifEmpty { baseLecturers },
                    upcomingClasses = cachedDetails.upcomingClasses.ifEmpty { localMatches },
                    note = if (!authPrefs.isLoggedIn) "Kopia lokalna (zaloguj się, aby odświeżyć)." else null
                )
            } else {
                GroupDetails(
                    courseUnitId = group.courseId,
                    groupNumber = group.groupNumber,
                    lecturers = baseLecturers,
                    participants = emptyList(),
                    description = "",
                    upcomingClasses = localMatches,
                    note = if (!authPrefs.isLoggedIn) "Zaloguj się przez USOS OAuth, aby pobrać listę uczestników." else null
                )
            }

            if (!authPrefs.isLoggedIn || group.courseId.isBlank() || group.groupNumber.isBlank()) {
                return@launch
            }

            _isLoadingGroupDetails.value = true
            try {
                val remote = apiClient.fetchGroupDetails(group.courseId, group.groupNumber)
                val mergedClasses = if (remote.upcomingClasses.isNotEmpty()) {
                    remote.upcomingClasses
                } else {
                    localMatches
                }
                val merged = remote.copy(
                    lecturers = remote.lecturers.ifEmpty { baseLecturers },
                    upcomingClasses = mergedClasses
                )
                repository.saveGroupDetails(merged)
                _groupDetails.value = merged
            } catch (e: Exception) {
                _groupDetails.value = _groupDetails.value?.copy(
                    note = if (cachedDetails != null) {
                        "Kopia lokalna (offline): ${e.message}"
                    } else {
                        "Nie udało się pobrać szczegółów z USOS: ${e.message}"
                    }
                )
            } finally {
                _isLoadingGroupDetails.value = false
            }
        }
    }

    fun clearGroupDetails() {
        _selectedGroup.value = null
        _groupDetails.value = null
        _isLoadingGroupDetails.value = false
    }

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
            val cal = runCatching { PrzAcademicCalendarRepository.fetchAndCache(getApplication()) }
                .getOrElse {
                    PrzAcademicCalendarRepository.loadCached(getApplication())
                        ?: PrzAcademicCalendarRepository.getBuiltinFallback()
                }
            val today = LocalDate.now()
            val resolvedWeekType = cal.weekTypeFor(today, currentWeekType, today)
            val events = PeiGeneralTimetableParser.buildSemesterEvents(
                groupName = groupName,
                classes = classes,
                currentWeekType = resolvedWeekType,
                today = today,
                calendar = cal
            )
            repository.importPeiSchedule(events)
            _statusMessage.value = "Zaimportowano ${events.size} zajęć grupy $groupName wg kalendarza PRz (${cal.academicYear}, tydzień: $resolvedWeekType)."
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
                _isUsosLoggedIn.value = true
                _statusMessage.value = "Połączono z USOS PRz! Pobieram dane do kopii lokalnej..."
                syncAllFromUsosInternal(includeSemesterHistory = true)
            } catch (e: Exception) {
                _statusMessage.value = "Błąd autoryzacji OAuth: ${e.message}"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun syncAllFromUsos() {
        lastAutoSyncAtMs = System.currentTimeMillis()
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                syncAllFromUsosInternal(includeSemesterHistory = true)
            } catch (e: Exception) {
                _statusMessage.value = "Synchronizacja nie powiodła się (używam kopii lokalnej): ${e.message}"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private fun runSingleModuleRefresh(moduleName: String, requireUsos: Boolean = true, block: suspend () -> String) {
        if (_isSyncing.value) return
        if (requireUsos && !authPrefs.isLoggedIn) {
            _statusMessage.value = "Zaloguj się przez USOS PRz w zakładce Konto, aby odświeżyć $moduleName."
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                _statusMessage.value = block()
            } catch (e: Exception) {
                _statusMessage.value = "Nie udało się odświeżyć ($moduleName): ${e.message}"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun refreshScheduleOnly() {
        val hasUsos = authPrefs.isLoggedIn
        val hasIcal = authPrefs.icalUrl.isNotBlank()
        if (!hasUsos && !hasIcal) {
            _statusMessage.value = "Zaloguj się przez USOS PRz lub podaj link iCal w zakładce Konto."
            return
        }
        runSingleModuleRefresh("plan zajęć", requireUsos = false) {
            if (hasUsos) {
                val sched = apiClient.fetchSchedule(
                    daysBack = 7,
                    daysForward = 49,
                    includeSemesterHistory = true
                )
                repository.saveSchedule("usos_api", sched)
                "Odświeżono plan zajęć (${sched.events.size} zajęć)."
            } else {
                val events = IcalParser.fetchAndParse(authPrefs.icalUrl)
                repository.saveSchedule("ical", events)
                "Odświeżono plan zajęć z iCal (${events.size} zajęć)."
            }
        }
    }

    fun refreshGroupsOnly() = runSingleModuleRefresh("grupy") {
        val groups = apiClient.fetchGroups()
        repository.saveGroups(groups)
        "Odświeżono grupy (${groups.size})."
    }

    fun refreshGradesOnly() = runSingleModuleRefresh("oceny") {
        val grades = apiClient.fetchGrades()
        repository.saveGrades(grades)
        "Odświeżono oceny (${grades.size})."
    }

    private val _lastTestsSyncStatus = MutableStateFlow<String?>(null)
    val lastTestsSyncStatus: StateFlow<String?> = _lastTestsSyncStatus.asStateFlow()

    fun refreshTestsOnly() = runSingleModuleRefresh("sprawdziany") {
        try {
            val tests = apiClient.fetchTests()
            repository.saveSyncedTests(tests)
            val diag = if (tests.isEmpty()) apiClient.lastTestsDebugInfo else null
            val msg = if (diag != null) {
                "Odświeżono sprawdziany (0).\n$diag"
            } else {
                "Odświeżono sprawdziany (${tests.size})."
            }
            _lastTestsSyncStatus.value = msg
            "Odświeżono sprawdziany (${tests.size})."
        } catch (e: Exception) {
            val err = "Błąd USOS (sprawdziany): ${e.message}"
            _lastTestsSyncStatus.value = err
            throw e
        }
    }

    private var lastAutoSyncAtMs: Long = 0L

    fun autoSyncOnResume() {
        if (_isSyncing.value) return
        val syncCfg = settingsPrefs.syncSettings.value
        if (syncCfg.intervalMinutes <= 0) {
            repository.reloadFromLocalDb()
            return
        }
        val now = System.currentTimeMillis()
        val intervalMs = syncCfg.intervalMinutes * 60_000L
        val info = repository.syncInfo.value
        val lastDbSync = maxOf(
            info.lastScheduleSync,
            info.lastGradesSync,
            info.lastTestsSync,
            info.lastGroupsSync
        )
        val lastSync = maxOf(lastAutoSyncAtMs, lastDbSync)
        if (lastSync > 0L && now - lastSync < intervalMs) {
            repository.reloadFromLocalDb()
            return
        }
        val hasUsos = authPrefs.isLoggedIn
        val hasIcal = authPrefs.icalUrl.isNotBlank()
        if (!hasUsos && !hasIcal) {
            repository.reloadFromLocalDb()
            return
        }
        lastAutoSyncAtMs = now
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

    private suspend fun syncAllFromUsosInternal(includeSemesterHistory: Boolean = false) {
        val syncCfg = settingsPrefs.syncSettings.value
        val errors = mutableListOf<String>()

        runCatching { apiClient.fetchUserProfile() }
            .onSuccess { profile ->
                repository.saveUserProfile(profile.fullName, profile.studentNumber, "Politechnika Rzeszowska")
            }
            .onFailure { e -> errors.add("profil: ${e.message}") }

        var schedCount = 0
        var gradesCount = 0
        var testsCount = 0
        var groupsCount = 0

        if (syncCfg.syncSchedule) {
            runCatching {
                apiClient.fetchSchedule(
                    daysBack = 7,
                    daysForward = 49,
                    includeSemesterHistory = includeSemesterHistory
                )
            }
                .onSuccess { sched ->
                    repository.saveSchedule("usos_api", sched)
                    schedCount = sched.events.size
                }
                .onFailure { e -> errors.add("plan: ${e.message}") }
        }
        if (syncCfg.syncGrades) {
            runCatching { apiClient.fetchGrades() }
                .onSuccess { fetchedGrades ->
                    repository.saveGrades(fetchedGrades)
                    gradesCount = fetchedGrades.size
                }
                .onFailure { e -> errors.add("oceny: ${e.message}") }
        }
        if (syncCfg.syncTests) {
            runCatching { apiClient.fetchTests() }
                .onSuccess { fetchedTests ->
                    repository.saveSyncedTests(fetchedTests)
                    testsCount = fetchedTests.size
                }
                .onFailure { e -> errors.add("sprawdziany: ${e.message}") }
        }
        if (syncCfg.syncGroups) {
            runCatching { apiClient.fetchGroups() }
                .onSuccess { fetchedGroups ->
                    repository.saveGroups(fetchedGroups)
                    groupsCount = fetchedGroups.size
                    val topTerm = fetchedGroups.maxByOrNull { termSortKey(it.termId) }?.termId
                    val activeGroups = fetchedGroups
                        .filter { topTerm == null || it.termId == topTerm }
                        .filter { it.courseId.isNotBlank() && it.groupNumber.isNotBlank() }
                        .distinctBy { it.courseId to it.groupNumber }
                        .take(15)
                    for (g in activeGroups) {
                        runCatching {
                            val details = apiClient.fetchGroupDetails(g.courseId, g.groupNumber)
                            repository.saveGroupDetails(details)
                        }
                    }
                }
                .onFailure { e -> errors.add("grupy: ${e.message}") }
        }

        _statusMessage.value = if (errors.isEmpty()) {
            "Zsynchronizowano z USOS PRz: $schedCount zajęć, $gradesCount ocen, $testsCount sprawdzianów, $groupsCount grup."
        } else {
            "Częściowa synchronizacja ($schedCount zajęć, $gradesCount ocen, $testsCount sprawdzianów, $groupsCount grup). Błędy: ${errors.joinToString(" | ")}"
        }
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
        _isUsosLoggedIn.value = false
        _statusMessage.value = "Wylogowano z konta USOS (kopia lokalna zachowana)."
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            repository.clearAllLocalData()
            _statusMessage.value = "Wyczyszczono lokalną kopię danych."
        }
    }

    fun checkForAppUpdates(manual: Boolean = true) {
        if (_appUpdateState.value is AppUpdateState.Checking ||
            _appUpdateState.value is AppUpdateState.Downloading
        ) return
        viewModelScope.launch {
            if (manual) {
                _appUpdateState.value = AppUpdateState.Checking
            }
            try {
                val release = GitHubAppUpdater.fetchLatestRelease()
                if (GitHubAppUpdater.isNewerVersion(release.tagName, BuildConfig.VERSION_NAME)) {
                    _appUpdateState.value = AppUpdateState.Available(release = release, showDialog = true)
                } else if (manual) {
                    _appUpdateState.value = AppUpdateState.UpToDate(BuildConfig.VERSION_NAME)
                }
            } catch (e: Exception) {
                if (manual) {
                    _appUpdateState.value = AppUpdateState.Error(
                        e.message ?: "Nie udało się sprawdzić aktualizacji"
                    )
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        val current = _appUpdateState.value
        if (current is AppUpdateState.Available && current.showDialog) {
            _appUpdateState.value = current.copy(showDialog = false)
        }
    }

    fun downloadAndInstallUpdate(release: GitHubReleaseInfo) {
        if (_appUpdateState.value is AppUpdateState.Downloading) return
        viewModelScope.launch {
            _appUpdateState.value = AppUpdateState.Downloading(release, 0f)
            try {
                val file = GitHubAppUpdater.downloadApk(
                    context = getApplication(),
                    downloadUrl = release.apkDownloadUrl,
                    expectedSizeBytes = release.apkSizeBytes
                ) { progress ->
                    _appUpdateState.value = AppUpdateState.Downloading(release, progress)
                }
                val launched = GitHubAppUpdater.installApkOrRequestPermission(getApplication(), file)
                _appUpdateState.value = AppUpdateState.ReadyToInstall(
                    release = release,
                    apkFile = file,
                    needsPermission = !launched
                )
            } catch (e: Exception) {
                _appUpdateState.value = AppUpdateState.Error(
                    "Błąd pobierania aktualizacji: ${e.message ?: "nieznany błąd"}"
                )
            }
        }
    }

    fun retryInstallDownloadedUpdate() {
        val current = _appUpdateState.value as? AppUpdateState.ReadyToInstall ?: return
        val launched = GitHubAppUpdater.installApkOrRequestPermission(getApplication(), current.apkFile)
        _appUpdateState.value = current.copy(needsPermission = !launched)
    }
}
