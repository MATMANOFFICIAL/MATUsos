package pl.edu.prz.usos.wear.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class WearScheduleEvent(
    val id: String,
    val courseName: String,
    val classType: String,
    val dateYmd: String,
    val startTime: String,
    val endTime: String,
    val room: String,
    val building: String
) {
    fun isOngoingNow(): Boolean {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        if (dateYmd != today) return false
        return try {
            val now = LocalTime.now()
            val start = LocalTime.parse(startTime)
            val end = LocalTime.parse(endTime)
            !now.isBefore(start) && now.isBefore(end)
        } catch (_: Exception) {
            false
        }
    }
}

data class WearGradeItem(
    val id: String,
    val courseName: String,
    val termName: String,
    val classType: String,
    val valueSymbol: String
)

data class WearThemeConfig(
    val mode: String = "SYSTEM",
    val customBg: String = "DARK",
    val customHeader: Long = 0xFF0E1D3B,
    val customPrimary: Long = 0xFFF0D070,
    val customSecondary: Long = 0xFF26A69A
) {
    fun resolvePalette(): ResolvedWearPalette {
        return when (mode) {
            "LIGHT" -> ResolvedWearPalette(
                bgArgb = 0xFFF4F6FA.toInt(),
                surfaceArgb = 0xFFFFFFFF.toInt(),
                headerArgb = 0xFF0E1D3B.toInt(),
                primaryArgb = 0xFF0E1D3B.toInt(),
                accentArgb = 0xFFD4A843.toInt(),
                textPrimaryArgb = 0xFF0E1D3B.toInt(),
                textSecondaryArgb = 0xFF4A5A75.toInt(),
                headerTextArgb = 0xFFFFFFFF.toInt()
            )
            "AMOLED" -> ResolvedWearPalette(
                bgArgb = 0xFF000000.toInt(),
                surfaceArgb = 0xFF101010.toInt(),
                headerArgb = 0xFF000000.toInt(),
                primaryArgb = 0xFFF0D070.toInt(),
                accentArgb = 0xFFD4A843.toInt(),
                textPrimaryArgb = 0xFFF5F7FA.toInt(),
                textSecondaryArgb = 0xFFB0B8C5.toInt(),
                headerTextArgb = 0xFFFFFFFF.toInt()
            )
            "CUSTOM" -> {
                val isLight = customBg == "LIGHT"
                val isAmoled = customBg == "AMOLED"
                ResolvedWearPalette(
                    bgArgb = when {
                        isLight -> 0xFFF4F6FA.toInt()
                        isAmoled -> 0xFF000000.toInt()
                        else -> 0xFF081124.toInt()
                    },
                    surfaceArgb = when {
                        isLight -> 0xFFFFFFFF.toInt()
                        isAmoled -> 0xFF101010.toInt()
                        else -> 0xFF15284E.toInt()
                    },
                    headerArgb = customHeader.toInt(),
                    primaryArgb = customPrimary.toInt(),
                    accentArgb = customSecondary.toInt(),
                    textPrimaryArgb = if (isLight) 0xFF0E1D3B.toInt() else 0xFFECF1FA.toInt(),
                    textSecondaryArgb = if (isLight) 0xFF4A5A75.toInt() else 0xFFAAB8D0.toInt(),
                    headerTextArgb = 0xFFFFFFFF.toInt()
                )
            }
            else -> ResolvedWearPalette(
                bgArgb = 0xFF081124.toInt(),
                surfaceArgb = 0xFF15284E.toInt(),
                headerArgb = 0xFF0E1D3B.toInt(),
                primaryArgb = 0xFFF0D070.toInt(),
                accentArgb = 0xFFD4A843.toInt(),
                textPrimaryArgb = 0xFFECF1FA.toInt(),
                textSecondaryArgb = 0xFFAAB8D0.toInt(),
                headerTextArgb = 0xFFFFFFFF.toInt()
            )
        }
    }
}

