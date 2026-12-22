package pl.edu.prz.usos.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pl.edu.prz.usos.data.model.CourseGradeDistribution
import pl.edu.prz.usos.data.model.GradeItem
import pl.edu.prz.usos.data.model.SyncInfo
import pl.edu.prz.usos.ui.theme.LocalAppHeaderColors
import pl.edu.prz.usos.ui.theme.PrzBlue
import pl.edu.prz.usos.ui.theme.PrzGold
import pl.edu.prz.usos.ui.theme.PrzGoldLight
import pl.edu.prz.usos.ui.theme.PrzNavy
import pl.edu.prz.usos.ui.theme.PrzTeal
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GradesScreen(
    grades: List<GradeItem>,
    syncInfo: SyncInfo,
    gradeDistribution: CourseGradeDistribution? = null,
    isLoadingDistribution: Boolean = false,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onSelectGrade: (GradeItem) -> Unit = {},
    onDismissDistribution: () -> Unit = {},
    unreadGradeIds: Set<String> = emptySet(),
    showUnreadBadges: Boolean = true,
    onMarkGradesRead: (List<GradeItem>) -> Unit = {}
) {
    val terms = remember(grades) {
        listOf("Wszystkie") + grades.map { it.termName.ifBlank { it.termId } }.distinct()
    }
    var selectedTerm by remember { mutableStateOf("Wszystkie") }
    var selectedGradeForDialog by remember { mutableStateOf<GradeItem?>(null) }

    val filteredGrades = remember(grades, selectedTerm) {
        if (selectedTerm == "Wszystkie") grades
        else grades.filter { (it.termName.ifBlank { it.termId }) == selectedTerm }
    }

    val unreadInFiltered = remember(filteredGrades, unreadGradeIds, showUnreadBadges) {
        if (!showUnreadBadges) emptyList()
        else filteredGrades.filter { it.id in unreadGradeIds }
    }

    val numericGrades = remember(filteredGrades) {
        val courseOnly = filteredGrades.filter { it.classType == "Przedmiot" }
        val pool = if (courseOnly.any { parseNumericGrade(it.valueSymbol, it.valueDescription) != null }) {
            courseOnly
        } else {
            filteredGrades
        }
        pool.mapNotNull { g ->
            parseNumericGrade(g.valueSymbol, g.valueDescription)?.let { v -> v to g.ects }
        }
    }
    val average = remember(numericGrades) {
        if (numericGrades.isEmpty()) 0.0
        else {
            val weightedSum = numericGrades.sumOf { (v, ects) -> if (ects > 0.0) v * ects else 0.0 }
            val ectsSum = numericGrades.sumOf { (_, ects) -> if (ects > 0.0) ects else 0.0 }
            if (ectsSum > 0.0) weightedSum / ectsSum
            else numericGrades.map { it.first }.average()
        }
    }
    val totalEcts = remember(filteredGrades) {
        filteredGrades
            .filter { g -> isPassingGrade(g.valueSymbol, g.valueDescription) }
            .groupBy { "${it.termId}_${it.courseId}" }
            .values
            .sumOf { list -> list.maxOfOrNull { it.ects } ?: 0.0 }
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

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            if (grades.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Brak zapisanych ocen w kopii lokalnej.\nZsynchronizuj z USOS PRz w zakładce Ustawienia.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF607D8B),
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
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
                            val termHasUnread = showUnreadBadges && (
                                if (term == "Wszystkie") grades.any { it.id in unreadGradeIds }
                                else grades.any { (it.termName.ifBlank { it.termId }) == term && it.id in unreadGradeIds }
                            )
                            FilterChip(
                                selected = selectedTerm == term,
                                onClick = { selectedTerm = term },
                                label = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(term)
                                        if (termHasUnread) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }

                    if (showUnreadBadges && unreadInFiltered.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Nowe oceny: ${unreadInFiltered.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(
                                onClick = { onMarkGradesRead(unreadInFiltered) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DoneAll,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Oznacz jako przeczytane", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    } else {
                        Spacer(Modifier.height(6.dp))
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredGrades, key = { it.id }) { grade ->
                            val isUnread = showUnreadBadges && grade.id in unreadGradeIds
                            GradeCard(
                                grade = grade,
                                isUnread = isUnread,
                                onMarkRead = { onMarkGradesRead(listOf(grade)) },
                                onClick = {
                                    if (isUnread) {
                                        onMarkGradesRead(listOf(grade))
                                    }
                                    selectedGradeForDialog = grade
                                    onSelectGrade(grade)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    selectedGradeForDialog?.let { grade ->
        GradeDistributionDialog(
            grade = grade,
            distribution = gradeDistribution,
            isLoading = isLoadingDistribution,
            onDismiss = {
                selectedGradeForDialog = null
                onDismissDistribution()
            }
        )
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
private fun GradeCard(
    grade: GradeItem,
    isUnread: Boolean = false,
    onMarkRead: () -> Unit = {},
    onClick: () -> Unit
) {
    val gradeColor = when (grade.valueSymbol.uppercase()) {
        "5.0", "5,0" -> Color(0xFF4CAF50)
        "4.5", "4,5", "4.0", "4,0" -> MaterialTheme.colorScheme.primary
        "3.5", "3,5", "3.0", "3,0" -> Color(0xFFFF9800)
        "2.0", "2,0", "NZAL" -> Color(0xFFE53935)
        "ZAL" -> PrzTeal
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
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
                        text = grade.courseName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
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
                val footerParts = listOf(grade.comment, grade.dateModified)
                    .map { it.trim() }
                    .filter { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                if (footerParts.isNotEmpty()) {
                    Text(
                        text = footerParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF78909C)
                    )
                }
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

            Icon(
                imageVector = Icons.Default.BarChart,
                contentDescription = "Rozkład ocen",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GradeDistributionDialog(
    grade: GradeItem,
    distribution: CourseGradeDistribution?,
    isLoading: Boolean,
    onDismiss: () -> Unit
) {
    val bars = distribution?.bars.orEmpty()
    val maxPct = (bars.maxOfOrNull { it.percentage } ?: 100.0).coerceAtLeast(1.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(grade.courseName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                val meta = buildString {
                    append("Twoja ocena: ${grade.valueSymbol}")
                    if (grade.ects > 0) append(" • ${grade.ects.toInt()} ECTS")
                    if (grade.termName.isNotBlank()) append(" • ${grade.termName}")
                }
                Text(meta, style = MaterialTheme.typography.labelSmall, color = PrzGold)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Rozkład ocen z przedmiotu",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Pobieranie rozkładu ocen z USOS...", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (bars.isNotEmpty()) {
                    bars.forEach { bar ->
                        val isMyGrade = bar.symbol.replace(",", ".") == grade.valueSymbol.replace(",", ".")
                        val fraction = (bar.percentage / maxPct).toFloat().coerceIn(0.03f, 1f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = bar.symbol,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (isMyGrade) FontWeight.Bold else FontWeight.Medium,
                                color = if (isMyGrade) PrzGold else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.width(44.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(fraction)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isMyGrade) PrzGold else MaterialTheme.colorScheme.primary)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = String.format(Locale.US, "%.1f%%", bar.percentage),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isMyGrade) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.width(46.dp)
                            )
                        }
                    }
                } else {
                    Text(
                        text = distribution?.note ?: "Brak danych o rozkładzie ocen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

private val gradeNumberRegex = Regex("""\b([2345](?:[.,][05])?)\b""")

private fun parseNumericGrade(symbol: String, description: String = ""): Double? {
    val clean = symbol.trim().replace(",", ".")
    clean.toDoubleOrNull()?.let { return it }
    gradeNumberRegex.find(clean)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { return it }

    val lower = clean.lowercase()
    return when (lower) {
        "bdb", "5+", "5!" -> 5.0
        "db+", "+db", "4.5" -> 4.5
        "db" -> 4.0
        "dst+", "+dst", "3.5" -> 3.5
        "dst" -> 3.0
        "ndst", "nk" -> 2.0
        else -> {
            val descLower = description.lowercase()
            when {
                "bardzo dobry" in descLower -> 5.0
                "ponad dobry" in descLower || "dobry plus" in descLower -> 4.5
                "dobry" in descLower && "niedobry" !in descLower -> 4.0
                "dostateczny plus" in descLower -> 3.5
                "dostateczny" in descLower && "niedostateczny" !in descLower -> 3.0
                "niedostateczny" in descLower -> 2.0
                else -> null
            }
        }
    }
}

private fun isPassingGrade(symbol: String, description: String = ""): Boolean {
    val num = parseNumericGrade(symbol, description)
    if (num != null) return num >= 3.0
    val sym = symbol.trim().uppercase()
    return sym in setOf("ZAL", "ZAL.", "ZALICZONY", "ZALICZONE", "PASS", "P")
}
