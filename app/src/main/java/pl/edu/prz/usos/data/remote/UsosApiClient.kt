package pl.edu.prz.usos.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pl.edu.prz.usos.data.model.CourseGroupItem
import pl.edu.prz.usos.data.model.GradeItem
import pl.edu.prz.usos.data.model.GroupDetails
import pl.edu.prz.usos.data.model.ScheduleEvent
import pl.edu.prz.usos.data.model.TestItem
import pl.edu.prz.usos.data.model.termSortKey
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
            "scopes" to "studies|grades|crstests|offline_access"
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
            mapOf("fields" to "course_unit_id|group_number|class_type|course_id|course_name|term_id|lecturers"),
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
                val lecturers = extractUserNames(g.optJSONArray("lecturers"))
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
        result.sortedWith(compareByDescending<CourseGroupItem> { termSortKey(it.termId) }.thenBy { it.courseName })
    }

    suspend fun fetchGroupDetails(
        courseUnitId: String,
        groupNumber: String
    ): GroupDetails = withContext(Dispatchers.IO) {
        var note: String? = null
        val groupJson = runCatching {
            val raw = signedGet(
                "${auth.baseUrl}/services/groups/group",
                mapOf(
                    "course_unit_id" to courseUnitId,
                    "group_number" to groupNumber,
                    "fields" to "lecturers|participants|group_description"
                ),
                auth.accessToken,
                auth.accessTokenSecret
            )
            JSONObject(raw)
        }.getOrElse { err ->
            note = "Lista uczestników niedostępna (${err.message?.take(60) ?: "brak uprawnień"})"
            runCatching {
                val raw = signedGet(
                    "${auth.baseUrl}/services/groups/group",
                    mapOf(
                        "course_unit_id" to courseUnitId,
                        "group_number" to groupNumber,
                        "fields" to "lecturers|group_description"
                    ),
                    auth.accessToken,
                    auth.accessTokenSecret
                )
                JSONObject(raw)
            }.getOrNull()
        }

        val lecturers = extractUserNameList(groupJson?.optJSONArray("lecturers"))
        val participants = extractUserNameList(groupJson?.optJSONArray("participants"))
        val description = extractLang(groupJson?.optJSONObject("group_description"), "")

        val classesRaw = runCatching {
            signedGet(
                "${auth.baseUrl}/services/tt/classgroup_dates2",
                mapOf(
                    "unit_id" to courseUnitId,
                    "group_number" to groupNumber,
                    "fields" to "start_time|end_time|name|classtype_name|room_number|building_name|group_number|course_id"
                ),
                auth.accessToken,
                auth.accessTokenSecret
            )
        }.getOrElse {
            runCatching {
                signedGet(
                    "${auth.baseUrl}/services/tt/classgroup",
                    mapOf(
                        "unit_id" to courseUnitId,
                        "group_number" to groupNumber,
                        "start" to LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
                        "days" to "7",
                        "fields" to "start_time|end_time|name|classtype_name|room_number|building_name|group_number|course_id"
                    ),
                    auth.accessToken,
                    auth.accessTokenSecret
                )
            }.getOrDefault("[]")
        }

        val now = System.currentTimeMillis()
        val arr = runCatching { JSONArray(classesRaw) }.getOrDefault(JSONArray())
        val classes = mutableListOf<ScheduleEvent>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val startIso = item.optString("start_time", "")
            val endIso = item.optString("end_time", "")
            if (startIso.length < 16) continue
            val dateYmd = startIso.substring(0, 10)
            val startTime = startIso.substring(11, 16)
            val endTime = if (endIso.length >= 16) endIso.substring(11, 16) else startTime
            classes.add(
                ScheduleEvent(
                    id = "grp_tt_${courseUnitId}_${groupNumber}_${dateYmd}_${startTime}",
                    courseId = item.optString("course_id", courseUnitId),
                    courseName = extractLang(item.optJSONObject("name"), "Zajęcia"),
                    classType = extractLang(item.optJSONObject("classtype_name"), "Zajęcia"),
                    dateYmd = dateYmd,
                    startTime = startTime,
                    endTime = endTime,
                    room = item.optString("room_number", ""),
                    building = extractLang(item.optJSONObject("building_name"), ""),
                    lecturer = lecturers.joinToString(", "),
                    groupNumber = item.optString("group_number", groupNumber),
                    source = "usos_api",
                    updatedAt = now
                )
            )
        }

        GroupDetails(
            courseUnitId = courseUnitId,
            groupNumber = groupNumber,
            lecturers = lecturers,
            participants = participants,
            description = description,
            upcomingClasses = classes.sortedWith(compareBy({ it.dateYmd }, { it.startTime })),
            note = note
        )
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
        val rawEvents = mutableListOf<Pair<ScheduleEvent, List<String>>>()
        val allLecturerIds = linkedSetOf<String>()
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
                    "fields" to "start_time|end_time|name|course_id|classtype_name|room_number|building_name|group_number|lecturer_ids"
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

                val lecIds = mutableListOf<String>()
                val lecIdsArr = item.optJSONArray("lecturer_ids")
                if (lecIdsArr != null) {
                    for (j in 0 until lecIdsArr.length()) {
                        val lid = lecIdsArr.opt(j)?.toString()?.trim().orEmpty()
                        if (lid.isNotBlank() && lid != "null") {
                            lecIds.add(lid)
                            allLecturerIds.add(lid)
                        }
                    }
                }

                val event = ScheduleEvent(
                    id = "usos_${dateYmd}_${startTime}_${courseId}_${group}",
                    courseId = courseId,
                    courseName = courseName,
                    classType = classType,
                    dateYmd = dateYmd,
                    startTime = startTime,
                    endTime = endTime,
                    room = room,
                    building = building,
                    lecturer = "",
                    groupNumber = group,
                    source = "usos_api",
                    updatedAt = now
                )
                rawEvents.add(event to lecIds)
            }
            offset += 7
        }

        val lecturerNames = if (allLecturerIds.isNotEmpty()) {
            runCatching { fetchUserNamesMap(allLecturerIds.toList()) }.getOrDefault(emptyMap())
        } else emptyMap()

        rawEvents.map { (event, lecIds) ->
            val resolvedLecturers = lecIds.mapNotNull { lecturerNames[it] }.distinct().joinToString(", ")
            if (resolvedLecturers.isNotBlank()) event.copy(lecturer = resolvedLecturers) else event
        }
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
                if (!termNames.containsKey(termKey)) termNames[termKey] = termKey
                val arr = courseEditions.optJSONArray(termKey) ?: continue
                for (i in 0 until arr.length()) {
                    val ce = arr.optJSONObject(i) ?: continue
                    val cid = ce.optString("course_id", "")
                    val cname = extractLang(ce.optJSONObject("course_name"), cid)
                    if (cid.isNotBlank()) courseNames[cid] = cname
                }
            }
        }

        val allTermIds = termNames.keys.toList()
        if (allTermIds.isEmpty()) return@withContext emptyList()

        val result = mutableListOf<GradeItem>()
        for (termChunk in allTermIds.chunked(20)) {
            val gradesRaw = signedGet(
                "${auth.baseUrl}/services/grades/terms2",
                mapOf(
                    "term_ids" to termChunk.joinToString("|"),
                    "fields" to "value_symbol|value_description|exam_session_number|date_modified|comment"
                ),
                auth.accessToken,
                auth.accessTokenSecret
            )
            val gradesJson = JSONObject(gradesRaw)
            val tKeys = gradesJson.keys()
            while (tKeys.hasNext()) {
                val termId = tKeys.next()
                val coursesObj = gradesJson.optJSONObject(termId) ?: continue
                val cKeys = coursesObj.keys()
                while (cKeys.hasNext()) {
                    val courseId = cKeys.next()
                    val courseGradesObj = coursesObj.optJSONObject(courseId) ?: continue
                    val courseName = courseNames[courseId] ?: courseId
                    val termName = termNames[termId] ?: termId

                    parseExamGradesArray(
                        examsArr = courseGradesObj.optJSONArray("course_grades"),
                        termId = termId,
                        termName = termName,
                        courseId = courseId,
                        courseName = courseName,
                        classType = "Przedmiot",
                        idPrefix = "cg",
                        now = now,
                        out = result
                    )

                    val unitGradesObj = courseGradesObj.optJSONObject("course_units_grades")
                    if (unitGradesObj != null) {
                        val uKeys = unitGradesObj.keys()
                        while (uKeys.hasNext()) {
                            val unitId = uKeys.next()
                            parseExamGradesArray(
                                examsArr = unitGradesObj.optJSONArray(unitId),
                                termId = termId,
                                termName = termName,
                                courseId = courseId,
                                courseName = courseName,
                                classType = "Zajęcia",
                                idPrefix = "ug_$unitId",
                                now = now,
                                out = result
                            )
                        }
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
            emptyMap(),
            auth.accessToken,
            auth.accessTokenSecret
        )
        val obj = JSONObject(raw)
        val testsObj = obj.optJSONObject("tests") ?: return@withContext emptyList()

        data class NodeMeta(
            val nodeId: String,
            val rootId: String,
            val courseId: String,
            val courseName: String,
            val termId: String,
            val title: String,
            val type: String,
            val maxPoints: Double?,
            val description: String
        )

        val collectedNodes = mutableListOf<NodeMeta>()
        val termKeys = testsObj.keys()
        while (termKeys.hasNext()) {
            val termId = termKeys.next()
            val rootArr = testsObj.optJSONArray(termId) ?: continue
            for (i in 0 until rootArr.length()) {
                val rootObj = rootArr.optJSONObject(i) ?: continue
                val rootNodeId = rootObj.optString("node_id", "").ifBlank { rootObj.optString("id", "") }
                if (rootNodeId.isBlank()) continue
                val courseObj = rootObj.optJSONObject("course_edition")
                val courseId = courseObj?.optString("course_id", "") ?: ""
                val courseName = extractLang(courseObj?.optJSONObject("course_name"), courseId.ifBlank { "Przedmiot" })
                val rootTitle = extractLang(rootObj.optJSONObject("name"), "Sprawdzian")
                val rootDesc = extractLang(rootObj.optJSONObject("description"), "")

                val treeObj = runCatching {
                    val nodeRaw = signedGet(
                        "${auth.baseUrl}/services/crstests/node",
                        mapOf(
                            "node_id" to rootNodeId,
                            "recursive" to "true",
                            "fields" to "node_id|name|description|type|points_max|subnodes"
                        ),
                        auth.accessToken,
                        auth.accessTokenSecret
                    )
                    JSONObject(nodeRaw)
                }.getOrNull()

                val leafNodes = mutableListOf<NodeMeta>()
                if (treeObj != null) {
                    fun walk(node: JSONObject, prefix: String) {
                        val nId = node.optString("node_id", "").ifBlank { node.optString("id", "") }
                        val nType = node.optString("type", "")
                        val nName = extractLang(node.optJSONObject("name"), "")
                        val nDesc = extractLang(node.optJSONObject("description"), "")
                        val maxPts = if (node.has("points_max") && !node.isNull("points_max")) {
                            node.optDouble("points_max").takeIf { !it.isNaN() }
                        } else null

                        val fullTitle = when {
                            prefix.isNotBlank() && nName.isNotBlank() && nName != prefix -> "$prefix: $nName"
                            nName.isNotBlank() -> nName
                            else -> prefix.ifBlank { "Sprawdzian" }
                        }

                        if (nId.isNotBlank() && (nType == "task" || nType == "grade")) {
                            val typeLabel = if (nType == "grade") "Ocena" else "Zadanie"
                            leafNodes.add(
                                NodeMeta(
                                    nodeId = nId,
                                    rootId = rootNodeId,
                                    courseId = courseId,
                                    courseName = courseName,
                                    termId = termId,
                                    title = fullTitle,
                                    type = typeLabel,
                                    maxPoints = maxPts,
                                    description = nDesc.ifBlank { rootDesc }
                                )
                            )
                        }

                        val subnodes = node.optJSONArray("subnodes")
                        if (subnodes != null) {
                            val nextPrefix = if (nType == "root") rootTitle else fullTitle
                            for (j in 0 until subnodes.length()) {
                                val child = subnodes.optJSONObject(j) ?: continue
                                walk(child, nextPrefix)
                            }
                        }
                    }
                    walk(treeObj, rootTitle)
                }

                if (leafNodes.isNotEmpty()) {
                    collectedNodes.addAll(leafNodes)
                } else {
                    collectedNodes.add(
                        NodeMeta(
                            nodeId = rootNodeId,
                            rootId = rootNodeId,
                            courseId = courseId,
                            courseName = courseName,
                            termId = termId,
                            title = rootTitle,
                            type = "Sprawdzian",
                            maxPoints = null,
                            description = rootDesc
                        )
                    )
                }
            }
        }

        if (collectedNodes.isEmpty()) return@withContext emptyList()

        data class PointInfo(val points: Double?, val comment: String, val lastChanged: String)
        data class GradeInfo(val symbol: String?, val comment: String, val lastChanged: String)

        val pointsByNode = mutableMapOf<String, PointInfo>()
        val gradesByNode = mutableMapOf<String, GradeInfo>()
        val allNodeIds = collectedNodes.map { it.nodeId }.distinct()

        for (chunk in allNodeIds.chunked(50)) {
            val idsParam = chunk.joinToString("|")
            runCatching {
                val pRaw = signedGet(
                    "${auth.baseUrl}/services/crstests/user_points",
                    mapOf("node_ids" to idsParam),
                    auth.accessToken,
                    auth.accessTokenSecret
                )
                val pArr = JSONArray(pRaw)
                for (i in 0 until pArr.length()) {
                    val p = pArr.optJSONObject(i) ?: continue
                    val nId = p.optString("node_id", "")
                    if (nId.isNotBlank()) {
                        val pts = if (p.has("points") && !p.isNull("points")) p.optDouble("points").takeIf { !it.isNaN() } else null
                        pointsByNode[nId] = PointInfo(
                            points = pts,
                            comment = p.optString("comment", ""),
                            lastChanged = p.optString("last_changed", "")
                        )
                    }
                }
            }

            runCatching {
                val gRaw = signedGet(
                    "${auth.baseUrl}/services/crstests/user_grades",
                    mapOf("node_ids" to idsParam),
                    auth.accessToken,
                    auth.accessTokenSecret
                )
                val gArr = JSONArray(gRaw)
                for (i in 0 until gArr.length()) {
                    val g = gArr.optJSONObject(i) ?: continue
                    val nId = g.optString("node_id", "")
                    if (nId.isNotBlank()) {
                        val gradeObj = g.optJSONObject("grade")
                        val symbol = gradeObj?.optString("symbol", "")?.takeIf { it.isNotBlank() }
                            ?: g.optString("grade", "").takeIf { it.isNotBlank() && it != "null" }
                        gradesByNode[nId] = GradeInfo(
                            symbol = symbol,
                            comment = g.optString("comment", ""),
                            lastChanged = g.optString("last_changed", "")
                        )
                    }
                }
            }
        }

        collectedNodes.map { meta ->
            val pInfo = pointsByNode[meta.nodeId]
            val gInfo = gradesByNode[meta.nodeId]
            val combinedComment = listOf(meta.description, pInfo?.comment.orEmpty(), gInfo?.comment.orEmpty())
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" • ")
            val dateStr = (gInfo?.lastChanged?.takeIf { it.length >= 10 }
                ?: pInfo?.lastChanged?.takeIf { it.length >= 10 })
                ?.substring(0, 10)
                ?: meta.termId

            TestItem(
                id = "crstest_${meta.nodeId}",
                nodeId = meta.nodeId,
                courseId = meta.courseId,
                courseName = meta.courseName,
                title = meta.title,
                type = meta.type,
                points = pInfo?.points,
                maxPoints = meta.maxPoints,
                grade = gInfo?.symbol,
                dateYmd = dateStr,
                description = combinedComment,
                isCompleted = pInfo?.points != null || !gInfo?.symbol.isNullOrBlank(),
                updatedAt = now
            )
        }
    }

    private fun parseExamGradesArray(
        examsArr: JSONArray?,
        termId: String,
        termName: String,
        courseId: String,
        courseName: String,
        classType: String,
        idPrefix: String,
        now: Long,
        out: MutableList<GradeItem>
    ) {
        if (examsArr == null) return
        for (i in 0 until examsArr.length()) {
            val gMap = examsArr.optJSONObject(i) ?: continue
            val directSymbol = gMap.optString("value_symbol", "")
            if (directSymbol.isNotBlank()) {
                val desc = extractLang(gMap.optJSONObject("value_description"), "")
                val sessionNum = gMap.optInt("exam_session_number", 1)
                out.add(
                    GradeItem(
                        id = "grade_${idPrefix}_${termId}_${courseId}_${sessionNum}_${i}",
                        courseId = courseId,
                        courseName = courseName,
                        termId = termId,
                        termName = termName,
                        classType = classType,
                        valueSymbol = directSymbol,
                        valueDescription = desc,
                        ects = 0.0,
                        examSession = sessionNum,
                        dateModified = gMap.optString("date_modified", ""),
                        comment = gMap.optString("comment", ""),
                        updatedAt = now
                    )
                )
                continue
            }
            val sessionKeys = gMap.keys()
            while (sessionKeys.hasNext()) {
                val sessionKey = sessionKeys.next()
                val g = gMap.optJSONObject(sessionKey) ?: continue
                val symbol = g.optString("value_symbol", "")
                if (symbol.isBlank()) continue
                val desc = extractLang(g.optJSONObject("value_description"), "")
                val sessionNum = g.optInt("exam_session_number", sessionKey.toIntOrNull() ?: 1)
                out.add(
                    GradeItem(
                        id = "grade_${idPrefix}_${termId}_${courseId}_${sessionNum}_${i}",
                        courseId = courseId,
                        courseName = courseName,
                        termId = termId,
                        termName = termName,
                        classType = classType,
                        valueSymbol = symbol,
                        valueDescription = desc,
                        ects = 0.0,
                        examSession = sessionNum,
                        dateModified = g.optString("date_modified", ""),
                        comment = g.optString("comment", ""),
                        updatedAt = now
                    )
                )
            }
        }
    }

    private fun fetchUserNamesMap(userIds: List<String>): Map<String, String> {
        val result = mutableMapOf<String, String>()
        for (chunk in userIds.distinct().chunked(50)) {
            val raw = signedGet(
                "${auth.baseUrl}/services/users/users",
                mapOf(
                    "user_ids" to chunk.joinToString("|"),
                    "fields" to "id|first_name|last_name"
                ),
                auth.accessToken,
                auth.accessTokenSecret
            )
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val u = obj.optJSONObject(id) ?: continue
                val full = "${u.optString("first_name", "")} ${u.optString("last_name", "")}".trim()
                if (full.isNotBlank()) result[id] = full
            }
        }
        return result
    }

    private fun extractUserNameList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val list = mutableListOf<String>()
        for (j in 0 until arr.length()) {
            val u = arr.optJSONObject(j) ?: continue
            val n = "${u.optString("first_name", "")} ${u.optString("last_name", "")}".trim()
            if (n.isNotBlank()) list.add(n)
        }
        return list
    }

    private fun extractUserNames(arr: JSONArray?): String = extractUserNameList(arr).joinToString(", ")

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
            val path = runCatching { URL(endpoint).path }.getOrDefault(endpoint)
            throw IllegalStateException("USOS API HTTP $code ($path): ${body.take(200)}")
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
