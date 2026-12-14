package pl.edu.prz.usos.data.local

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pl.edu.prz.usos.data.model.CourseGroupItem
import pl.edu.prz.usos.data.model.GradeItem
import pl.edu.prz.usos.data.model.GroupDetails
import pl.edu.prz.usos.data.model.GroupPerson
import pl.edu.prz.usos.data.model.PersonProfile
import pl.edu.prz.usos.data.model.ScheduleEvent
import pl.edu.prz.usos.data.model.SyncInfo
import pl.edu.prz.usos.data.model.TestItem
import pl.edu.prz.usos.data.remote.ScheduleFetchResult
import pl.edu.prz.usos.wear.WearSyncBridge
import pl.edu.prz.usos.widget.ScheduleWidgetProvider
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

class UsosRepository(private val context: Context) {

    private val db = UsosDatabaseHelper(context)

    private val _schedule = MutableStateFlow<List<ScheduleEvent>>(emptyList())
    val schedule: StateFlow<List<ScheduleEvent>> = _schedule.asStateFlow()

    private val _grades = MutableStateFlow<List<GradeItem>>(emptyList())
    val grades: StateFlow<List<GradeItem>> = _grades.asStateFlow()

    private val _tests = MutableStateFlow<List<TestItem>>(emptyList())
    val tests: StateFlow<List<TestItem>> = _tests.asStateFlow()

    private val _groups = MutableStateFlow<List<CourseGroupItem>>(emptyList())
    val groups: StateFlow<List<CourseGroupItem>> = _groups.asStateFlow()

    private val _syncInfo = MutableStateFlow(SyncInfo())
    val syncInfo: StateFlow<SyncInfo> = _syncInfo.asStateFlow()

    init {
        reloadFromLocalDb()
    }

    fun reloadFromLocalDb() {
        _schedule.value = db.getAllSchedule()
        _grades.value = db.getAllGrades()
        _tests.value = db.getAllTests()
        _groups.value = db.getAllGroups()
        _syncInfo.value = SyncInfo(
            lastScheduleSync = db.getMeta("last_schedule_sync", "0").toLongOrNull() ?: 0L,
            lastGradesSync = db.getMeta("last_grades_sync", "0").toLongOrNull() ?: 0L,
            lastTestsSync = db.getMeta("last_tests_sync", "0").toLongOrNull() ?: 0L,
            lastGroupsSync = db.getMeta("last_groups_sync", "0").toLongOrNull() ?: 0L,
            studentName = db.getMeta("student_name", ""),
            studentIndex = db.getMeta("student_index", ""),
            faculty = db.getMeta("faculty", "Politechnika Rzeszowska")
        )
    }

    private val externalScheduleSources = listOf("demo", "pei_import", "ical", "usos_api")

    private suspend fun replaceExternalSchedule(
        source: String,
        events: List<ScheduleEvent>,
        replaceEvents: (List<ScheduleEvent>) -> Unit
    ) = withContext(Dispatchers.IO) {
        val deduplicated = events.distinctBy {
            listOf(it.dateYmd, it.startTime, it.endTime, it.courseName, it.classType)
        }
        for (otherSource in externalScheduleSources) {
            if (otherSource != source) {
                db.replaceScheduleBySource(otherSource, emptyList())
            }
        }
        replaceEvents(deduplicated)
        db.setMeta("last_schedule_sync", System.currentTimeMillis().toString())
        reloadFromLocalDb()
        ScheduleWidgetProvider.refreshAllWidgets(context)
        WearSyncBridge.pushAllToWatch(context)
    }

    suspend fun saveSchedule(source: String, events: List<ScheduleEvent>) {
        replaceExternalSchedule(source, events) { db.replaceScheduleBySource(source, it) }
    }

    suspend fun saveSchedule(source: String, result: ScheduleFetchResult) {
        replaceExternalSchedule(source, result.events) { events ->
            db.replaceScheduleBySourceInRange(
                source,
                result.startDate.toString(),
                result.endDateExclusive.toString(),
                events
            )
        }
    }

