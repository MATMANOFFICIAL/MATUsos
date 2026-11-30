package pl.edu.prz.usos.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Grade
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.edu.prz.usos.wear.data.ResolvedWearPalette
import pl.edu.prz.usos.wear.data.WearLocalStore
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private enum class WearScreen { HOME, SCHEDULE, GRADES }

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = WearLocalStore(this)
        pullExistingDataItem(store)

        setContent {
            val syncTick by WearLocalStore.syncTick.collectAsState()
            val palette = remember(syncTick) { store.getThemeConfig().resolvePalette() }
            var currentScreen by remember { mutableStateOf(WearScreen.HOME) }
            var isRefreshing by remember { mutableStateOf(false) }
            var statusNote by remember { mutableStateOf<String?>(null) }
            val scope = rememberCoroutineScope()

            DisposableEffect(Unit) {
                val listener = MessageClient.OnMessageReceivedListener { event ->
                    if (event.path == "/matusos/refresh_ack") {
                        val payload = event.data.toString(Charsets.UTF_8)
                        statusNote = if (payload == "unchanged") "Dane są już aktualne" else "Zsynchronizowano!"
                        isRefreshing = false
                    }
                }
                val client = Wearable.getMessageClient(this@MainActivity)
                client.addListener(listener)
                onDispose { client.removeListener(listener) }
            }

            AppScaffold {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(palette.bgArgb))
                ) {
                    when (currentScreen) {
                        WearScreen.HOME -> WearHomeScreen(
                            palette = palette,
                            isRefreshing = isRefreshing,
                            statusNote = statusNote,
                            onOpenSchedule = { currentScreen = WearScreen.SCHEDULE },
                            onOpenGrades = { currentScreen = WearScreen.GRADES },
                            onRefresh = {
                                scope.launch {
                                    isRefreshing = true
                                    statusNote = "Sprawdzam zmiany..."
                                    val sent = requestPhoneRefresh(store.getDataHash())
                                    if (!sent) {
                                        statusNote = "Brak połączenia z telefonem"
                                        isRefreshing = false
                                    }
                                }
                            }
                        )
                        WearScreen.SCHEDULE -> WearScheduleScreen(
                            store = store,
                            syncTick = syncTick,
                            palette = palette,
                            onBack = { currentScreen = WearScreen.HOME }
                        )
                        WearScreen.GRADES -> WearGradesScreen(
                            store = store,
                            syncTick = syncTick,
                            palette = palette,
                            onBack = { currentScreen = WearScreen.HOME }
                        )
                    }
                }
            }
        }
    }

    private fun pullExistingDataItem(store: WearLocalStore) {
        Wearable.getDataClient(this).dataItems.addOnSuccessListener { buffer ->
            try {
                for (item in buffer) {
                    if (item.uri.path == "/matusos/sync") {
                        val map = DataMapItem.fromDataItem(item).dataMap
                        store.saveSyncPayload(
                            scheduleJson = map.getString("schedule_json"),
                            gradesJson = map.getString("grades_json"),
                            themeJson = map.getString("theme_json"),
                            dataHash = map.getString("data_hash"),
                            updatedAt = map.getLong("updated_at", System.currentTimeMillis())
                        )
                    }
                }
            } finally {
                buffer.release()
            }
        }
    }

    private suspend fun requestPhoneRefresh(currentHash: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val nodesTask = Wearable.getNodeClient(this@MainActivity).connectedNodes
            val nodes = com.google.android.gms.tasks.Tasks.await(nodesTask)
            if (nodes.isEmpty()) return@withContext false
            val msgClient = Wearable.getMessageClient(this@MainActivity)
            val payload = currentHash.toByteArray(Charsets.UTF_8)
            for (node in nodes) {
                com.google.android.gms.tasks.Tasks.await(
                    msgClient.sendMessage(node.id, "/matusos/refresh_request", payload)
                )
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}

@Composable
private fun WearHomeScreen(
    palette: ResolvedWearPalette,
    isRefreshing: Boolean,
    statusNote: String?,
    onOpenSchedule: () -> Unit,
    onOpenGrades: () -> Unit,
    onRefresh: () -> Unit
) {
    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                text = "MATUsos",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = Color(palette.primaryArgb),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Button(
                onClick = onOpenSchedule,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(palette.surfaceArgb),
                    contentColor = Color(palette.textPrimaryArgb)
                )
            ) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = Color(palette.primaryArgb), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Plan zajęć", fontWeight = FontWeight.SemiBold)
            }
        }
        item {
            Button(
                onClick = onOpenGrades,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(palette.surfaceArgb),
                    contentColor = Color(palette.textPrimaryArgb)
                )
            ) {
                Icon(Icons.Default.Grade, contentDescription = null, tint = Color(palette.accentArgb), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Ostatnie oceny", fontWeight = FontWeight.SemiBold)
            }
        }
        item {
            Button(
                onClick = onRefresh,
                enabled = !isRefreshing,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(palette.headerArgb),
                    contentColor = Color(palette.headerTextArgb)
                )
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = Color(palette.primaryArgb), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isRefreshing) "Synchronizacja..." else "Odśwież dane", fontWeight = FontWeight.SemiBold)
            }
        }
        if (statusNote != null) {
            item {
                Text(
                    text = statusNote,
                    fontSize = 11.sp,
                    color = Color(palette.textSecondaryArgb),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun WearScheduleScreen(
    store: WearLocalStore,
    syncTick: Long,
    palette: ResolvedWearPalette,
    onBack: () -> Unit
) {
    var dayOffset by remember { mutableIntStateOf(0) }
    var rotaryAccum by remember { mutableFloatStateOf(0f) }
    val focusRequester = remember { FocusRequester() }

    val targetDate = remember(dayOffset) { LocalDate.now().plusDays(dayOffset.toLong()) }
    val targetYmd = remember(targetDate) { targetDate.format(DateTimeFormatter.ISO_LOCAL_DATE) }
    val events = remember(targetYmd, syncTick) { store.getScheduleForDate(targetYmd) }
    val listState = rememberScalingLazyListState()

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(targetYmd, events.size) {
        val ongoingIdx = events.indexOfFirst { it.isOngoingNow() }
        if (ongoingIdx >= 0) {
            listState.scrollToItem(1 + ongoingIdx)
        }
    }
    val dateLabel = remember(targetDate) {
        targetDate.format(DateTimeFormatter.ofPattern("EEE, dd.MM", Locale("pl", "PL")))
            .replaceFirstChar { it.uppercase() }
    }
    val offsetLabel = when (dayOffset) {
        0 -> "Dziś"
        1 -> "Jutro"
        -1 -> "Wczoraj"
        else -> if (dayOffset > 0) "+$dayOffset dni" else "$dayOffset dni"
    }

    ScalingLazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .onRotaryScrollEvent { ev ->
                rotaryAccum += ev.verticalScrollPixels
                val threshold = 48f
                if (abs(rotaryAccum) >= threshold) {
                    dayOffset += if (rotaryAccum > 0f) 1 else -1
                    rotaryAccum = 0f
                }
                true
            }
            .focusRequester(focusRequester)
            .focusable(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = { dayOffset -= 1 }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Poprzedni dzień", tint = Color(palette.primaryArgb))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(dateLabel, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(palette.textPrimaryArgb))
                    Text(offsetLabel, fontSize = 10.sp, color = Color(palette.primaryArgb))
                }
                IconButton(onClick = { dayOffset += 1 }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Następny dzień", tint = Color(palette.primaryArgb))
                }
            }
        }

        if (events.isEmpty()) {
            item {
                Text(
                    text = "Brak zajęć w tym dniu",
                    fontSize = 12.sp,
                    color = Color(palette.textSecondaryArgb),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                )
            }
        } else {
            items(events, key = { it.id }) { e ->
                val isOngoing = e.isOngoingNow()
                Card(
                    onClick = {},
                    border = if (isOngoing) BorderStroke(2.dp, Color(palette.primaryArgb)) else null,
                    colors = CardDefaults.cardColors(
                        containerColor = if (isOngoing) {
                            Color(palette.primaryArgb).copy(alpha = 0.14f)
                        } else {
                            Color(palette.surfaceArgb)
                        }
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${e.startTime} - ${e.endTime}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = Color(palette.primaryArgb)
                            )
                            if (isOngoing) {
                                Text(
                                    text = "TERAZ",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = Color(palette.primaryArgb)
                                )
                            }
                        }
                        Text(
                            text = e.courseName,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = Color(palette.textPrimaryArgb),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val info = listOf(e.classType, e.room).filter { it.isNotBlank() }.joinToString(" • ")
                        if (info.isNotBlank()) {
                            Text(
                                text = info,
                                fontSize = 10.sp,
                                color = Color(palette.textSecondaryArgb),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(palette.surfaceArgb),
                    contentColor = Color(palette.textPrimaryArgb)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Wróć", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun WearGradesScreen(
    store: WearLocalStore,
    syncTick: Long,
    palette: ResolvedWearPalette,
    onBack: () -> Unit
) {
    val grades = remember(syncTick) { store.getGrades() }

    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item {
            Text(
                text = "Ostatnie oceny",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = Color(palette.primaryArgb),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (grades.isEmpty()) {
            item {
                Text(
                    text = "Brak zapisanych ocen.\nZsynchronizuj z telefonem.",
                    fontSize = 12.sp,
                    color = Color(palette.textSecondaryArgb),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                )
            }
        } else {
            items(grades, key = { it.id }) { g ->
                Card(
                    onClick = {},
                    colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceArgb)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(palette.primaryArgb).copy(alpha = 0.2f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = g.valueSymbol,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(palette.primaryArgb)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = g.courseName,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = Color(palette.textPrimaryArgb),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = g.classType,
                                fontSize = 10.sp,
                                color = Color(palette.textSecondaryArgb)
                            )
                        }
                    }
                }
            }
        }
        item {
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(palette.surfaceArgb),
                    contentColor = Color(palette.textPrimaryArgb)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Wróć", fontSize = 12.sp)
            }
        }
    }
}
