package pl.edu.prz.usos.wear

import android.content.Context
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import org.json.JSONArray
import org.json.JSONObject
import pl.edu.prz.usos.data.local.UsosDatabaseHelper
import pl.edu.prz.usos.ui.theme.CustomBaseBg
import pl.edu.prz.usos.ui.theme.ThemeMode
import java.security.MessageDigest
import java.time.LocalDate
import java.time.format.DateTimeFormatter

object WearSyncBridge {

    const val PATH_SYNC_DATA = "/matusos/sync"
    const val PATH_REFRESH_REQUEST = "/matusos/refresh_request"
    const val PATH_REFRESH_ACK = "/matusos/refresh_ack"

    fun pushAllToWatch(context: Context, remoteWatchHash: String? = null): Boolean {
        return runCatching {
            val db = UsosDatabaseHelper(context)
            val today = LocalDate.now()
            val minYmd = today.minusDays(2).format(DateTimeFormatter.ISO_LOCAL_DATE)
            val maxYmd = today.plusDays(21).format(DateTimeFormatter.ISO_LOCAL_DATE)

            val schedule = db.getAllSchedule().filter { it.dateYmd in minYmd..maxYmd }
            val grades = db.getAllGrades().take(20)

            val themePrefs = context.getSharedPreferences("matusos_theme", Context.MODE_PRIVATE)
            val themeMode = themePrefs.getString("mode", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
            val customBg = themePrefs.getString("custom_bg", CustomBaseBg.DARK.name) ?: CustomBaseBg.DARK.name
            val customHeader = themePrefs.getLong("custom_header", 0xFF0E1D3B)
            val customPrimary = themePrefs.getLong("custom_primary", 0xFFD4A843)
            val customSecondary = themePrefs.getLong("custom_secondary", 0xFF26A69A)

            val schedArr = JSONArray()
            for (e in schedule) {
                schedArr.put(JSONObject().apply {
                    put("id", e.id)
                    put("courseName", e.courseName)
                    put("classType", e.classType)
                    put("dateYmd", e.dateYmd)
                    put("startTime", e.startTime)
                    put("endTime", e.endTime)
                    put("room", e.room)
                    put("building", e.building)
                })
            }

            val gradesArr = JSONArray()
            for (g in grades) {
                gradesArr.put(JSONObject().apply {
                    put("id", g.id)
                    put("courseName", g.courseName)
                    put("termName", g.termName)
                    put("classType", g.classType)
                    put("valueSymbol", g.valueSymbol)
                })
            }

            val themeJson = JSONObject().apply {
                put("mode", themeMode)
                put("customBg", customBg)
                put("customHeader", customHeader)
                put("customPrimary", customPrimary)
                put("customSecondary", customSecondary)
            }

            val schedStr = schedArr.toString()
            val gradesStr = gradesArr.toString()
            val themeStr = themeJson.toString()
            val payloadHash = sha256("$schedStr|$gradesStr|$themeStr")

            val syncPrefs = context.applicationContext.getSharedPreferences("matusos_wear_bridge", Context.MODE_PRIVATE)
            val lastPushedHash = syncPrefs.getString("last_pushed_hash", "")

            if (!remoteWatchHash.isNullOrBlank() && remoteWatchHash == payloadHash) {
                return@runCatching false
            }
            if (remoteWatchHash == null && lastPushedHash == payloadHash) {
                return@runCatching false
            }

            syncPrefs.edit().putString("last_pushed_hash", payloadHash).apply()

            val req = PutDataMapRequest.create(PATH_SYNC_DATA).apply {
                dataMap.putString("schedule_json", schedStr)
                dataMap.putString("grades_json", gradesStr)
                dataMap.putString("theme_json", themeStr)
                dataMap.putString("data_hash", payloadHash)
                dataMap.putLong("updated_at", System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()

            Wearable.getDataClient(context.applicationContext).putDataItem(req)
            true
        }.getOrDefault(false)
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
