package pl.edu.prz.usos.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import pl.edu.prz.usos.data.model.GradeItem
import pl.edu.prz.usos.data.model.SyncInfo
import pl.edu.prz.usos.ui.theme.LocalAppHeaderColors
import pl.edu.prz.usos.ui.theme.PrzBlue
import pl.edu.prz.usos.ui.theme.PrzGoldLight
import pl.edu.prz.usos.ui.theme.PrzNavy
import pl.edu.prz.usos.ui.theme.PrzTeal
import java.util.Locale

@Composable
fun GradesScreen(
    grades: List<GradeItem>,
    syncInfo: SyncInfo
) {
    val terms = remember(grades) {
        listOf("Wszystkie") + grades.map { it.termName.ifBlank { it.termId } }.distinct()
    }
    var selectedTerm by remember { mutableStateOf("Wszystkie") }

    val filteredGrades = remember(grades, selectedTerm) {
        if (selectedTerm == "Wszystkie") grades
        else grades.filter { (it.termName.ifBlank { it.termId }) == selectedTerm }
    }

    val numericGrades = remember(filteredGrades) {
        filteredGrades.mapNotNull { it.valueSymbol.replace(",", ".").toDoubleOrNull() }
    }
    val average = if (numericGrades.isNotEmpty()) numericGrades.average() else 0.0
    val totalEcts = remember(filteredGrades) {
        filteredGrades.sumOf { it.ects }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val header = LocalAppHeaderColors.current
        Surface(color = header.background, contentColor = header.content, shadowElevation = 4.dp) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                Text(
                    text = "Oceny PRz",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CloudOff, contentDescription = null, modifier = Modifier.size(13.dp), tint = header.accent)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = formatSyncLabel("Kopia lokalna", syncInfo.lastGradesSync),
                        style = MaterialTheme.typography.labelSmall,
                        color = header.subContent
                    )
                }
            }
        }

        if (grades.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Brak zapisanych ocen w kopii lokalnej.\nZsynchronizuj z USOS PRz w zakładce Konto.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF607D8B),
                    modifier = Modifier.padding(24.dp)
                )
            }
            return
        }

        // Summary card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                SummaryStat("Średnia", if (numericGrades.isEmpty()) "—" else String.format(Locale.US, "%.2f", average))
                SummaryStat("Liczba ocen", filteredGrades.size.toString())
                SummaryStat("ECTS", if (totalEcts > 0) String.format(Locale.US, "%.0f", totalEcts) else "—")
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(terms) { term ->
                FilterChip(
                    selected = selectedTerm == term,
                    onClick = { selectedTerm = term },
                    label = { Text(term) }
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredGrades, key = { it.id }) { grade ->
                GradeCard(grade)
            }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GradeCard(grade: GradeItem) {
    val gradeColor = when (grade.valueSymbol.uppercase()) {
        "5.0", "5,0" -> Color(0xFF4CAF50)
        "4.5", "4,5", "4.0", "4,0" -> MaterialTheme.colorScheme.primary
        "3.5", "3,5", "3.0", "3,0" -> Color(0xFFFF9800)
        "2.0", "2,0", "NZAL" -> Color(0xFFE53935)
        "ZAL" -> PrzTeal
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
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(gradeColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = grade.valueSymbol,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = gradeColor
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = grade.courseName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                val subtitle = buildString {
                    append(grade.classType)
                    if (grade.termName.isNotBlank()) append(" • ${grade.termName}")
                    if (grade.ects > 0) append(" • ${grade.ects.toInt()} ECTS")
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF546E7A)
                )
                if (grade.comment.isNotBlank() || grade.dateModified.isNotBlank()) {
                    Text(
                        text = listOf(grade.comment, grade.dateModified).filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF78909C)
                    )
                }
            }
        }
    }
}
