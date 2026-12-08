package pl.edu.prz.usos.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.Html
import android.text.style.URLSpan
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Grade
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pl.edu.prz.usos.data.local.AppModule
import pl.edu.prz.usos.data.local.ModuleConfig
import pl.edu.prz.usos.data.local.ModulePlacement
import pl.edu.prz.usos.data.local.PrzFaculty
import pl.edu.prz.usos.data.local.UsosRepository
import pl.edu.prz.usos.data.model.BuildingDetails
import pl.edu.prz.usos.data.model.BuildingSummary
import pl.edu.prz.usos.data.model.GroupPerson
import pl.edu.prz.usos.data.model.RoomDetails
import pl.edu.prz.usos.data.remote.AuthPreferences
import pl.edu.prz.usos.data.remote.KrkKartaDetails
import pl.edu.prz.usos.data.remote.KrkSyllabusRepository
import pl.edu.prz.usos.data.remote.PrzAcademicCalendarData
import pl.edu.prz.usos.data.remote.PrzAcademicCalendarRepository
import pl.edu.prz.usos.data.remote.UsosApiClient
import pl.edu.prz.usos.ui.theme.LocalAppHeaderColors
import pl.edu.prz.usos.ui.theme.PrzGold
import pl.edu.prz.usos.ui.theme.PrzGoldLight
import pl.edu.prz.usos.ui.theme.PrzNavy
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun MoreHubScreen(
    modulesConfig: List<ModuleConfig>,
    authPrefs: AuthPreferences,
    selectedFaculty: PrzFaculty = PrzFaculty.WEII,
    repository: UsosRepository? = null,
    onSelectPerson: (GroupPerson) -> Unit = {},
    onOpenCoreModule: (AppModule) -> Unit
) {
    val visibleTiles = remember(modulesConfig) {
        modulesConfig.filter { it.placement == ModulePlacement.TILE }.map { it.module }
    }
    var activeApiTile by remember { mutableStateOf<AppModule?>(null) }
    var showBuildingsScreen by remember { mutableStateOf(false) }
    var showBuildingsMapScreen by remember { mutableStateOf(false) }
    var showStudyProgramsScreen by remember { mutableStateOf(false) }
    var initialBuildingForRooms by remember { mutableStateOf<BuildingSummary?>(null) }
    var pendingCourseOpen by remember { mutableStateOf<Pair<String, String>?>(null) }

    if (showBuildingsScreen) {
        BuildingsAndRoomsScreen(
            authPrefs = authPrefs,
            initialBuilding = initialBuildingForRooms,
            onBack = {
                showBuildingsScreen = false
                initialBuildingForRooms = null
            }
        )
        return
    }

    if (showBuildingsMapScreen) {
        BuildingsMapScreen(
            authPrefs = authPrefs,
            onOpenBuildingRooms = { bId, bName ->
                initialBuildingForRooms = BuildingSummary(id = bId, name = bName)
                showBuildingsMapScreen = false
                showBuildingsScreen = true
            },
            onBack = { showBuildingsMapScreen = false }
        )
        return
    }

    if (showStudyProgramsScreen) {
        StudyProgramsScreen(
            authPrefs = authPrefs,
            initialFaculty = selectedFaculty,
            onOpenCourseFromPlan = { courseName, kartaUrl ->
                pendingCourseOpen = courseName to kartaUrl
                showStudyProgramsScreen = false
                activeApiTile = AppModule.COURSES
            },
            onBack = { showStudyProgramsScreen = false }
        )
        return
    }

    activeApiTile?.let { tile ->
        MoreTileDetailScreen(
            tile = tile,
            authPrefs = authPrefs,
            selectedFaculty = selectedFaculty,
            repository = repository,
            onSelectPerson = onSelectPerson,
            initialCoursePair = if (tile == AppModule.COURSES) pendingCourseOpen else null,
            onConsumeInitialCourse = { pendingCourseOpen = null },
            onBack = {
                activeApiTile = null
                pendingCourseOpen = null
            }
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val header = LocalAppHeaderColors.current
        Surface(color = header.background, contentColor = header.content, shadowElevation = 4.dp) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                Text(
                    text = "Więcej usług i kafelków",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Wydział: ${selectedFaculty.shortName} • układ zmienisz w zakładce Konto",
                    style = MaterialTheme.typography.labelSmall,
                    color = header.subContent
                )
            }
        }

        if (visibleTiles.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Brak kafelków w tej sekcji.\nUstaw wybrane moduły jako „Kafelek” w zakładce Konto.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp)
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(visibleTiles, key = { it.id }) { tile ->
                    MoreTileCard(
                        tile = tile,
                        onClick = {
                            when {
                                tile == AppModule.BUILDINGS -> showBuildingsScreen = true
                                tile == AppModule.BUILDINGS_MAP -> showBuildingsMapScreen = true
                                tile == AppModule.PROGRAMS -> showStudyProgramsScreen = true
                                tile.apiPath == null -> onOpenCoreModule(tile)
                                else -> activeApiTile = tile
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MoreTileCard(tile: AppModule, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = tileIcon(tile),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = tile.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = tile.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoreTileDetailScreen(
    tile: AppModule,
    authPrefs: AuthPreferences,
    selectedFaculty: PrzFaculty,
    repository: UsosRepository? = null,
    onSelectPerson: (GroupPerson) -> Unit = {},
    initialCoursePair: Pair<String, String>? = null,
    onConsumeInitialCourse: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apiClient = remember { UsosApiClient(authPrefs) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var contentText by remember { mutableStateOf("") }
    var tileCards by remember { mutableStateOf<List<TileCardItem>>(emptyList()) }
    var courseItems by remember { mutableStateOf<List<CourseSearchItem>>(emptyList()) }
    var isIndexingCourses by remember { mutableStateOf(false) }
    var selectedCourse by remember { mutableStateOf<CourseDetails?>(null) }
    var newsItems by remember { mutableStateOf<List<NewsArticleItem>>(emptyList()) }
    var selectedNews by remember { mutableStateOf<NewsArticleItem?>(null) }
    var selectedThesis by remember { mutableStateOf<ThesisDetailsItem?>(null) }
    var calendarData by remember { mutableStateOf<PrzAcademicCalendarData?>(null) }
    var buildingItems by remember { mutableStateOf<List<BuildingSummary>>(emptyList()) }
    var selectedBuilding by remember { mutableStateOf<BuildingDetails?>(null) }
    var selectedRoom by remember { mutableStateOf<RoomDetails?>(null) }
    var roomFilter by remember { mutableStateOf("") }
    var isOfflineCache by remember { mutableStateOf(false) }

    val needsSearch = tile == AppModule.COURSES || tile == AppModule.PEOPLE || tile == AppModule.THESES

    fun applyRawResponse(raw: String) {
        if (tile == AppModule.COURSES) {
            tileCards = emptyList()
            buildingItems = emptyList()
            newsItems = emptyList()
            courseItems = parseCourseSearchItems(raw)
            contentText = if (courseItems.isEmpty()) "Brak wyników w USOS API." else ""
        } else if (tile == AppModule.NEWS) {
            tileCards = emptyList()
            courseItems = emptyList()
            buildingItems = emptyList()
            newsItems = parseNewsItems(raw)
            contentText = if (newsItems.isEmpty()) "Brak aktualności w USOS." else ""
        } else if (tile == AppModule.BUILDINGS) {
            tileCards = emptyList()
            courseItems = emptyList()
            buildingItems = parseBuildingSummaries(raw)
            contentText = if (buildingItems.isEmpty()) "Brak budynków w USOS." else ""
        } else {
            courseItems = emptyList()
            buildingItems = emptyList()
            val cards = parseTileCards(tile, raw)
            if (cards != null) {
                tileCards = cards.items
                contentText = if (cards.items.isEmpty()) cards.emptyMessage else ""
            } else {
                tileCards = emptyList()
                contentText = formatTileResponse(tile, raw)
            }
        }
    }

    fun loadTile(query: String = "") {
        val apiPath = tile.apiPath ?: return
        scope.launch {
            isLoading = true
            isOfflineCache = false
            selectedCourse = null
            selectedNews = null
            selectedBuilding = null
            selectedRoom = null
            roomFilter = ""
            if (tile == AppModule.CALENDAR) {
                try {
                    calendarData = PrzAcademicCalendarRepository.fetchAndCache(context)
                } catch (_: Exception) {
                    calendarData = PrzAcademicCalendarRepository.loadCached(context)
                        ?: PrzAcademicCalendarRepository.getBuiltinFallback()
                    isOfflineCache = true
                } finally {
                    isLoading = false
                }
                return@launch
            }
            if (tile == AppModule.COURSES && query.isBlank()) {
                val courseCache = File(context.filesDir, "courses_index_cache_v1.json")
                if (courseCache.exists() && courseItems.isEmpty()) {
                    val cachedList = withContext(Dispatchers.IO) {
                        runCatching { parseCourseIndexCache(courseCache.readText()) }.getOrDefault(emptyList())
                    }
                    if (cachedList.isNotEmpty()) {
                        courseItems = cachedList
                        isLoading = false
                        return@launch
                    }
                }
                isLoading = false
                isIndexingCourses = true
                try {
                    val collected = linkedMapOf<String, CourseSearchItem>()
                    var start = 0
                    var keepPaging = true
                    while (keepPaging && start < 400) {
                        val pageRes = runCatching {
                            apiClient.fetchModuleJson(
                                "services/courses/search",
                                mapOf("lang" to "pl", "num" to "20", "start" to start.toString())
                            )
                        }.getOrNull() ?: break
                        val pageItems = parseCourseSearchItems(pageRes)
                        if (pageItems.isEmpty()) break
                        for (it in pageItems) {
                            if (it.courseId.isNotBlank()) collected.putIfAbsent(it.courseId, it)
                        }
                        courseItems = collected.values.sortedBy { it.name.lowercase() }
                        val nextPage = runCatching { JSONObject(pageRes).optBoolean("next_page", false) }.getOrDefault(false)
                        keepPaging = nextPage
                        start += 20
                    }
                    if (collected.isEmpty()) {
                        val prefixes = listOf("a", "e", "i", "o", "p", "m", "k", "s", "b", "t")
                        for (pfx in prefixes) {
                            val res = runCatching {
                                apiClient.fetchModuleJson(
                                    "services/courses/search",
                                    mapOf("lang" to "pl", "name" to pfx, "num" to "20")
                                )
                            }.getOrNull() ?: continue
                            for (it in parseCourseSearchItems(res)) {
                                if (it.courseId.isNotBlank()) collected.putIfAbsent(it.courseId, it)
                            }
                            courseItems = collected.values.sortedBy { it.name.lowercase() }
                        }
                    }
                    if (collected.isNotEmpty()) {
                        val sorted = collected.values.sortedBy { it.name.lowercase() }
                        courseItems = sorted
                        withContext(Dispatchers.IO) {
                            courseCache.writeText(serializeCourseIndexCache(sorted))
                        }
                    } else if (courseItems.isEmpty()) {
                        contentText = "Brak przedmiotów w USOS API."
                    }
                } finally {
                    isIndexingCourses = false
                }
                return@launch
            }
            val cacheFile = File(context.filesDir, "tile_cache_${tile.id}.txt")
            try {
                val raw = if (tile == AppModule.THESES) {
                    val thesisFields = "id|type|title|authors[id|first_name|last_name]|supervisors[id|first_name|last_name]"
                    val trimmedQuery = query.trim()
                    if (trimmedQuery.isNotBlank()) {
                        apiClient.fetchModuleJson(
                            "services/theses/search",
                            mapOf(
                                "lang" to "pl",
                                "query" to trimmedQuery,
                                "num" to "20",
                                "fields" to "items[thesis[$thesisFields]|match]"
                            )
                        )
                    } else {
                        val userRaw = if (authPrefs.isLoggedIn) {
                            runCatching {
                                val uRaw = apiClient.fetchModuleJson("services/users/user", mapOf("fields" to "id"))
                                val uid = JSONObject(uRaw).optString("id", "").trim()
                                if (uid.isNotBlank()) {
                                    apiClient.fetchModuleJson(
                                        "services/theses/user",
                                        mapOf(
                                            "user_id" to uid,
                                            "fields" to "authored_theses[$thesisFields]|supervised_theses[$thesisFields]"
                                        )
                                    )
                                } else null
                            }.getOrNull()
                        } else null

                        val hasUserTheses = userRaw != null && runCatching {
                            val obj = JSONObject(userRaw)
                            (obj.optJSONArray("authored_theses")?.length() ?: 0) > 0 ||
                                (obj.optJSONArray("supervised_theses")?.length() ?: 0) > 0
                        }.getOrDefault(false)

                        if (hasUserTheses) {
                            userRaw!!
                        } else {
                            val facultySearch = runCatching {
                                apiClient.fetchModuleJson(
                                    "services/theses/search",
                                    mapOf(
                                        "lang" to "pl",
                                        "fac_ids" to selectedFaculty.usosId,
                                        "num" to "20",
                                        "fields" to "items[thesis[$thesisFields]|match]"
                                    )
                                )
                            }.getOrNull()
                            val hasFacultyItems = facultySearch != null && runCatching {
                                (JSONObject(facultySearch).optJSONArray("items")?.length() ?: 0) > 0
                            }.getOrDefault(false)

                            if (hasFacultyItems) {
                                facultySearch!!
                            } else {
                                apiClient.fetchModuleJson(
                                    "services/theses/search",
                                    mapOf(
                                        "lang" to "pl",
                                        "num" to "20",
                                        "fields" to "items[thesis[$thesisFields]|match]"
                                    )
                                )
                            }
                        }
                    }
                } else {
                    val params = buildParamsForTile(tile, query, selectedFaculty).toMutableMap()
                    apiClient.fetchModuleJson(apiPath, params)
                }
                withContext(Dispatchers.IO) { cacheFile.writeText(raw) }
                applyRawResponse(raw)
            } catch (e: Exception) {
                if (tile == AppModule.PEOPLE && repository != null) {
                    val localPeople = repository.getAllCachedPersons().let { all ->
                        val q = query.trim()
                        if (q.isBlank()) all else all.filter {
                            it.displayName.contains(q, ignoreCase = true) ||
                                it.id.contains(q, ignoreCase = true) ||
                                (it.email?.contains(q, ignoreCase = true) == true)
                        }
                    }
                    if (localPeople.isNotEmpty()) {
                        isOfflineCache = true
                        tileCards = localPeople.map { p ->
                            TileCardItem(
                                title = p.displayName,
                                badge = "ID: ${p.id}",
                                subtitle = listOfNotNull(p.staffStatus, p.studentStatus, p.email).joinToString(" • ").ifBlank { null },
                                person = GroupPerson(id = p.id, displayName = p.displayName, photoUrl = p.photoUrl)
                            )
                        }
                        contentText = ""
                        return@launch
                    }
                }
                val cached = withContext(Dispatchers.IO) {
                    if (cacheFile.exists()) cacheFile.readText() else null
                }
                if (cached != null) {
                    isOfflineCache = true
                    applyRawResponse(cached)
                } else {
                    tileCards = emptyList()
                    courseItems = emptyList()
                    buildingItems = emptyList()
                    contentText = buildFallbackText(tile, authPrefs.isLoggedIn, e.message)
                }
            } finally {
                isLoading = false
            }
        }
    }

    fun loadBuildingDetails(summary: BuildingSummary) {
        scope.launch {
            isLoading = true
            selectedRoom = null
            roomFilter = ""
            try {
                selectedBuilding = apiClient.fetchBuildingDetails(summary.id, summary.name)
            } catch (_: Exception) {
                selectedBuilding = BuildingDetails(id = summary.id, name = summary.name)
            } finally {
                isLoading = false
            }
        }
    }

    fun loadRoomDetails(roomId: String, fallbackNumber: String, buildingName: String?) {
        scope.launch {
            isLoading = true
            try {
                selectedRoom = apiClient.fetchRoomDetails(roomId, fallbackNumber, buildingName)
            } catch (e: Exception) {
                selectedRoom = RoomDetails(
                    id = roomId,
                    number = fallbackNumber,
                    buildingName = buildingName,
                    webUrl = "https://usos.prz.edu.pl/kontroler.php?_action=katalog2/jednostki/pokazSale&sala_id=$roomId",
                    scheduleNote = "Nie udało się pobrać danych sali (${e.message ?: "błąd sieci"})."
                )
            } finally {
                isLoading = false
            }
        }
    }

    fun openThesisDetails(fallback: ThesisDetailsItem) {
        if (fallback.id.isBlank()) {
            selectedThesis = fallback
            return
        }
        scope.launch {
            isLoading = true
            val cacheFile = File(context.filesDir, "thesis_detail_${fallback.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.json")
            try {
                val raw = apiClient.fetchModuleJson(
                    "services/theses/thesis",
                    mapOf(
                        "ths_id" to fallback.id,
                        "fields" to "id|type|title|titles|language|authors[id|first_name|last_name]|supervisors[id|first_name|last_name]|faculty[id|name]"
                    )
                )
                withContext(Dispatchers.IO) {
                    cacheFile.writeText(raw)
                }
                selectedThesis = parseThesisDetails(JSONObject(raw))
                isOfflineCache = false
            } catch (_: Exception) {
                val cached = withContext(Dispatchers.IO) {
                    if (cacheFile.exists()) runCatching { parseThesisDetails(JSONObject(cacheFile.readText())) }.getOrNull() else null
                }
                selectedThesis = cached ?: fallback
                isOfflineCache = true
            } finally {
                isLoading = false
            }
        }
    }

    fun loadCourseDetails(courseId: String, fallbackName: String, explicitKartaUrl: String? = null) {
        scope.launch {
            isLoading = true
            val cacheFile = File(context.filesDir, "course_detail_${courseId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.json")
            try {
                var details: CourseDetails
                if (courseId.isNotBlank()) {
                    val courseFields = "id|name|homepage_url|profile_url|is_currently_conducted|terms|fac_id|lang_id|ects_credits_simplified|description|bibliography|learning_outcomes|assessment_criteria|practical_placement|attributes2"
                    val raw = runCatching {
                        apiClient.fetchModuleJson(
                            "services/courses/course",
                            mapOf("course_id" to courseId, "fields" to courseFields)
                        )
                    }.getOrElse {
                        apiClient.fetchModuleJson(
                            "services/courses/course",
                            mapOf("course_id" to courseId)
                        )
                    }
                    details = parseCourseDetails(raw, courseId, fallbackName)
                    val latestTerm = details.terms.maxOrNull()
                    var editionRaw: String? = null
                    if (!latestTerm.isNullOrBlank()) {
                        editionRaw = runCatching {
                            apiClient.fetchModuleJson(
                                "services/courses/course_edition",
                                mapOf(
                                    "course_id" to courseId,
                                    "term_id" to latestTerm,
                                    "fields" to "course_id|term_id|coordinators|lecturers|description|bibliography|notes|attributes"
                                )
                            )
                        }.getOrNull()
                        if (editionRaw != null) {
                            details = mergeCourseEditionDetails(details, editionRaw)
                        }
                    }
                    withContext(Dispatchers.IO) {
                        val combined = JSONObject().apply {
                            put("course", JSONObject(raw))
                            if (editionRaw != null) put("edition", JSONObject(editionRaw))
                        }
                        cacheFile.writeText(combined.toString())
                    }
                } else {
                    details = CourseDetails(
                        id = "KRK",
                        name = fallbackName,
                        ects = null,
                        isConducted = null,
                        description = null,
                        learningOutcomes = null,
                        assessmentCriteria = null,
                        homepageUrl = explicitKartaUrl
                    )
                }

                val karta = if (!explicitKartaUrl.isNullOrBlank()) {
                    KrkSyllabusRepository.fetchKartaDetails(context, explicitKartaUrl)
                } else {
                    KrkSyllabusRepository.findKartaForCourseName(context, details.name, selectedFaculty)
                }
                selectedCourse = details.copy(krkKarta = karta)
            } catch (e: Exception) {
                val cached = withContext(Dispatchers.IO) {
                    if (cacheFile.exists()) runCatching { JSONObject(cacheFile.readText()) }.getOrNull() else null
                }
                val kartaFallback = if (!explicitKartaUrl.isNullOrBlank()) {
                    KrkSyllabusRepository.fetchKartaDetails(context, explicitKartaUrl)
                } else {
                    KrkSyllabusRepository.findKartaForCourseName(context, fallbackName, selectedFaculty)
                }
                if (cached != null) {
                    var details = parseCourseDetails(cached.optJSONObject("course")?.toString().orEmpty(), courseId, fallbackName)
                    cached.optJSONObject("edition")?.let { ed ->
                        details = mergeCourseEditionDetails(details, ed.toString())
                    }
                    selectedCourse = details.copy(krkKarta = kartaFallback)
                } else if (kartaFallback != null) {
                    selectedCourse = CourseDetails(
                        id = courseId.ifBlank { "KRK" },
                        name = kartaFallback.title.ifBlank { fallbackName },
                        ects = null,
                        isConducted = null,
                        description = null,
                        learningOutcomes = null,
                        assessmentCriteria = null,
                        homepageUrl = kartaFallback.kartaUrl,
                        krkKarta = kartaFallback
                    )
                } else {
                    selectedCourse = CourseDetails(
                        id = courseId,
                        name = fallbackName,
                        ects = null,
                        isConducted = null,
                        description = "Nie udało się pobrać szczegółów przedmiotu (${e.message ?: "błąd sieci"}).",
                        learningOutcomes = null,
                        assessmentCriteria = null,
                        homepageUrl = null
                    )
                }
            } finally {
                isLoading = false
            }
        }
    }

    fun openNewsArticle(article: NewsArticleItem) {
        if (article.fullContent.isNotBlank() || article.id.isBlank()) {
            selectedNews = article
            return
        }
        scope.launch {
            isLoading = true
            try {
                val raw = apiClient.fetchModuleJson(
                    "services/news/article",
                    mapOf(
                        "id" to article.id,
                        "fields" to "id|title|headline_html|content_html|publication_date|author"
                    )
                )
                val obj = JSONObject(raw)
                val full = extractLangText(obj, "content_html")
                    .ifBlank { extractLangText(obj, "headline_html") }
                    .ifBlank { article.headline }
                val rawHtml = extractRawLangHtml(obj, "content_html")
                    .ifBlank { extractRawLangHtml(obj, "headline_html") }
                selectedNews = article.copy(fullContent = full, rawContentHtml = rawHtml)
            } catch (_: Exception) {
                selectedNews = article.copy(fullContent = article.headline.ifBlank { "Brak treści wpisu." })
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(tile, initialCoursePair) {
        val pair = initialCoursePair
        if (tile == AppModule.COURSES && pair != null) {
            val (cName, kUrl) = pair
            searchQuery = cName
            loadTile(cName)
            val matchedCourseId = runCatching {
                val raw = apiClient.fetchModuleJson(
                    "services/courses/search",
                    mapOf("lang" to "pl", "name" to cName)
                )
                parseCourseSearchItems(raw).firstOrNull()?.courseId.orEmpty()
            }.getOrDefault("")
            loadCourseDetails(matchedCourseId, cName, explicitKartaUrl = kUrl)
            onConsumeInitialCourse()
        } else if (!needsSearch || tile == AppModule.COURSES) {
            loadTile()
        }
    }

    BackHandler {
        when {
            selectedCourse != null -> selectedCourse = null
            selectedNews != null -> selectedNews = null
            selectedThesis != null -> selectedThesis = null
            else -> onBack()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val header = LocalAppHeaderColors.current
        Surface(color = header.background, contentColor = header.content, shadowElevation = 4.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        when {
                            selectedCourse != null -> selectedCourse = null
                            selectedNews != null -> selectedNews = null
                            selectedThesis != null -> selectedThesis = null
                            else -> onBack()
                        }
                    }
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedCourse?.name ?: selectedNews?.title ?: selectedThesis?.title ?: tile.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = tile.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = header.subContent,
                        maxLines = 1
                    )
                }
                IconButton(onClick = { loadTile(searchQuery) }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Odśwież")
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            if (needsSearch) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Szukaj w USOS...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { loadTile(searchQuery) }) {
                        Text("Szukaj")
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            if (isOfflineCache) {
                Text(
                    "Tryb offline — wyświetlono zapisaną kopię lokalną.",
                    style = MaterialTheme.typography.labelSmall,
                    color = PrzGold
                )
                Spacer(Modifier.height(4.dp))
            }
            if (isIndexingCourses) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
            }
            PullToRefreshBox(
                isRefreshing = isLoading,
                onRefresh = { loadTile(searchQuery) },
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (tile == AppModule.NEWS && selectedNews != null) {
                    val news = selectedNews!!
                    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        TextButton(
                            onClick = { selectedNews = null },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("← Wróć do aktualności")
                        }
                        Text(news.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        val meta = listOfNotNull(news.pubDate, news.author).joinToString(" • ")
                        if (meta.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(meta, style = MaterialTheme.typography.labelSmall, color = PrzGold)
                        }
                        Spacer(Modifier.height(10.dp))
                        val bodyHtml = news.rawContentHtml.ifBlank { news.fullContent }.ifBlank { news.headline }.ifBlank { "Brak treści wpisu." }
                        HtmlLinkifiedText(htmlOrText = bodyHtml, style = MaterialTheme.typography.bodyMedium)
                    }
                } else if (tile == AppModule.NEWS && newsItems.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (item in newsItems) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openNewsArticle(item) },
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val meta = listOfNotNull(item.pubDate, item.author).joinToString(" • ")
                                    if (meta.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(meta, style = MaterialTheme.typography.labelSmall, color = PrzGold)
                                    }
                                    val preview = item.headline.ifBlank { item.fullContent }.take(200)
                                    if (preview.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = preview,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (tile == AppModule.CALENDAR && calendarData != null) {
                    val cal = calendarData!!
                    val today = LocalDate.now()
                    var currentMonth by remember { mutableStateOf(YearMonth.from(today)) }
                    var selectedDay by remember { mutableStateOf(today) }

                    val teachingAColor = Color(0xFF1E88E5)
                    val teachingBColor = Color(0xFF26A69A)
                    val breakColor = Color(0xFF43A047)
                    val examColor = Color(0xFFFB8C00)

                    val todayWeek = if (cal.isTeachingDay(today)) {
                        "Dziś: zajęcia (tydzień ${cal.weekTypeFor(today)})"
                    } else {
                        "Dziś: brak zajęć (przerwa / sesja / dzień wolny)"
                    }
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Rok akademicki ${cal.academicYear}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(todayWeek, style = MaterialTheme.typography.labelSmall, color = PrzGold)
                        Text(cal.sourceLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        // Graficzny kalendarz miesięczny
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                val monthFmt = remember { DateTimeFormatter.ofPattern("LLLL yyyy", Locale("pl", "PL")) }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    TextButton(onClick = { currentMonth = currentMonth.minusMonths(1) }) {
                                        Text("‹", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    }
                                    Text(
                                        text = currentMonth.atDay(1).format(monthFmt).replaceFirstChar { it.uppercase() },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable {
                                            currentMonth = YearMonth.from(today)
                                            selectedDay = today
                                        }
                                    )
                                    TextButton(onClick = { currentMonth = currentMonth.plusMonths(1) }) {
                                        Text("›", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth()) {
                                    listOf("Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd").forEach { dow ->
                                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                            Text(
                                                text = dow,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))

                                val firstDay = currentMonth.atDay(1)
                                val offset = firstDay.dayOfWeek.value - 1
                                val totalDays = currentMonth.lengthOfMonth()
                                val weeks = (offset + totalDays + 6) / 7

                                for (w in 0 until weeks) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        for (d in 0 until 7) {
                                            val cellIdx = w * 7 + d
                                            val dayNum = cellIdx - offset + 1
                                            if (dayNum < 1 || dayNum > totalDays) {
                                                Spacer(Modifier.weight(1f).height(38.dp))
                                            } else {
                                                val date = currentMonth.atDay(dayNum)
                                                val ymd = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
                                                val period = cal.periods.firstOrNull { ymd >= it.startDate && ymd <= it.endDate }
                                                val isHoliday = PrzAcademicCalendarData.isPolishPublicHoliday(date)
                                                val isWeekend = date.dayOfWeek.value >= 6
                                                val isTeaching = cal.isTeachingDay(date)
                                                val weekType = if (isTeaching) cal.weekTypeFor(date) else ""

                                                val dayColor: Color? = when {
                                                    period?.category?.contains("Sesja", ignoreCase = true) == true ||
                                                        period?.title?.contains("sesja", ignoreCase = true) == true -> examColor
                                                    isHoliday || (period != null && !period.isTeaching) -> breakColor
                                                    isTeaching && weekType == "A" -> teachingAColor
                                                    isTeaching && weekType == "B" -> teachingBColor
                                                    else -> null
                                                }
                                                val isToday = date == today
                                                val isSelected = date == selectedDay

                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(38.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(
                                                            when {
                                                                dayColor != null -> dayColor.copy(alpha = if (isSelected) 0.45f else 0.25f)
                                                                isWeekend -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                                            }
                                                        )
                                                        .then(
                                                            if (isToday || isSelected) {
                                                                Modifier.border(
                                                                    width = if (isToday) 2.dp else 1.5.dp,
                                                                    color = if (isToday) PrzGold else MaterialTheme.colorScheme.primary,
                                                                    shape = RoundedCornerShape(8.dp)
                                                                )
                                                            } else Modifier
                                                        )
                                                        .clickable { selectedDay = date },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Text(
                                                            text = dayNum.toString(),
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                                                            color = if (isWeekend && dayColor == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                                        )
                                                        if (weekType.isNotEmpty()) {
                                                            Text(
                                                                text = weekType,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                color = dayColor ?: PrzGold
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    CalendarLegendDot(teachingAColor, "Tydz. A")
                                    CalendarLegendDot(teachingBColor, "Tydz. B")
                                    CalendarLegendDot(breakColor, "Przerwa")
                                    CalendarLegendDot(examColor, "Sesja")
                                }

                                val selYmd = selectedDay.format(DateTimeFormatter.ISO_LOCAL_DATE)
                                val selPeriod = cal.periods.firstOrNull { selYmd >= it.startDate && selYmd <= it.endDate }
                                val selInfo = when {
                                    PrzAcademicCalendarData.isPolishPublicHoliday(selectedDay) -> "Dzień ustawowo wolny od pracy"
                                    cal.isTeachingDay(selectedDay) -> "${selPeriod?.title ?: "Zajęcia"} • Tydzień ${cal.weekTypeFor(selectedDay)}"
                                    selPeriod != null -> "${selPeriod.title} (${selPeriod.category})"
                                    selectedDay.dayOfWeek.value >= 6 -> "Weekend"
                                    else -> "Brak zajęć"
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "$selYmd: $selInfo",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrzGold
                                )
                            }
                        }

                        for (p in cal.periods) {
                            val accentColor = when {
                                p.category.contains("Sesja", ignoreCase = true) || p.title.contains("sesja", ignoreCase = true) -> examColor
                                !p.isTeaching -> breakColor
                                else -> teachingAColor
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(34.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(accentColor)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(p.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "${p.startDate} – ${p.endDate} • ${p.category}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accentColor
                                        )
                                    }
                                }
                            }
                        }
                        if (cal.pdfLinks.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Oficjalne dokumenty (w.prz.edu.pl)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            for (pdf in cal.pdfLinks) {
                                TextButton(
                                    onClick = {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pdf.url))) }
                                    },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("${pdf.title} ↗")
                                }
                            }
                        }
                    }
                } else if (tile == AppModule.BUILDINGS && selectedRoom != null) {
                    val room = selectedRoom!!
                    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        TextButton(
                            onClick = { selectedRoom = null },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("← Wróć do budynku")
                        }
                        Text("Sala ${room.number}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        val meta = listOfNotNull(room.buildingName, room.typeLabel).joinToString(" • ")
                        if (meta.isNotBlank()) {
                            Text(meta, style = MaterialTheme.typography.labelSmall, color = PrzGold)
                        }
                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(room.webUrl))) }
                            },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("Otwórz stronę sali w USOSweb ↗")
                        }
                        if (room.attributes.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text("Informacje i wyposażenie", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            for ((label, value) in room.attributes) {
                                Text("$label: $value", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(3.dp))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Plan zajęć sali (najbliższe 7 dni)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        if (room.schedule.isNotEmpty()) {
                            for (entry in room.schedule) {
                                Card(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                    ),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(
                                            text = "${entry.dateYmd} • ${entry.startTime}–${entry.endTime}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PrzGold,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = entry.courseName,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        val sub = listOfNotNull(
                                            entry.classType.takeIf { it.isNotBlank() },
                                            entry.groupNumber.takeIf { it.isNotBlank() }?.let { "gr. $it" }
                                        ).joinToString(" • ")
                                        if (sub.isNotBlank()) {
                                            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = room.scheduleNote ?: "Brak zaplanowanych zajęć w tej sali w najbliższych 7 dniach.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (tile == AppModule.BUILDINGS && selectedBuilding != null) {
                    val building = selectedBuilding!!
                    val filteredRooms = remember(building.rooms, roomFilter) {
                        if (roomFilter.isBlank()) building.rooms
                        else building.rooms.filter { it.number.contains(roomFilter.trim(), ignoreCase = true) }
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        TextButton(
                            onClick = { selectedBuilding = null },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("← Wróć do listy budynków")
                        }
                        Text(building.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        val addr = listOfNotNull(building.campusName, building.postalAddress).joinToString(" • ")
                        if (addr.isNotBlank()) {
                            Text(addr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (building.lat != null && building.lon != null) {
                                TextButton(
                                    onClick = {
                                        val geoUri = Uri.parse("geo:${building.lat},${building.lon}?q=${building.lat},${building.lon}(${Uri.encode(building.name)})")
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, geoUri)) }
                                    },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("Mapa GPS ↗")
                                }
                            }
                            building.profileUrl?.let { url ->
                                TextButton(
                                    onClick = {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                    },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("USOSweb ↗")
                                }
                            }
                        }
                        if (building.rooms.isNotEmpty()) {
                            OutlinedTextField(
                                value = roomFilter,
                                onValueChange = { roomFilter = it },
                                label = { Text("Szukaj sali (np. B.210)...") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))
                            Column(
                                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (rm in filteredRooms) {
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { loadRoomDetails(rm.id, rm.number, building.name) },
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text("Sala ${rm.number}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            Text("ID: ${rm.id} • kliknij po plan i wyposażenie", style = MaterialTheme.typography.labelSmall, color = PrzGold)
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                "Brak listy sal przypisanych do tego budynku na publicznej stronie USOSweb.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (tile == AppModule.BUILDINGS && buildingItems.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (b in buildingItems) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { loadBuildingDetails(b) },
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = b.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (b.id.isNotBlank() && b.id != b.name) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "Kod: ${b.id} • kliknij, aby zobaczyć sale",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PrzGold
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (tile == AppModule.THESES && selectedThesis != null) {
                    val details = selectedThesis!!
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = { selectedThesis = null },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("← Wróć do listy prac")
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (!details.type.isNullOrBlank()) {
                                    Text(
                                        text = details.type,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PrzGold
                                    )
                                }
                                Text(
                                    text = details.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (!details.titlePl.isNullOrBlank() && details.titlePl != details.title) {
                                    Text(
                                        text = "Tytuł (PL): ${details.titlePl}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!details.titleEn.isNullOrBlank() && details.titleEn != details.title) {
                                    Text(
                                        text = "Tytuł (EN): ${details.titleEn}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val metaLines = buildList {
                                    if (!details.language.isNullOrBlank()) add("Język: ${details.language}")
                                    if (!details.facultyName.isNullOrBlank()) add("Wydział: ${details.facultyName}")
                                    if (details.id.isNotBlank()) add("ID pracy: ${details.id}")
                                }
                                if (metaLines.isNotEmpty()) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                    metaLines.forEach { line ->
                                        Text(
                                            text = line,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        for ((sectionTitle, people) in listOf(
                            "Autorzy" to details.authors,
                            "Promotorzy" to details.supervisors
                        )) {
                            if (people.isNotEmpty()) {
                                Text(
                                    text = sectionTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrzGold
                                )
                                for (person in people) {
                                    val canOpen = person.id.isNotBlank()
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                if (canOpen) {
                                                    Modifier.clickable { onSelectPerson(person) }
                                                } else {
                                                    Modifier
                                                }
                                            ),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            UsosAvatar(
                                                photoUrl = person.photoUrl,
                                                displayName = person.displayName,
                                                size = 36.dp
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = person.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (canOpen) {
                                                Icon(
                                                    imageVector = Icons.Default.ChevronRight,
                                                    contentDescription = "Zobacz wizytówkę",
                                                    modifier = Modifier.size(18.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (tile == AppModule.COURSES && selectedCourse != null) {
                    val details = selectedCourse!!
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TextButton(
                            onClick = { selectedCourse = null },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("← Wróć do listy przedmiotów")
                        }
                        Text(details.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Kod: ${details.id}", style = MaterialTheme.typography.labelSmall, color = PrzGold)
                        details.ects?.let {
                            Text("Punkty ECTS: $it", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        }
                        details.isConducted?.let {
                            Text(
                                "Obecnie prowadzony: ${if (it) "Tak" else "Nie"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (!details.langId.isNullOrBlank()) {
                            Text("Język prowadzenia: ${details.langId.uppercase()}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (details.terms.isNotEmpty()) {
                            Text(
                                "Semestry: ${details.terms.sortedDescending().take(6).joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (details.coordinators.isNotEmpty()) {
                            Text("Koordynatorzy", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            details.coordinators.forEach { person ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectPerson(person) }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UsosAvatar(photoUrl = person.photoUrl, displayName = person.displayName, size = 28.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(person.displayName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                                    Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (details.lecturers.isNotEmpty()) {
                            Text("Prowadzący (ostatnia edycja)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            details.lecturers.forEach { person ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectPerson(person) }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UsosAvatar(photoUrl = person.photoUrl, displayName = person.displayName, size = 28.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(person.displayName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                                    Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        details.description?.takeIf { it.isNotBlank() }?.let {
                            Text("Opis przedmiotu", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                        details.learningOutcomes?.takeIf { it.isNotBlank() }?.let {
                            Text("Efekty uczenia się", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                        details.assessmentCriteria?.takeIf { it.isNotBlank() }?.let {
                            Text("Kryteria oceny", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                        details.bibliography?.takeIf { it.isNotBlank() }?.let {
                            Text("Literatura / bibliografia", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                        details.practicalPlacement?.takeIf { it.isNotBlank() }?.let {
                            Text("Praktyki zawodowe", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                        details.notes?.takeIf { it.isNotBlank() }?.let {
                            Text("Uwagi", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                        if (details.attributes.isNotEmpty()) {
                            Text("Atrybuty przedmiotu", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            details.attributes.forEach { attr ->
                                Text("• $attr", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        details.homepageUrl?.takeIf { it.isNotBlank() }?.let { url ->
                            TextButton(
                                onClick = {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Otwórz pełny sylabus w USOSweb ↗", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        details.krkKarta?.let { karta ->
                            HorizontalDivider()
                            Text(
                                "Sylabus PRz (KRK)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrzGold
                            )
                            if (karta.basicInfo.isNotEmpty()) {
                                karta.basicInfo.forEach { (k, v) ->
                                    Text("$k: $v", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            karta.sections.forEach { (secTitle, secBody) ->
                                Spacer(Modifier.height(4.dp))
                                Text(secTitle, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(secBody, style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(
                                onClick = {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(karta.kartaUrl))) }
                                },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Otwórz kartę przedmiotu (krk.prz.edu.pl) ↗", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                } else if (tile == AppModule.COURSES && courseItems.isNotEmpty()) {
                    val filteredCourses = remember(courseItems, searchQuery) {
                        val q = searchQuery.trim()
                        if (q.isBlank()) courseItems
                        else courseItems.filter {
                            it.name.contains(q, ignoreCase = true) || it.courseId.contains(q, ignoreCase = true)
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredCourses, key = { it.courseId }) { item ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { loadCourseDetails(item.courseId, item.name) },
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = item.courseId,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PrzGold
                                    )
                                }
                            }
                        }
                    }
                } else if (tileCards.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (card in tileCards) {
                            val personTarget = card.person
                            val thesisTarget = card.thesis
                            val isClickable = personTarget != null || thesisTarget != null
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        when {
                                            personTarget != null -> Modifier.clickable { onSelectPerson(personTarget) }
                                            thesisTarget != null -> Modifier.clickable { openThesisDetails(thesisTarget) }
                                            else -> Modifier
                                        }
                                    ),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (personTarget != null) {
                                        UsosAvatar(
                                            photoUrl = personTarget.photoUrl,
                                            displayName = personTarget.displayName,
                                            size = 38.dp
                                        )
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = card.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (!card.badge.isNullOrBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = card.badge,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (card.isWarning) MaterialTheme.colorScheme.error else PrzGold
                                            )
                                        }
                                        if (!card.subtitle.isNullOrBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = card.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (!card.details.isNullOrBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = card.details,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (isClickable) {
                                        Icon(
                                            imageVector = Icons.Default.ChevronRight,
                                            contentDescription = if (thesisTarget != null) "Zobacz szczegóły pracy" else "Zobacz wizytówkę",
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        Text(
                            text = contentText.ifBlank { "Wpisz frazę i kliknij Szukaj." },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

private fun tileIcon(tile: AppModule): ImageVector = when (tile) {
    AppModule.PLAN -> Icons.Default.CalendarMonth
    AppModule.GENERAL -> Icons.Default.Groups
    AppModule.GROUPS -> Icons.Default.Class
    AppModule.GRADES -> Icons.Default.Grade
    AppModule.TESTS -> Icons.Default.Assignment
    AppModule.CALENDAR -> Icons.Default.CalendarToday
    AppModule.PAYMENTS -> Icons.Default.Payment
    AppModule.SURVEYS -> Icons.Default.Poll
    AppModule.NEWS -> Icons.Default.Newspaper
    AppModule.COURSES -> Icons.Default.Book
    AppModule.PEOPLE -> Icons.Default.People
    AppModule.BUILDINGS -> Icons.Default.Apartment
    AppModule.BUILDINGS_MAP -> Icons.Default.Map
    AppModule.PROGRAMS -> Icons.Default.School
    AppModule.THESES -> Icons.Default.AccountBalance
    else -> Icons.Default.CalendarToday
}

private fun buildParamsForTile(tile: AppModule, query: String, faculty: PrzFaculty): Map<String, String> = when (tile) {
    AppModule.CALENDAR -> {
        val today = LocalDate.now()
        val end = today.plusDays(30)
        val fmt = DateTimeFormatter.ISO_LOCAL_DATE
        mapOf(
            "faculty_id" to faculty.usosId,
            "start_date" to today.format(fmt),
            "end_date" to end.format(fmt)
        )
    }
    AppModule.COURSES -> mapOf("lang" to "pl", "name" to query.ifBlank { "Informatyka" })
    AppModule.PEOPLE -> mapOf(
        "lang" to "pl",
        "query" to query.ifBlank { "Kowalski" },
        "fields" to "items[user[id|first_name|last_name|titles|photo_urls[100x100|200x200|original]]|match]"
    )
    AppModule.NEWS -> mapOf("fields" to "items[article[id|title|headline_html|content_html|publication_date|author]]|next_page|total")
    AppModule.BUILDINGS -> mapOf("fields" to "id|name")
    AppModule.PROGRAMS -> mapOf("fields" to "id|programme|status")
    AppModule.THESES -> mapOf("fields" to "authored_theses|supervised_theses")
    else -> emptyMap()
}

private data class NewsArticleItem(
    val id: String,
    val title: String,
    val pubDate: String?,
    val headline: String,
    val fullContent: String,
    val rawContentHtml: String,
    val author: String?
)

private fun extractRawLangHtml(obj: JSONObject, key: String): String {
    val nested = obj.optJSONObject(key)
    if (nested != null) {
        val pl = nested.optString("pl", "").trim()
        if (pl.isNotEmpty() && pl != "null") return pl
        val en = nested.optString("en", "").trim()
        if (en.isNotEmpty() && en != "null") return en
        return ""
    }
    val plain = obj.optString(key, "").trim()
    return if (plain == "null") "" else plain
}

private val newsUrlRegex = Regex("""(https?://[^\s<>]+|www\.[^\s<>]+)""")

@Composable
private fun HtmlLinkifiedText(
    htmlOrText: String,
    style: TextStyle
) {
    val linkColor = MaterialTheme.colorScheme.primary
    val annotated = remember(htmlOrText, linkColor) {
        val spanned = Html.fromHtml(htmlOrText, Html.FROM_HTML_MODE_COMPACT)
        val rawText = spanned.toString()
        val trimmedStart = rawText.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) 0 else it }
        val trimmedEnd = rawText.indexOfLast { !it.isWhitespace() }.let { if (it < 0) 0 else it + 1 }
        val text = if (trimmedStart < trimmedEnd) rawText.substring(trimmedStart, trimmedEnd) else ""

        val urlSpans = spanned.getSpans(0, spanned.length, URLSpan::class.java)
            .mapNotNull { span ->
                val s = (spanned.getSpanStart(span) - trimmedStart).coerceIn(0, text.length)
                val e = (spanned.getSpanEnd(span) - trimmedStart).coerceIn(0, text.length)
                val url = span.url?.trim().orEmpty()
                if (s < e && url.isNotBlank()) Triple(s, e, url) else null
            }

        buildAnnotatedString {
            append(text)
            val linkStyle = TextLinkStyles(
                style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
            )
            for ((s, e, rawUrl) in urlSpans) {
                val target = when {
                    rawUrl.startsWith("http", ignoreCase = true) || rawUrl.startsWith("mailto:", ignoreCase = true) -> rawUrl
                    rawUrl.startsWith("/") -> "https://usos.prz.edu.pl$rawUrl"
                    else -> "https://$rawUrl"
                }
                addLink(LinkAnnotation.Url(url = target, styles = linkStyle), s, e)
            }
            for (match in newsUrlRegex.findAll(text)) {
                val s = match.range.first
                val rawUrl = match.value
                val cleanUrl = rawUrl.trimEnd('.', ',', ';', ')', ']')
                val e = s + cleanUrl.length
                val overlapsSpan = urlSpans.any { (us, ue, _) -> s < ue && e > us }
                if (!overlapsSpan && s < e) {
                    val target = if (cleanUrl.startsWith("http", ignoreCase = true)) cleanUrl else "https://$cleanUrl"
                    addLink(LinkAnnotation.Url(url = target, styles = linkStyle), s, e)
                }
            }
        }
    }
    Text(text = annotated, style = style)
}

private fun parseNewsItems(raw: String): List<NewsArticleItem> {
    return try {
        val root = JSONObject(raw.trim())
        val arr = root.optJSONArray("items") ?: return emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val itemObj = arr.optJSONObject(i) ?: continue
                val obj = itemObj.optJSONObject("article") ?: itemObj
                val id = obj.optString("id", "").trim()
                val title = extractLangText(obj, "title").ifBlank { "Komunikat" }
                val pubDate = obj.optString("publication_date", "").take(10).takeIf { it.isNotBlank() && it != "null" }
                val headline = extractLangText(obj, "headline_html")
                val fullContent = extractLangText(obj, "content_html").ifBlank { headline }
                val rawContentHtml = extractRawLangHtml(obj, "content_html")
                    .ifBlank { extractRawLangHtml(obj, "headline_html") }
                val author = extractLangText(obj, "author").ifBlank { null }
                add(
                    NewsArticleItem(
                        id = id,
                        title = title,
                        pubDate = pubDate,
                        headline = headline,
                        fullContent = fullContent,
                        rawContentHtml = rawContentHtml,
                        author = author
                    )
                )
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private data class CourseSearchItem(
    val courseId: String,
    val name: String
)

private data class CourseDetails(
    val id: String,
    val name: String,
    val ects: String?,
    val isConducted: Boolean?,
    val description: String?,
    val learningOutcomes: String?,
    val assessmentCriteria: String?,
    val homepageUrl: String?,
    val bibliography: String? = null,
    val practicalPlacement: String? = null,
    val langId: String? = null,
    val terms: List<String> = emptyList(),
    val coordinators: List<GroupPerson> = emptyList(),
    val lecturers: List<GroupPerson> = emptyList(),
    val notes: String? = null,
    val attributes: List<String> = emptyList(),
    val krkKarta: KrkKartaDetails? = null
)

private fun stripHtmlTags(text: String): String {
    if (text.isBlank()) return ""
    return Html.fromHtml(text, Html.FROM_HTML_MODE_COMPACT).toString().trim()
}

private fun extractLangText(obj: JSONObject, key: String): String {
    val nested = obj.optJSONObject(key)
    if (nested != null) {
        val pl = nested.optString("pl", "").trim()
        if (pl.isNotEmpty() && pl != "null") return stripHtmlTags(pl)
        val en = nested.optString("en", "").trim()
        if (en.isNotEmpty() && en != "null") return stripHtmlTags(en)
        return ""
    }
    val plain = obj.optString(key, "").trim()
    return if (plain == "null") "" else stripHtmlTags(plain)
}

private fun parseCourseIndexCache(raw: String): List<CourseSearchItem> {
    return try {
        val arr = JSONArray(raw.trim())
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("courseId", "")
                val name = o.optString("name", "")
                if (id.isNotBlank() && name.isNotBlank()) add(CourseSearchItem(id, name))
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun serializeCourseIndexCache(items: List<CourseSearchItem>): String {
    val arr = JSONArray()
    for (it in items) {
        arr.put(JSONObject().apply {
            put("courseId", it.courseId)
            put("name", it.name)
        })
    }
    return arr.toString()
}

private fun parseBuildingSummaries(raw: String): List<BuildingSummary> {
    return try {
        val arr = JSONArray(raw.trim())
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                val name = extractLangText(obj, "name").ifBlank { id }
                if (id.isNotBlank() || name.isNotBlank()) {
                    add(BuildingSummary(id = id, name = name))
                }
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun parseCourseSearchItems(raw: String): List<CourseSearchItem> {
    return try {
        val root = JSONObject(raw.trim())
        val items = root.optJSONArray("items") ?: return emptyList()
        buildList {
            for (i in 0 until items.length()) {
                val obj = items.optJSONObject(i) ?: continue
                val id = obj.optString("course_id", "").trim()
                val name = extractLangText(obj, "name")
                    .ifBlank { extractLangText(obj, "match") }
                    .ifBlank { id }
                if (id.isNotBlank() || name.isNotBlank()) {
                    add(CourseSearchItem(courseId = id, name = name))
                }
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun parseCourseDetails(raw: String, fallbackId: String, fallbackName: String): CourseDetails {
    return try {
        val obj = JSONObject(raw.trim())
        val id = obj.optString("id", fallbackId).ifBlank { fallbackId }
        val name = extractLangText(obj, "name").ifBlank { fallbackName }
        val ects = obj.optString("ects_credits_simplified", "").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("ects", "").takeIf { it.isNotBlank() && it != "null" }
        val isConducted = if (obj.has("is_currently_conducted") && !obj.isNull("is_currently_conducted")) {
            obj.optBoolean("is_currently_conducted")
        } else null
        val terms = buildList {
            val arr = obj.optJSONArray("terms")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val tId = arr.optJSONObject(i)?.optString("id", "")?.trim().orEmpty()
                    if (tId.isNotBlank()) add(tId)
                }
            }
        }
        val attrs = buildList {
            val arr = obj.optJSONArray("attributes2")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val a = arr.optJSONObject(i) ?: continue
                    val aName = extractLangText(a, "name")
                    val values = a.optJSONArray("values")
                    val valText = buildList {
                        if (values != null) {
                            for (j in 0 until values.length()) {
                                val v = values.optJSONObject(j) ?: continue
                                val vt = extractLangText(v, "name").ifBlank { extractLangText(v, "value") }
                                if (vt.isNotBlank()) add(vt)
                            }
                        }
                    }.joinToString(", ")
                    if (aName.isNotBlank()) {
                        add(if (valText.isNotBlank()) "$aName: $valText" else aName)
                    }
                }
            }
        }
        CourseDetails(
            id = id,
            name = name,
            ects = ects,
            isConducted = isConducted,
            description = extractLangText(obj, "description").ifBlank { null },
            learningOutcomes = extractLangText(obj, "learning_outcomes").ifBlank { null },
            assessmentCriteria = extractLangText(obj, "assessment_criteria").ifBlank { null },
            homepageUrl = obj.optString("homepage_url", "").takeIf { it.isNotBlank() && it != "null" }
                ?: obj.optString("profile_url", "").takeIf { it.isNotBlank() && it != "null" },
            bibliography = extractLangText(obj, "bibliography").ifBlank { null },
            practicalPlacement = extractLangText(obj, "practical_placement").ifBlank { null },
            langId = obj.optString("lang_id", "").takeIf { it.isNotBlank() && it != "null" },
            terms = terms,
            attributes = attrs
        )
    } catch (_: Exception) {
        CourseDetails(
            id = fallbackId,
            name = fallbackName,
            ects = null,
            isConducted = null,
            description = null,
            learningOutcomes = null,
            assessmentCriteria = null,
            homepageUrl = null
        )
    }
}

private fun mergeCourseEditionDetails(base: CourseDetails, editionRaw: String): CourseDetails {
    return try {
        val obj = JSONObject(editionRaw.trim())
        fun parsePersons(arr: JSONArray?): List<GroupPerson> {
            if (arr == null) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val u = arr.optJSONObject(i) ?: continue
                    val uid = u.optString("id", "").trim()
                    val full = listOf(
                        u.optString("first_name", "").trim(),
                        u.optString("last_name", "").trim()
                    ).filter { it.isNotBlank() }.joinToString(" ")
                    if (full.isNotBlank()) add(GroupPerson(id = uid, displayName = full))
                }
            }
        }
        val edDesc = extractLangText(obj, "description").ifBlank { null }
        val edBib = extractLangText(obj, "bibliography").ifBlank { null }
        val edNotes = extractLangText(obj, "notes").ifBlank { null }
        base.copy(
            description = base.description ?: edDesc,
            bibliography = base.bibliography ?: edBib,
            notes = edNotes,
            coordinators = parsePersons(obj.optJSONArray("coordinators")),
            lecturers = parsePersons(obj.optJSONArray("lecturers"))
        )
    } catch (_: Exception) {
        base
    }
}

private fun formatJsonValue(value: Any?): String = when (value) {
    null, JSONObject.NULL -> ""
    is JSONObject -> {
        val pl = value.optString("pl", "").trim()
        val en = value.optString("en", "").trim()
        if (pl.isNotEmpty() && pl != "null") stripHtmlTags(pl)
        else if (en.isNotEmpty() && en != "null") stripHtmlTags(en)
        else {
            val keys = value.keys()
            buildList {
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = formatJsonValue(value.opt(k))
                    if (v.isNotBlank()) add("$k: $v")
                }
            }.joinToString(", ")
        }
    }
    is JSONArray -> {
        buildList {
            for (i in 0 until minOf(value.length(), 15)) {
                val itemStr = formatJsonValue(value.opt(i))
                if (itemStr.isNotBlank()) add(itemStr)
            }
        }.joinToString(" | ")
    }
    else -> stripHtmlTags(value.toString())
}

@Composable
private fun CalendarLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private data class ThesisDetailsItem(
    val id: String,
    val title: String,
    val type: String? = null,
    val titlePl: String? = null,
    val titleEn: String? = null,
    val language: String? = null,
    val facultyName: String? = null,
    val authors: List<GroupPerson> = emptyList(),
    val supervisors: List<GroupPerson> = emptyList()
)

private data class TileCardItem(
    val title: String,
    val badge: String? = null,
    val subtitle: String? = null,
    val details: String? = null,
    val isWarning: Boolean = false,
    val person: GroupPerson? = null,
    val thesis: ThesisDetailsItem? = null
)

private data class TileCardsResult(
    val items: List<TileCardItem>,
    val emptyMessage: String
)

private fun parseThesisPeople(arr: JSONArray?): List<GroupPerson> {
    if (arr == null) return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val u = arr.optJSONObject(i) ?: continue
            val uid = u.optString("id", "").trim().takeIf { it != "null" }.orEmpty()
            val first = u.optString("first_name", "").trim().takeIf { it != "null" }.orEmpty()
            val last = u.optString("last_name", "").trim().takeIf { it != "null" }.orEmpty()
            val full = "$first $last".trim()
            if (full.isNotEmpty()) add(GroupPerson(id = uid, displayName = full))
        }
    }
}

private fun parseThesisDetails(obj: JSONObject): ThesisDetailsItem {
    val id = obj.optString("id", "").trim().takeIf { it != "null" }.orEmpty()
    val title = obj.optString("title", "").takeIf { it.isNotBlank() && it != "null" }
        ?: extractLangText(obj, "titles").ifBlank { "Praca dyplomowa" }
    val type = when (obj.optString("type", "")) {
        "engineer" -> "Inżynierska"
        "master" -> "Magisterska"
        "licentiate" -> "Licencjacka"
        "doctoral" -> "Doktorska"
        "postgraduate" -> "Podyplomowa"
        else -> obj.optString("type", "").takeIf { it.isNotBlank() && it != "null" }
    }
    val titlesObj = obj.optJSONObject("titles")
    val titlePl = titlesObj?.optString("pl", "")?.trim()?.takeIf { it.isNotBlank() && it != "null" }
    val titleEn = titlesObj?.optString("en", "")?.trim()?.takeIf { it.isNotBlank() && it != "null" }
    val rawLang = obj.optString("language", "").trim().takeIf { it.isNotBlank() && it != "null" }
    val language = when (rawLang?.lowercase()) {
        "pl" -> "Polski"
        "en" -> "Angielski"
        "de" -> "Niemiecki"
        "fr" -> "Francuski"
        "es" -> "Hiszpański"
        "uk" -> "Ukraiński"
        null -> null
        else -> rawLang.uppercase()
    }
    val facultyName = obj.optJSONObject("faculty")?.let { fac ->
        extractLangText(fac, "name").ifBlank {
            fac.optString("id", "").trim().takeIf { it.isNotBlank() && it != "null" } ?: ""
        }
    }?.takeIf { it.isNotBlank() }

    return ThesisDetailsItem(
        id = id,
        title = title,
        type = type,
        titlePl = titlePl,
        titleEn = titleEn,
        language = language,
        facultyName = facultyName,
        authors = parseThesisPeople(obj.optJSONArray("authors")),
        supervisors = parseThesisPeople(obj.optJSONArray("supervisors"))
    )
}

private fun parseTileCards(tile: AppModule, raw: String): TileCardsResult? {
    return try {
        val trimmed = raw.trim()
        when (tile) {
            AppModule.PAYMENTS -> {
                val arr = JSONArray(trimmed)
                val items = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val desc = extractLangText(obj, "description").ifBlank { "Opłata" }
                        val total = obj.optString("total_amount", "").takeIf { it.isNotBlank() && it != "null" }
                            ?: obj.optString("saldo_amount", "").takeIf { it.isNotBlank() && it != "null" }
                        val currency = obj.optString("currency", "PLN").ifBlank { "PLN" }
                        val state = obj.optString("state", "")
                        val statePl = when (state) {
                            "paid" -> "Opłacono"
                            "unpaid" -> "Do zapłaty"
                            "overdue" -> "Po terminie"
                            "partially_paid" -> "Częściowo opłacono"
                            else -> state
                        }
                        val deadline = obj.optString("payment_deadline", "").takeIf { it.isNotBlank() && it != "null" }?.take(10)
                        val account = obj.optString("account_number", "").takeIf { it.isNotBlank() && it != "null" }
                        val interest = obj.optDouble("interest", 0.0)
                        val badgeText = listOfNotNull(
                            total?.let { "$it $currency" },
                            statePl.takeIf { it.isNotBlank() }
                        ).joinToString(" • ").ifBlank { null }
                        val detailsText = buildList {
                            if (deadline != null) add("Termin: $deadline")
                            if (interest > 0.0) add("Odsetki: $interest $currency")
                            if (account != null) add("Konto: $account")
                        }.joinToString("\n").ifBlank { null }
                        add(
                            TileCardItem(
                                title = desc,
                                badge = badgeText,
                                details = detailsText,
                                isWarning = state == "unpaid" || state == "overdue"
                            )
                        )
                    }
                }
                TileCardsResult(items, "Brak naliczonych płatności na Twoim koncie USOS.")
            }
            AppModule.CALENDAR -> {
                val arr = JSONArray(trimmed)
                val items = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val name = extractLangText(obj, "name").ifBlank { "Wydarzenie" }
                        val start = obj.optString("start_date", "").take(10)
                        val end = obj.optString("end_date", "").take(10)
                        val dateRange = if (end.isNotBlank() && end != start) "$start – $end" else start
                        val type = obj.optString("type", "").takeIf { it.isNotBlank() && it != "null" }
                        add(TileCardItem(title = name, badge = dateRange.ifBlank { null }, subtitle = type))
                    }
                }
                TileCardsResult(items, "Brak wydarzeń w kalendarzu na najbliższe 30 dni.")
            }
            AppModule.SURVEYS -> {
                val arr = if (trimmed.startsWith("[")) JSONArray(trimmed)
                else JSONObject(trimmed).optJSONArray("items") ?: JSONArray()
                val items = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val title = extractLangText(obj, "name")
                            .ifBlank { extractLangText(obj, "headline") }
                            .ifBlank { "Ankieta studencka" }
                        val endDate = obj.optString("end_date", "").takeIf { it.isNotBlank() && it != "null" }?.take(10)
                        val facName = obj.optJSONObject("faculty")?.let { extractLangText(it, "name") }
                        val progName = obj.optJSONObject("programme")?.let { extractLangText(it, "description") }
                        val sub = listOfNotNull(facName?.takeIf { it.isNotBlank() }, progName?.takeIf { it.isNotBlank() })
                            .joinToString(" • ").ifBlank { null }
                        add(
                            TileCardItem(
                                title = title,
                                badge = endDate?.let { "Do $it" } ?: "Do wypełnienia",
                                subtitle = sub
                            )
                        )
                    }
                }
                TileCardsResult(items, "Brak aktywnych ankiet do wypełnienia.")
            }
            AppModule.NEWS -> {
                val root = JSONObject(trimmed)
                val arr = root.optJSONArray("items") ?: JSONArray()
                val items = buildList {
                    for (i in 0 until arr.length()) {
                        val itemObj = arr.optJSONObject(i) ?: continue
                        val obj = itemObj.optJSONObject("article") ?: itemObj
                        val title = extractLangText(obj, "title").ifBlank { "Komunikat" }
                        val pubDate = obj.optString("publication_date", "").take(10).takeIf { it.isNotBlank() && it != "null" }
                        val snippet = extractLangText(obj, "headline_html")
                            .ifBlank { extractLangText(obj, "content_html") }
                            .take(280)
                            .ifBlank { null }
                        val author = extractLangText(obj, "author").ifBlank { null }
                        add(TileCardItem(title = title, badge = pubDate, subtitle = snippet, details = author))
                    }
                }
                TileCardsResult(items, "Brak aktualności w USOS.")
            }
            AppModule.PEOPLE -> {
                val root = JSONObject(trimmed)
                val arr = root.optJSONArray("items") ?: JSONArray()
                val items = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val u = obj.optJSONObject("user")
                        val fullName = if (u != null) {
                            val titlesObj = u.optJSONObject("titles")
                            val before = titlesObj?.optString("before", "")?.takeIf { it != "null" }.orEmpty()
                            val after = titlesObj?.optString("after", "")?.takeIf { it != "null" }.orEmpty()
                            val first = u.optString("first_name", "")
                            val last = u.optString("last_name", "")
                            listOf(before, first, last, after).filter { it.isNotBlank() }.joinToString(" ")
                        } else ""
                        val match = extractLangText(obj, "match").ifBlank { null }
                        val id = u?.optString("id", "")?.takeIf { it.isNotBlank() }
                        val photoUrls = u?.optJSONObject("photo_urls")
                        val photoUrl = listOf("200x200", "100x100", "original")
                            .firstNotNullOfOrNull { key ->
                                photoUrls?.optString(key, "")?.takeIf { it.isNotBlank() && it != "null" }
                            }
                        val resolvedName = fullName.ifBlank { match ?: "Osoba" }
                        add(
                            TileCardItem(
                                title = resolvedName,
                                badge = id?.let { "ID: $it" },
                                subtitle = if (fullName.isNotBlank()) match else null,
                                person = if (id != null || fullName.isNotBlank()) {
                                    GroupPerson(
                                        id = id.orEmpty(),
                                        displayName = resolvedName,
                                        photoUrl = photoUrl
                                    )
                                } else null
                            )
                        )
                    }
                }
                TileCardsResult(items, "Brak wyników wyszukiwania osób.")
            }
            AppModule.BUILDINGS -> {
                val arr = JSONArray(trimmed)
                val items = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id", "")
                        val name = extractLangText(obj, "name").ifBlank { id }
                        add(TileCardItem(title = name, badge = id.takeIf { it.isNotBlank() && it != name }))
                    }
                }
                TileCardsResult(items, "Brak budynków w USOS.")
            }
            AppModule.PROGRAMS -> {
                val arr = JSONArray(trimmed)
                val items = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val progObj = obj.optJSONObject("programme")
                        val progName = progObj?.let { extractLangText(it, "description") }.orEmpty()
                            .ifBlank { progObj?.optString("id", "") ?: obj.optString("id", "Program") }
                        val status = obj.optString("status", "")
                        val statusPl = when (status) {
                            "active" -> "Aktywny"
                            "graduated_before_diploma" -> "Absolutorium"
                            "graduated" -> "Ukończony"
                            "cancelled" -> "Skreślony"
                            else -> status
                        }
                        val index = obj.optString("index_number", "").takeIf { it.isNotBlank() && it != "null" }
                        val stageDesc = obj.optJSONObject("stage")?.let { extractLangText(it, "description") }?.takeIf { it.isNotBlank() }
                        val sub = listOfNotNull(
                            index?.let { "Nr albumu: $it" },
                            stageDesc?.let { "Etap: $it" }
                        ).joinToString(" • ").ifBlank { null }
                        add(TileCardItem(title = progName, badge = statusPl.ifBlank { null }, subtitle = sub))
                    }
                }
                TileCardsResult(items, "Brak przypisanych programów studiów.")
            }
            AppModule.THESES -> {
                val list = if (trimmed.startsWith("[")) {
                    JSONArray(trimmed)
                } else {
                    val root = JSONObject(trimmed)
                    val combined = JSONArray()
                    root.optJSONArray("authored_theses")?.let { a ->
                        for (i in 0 until a.length()) combined.put(a.get(i))
                    }
                    root.optJSONArray("supervised_theses")?.let { s ->
                        for (i in 0 until s.length()) combined.put(s.get(i))
                    }
                    root.optJSONArray("items")?.let { searchItems ->
                        for (i in 0 until searchItems.length()) {
                            val itemObj = searchItems.optJSONObject(i) ?: continue
                            val thesisObj = itemObj.optJSONObject("thesis") ?: itemObj
                            combined.put(thesisObj)
                        }
                    }
                    combined
                }
                val items = buildList {
                    for (i in 0 until list.length()) {
                        val obj = list.optJSONObject(i) ?: continue
                        val thesis = parseThesisDetails(obj)
                        val authors = thesis.authors.joinToString(", ") { it.displayName }
                        val supervisors = thesis.supervisors.joinToString(", ") { it.displayName }
                        val sub = buildList {
                            if (authors.isNotBlank()) add("Autor: $authors")
                            if (supervisors.isNotBlank()) add("Promotor: $supervisors")
                        }.joinToString("\n").ifBlank { null }
                        add(TileCardItem(title = thesis.title, badge = thesis.type, subtitle = sub, thesis = thesis))
                    }
                }
                TileCardsResult(items, "Brak prac dyplomowych dla podanych kryteriów w USOS.")
            }
            else -> null
        }
    } catch (_: Exception) {
        null
    }
}

private fun formatTileResponse(tile: AppModule, raw: String): String {
    return try {
        val trimmed = raw.trim()
        when (tile) {
            AppModule.PAYMENTS -> {
                val arr = JSONArray(trimmed)
                if (arr.length() == 0) return "Brak naliczonych płatności na Twoim koncie USOS."
                buildString {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val desc = extractLangText(obj, "description").ifBlank { "Opłata" }
                        val total = obj.optString("total_amount", "").takeIf { it.isNotBlank() && it != "null" }
                            ?: obj.optString("amount", "")
                        val state = obj.optString("state", "")
                        val deadline = obj.optString("payment_deadline", "").takeIf { it.isNotBlank() && it != "null" }
                        val statePl = when (state) {
                            "paid" -> "Opłacono"
                            "unpaid" -> "Do zapłaty"
                            "overdue" -> "Po terminie"
                            else -> state
                        }
                        append("• ").append(desc)
                        if (total.isNotBlank()) append(" — $total PLN")
                        if (statePl.isNotBlank()) append(" ($statePl)")
                        if (deadline != null) append("\n  Termin: $deadline")
                        append("\n\n")
                    }
                }.ifBlank { "Brak płatności." }
            }
            AppModule.CALENDAR -> {
                val arr = JSONArray(trimmed)
                if (arr.length() == 0) return "Brak wydarzeń w kalendarzu na najbliższe 30 dni."
                buildString {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val name = extractLangText(obj, "name").ifBlank { "Wydarzenie" }
                        val start = obj.optString("start_date", "").take(10)
                        val end = obj.optString("end_date", "").take(10)
                        val dateRange = if (end.isNotBlank() && end != start) "$start – $end" else start
                        append("• ").append(name)
                        if (dateRange.isNotBlank()) append("\n  $dateRange")
                        append("\n\n")
                    }
                }.ifBlank { "Brak wydarzeń." }
            }
            AppModule.PROGRAMS -> {
                val arr = JSONArray(trimmed)
                if (arr.length() == 0) return "Brak przypisanych programów studiów."
                buildString {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val progObj = obj.optJSONObject("programme")
                        val progName = if (progObj != null) extractLangText(progObj, "description") else ""
                        val status = obj.optString("status", "")
                        val index = obj.optString("index_number", "")
                        append("• ").append(progName.ifBlank { obj.optString("id", "Program") })
                        if (status.isNotBlank()) append("\n  Status: $status")
                        if (index.isNotBlank() && index != "null") append(" | Nr albumu: $index")
                        append("\n\n")
                    }
                }.ifBlank { "Brak programów." }
            }
            AppModule.BUILDINGS -> {
                val arr = JSONArray(trimmed)
                if (arr.length() == 0) return "Brak budynków w USOS."
                buildString {
                    for (i in 0 until minOf(arr.length(), 40)) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id", "")
                        val name = extractLangText(obj, "name").ifBlank { id }
                        append("• ").append(name)
                        if (id.isNotBlank() && id != name) append(" ($id)")
                        append("\n")
                    }
                }.ifBlank { "Brak budynków." }
            }
            else -> formatUsosJson(raw)
        }
    } catch (_: Exception) {
        formatUsosJson(raw)
    }
}

private fun formatUsosJson(raw: String): String {
    return try {
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            if (arr.length() == 0) return "Brak wyników w USOS API."
            buildString {
                for (i in 0 until minOf(arr.length(), 25)) {
                    val itemText = formatJsonValue(arr.get(i))
                    if (itemText.isNotBlank()) {
                        append("• ").append(itemText.take(260)).append("\n\n")
                    }
                }
            }.ifBlank { "Brak wyników w USOS API." }
        } else {
            val obj = JSONObject(trimmed)
            val items = obj.optJSONArray("items")
            if (items != null) {
                if (items.length() == 0) return "Brak wyników w USOS API."
                return buildString {
                    for (i in 0 until minOf(items.length(), 25)) {
                        val itemText = formatJsonValue(items.get(i))
                        if (itemText.isNotBlank()) {
                            append("• ").append(itemText.take(260)).append("\n\n")
                        }
                    }
                }.ifBlank { "Brak wyników w USOS API." }
            }
            val keys = obj.keys()
            buildString {
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = formatJsonValue(obj.opt(k))
                    if (v.isNotBlank()) {
                        append(k).append(": ").append(v.take(300)).append("\n")
                    }
                }
            }.ifBlank { "Brak danych." }
        }
    } catch (_: Exception) {
        raw.take(4000)
    }
}

private fun buildFallbackText(tile: AppModule, isLoggedIn: Boolean, error: String?): String {
    if (!isLoggedIn) {
        return "Moduł: ${tile.label}\nEndpoint: ${tile.apiPath}\n\nZaloguj się przez USOS API w zakładce Konto, aby pobierać dane z serwerów Politechniki Rzeszowskiej."
    }
    val err = error.orEmpty()
    if (err.contains("401") || err.contains("403") || err.contains("scope", ignoreCase = true)) {
        return "Brak uprawnień (scope) w obecnym tokenie USOS dla modułu „${tile.label}”.\n\nWyloguj się i zaloguj ponownie w zakładce Konto, aby nadać aplikacji dostęp do płatności i ankiet."
    }
    return "Nie udało się pobrać danych (${error ?: "brak połączenia"}).\nBrak zapisanej kopii lokalnej dla tego modułu."
}
