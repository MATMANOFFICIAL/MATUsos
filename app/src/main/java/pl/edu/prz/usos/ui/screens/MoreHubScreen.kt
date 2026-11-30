package pl.edu.prz.usos.ui.screens

import android.content.Context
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Grade
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pl.edu.prz.usos.data.local.AppModule
import pl.edu.prz.usos.data.local.ModuleConfig
import pl.edu.prz.usos.data.local.ModulePlacement
import pl.edu.prz.usos.data.local.PrzFaculty
import pl.edu.prz.usos.data.remote.AuthPreferences
import pl.edu.prz.usos.data.remote.UsosApiClient
import pl.edu.prz.usos.ui.theme.LocalAppHeaderColors
import pl.edu.prz.usos.ui.theme.PrzGold
import pl.edu.prz.usos.ui.theme.PrzGoldLight
import pl.edu.prz.usos.ui.theme.PrzNavy
import java.io.File

@Composable
fun MoreHubScreen(
    modulesConfig: List<ModuleConfig>,
    authPrefs: AuthPreferences,
    selectedFaculty: PrzFaculty = PrzFaculty.WEII,
    onOpenCoreModule: (AppModule) -> Unit
) {
    val visibleTiles = remember(modulesConfig) {
        modulesConfig.filter { it.placement == ModulePlacement.TILE }.map { it.module }
    }
    var activeApiTile by remember { mutableStateOf<AppModule?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        val header = LocalAppHeaderColors.current
        Surface(color = header.background, contentColor = header.content, shadowElevation = 4.dp) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                Text(
                    text = "Więcej usług i kafelków",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Wydział: ${selectedFaculty.shortName} • układ zmienisz w zakładce Konto",
                    style = MaterialTheme.typography.labelSmall,
                    color = header.subContent
                )
            }
        }

        if (visibleTiles.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Brak kafelków w tej sekcji.\nUstaw wybrane moduły jako „Kafelek” w zakładce Konto.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp)
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(visibleTiles, key = { it.id }) { tile ->
                    MoreTileCard(
                        tile = tile,
                        onClick = {
                            if (tile.apiPath == null) onOpenCoreModule(tile)
                            else activeApiTile = tile
                        }
                    )
                }
            }
        }
    }

    activeApiTile?.let { tile ->
        MoreTileDetailDialog(
            tile = tile,
            authPrefs = authPrefs,
            selectedFaculty = selectedFaculty,
            onDismiss = { activeApiTile = null }
        )
    }
}

@Composable
private fun MoreTileCard(tile: AppModule, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = tileIcon(tile),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = tile.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = tile.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun MoreTileDetailDialog(
    tile: AppModule,
    authPrefs: AuthPreferences,
    selectedFaculty: PrzFaculty,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apiClient = remember { UsosApiClient(authPrefs) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var contentText by remember { mutableStateOf("") }
    var isOfflineCache by remember { mutableStateOf(false) }

    val needsSearch = tile == AppModule.COURSES || tile == AppModule.PEOPLE

    fun loadTile(query: String = "") {
        val apiPath = tile.apiPath ?: return
        scope.launch {
            isLoading = true
            isOfflineCache = false
            val cacheFile = File(context.filesDir, "tile_cache_${tile.id}.txt")
            try {
                val params = buildParamsForTile(tile, query, selectedFaculty)
                val raw = apiClient.fetchModuleJson(apiPath, params)
                val formatted = formatUsosJson(raw)
                withContext(Dispatchers.IO) { cacheFile.writeText(formatted) }
                contentText = formatted
            } catch (e: Exception) {
                val cached = withContext(Dispatchers.IO) {
                    if (cacheFile.exists()) cacheFile.readText() else null
                }
                if (cached != null) {
                    isOfflineCache = true
                    contentText = cached
                } else {
                    contentText = buildFallbackText(tile, authPrefs.isLoggedIn, e.message)
                }
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(tile) {
        if (!needsSearch) loadTile()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(tile.label, fontWeight = FontWeight.Bold)
                Text(tile.apiPath.orEmpty(), style = MaterialTheme.typography.labelSmall, color = PrzGold)
            }
        },
        text = {
            Column(modifier = Modifier.height(360.dp)) {
                if (needsSearch) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("Szukaj w USOS...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { loadTile(searchQuery) }) {
                            Text("Szukaj")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (isOfflineCache) {
                    Text(
                        "Tryb offline — wyświetlono zapisaną kopię lokalną.",
                        style = MaterialTheme.typography.labelSmall,
                        color = PrzGold
                    )
                    Spacer(Modifier.height(4.dp))
                }
                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Text(
                            text = contentText.ifBlank { "Wpisz frazę i kliknij Szukaj." },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { loadTile(searchQuery) }) { Text("Odśwież") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Zamknij") }
        }
    )
}

private fun tileIcon(tile: AppModule): ImageVector = when (tile) {
    AppModule.PLAN -> Icons.Default.CalendarMonth
    AppModule.GENERAL -> Icons.Default.Groups
    AppModule.GROUPS -> Icons.Default.Class
    AppModule.GRADES -> Icons.Default.Grade
    AppModule.TESTS -> Icons.Default.Assignment
    AppModule.CALENDAR -> Icons.Default.CalendarToday
    AppModule.PAYMENTS -> Icons.Default.Payment
    AppModule.SURVEYS -> Icons.Default.Poll
    AppModule.NEWS -> Icons.Default.Newspaper
    AppModule.COURSES -> Icons.Default.Book
    AppModule.PEOPLE -> Icons.Default.People
    AppModule.BUILDINGS -> Icons.Default.Apartment
    AppModule.PROGRAMS -> Icons.Default.School
    AppModule.THESES -> Icons.Default.AccountBalance
    AppModule.MAILING -> Icons.Default.Email
    else -> Icons.Default.CalendarToday
}

private fun buildParamsForTile(tile: AppModule, query: String, faculty: PrzFaculty): Map<String, String> = when (tile) {
    AppModule.CALENDAR -> mapOf("faculty_id" to faculty.usosId)
    AppModule.COURSES -> mapOf("lang" to "pl", "name" to query.ifBlank { "Informatyka" })
    AppModule.PEOPLE -> mapOf("lang" to "pl", "query" to query.ifBlank { "Kowalski" })
    AppModule.BUILDINGS -> mapOf("fields" to "id|name|campus_name")
    AppModule.PROGRAMS -> mapOf("fields" to "program|status|stage")
    else -> emptyMap()
}

private fun formatUsosJson(raw: String): String {
    return try {
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            if (arr.length() == 0) return "Brak wyników w USOS API."
            buildString {
                for (i in 0 until minOf(arr.length(), 25)) {
                    append("• ").append(arr.get(i).toString().take(220)).append("\n\n")
                }
            }
        } else {
            JSONObject(trimmed).toString(2).take(4000)
        }
    } catch (_: Exception) {
        raw.take(4000)
    }
}

private fun buildFallbackText(tile: AppModule, isLoggedIn: Boolean, error: String?): String {
    return if (!isLoggedIn) {
        "Moduł: ${tile.label}\nEndpoint: ${tile.apiPath}\n\nZaloguj się przez USOS API w zakładce Konto, aby pobierać dane z serwerów Politechniki Rzeszowskiej."
    } else {
        "Nie udało się pobrać danych (${error ?: "brak połączenia"}).\nBrak zapisanej kopii lokalnej dla tego modułu."
    }
}
