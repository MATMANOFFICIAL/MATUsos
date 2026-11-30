package pl.edu.prz.usos.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import pl.edu.prz.usos.data.model.CourseGroupItem
import pl.edu.prz.usos.data.model.GradeItem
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
                updated_at INTEGER NOT NULL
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
                        updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow("updated_at"))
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

    fun clearAll() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_SCHEDULE, null, null)
            db.delete(TABLE_GRADES, null, null)
            db.delete(TABLE_TESTS, null, null)
            db.delete(TABLE_GROUPS, null, null)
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
    }

    companion object {
        private const val DATABASE_NAME = "usos_prz_local.db"
        private const val DATABASE_VERSION = 2

        const val TABLE_SCHEDULE = "schedule_events"
        const val TABLE_GRADES = "grades"
        const val TABLE_TESTS = "tests"
        const val TABLE_GROUPS = "course_groups"
        const val TABLE_META = "sync_meta"
    }
}
