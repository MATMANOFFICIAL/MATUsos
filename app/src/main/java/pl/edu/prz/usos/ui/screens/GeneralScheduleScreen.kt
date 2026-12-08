package pl.edu.prz.usos.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.edu.prz.usos.data.local.PrzFaculty
import pl.edu.prz.usos.data.remote.FacultyResourceItem
import pl.edu.prz.usos.data.remote.FacultyResourceKind
import pl.edu.prz.usos.data.remote.FacultyScheduleScraper
import pl.edu.prz.usos.data.remote.PeiClassItem
import pl.edu.prz.usos.data.remote.PeiGeneralTimetableParser
import pl.edu.prz.usos.data.remote.PeiGroupEntry
import pl.edu.prz.usos.data.remote.PeiParsedIndex
import pl.edu.prz.usos.data.remote.PeiViewType
import pl.edu.prz.usos.ui.theme.LocalAppHeaderColors
import pl.edu.prz.usos.ui.theme.PrzBlue
import pl.edu.prz.usos.ui.theme.PrzGold
import pl.edu.prz.usos.ui.theme.PrzTeal
import java.time.DayOfWeek
import java.time.LocalDate

private enum class GeneralSourceMode(
    val label: String,
    val scraperPages: List<Pair<String, String>>? = null,
    val directWebUrl: String? = null
) {
    WEII_GROUPS("WEiI Stacj."),
    WEII_TEACHERS("WEiI Prow."),
    WEII_ROOMS("WEiI Sale"),
    WEII_NIESTAC(
        "WEiI Niestacj.",
        scraperPages = listOf("Niestacjonarne" to "https://weii.prz.edu.pl/studenci/rozklady-zajec/studia-nies")
    ),
    WMIFS_FET("WMiFS (FET)"),
    WMIFS_FILES(
        "WMiFS (Pliki)",
        scraperPages = listOf("WMiFS" to "https://wmifs.prz.edu.pl/studenci/rozklady-zajec")
    ),
    WZ_FILES(
        "WZ (PDF/DOC)",
        scraperPages = listOf(
            "Stacjonarne" to "https://wz.prz.edu.pl/studenci/rozklad-zajec/studia-stacjonarne",
            "Niestacjonarne" to "https://wz.prz.edu.pl/studenci/rozklad-zajec/studia-niestacjonarne"
        )
    ),
    WBMIL_FILES(
        "WBMiL (PDF/XLS)",
        scraperPages = listOf(
            "Stacjonarne" to "https://wbmil.prz.edu.pl/dla-studentow/rozklady-zajec/studia-stacjonarne",
            "Niestacjonarne" to "https://wbmil.prz.edu.pl/dla-studentow/rozklady-zajec/studia-niestacjonarne"
        )
    ),
    WCH_USOS(
        "WCh (USOS)",
        scraperPages = listOf(
            "Semestr zimowy" to "https://wch.prz.edu.pl/studenci/plan-zajec/semestr-zimowy",
            "Semestr letni" to "https://wch.prz.edu.pl/studenci/plan-zajec/semestr-letni"
        )
    ),
    WMT_FILES(
        "WMT (PDF)",
        scraperPages = listOf("WMT Stalowa Wola" to "https://wmt.prz.edu.pl/studenci/rozklad-zajec")
    ),
    WBISIA_WEB("WBIŚiA (Strona)", directWebUrl = "https://wbisia.prz.edu.pl/studenci/rozklady-zajec"),
    CUSTOM_FET("Własny FET")
}

