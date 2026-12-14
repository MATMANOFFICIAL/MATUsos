package pl.edu.prz.usos.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pl.edu.prz.usos.data.model.BuildingDetails
import pl.edu.prz.usos.data.model.CourseGradeDistribution
import pl.edu.prz.usos.data.model.CourseGroupItem
import pl.edu.prz.usos.data.model.GradeDistributionBar
import pl.edu.prz.usos.data.model.GradeItem
import pl.edu.prz.usos.data.model.GroupDetails
import pl.edu.prz.usos.data.model.GroupPerson
import pl.edu.prz.usos.data.model.PersonProfile
import pl.edu.prz.usos.data.model.RoomDetails
import pl.edu.prz.usos.data.model.RoomScheduleEntry
import pl.edu.prz.usos.data.model.RoomSummary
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

data class ScheduleFetchResult(
    val events: List<ScheduleEvent>,
    val startDate: LocalDate,
    val endDateExclusive: LocalDate
) {
    companion object {
        fun windowFor(
            today: LocalDate,
            daysBack: Int = 7,
            daysForward: Int = 49,
            includeSemesterHistory: Boolean = false
        ): Pair<LocalDate, LocalDate> {
            require(daysBack >= 0) { "daysBack cannot be negative" }
            require(daysForward > 0) { "daysForward must be positive" }

            val requestedStart = today.minusDays(daysBack.toLong())
            val startDate = if (includeSemesterHistory) {
                val semesterStart = PrzAcademicCalendarRepository
                    .getBuiltinFallback(today)
                    .semesterBoundsFor(today)
                    .first
                minOf(requestedStart, semesterStart)
            } else {
                requestedStart
            }
            return startDate to today.plusDays(daysForward.toLong())
        }
    }
}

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
            "scopes" to "studies|grades|crstests|payments|surveys_filling|email|other_emails|offline_access"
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

        val rawLecturers = extractGroupPersonList(groupJson?.optJSONArray("lecturers"))
        val rawParticipants = extractGroupPersonList(groupJson?.optJSONArray("participants"))
        val allUserIds = (rawLecturers + rawParticipants).map { it.id }.filter { it.isNotBlank() }.distinct()
        val enrichedMap = if (allUserIds.isNotEmpty()) {
            runCatching { fetchUserProfilesBatch(allUserIds) }.getOrDefault(emptyMap())
        } else emptyMap()

        val lecturerProfiles = rawLecturers.map { enrichedMap[it.id] ?: it }
        val participantProfiles = rawParticipants.map { enrichedMap[it.id] ?: it }
        val lecturers = lecturerProfiles.map { it.displayName }
        val participants = participantProfiles.map { it.displayName }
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
            note = note,
            lecturerProfiles = lecturerProfiles,
            participantProfiles = participantProfiles
        )
    }

    suspend fun fetchPersonProfile(person: GroupPerson): PersonProfile = withContext(Dispatchers.IO) {
        val raw = runCatching {
            signedGet(
                "${auth.baseUrl}/services/users/user",
                mapOf(
                    "user_id" to person.id,
                    "fields" to "id|first_name|last_name|titles|email|photo_urls|student_status|staff_status|student_programmes|office_hours|room|homepage_url"
                ),
                auth.accessToken,
                auth.accessTokenSecret
            )
        }.getOrElse {
            signedGet(
                "${auth.baseUrl}/services/users/user",
                mapOf(
                    "user_id" to person.id,
                    "fields" to "id|first_name|last_name|titles|photo_urls|student_status|staff_status|student_programmes|office_hours|room|homepage_url"
                ),
                auth.accessToken,
                auth.accessTokenSecret
            )
        }

        val obj = JSONObject(raw)
        val displayName = formatUserDisplayName(obj).ifBlank { person.displayName }
        val photoUrl = extractBestPhotoUrl(obj.optJSONObject("photo_urls"), preferLarge = true) ?: person.photoUrl
        val email = obj.optString("email", "").takeIf { it.isNotBlank() && it != "null" }
        val officeHours = extractLang(obj.optJSONObject("office_hours"), "").takeIf { it.isNotBlank() }
        val room = obj.optJSONObject("room")?.let { r ->
            val num = r.optString("number", "").takeIf { it.isNotBlank() && it != "null" }
            val bName = extractLang(r.optJSONObject("building_name"), "")
            listOfNotNull(num, bName.takeIf { it.isNotBlank() }).joinToString(", ").takeIf { it.isNotBlank() }
        }
        val homepageUrl = obj.optString("homepage_url", "").takeIf { it.isNotBlank() && it != "null" }

        val studentStatus = when (obj.optInt("student_status", -1)) {
            2 -> "Aktywny student"
            1 -> "Student nieaktywny"
            else -> null
        }
        val staffStatus = when (obj.optInt("staff_status", -1)) {
            2 -> "Nauczyciel akademicki"
            1 -> "Pracownik uczelni"
            else -> null
        }

        val progsArr = obj.optJSONArray("student_programmes")
        val programmes = buildList {
            if (progsArr != null) {
                for (i in 0 until progsArr.length()) {
                    val pObj = progsArr.optJSONObject(i) ?: continue
                    val prog = pObj.optJSONObject("programme")
                    val name = extractLang(prog?.optJSONObject("description"), "")
                        .ifBlank { prog?.optString("id", "").orEmpty() }
                    if (name.isNotBlank()) add(name)
                }
            }
        }.distinct()

        PersonProfile(
            id = obj.optString("id", person.id).ifBlank { person.id },
            displayName = displayName,
            photoUrl = photoUrl,
            email = email,
            programmes = programmes,
            studentStatus = studentStatus,
            staffStatus = staffStatus,
            officeHours = officeHours,
            room = room,
            homepageUrl = homepageUrl
        )
    }

    suspend fun searchPersonByName(rawName: String): GroupPerson? = withContext(Dispatchers.IO) {
        val cleanTokens = rawName.trim()
            .split(Regex("""\s+"""))
            .filter { token ->
                val low = token.lowercase().trimEnd('.', ',')
                low !in setOf("prof", "dr", "hab", "inż", "mgr", "lic", "doc")
            }
        val query = cleanTokens.joinToString(" ").ifBlank { rawName.trim() }
        if (query.isBlank()) return@withContext null

        val raw = signedGet(
            "${auth.baseUrl}/services/users/search2",
            mapOf("lang" to "pl", "query" to query),
            auth.accessToken,
            auth.accessTokenSecret
        )
        val items = JSONObject(raw).optJSONArray("items") ?: return@withContext null
        val first = items.optJSONObject(0)?.optJSONObject("user") ?: return@withContext null
        val id = first.optString("id", "").trim()
        if (id.isBlank()) return@withContext null
        GroupPerson(
            id = id,
            displayName = formatUserDisplayName(first).ifBlank { rawName.trim() },
            photoUrl = extractBestPhotoUrl(first.optJSONObject("photo_urls"))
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

    private fun fetchPublicHtml(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "MATUsos/1.0 (Android)")
            setRequestProperty("Accept-Language", "pl-PL,pl;q=0.9")
        }
        val code = conn.responseCode
        if (code !in 200..299) throw IllegalStateException("HTTP $code")
        return conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }

    private fun cleanHtmlText(rawHtml: String): String {
        return rawHtml
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<li[^>]*>""", RegexOption.IGNORE_CASE), "\n• ")
            .replace(Regex("""<[^>]+>"""), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace(Regex("""[ \t\r]+"""), " ")
            .replace(Regex(""" *\n *"""), "\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    internal fun parseRoomsFromBuildingHtml(html: String): List<RoomSummary> {
        val linkRegex = Regex(
            """<a\b[^>]*href\s*=\s*["']([^"']*pokazSale[^"']*)["'][^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val salaIdRegex = Regex("""sala_id=([^&"'\s#]+)""", RegexOption.IGNORE_CASE)
        val rowRegex = Regex("""<tr\b[^>]*>(.*?)</tr>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val cellRegex = Regex("""<(?:td|th)\b[^>]*>(.*?)</(?:td|th)>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

        val genericLabels = setOf(
            "plan zajęć", "plan zajec", "plan", "szczegóły", "szczegoly",
            "pokaż", "pokaz", "zobacz", "więcej", "wiecej", "info"
        )
        fun isGeneric(text: String): Boolean = text.trim().lowercase() in genericLabels

        val seen = linkedMapOf<String, RoomSummary>()

        // Pass 1: parse table rows so we can associate room number cells with pokazSale links in the same row
        for (rowMatch in rowRegex.findAll(html)) {
            val rowHtml = rowMatch.groupValues[1]
            val rowLinks = linkRegex.findAll(rowHtml).toList()
            if (rowLinks.isEmpty()) continue
            val cells = cellRegex.findAll(rowHtml)
                .map { cleanHtmlText(it.groupValues[1]).replace("\n", " ").trim() }
                .filter { it.isNotBlank() && !isGeneric(it) }
                .toList()
            for (linkMatch in rowLinks) {
                val href = linkMatch.groupValues[1].replace("&amp;", "&")
                val salaId = salaIdRegex.find(href)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                if (salaId.isBlank()) continue
                val anchorText = cleanHtmlText(linkMatch.groupValues[2]).replace("\n", " ").trim()
                val candidate = when {
                    anchorText.isNotBlank() && !isGeneric(anchorText) -> anchorText
                    cells.isNotEmpty() -> cells.first()
                    else -> ""
                }
                if (candidate.isNotBlank()) {
                    val existing = seen[salaId]
                    if (existing == null || isGeneric(existing.number)) {
                        seen[salaId] = RoomSummary(id = salaId, number = candidate)
                    }
                }
            }
        }

        // Pass 2: fallback for any pokazSale links outside table rows (e.g. <li> or <div>)
        for (match in linkRegex.findAll(html)) {
            val href = match.groupValues[1].replace("&amp;", "&")
            val salaId = salaIdRegex.find(href)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if (salaId.isBlank()) continue
            val label = cleanHtmlText(match.groupValues[2]).replace("\n", " ").trim()
            if (label.isBlank() || isGeneric(label)) continue
            val existing = seen[salaId]
            if (existing == null || isGeneric(existing.number)) {
                seen[salaId] = RoomSummary(id = salaId, number = label)
            }
        }

        return seen.values.sortedWith(compareBy({ it.number.lowercase() }, { it.id }))
    }

    suspend fun fetchRoomsForBuilding(buildingId: String, profileUrl: String? = null): List<RoomSummary> = withContext(Dispatchers.IO) {
        val resolvedProfileUrl = profileUrl?.takeIf { it.isNotBlank() } ?: runCatching {
            val raw = fetchModuleJson(
                "services/geo/building2",
                mapOf("building_id" to buildingId, "fields" to "id|profile_url")
            )
            JSONObject(raw).optString("profile_url", "").trim().takeIf { it.isNotBlank() && it != "null" }
        }.getOrNull()

        val encodedId = OAuth1Signer.percentEncode(buildingId)
        val candidateUrls = buildList {
            if (resolvedProfileUrl != null) add(resolvedProfileUrl)
            add("https://usos.prz.edu.pl/kontroler.php?_action=katalog2/jednostki/pokazBudynek&bud_kod=$encodedId")
            add("https://usos.prz.edu.pl/kontroler.php?_action=katalog2/jednostki/pokazBudynek&budynek_id=$encodedId")
            add("https://usos.prz.edu.pl/kontroler.php?_action=katalog2/jednostki/pokazBudynek&bud_id=$encodedId")
        }.distinct()

        for (url in candidateUrls) {
            val parsed = runCatching { parseRoomsFromBuildingHtml(fetchPublicHtml(url)) }.getOrDefault(emptyList())
            if (parsed.isNotEmpty()) return@withContext parsed
        }
        emptyList()
    }

    private fun parseRoomAttributesFromHtml(html: String): List<Pair<String, String>> {
        val bodyHtml = Regex("""<body[^>]*>(.*)</body>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.getOrNull(1) ?: html
        val cleanedBody = bodyHtml
            .replace(Regex("""<script\b[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<style\b[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")

        val rowRegex = Regex("""<tr\b[^>]*>(.*?)</tr>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val cellRegex = Regex("""<(?:td|th)\b[^>]*>(.*?)</(?:td|th)>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

        val result = mutableListOf<Pair<String, String>>()
        val seenLabels = mutableSetOf<String>()
        for (rowMatch in rowRegex.findAll(cleanedBody)) {
            val cells = cellRegex.findAll(rowMatch.groupValues[1]).map { cleanHtmlText(it.groupValues[1]) }.toList()
            if (cells.size != 2) continue
            val label = cells[0].trimEnd(':').trim()
            val value = cells[1].trim()
            if (label.isBlank() || value.isBlank()) continue
            if (label.length > 50 || value.length > 600) continue
            val lowLabel = label.lowercase()
            if (lowLabel.contains("zaloguj") || lowLabel.contains("szukaj") || lowLabel.contains("język")) continue
            if (seenLabels.add(lowLabel)) {
                result.add(label to value)
            }
        }
        return result
    }

    suspend fun fetchBuildingDetails(buildingId: String, fallbackName: String): BuildingDetails = withContext(Dispatchers.IO) {
        val raw = runCatching {
            fetchModuleJson(
                "services/geo/building2",
                mapOf(
                    "building_id" to buildingId,
                    "fields" to "id|name|profile_url|postal_address|campus_name|location"
                )
            )
        }.getOrElse {
            runCatching {
                fetchModuleJson("services/geo/building2", mapOf("building_id" to buildingId))
            }.getOrDefault("{}")
        }

        val obj = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        val name = extractLang(obj.optJSONObject("name"), fallbackName).ifBlank { fallbackName }
        val campusName = extractLang(obj.optJSONObject("campus_name"), "").takeIf { it.isNotBlank() }
        val postalAddress = obj.optString("postal_address", "").trim().takeIf { it.isNotBlank() && it != "null" }
        val profileUrl = obj.optString("profile_url", "").trim().takeIf { it.isNotBlank() && it != "null" }
        val locObj = obj.optJSONObject("location")
        val lat = locObj?.optDouble("lat", Double.NaN)?.takeIf { !it.isNaN() }
        val lon = locObj?.optDouble("long", Double.NaN)?.takeIf { !it.isNaN() }

        val candidateUrls = buildList {
            if (profileUrl != null) add(profileUrl)
            add("https://usos.prz.edu.pl/kontroler.php?_action=katalog2/jednostki/pokazBudynek&budynek_id=${OAuth1Signer.percentEncode(buildingId)}")
            add("https://usos.prz.edu.pl/kontroler.php?_action=katalog2/jednostki/pokazBudynek&bud_id=${OAuth1Signer.percentEncode(buildingId)}")
        }.distinct()

        var rooms: List<RoomSummary> = emptyList()
        for (url in candidateUrls) {
            val parsed = runCatching { parseRoomsFromBuildingHtml(fetchPublicHtml(url)) }.getOrDefault(emptyList())
            if (parsed.isNotEmpty()) {
                rooms = parsed
                break
            }
        }

        BuildingDetails(
            id = obj.optString("id", buildingId).ifBlank { buildingId },
            name = name,
            campusName = campusName,
            postalAddress = postalAddress,
            lat = lat,
            lon = lon,
            profileUrl = profileUrl ?: candidateUrls.firstOrNull(),
            rooms = rooms
        )
    }

    suspend fun fetchRoomDetails(roomId: String, fallbackNumber: String, buildingName: String?): RoomDetails = withContext(Dispatchers.IO) {
        val webUrl = "https://usos.prz.edu.pl/kontroler.php?_action=katalog2/jednostki/pokazSale&sala_id=${OAuth1Signer.percentEncode(roomId)}"

        val roomObj = runCatching {
            JSONObject(fetchModuleJson("services/geo/room", mapOf("room_id" to roomId)))
        }.getOrNull()
        val number = roomObj?.optString("number", "")?.trim()?.takeIf { it.isNotBlank() && it != "null" } ?: fallbackNumber
        val bName = extractLang(roomObj?.optJSONObject("building_name"), "").takeIf { it.isNotBlank() } ?: buildingName
        val typeLabel = when (roomObj?.optString("type", "")?.trim()?.uppercase()) {
            "D" -> "Sala dydaktyczna"
            "P" -> "Pokój pracowniczy"
            else -> null
        }

        val attributes = runCatching {
            parseRoomAttributesFromHtml(fetchPublicHtml(webUrl))
        }.getOrDefault(emptyList())

        val (schedule, scheduleNote) = fetchRoomScheduleInternal(roomId, LocalDate.now(), 7)

        RoomDetails(
            id = roomId,
            number = number,
            buildingName = bName,
            typeLabel = typeLabel,
            attributes = attributes,
            schedule = schedule,
            webUrl = webUrl,
            scheduleNote = scheduleNote
        )
    }

    suspend fun fetchRoomScheduleForDate(roomId: String, date: LocalDate): Pair<List<RoomScheduleEntry>, String?> =
        withContext(Dispatchers.IO) {
            fetchRoomScheduleInternal(roomId, date, 1)
        }

    private suspend fun fetchRoomScheduleInternal(
        roomId: String,
        startDate: LocalDate,
        days: Int
    ): Pair<List<RoomScheduleEntry>, String?> {
        val startStr = startDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        var scheduleNote: String? = null
        val schedule = runCatching {
            val ttRaw = runCatching {
                fetchModuleJson(
                    "services/tt/room",
                    mapOf(
                        "room_id" to roomId,
                        "start" to startStr,
                        "days" to days.toString(),
                        "fields" to "start_time|end_time|name|classtype_name|group_number"
                    )
                )
            }.getOrElse {
                fetchModuleJson(
                    "services/tt/room",
                    mapOf(
                        "room_id" to roomId,
                        "start" to startStr,
                        "days" to days.toString()
                    )
                )
            }
            val arr = JSONArray(ttRaw)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val startIso = item.optString("start_time", "")
                    val endIso = item.optString("end_time", "")
                    if (startIso.length < 16) continue
                    add(
                        RoomScheduleEntry(
                            dateYmd = startIso.substring(0, 10),
                            startTime = startIso.substring(11, 16),
                            endTime = if (endIso.length >= 16) endIso.substring(11, 16) else startIso.substring(11, 16),
                            courseName = extractLang(item.optJSONObject("name"), "Zajęcia"),
                            classType = extractLang(item.optJSONObject("classtype_name"), ""),
                            groupNumber = item.optString("group_number", "").trim().takeIf { it != "null" }.orEmpty()
                        )
                    )
                }
            }.sortedWith(compareBy({ it.dateYmd }, { it.startTime }))
        }.getOrElse { err ->
            scheduleNote = "Plan sali z USOS API niedostępny (${err.message?.take(60) ?: "błąd"})."
            emptyList()
        }
        return schedule to scheduleNote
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

    suspend fun fetchSchedule(
        daysBack: Int = 7,
        daysForward: Int = 49,
        includeSemesterHistory: Boolean = false
    ): ScheduleFetchResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        val (start, endExclusive) = ScheduleFetchResult.windowFor(
            today,
            daysBack,
            daysForward,
            includeSemesterHistory
        )
        val totalDays = java.time.temporal.ChronoUnit.DAYS.between(start, endExclusive).toInt()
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
                val room = item.optString("room_number", "").trim().takeIf { it.isNotBlank() && it != "null" }.orEmpty()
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

        val events = rawEvents.map { (event, lecIds) ->
            val resolvedLecturers = lecIds.mapNotNull { lecturerNames[it] }.distinct().joinToString(", ")
            if (resolvedLecturers.isNotBlank()) event.copy(lecturer = resolvedLecturers) else event
        }.distinctBy { listOf(it.dateYmd, it.startTime, it.endTime, it.courseName, it.classType) }
        ScheduleFetchResult(events, start, endExclusive)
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

        val courseEcts = fetchCourseEctsMap(courseNames.keys.toList())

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
                    val ectsValue = courseEcts[courseId] ?: 0.0

                    parseExamGradesArray(
                        examsArr = courseGradesObj.optJSONArray("course_grades"),
                        termId = termId,
                        termName = termName,
                        courseId = courseId,
                        courseName = courseName,
                        classType = "Przedmiot",
                        idPrefix = "cg",
                        ects = ectsValue,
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
                                ects = ectsValue,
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

    private fun fetchCourseEctsMap(courseIds: List<String>): Map<String, Double> {
        if (courseIds.isEmpty()) return emptyMap()
        val distinctIds = courseIds.distinct()
        val result = mutableMapOf<String, Double>()
        for (chunk in distinctIds.chunked(40)) {
            runCatching {
                val raw = signedGet(
                    "${auth.baseUrl}/services/courses/courses",
                    mapOf(
                        "course_ids" to chunk.joinToString("|"),
                        "fields" to "id|ects_credits_simplified"
                    ),
                    auth.accessToken,
                    auth.accessTokenSecret
                )
                val obj = JSONObject(raw)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val cid = keys.next()
                    val cObj = obj.optJSONObject(cid) ?: continue
                    val ects = cObj.optDouble("ects_credits_simplified", Double.NaN)
                    if (!ects.isNaN() && ects > 0.0) {
                        result[cid] = ects
                    }
                }
            }
        }
        for (cid in distinctIds) {
            if (result.containsKey(cid)) continue
            runCatching {
                val raw = signedGet(
                    "${auth.baseUrl}/services/courses/course",
                    mapOf("course_id" to cid),
                    auth.accessToken,
                    auth.accessTokenSecret
                )
                val cObj = JSONObject(raw)
                val ects = cObj.optDouble("ects_credits_simplified", Double.NaN)
                    .takeIf { !it.isNaN() && it > 0.0 }
                    ?: cObj.optDouble("ects", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                if (ects != null) {
                    result[cid] = ects
                }
            }
        }
        return result
    }

    private fun parseDistArray(arr: JSONArray?, out: MutableList<GradeDistributionBar>) {
        if (arr == null) return
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val symbol = item.optString("grade_symbol", "").trim()
            val pct = item.optDouble("percentage", Double.NaN)
            if (symbol.isNotBlank() && !pct.isNaN()) {
                out.add(GradeDistributionBar(symbol = symbol, percentage = pct))
            }
        }
    }

    private fun parseDistributionJson(raw: String): List<GradeDistributionBar> {
        val trimmed = raw.trim()
        val bars = mutableListOf<GradeDistributionBar>()
        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                if (item.has("grades_distribution")) {
                    parseDistArray(item.optJSONArray("grades_distribution"), bars)
                    if (bars.isNotEmpty()) break
                } else if (item.has("grade_symbol")) {
                    parseDistArray(arr, bars)
                    break
                }
            }
        } else if (trimmed.startsWith("{")) {
            val obj = JSONObject(trimmed)
            parseDistArray(obj.optJSONArray("grades_distribution"), bars)
        }
        return bars
    }

    private fun findExamIdsForCourse(termId: String, courseId: String): List<String> {
        val raw = signedGet(
            "${auth.baseUrl}/services/grades/terms2",
            mapOf(
                "term_ids" to termId,
                "fields" to "exam_id|value_symbol"
            ),
            auth.accessToken,
            auth.accessTokenSecret
        )
        val root = JSONObject(raw)
        val courseObj = root.optJSONObject(termId)?.optJSONObject(courseId) ?: return emptyList()
        val ids = mutableListOf<String>()
        fun collectFromArr(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val direct = item.optString("exam_id", "").trim()
                if (direct.isNotBlank() && direct != "null") ids.add(direct)
                val keys = item.keys()
                while (keys.hasNext()) {
                    val sub = item.optJSONObject(keys.next()) ?: continue
                    val subId = sub.optString("exam_id", "").trim()
                    if (subId.isNotBlank() && subId != "null") ids.add(subId)
                }
            }
        }
        collectFromArr(courseObj.optJSONArray("course_grades"))
        val unitObj = courseObj.optJSONObject("course_units_grades")
        if (unitObj != null) {
            val uKeys = unitObj.keys()
            while (uKeys.hasNext()) {
                collectFromArr(unitObj.optJSONArray(uKeys.next()))
            }
        }
        return ids.distinct()
    }

    suspend fun fetchGradeDistribution(grade: GradeItem): CourseGradeDistribution = withContext(Dispatchers.IO) {
        if (grade.courseId.isBlank() || grade.termId.isBlank()) {
            return@withContext CourseGradeDistribution(
                courseId = grade.courseId,
                termId = grade.termId,
                courseName = grade.courseName,
                bars = emptyList(),
                note = "Brak identyfikatora przedmiotu lub semestru do pobrania rozkładu ocen."
            )
        }

        val editionRes = runCatching {
            val raw = signedGet(
                "${auth.baseUrl}/services/examrep/course_edition2",
                mapOf(
                    "course_id" to grade.courseId,
                    "term_id" to grade.termId,
                    "fields" to "grades_distribution"
                ),
                auth.accessToken,
                auth.accessTokenSecret
            )
            parseDistributionJson(raw)
        }
        val editionBars = editionRes.getOrNull().orEmpty()
        if (editionBars.isNotEmpty()) {
            return@withContext CourseGradeDistribution(
                courseId = grade.courseId,
                termId = grade.termId,
                courseName = grade.courseName,
                bars = editionBars
            )
        }

        var lastErr: Throwable? = editionRes.exceptionOrNull()
        val examIds = runCatching { findExamIdsForCourse(grade.termId, grade.courseId) }.getOrDefault(emptyList())
        for (examId in examIds) {
            val examRes = runCatching {
                val raw = signedGet(
                    "${auth.baseUrl}/services/examrep/exam",
                    mapOf(
                        "id" to examId,
                        "fields" to "grades_distribution"
                    ),
                    auth.accessToken,
                    auth.accessTokenSecret
                )
                parseDistributionJson(raw)
            }
            val examBars = examRes.getOrNull().orEmpty()
            if (examBars.isNotEmpty()) {
                return@withContext CourseGradeDistribution(
                    courseId = grade.courseId,
                    termId = grade.termId,
                    courseName = grade.courseName,
                    bars = examBars
                )
            }
            if (examRes.isFailure) lastErr = examRes.exceptionOrNull()
        }

        val msg = lastErr?.message.orEmpty()
        val note = if (msg.contains("403") || msg.contains("401")) {
            "USOS PRz udostępnia rozkład ocen tylko prowadzącym lub w widoku WWW USOSweb."
        } else if (msg.isNotBlank()) {
            "Brak opublikowanego rozkładu ocen (${msg.take(90)})."
        } else {
            "Brak opublikowanego rozkładu ocen dla tego przedmiotu."
        }
        CourseGradeDistribution(
            courseId = grade.courseId,
            termId = grade.termId,
            courseName = grade.courseName,
            bars = emptyList(),
            note = note
        )
    }

    @Volatile
    var lastTestsDebugInfo: String? = null

    suspend fun fetchTests(): List<TestItem> = withContext(Dispatchers.IO) {
        lastTestsDebugInfo = null
        val now = System.currentTimeMillis()
        fun parseParticipantTests(rawJson: String): LinkedHashMap<String, MutableList<JSONObject>> {
            val map = linkedMapOf<String, MutableList<JSONObject>>()
            val trimmed = rawJson.trim()
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val ce = item.optJSONObject("course_edition")
                    val ceTerm = ce?.optJSONObject("term")?.optString("id", "")?.takeIf { it.isNotBlank() }
                        ?: ce?.optString("term_id", "")?.takeIf { it.isNotBlank() }
                    val termId = item.optString("term_id", "").ifBlank { ceTerm ?: "default" }
                    map.getOrPut(termId) { mutableListOf() }.add(item)
                }
                return map
            }
            val obj = JSONObject(trimmed)
            val testsObj = obj.optJSONObject("tests")
            val testsArr = obj.optJSONArray("tests") ?: obj.optJSONArray("items")
            if (testsObj != null) {
                val tKeys = testsObj.keys()
                while (tKeys.hasNext()) {
                    val termId = tKeys.next()
                    val arr = testsObj.optJSONArray(termId)
                    if (arr != null) {
                        val list = map.getOrPut(termId) { mutableListOf() }
                        for (i in 0 until arr.length()) {
                            arr.optJSONObject(i)?.let { list.add(it) }
                        }
                    } else {
                        testsObj.optJSONObject(termId)?.let { termMap ->
                            val list = map.getOrPut(termId) { mutableListOf() }
                            if (termMap.has("node_id") || termMap.has("id") || termMap.has("root")) {
                                list.add(termMap)
                            } else {
                                val nodeKeys = termMap.keys()
                                while (nodeKeys.hasNext()) {
                                    val nk = nodeKeys.next()
                                    termMap.optJSONObject(nk)?.let { list.add(it) }
                                }
                            }
                        }
                    }
                }
            } else if (testsArr != null) {
                for (i in 0 until testsArr.length()) {
                    val item = testsArr.optJSONObject(i) ?: continue
                    val ce = item.optJSONObject("course_edition")
                    val ceTerm = ce?.optJSONObject("term")?.optString("id", "")?.takeIf { it.isNotBlank() }
                        ?: ce?.optString("term_id", "")?.takeIf { it.isNotBlank() }
                    val termId = item.optString("term_id", "").ifBlank { ceTerm ?: "default" }
                    map.getOrPut(termId) { mutableListOf() }.add(item)
                }
            }
            return map
        }

        val p2Fields = "course_edition[course[id|name]|term[id]]|root[id|name|description|type]"
        val rawParticipant2Active = runCatching {
            signedGet(
                "${auth.baseUrl}/services/crstests/participant2",
                mapOf("active_terms_only" to "true", "fields" to p2Fields),
                auth.accessToken,
                auth.accessTokenSecret
            )
        }.getOrElse {
            runCatching {
                signedGet(
                    "${auth.baseUrl}/services/crstests/participant2",
                    mapOf("active_terms_only" to "true"),
                    auth.accessToken,
                    auth.accessTokenSecret
                )
            }.getOrNull()
        }

        var testsByTerm = if (rawParticipant2Active != null) {
            runCatching { parseParticipantTests(rawParticipant2Active) }.getOrDefault(linkedMapOf())
        } else linkedMapOf()

        var rawParticipant2All: String? = null
        if (testsByTerm.isEmpty()) {
            rawParticipant2All = runCatching {
                signedGet(
                    "${auth.baseUrl}/services/crstests/participant2",
                    mapOf("active_terms_only" to "false", "fields" to p2Fields),
                    auth.accessToken,
                    auth.accessTokenSecret
                )
            }.getOrElse {
                runCatching {
                    signedGet(
                        "${auth.baseUrl}/services/crstests/participant2",
                        mapOf("active_terms_only" to "false"),
                        auth.accessToken,
                        auth.accessTokenSecret
                    )
                }.getOrNull()
            }
            if (rawParticipant2All != null) {
                testsByTerm = runCatching { parseParticipantTests(rawParticipant2All) }.getOrDefault(linkedMapOf())
            }
        }

        if (testsByTerm.isEmpty()) {
            val rawDefault = signedGet(
                "${auth.baseUrl}/services/crstests/participant",
                emptyMap(),
                auth.accessToken,
                auth.accessTokenSecret
            )
            testsByTerm = parseParticipantTests(rawDefault)
            if (testsByTerm.isEmpty()) {
                lastTestsDebugInfo = "p2a=${rawParticipant2Active?.take(80)} | p2all=${rawParticipant2All?.take(80)} | p1=${rawDefault.take(120)}"
            }
        }
        if (testsByTerm.isEmpty()) return@withContext emptyList()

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
        for ((termId, rootList) in testsByTerm) {
            for (rootObj in rootList) {
                val rootNodeObj = rootObj.optJSONObject("root") ?: rootObj
                val rootNodeId = rootNodeObj.optString("node_id", "")
                    .ifBlank { rootNodeObj.optString("id", "") }
                    .ifBlank { rootObj.optString("root_node_id", "") }
                    .ifBlank { rootObj.optString("node_id", "") }
                    .ifBlank { rootObj.optString("id", "") }
                if (rootNodeId.isBlank()) continue
                val ceObj = rootObj.optJSONObject("course_edition")
                val nestedCourse = ceObj?.optJSONObject("course") ?: rootObj.optJSONObject("course")
                val courseId = nestedCourse?.optString("id", "")
                    ?.ifBlank { nestedCourse.optString("course_id", "") }
                    ?.ifBlank { ceObj?.optString("course_id", "").orEmpty() }
                    ?: ceObj?.optString("course_id", "").orEmpty()
                val courseName = extractLang(nestedCourse?.optJSONObject("name"), "")
                    .ifBlank { extractLang(ceObj?.optJSONObject("course_name"), "") }
                    .ifBlank { extractLang(ceObj?.optJSONObject("name"), courseId.ifBlank { "Przedmiot" }) }
                val rootTitle = extractLang(rootNodeObj.optJSONObject("name"), "")
                    .ifBlank { extractLang(rootObj.optJSONObject("name"), "Sprawdzian") }
                val rootDesc = extractLang(rootNodeObj.optJSONObject("description"), "")
                    .ifBlank { extractLang(rootObj.optJSONObject("description"), "") }

                var treeError: String? = null
                val treeObj = runCatching {
                    val node2Raw = signedGet(
                        "${auth.baseUrl}/services/crstests/node2",
                        mapOf(
                            "node_id" to rootNodeId,
                            "fields" to "id|type|name|description|subnodes_deep|task_node_details"
                        ),
                        auth.accessToken,
                        auth.accessTokenSecret
                    )
                    JSONObject(node2Raw)
                }.getOrElse { errNode2 ->
                    runCatching {
                        val node2Min = signedGet(
                            "${auth.baseUrl}/services/crstests/node2",
                            mapOf(
                                "node_id" to rootNodeId,
                                "fields" to "id|type|name|subnodes_deep"
                            ),
                            auth.accessToken,
                            auth.accessTokenSecret
                        )
                        JSONObject(node2Min)
                    }.getOrElse {
                        runCatching {
                            val nodeRaw = signedGet(
                                "${auth.baseUrl}/services/crstests/node",
                                mapOf(
                                    "node_id" to rootNodeId,
                                    "recursive" to "true",
                                    "fields" to "node_id|type|name|description|subnodes|points_max"
                                ),
                                auth.accessToken,
                                auth.accessTokenSecret
                            )
                            JSONObject(nodeRaw)
                        }.getOrElse { err1 ->
                            runCatching {
                                val rootRaw = signedGet(
                                    "${auth.baseUrl}/services/crstests/root_node",
                                    mapOf(
                                        "node_id" to rootNodeId,
                                        "fields" to "node_id|name|description|course_edition"
                                    ),
                                    auth.accessToken,
                                    auth.accessTokenSecret
                                )
                                JSONObject(rootRaw)
                            }.getOrElse { err3 ->
                                treeError = err3.message ?: err1.message ?: errNode2.message
                                null
                            }
                        }
                    }
                }

                val leafNodes = mutableListOf<NodeMeta>()
                if (treeObj != null) {
                    fun walk(node: JSONObject, prefix: String) {
                        val nId = node.optString("node_id", "").ifBlank { node.optString("id", "") }
                        val nType = node.optString("type", "")
                        val nName = extractLang(node.optJSONObject("name"), "")
                        val nDesc = extractLang(node.optJSONObject("description"), "")
                        val taskDetails = node.optJSONObject("task_node_details")
                        val maxPts = when {
                            taskDetails != null && taskDetails.has("points_max") && !taskDetails.isNull("points_max") ->
                                taskDetails.optDouble("points_max").takeIf { !it.isNaN() }
                            node.has("points_max") && !node.isNull("points_max") ->
                                node.optDouble("points_max").takeIf { !it.isNaN() }
                            else -> null
                        }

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

                        val subnodes = node.optJSONArray("subnodes_deep") ?: node.optJSONArray("subnodes")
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
                    val fallbackDesc = rootDesc.ifBlank {
                        if (treeError != null) "Szczegóły sprawdzianu chwilowo niedostępne po stronie serwera USOS PRz."
                        else ""
                    }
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
                            description = fallbackDesc
                        )
                    )
                }
            }
        }

        if (collectedNodes.isEmpty()) {
            lastTestsDebugInfo = "terms=${testsByTerm.keys}, first=${testsByTerm.values.firstOrNull()?.firstOrNull()?.toString()?.take(180)}"
            return@withContext emptyList()
        }

        data class PointInfo(val points: Double?, val comment: String, val lastChanged: String)
        data class GradeInfo(val symbol: String?, val comment: String, val lastChanged: String)

        val pointsByNode = mutableMapOf<String, PointInfo>()
        val gradesByNode = mutableMapOf<String, GradeInfo>()

        fun handlePointObj(nId: String, p: JSONObject) {
            if (nId.isBlank()) return
            val pts = if (p.has("points") && !p.isNull("points")) p.optDouble("points").takeIf { !it.isNaN() } else null
            pointsByNode[nId] = PointInfo(
                points = pts,
                comment = p.optString("comment", "").takeIf { it.isNotBlank() && it != "null" }
                    ?: p.optString("public_comment", "").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                lastChanged = p.optString("last_changed", "").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
            )
        }

        fun handleGradeObj(nId: String, g: JSONObject) {
            if (nId.isBlank()) return
            val gradeObj = g.optJSONObject("grade") ?: g.optJSONObject("grade_value")
            val symbol = gradeObj?.optString("symbol", "")?.takeIf { it.isNotBlank() && it != "null" }
                ?: g.optString("grade", "").takeIf { it.isNotBlank() && it != "null" }
            gradesByNode[nId] = GradeInfo(
                symbol = symbol,
                comment = g.optString("public_comment", "").takeIf { it.isNotBlank() && it != "null" }
                    ?: g.optString("comment", "").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                lastChanged = g.optString("last_changed", "").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
            )
        }

        for ((_, treeNodes) in collectedNodes.groupBy { it.rootId }) {
            val treeNodeIds = treeNodes.map { it.nodeId }.distinct()
            for (chunk in treeNodeIds.chunked(50)) {
                val idsParam = chunk.joinToString("|")
                val batchPointsOk = runCatching {
                    val pRaw = signedGet(
                        "${auth.baseUrl}/services/crstests/user_points",
                        mapOf("node_ids" to idsParam),
                        auth.accessToken,
                        auth.accessTokenSecret
                    ).trim()
                    if (pRaw.startsWith("[")) {
                        val pArr = JSONArray(pRaw)
                        for (i in 0 until pArr.length()) {
                            val p = pArr.optJSONObject(i) ?: continue
                            handlePointObj(p.optString("node_id", ""), p)
                        }
                    } else if (pRaw.startsWith("{")) {
                        val pObj = JSONObject(pRaw)
                        val keys = pObj.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            val p = pObj.optJSONObject(key) ?: continue
                            handlePointObj(p.optString("node_id", key).ifBlank { key }, p)
                        }
                    }
                }.isSuccess

                if (!batchPointsOk) {
                    for (nid in chunk) {
                        runCatching {
                            val pRaw = signedGet(
                                "${auth.baseUrl}/services/crstests/user_points",
                                mapOf("node_id" to nid),
                                auth.accessToken,
                                auth.accessTokenSecret
                            ).trim()
                            if (pRaw.startsWith("{")) {
                                val p = JSONObject(pRaw)
                                if (p.has("points") || p.has("comment") || p.has("node_id")) {
                                    handlePointObj(p.optString("node_id", nid).ifBlank { nid }, p)
                                }
                            }
                        }
                    }
                }

                runCatching {
                    val gRaw = signedGet(
                        "${auth.baseUrl}/services/crstests/user_grades",
                        mapOf("node_ids" to idsParam),
                        auth.accessToken,
                        auth.accessTokenSecret
                    ).trim()
                    if (gRaw.startsWith("[")) {
                        val gArr = JSONArray(gRaw)
                        for (i in 0 until gArr.length()) {
                            val g = gArr.optJSONObject(i) ?: continue
                            handleGradeObj(g.optString("node_id", ""), g)
                        }
                    } else if (gRaw.startsWith("{")) {
                        val gObj = JSONObject(gRaw)
                        val keys = gObj.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            val g = gObj.optJSONObject(key) ?: continue
                            handleGradeObj(g.optString("node_id", key).ifBlank { key }, g)
                        }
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
                updatedAt = now,
                termId = meta.termId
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
        ects: Double,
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
                        ects = ects,
                        examSession = sessionNum,
                        dateModified = gMap.optString("date_modified", "").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                        comment = gMap.optString("comment", "").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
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
                        ects = ects,
                        examSession = sessionNum,
                        dateModified = g.optString("date_modified", "").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                        comment = g.optString("comment", "").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                        updatedAt = now
                    )
                )
            }
        }
    }

    private fun fetchUserProfilesBatch(userIds: List<String>): Map<String, GroupPerson> {
        val result = mutableMapOf<String, GroupPerson>()
        for (chunk in userIds.distinct().chunked(50)) {
            val raw = signedGet(
                "${auth.baseUrl}/services/users/users",
                mapOf(
                    "user_ids" to chunk.joinToString("|"),
                    "fields" to "id|first_name|last_name|titles|photo_urls"
                ),
                auth.accessToken,
                auth.accessTokenSecret
            )
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val u = obj.optJSONObject(id) ?: continue
                val name = formatUserDisplayName(u)
                if (name.isBlank()) continue
                result[id] = GroupPerson(
                    id = id,
                    displayName = name,
                    photoUrl = extractBestPhotoUrl(u.optJSONObject("photo_urls"))
                )
            }
        }
        return result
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

    private fun formatUserDisplayName(u: JSONObject): String {
        val titlesObj = u.optJSONObject("titles")
        val before = titlesObj?.optString("before", "")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val after = titlesObj?.optString("after", "")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val first = u.optString("first_name", "").trim()
        val last = u.optString("last_name", "").trim()
        return listOf(before, first, last, after).filter { it.isNotBlank() }.joinToString(" ").trim()
    }

    private fun extractBestPhotoUrl(photoUrls: JSONObject?, preferLarge: Boolean = false): String? {
        if (photoUrls == null) return null
        val preferredKeys = if (preferLarge) {
            listOf("200x250", "original", "100x125", "50x50")
        } else {
            listOf("100x125", "50x50", "200x250", "original")
        }
        for (key in preferredKeys) {
            val url = photoUrls.optString(key, "").trim()
            if (url.isNotBlank() && url != "null") return url
        }
        val keys = photoUrls.keys()
        while (keys.hasNext()) {
            val url = photoUrls.optString(keys.next(), "").trim()
            if (url.isNotBlank() && url != "null") return url
        }
        return null
    }

    private fun extractGroupPersonList(arr: JSONArray?): List<GroupPerson> {
        if (arr == null) return emptyList()
        return buildList {
            for (j in 0 until arr.length()) {
                val u = arr.optJSONObject(j) ?: continue
                val name = formatUserDisplayName(u)
                if (name.isBlank()) continue
                add(
                    GroupPerson(
                        id = u.optString("id", "").trim(),
                        displayName = name,
                        photoUrl = extractBestPhotoUrl(u.optJSONObject("photo_urls"))
                    )
                )
            }
        }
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
