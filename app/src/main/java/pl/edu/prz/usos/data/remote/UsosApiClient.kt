package pl.edu.prz.usos.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pl.edu.prz.usos.data.model.CourseGroupItem
import pl.edu.prz.usos.data.model.GradeItem
import pl.edu.prz.usos.data.model.ScheduleEvent
import pl.edu.prz.usos.data.model.TestItem
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class UsosApiClient(private val auth: AuthPreferences) {

    data class UserProfile(
        val id: String,
        val fullName: String,
        val studentNumber: String
    )

    suspend fun startOAuthFlow(): String = withContext(Dispatchers.IO) {
        require(auth.consumerKey.isNotBlank() && auth.consumerSecret.isNotBlank()) {
            "Podaj Consumer Key i Consumer Secret z usosapps.prz.edu.pl"
        }
        val endpoint = "${auth.baseUrl}/services/oauth/request_token"
        val queryParams = mapOf(
            "scopes" to "studies|grades|crstests|offline_access",
            "oauth_callback" to AuthPreferences.OAUTH_CALLBACK
        )
        val raw = signedGet(endpoint, queryParams, token = null, tokenSecret = null, extraOAuth = mapOf("oauth_callback" to AuthPreferences.OAUTH_CALLBACK))
        val parsed = parseFormEncoded(raw)
        val reqToken = parsed["oauth_token"] ?: throw IllegalStateException("Brak oauth_token w odpowiedzi USOS")
        val reqSecret = parsed["oauth_token_secret"] ?: throw IllegalStateException("Brak oauth_token_secret w odpowiedzi USOS")

        auth.requestToken = reqToken
        auth.requestTokenSecret = reqSecret

        "${auth.baseUrl}/services/oauth/authorize?oauth_token=${OAuth1Signer.percentEncode(reqToken)}"
    }

    suspend fun finishOAuthFlow(oauthToken: String, oauthVerifier: String) = withContext(Dispatchers.IO) {
        val reqSecret = auth.requestTokenSecret
        require(reqSecret.isNotBlank()) { "Brak zapisanego request_token_secret" }
        val endpoint = "${auth.baseUrl}/services/oauth/access_token"
        val raw = signedGet(
            endpoint = endpoint,
            queryParams = emptyMap(),
            token = oauthToken,
            tokenSecret = reqSecret,
            extraOAuth = mapOf("oauth_verifier" to oauthVerifier)
        )
        val parsed = parseFormEncoded(raw)
        auth.accessToken = parsed["oauth_token"] ?: throw IllegalStateException("Brak access_token")
        auth.accessTokenSecret = parsed["oauth_token_secret"] ?: throw IllegalStateException("Brak access_token_secret")
    }

    suspend fun pingServer(): Boolean = withContext(Dispatchers.IO) {
        try {
            val url = URL("${auth.baseUrl}/services/apisrv/now")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
            }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetchGroups(): List<CourseGroupItem> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val raw = signedGet(
            "${auth.baseUrl}/services/groups/user",
            mapOf("fields" to "course_unit_id|group_number|class_type|course_name|term_id|lecturers"),
            auth.accessToken,
            auth.accessTokenSecret
        )
        val obj = JSONObject(raw)
        val groupsObj = obj.optJSONObject("groups") ?: return@withContext emptyList()
        val result = mutableListOf<CourseGroupItem>()

        val tKeys = groupsObj.keys()
        while (tKeys.hasNext()) {
            val termId = tKeys.next()
            val arr = groupsObj.optJSONArray(termId) ?: continue
            for (i in 0 until arr.length()) {
                val g = arr.optJSONObject(i) ?: continue
                val unitId = g.optString("course_unit_id", "")
                val grpNum = g.optString("group_number", "")
                val classType = extractLang(g.optJSONObject("class_type"), "Zajęcia")
                val courseName = extractLang(g.optJSONObject("course_name"), unitId.ifBlank { "Przedmiot" })
                val lectArr = g.optJSONArray("lecturers")
                val lecturers = buildString {
                    if (lectArr != null) {
                        for (j in 0 until lectArr.length()) {
                            val l = lectArr.optJSONObject(j) ?: continue
                            val n = "${l.optString("first_name", "")} ${l.optString("last_name", "")}".trim()
                            if (n.isNotBlank()) {
                                if (isNotEmpty()) append(", ")
                                append(n)
                            }
                        }
                    }
                }
                result.add(
                    CourseGroupItem(
                        id = "grp_${termId}_${unitId}_${grpNum}",
                        courseId = unitId,
                        courseName = courseName,
                        termId = termId,
                        classType = classType,
                        groupNumber = grpNum,
                        lecturers = lecturers,
                        updatedAt = now
                    )
                )
            }
        }
        result
    }

    suspend fun fetchModuleJson(path: String, params: Map<String, String> = emptyMap()): String = withContext(Dispatchers.IO) {
        val cleanPath = path.trimStart('/')
        if (auth.isLoggedIn) {
            signedGet("${auth.baseUrl}/$cleanPath", params, auth.accessToken, auth.accessTokenSecret)
        } else {
            val qs = if (params.isEmpty()) "" else {
                "?" + params.entries.joinToString("&") { (k, v) ->
                    "${OAuth1Signer.percentEncode(k)}=${OAuth1Signer.percentEncode(v)}"
                }
            }
            val conn = (URL("${auth.baseUrl}/$cleanPath$qs").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 10000
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code: ${body.take(150)}")
            body
        }
    }

    suspend fun fetchUserProfile(): UserProfile = withContext(Dispatchers.IO) {
        val raw = signedGet(
            "${auth.baseUrl}/services/users/user",
            mapOf("fields" to "id|first_name|last_name|student_number"),
            auth.accessToken,
            auth.accessTokenSecret
        )
        val obj = JSONObject(raw)
        val first = obj.optString("first_name", "")
        val last = obj.optString("last_name", "")
        UserProfile(
            id = obj.optString("id", ""),
            fullName = "$first $last".trim(),
            studentNumber = obj.optString("student_number", "")
        )
    }

    suspend fun fetchSchedule(daysBack: Int = 7, daysForward: Int = 49): List<ScheduleEvent> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val start = LocalDate.now().minusDays(daysBack.toLong())
        val totalDays = daysBack + daysForward
        val allEvents = mutableListOf<ScheduleEvent>()
        val fmt = DateTimeFormatter.ISO_LOCAL_DATE

        var offset = 0
        while (offset < totalDays) {
            val windowStart = start.plusDays(offset.toLong())
            val windowDays = minOf(7, totalDays - offset)
            val raw = signedGet(
                "${auth.baseUrl}/services/tt/student",
                mapOf(
                    "start" to windowStart.format(fmt),
                    "days" to windowDays.toString(),
                    "fields" to "start_time|end_time|name|course_id|classtype_name|room_number|building_name|group_number|lecturers"
                ),
                auth.accessToken,
                auth.accessTokenSecret
            )
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val startIso = item.optString("start_time", "")
                val endIso = item.optString("end_time", "")
                if (startIso.length < 16) continue

                val dateYmd = startIso.substring(0, 10)
                val startTime = startIso.substring(11, 16)
                val endTime = if (endIso.length >= 16) endIso.substring(11, 16) else startTime
                val courseId = item.optString("course_id", "")
                val courseName = extractLang(item.optJSONObject("name"), "Zajęcia")
                val classType = extractLang(item.optJSONObject("classtype_name"), "Zajęcia")
                val room = item.optString("room_number", "")
                val building = extractLang(item.optJSONObject("building_name"), "")
                val group = item.optString("group_number", "")
                val lecturersArr = item.optJSONArray("lecturers")
                val lecturer = buildString {
                    if (lecturersArr != null) {
                        for (j in 0 until lecturersArr.length()) {
                            val lec = lecturersArr.optJSONObject(j) ?: continue
                            val name = "${lec.optString("first_name", "")} ${lec.optString("last_name", "")}".trim()
                            if (name.isNotBlank()) {
                                if (isNotEmpty()) append(", ")
                                append(name)
                            }
                        }
                    }
                }

                allEvents.add(
                    ScheduleEvent(
                        id = "usos_${dateYmd}_${startTime}_${courseId}_${group}",
                        courseId = courseId,
                        courseName = courseName,
                        classType = classType,
                        dateYmd = dateYmd,
                        startTime = startTime,
                        endTime = endTime,
                        room = room,
                        building = building,
                        lecturer = lecturer,
                        groupNumber = group,
                        source = "usos_api",
                        updatedAt = now
                    )
                )
            }
            offset += 7
        }
        allEvents
    }

    suspend fun fetchGrades(): List<GradeItem> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val courseInfoRaw = signedGet(
            "${auth.baseUrl}/services/courses/user",
            mapOf("fields" to "course_editions|terms"),
            auth.accessToken,
            auth.accessTokenSecret
        )
        val courseInfoJson = JSONObject(courseInfoRaw)
        val termNames = mutableMapOf<String, String>()
        val termsArr = courseInfoJson.optJSONArray("terms")
        if (termsArr != null) {
            for (i in 0 until termsArr.length()) {
                val t = termsArr.optJSONObject(i) ?: continue
                val id = t.optString("id", "")
                if (id.isNotBlank()) {
                    termNames[id] = extractLang(t.optJSONObject("name"), id)
                }
            }
        }

        val courseNames = mutableMapOf<String, String>()
        val courseEditions = courseInfoJson.optJSONObject("course_editions")
        if (courseEditions != null) {
            val termKeys = courseEditions.keys()
            while (termKeys.hasNext()) {
                val termKey = termKeys.next()
                val arr = courseEditions.optJSONArray(termKey) ?: continue
                for (i in 0 until arr.length()) {
                    val ce = arr.optJSONObject(i) ?: continue
                    val cid = ce.optString("course_id", "")
                    val cname = extractLang(ce.optJSONObject("course_name"), cid)
                    if (cid.isNotBlank()) courseNames[cid] = cname
                }
            }
        }

        val termIds = termNames.keys.joinToString("|")
        if (termIds.isBlank()) return@withContext emptyList()

        val gradesRaw = signedGet(
            "${auth.baseUrl}/services/grades/terms2",
            mapOf(
                "term_ids" to termIds,
                "fields" to "value_symbol|value_description|exam_session_number|date_modified|comment|course_edition"
            ),
            auth.accessToken,
            auth.accessTokenSecret
        )
        val gradesJson = JSONObject(gradesRaw)
        val result = mutableListOf<GradeItem>()

        val tKeys = gradesJson.keys()
        while (tKeys.hasNext()) {
            val termId = tKeys.next()
            val coursesObj = gradesJson.optJSONObject(termId) ?: continue
            val cKeys = coursesObj.keys()
            while (cKeys.hasNext()) {
                val courseId = cKeys.next()
                val courseGradesObj = coursesObj.optJSONObject(courseId) ?: continue
                val courseGrades = courseGradesObj.optJSONArray("course_grades") ?: continue
                for (i in 0 until courseGrades.length()) {
                    val gMap = courseGrades.optJSONObject(i) ?: continue
                    val sessionKeys = gMap.keys()
                    while (sessionKeys.hasNext()) {
                        val sessionKey = sessionKeys.next()
                        val g = gMap.optJSONObject(sessionKey) ?: continue
                        val symbol = g.optString("value_symbol", "")
                        if (symbol.isBlank()) continue
                        val desc = extractLang(g.optJSONObject("value_description"), "")
                        val sessionNum = g.optInt("exam_session_number", sessionKey.toIntOrNull() ?: 1)
                        val dateMod = g.optString("date_modified", "")
                        val comment = g.optString("comment", "")

                        result.add(
                            GradeItem(
                                id = "grade_${termId}_${courseId}_${sessionNum}_${i}",
                                courseId = courseId,
                                courseName = courseNames[courseId] ?: courseId,
                                termId = termId,
                                termName = termNames[termId] ?: termId,
                                classType = "Przedmiot",
                                valueSymbol = symbol,
                                valueDescription = desc,
                                ects = 0.0,
                                examSession = sessionNum,
                                dateModified = dateMod,
                                comment = comment,
                                updatedAt = now
                            )
                        )
                    }
                }
            }
        }
        result
    }

    suspend fun fetchTests(): List<TestItem> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val raw = signedGet(
            "${auth.baseUrl}/services/crstests/participant",
            mapOf("fields" to "tests"),
            auth.accessToken,
            auth.accessTokenSecret
        )
        val obj = JSONObject(raw)
        val testsObj = obj.optJSONObject("tests") ?: return@withContext emptyList()
        val result = mutableListOf<TestItem>()

        val termKeys = testsObj.keys()
        while (termKeys.hasNext()) {
            val termId = termKeys.next()
            val termObj = testsObj.optJSONObject(termId) ?: continue
            val nodeKeys = termObj.keys()
            while (nodeKeys.hasNext()) {
                val nodeId = nodeKeys.next()
                val nodeObj = termObj.optJSONObject(nodeId) ?: continue
                val courseObj = nodeObj.optJSONObject("course_edition")
                val courseId = courseObj?.optString("course_id", "") ?: ""
                val courseName = extractLang(courseObj?.optJSONObject("course_name"), courseId.ifBlank { "Przedmiot" })
                val title = extractLang(nodeObj.optJSONObject("name"), "Sprawdzian")
                val points = if (nodeObj.has("points") && !nodeObj.isNull("points")) nodeObj.optDouble("points") else null
                val maxPoints = if (nodeObj.has("max_points") && !nodeObj.isNull("max_points")) nodeObj.optDouble("max_points") else null
                val grade = if (nodeObj.has("grade") && !nodeObj.isNull("grade")) nodeObj.optString("grade") else null
                val dateRaw = nodeObj.optString("date", LocalDate.now().toString()).take(10)

                result.add(
                    TestItem(
                        id = "crstest_$nodeId",
                        nodeId = nodeId,
                        courseId = courseId,
                        courseName = courseName,
                        title = title,
                        type = "Sprawdzian",
                        points = points,
                        maxPoints = maxPoints,
                        grade = grade,
                        dateYmd = dateRaw,
                        description = nodeObj.optString("description", ""),
                        isCompleted = points != null || !grade.isNullOrBlank(),
                        updatedAt = now
                    )
                )
            }
        }
        result
    }

    private fun signedGet(
        endpoint: String,
        queryParams: Map<String, String>,
        token: String?,
        tokenSecret: String?,
        extraOAuth: Map<String, String> = emptyMap()
    ): String {
        val qs = if (queryParams.isEmpty()) "" else {
            "?" + queryParams.entries.joinToString("&") { (k, v) ->
                "${OAuth1Signer.percentEncode(k)}=${OAuth1Signer.percentEncode(v)}"
            }
        }
        val url = URL(endpoint + qs)
        val authHeader = OAuth1Signer.buildAuthorizationHeader(
            method = "GET",
            baseUrl = endpoint,
            queryParams = queryParams,
            consumerKey = auth.consumerKey,
            consumerSecret = auth.consumerSecret,
            token = token,
            tokenSecret = tokenSecret,
            extraOAuthParams = extraOAuth
        )
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Authorization", authHeader)
            setRequestProperty("Accept", "application/json")
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            throw IllegalStateException("USOS API HTTP $code: ${body.take(200)}")
        }
        return body
    }

    private fun extractLang(langObj: JSONObject?, fallback: String): String {
        if (langObj == null) return fallback
        return langObj.optString("pl", "").ifBlank { langObj.optString("en", "") }.ifBlank { fallback }
    }

    private fun parseFormEncoded(raw: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (pair in raw.split("&")) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8.name())
                val v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
                map[k] = v
            }
        }
        return map
    }
}