data class ResolvedWearPalette(
    val bgArgb: Int,
    val surfaceArgb: Int,
    val headerArgb: Int,
    val primaryArgb: Int,
    val accentArgb: Int,
    val textPrimaryArgb: Int,
    val textSecondaryArgb: Int,
    val headerTextArgb: Int
)

class WearLocalStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("matusos_wear_store", Context.MODE_PRIVATE)

    fun saveSyncPayload(
        scheduleJson: String?,
        gradesJson: String?,
        themeJson: String?,
        dataHash: String? = null,
        updatedAt: Long
    ) {
        val prunedSchedule = scheduleJson?.let { pruneScheduleJson(it) }
        prefs.edit().apply {
            if (prunedSchedule != null) putString("schedule_json", prunedSchedule)
            if (gradesJson != null) putString("grades_json", gradesJson)
            if (themeJson != null) putString("theme_json", themeJson)
            if (dataHash != null) putString("data_hash", dataHash)
            putLong("updated_at", updatedAt)
        }.apply()
        reloadFlow()
    }

    fun getDataHash(): String = prefs.getString("data_hash", "") ?: ""

    private fun pruneScheduleJson(raw: String): String {
        val minYmd = LocalDate.now().minusDays(2).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val maxYmd = LocalDate.now().plusDays(21).format(DateTimeFormatter.ISO_LOCAL_DATE)
        return runCatching {
            val arr = JSONArray(raw)
            val filtered = JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val ymd = obj.optString("dateYmd", "")
                if (ymd in minYmd..maxYmd) {
                    filtered.put(obj)
                }
            }
            filtered.toString()
        }.getOrDefault(raw)
    }

    fun getScheduleForDate(dateYmd: String): List<WearScheduleEvent> {
        return getAllSchedule().filter { it.dateYmd == dateYmd }.sortedBy { it.startTime }
    }

    fun getAllSchedule(): List<WearScheduleEvent> {
        val raw = prefs.getString("schedule_json", "[]") ?: "[]"
        val list = mutableListOf<WearScheduleEvent>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    WearScheduleEvent(
                        id = o.optString("id"),
                        courseName = o.optString("courseName"),
                        classType = o.optString("classType"),
                        dateYmd = o.optString("dateYmd"),
                        startTime = o.optString("startTime"),
                        endTime = o.optString("endTime"),
                        room = o.optString("room"),
                        building = o.optString("building")
                    )
                )
            }
        }
        return list
    }

    fun getGrades(): List<WearGradeItem> {
        val raw = prefs.getString("grades_json", "[]") ?: "[]"
        val list = mutableListOf<WearGradeItem>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    WearGradeItem(
                        id = o.optString("id"),
                        courseName = o.optString("courseName"),
                        termName = o.optString("termName"),
                        classType = o.optString("classType"),
                        valueSymbol = o.optString("valueSymbol")
                    )
                )
            }
        }
        return list
    }

    fun getThemeConfig(): WearThemeConfig {
        val raw = prefs.getString("theme_json", null) ?: return WearThemeConfig()
        return runCatching {
            val o = JSONObject(raw)
            WearThemeConfig(
                mode = o.optString("mode", "SYSTEM"),
                customBg = o.optString("customBg", "DARK"),
                customHeader = o.optLong("customHeader", 0xFF0E1D3B),
                customPrimary = o.optLong("customPrimary", 0xFFF0D070),
                customSecondary = o.optLong("customSecondary", 0xFF26A69A)
            )
        }.getOrDefault(WearThemeConfig())
    }

    fun getLastSyncTime(): Long = prefs.getLong("updated_at", 0L)

    companion object {
        private val _syncTick = MutableStateFlow(0L)
        val syncTick: StateFlow<Long> = _syncTick.asStateFlow()

        fun reloadFlow() {
            _syncTick.value = System.currentTimeMillis()
        }
    }
}