@Composable
fun GeneralScheduleScreen(
    selectedFaculty: PrzFaculty = PrzFaculty.WEII,
    pendingTeacher: PeiGroupEntry? = null,
    onConsumePendingTeacher: () -> Unit = {},
    onOpenLecturer: (String) -> Unit = {},
    onImportToSchedule: (groupName: String, classes: List<PeiClassItem>, currentWeekType: String) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("pei_general_prefs", Context.MODE_PRIVATE) }
    val semesters = remember { PeiGeneralTimetableParser.availableSemesters() }
    val scope = rememberCoroutineScope()

    var sourceMode by remember(selectedFaculty) {
        mutableStateOf(
            when (selectedFaculty) {
                PrzFaculty.WEII -> GeneralSourceMode.WEII_GROUPS
                PrzFaculty.WMIFS -> GeneralSourceMode.WMIFS_FET
                PrzFaculty.WZ -> GeneralSourceMode.WZ_FILES
                PrzFaculty.WBMIL -> GeneralSourceMode.WBMIL_FILES
                PrzFaculty.WBISIA -> GeneralSourceMode.WBISIA_WEB
                PrzFaculty.WCH -> GeneralSourceMode.WCH_USOS
                PrzFaculty.WMT -> GeneralSourceMode.WMT_FILES
            }
        )
    }

    var customFetUrl by remember { mutableStateOf(prefs.getString("custom_fet_url", "") ?: "") }
    var selectedSemester by remember {
        val savedCode = prefs.getString("semester_code", semesters.first().code)
        mutableStateOf(semesters.firstOrNull { it.code == savedCode } ?: semesters.first())
    }
    var parsedIndex by remember { mutableStateOf<PeiParsedIndex?>(null) }
    var selectedGroup by remember { mutableStateOf<PeiGroupEntry?>(null) }
    var groupClasses by remember { mutableStateOf<List<PeiClassItem>>(emptyList()) }

    var scrapedItems by remember { mutableStateOf<List<FacultyResourceItem>>(emptyList()) }
    var activeResourcePreview by remember { mutableStateOf<FacultyResourceItem?>(null) }
    var scraperSearch by remember { mutableStateOf("") }
    var scraperSection by remember { mutableStateOf("Wszystkie") }

    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var selectedWeek by remember { mutableStateOf("A") }
    var currentWeekType by remember { mutableStateOf(prefs.getString("current_week_type", "A") ?: "A") }

    LaunchedEffect(Unit) {
        val cal = runCatching {
            pl.edu.prz.usos.data.remote.PrzAcademicCalendarRepository.fetchAndCache(context)
        }.getOrNull()
        val mondayKey = LocalDate.now()
            .with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            .format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)
        val detected = cal?.weekTypeByMonday?.get(mondayKey)
        if (detected == "A" || detected == "B") {
            currentWeekType = detected
            prefs.edit().putString("current_week_type", detected).apply()
        }
    }
    var selectedDay by remember {
        val dow = LocalDate.now().dayOfWeek
        val idx = when (dow) {
            DayOfWeek.MONDAY -> 0
            DayOfWeek.TUESDAY -> 1
            DayOfWeek.WEDNESDAY -> 2
            DayOfWeek.THURSDAY -> 3
            DayOfWeek.FRIDAY -> 4
            else -> 0
        }
        mutableIntStateOf(idx)
    }
    var showGroupDialog by remember { mutableStateOf(false) }

    fun loadSource(forceRefresh: Boolean) {
        if (sourceMode.directWebUrl != null) return
        val pages = sourceMode.scraperPages
        if (pages != null) {
            scope.launch {
                isLoading = true
                errorMsg = null
                activeResourcePreview = null
                scraperSection = "Wszystkie"
                try {
                    scrapedItems = FacultyScheduleScraper.fetchResources(pages)
                    if (scrapedItems.isEmpty()) {
                        errorMsg = "Nie znaleziono plików ani linków na stronie wydziału."
                    }
                } catch (e: Exception) {
                    if (scrapedItems.isNotEmpty()) {
                        errorMsg = "Brak internetu — używam zapisanej kopii (${e.message ?: "błąd sieci"})"
                    } else {
                        errorMsg = e.message ?: "Błąd pobierania strony wydziału"
                    }
                } finally {
                    isLoading = false
                }
            }
            return
        }

        scope.launch {
            isLoading = true
            errorMsg = null
            try {
                val targetUrl: String
                val cacheKey: String
                when (sourceMode) {
                    GeneralSourceMode.WEII_GROUPS -> {
                        targetUrl = selectedSemester.urlFor(PeiViewType.SUBGROUPS)
                        cacheKey = "${selectedSemester.code}_subgroups"
                    }
                    GeneralSourceMode.WEII_TEACHERS -> {
                        targetUrl = selectedSemester.urlFor(PeiViewType.TEACHERS)
                        cacheKey = "${selectedSemester.code}_teachers"
                    }
                    GeneralSourceMode.WEII_ROOMS -> {
                        targetUrl = selectedSemester.urlFor(PeiViewType.ROOMS)
                        cacheKey = "${selectedSemester.code}_rooms"
                    }
                    GeneralSourceMode.WMIFS_FET -> {
                        targetUrl = PeiGeneralTimetableParser.discoverWmifsFetUrl()
                        cacheKey = "wmifs_${targetUrl.hashCode()}"
                    }
                    GeneralSourceMode.CUSTOM_FET -> {
                        if (customFetUrl.isBlank()) {
                            parsedIndex = null
                            groupClasses = emptyList()
                            errorMsg = null
                            isLoading = false
                            return@launch
                        }
                        targetUrl = customFetUrl.trim()
                        cacheKey = "custom_${targetUrl.hashCode()}"
                    }
                    else -> return@launch
                }

                val idx = PeiGeneralTimetableParser.fetchIndex(context, cacheKey, targetUrl, forceRefresh)
                parsedIndex = idx
                val savedTableKey = "table_id_${sourceMode.name}"
                val defaultTable = if (sourceMode == GeneralSourceMode.WEII_GROUPS) "table_127" else ""
                val savedTableId = prefs.getString(savedTableKey, defaultTable)
                val group = idx.groups.firstOrNull { it.tableId == savedTableId } ?: idx.groups.firstOrNull()
                selectedGroup = group
                groupClasses = if (group != null) {
                    withContext(Dispatchers.Default) {
                        PeiGeneralTimetableParser.parseGroupTable(idx.rawHtml, group.tableId)
                    }
                } else emptyList()
            } catch (e: Exception) {
                if (parsedIndex != null && groupClasses.isNotEmpty()) {
                    errorMsg = "Brak internetu — wyświetlono zapisaną kopię lokalną."
                } else {
                    errorMsg = e.message ?: "Nie udało się pobrać planu ogólnego"
                    parsedIndex = null
                    groupClasses = emptyList()
                }
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(selectedSemester, sourceMode) {
        prefs.edit().putString("semester_code", selectedSemester.code).apply()
        if (sourceMode.directWebUrl == null &&
            !(sourceMode == GeneralSourceMode.CUSTOM_FET && customFetUrl.isBlank())
        ) {
            loadSource(forceRefresh = false)
        }
    }

    LaunchedEffect(pendingTeacher) {
        val teacher = pendingTeacher ?: return@LaunchedEffect
        prefs.edit().putString("table_id_${GeneralSourceMode.WEII_TEACHERS.name}", teacher.tableId).apply()
        val latestSem = semesters.firstOrNull()
        if (latestSem != null && selectedSemester != latestSem) {
            selectedSemester = latestSem
        }
        if (sourceMode != GeneralSourceMode.WEII_TEACHERS) {
            sourceMode = GeneralSourceMode.WEII_TEACHERS
        } else {
            loadSource(forceRefresh = false)
        }
        onConsumePendingTeacher()
    }

    val dayClasses = remember(groupClasses, selectedDay, selectedWeek) {
        groupClasses.filter { it.dayIndex == selectedDay && it.weekType == selectedWeek }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val header = LocalAppHeaderColors.current
        Surface(color = header.background, contentColor = header.content, shadowElevation = 4.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Plan Ogólny PRz",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            sourceMode.directWebUrl != null -> sourceMode.label
                            sourceMode.scraperPages != null -> "${sourceMode.label} (${scrapedItems.size} pozycji)"
                            else -> parsedIndex?.title ?: selectedSemester.label
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = header.subContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (sourceMode.directWebUrl == null) {
                    IconButton(onClick = { loadSource(forceRefresh = true) }, enabled = !isLoading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Odśwież", tint = header.content)
                    }
                } else {
                    IconButton(onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sourceMode.directWebUrl)))
                    }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Otwórz", tint = header.content)
                    }
                }
            }
        }

        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
        }

        // Source / Faculty selector
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(GeneralSourceMode.entries) { mode ->
                FilterChip(
                    selected = sourceMode == mode,
                    onClick = {
                        activeResourcePreview = null
                        sourceMode = mode
                    },
                    label = { Text(mode.label) }
                )
            }
        }

        val directWeb = sourceMode.directWebUrl
        if (directWeb != null) {
            FacultyWebViewer(url = directWeb)
            return
        }

        if (sourceMode.scraperPages != null) {
            val preview = activeResourcePreview
            if (preview != null) {
                val viewerUrl = when (preview.kind) {
                    FacultyResourceKind.PDF, FacultyResourceKind.DOC, FacultyResourceKind.XLS ->
                        "https://docs.google.com/gview?embedded=true&url=${Uri.encode(preview.url.substringBefore('#'))}"
                    else -> preview.url
                }
                FacultyWebViewer(
                    url = viewerUrl,
                    externalUrl = preview.url,
                    onBackToList = { activeResourcePreview = null }
                )
                return
            }

            ScrapedFacultyList(
                items = scrapedItems,
                searchQuery = scraperSearch,
                onSearchChange = { scraperSearch = it },
                selectedSection = scraperSection,
                onSectionChange = { scraperSection = it },
                errorMsg = errorMsg,
                isLoading = isLoading,
                onOpenItem = { item -> activeResourcePreview = item }
            )
            return
        }

        if (sourceMode == GeneralSourceMode.CUSTOM_FET) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customFetUrl,
                    onValueChange = {
                        customFetUrl = it
                        prefs.edit().putString("custom_fet_url", it.trim()).apply()
                    },
                    label = { Text("Link HTML z FET (np. WMiFS / WEiI)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                Button(
                    onClick = { loadSource(forceRefresh = true) },
                    enabled = customFetUrl.isNotBlank() && !isLoading
                ) {
                    Text("Pobierz")
                }
            }
        } else if (sourceMode != GeneralSourceMode.WMIFS_FET) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(semesters) { sem ->
                    FilterChip(
                        selected = sem.code == selectedSemester.code,
                        onClick = { selectedSemester = sem },
                        label = { Text(sem.label) }
                    )
                }
            }
        }

        val pickerPrefix = when (sourceMode) {
            GeneralSourceMode.WEII_TEACHERS -> "Prowadzący"
            GeneralSourceMode.WEII_ROOMS -> "Sala"
            else -> "Grupa / Tabela"
        }
        OutlinedCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .clickable(enabled = parsedIndex != null) { showGroupDialog = true },
            shape = RoundedCornerShape(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedGroup?.let { "$pickerPrefix: ${it.groupName}" } ?: "Wybierz pozycję...",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (!selectedGroup?.sectionTitle.isNullOrBlank()) {
                        Text(
                            text = selectedGroup!!.sectionTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(Icons.Default.ArrowDropDown, contentDescription = "Zmień", tint = MaterialTheme.colorScheme.primary)
            }
        }

        if (selectedGroup != null && groupClasses.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Teraz tydz.:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                listOf("A", "B").forEach { w ->
                    FilterChip(
                        selected = currentWeekType == w,
                        onClick = {
                            currentWeekType = w
                            prefs.edit().putString("current_week_type", w).apply()
                        },
                        label = { Text(w, fontWeight = FontWeight.Bold) }
                    )
                }
                Button(
                    onClick = {
                        onImportToSchedule(selectedGroup!!.groupName, groupClasses, currentWeekType)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrzTeal, contentColor = Color.White),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text("Importuj semestr", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("A", "B").forEach { w ->
                FilterChip(
                    selected = selectedWeek == w,
                    onClick = { selectedWeek = w },
                    label = { Text("Tydz. $w", fontWeight = FontWeight.Bold) }
                )
            }
            Spacer(Modifier.width(4.dp))
            val days = listOf("Pn", "Wt", "Śr", "Cz", "Pt")
            days.forEachIndexed { idx, label ->
                val isSelected = selectedDay == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { selectedDay = idx }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (errorMsg != null) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = "$errorMsg\nSprawdź połączenie z internetem lub wybierz inne źródło/semestr.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFE53935)
                )
            }
        } else if (!isLoading && dayClasses.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Brak zajęć w tym dniu (Tydzień $selectedWeek).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(dayClasses) { item ->
                    PeiClassCard(item = item, onOpenLecturer = onOpenLecturer)
                }
            }
        }
    }

    if (showGroupDialog && parsedIndex != null) {
        GroupPickerDialog(
            groups = parsedIndex!!.groups,
            onDismiss = { showGroupDialog = false },
            onSelect = { group ->
                selectedGroup = group
                prefs.edit().putString("table_id_${sourceMode.name}", group.tableId).apply()
                showGroupDialog = false
                scope.launch {
                    groupClasses = withContext(Dispatchers.Default) {
                        PeiGeneralTimetableParser.parseGroupTable(parsedIndex!!.rawHtml, group.tableId)
                    }
                }
            }
        )
    }
}