    suspend fun upsertScheduleEvent(event: ScheduleEvent) = withContext(Dispatchers.IO) {
        db.upsertScheduleEvent(event)
        reloadFromLocalDb()
        ScheduleWidgetProvider.refreshAllWidgets(context)
        WearSyncBridge.pushAllToWatch(context)
    }

    suspend fun deleteScheduleEvent(id: String) = withContext(Dispatchers.IO) {
        db.deleteScheduleEvent(id)
        reloadFromLocalDb()
        ScheduleWidgetProvider.refreshAllWidgets(context)
        WearSyncBridge.pushAllToWatch(context)
    }

    suspend fun saveGrades(items: List<GradeItem>) = withContext(Dispatchers.IO) {
        db.replaceAllGrades(items)
        db.setMeta("last_grades_sync", System.currentTimeMillis().toString())
        reloadFromLocalDb()
        WearSyncBridge.pushAllToWatch(context)
    }

    suspend fun saveSyncedTests(items: List<TestItem>) = withContext(Dispatchers.IO) {
        db.replaceSyncedTests(items)
        db.setMeta("last_tests_sync", System.currentTimeMillis().toString())
        reloadFromLocalDb()
    }

    suspend fun saveGroups(items: List<CourseGroupItem>) = withContext(Dispatchers.IO) {
        db.replaceAllGroups(items)
        db.setMeta("last_groups_sync", System.currentTimeMillis().toString())
        reloadFromLocalDb()
    }

    suspend fun getCachedGroupDetails(courseUnitId: String, groupNumber: String): GroupDetails? =
        withContext(Dispatchers.IO) {
            db.getGroupDetails(courseUnitId, groupNumber)
        }

    suspend fun saveGroupDetails(details: GroupDetails) = withContext(Dispatchers.IO) {
        db.upsertGroupDetails(details)
        (details.lecturerProfiles + details.participantProfiles).forEach { person ->
            if (person.id.isNotBlank() && db.getPersonProfile(person.id) == null) {
                db.upsertPersonProfile(
                    PersonProfile(
                        id = person.id,
                        displayName = person.displayName,
                        photoUrl = person.photoUrl
                    )
                )
            }
        }
    }

    suspend fun getCachedPersonProfile(id: String): PersonProfile? = withContext(Dispatchers.IO) {
        db.getPersonProfile(id)
    }

    suspend fun findCachedPersonProfileByName(rawName: String): PersonProfile? = withContext(Dispatchers.IO) {
        val targetTokens = stripAcademicTitles(rawName)
        if (targetTokens.isEmpty()) return@withContext null
        val all = db.getAllPersonProfiles()
        all.firstOrNull { profile ->
            val pTokens = stripAcademicTitles(profile.displayName)
            pTokens == targetTokens ||
                (targetTokens.size >= 2 && targetTokens.all { t -> pTokens.any { it.equals(t, ignoreCase = true) } })
        }
    }

    suspend fun savePersonProfile(profile: PersonProfile) = withContext(Dispatchers.IO) {
        db.upsertPersonProfile(profile)
    }

    suspend fun getAllCachedPersons(): List<PersonProfile> = withContext(Dispatchers.IO) {
        db.getAllPersonProfiles()
    }

    private fun stripAcademicTitles(raw: String): List<String> {
        val titles = setOf("prof", "dr", "hab", "inż", "inz", "mgr", "lic", "doc", "lek", "ks", "mgr.")
        return raw.trim()
            .split(Regex("""\s+"""))
            .map { it.trim().trimEnd('.', ',') }
            .filter { it.isNotBlank() && it.lowercase() !in titles }
    }

    fun getLocalScheduleSnapshot(): List<ScheduleEvent> = db.getAllSchedule()
    fun getLocalGradesSnapshot(): List<GradeItem> = db.getAllGrades()
    fun getLocalTestsSnapshot(): List<TestItem> = db.getAllTests()

