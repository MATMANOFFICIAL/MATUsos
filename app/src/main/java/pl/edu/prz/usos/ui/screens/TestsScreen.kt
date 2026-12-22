package pl.edu.prz.usos.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pl.edu.prz.usos.data.model.SyncInfo
import pl.edu.prz.usos.data.model.TestItem
import pl.edu.prz.usos.data.model.termSortKey
import pl.edu.prz.usos.ui.theme.LocalAppHeaderColors
import pl.edu.prz.usos.ui.theme.PrzGold
import pl.edu.prz.usos.ui.theme.PrzTeal
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestsScreen(
    tests: List<TestItem>,
    syncInfo: SyncInfo,
    isRefreshing: Boolean = false,
    lastSyncDiagnostic: String? = null,
    onRefresh: () -> Unit = {},
    onAddManualTest: (
        courseName: String,
        title: String,
        type: String,
        dateYmd: String,
        maxPoints: Double?,
        description: String
    ) -> Unit,
    onDeleteTest: (String) -> Unit,
    unreadTestIds: Set<String> = emptySet(),
    showUnreadBadges: Boolean = true,
    hideUngraded: Boolean = true,
    onToggleHideUngraded: (Boolean) -> Unit = {},
    onMarkTestsRead: (List<TestItem>) -> Unit = {}
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedTest by remember { mutableStateOf<TestItem?>(null) }
    var selectedCourseKey by remember { mutableStateOf<Pair<String, String>?>(null) }

    BackHandler(enabled = selectedCourseKey != null) {
        selectedCourseKey = null
    }

    val groupedBySemester = remember(tests, hideUngraded) {
        tests
            .filter { t ->
                if (hideUngraded) !t.grade.isNullOrBlank() || t.points != null || t.nodeId == "manual"
                else true
            }
            .groupBy { resolveTestTermId(it) to it.courseName.ifBlank { "Inny przedmiot" } }
            .mapValues { (_, list) ->
                list.sortedWith(
                    compareByDescending<TestItem> { it.dateYmd }
                        .thenByDescending { it.updatedAt }
                        .thenBy { it.title }
                )
            }
            .filter { (_, list) -> list.isNotEmpty() }
            .entries
            .groupBy { it.key.first }
            .entries
            .sortedByDescending { termSortKey(it.key) }
            .map { (termId, courseEntries) ->
                val sortedCourses = courseEntries
                    .map { it.key.second to it.value }
                    .sortedWith(
                        compareByDescending<Pair<String, List<TestItem>>> { (_, list) ->
                            list.maxOfOrNull { it.dateYmd } ?: ""
                        }.thenBy { it.first }
                    )
                termId to sortedCourses
            }
    }

    val allVisibleTests = remember(groupedBySemester) {
        groupedBySemester.flatMap { (_, courses) -> courses.flatMap { (_, list) -> list } }
    }

    val unreadVisibleTests = remember(allVisibleTests, unreadTestIds, showUnreadBadges) {
        if (!showUnreadBadges) emptyList()
        else allVisibleTests.filter { it.id in unreadTestIds }
    }

    val selectedCourseTests = remember(groupedBySemester, selectedCourseKey) {
        val key = selectedCourseKey ?: return@remember emptyList()
        groupedBySemester
            .firstOrNull { it.first == key.first }
            ?.second
            ?.firstOrNull { it.first == key.second }
            ?.second
            .orEmpty()
    }

    val unreadInSelectedCourse = remember(selectedCourseTests, unreadTestIds, showUnreadBadges) {
        if (!showUnreadBadges) emptyList()
        else selectedCourseTests.filter { it.id in unreadTestIds }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Dodaj sprawdzian")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val header = LocalAppHeaderColors.current
            Surface(color = header.background, contentColor = header.content, shadowElevation = 4.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedCourseKey != null) {
                        IconButton(
                            onClick = { selectedCourseKey = null },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Wróć do listy przedmiotów",
                                tint = header.content
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedCourseKey?.second ?: "Sprawdziany i punkty",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CloudOff, contentDescription = null, modifier = Modifier.size(13.dp), tint = header.accent)
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = selectedCourseKey?.let { "Semestr ${it.first}" }
                                    ?: formatSyncLabel("Kopia lokalna", syncInfo.lastTestsSync),
                                style = MaterialTheme.typography.labelSmall,
                                color = header.subContent
                            )
                        }
                    }
                }
            }

            // Compact toggle bar: hide ungraded tests & mark all read
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Ukryj bez ocen",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Switch(
                            checked = hideUngraded,
                            onCheckedChange = onToggleHideUngraded
                        )
                    }
                    val markTarget = if (selectedCourseKey != null) unreadInSelectedCourse else unreadVisibleTests
                    if (showUnreadBadges && markTarget.isNotEmpty()) {
                        TextButton(
                            onClick = { onMarkTestsRead(markTarget) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DoneAll,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Przeczytane (${markTarget.size})",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                if (selectedCourseKey != null) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 84.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "back_to_courses") {
                            TextButton(
                                onClick = { selectedCourseKey = null },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text("← Wróć do listy przedmiotów")
                            }
                        }
                        if (selectedCourseTests.isEmpty()) {
                            item(key = "empty_course") {
                                Text(
                                    text = "Brak wpisanych ocen i punktów dla tego przedmiotu (wyłącz „Ukryj bez ocen”, aby zobaczyć puste pozycje).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            items(selectedCourseTests, key = { it.id }) { test ->
                                val isUnread = showUnreadBadges && test.id in unreadTestIds
                                TestCard(
                                    test = test,
                                    isUnread = isUnread,
                                    onMarkRead = { onMarkTestsRead(listOf(test)) },
                                    onClick = {
                                        if (isUnread) {
                                            onMarkTestsRead(listOf(test))
                                        }
                                        selectedTest = test
                                    },
                                    onDelete = { onDeleteTest(test.id) }
                                )
                            }
                        }
                    }
                } else if (groupedBySemester.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (hideUngraded && tests.isNotEmpty()) {
                                    "Brak przedmiotów z wpisanymi ocenami lub punktami.\nWyłącz przełącznik „Ukryj bez ocen”, aby zobaczyć pozostałe pozycje (${tests.size})."
                                } else {
                                    "Brak przedmiotów z ocenami lub punktami.\nZsynchronizuj z USOS PRz w zakładce Ustawienia lub przeciągnij w dół."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF607D8B)
                            )
                            if (!lastSyncDiagnostic.isNullOrBlank()) {
                                Text(
                                    text = lastSyncDiagnostic,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 84.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        groupedBySemester.forEach { (termId, coursesInTerm) ->
                            item(key = "term_header_$termId") {
                                Text(
                                    text = if (termId == "Inny semestr") termId else "Semestr $termId",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PrzGold,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp, end = 4.dp)
                                )
                            }
                            items(
                                items = coursesInTerm,
                                key = { (courseName, _) -> "course_${termId}_$courseName" }
                            ) { (courseName, courseTests) ->
                                val gradedCount = courseTests.count { !it.grade.isNullOrBlank() || it.points != null }
                                val latestDate = courseTests.firstOrNull { it.dateYmd.isNotBlank() }?.dateYmd
                                val hasUnread = showUnreadBadges && courseTests.any { it.id in unreadTestIds }
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedCourseKey = termId to courseName },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (hasUnread) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.primary)
                                                    )
                                                }
                                                Text(
                                                    text = courseName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                            }
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = listOfNotNull(
                                                    "$gradedCount/${courseTests.size} ocenionych",
                                                    latestDate?.let { "Ost.: $it" }
                                                ).joinToString(" • "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Default.ChevronRight,
                                            contentDescription = "Zobacz oceny z przedmiotu",
                                            modifier = Modifier.size(20.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedTest?.let { test ->
        TestDetailsDialog(
            test = test,
            onDismiss = { selectedTest = null }
        )
    }

    if (showAddDialog) {
        AddTestDialog(
            onDismiss = { showAddDialog = false },
            onSave = { course, title, type, dateYmd, maxPts, desc ->
                onAddManualTest(course, title, type, dateYmd, maxPts, desc)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun TestCard(
    test: TestItem,
    isUnread: Boolean = false,
    onMarkRead: () -> Unit = {},
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isUnread) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                        Text(
                            text = test.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Text(
                        text = listOf(test.type, test.dateYmd).filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF546E7A)
                    )
                }
                if (isUnread) {
                    IconButton(
                        onClick = onMarkRead,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Oznacz jako przeczytane",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (!test.grade.isNullOrBlank()) {
                    Surface(
                        color = PrzTeal.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = test.grade,
                            color = PrzTeal,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                if (test.nodeId == "manual") {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Usuń", tint = Color(0xFFB0BEC5))
                    }
                }
            }

            if (test.points != null && test.maxPoints != null && test.maxPoints > 0) {
                Spacer(Modifier.height(6.dp))
                val ratio = (test.points / test.maxPoints).toFloat().coerceIn(0f, 1f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Wynik: ${test.points} / ${test.maxPoints} pkt",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${(ratio * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (test.points != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Zdobyte punkty: ${test.points}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            } else if (test.maxPoints != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Maks. punktów: ${test.maxPoints}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF607D8B)
                )
            }

            if (test.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = test.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF607D8B)
                )
            }
        }
    }
}

