package pl.edu.prz.usos.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pl.edu.prz.usos.data.local.PrzFaculty
import pl.edu.prz.usos.data.remote.AuthPreferences
import pl.edu.prz.usos.data.remote.KrkCycle
import pl.edu.prz.usos.data.remote.KrkKartaDetails
import pl.edu.prz.usos.data.remote.KrkKartaTable
import pl.edu.prz.usos.data.remote.KrkPlanSubject
import pl.edu.prz.usos.data.remote.KrkProgram
import pl.edu.prz.usos.data.remote.KrkSpecialty
import pl.edu.prz.usos.data.remote.KrkSyllabusRepository
import pl.edu.prz.usos.data.remote.UsosApiClient
import pl.edu.prz.usos.ui.theme.LocalAppHeaderColors
import pl.edu.prz.usos.ui.theme.PrzGold
import pl.edu.prz.usos.ui.theme.PrzTeal
import java.io.File

private data class StudentStudyProgram(
    val id: String,
    val name: String,
    val statusPl: String,
    val isPrimary: Boolean,
    val admissionDate: String?,
    val facultyName: String?,
    val level: String?,
    val mode: String?,
    val duration: String?,
    val title: String?,
    val description: String?,
    val stages: List<String>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyProgramsScreen(
    authPrefs: AuthPreferences,
    initialFaculty: PrzFaculty,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apiClient = remember { UsosApiClient(authPrefs) }

    var myPrograms by remember { mutableStateOf<List<StudentStudyProgram>>(emptyList()) }
    var selectedMyProgram by remember { mutableStateOf<StudentStudyProgram?>(null) }

    var activeFaculty by remember { mutableStateOf(initialFaculty) }
    var searchQuery by remember { mutableStateOf("") }
    var cycles by remember { mutableStateOf<List<KrkCycle>>(emptyList()) }
    var selectedCycle by remember { mutableStateOf<KrkCycle?>(null) }
    var krkPrograms by remember { mutableStateOf<List<KrkProgram>>(emptyList()) }
    var selectedProgram by remember { mutableStateOf<KrkProgram?>(null) }
    var specialties by remember { mutableStateOf<List<KrkSpecialty>>(emptyList()) }
    var selectedSpecialty by remember { mutableStateOf<KrkSpecialty?>(null) }
    var planSubjects by remember { mutableStateOf<List<KrkPlanSubject>>(emptyList()) }
    var selectedOptionsFor by remember { mutableStateOf<KrkPlanSubject?>(null) }
    var optionSubjects by remember { mutableStateOf<List<KrkPlanSubject>>(emptyList()) }
    var selectedKartaUrl by remember { mutableStateOf<String?>(null) }
    var selectedKarta by remember { mutableStateOf<KrkKartaDetails?>(null) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun handleBack() {
        when {
            selectedKartaUrl != null -> {
                selectedKartaUrl = null
                selectedKarta = null
            }
            selectedOptionsFor != null -> {
                selectedOptionsFor = null
                optionSubjects = emptyList()
            }
            selectedSpecialty != null -> {
                selectedSpecialty = null
                planSubjects = emptyList()
            }
            selectedProgram != null -> {
                selectedProgram = null
                specialties = emptyList()
            }
            else -> onBack()
        }
    }

    fun openKarta(url: String, forceRefresh: Boolean = false) {
        selectedKartaUrl = url
        selectedKarta = null
        errorMsg = null
        scope.launch {
            isLoading = true
            try {
                selectedKarta = KrkSyllabusRepository.fetchKartaDetails(context, url, forceRefresh)
                if (selectedKarta == null) errorMsg = "Nie udało się wczytać karty zajęć."
            } catch (e: Exception) {
                errorMsg = "Nie udało się wczytać karty zajęć: ${e.message}"
            } finally {
                isLoading = false
            }
        }
    }

    fun openOptions(subject: KrkPlanSubject, forceRefresh: Boolean = false) {
        val url = subject.selectionUrl ?: return
        selectedOptionsFor = subject
        optionSubjects = emptyList()
        errorMsg = null
        scope.launch {
            isLoading = true
            try {
                optionSubjects = KrkSyllabusRepository.fetchStudyPlanSubjects(
                    context,
                    KrkSpecialty(name = subject.name, href = url),
                    forceRefresh
                )
                if (optionSubjects.isEmpty()) errorMsg = "Nie znaleziono opcji dla tego przedmiotu."
            } catch (e: Exception) {
                errorMsg = "Nie udało się wczytać opcji: ${e.message}"
            } finally {
                isLoading = false
            }
        }
    }

    fun openPlanSubject(subject: KrkPlanSubject) {
        when {
            subject.selectionUrl != null -> openOptions(subject)
            subject.kartaUrl.isNotBlank() -> openKarta(subject.kartaUrl)
            else -> errorMsg = "Brak dostępnej karty lub listy opcji dla tego przedmiotu."
        }
    }

    BackHandler(onBack = ::handleBack)

    fun parseStudentPrograms(raw: String): List<StudentStudyProgram> = runCatching {
        val arr = JSONArray(raw.trim())
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val prog = obj.optJSONObject("programme")
                val name = prog?.let {
                    it.optJSONObject("description")?.let { d -> d.optString("pl").ifBlank { d.optString("en") } }
                        ?: it.optJSONObject("name")?.let { n -> n.optString("pl").ifBlank { n.optString("en") } }
                }.orEmpty().ifBlank { prog?.optString("id", "") ?: obj.optString("id", "Program") }

                val statusPl = when (obj.optString("status", "")) {
                    "active" -> "Aktywny"
                    "graduated_before_diploma" -> "Absolutorium"
                    "graduated" -> "Ukończony"
                    "cancelled" -> "Skreślony"
                    else -> obj.optString("status", "")
                }

                val facName = prog?.optJSONObject("faculty")?.optJSONObject("name")?.let {
                    it.optString("pl").ifBlank { it.optString("en") }
                }?.takeIf { it.isNotBlank() }

                val level = prog?.optJSONObject("level_of_studies")?.let {
                    it.optString("pl").ifBlank { it.optString("en") }
                }?.takeIf { it.isNotBlank() }

                val mode = prog?.optJSONObject("mode_of_studies")?.let {
                    it.optString("pl").ifBlank { it.optString("en") }
                }?.takeIf { it.isNotBlank() }

                val duration = prog?.optJSONObject("duration")?.let {
                    it.optString("pl").ifBlank { it.optString("en") }
                }?.takeIf { it.isNotBlank() } ?: prog?.optString("duration", "")?.takeIf { it.isNotBlank() && it != "null" }

                val profStatus = prog?.optJSONObject("professional_status")?.let {
                    it.optString("pl").ifBlank { it.optString("en") }
                }?.takeIf { it.isNotBlank() }

                val desc = prog?.optJSONObject("description")?.let {
                    it.optString("pl").ifBlank { it.optString("en") }
                }?.takeIf { it.isNotBlank() }

                val stagesArr = obj.optJSONArray("stages")
                val stages = buildList {
                    if (stagesArr != null) {
                        for (j in 0 until stagesArr.length()) {
                            val st = stagesArr.optJSONObject(j) ?: continue
                            val stDesc = st.optJSONObject("description")?.let {
                                it.optString("pl").ifBlank { it.optString("en") }
                            }.orEmpty().ifBlank { st.optString("id", "") }
                            val stStatus = st.optString("status", "")
                            if (stDesc.isNotBlank()) {
                                add(if (stStatus.isNotBlank()) "$stDesc ($stStatus)" else stDesc)
                            }
                        }
                    }
                }

                add(
                    StudentStudyProgram(
                        id = obj.optString("id", name),
                        name = name,
                        statusPl = statusPl,
                        isPrimary = obj.optBoolean("is_primary", false),
                        admissionDate = obj.optString("admission_date", "").takeIf { it.isNotBlank() && it != "null" },
                        facultyName = facName,
                        level = level,
                        mode = mode,
                        duration = duration,
                        title = profStatus,
                        description = desc,
                        stages = stages
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun loadStudentPrograms(forceRefresh: Boolean) {
        scope.launch {
            val cacheFile = File(context.filesDir, "tile_cache_programs_v2.json")
            if (authPrefs.isLoggedIn) {
                runCatching {
                    val fields = "id|status|admission_date|is_primary|programme[id|name|description|faculty|mode_of_studies|level_of_studies|duration|professional_status]|stages[id|description|status]"
                    val raw = runCatching {
                        apiClient.fetchModuleJson("services/progs/student", mapOf("fields" to fields))
                    }.getOrElse {
                        apiClient.fetchModuleJson("services/progs/student", mapOf("fields" to "id|programme|status"))
                    }
                    withContext(Dispatchers.IO) { cacheFile.writeText(raw) }
                    myPrograms = parseStudentPrograms(raw)
                }.onFailure {
                    if (cacheFile.exists()) {
                        myPrograms = parseStudentPrograms(withContext(Dispatchers.IO) { cacheFile.readText() })
                    }
                }
            } else if (cacheFile.exists()) {
                myPrograms = parseStudentPrograms(withContext(Dispatchers.IO) { cacheFile.readText() })
            }
        }
    }

    fun loadKrkCatalog(faculty: PrzFaculty, cycleOverride: KrkCycle? = null, forceRefresh: Boolean = false) {
        scope.launch {
            isLoading = true
            errorMsg = null
            try {
                val wCode = KrkSyllabusRepository.facultyCodeFor(faculty)
                val loadedCycles = KrkSyllabusRepository.fetchCycles(context, wCode, forceRefresh)
                cycles = loadedCycles
                val targetCycle = cycleOverride ?: loadedCycles.firstOrNull {
                    it.code.toIntOrNull()?.let { y -> y <= 2026 } == true
                } ?: loadedCycles.firstOrNull()
                selectedCycle = targetCycle
                krkPrograms = if (targetCycle != null) {
                    KrkSyllabusRepository.fetchPrograms(context, wCode, targetCycle.code, forceRefresh)
                } else emptyList()
            } catch (e: Exception) {
                errorMsg = "Nie udało się pobrać katalogu KRK: ${e.message}"
            } finally {
                isLoading = false
            }
        }
    }

    fun openKrkProgram(program: KrkProgram, forceRefresh: Boolean = false) {
        scope.launch {
            isLoading = true
            errorMsg = null
            selectedProgram = program
            selectedSpecialty = null
            planSubjects = emptyList()
            try {
                val specs = KrkSyllabusRepository.fetchSpecialties(context, program, forceRefresh)
                specialties = specs
                if (specs.size == 1) {
                    selectedSpecialty = specs.first()
                    planSubjects = KrkSyllabusRepository.fetchStudyPlanSubjects(context, specs.first(), forceRefresh)
                }
            } catch (e: Exception) {
                errorMsg = "Nie udało się pobrać specjalności: ${e.message}"
            } finally {
                isLoading = false
            }
        }
    }

    fun openKrkSpecialty(spec: KrkSpecialty, forceRefresh: Boolean = false) {
        scope.launch {
            isLoading = true
            errorMsg = null
            selectedSpecialty = spec
            try {
                planSubjects = KrkSyllabusRepository.fetchStudyPlanSubjects(context, spec, forceRefresh)
            } catch (e: Exception) {
                errorMsg = "Nie udało się pobrać siatki przedmiotów: ${e.message}"
            } finally {
                isLoading = false
            }
        }
    }

    fun openKrkForStudentProgram(prog: StudentStudyProgram) {
        val cleanName = prog.name
            .substringBefore("(")
            .substringBefore(",")
            .substringBefore(" - ")
            .trim()
        val targetFaculty = prog.facultyName?.let { fac ->
            PrzFaculty.entries.firstOrNull {
                fac.contains(it.shortName, ignoreCase = true) ||
                    fac.contains(it.fullName, ignoreCase = true) ||
                    it.fullName.contains(fac, ignoreCase = true)
            }
        } ?: activeFaculty

        scope.launch {
            selectedMyProgram = null
            var programsToSearch = krkPrograms
            if (targetFaculty != activeFaculty || programsToSearch.isEmpty()) {
                activeFaculty = targetFaculty
                isLoading = true
                errorMsg = null
                try {
                    val wCode = KrkSyllabusRepository.facultyCodeFor(targetFaculty)
                    val loadedCycles = KrkSyllabusRepository.fetchCycles(context, wCode, false)
                    cycles = loadedCycles
                    val targetCycle = loadedCycles.firstOrNull {
                        it.code.toIntOrNull()?.let { y -> y <= 2026 } == true
                    } ?: loadedCycles.firstOrNull()
                    selectedCycle = targetCycle
                    programsToSearch = if (targetCycle != null) {
                        KrkSyllabusRepository.fetchPrograms(context, wCode, targetCycle.code, false)
                    } else emptyList()
                    krkPrograms = programsToSearch
                } catch (e: Exception) {
                    errorMsg = "Nie udało się pobrać katalogu KRK: ${e.message}"
                } finally {
                    isLoading = false
                }
            }

            val matched = programsToSearch.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
                ?: programsToSearch.firstOrNull {
                    cleanName.isNotBlank() &&
                        (it.name.contains(cleanName, ignoreCase = true) || cleanName.contains(it.name, ignoreCase = true))
                }

            if (matched != null) {
                searchQuery = ""
                openKrkProgram(matched)
            } else {
                searchQuery = cleanName
            }
        }
    }

    LaunchedEffect(Unit) {
        loadStudentPrograms(forceRefresh = false)
        loadKrkCatalog(activeFaculty)
    }

    val filteredKrkPrograms = remember(krkPrograms, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) krkPrograms else krkPrograms.filter { it.name.contains(q, ignoreCase = true) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val header = LocalAppHeaderColors.current
        Surface(color = header.background, contentColor = header.content, shadowElevation = 4.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = ::handleBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            selectedKartaUrl != null -> selectedKarta?.title ?: "Karta zajęć"
                            selectedOptionsFor != null -> selectedOptionsFor!!.name
                            selectedSpecialty != null -> selectedSpecialty!!.name
                            selectedProgram != null -> selectedProgram!!.name
                            else -> "Programy studiów i sylabusy"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = listOfNotNull(
                            activeFaculty.shortName,
                            selectedCycle?.label ?: "KRK PRz",
                            selectedSpecialty?.let { s ->
                                listOf(s.studyMode, s.degreeLevel).filter { it.isNotBlank() }.joinToString(", ").takeIf { it.isNotBlank() }
                            }
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = PrzGold
                    )
                }
                IconButton(onClick = {
                    loadStudentPrograms(forceRefresh = true)
                    when {
                        selectedKartaUrl != null -> openKarta(selectedKartaUrl!!, forceRefresh = true)
                        selectedOptionsFor != null -> openOptions(selectedOptionsFor!!, forceRefresh = true)
                        selectedSpecialty != null -> openKrkSpecialty(selectedSpecialty!!, forceRefresh = true)
                        selectedProgram != null -> openKrkProgram(selectedProgram!!, forceRefresh = true)
                        else -> loadKrkCatalog(activeFaculty, selectedCycle, forceRefresh = true)
                    }
                }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Odśwież")
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = {
                loadStudentPrograms(forceRefresh = true)
                when {
                    selectedKartaUrl != null -> openKarta(selectedKartaUrl!!, forceRefresh = true)
                    selectedOptionsFor != null -> openOptions(selectedOptionsFor!!, forceRefresh = true)
                    selectedSpecialty != null -> openKrkSpecialty(selectedSpecialty!!, forceRefresh = true)
                    selectedProgram != null -> openKrkProgram(selectedProgram!!, forceRefresh = true)
                    else -> loadKrkCatalog(activeFaculty, selectedCycle, forceRefresh = true)
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            when {
                selectedKartaUrl != null -> {
                    val karta = selectedKarta
                    if (karta == null) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoading) CircularProgressIndicator()
                            else Text(
                                errorMsg ?: "Nie udało się wczytać karty zajęć.",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                KrkBasicInfoCard(karta.basicInfo)
                            }
                            karta.sections.forEachIndexed { sectionIndex, section ->
                                item(key = "karta_section_$sectionIndex") {
                                    Text(
                                        section.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                                if (section.body.isNotBlank()) {
                                    item(key = "karta_body_$sectionIndex") {
                                        Card(
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                        ) {
                                            Text(
                                                section.body,
                                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                                section.tables.forEachIndexed { tableIndex, table ->
                                    item(key = "karta_table_${sectionIndex}_$tableIndex") {
                                        KrkResponsiveTable(table)
                                    }
                                }
                            }
                        }
                    }
                }

                selectedOptionsFor != null -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Text(
                                "Wszystkie dostępne opcje dla „${selectedOptionsFor!!.name}”",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        optionSubjects.groupBy { it.semester }.toSortedMap().forEach { (semester, subjects) ->
                            item(key = "options_sem_$semester") {
                                Text(
                                    "Semestr $semester",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            items(subjects) { subject ->
                                KrkPlanSubjectRow(subject, ::openPlanSubject)
                            }
                        }
                        if (isLoading) {
                            item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                        }
                        if (errorMsg != null) {
                            item {
                                Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                selectedSpecialty != null -> {
                    val grouped = remember(planSubjects) {
                        planSubjects.groupBy { it.semester }.toSortedMap()
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        grouped.forEach { (sem, subjects) ->
                            item(key = "sem_$sem") {
                                Text(
                                    text = "Semestr $sem",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                            items(subjects) { subj ->
                                KrkPlanSubjectRow(subj, ::openPlanSubject)
                            }
                        }
                        if (errorMsg != null) {
                            item {
                                Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                selectedProgram != null -> {
                    val groupedSpecs = remember(specialties) {
                        specialties.groupBy { s ->
                            listOf(s.studyMode, s.degreeLevel)
                                .filter { it.isNotBlank() }
                                .joinToString(" • ")
                                .ifBlank { "Specjalności" }
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Text(
                                text = "Wybierz specjalność / ścieżkę (${selectedProgram!!.name}):",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        groupedSpecs.forEach { (groupHeader, groupItems) ->
                            item(key = "spec_hdr_$groupHeader") {
                                Text(
                                    text = groupHeader,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = PrzGold,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                            items(groupItems, key = { it.href }) { spec ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { openKrkSpecialty(spec) },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(spec.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            if (groupHeader != "Specjalności") {
                                                Text(groupHeader, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null)
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (myPrograms.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Twoje programy studiów",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            items(myPrograms, key = { it.id }) { prog ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedMyProgram = prog },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.School, contentDescription = null, tint = PrzGold)
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(prog.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                            val sub = listOfNotNull(
                                                prog.statusPl.takeIf { it.isNotBlank() },
                                                prog.level,
                                                prog.mode
                                            ).joinToString(" • ")
                                            if (sub.isNotBlank()) {
                                                Text(sub, style = MaterialTheme.typography.labelSmall, color = PrzTeal)
                                            }
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null)
                                    }
                                }
                            }
                            item { HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp)) }
                        }

                        item {
                            Text(
                                text = "Wszystkie kierunki PRz (Plany studiów i sylabusy)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        item {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Szukaj kierunku (np. Informatyka, Lotnictwo)...") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PrzFaculty.entries.forEach { fac ->
                                    FilterChip(
                                        selected = activeFaculty == fac,
                                        onClick = {
                                            activeFaculty = fac
                                            loadKrkCatalog(fac)
                                        },
                                        label = { Text(fac.shortName, style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }
                            }
                        }

                        if (cycles.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    cycles.take(6).forEach { cyc ->
                                        FilterChip(
                                            selected = selectedCycle?.code == cyc.code,
                                            onClick = { loadKrkCatalog(activeFaculty, cyc) },
                                            label = { Text(cyc.label, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                        }

                        if (errorMsg != null) {
                            item {
                                Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }

                        items(filteredKrkPrograms, key = { "${it.facultyCode}_${it.cycleCode}_${it.courseCode}_${it.name}" }) { prog ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openKrkProgram(prog) },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(prog.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text("${activeFaculty.shortName} • ${selectedCycle?.label.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = PrzGold)
                                    }
                                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedMyProgram?.let { prog ->
        AlertDialog(
            onDismissRequest = { selectedMyProgram = null },
            title = { Text(prog.name, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (prog.statusPl.isNotBlank()) Text("Status: ${prog.statusPl}", style = MaterialTheme.typography.bodySmall, color = PrzTeal)
                    prog.facultyName?.let { Text("Wydział: $it", style = MaterialTheme.typography.bodySmall) }
                    prog.level?.let { Text("Poziom: $it", style = MaterialTheme.typography.bodySmall) }
                    prog.mode?.let { Text("Forma: $it", style = MaterialTheme.typography.bodySmall) }
                    prog.duration?.let { Text("Czas trwania: $it", style = MaterialTheme.typography.bodySmall) }
                    prog.title?.let { Text("Tytuł zawodowy: $it", style = MaterialTheme.typography.bodySmall) }
                    prog.admissionDate?.let { Text("Data przyjęcia: $it", style = MaterialTheme.typography.bodySmall) }
                    if (prog.stages.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Etapy studiów", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        prog.stages.forEach { st ->
                            Text("• $st", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    HorizontalDivider()
                    Button(
                        onClick = { openKrkForStudentProgram(prog) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Pokaż siatkę i sylabusy w KRK")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedMyProgram = null }) { Text("Zamknij") }
            }
        )
    }
}

@Composable
private fun KrkPlanSubjectRow(
    subject: KrkPlanSubject,
    onClick: (KrkPlanSubject) -> Unit
) {
    val isSelectable = subject.selectionUrl != null
    val isClickable = isSelectable || subject.kartaUrl.isNotBlank()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = isClickable) { onClick(subject) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(subject.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                val hours = listOfNotNull(
                    subject.hoursW.takeIf { it > 0 }?.let { "W:$it" },
                    subject.hoursC.takeIf { it > 0 }?.let { "Ć:$it" },
                    subject.hoursL.takeIf { it > 0 }?.let { "L:$it" },
                    subject.hoursP.takeIf { it > 0 }?.let { "P:$it" }
                ).joinToString(" ")
                val meta = listOfNotNull(
                    hours.takeIf { it.isNotBlank() },
                    subject.ects.takeIf { it.isNotBlank() }?.let { "$it ECTS" },
                    if (subject.hasExam) "Egzamin" else null,
                    subject.unitShort.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                if (meta.isNotBlank()) {
                    Text(meta, style = MaterialTheme.typography.labelSmall, color = PrzGold)
                }
                if (isSelectable) {
                    Text(
                        "Dotknij, aby zobaczyć wszystkie opcje",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (isClickable) {
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun KrkBasicInfoCard(items: List<Pair<String, String>>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Podstawowe informacje",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            items.forEachIndexed { index, (label, value) ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.bodyMedium)
                }
                if (index < items.lastIndex) HorizontalDivider()
            }
        }
    }
}

@Composable
internal fun KrkResponsiveTable(table: KrkKartaTable) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            table.caption?.let {
                Text(it, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
            table.rows.forEachIndexed { rowIndex, row ->
                if (rowIndex > 0) HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEachIndexed { cellIndex, cell ->
                        val label = table.headers.getOrNull(cellIndex)
                            ?.takeIf { it.isNotBlank() }
                            ?: if (row.size == 1) null else "Pozycja ${cellIndex + 1}"
                        if (label != null) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(cell, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
