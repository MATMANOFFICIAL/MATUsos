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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import pl.edu.prz.usos.data.model.CourseGroupItem
import pl.edu.prz.usos.data.model.GroupDetails
import pl.edu.prz.usos.data.model.SyncInfo
import pl.edu.prz.usos.data.model.termSortKey
import pl.edu.prz.usos.ui.theme.LocalAppHeaderColors
import pl.edu.prz.usos.ui.theme.PrzGold
import pl.edu.prz.usos.ui.theme.PrzTeal
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun GroupsScreen(
    groups: List<CourseGroupItem>,
    syncInfo: SyncInfo,
    groupDetails: GroupDetails? = null,
    isLoadingDetails: Boolean = false,
    onSelectGroup: (CourseGroupItem) -> Unit = {},
    onDismissDetails: () -> Unit = {}
) {
    val sortedTerms = remember(groups) {
        groups.map { it.termId }
            .filter { it.isNotBlank() }
            .distinct()
            .sortedByDescending { termSortKey(it) }
    }
    val terms = remember(sortedTerms) {
        listOf("Wszystkie") + sortedTerms
    }
    var selectedTerm by remember { mutableStateOf("Wszystkie") }
    var selectedGroup by remember { mutableStateOf<CourseGroupItem?>(null) }

    val groupedByTerm = remember(groups, selectedTerm) {
        val base = if (selectedTerm == "Wszystkie") groups else groups.filter { it.termId == selectedTerm }
        base.sortedWith(
            compareByDescending<CourseGroupItem> { termSortKey(it.termId) }
                .thenBy { it.courseName }
                .thenBy { it.classType }
        ).groupBy { it.termId.ifBlank { "Inny semestr" } }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val header = LocalAppHeaderColors.current
        Surface(color = header.background, contentColor = header.content, shadowElevation = 4.dp) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                Text(
                    text = "Grupy zajęciowe",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CloudOff, contentDescription = null, modifier = Modifier.size(13.dp), tint = header.accent)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = formatSyncLabel("Kopia lokalna", syncInfo.lastGroupsSync),
                        style = MaterialTheme.typography.labelSmall,
                        color = header.subContent
                    )
                }
            }
        }

        if (groups.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Brak zapisanych grup zajęciowych.\nZsynchronizuj z USOS PRz w zakładce Konto.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp)
                )
            }
            return
        }

        if (terms.size > 2) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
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
        } else {
            Spacer(Modifier.height(8.dp))
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            groupedByTerm.forEach { (termId, termGroups) ->
                item(key = "header_$termId") {
                    Text(
                        text = "Semestr $termId",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
                    )
                }
                items(termGroups, key = { it.id }) { group ->
                    GroupCard(
                        group = group,
                        onClick = {
                            selectedGroup = group
                            onSelectGroup(group)
                        }
                    )
                }
            }
        }
    }

    selectedGroup?.let { group ->
        GroupDetailsDialog(
            group = group,
            details = groupDetails,
            isLoading = isLoadingDetails,
            onDismiss = {
                selectedGroup = null
                onDismissDetails()
            }
        )
    }
}

@Composable
private fun GroupCard(
    group: CourseGroupItem,
    onClick: () -> Unit
) {
    val badgeColor = when {
        group.classType.contains("Wykład", ignoreCase = true) -> PrzGold
        group.classType.contains("Lab", ignoreCase = true) -> PrzTeal
        group.classType.contains("Projekt", ignoreCase = true) -> Color(0xFF9C6ADE)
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
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = group.courseName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = badgeColor.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (group.groupNumber.isNotBlank()) "Gr. ${group.groupNumber}" else group.classType,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = listOf(group.classType, group.termId).filter { it.isNotBlank() }.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (group.lecturers.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Person,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = group.lecturers,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupDetailsDialog(
    group: CourseGroupItem,
    details: GroupDetails?,
    isLoading: Boolean,
    onDismiss: () -> Unit
) {
    val lecturers = details?.lecturers?.takeIf { it.isNotEmpty() }
        ?: group.lecturers.split(",").map { it.trim() }.filter { it.isNotBlank() }
    val participants = details?.participants.orEmpty()
    val classes = details?.upcomingClasses.orEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = group.courseName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = listOf(
                        group.classType,
                        if (group.groupNumber.isNotBlank()) "Grupa ${group.groupNumber}" else "",
                        group.termId
                    ).filter { it.isNotBlank() }.joinToString(" • "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Pobieranie szczegółów z USOS...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Prowadzący
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text("Prowadzący", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                if (lecturers.isEmpty()) {
                    Text("Brak danych o prowadzących.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    lecturers.forEach { lec ->
                        Text("• $lec", style = MaterialTheme.typography.bodySmall)
                    }
                }

                HorizontalDivider()

                // Kiedy mają zajęcia
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text("Terminy zajęć (${classes.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                if (classes.isEmpty()) {
                    Text(
                        text = "Brak zaplanowanych terminów zajęć w USOS / lokalnym planie.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    classes.take(20).forEach { ev ->
                        val dayLabel = runCatching {
                            LocalDate.parse(ev.dateYmd).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale("pl"))
                        }.getOrDefault("")
                        val loc = listOf(ev.room, ev.building).filter { it.isNotBlank() }.joinToString(", ")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = buildString {
                                    if (dayLabel.isNotBlank()) append("$dayLabel ")
                                    append("${ev.dateYmd} • ${ev.startTime}–${ev.endTime}")
                                    if (loc.isNotBlank()) append(" ($loc)")
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    if (classes.size > 20) {
                        Text(
                            text = "...oraz ${classes.size - 20} kolejnych terminów",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider()

                // Uczestnicy
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text("Członkowie grupy (${participants.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                if (participants.isNotEmpty()) {
                    participants.forEachIndexed { idx, student ->
                        Text("${idx + 1}. $student", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (!isLoading) {
                    Text(
                        text = details?.note ?: "Brak listy uczestników.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!details?.description.isNullOrBlank()) {
                    HorizontalDivider()
                    Text("Opis grupy", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(details!!.description, style = MaterialTheme.typography.bodySmall)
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
