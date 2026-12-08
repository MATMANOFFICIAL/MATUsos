package pl.edu.prz.usos.data.model

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class ScheduleEvent(
    val id: String,
    val courseId: String,
    val courseName: String,
    val classType: String,
    val dateYmd: String,
    val startTime: String,
    val endTime: String,
    val room: String,
    val building: String,
    val lecturer: String,
    val groupNumber: String,
    val source: String,
    val updatedAt: Long
) {
    fun isOngoingNow(): Boolean {
        return try {
            val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            if (dateYmd != today) return false
            val now = LocalTime.now()
            val formatter = DateTimeFormatter.ofPattern("[H:mm][HH:mm]")
            val start = LocalTime.parse(startTime, formatter)
            val end = LocalTime.parse(endTime, formatter)
            !now.isBefore(start) && now.isBefore(end)
        } catch (_: Throwable) {
            false
        }
    }
}

data class GradeItem(
    val id: String,
    val courseId: String,
    val courseName: String,
    val termId: String,
    val termName: String,
    val classType: String,
    val valueSymbol: String,
    val valueDescription: String,
    val ects: Double,
    val examSession: Int,
    val dateModified: String,
    val comment: String,
    val updatedAt: Long
)

data class GradeDistributionBar(
    val symbol: String,
    val percentage: Double
)

data class CourseGradeDistribution(
    val courseId: String,
    val termId: String,
    val courseName: String,
    val bars: List<GradeDistributionBar>,
    val note: String? = null
)

data class TestItem(
    val id: String,
    val nodeId: String,
    val courseId: String,
    val courseName: String,
    val title: String,
    val type: String,
    val points: Double?,
    val maxPoints: Double?,
    val grade: String?,
    val dateYmd: String,
    val description: String,
    val isCompleted: Boolean,
    val updatedAt: Long,
    val termId: String = ""
)

data class CourseGroupItem(
    val id: String,
    val courseId: String,
    val courseName: String,
    val termId: String,
    val classType: String,
    val groupNumber: String,
    val lecturers: String,
    val updatedAt: Long
)

data class GroupPerson(
    val id: String,
    val displayName: String,
    val photoUrl: String? = null
)

data class PersonProfile(
    val id: String,
    val displayName: String,
    val photoUrl: String? = null,
    val email: String? = null,
    val programmes: List<String> = emptyList(),
    val studentStatus: String? = null,
    val staffStatus: String? = null,
    val officeHours: String? = null,
    val room: String? = null,
    val homepageUrl: String? = null,
    val phone: String? = null,
    val position: String? = null,
    val department: String? = null,
    val bio: String? = null
)

data class GroupDetails(
    val courseUnitId: String,
    val groupNumber: String,
    val lecturers: List<String>,
    val participants: List<String>,
    val description: String,
    val upcomingClasses: List<ScheduleEvent>,
    val note: String? = null,
    val lecturerProfiles: List<GroupPerson> = emptyList(),
    val participantProfiles: List<GroupPerson> = emptyList()
)

data class BuildingSummary(
    val id: String,
    val name: String,
    val profileUrl: String? = null
)

data class RoomSummary(
    val id: String,
    val number: String
)

data class BuildingDetails(
    val id: String,
    val name: String,
    val campusName: String? = null,
    val postalAddress: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val profileUrl: String? = null,
    val rooms: List<RoomSummary> = emptyList()
)

data class RoomScheduleEntry(
    val dateYmd: String,
    val startTime: String,
    val endTime: String,
    val courseName: String,
    val classType: String,
    val groupNumber: String
)

data class RoomDetails(
    val id: String,
    val number: String,
    val buildingName: String? = null,
    val typeLabel: String? = null,
    val attributes: List<Pair<String, String>> = emptyList(),
    val schedule: List<RoomScheduleEntry> = emptyList(),
    val webUrl: String,
    val scheduleNote: String? = null
)

fun termSortKey(termId: String): Int {
    val yearMatch = Regex("""(\d{4})""").find(termId)
    val year = yearMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    val upper = termId.uppercase()
    val season = when {
        upper.endsWith("L") || upper.contains("-L") -> 2
        upper.endsWith("Z") || upper.contains("-Z") -> 1
        else -> 0
    }
    return year * 10 + season
}

data class SyncInfo(
    val lastScheduleSync: Long = 0L,
    val lastGradesSync: Long = 0L,
    val lastTestsSync: Long = 0L,
    val lastGroupsSync: Long = 0L,
    val studentName: String = "",
    val studentIndex: String = "",
    val faculty: String = "Politechnika Rzeszowska"
)
