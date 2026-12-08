package pl.edu.prz.usos.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pl.edu.prz.usos.data.model.BuildingDetails
import pl.edu.prz.usos.data.model.BuildingSummary
import pl.edu.prz.usos.data.model.RoomDetails
import pl.edu.prz.usos.data.remote.AuthPreferences
import pl.edu.prz.usos.data.remote.UsosApiClient
import pl.edu.prz.usos.ui.theme.LocalAppHeaderColors
import pl.edu.prz.usos.ui.theme.PrzGold
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private data class IndexedRoom(
    val buildingId: String,
    val buildingName: String,
    val roomId: String,
    val roomNumber: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuildingsAndRoomsScreen(
    authPrefs: AuthPreferences,
    initialBuilding: BuildingSummary? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apiClient = remember { UsosApiClient(authPrefs) }

    var isLoading by remember { mutableStateOf(false) }
    var isIndexingRooms by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var buildings by remember { mutableStateOf<List<BuildingSummary>>(emptyList()) }
    var indexedRooms by remember { mutableStateOf<List<IndexedRoom>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }

    var selectedBuilding by remember { mutableStateOf<BuildingDetails?>(null) }
    var selectedRoom by remember { mutableStateOf<RoomDetails?>(null) }
    var selectedRoomDate by remember { mutableStateOf<LocalDate?>(null) }
    var isLoadingRoomDate by remember { mutableStateOf(false) }
    var showRoomDatePicker by remember { mutableStateOf(false) }
    var roomFilter by remember { mutableStateOf("") }

    fun handleBack() {
        when {
            selectedRoom != null -> {
                selectedRoom = null
                selectedRoomDate = null
            }
            selectedBuilding != null -> {
                selectedBuilding = null
                roomFilter = ""
            }
            else -> onBack()
        }
    }

    BackHandler(onBack = ::handleBack)

    suspend fun indexRoomsForAllBuildings(list: List<BuildingSummary>, forceRefresh: Boolean = false) {
        val cacheFile = File(context.filesDir, "rooms_index_cache_v3.json")
        if (!forceRefresh && cacheFile.exists()) {
            val cached = withContext(Dispatchers.IO) {
                runCatching {
                    val arr = JSONArray(cacheFile.readText())
                    buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            add(
                                IndexedRoom(
                                    buildingId = o.optString("buildingId", ""),
                                    buildingName = o.optString("buildingName", ""),
                                    roomId = o.optString("roomId", ""),
                                    roomNumber = o.optString("roomNumber", "")
                                )
                            )
                        }
                    }
                }.getOrDefault(emptyList())
            }
            if (cached.isNotEmpty()) {
                indexedRooms = cached
                return
            }
        }

        isIndexingRooms = true
        try {
            val allRooms = mutableListOf<IndexedRoom>()
            for (chunk in list.chunked(6)) {
                val chunkResults = coroutineScope {
                    chunk.map { b ->
                        async {
                            val rooms = runCatching {
                                apiClient.fetchRoomsForBuilding(b.id, b.profileUrl)
                            }.getOrDefault(emptyList())
                            rooms.map { r ->
                                IndexedRoom(
                                    buildingId = b.id,
                                    buildingName = b.name,
                                    roomId = r.id,
                                    roomNumber = r.number
                                )
                            }
                        }
                    }.awaitAll()
                }
                chunkResults.forEach { allRooms.addAll(it) }
            }
            if (allRooms.isNotEmpty()) {
                indexedRooms = allRooms
                withContext(Dispatchers.IO) {
                    val arr = JSONArray()
                    for (r in allRooms) {
                        arr.put(
                            JSONObject().apply {
                                put("buildingId", r.buildingId)
                                put("buildingName", r.buildingName)
                                put("roomId", r.roomId)
                                put("roomNumber", r.roomNumber)
                            }
                        )
                    }
                    cacheFile.writeText(arr.toString())
                }
            }
        } finally {
            isIndexingRooms = false
        }
    }

    fun loadBuildings(forceRefresh: Boolean = false) {
        scope.launch {
            isLoading = true
            errorMessage = null
            val cacheFile = File(context.filesDir, "tile_cache_buildings.txt")
            try {
                val raw = if (!forceRefresh && cacheFile.exists()) {
                    withContext(Dispatchers.IO) { cacheFile.readText() }
                } else {
                    runCatching {
                        apiClient.fetchModuleJson("services/geo/building_index", mapOf("fields" to "id|name|profile_url"))
                    }.getOrElse {
                        apiClient.fetchModuleJson("services/geo/building_index", mapOf("fields" to "id|name"))
                    }.also {
                        withContext(Dispatchers.IO) { cacheFile.writeText(it) }
                    }
                }
                val parsed = parseBuildingSummariesList(raw)
                buildings = parsed
                isLoading = false
                if (parsed.isNotEmpty()) {
                    indexRoomsForAllBuildings(parsed, forceRefresh = forceRefresh)
                }
            } catch (e: Exception) {
                errorMessage = "Nie udało się pobrać listy budynków (${e.message ?: "błąd sieci"})."
                isLoading = false
            }
        }
    }

    fun openBuilding(summary: BuildingSummary) {
        scope.launch {
            isLoading = true
            errorMessage = null
            roomFilter = ""
            try {
                selectedBuilding = apiClient.fetchBuildingDetails(summary.id, summary.name)
            } catch (e: Exception) {
                selectedBuilding = BuildingDetails(id = summary.id, name = summary.name)
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(initialBuilding) {
        if (initialBuilding != null) {
            openBuilding(initialBuilding)
        }
    }

    fun openRoom(roomId: String, fallbackNumber: String, buildingName: String?) {
        scope.launch {
            isLoading = true
            errorMessage = null
            selectedRoomDate = null
            try {
                selectedRoom = apiClient.fetchRoomDetails(roomId, fallbackNumber, buildingName)
            } catch (e: Exception) {
                selectedRoom = RoomDetails(
                    id = roomId,
                    number = fallbackNumber,
                    buildingName = buildingName,
                    webUrl = "https://usos.prz.edu.pl/kontroler.php?_action=katalog2/jednostki/pokazSale&sala_id=$roomId",
                    scheduleNote = "Nie udało się pobrać danych sali (${e.message ?: "błąd sieci"})."
                )
            } finally {
                isLoading = false
            }
        }
    }

    fun loadRoomScheduleForDate(date: LocalDate) {
        val currentRoom = selectedRoom ?: return
        selectedRoomDate = date
        scope.launch {
            isLoadingRoomDate = true
            try {
                val (entries, note) = apiClient.fetchRoomScheduleForDate(currentRoom.id, date)
                selectedRoom = currentRoom.copy(schedule = entries, scheduleNote = note)
            } finally {
                isLoadingRoomDate = false
            }
        }
    }

    LaunchedEffect(Unit) {
        loadBuildings(forceRefresh = false)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val header = LocalAppHeaderColors.current
        Surface(color = header.background, contentColor = header.content, shadowElevation = 4.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = ::handleBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            selectedRoom != null -> "Sala ${selectedRoom!!.number}"
                            selectedBuilding != null -> selectedBuilding!!.name
                            else -> "Budynki i sale PRz"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = when {
                            selectedRoom != null -> listOfNotNull(selectedRoom!!.buildingName, selectedRoom!!.typeLabel).joinToString(" • ").ifBlank { "Szczegóły i plan sali" }
                            selectedBuilding != null -> listOfNotNull(selectedBuilding!!.campusName, selectedBuilding!!.postalAddress).joinToString(" • ").ifBlank { "${selectedBuilding!!.rooms.size} sal" }
                            else -> "${buildings.size} budynków • ${indexedRooms.size} sal"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = header.subContent,
                        maxLines = 1
                    )
                }
                if (selectedRoom == null && selectedBuilding == null) {
                    IconButton(onClick = { loadBuildings(forceRefresh = true) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Odśwież")
                    }
                }
            }
        }

        if (isIndexingRooms && selectedBuilding == null && selectedRoom == null) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }

        if (selectedRoom != null) {
            val room = selectedRoom!!
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                        Text("Sala ${room.number}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        val meta = listOfNotNull(room.buildingName, room.typeLabel).joinToString(" • ")
                        if (meta.isNotBlank()) {
                            Text(meta, style = MaterialTheme.typography.bodySmall, color = PrzGold)
                        }
                        Spacer(Modifier.height(4.dp))
                        TextButton(
                            onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(room.webUrl))) }
                            },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("Otwórz stronę sali w USOSweb ↗")
                        }

                        if (room.attributes.isNotEmpty()) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Text("Informacje i wyposażenie", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            for ((label, value) in room.attributes) {
                                Text("$label: $value", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(4.dp))
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (selectedRoomDate != null) {
                            "Plan sali na ${selectedRoomDate!!.format(DateTimeFormatter.ISO_LOCAL_DATE)}"
                        } else {
                            "Plan zajęć sali (najbliższe 7 dni)"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showRoomDatePicker = true }) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Wybierz dzień")
                    }
                }

                if (isLoadingRoomDate) {
                    Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                } else if (room.schedule.isNotEmpty()) {
                    for (entry in room.schedule) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "${entry.dateYmd} • ${entry.startTime}–${entry.endTime}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PrzGold,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = entry.courseName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                val sub = listOfNotNull(
                                    entry.classType.takeIf { it.isNotBlank() },
                                    entry.groupNumber.takeIf { it.isNotBlank() }?.let { "gr. $it" }
                                ).joinToString(" • ")
                                if (sub.isNotBlank()) {
                                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = room.scheduleNote ?: if (selectedRoomDate != null) {
                                "Brak zaplanowanych zajęć w tej sali w dniu ${selectedRoomDate!!.format(DateTimeFormatter.ISO_LOCAL_DATE)}."
                            } else {
                                "Brak zaplanowanych zajęć w tej sali w najbliższych 7 dniach."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }

            if (showRoomDatePicker) {
                val initMillis = (selectedRoomDate ?: LocalDate.now())
                    .atStartOfDay(ZoneOffset.UTC)
                    .toInstant()
                    .toEpochMilli()
                val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initMillis)
                DatePickerDialog(
                    onDismissRequest = { showRoomDatePicker = false },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val millis = datePickerState.selectedDateMillis
                                if (millis != null) {
                                    val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                                    loadRoomScheduleForDate(picked)
                                }
                                showRoomDatePicker = false
                            }
                        ) { Text("Wybierz") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showRoomDatePicker = false }) { Text("Anuluj") }
                    }
                ) {
                    DatePicker(state = datePickerState)
                }
            }
        } else if (selectedBuilding != null) {
            val building = selectedBuilding!!
            val filteredRooms = remember(building.rooms, roomFilter) {
                if (roomFilter.isBlank()) building.rooms
                else building.rooms.filter { matchesRoomQuery(it.number, "", roomFilter) }
            }
            Column(modifier = Modifier.fillMaxSize()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        val addr = listOfNotNull(building.campusName, building.postalAddress).joinToString(" • ")
                        if (addr.isNotBlank()) {
                            Text(addr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (building.lat != null && building.lon != null) {
                                TextButton(
                                    onClick = {
                                        val geoUri = Uri.parse("geo:${building.lat},${building.lon}?q=${building.lat},${building.lon}(${Uri.encode(building.name)})")
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, geoUri)) }
                                    },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("Mapa GPS ↗")
                                }
                            }
                            building.profileUrl?.let { url ->
                                TextButton(
                                    onClick = {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                    },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("USOSweb ↗")
                                }
                            }
                        }
                        OutlinedTextField(
                            value = roomFilter,
                            onValueChange = { roomFilter = it },
                            label = { Text("Szukaj sali w budynku (np. B.210)...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (roomFilter.isNotEmpty()) {
                                    IconButton(onClick = { roomFilter = "" }) {
                                        Icon(Icons.Default.Clear, contentDescription = "Wyczyść")
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (filteredRooms.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (building.rooms.isEmpty()) "Brak listy sal przypisanych do tego budynku." else "Brak sal pasujących do filtra.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 84.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredRooms, key = { it.id }) { rm ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openRoom(rm.id, rm.number, building.name) },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.MeetingRoom, contentDescription = null, tint = PrzGold)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Sala ${rm.number}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("Plan zajęć i wyposażenie", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val q = searchQuery.trim()
            val matchingRooms = remember(indexedRooms, q) {
                if (q.isBlank()) emptyList()
                else {
                    val qNorm = foldPolish(q)
                    val qCompact = compactSearch(q)
                    indexedRooms
                        .filter { matchesRoomQuery(it.roomNumber, it.buildingName, q) }
                        .sortedWith(
                            compareByDescending<IndexedRoom> { compactSearch(it.roomNumber) == qCompact }
                                .thenByDescending { foldPolish(it.roomNumber) == qNorm }
                                .thenByDescending { compactSearch(it.roomNumber).startsWith(qCompact) }
                                .thenByDescending { foldPolish(it.roomNumber).contains(qNorm) }
                                .thenBy { it.roomNumber.lowercase() }
                        )
                        .take(60)
                }
            }
            val matchingBuildings = remember(buildings, q) {
                if (q.isBlank()) buildings
                else buildings.filter { matchesRoomQuery(it.id, it.name, q) }
            }
            val roomCountsByBuilding = remember(indexedRooms) {
                indexedRooms.groupingBy { it.buildingId }.eachCount()
            }

            Column(modifier = Modifier.fillMaxSize()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Szukaj sali lub budynku (np. B.210, WEiI)...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Wyczyść")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )

                PullToRefreshBox(
                    isRefreshing = isLoading || isIndexingRooms,
                    onRefresh = { loadBuildings(forceRefresh = true) },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    if (errorMessage != null && buildings.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(errorMessage!!, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(24.dp))
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 84.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                        if (q.isNotBlank() && matchingRooms.isEmpty() && isIndexingRooms) {
                            item(key = "indexing_rooms_notice") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Text(
                                        text = "Trwa pobieranie listy sal ze wszystkich budynków… Wyniki wyszukiwania pojawią się za chwilę.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (q.isNotBlank() && matchingRooms.isNotEmpty()) {
                            item(key = "rooms_header") {
                                Text(
                                    text = "Pasujące sale (${matchingRooms.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                            items(matchingRooms, key = { "room_${it.buildingId}_${it.roomId}" }) { rm ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { openRoom(rm.roomId, rm.roomNumber, rm.buildingName) },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.MeetingRoom, contentDescription = null, tint = PrzGold)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Sala ${rm.roomNumber}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(rm.buildingName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }

                        if (matchingBuildings.isNotEmpty()) {
                            if (q.isNotBlank()) {
                                item(key = "buildings_header") {
                                    Text(
                                        text = "Budynki (${matchingBuildings.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                                    )
                                }
                            }
                            items(matchingBuildings, key = { "bld_${it.id}" }) { b ->
                                val count = roomCountsByBuilding[b.id]
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { openBuilding(b) },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Apartment, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(b.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            val sub = buildString {
                                                append("Kod: ${b.id}")
                                                if (count != null && count > 0) append(" • $count sal")
                                            }
                                            Text(sub, style = MaterialTheme.typography.labelSmall, color = PrzGold)
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        } else if (q.isNotBlank() && matchingRooms.isEmpty() && !isIndexingRooms) {
                            item(key = "no_results") {
                                Text(
                                    text = "Brak sal i budynków pasujących do „$q”.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(24.dp)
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

private fun foldPolish(text: String): String = buildString(text.length) {
    for (ch in text.lowercase()) {
        append(
            when (ch) {
                'ą' -> 'a'
                'ć' -> 'c'
                'ę' -> 'e'
                'ł' -> 'l'
                'ń' -> 'n'
                'ó' -> 'o'
                'ś' -> 's'
                'ź', 'ż' -> 'z'
                else -> ch
            }
        )
    }
}

private fun compactSearch(text: String): String =
    foldPolish(text).replace(Regex("""[\s.\-_/]+"""), "")

private fun matchesRoomQuery(primary: String, secondary: String, query: String): Boolean {
    val q = query.trim()
    if (q.isBlank()) return true
    val combinedFolded = "${foldPolish(primary)} ${foldPolish(secondary)}"
    val combinedCompact = "${compactSearch(primary)} ${compactSearch(secondary)}"
    val qCompact = compactSearch(q)
    if (qCompact.isNotBlank() && combinedCompact.contains(qCompact)) return true
    val tokens = foldPolish(q).split(Regex("""\s+""")).filter { it.isNotBlank() }
    return tokens.isNotEmpty() && tokens.all { tok ->
        combinedFolded.contains(tok) || combinedCompact.contains(compactSearch(tok))
    }
}

private fun parseBuildingSummariesList(raw: String): List<BuildingSummary> {
    return try {
        val arr = JSONArray(raw.trim())
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                val nameObj = obj.optJSONObject("name")
                val name = nameObj?.optString("pl", "")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: nameObj?.optString("en", "")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: obj.optString("name", "").takeIf { it.isNotBlank() && it != "null" }
                    ?: id
                val profileUrl = obj.optString("profile_url", "").trim().takeIf { it.isNotBlank() && it != "null" }
                if (id.isNotBlank() || name.isNotBlank()) {
                    add(BuildingSummary(id = id, name = name, profileUrl = profileUrl))
                }
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}
