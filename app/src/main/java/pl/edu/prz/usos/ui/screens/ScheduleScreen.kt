package pl.edu.prz.usos.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.edu.prz.usos.data.model.ScheduleEvent
import pl.edu.prz.usos.data.model.SyncInfo
import pl.edu.prz.usos.ui.theme.LocalAppHeaderColors
import pl.edu.prz.usos.ui.theme.PrzBlue
import pl.edu.prz.usos.ui.theme.PrzGold
import pl.edu.prz.usos.ui.theme.PrzGoldLight
import pl.edu.prz.usos.ui.theme.PrzNavy
import pl.edu.prz.usos.ui.theme.PrzTeal
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    selectedDate: LocalDate,
    allEvents: List<ScheduleEvent>,
    syncInfo: SyncInfo,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onSelectDate: (LocalDate) -> Unit,
    onShiftDate: (Long) -> Unit,
    onAddManualClass: (
        dateYmd: String,
        startTime: String,
        endTime: String,
        courseName: String,
        classType: String,
        room: String,
        building: String,
        lecturer: String
    ) -> Unit,
    onDeleteEvent: (String) -> Unit,
    onOpenGroup: (ScheduleEvent) -> Unit = {},
    onOpenLecturer: (String) -> Unit = {}
) {
    var showAddDialog by remember { mutableStateOf(false) }

    val selectedYmd = selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
    val dayEvents = remember(allEvents, selectedYmd) {
        allEvents.filter { it.dateYmd == selectedYmd }.sortedBy { it.startTime }
    }
    val weekStart = remember(selectedDate) {
        selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    var selectedEventForDetails by remember { mutableStateOf<ScheduleEvent?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Dodaj zajęcia")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val header = LocalAppHeaderColors.current
            Surface(
                color = header.background,
                contentColor = header.content,
                shadowElevation = 4.dp
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Plan zajęć PRz",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.CloudOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = header.accent
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = formatSyncLabel("Kopia lokalna", syncInfo.lastScheduleSync),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = header.subContent
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onShiftDate(-7) }) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "Poprzedni tydzień", tint = header.content)
                            }
                            IconButton(onClick = { onSelectDate(LocalDate.now()) }) {
                                Icon(Icons.Default.Today, contentDescription = "Dziś", tint = header.content)
                            }
                            IconButton(onClick = { showDatePicker = true }) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = "Wybierz dzień z kalendarza", tint = header.content)
                            }
                            IconButton(onClick = { onShiftDate(7) }) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "Następny tydzień", tint = header.content)
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // 7-day strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val dayNames = listOf("Pn", "Wt", "Śr", "Cz", "Pt", "Sb", "Nd")
                        for (i in 0..6) {
                            val d = weekStart.plusDays(i.toLong())
                            val isSelected = d == selectedDate
                            val isToday = d == LocalDate.now()
                            val dYmd = d.format(DateTimeFormatter.ISO_LOCAL_DATE)
                            val hasEvents = allEvents.any { it.dateYmd == dYmd }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        when {
                                            isSelected -> PrzGoldLight
                                            isToday -> Color(0x33F0D070)
                                            else -> Color.Transparent
                                        }
                                    )
                                    .clickable { onSelectDate(d) }
                                    .padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = dayNames[i],
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) PrzNavy else Color(0xFFC5D2E8)
                                )
                                Text(
                                    text = d.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) PrzNavy else Color.White
                                )
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (hasEvents) {
                                                if (isSelected) PrzNavy else PrzGoldLight
                                            } else Color.Transparent
                                        )
                                )
                            }
                        }
                    }
                }
            }

            // Day header
            val headerFormatter = remember { DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale("pl", "PL")) }
            Text(
                text = selectedDate.format(headerFormatter).replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                if (dayEvents.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Brak zajęć w tym dniu",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFF546E7A)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Dane pochodzą z lokalnej kopii offline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF78909C)
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 84.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(dayEvents, key = { it.id }) { event ->
                            ScheduleEventCard(
                                event = event,
                                onClick = { selectedEventForDetails = event },
                                onDelete = { onDeleteEvent(event.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddScheduleDialog(
            defaultDateYmd = selectedYmd,
            onDismiss = { showAddDialog = false },
            onSave = { start, end, name, type, room, building, lecturer ->
                onAddManualClass(selectedYmd, start, end, name, type, room, building, lecturer)
                showAddDialog = false
            }
        )
    }

    selectedEventForDetails?.let { ev ->
        ScheduleEventDetailDialog(
            event = ev,
            onOpenGroup = {
                selectedEventForDetails = null
                onOpenGroup(ev)
            },
            onOpenLecturer = onOpenLecturer,
            onDismiss = { selectedEventForDetails = null }
        )
    }

    if (showDatePicker) {
        val initMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val millis = datePickerState.selectedDateMillis
                        if (millis != null) {
                            onSelectDate(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                        }
                        showDatePicker = false
                    }
                ) { Text("Wybierz") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Anuluj") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun ScheduleEventDetailDialog(
    event: ScheduleEvent,
    onOpenGroup: () -> Unit,
    onOpenLecturer: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val lecturers = remember(event.lecturer) {
        event.lecturer.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(event.courseName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${event.classType} • ${event.dateYmd} • ${event.startTime}–${event.endTime}", style = MaterialTheme.typography.bodyMedium, color = PrzGold, fontWeight = FontWeight.SemiBold)
                if (event.room.isNotBlank()) {
                    Text("Sala: ${event.room}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                if (event.building.isNotBlank()) {
                    Text("Budynek: ${event.building}", style = MaterialTheme.typography.bodySmall)
                }
                if (event.groupNumber.isNotBlank() || event.courseId.isNotBlank()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenGroup),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (event.groupNumber.isNotBlank()) "Grupa ${event.groupNumber} — zobacz szczegóły" else "Zobacz grupę zajęciową",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (lecturers.isNotEmpty()) {
                    Text("Prowadzący:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    lecturers.forEach { lec ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenLecturer(lec) },
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = lec,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Zamknij") }
        }
    )
}

@Composable
private fun ScheduleEventCard(
    event: ScheduleEvent,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val isOngoing = event.isOngoingNow()
    val badgeColor = when {
        event.classType.contains("Wykład", ignoreCase = true) -> PrzGold
        event.classType.contains("Lab", ignoreCase = true) -> PrzTeal
        event.classType.contains("Projekt", ignoreCase = true) -> Color(0xFF9C6ADE)
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        border = if (isOngoing) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (isOngoing) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isOngoing) 3.dp else 1.dp),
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
                Text(
                    text = event.startTime,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = event.endTime,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = event.courseName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isOngoing) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "TERAZ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = badgeColor.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = event.classType,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (event.room.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "Sala ${event.room}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (event.building.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Default.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.padding(top = 2.dp).size(14.dp),
                            tint = Color(0xFF607D8B)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = event.building,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF455A64)
                        )
                    }
                }
                if (event.lecturer.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = Color(0xFF78909C)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = event.lecturer,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF607D8B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (event.source == "manual") {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Usuń", tint = Color(0xFFB0BEC5))
                }
            }
        }
    }
}

@Composable
private fun AddScheduleDialog(
    defaultDateYmd: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("Wykład") }
    var start by remember { mutableStateOf("08:00") }
    var end by remember { mutableStateOf("09:30") }
    var room by remember { mutableStateOf("") }
    var building by remember { mutableStateOf("") }
    var lecturer by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dodaj zajęcia ($defaultDateYmd)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Przedmiot") }, singleLine = true)
                OutlinedTextField(value = type, onValueChange = { type = it }, label = { Text("Typ (Wykład / Lab / Ćw)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = start, onValueChange = { start = it }, label = { Text("Od") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = end, onValueChange = { end = it }, label = { Text("Do") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = building, onValueChange = { building = it }, label = { Text("Budynek") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = room, onValueChange = { room = it }, label = { Text("Sala") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(value = lecturer, onValueChange = { lecturer = it }, label = { Text("Prowadzący") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(start, end, name.trim(), type.trim(), room.trim(), building.trim(), lecturer.trim())
                    }
                }
            ) { Text("Zapisz") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Anuluj") }
        }
    )
}

fun formatSyncLabel(prefix: String, timestamp: Long): String {
    if (timestamp <= 0L) return "$prefix • brak synchronizacji"
    val fmt = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
    return "$prefix • ${fmt.format(Date(timestamp))}"
}