@Composable
private fun TestDetailsDialog(
    test: TestItem,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = test.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = listOf(test.courseName, test.type, test.dateYmd)
                        .filter { it.isNotBlank() }
                        .joinToString(" • "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = PrzTeal.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ocena ze sprawdzianu",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = test.grade?.takeIf { it.isNotBlank() } ?: "Brak oceny",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (!test.grade.isNullOrBlank()) PrzTeal else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (test.points != null || test.maxPoints != null) {
                    HorizontalDivider()
                    val ptsText = when {
                        test.points != null && test.maxPoints != null && test.maxPoints > 0 -> {
                            val pct = ((test.points / test.maxPoints) * 100).toInt()
                            "${test.points} / ${test.maxPoints} pkt ($pct%)"
                        }
                        test.points != null -> "${test.points} pkt"
                        else -> "Maks. ${test.maxPoints} pkt (brak wyniku)"
                    }
                    Text(
                        text = "Punkty: $ptsText",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (test.description.isNotBlank()) {
                    HorizontalDivider()
                    Text(
                        text = "Komentarz / opis",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = test.description,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Zamknij")
            }
        }
    )
}

@Composable
private fun AddTestDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Double?, String) -> Unit
) {
    var course by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("Kolokwium") }
    var dateYmd by remember { mutableStateOf(LocalDate.now().plusDays(7).toString()) }
    var maxPoints by remember { mutableStateOf("20") }
    var desc by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dodaj sprawdzian") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = course, onValueChange = { course = it }, label = { Text("Przedmiot") }, singleLine = true)
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Tytuł (np. Kolokwium 1)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = dateYmd, onValueChange = { dateYmd = it }, label = { Text("Data YYYY-MM-DD") }, modifier = Modifier.weight(1.2f), singleLine = true)
                    OutlinedTextField(value = maxPoints, onValueChange = { maxPoints = it }, label = { Text("Max pkt") }, modifier = Modifier.weight(0.8f), singleLine = true)
                }
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Uwagi / sala") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (course.isNotBlank() && title.isNotBlank()) {
                        onSave(
                            course.trim(),
                            title.trim(),
                            type,
                            dateYmd.trim(),
                            maxPoints.replace(",", ".").toDoubleOrNull(),
                            desc.trim()
                        )
                    }
                }
            ) { Text("Zapisz") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Anuluj") }
        }
    )
}

internal fun resolveTestTermId(test: TestItem): String {
    if (test.termId.isNotBlank()) return test.termId
    val d = test.dateYmd.trim()
    if (d.matches(Regex("""\d{4}/\d{2}[ZL].*"""))) return d
    val date = runCatching { LocalDate.parse(d.take(10)) }.getOrNull() ?: return "Inny semestr"
    val startYear = if (date.monthValue >= 10) date.year else date.year - 1
    val suffix = if (date.monthValue >= 10 || date.monthValue <= 2) "Z" else "L"
    val nextShort = ((startYear + 1) % 100).toString().padStart(2, '0')
    return "$startYear/$nextShort$suffix"
}