@Composable
private fun ScrapedFacultyList(
    items: List<FacultyResourceItem>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedSection: String,
    onSectionChange: (String) -> Unit,
    errorMsg: String?,
    isLoading: Boolean,
    onOpenItem: (FacultyResourceItem) -> Unit
) {
    val sections = remember(items) {
        listOf("Wszystkie") + items.map { it.section }.distinct()
    }
    val filtered = remember(items, searchQuery, selectedSection) {
        items.filter { item ->
            val matchSec = selectedSection == "Wszystkie" || item.section == selectedSection
            val matchQuery = searchQuery.isBlank() ||
                item.title.contains(searchQuery, ignoreCase = true) ||
                item.section.contains(searchQuery, ignoreCase = true)
            matchSec && matchQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            label = { Text("Szukaj grupy / kierunku...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
        )
        if (sections.size > 2) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sections) { sec ->
                    FilterChip(
                        selected = selectedSection == sec,
                        onClick = { onSectionChange(sec) },
                        label = { Text(sec) }
                    )
                }
            }
        }
        if (errorMsg != null) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(errorMsg, color = Color(0xFFE53935), style = MaterialTheme.typography.bodyMedium)
            }
        } else if (!isLoading && filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Brak pasujących planów.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.url }) { item ->
                    val badgeColor = when (item.kind) {
                        FacultyResourceKind.PDF -> Color(0xFFE53935)
                        FacultyResourceKind.USOS -> PrzBlue
                        FacultyResourceKind.XLS -> PrzTeal
                        FacultyResourceKind.DOC -> PrzGold
                        FacultyResourceKind.WEB -> MaterialTheme.colorScheme.primary
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenItem(item) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = badgeColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = item.kind.badge,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(item.section, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FacultyWebViewer(
    url: String,
    externalUrl: String = url,
    onBackToList: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = {
                if (onBackToList != null) onBackToList()
                else webViewRef?.let { if (it.canGoBack()) it.goBack() }
            }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (onBackToList != null) "Lista planów" else "Wstecz")
            }
            TextButton(onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(externalUrl)))
            }) {
                Text("Otwórz / Pobierz")
                Spacer(Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, urlStr: String?): Boolean {
                            if (urlStr != null && urlStr.lowercase().endsWith(".pdf")) {
                                val viewerUrl = "https://docs.google.com/gview?embedded=true&url=${Uri.encode(urlStr)}"
                                view?.loadUrl(viewerUrl)
                                return true
                            }
                            return false
                        }
                    }
                    loadUrl(url)
                    webViewRef = this
                }
            },
            update = { view ->
                if (view.tag != url) {
                    view.tag = url
                    view.loadUrl(url)
                }
            }
        )
    }
}

