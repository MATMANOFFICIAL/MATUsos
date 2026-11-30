package pl.edu.prz.usos.ui.screens

import android.content.Context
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.edu.prz.usos.data.remote.PeiClassItem
import pl.edu.prz.usos.data.remote.PeiGeneralTimetableParser
import pl.edu.prz.usos.data.remote.PeiGroupEntry
import pl.edu.prz.usos.data.remote.PeiParsedIndex
import pl.edu.prz.usos.ui.theme.PrzBlue
import pl.edu.prz.usos.ui.theme.PrzGold
import pl.edu.prz.usos.ui.theme.PrzGoldLight
import pl.edu.prz.usos.ui.theme.PrzNavy
import pl.edu.prz.usos.ui.theme.PrzTeal
import java.time.DayOfWeek
import java.time.LocalDate

@Composable
fun GeneralScheduleScreen(
    onImportToSchedule: (groupName: String, classes: List<PeiClassItem>, currentWeekType: String) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("pei_general_prefs", Context.MODE_PRIVATE) }
    val semesters = remember { PeiGeneralTimetableParser.availableSemesters() }
    val scope = rememberCoroutineScope()

    var selectedSemester by remember {
        val savedCode = prefs.getString("semester_code", semesters.first().code)
        mutableStateOf(semesters.firstOrNull { it.code == savedCode } ?: semesters.first())
    }
    var parsedIndex by remember { mutableStateOf<PeiParsedIndex?>(null) }
    var selectedGroup by remember { mutableStateOf<PeiGroupEntry?>(null) }
    var groupClasses by remember { mutableStateOf<List<PeiClassItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var selectedWeek by remember { mutableStateOf("A") }
    var currentWeekType by remember {
        mutableStateOf(prefs.getString("current_week_type", "A") ?: "A")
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

    fun loadSemester(forceRefresh: Boolean) {
        scope.launch {
            isLoading = true
            errorMsg = null
            try {
                val idx = PeiGeneralTimetableParser.fetchIndex(context, selectedSemester, forceRefresh)
                parsedIndex = idx
                val savedTableId = prefs.getString("table_id", "table_127")
                val group = idx.groups.firstOrNull { it.tableId == savedTableId }
                    ?: idx.groups.firstOrNull()
                selectedGroup = group
                groupClasses = if (group != null) {
                    withContext(Dispatchers.Default) {
                        PeiGeneralTimetableParser.parseGroupTable(idx.rawHtml, group.tableId)
                    }
                } else emptyList()
            } catch (e: Exception) {
                errorMsg = e.message ?: "Nie udało się pobrać planu ogólnego"
                parsedIndex = null
                groupClasses = emptyList()
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(selectedSemester) {
        prefs.edit().putString("semester_code", selectedSemester.code).apply()
        loadSemester(forceRefresh = false)
    }

    val dayClasses = remember(groupClasses, selectedDay, selectedWeek) {
        groupClasses.filter { it.dayIndex == selectedDay && it.weekType == selectedWeek }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = PrzNavy, contentColor = Color.White, shadowElevation = 4.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Plan ogólny WEiI PRz",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = parsedIndex?.title ?: selectedSemester.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFBBDEFB),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { loadSemester(forceRefresh = true) }, enabled = !isLoading) {
                    Icon(Icons.Default.Refresh, contentDescription = "Odśwież z pei.prz.edu.pl", tint = Color.White)
                }
            }
        }

        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PrzBlue)
        }

        // Semester selector
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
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

        // Group picker card
        OutlinedCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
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
                        text = selectedGroup?.let { "Grupa: ${it.groupName}" } ?: "Wybierz grupę...",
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
                Icon(Icons.Default.ArrowDropDown, contentDescription = "Zmień grupę", tint = MaterialTheme.colorScheme.primary)
            }
        }

        // Current week A/B + Import to local schedule
        if (selectedGroup != null && groupClasses.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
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

        // Week A/B + Day selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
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
                    text = "${errorMsg}\nSprawdź połączenie z internetem lub wybierz inny semestr.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFC62828)
                )
            }
        } else if (!isLoading && dayClasses.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Brak zajęć w tym dniu (Tydzień $selectedWeek).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF607D8B)
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(dayClasses) { item ->
                    PeiClassCard(item)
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
                prefs.edit().putString("table_id", group.tableId).apply()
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
private fun PeiClassCard(item: PeiClassItem) {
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
                        Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFF607D8B))
                        Spacer(Modifier.width(2.dp))
                        Text(item.room, style = MaterialTheme.typography.bodySmall, color = Color(0xFF455A64))
                    }
                }
                if (item.teacher.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFF78909C))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = item.teacher,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF607D8B),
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
        title = { Text("Wybierz grupę") },
        text = {
            Column(modifier = Modifier.height(420.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Szukaj (np. F3T-L12, Informatyka)") },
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
                            Text(group.groupName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = PrzNavy)
                            if (group.sectionTitle.isNotBlank()) {
                                Text(group.sectionTitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFF607D8B))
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
