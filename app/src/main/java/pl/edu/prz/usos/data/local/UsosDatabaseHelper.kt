package pl.edu.prz.usos.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import pl.edu.prz.usos.data.model.CourseGroupItem
import pl.edu.prz.usos.data.model.GradeItem
import pl.edu.prz.usos.data.model.GroupDetails
import pl.edu.prz.usos.data.model.GroupPerson
import pl.edu.prz.usos.data.model.PersonProfile
import pl.edu.prz.usos.data.model.ScheduleEvent
import pl.edu.prz.usos.data.model.TestItem

class UsosDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_SCHEDULE (
                id TEXT PRIMARY KEY,
                course_id TEXT NOT NULL,
                course_name TEXT NOT NULL,
                class_type TEXT NOT NULL,
                date_ymd TEXT NOT NULL,
                start_time TEXT NOT NULL,
                end_time TEXT NOT NULL,
                room TEXT NOT NULL,
                building TEXT NOT NULL,
                lecturer TEXT NOT NULL,
                group_number TEXT NOT NULL,
                source TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_schedule_date ON $TABLE_SCHEDULE(date_ymd, start_time)")

        db.execSQL(
            """
            CREATE TABLE $TABLE_GRADES (
                id TEXT PRIMARY KEY,
                course_id TEXT NOT NULL,
                course_name TEXT NOT NULL,
                term_id TEXT NOT NULL,
                term_name TEXT NOT NULL,
                class_type TEXT NOT NULL,
                value_symbol TEXT NOT NULL,
                value_description TEXT NOT NULL,
                ects REAL NOT NULL,
                exam_session INTEGER NOT NULL,
                date_modified TEXT NOT NULL,
                comment TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_TESTS (
                id TEXT PRIMARY KEY,
                node_id TEXT NOT NULL,
                course_id TEXT NOT NULL,
                course_name TEXT NOT NULL,
                title TEXT NOT NULL,
                type TEXT NOT NULL,
                points REAL,
                max_points REAL,
                grade TEXT,
                date_ymd TEXT NOT NULL,
                description TEXT NOT NULL,
                is_completed INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                term_id TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_META (
                meta_key TEXT PRIMARY KEY,
                meta_value TEXT NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_GROUPS (
                id TEXT PRIMARY KEY,
                course_id TEXT NOT NULL,
                course_name TEXT NOT NULL,
                term_id TEXT NOT NULL,
                class_type TEXT NOT NULL,
                group_number TEXT NOT NULL,
                lecturers TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        createCacheTablesV3(db)
    }

    private fun createCacheTablesV3(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_GROUP_DETAILS (
                course_unit_id TEXT NOT NULL,
                group_number TEXT NOT NULL,
                description TEXT NOT NULL,
                lecturers_json TEXT NOT NULL,
                participants_json TEXT NOT NULL,
                lecturer_profiles_json TEXT NOT NULL,
                participant_profiles_json TEXT NOT NULL,
                upcoming_classes_json TEXT NOT NULL,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (course_unit_id, group_number)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_PERSON_PROFILES (
                id TEXT PRIMARY KEY,
                display_name TEXT NOT NULL,
                photo_url TEXT,
                email TEXT,
                programmes_json TEXT NOT NULL,
                student_status TEXT,
                staff_status TEXT,
                office_hours TEXT,
                room TEXT,
                homepage_url TEXT,
                phone TEXT,
                position TEXT,
                department TEXT,
                bio TEXT,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_GROUPS (
                    id TEXT PRIMARY KEY,
                    course_id TEXT NOT NULL,
                    course_name TEXT NOT NULL,
                    term_id TEXT NOT NULL,
                    class_type TEXT NOT NULL,
                    group_number TEXT NOT NULL,
                    lecturers TEXT NOT NULL,
                    updated_at INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
        if (oldVersion < 3) {
            createCacheTablesV3(db)
        }
        if (oldVersion < 4) {
            listOf("phone TEXT", "position TEXT", "department TEXT", "bio TEXT").forEach { colDef ->
                runCatching { db.execSQL("ALTER TABLE $TABLE_PERSON_PROFILES ADD COLUMN $colDef") }
            }
        }
        if (oldVersion < 5) {
            runCatching { db.execSQL("ALTER TABLE $TABLE_TESTS ADD COLUMN term_id TEXT NOT NULL DEFAULT ''") }
        }
    }

    fun getScheduleForDate(dateYmd: String): List<ScheduleEvent> {
        val result = mutableListOf<ScheduleEvent>()
        val db = readableDatabase
        db.query(
            TABLE_SCHEDULE,
            null,
            "date_ymd = ?",
            arrayOf(dateYmd),
            null,
            null,
            "start_time ASC, course_name ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    ScheduleEvent(
                        id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                        courseId = cursor.getString(cursor.getColumnIndexOrThrow("course_id")),
                        courseName = cursor.getString(cursor.getColumnIndexOrThrow("course_name")),
                        classType = cursor.getString(cursor.getColumnIndexOrThrow("class_type")),
                        dateYmd = cursor.getString(cursor.getColumnIndexOrThrow("date_ymd")),
                        startTime = cursor.getString(cursor.getColumnIndexOrThrow("start_time")),
                        endTime = cursor.getString(cursor.getColumnIndexOrThrow("end_time")),
                        room = cursor.getString(cursor.getColumnIndexOrThrow("room")),
                        building = cursor.getString(cursor.getColumnIndexOrThrow("building")),
                        lecturer = cursor.getString(cursor.getColumnIndexOrThrow("lecturer")),
                        groupNumber = cursor.getString(cursor.getColumnIndexOrThrow("group_number")),
                        source = cursor.getString(cursor.getColumnIndexOrThrow("source")),
                        updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow("updated_at"))
                    )
                )
            }
        }
        return result
    }

    fun getAllSchedule(): List<ScheduleEvent> {
        val result = mutableListOf<ScheduleEvent>()
        val db = readableDatabase
        db.query(
            TABLE_SCHEDULE,
            null,
            null,
            null,
            null,
            null,
            "date_ymd ASC, start_time ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    ScheduleEvent(
                        id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                        courseId = cursor.getString(cursor.getColumnIndexOrThrow("course_id")),
                        courseName = cursor.getString(cursor.getColumnIndexOrThrow("course_name")),
                        classType = cursor.getString(cursor.getColumnIndexOrThrow("class_type")),
                        dateYmd = cursor.getString(cursor.getColumnIndexOrThrow("date_ymd")),
                        startTime = cursor.getString(cursor.getColumnIndexOrThrow("start_time")),
                        endTime = cursor.getString(cursor.getColumnIndexOrThrow("end_time")),
                        room = cursor.getString(cursor.getColumnIndexOrThrow("room")),
                        building = cursor.getString(cursor.getColumnIndexOrThrow("building")),
                        lecturer = cursor.getString(cursor.getColumnIndexOrThrow("lecturer")),
                        groupNumber = cursor.getString(cursor.getColumnIndexOrThrow("group_number")),
                        source = cursor.getString(cursor.getColumnIndexOrThrow("source")),
                        updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow("updated_at"))
                    )
                )
            }
        }
        return result
    }

    fun replaceScheduleBySource(source: String, events: List<ScheduleEvent>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_SCHEDULE, "source = ?", arrayOf(source))
            for (event in events) {
                db.insertWithOnConflict(
                    TABLE_SCHEDULE,
                    null,
                    event.toContentValues(),
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun replaceScheduleBySourceInRange(
        source: String,
        startDate: String,
        endDateExclusive: String,
        events: List<ScheduleEvent>
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(
                TABLE_SCHEDULE,
                "source = ? AND date_ymd >= ? AND date_ymd < ?",
                arrayOf(source, startDate, endDateExclusive)
            )
            for (event in events) {
                db.insertWithOnConflict(
                    TABLE_SCHEDULE,
                    null,
                    event.toContentValues(),
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun upsertScheduleEvent(event: ScheduleEvent) {
        writableDatabase.insertWithOnConflict(
            TABLE_SCHEDULE,
            null,
            event.toContentValues(),
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun deleteScheduleEvent(id: String) {
        writableDatabase.delete(TABLE_SCHEDULE, "id = ?", arrayOf(id))
    }

    fun getAllGrades(): List<GradeItem> {
        val result = mutableListOf<GradeItem>()
        readableDatabase.query(
            TABLE_GRADES,
            null,
            null,
            null,
            null,
            null,
            "term_id DESC, course_name ASC, exam_session ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    GradeItem(
                        id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                        courseId = cursor.getString(cursor.getColumnIndexOrThrow("course_id")),
                        courseName = cursor.getString(cursor.getColumnIndexOrThrow("course_name")),
                        termId = cursor.getString(cursor.getColumnIndexOrThrow("term_id")),
                        termName = cursor.getString(cursor.getColumnIndexOrThrow("term_name")),
                        classType = cursor.getString(cursor.getColumnIndexOrThrow("class_type")),
                        valueSymbol = cursor.getString(cursor.getColumnIndexOrThrow("value_symbol")),
                        valueDescription = cursor.getString(cursor.getColumnIndexOrThrow("value_description")),
                        ects = cursor.getDouble(cursor.getColumnIndexOrThrow("ects")),
                        examSession = cursor.getInt(cursor.getColumnIndexOrThrow("exam_session")),
                        dateModified = cursor.getString(cursor.getColumnIndexOrThrow("date_modified")),
                        comment = cursor.getString(cursor.getColumnIndexOrThrow("comment")),
                        updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow("updated_at"))
                    )
                )
            }
        }
        return result
    }

    fun replaceAllGrades(grades: List<GradeItem>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_GRADES, null, null)
            for (grade in grades) {
                db.insertWithOnConflict(
                    TABLE_GRADES,
                    null,
                    grade.toContentValues(),
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getAllTests(): List<TestItem> {
        val result = mutableListOf<TestItem>()
        readableDatabase.query(
            TABLE_TESTS,
            null,
            null,
            null,
            null,
            null,
            "is_completed ASC, date_ymd ASC, course_name ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val pointsIdx = cursor.getColumnIndexOrThrow("points")
                val maxPointsIdx = cursor.getColumnIndexOrThrow("max_points")
                val gradeIdx = cursor.getColumnIndexOrThrow("grade")
                val termIdx = cursor.getColumnIndex("term_id")
                result.add(
                    TestItem(
                        id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                        nodeId = cursor.getString(cursor.getColumnIndexOrThrow("node_id")),
                        courseId = cursor.getString(cursor.getColumnIndexOrThrow("course_id")),
                        courseName = cursor.getString(cursor.getColumnIndexOrThrow("course_name")),
                        title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
                        type = cursor.getString(cursor.getColumnIndexOrThrow("type")),
                        points = if (cursor.isNull(pointsIdx)) null else cursor.getDouble(pointsIdx),
                        maxPoints = if (cursor.isNull(maxPointsIdx)) null else cursor.getDouble(maxPointsIdx),
                        grade = if (cursor.isNull(gradeIdx)) null else cursor.getString(gradeIdx),
                        dateYmd = cursor.getString(cursor.getColumnIndexOrThrow("date_ymd")),
                        description = cursor.getString(cursor.getColumnIndexOrThrow("description")),
                        isCompleted = cursor.getInt(cursor.getColumnIndexOrThrow("is_completed")) != 0,
                        updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow("updated_at")),
                        termId = if (termIdx >= 0 && !cursor.isNull(termIdx)) cursor.getString(termIdx) else ""
                    )
                )
            }
        }
        return result
    }

    fun replaceSyncedTests(tests: List<TestItem>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_TESTS, "node_id != 'manual'", null)
            for (test in tests) {
                db.insertWithOnConflict(
                    TABLE_TESTS,
                    null,
                    test.toContentValues(),
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun upsertTest(test: TestItem) {
        writableDatabase.insertWithOnConflict(
            TABLE_TESTS,
            null,
            test.toContentValues(),
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun deleteTest(id: String) {
        writableDatabase.delete(TABLE_TESTS, "id = ?", arrayOf(id))
    }

    fun setMeta(key: String, value: String) {
        val cv = ContentValues().apply {
            put("meta_key", key)
            put("meta_value", value)
        }
        writableDatabase.insertWithOnConflict(TABLE_META, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getMeta(key: String, default: String = ""): String {
        readableDatabase.query(
            TABLE_META,
            arrayOf("meta_value"),
            "meta_key = ?",
            arrayOf(key),
            null,
            null,
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getString(0)
            }
        }
        return default
    }

    fun getAllGroups(): List<CourseGroupItem> {
        val result = mutableListOf<CourseGroupItem>()
        readableDatabase.query(
            TABLE_GROUPS,
            null,
            null,
            null,
            null,
            null,
            "term_id DESC, course_name ASC, class_type ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    CourseGroupItem(
                        id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                        courseId = cursor.getString(cursor.getColumnIndexOrThrow("course_id")),
                        courseName = cursor.getString(cursor.getColumnIndexOrThrow("course_name")),
                        termId = cursor.getString(cursor.getColumnIndexOrThrow("term_id")),
                        classType = cursor.getString(cursor.getColumnIndexOrThrow("class_type")),
                        groupNumber = cursor.getString(cursor.getColumnIndexOrThrow("group_number")),
                        lecturers = cursor.getString(cursor.getColumnIndexOrThrow("lecturers")),
                        updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow("updated_at"))
                    )
                )
            }
        }
        return result
    }

    fun replaceAllGroups(groups: List<CourseGroupItem>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_GROUPS, null, null)
            for (g in groups) {
                db.insertWithOnConflict(
                    TABLE_GROUPS,
                    null,
                    ContentValues().apply {
                        put("id", g.id)
                        put("course_id", g.courseId)
                        put("course_name", g.courseName)
                        put("term_id", g.termId)
                        put("class_type", g.classType)
                        put("group_number", g.groupNumber)
                        put("lecturers", g.lecturers)
                        put("updated_at", g.updatedAt)
                    },
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun upsertGroupDetails(details: GroupDetails) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("course_unit_id", details.courseUnitId)
            put("group_number", details.groupNumber)
            put("description", details.description)
            put("lecturers_json", JSONArray(details.lecturers).toString())
            put("participants_json", JSONArray(details.participants).toString())
            put("lecturer_profiles_json", encodeGroupPersons(details.lecturerProfiles))
            put("participant_profiles_json", encodeGroupPersons(details.participantProfiles))
            put("upcoming_classes_json", encodeScheduleEvents(details.upcomingClasses))
            put("updated_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict(TABLE_GROUP_DETAILS, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getGroupDetails(courseUnitId: String, groupNumber: String): GroupDetails? {
        val db = readableDatabase
        db.query(
            TABLE_GROUP_DETAILS,
            null,
            "course_unit_id = ? AND group_number = ?",
            arrayOf(courseUnitId, groupNumber),
            null,
            null,
            null
        ).use { c ->
            if (!c.moveToFirst()) return null
            return GroupDetails(
                courseUnitId = c.getString(c.getColumnIndexOrThrow("course_unit_id")),
                groupNumber = c.getString(c.getColumnIndexOrThrow("group_number")),
                description = c.getString(c.getColumnIndexOrThrow("description")),
                lecturers = decodeStringList(c.getString(c.getColumnIndexOrThrow("lecturers_json"))),
                participants = decodeStringList(c.getString(c.getColumnIndexOrThrow("participants_json"))),
                lecturerProfiles = decodeGroupPersons(c.getString(c.getColumnIndexOrThrow("lecturer_profiles_json"))),
                participantProfiles = decodeGroupPersons(c.getString(c.getColumnIndexOrThrow("participant_profiles_json"))),
                upcomingClasses = decodeScheduleEvents(c.getString(c.getColumnIndexOrThrow("upcoming_classes_json")))
            )
        }
    }

    fun upsertPersonProfile(profile: PersonProfile) {
        if (profile.id.isBlank()) return
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("id", profile.id)
            put("display_name", profile.displayName)
            put("photo_url", profile.photoUrl)
            put("email", profile.email)
            put("programmes_json", JSONArray(profile.programmes).toString())
            put("student_status", profile.studentStatus)
            put("staff_status", profile.staffStatus)
            put("office_hours", profile.officeHours)
            put("room", profile.room)
            put("homepage_url", profile.homepageUrl)
            put("phone", profile.phone)
            put("position", profile.position)
            put("department", profile.department)
            put("bio", profile.bio)
            put("updated_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict(TABLE_PERSON_PROFILES, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getPersonProfile(id: String): PersonProfile? {
        if (id.isBlank()) return null
        readableDatabase.query(
            TABLE_PERSON_PROFILES,
            null,
            "id = ?",
            arrayOf(id),
            null,
            null,
            null
        ).use { c ->
            if (!c.moveToFirst()) return null
            return cursorToPersonProfile(c)
        }
    }

    fun getAllPersonProfiles(): List<PersonProfile> {
        val result = mutableListOf<PersonProfile>()
        readableDatabase.query(
            TABLE_PERSON_PROFILES,
            null,
            null,
            null,
            null,
            null,
            "display_name ASC"
        ).use { c ->
            while (c.moveToNext()) {
                result.add(cursorToPersonProfile(c))
            }
        }
        return result
    }

    private fun cursorToPersonProfile(c: android.database.Cursor): PersonProfile = PersonProfile(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        displayName = c.getString(c.getColumnIndexOrThrow("display_name")),
        photoUrl = c.getString(c.getColumnIndexOrThrow("photo_url")),
        email = c.getString(c.getColumnIndexOrThrow("email")),
        programmes = decodeStringList(c.getString(c.getColumnIndexOrThrow("programmes_json"))),
        studentStatus = c.getString(c.getColumnIndexOrThrow("student_status")),
        staffStatus = c.getString(c.getColumnIndexOrThrow("staff_status")),
        officeHours = c.getString(c.getColumnIndexOrThrow("office_hours")),
        room = c.getString(c.getColumnIndexOrThrow("room")),
        homepageUrl = c.getString(c.getColumnIndexOrThrow("homepage_url")),
        phone = c.getColumnIndex("phone").takeIf { it >= 0 }?.let { c.getString(it) },
        position = c.getColumnIndex("position").takeIf { it >= 0 }?.let { c.getString(it) },
        department = c.getColumnIndex("department").takeIf { it >= 0 }?.let { c.getString(it) },
        bio = c.getColumnIndex("bio").takeIf { it >= 0 }?.let { c.getString(it) }
    )

    private fun encodeGroupPersons(list: List<GroupPerson>): String {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("displayName", p.displayName)
                    if (p.photoUrl != null) put("photoUrl", p.photoUrl)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeGroupPersons(raw: String): List<GroupPerson> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    GroupPerson(
                        id = obj.optString("id", ""),
                        displayName = obj.optString("displayName", ""),
                        photoUrl = obj.optString("photoUrl", "").takeIf { it.isNotBlank() && it != "null" }
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun encodeScheduleEvents(list: List<ScheduleEvent>): String {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject().apply {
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
                }
            )
        }
        return arr.toString()
    }

    private fun decodeScheduleEvents(raw: String): List<ScheduleEvent> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    ScheduleEvent(
                        id = obj.optString("id", ""),
                        courseId = obj.optString("courseId", ""),
                        courseName = obj.optString("courseName", ""),
                        classType = obj.optString("classType", ""),
                        dateYmd = obj.optString("dateYmd", ""),
                        startTime = obj.optString("startTime", ""),
                        endTime = obj.optString("endTime", ""),
                        room = obj.optString("room", ""),
                        building = obj.optString("building", ""),
                        lecturer = obj.optString("lecturer", ""),
                        groupNumber = obj.optString("groupNumber", ""),
                        source = obj.optString("source", "usos_api"),
                        updatedAt = obj.optLong("updatedAt", 0L)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun decodeStringList(raw: String): List<String> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "")
                if (s.isNotBlank()) add(s)
            }
        }
    }.getOrDefault(emptyList())

    fun clearAll() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_SCHEDULE, null, null)
            db.delete(TABLE_GRADES, null, null)
            db.delete(TABLE_TESTS, null, null)
            db.delete(TABLE_GROUPS, null, null)
            db.delete(TABLE_GROUP_DETAILS, null, null)
            db.delete(TABLE_PERSON_PROFILES, null, null)
            db.delete(TABLE_META, null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun ScheduleEvent.toContentValues() = ContentValues().apply {
        put("id", id)
        put("course_id", courseId)
        put("course_name", courseName)
        put("class_type", classType)
        put("date_ymd", dateYmd)
        put("start_time", startTime)
        put("end_time", endTime)
        put("room", room)
        put("building", building)
        put("lecturer", lecturer)
        put("group_number", groupNumber)
        put("source", source)
        put("updated_at", updatedAt)
    }

    private fun GradeItem.toContentValues() = ContentValues().apply {
        put("id", id)
        put("course_id", courseId)
        put("course_name", courseName)
        put("term_id", termId)
        put("term_name", termName)
        put("class_type", classType)
        put("value_symbol", valueSymbol)
        put("value_description", valueDescription)
        put("ects", ects)
        put("exam_session", examSession)
        put("date_modified", dateModified)
        put("comment", comment)
        put("updated_at", updatedAt)
    }

    private fun TestItem.toContentValues() = ContentValues().apply {
        put("id", id)
        put("node_id", nodeId)
        put("course_id", courseId)
        put("course_name", courseName)
        put("title", title)
        put("type", type)
        if (points != null) put("points", points) else putNull("points")
        if (maxPoints != null) put("max_points", maxPoints) else putNull("max_points")
        if (grade != null) put("grade", grade) else putNull("grade")
        put("date_ymd", dateYmd)
        put("description", description)
        put("is_completed", if (isCompleted) 1 else 0)
        put("updated_at", updatedAt)
        put("term_id", termId)
    }

    companion object {
        private const val DATABASE_NAME = "usos_prz_local.db"
        private const val DATABASE_VERSION = 5

        const val TABLE_SCHEDULE = "schedule_events"
        const val TABLE_GRADES = "grades"
        const val TABLE_TESTS = "tests"
        const val TABLE_GROUPS = "course_groups"
        const val TABLE_GROUP_DETAILS = "group_details"
        const val TABLE_PERSON_PROFILES = "person_profiles"
        const val TABLE_META = "sync_meta"
    }
}