@Composable
private fun PeiClassCard(
    item: PeiClassItem,
    onOpenLecturer: (String) -> Unit = {}
) {
    val badgeColor = when {
        item.activityType.contains("Wykład", ignoreCase = true) -> PrzGold
        item.activityType.contains("Lab", ignoreCase = true) -> PrzTeal
        item.activityType.contains("Projekt", ignoreCase = true) -> Color(0xFF9C6ADE)
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.width(56.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(item.startTime, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(item.endTime, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(54.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(badgeColor)
            )

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.subject,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.activityType.isNotBlank()) {
                        Surface(
                            color = badgeColor.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = item.activityType,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (item.room.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(2.dp))
                        Text(item.room, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (item.studentsSet.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(item.studentsSet, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (item.teacher.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    val primaryTeacher = item.teacher.split(",").firstOrNull()?.trim().orEmpty()
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = primaryTeacher.isNotBlank()) {
                                onOpenLecturer(primaryTeacher)
                            }
                            .padding(vertical = 2.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = item.teacher,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupPickerDialog(
    groups: List<PeiGroupEntry>,
    onDismiss: () -> Unit,
    onSelect: (PeiGroupEntry) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(groups, query) {
        if (query.isBlank()) groups
        else {
            val q = query.trim().lowercase()
            groups.filter {
                it.groupName.lowercase().contains(q) || it.sectionTitle.lowercase().contains(q)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wybierz pozycję") },
        text = {
            Column(modifier = Modifier.height(420.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Szukaj (grupa / nazwisko / sala)") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(filtered, key = { it.tableId }) { group ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(group) }
                                .padding(vertical = 8.dp)
                        ) {
                            Text(group.groupName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            if (group.sectionTitle.isNotBlank()) {
                                Text(group.sectionTitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Zamknij") }
        }
    )
}
