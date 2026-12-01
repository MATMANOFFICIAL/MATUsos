package pl.edu.prz.usos.ui.screens

import android.content.Context
import android.text.Html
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Grade
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import pl.edu.prz.usos.data.remote.AuthPreferences
import pl.edu.prz.usos.data.remote.UsosApiClient
import pl.edu.prz.usos.ui.theme.LocalAppHeaderColors
import pl.edu.prz.usos.ui.theme.PrzGold
import pl.edu.prz.usos.ui.theme.PrzGoldLight
import pl.edu.prz.usos.ui.theme.PrzNavy
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun MoreHubScreen(
    modulesConfig: List<ModuleConfig>,
    authPrefs: AuthPreferences,
    selectedFaculty: PrzFaculty = PrzFaculty.WEII,
    onOpenCoreModule: (AppModule) -> Unit
) {
    val visibleTiles = remember(modulesConfig) {
        modulesConfig.filter { it.placement == ModulePlacement.TILE }.map { it.module }
    }
    var activeApiTile by remember { mutableStateOf<AppModule?>(null) }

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
                            if (tile.apiPath == null) onOpenCoreModule(tile)
                            else activeApiTile = tile
                        }
                    )
                }
            }
        }
    }

    activeApiTile?.let { tile ->
        MoreTileDetailDialog(
            tile = tile,
            authPrefs = authPrefs,
            selectedFaculty = selectedFaculty,
            onDismiss = { activeApiTile = null }
        )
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

@Composable
private fun MoreTileDetailDialog(
    tile: AppModule,
    authPrefs: AuthPreferences,
    selectedFaculty: PrzFaculty,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apiClient = remember { UsosApiClient(authPrefs) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var contentText by remember { mutableStateOf("") }
    var tileCards by remember { mutableStateOf<List<TileCardItem>>(emptyList()) }
    var courseItems by remember { mutableStateOf<List<CourseSearchItem>>(emptyList()) }
    var selectedCourse by remember { mutableStateOf<CourseDetails?>(null) }
    var isOfflineCache by remember { mutableStateOf(false) }

    val needsSearch = tile == AppModule.COURSES || tile == AppModule.PEOPLE

    fun applyRawResponse(raw: String) {
        if (tile == AppModule.COURSES) {
            tileCards = emptyList()
            courseItems = parseCourseSearchItems(raw)
            contentText = if (courseItems.isEmpty()) "Brak wyników w USOS API." else ""
        } else {
            courseItems = emptyList()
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
            val cacheFile = File(context.filesDir, "tile_cache_${tile.id}.txt")
            try {
                val params = buildParamsForTile(tile, query, selectedFaculty)
                val raw = apiClient.fetchModuleJson(apiPath, params)
                withContext(Dispatchers.IO) { cacheFile.writeText(raw) }
                applyRawResponse(raw)
            } catch (e: Exception) {
                val cached = withContext(Dispatchers.IO) {
                    if (cacheFile.exists()) cacheFile.readText() else null
                }
                if (cached != null) {
                    isOfflineCache = true
                    applyRawResponse(cached)
                } else {
                    tileCards = emptyList()
                    courseItems = emptyList()
                    contentText = buildFallbackText(tile, authPrefs.isLoggedIn, e.message)
                }
            } finally {
                isLoading = false
            }
        }
    }

    fun loadCourseDetails(courseId: String, fallbackName: String) {
        scope.launch {
            isLoading = true
            try {
                val raw = apiClient.fetchModuleJson(
                    "services/courses/course",
                    mapOf("course_id" to courseId)
                )
                selectedCourse = parseCourseDetails(raw, courseId, fallbackName)
            } catch (e: Exception) {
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
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(tile) {
        if (!needsSearch || tile == AppModule.COURSES) loadTile()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(tile.label, fontWeight = FontWeight.Bold)
                Text(tile.apiPath.orEmpty(), style = MaterialTheme.typography.labelSmall, color = PrzGold)
            }
        },
        text = {
            Column(modifier = Modifier.height(360.dp)) {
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
                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (tile == AppModule.COURSES && selectedCourse != null) {
                    val details = selectedCourse!!
                    Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        TextButton(
                            onClick = { selectedCourse = null },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("← Wróć do listy przedmiotów")
                        }
                        Text(details.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Kod: ${details.id}", style = MaterialTheme.typography.labelSmall, color = PrzGold)
                        Spacer(Modifier.height(8.dp))
                        details.ects?.let {
                            Text("Punkty ECTS: $it", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                        }
                        details.isConducted?.let {
                            Text(
                                "Obecnie prowadzony: ${if (it) "Tak" else "Nie"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        details.description?.takeIf { it.isNotBlank() }?.let {
                            Text("Opis przedmiotu", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(it, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(8.dp))
                        }
                        details.learningOutcomes?.takeIf { it.isNotBlank() }?.let {
                            Text("Efekty uczenia się", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(it, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(8.dp))
                        }
                        details.assessmentCriteria?.takeIf { it.isNotBlank() }?.let {
                            Text("Kryteria oceny", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(it, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(8.dp))
                        }
                        details.homepageUrl?.takeIf { it.isNotBlank() }?.let {
                            Text("Strona: $it", style = MaterialTheme.typography.labelSmall, color = PrzGold)
                        }
                    }
                } else if (tile == AppModule.COURSES && courseItems.isNotEmpty()) {
                    Column(
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (item in courseItems) {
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
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (card in tileCards) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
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
                            }
                        }
                    }
                } else {
                    Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Text(
                            text = contentText.ifBlank { "Wpisz frazę i kliknij Szukaj." },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { loadTile(searchQuery) }) { Text("Odśwież") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Zamknij") }
        }
    )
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
    AppModule.PEOPLE -> mapOf("lang" to "pl", "query" to query.ifBlank { "Kowalski" })
    AppModule.BUILDINGS -> mapOf("fields" to "id|name")
    AppModule.PROGRAMS -> mapOf("fields" to "id|programme|status|stage|index_number")
    else -> emptyMap()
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
    val homepageUrl: String?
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
        CourseDetails(
            id = id,
            name = name,
            ects = ects,
            isConducted = isConducted,
            description = extractLangText(obj, "description").ifBlank { null },
            learningOutcomes = extractLangText(obj, "learning_outcomes").ifBlank { null },
            assessmentCriteria = extractLangText(obj, "assessment_criteria").ifBlank { null },
            homepageUrl = obj.optString("homepage_url", "").takeIf { it.isNotBlank() && it != "null" }
                ?: obj.optString("profile_url", "").takeIf { it.isNotBlank() && it != "null" }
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

private data class TileCardItem(
    val title: String,
    val badge: String? = null,
    val subtitle: String? = null,
    val details: String? = null,
    val isWarning: Boolean = false
)

private data class TileCardsResult(
    val items: List<TileCardItem>,
    val emptyMessage: String
)

private fun formatUserNamesList(arr: JSONArray?): String {
    if (arr == null) return ""
    return buildList {
        for (i in 0 until arr.length()) {
            val u = arr.optJSONObject(i) ?: continue
            val first = u.optString("first_name", "").trim()
            val last = u.optString("last_name", "").trim()
            val full = "$first $last".trim()
            if (full.isNotEmpty()) add(full)
        }
    }.joinToString(", ")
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
                        val obj = arr.optJSONObject(i) ?: continue
                        val title = extractLangText(obj, "title").ifBlank { "Komunikat" }
                        val pubDate = obj.optString("publication_date", "").take(10).ifBlank { null }
                        val snippet = extractLangText(obj, "headline_html")
                            .ifBlank { extractLangText(obj, "content_html") }
                            .take(240)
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
                        add(
                            TileCardItem(
                                title = fullName.ifBlank { match ?: "Osoba" },
                                badge = id?.let { "ID: $it" },
                                subtitle = if (fullName.isNotBlank()) match else null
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
                    combined
                }
                val items = buildList {
                    for (i in 0 until list.length()) {
                        val obj = list.optJSONObject(i) ?: continue
                        val title = extractLangText(obj, "titles")
                            .ifBlank { obj.optString("title", "").takeIf { it != "null" }.orEmpty() }
                            .ifBlank { "Praca dyplomowa" }
                        val type = when (obj.optString("type", "")) {
                            "engineer" -> "Inżynierska"
                            "master" -> "Magisterska"
                            "licentiate" -> "Licencjacka"
                            "doctoral" -> "Doktorska"
                            "postgraduate" -> "Podyplomowa"
                            else -> obj.optString("type", "").takeIf { it.isNotBlank() && it != "null" }
                        }
                        val authors = formatUserNamesList(obj.optJSONArray("authors"))
                        val supervisors = formatUserNamesList(obj.optJSONArray("supervisors"))
                        val sub = buildList {
                            if (authors.isNotBlank()) add("Autor: $authors")
                            if (supervisors.isNotBlank()) add("Promotor: $supervisors")
                        }.joinToString("\n").ifBlank { null }
                        add(TileCardItem(title = title, badge = type, subtitle = sub))
                    }
                }
                TileCardsResult(items, "Brak przypisanych prac dyplomowych w USOS.")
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
