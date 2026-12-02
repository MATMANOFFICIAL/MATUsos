package pl.edu.prz.usos.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pl.edu.prz.usos.data.model.SyncInfo
import pl.edu.prz.usos.data.model.TestItem
import pl.edu.prz.usos.ui.theme.LocalAppHeaderColors
import pl.edu.prz.usos.ui.theme.PrzTeal
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestsScreen(
    tests: List<TestItem>,
    syncInfo: SyncInfo,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onAddManualTest: (
        courseName: String,
        title: String,
        type: String,
        dateYmd: String,
        maxPoints: Double?,
        description: String
    ) -> Unit,
    onDeleteTest: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedTest by remember { mutableStateOf<TestItem?>(null) }

    val groupedByCourse = remember(tests) {
        tests
            .sortedWith(compareBy<TestItem> { it.courseName }.thenBy { it.dateYmd }.thenBy { it.title })
            .groupBy { it.courseName.ifBlank { "Inny przedmiot" } }
    }

    Scaffold(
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
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Text(
                        text = "Sprawdziany i punkty",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CloudOff, contentDescription = null, modifier = Modifier.size(13.dp), tint = header.accent)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = formatSyncLabel("Kopia lokalna", syncInfo.lastTestsSync),
                            style = MaterialTheme.typography.labelSmall,
                            color = header.subContent
                        )
                    }
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                if (groupedByCourse.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Brak zapisanych sprawdzianów.\nZsynchronizuj z USOS PRz w zakładce Ustawienia.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF607D8B),
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 84.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        groupedByCourse.forEach { (courseName, courseTests) ->
                            item(key = "course_header_$courseName") {
                                val gradedCount = courseTests.count { !it.grade.isNullOrBlank() || it.points != null }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = courseName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "$gradedCount/${courseTests.size} ocenionych",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            items(courseTests, key = { it.id }) { test ->
                                TestCard(
                                    test = test,
                                    onClick = { selectedTest = test },
                                    onDelete = { onDeleteTest(test.id) }
                                )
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
                    Text(
                        text = test.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = listOf(test.type, test.dateYmd).filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF546E7A)
                    )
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
