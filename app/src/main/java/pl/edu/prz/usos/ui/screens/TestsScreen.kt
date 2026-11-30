package pl.edu.prz.usos.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import pl.edu.prz.usos.ui.theme.PrzBlue
import pl.edu.prz.usos.ui.theme.PrzGoldLight
import pl.edu.prz.usos.ui.theme.PrzNavy
import pl.edu.prz.usos.ui.theme.PrzTeal
import java.time.LocalDate

@Composable
fun TestsScreen(
    tests: List<TestItem>,
    syncInfo: SyncInfo,
    onAddManualTest: (
        courseName: String,
        title: String,
        type: String,
        dateYmd: String,
        maxPoints: Double?,
        description: String
    ) -> Unit,
    onToggleCompleted: (TestItem) -> Unit,
    onDeleteTest: (String) -> Unit
) {
    var filter by remember { mutableStateOf("Wszystkie") }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(tests, filter) {
        when (filter) {
            "Nadchodzące" -> tests.filter { !it.isCompleted }
            "Zaliczone" -> tests.filter { it.isCompleted }
            else -> tests
        }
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

            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Wszystkie", "Nadchodzące", "Zaliczone").forEach { tab ->
                    FilterChip(
                        selected = filter == tab,
                        onClick = { filter = tab },
                        label = { Text(tab) }
                    )
                }
            }

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Brak sprawdzianów w tej kategorii.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF607D8B)
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { test ->
                        TestCard(
                            test = test,
                            onToggle = { onToggleCompleted(test) },
                            onDelete = { onDeleteTest(test.id) }
                        )
                    }
                }
            }
        }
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
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = test.isCompleted, onCheckedChange = { onToggle() })
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = test.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${test.courseName} • ${test.dateYmd}",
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
            } else if (test.maxPoints != null) {
                Text(
                    text = "Maks. punktów: ${test.maxPoints}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF607D8B),
                    modifier = Modifier.padding(start = 12.dp)
                )
            }

            if (test.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = test.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF607D8B),
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
        }
    }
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