    suspend fun upsertTest(test: TestItem) = withContext(Dispatchers.IO) {
        db.upsertTest(test)
        reloadFromLocalDb()
    }

    suspend fun deleteTest(id: String) = withContext(Dispatchers.IO) {
        db.deleteTest(id)
        reloadFromLocalDb()
    }

    suspend fun saveUserProfile(name: String, index: String, faculty: String) = withContext(Dispatchers.IO) {
        db.setMeta("student_name", name)
        db.setMeta("student_index", index)
        db.setMeta("faculty", faculty)
        reloadFromLocalDb()
    }

    suspend fun clearAllLocalData() = withContext(Dispatchers.IO) {
        db.clearAll()
        reloadFromLocalDb()
        ScheduleWidgetProvider.refreshAllWidgets(context)
    }

    suspend fun importPeiSchedule(events: List<ScheduleEvent>) {
        replaceExternalSchedule("pei_import", events) {
            db.replaceScheduleBySource("pei_import", it)
        }
    }

    fun exportJsonBackup(): String {
        val root = JSONObject()
        root.put("exported_at", System.currentTimeMillis())

        val schedArr = JSONArray()
        for (e in db.getAllSchedule()) {
            schedArr.put(JSONObject().apply {
                put("id", e.id)
                put("courseId", e.courseId)
                put("courseName", e.courseName)
                put("classType", e.classType)
                put("dateYmd", e.dateYmd)
                put("startTime", e.startTime)
                put("endTime", e.endTime)
                put("room", e.room)
                put("building", e.building)
                put("lecturer", e.lecturer)
                put("groupNumber", e.groupNumber)
                put("source", e.source)
                put("updatedAt", e.updatedAt)
            })
        }
        root.put("schedule", schedArr)

        val gradesArr = JSONArray()
        for (g in db.getAllGrades()) {
            gradesArr.put(JSONObject().apply {
                put("id", g.id)
                put("courseId", g.courseId)
                put("courseName", g.courseName)
                put("termId", g.termId)
                put("termName", g.termName)
                put("classType", g.classType)
                put("valueSymbol", g.valueSymbol)
                put("valueDescription", g.valueDescription)
                put("ects", g.ects)
                put("examSession", g.examSession)
                put("dateModified", g.dateModified)
                put("comment", g.comment)
                put("updatedAt", g.updatedAt)
            })
        }
        root.put("grades", gradesArr)

        val testsArr = JSONArray()
        for (t in db.getAllTests()) {
            testsArr.put(JSONObject().apply {
                put("id", t.id)
                put("nodeId", t.nodeId)
                put("courseId", t.courseId)
                put("courseName", t.courseName)
                put("title", t.title)
                put("type", t.type)
                put("points", t.points ?: JSONObject.NULL)
                put("maxPoints", t.maxPoints ?: JSONObject.NULL)
                put("grade", t.grade ?: JSONObject.NULL)
                put("dateYmd", t.dateYmd)
                put("description", t.description)
                put("isCompleted", t.isCompleted)
                put("updatedAt", t.updatedAt)
            })
        }
        root.put("tests", testsArr)

        return root.toString(2)
    }

    companion object {
        fun newManualScheduleEvent(
            dateYmd: String,
            startTime: String,
            endTime: String,
            courseName: String,
            classType: String,
            room: String,
            building: String,
            lecturer: String
        ) = ScheduleEvent(
            id = "manual_${UUID.randomUUID()}",
            courseId = "MANUAL",
            courseName = courseName,
            classType = classType,
            dateYmd = dateYmd,
            startTime = startTime,
            endTime = endTime,
            room = room,
            building = building,
            lecturer = lecturer,
            groupNumber = "",
            source = "manual",
            updatedAt = System.currentTimeMillis()
        )
    }
}
