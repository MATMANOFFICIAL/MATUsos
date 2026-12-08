package pl.edu.prz.usos.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle as ComposeTextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.edu.prz.usos.data.model.CourseGroupItem
import pl.edu.prz.usos.data.model.GroupDetails
import pl.edu.prz.usos.data.model.GroupPerson
import pl.edu.prz.usos.data.model.PersonProfile
import pl.edu.prz.usos.data.remote.PeiGroupEntry
import pl.edu.prz.usos.data.model.SyncInfo
import pl.edu.prz.usos.data.model.termSortKey
import pl.edu.prz.usos.ui.theme.LocalAppHeaderColors
import pl.edu.prz.usos.ui.theme.PrzGold
import pl.edu.prz.usos.ui.theme.PrzTeal
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsScreen(
    groups: List<CourseGroupItem>,
    syncInfo: SyncInfo,
    selectedGroup: CourseGroupItem? = null,
    groupDetails: GroupDetails? = null,
    isLoadingDetails: Boolean = false,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onSelectGroup: (CourseGroupItem) -> Unit = {},
    onDismissDetails: () -> Unit = {},
    onSelectPerson: (GroupPerson) -> Unit = {}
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

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            if (groups.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Brak zapisanych grup zajęciowych.\nZsynchronizuj z USOS PRz w zakładce Konto.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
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
                        modifier = Modifier.weight(1f).fillMaxWidth(),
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
                                    onClick = { onSelectGroup(group) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedGroup?.let { group ->
        GroupDetailsDialog(
            group = group,
            details = groupDetails,
            isLoading = isLoadingDetails,
            onSelectPerson = onSelectPerson,
            onDismiss = onDismissDetails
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
    onSelectPerson: (GroupPerson) -> Unit,
    onDismiss: () -> Unit
) {
    val lecturerProfiles = details?.lecturerProfiles?.takeIf { it.isNotEmpty() }
        ?: (details?.lecturers?.takeIf { it.isNotEmpty() }
            ?: group.lecturers.split(",").map { it.trim() }.filter { it.isNotBlank() })
            .map { GroupPerson(id = "", displayName = it) }
    val participantProfiles = details?.participantProfiles?.takeIf { it.isNotEmpty() }
        ?: details?.participants.orEmpty().map { GroupPerson(id = "", displayName = it) }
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
                if (lecturerProfiles.isEmpty()) {
                    Text("Brak danych o prowadzących.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    lecturerProfiles.forEach { lec ->
                        GroupPersonRow(
                            person = lec,
                            onClick = if (lec.id.isNotBlank() || lec.displayName.isNotBlank()) ({ onSelectPerson(lec) }) else null
                        )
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
                    Text("Członkowie grupy (${participantProfiles.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                if (participantProfiles.isNotEmpty()) {
                    participantProfiles.forEach { student ->
                        GroupPersonRow(
                            person = student,
                            onClick = if (student.id.isNotBlank() || student.displayName.isNotBlank()) ({ onSelectPerson(student) }) else null
                        )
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
                    LinkifiedText(details!!.description, style = MaterialTheme.typography.bodySmall)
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

private val avatarBitmapCache = mutableMapOf<String, ImageBitmap>()

@Composable
fun UsosAvatar(
    photoUrl: String?,
    displayName: String,
    size: Dp
) {
    var bitmap by remember(photoUrl) { mutableStateOf(photoUrl?.let { avatarBitmapCache[it] }) }

    LaunchedEffect(photoUrl) {
        if (photoUrl.isNullOrBlank() || bitmap != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(photoUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
                    instanceFollowRedirects = true
                }
                conn.inputStream.use { stream ->
                    BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            }.getOrNull()
        }
        if (loaded != null) {
            avatarBitmapCache[photoUrl] = loaded
            bitmap = loaded
        }
    }

    val initials = remember(displayName) {
        displayName.split(" ")
            .filter { it.isNotBlank() && it.first().isLetter() }
            .take(2)
            .map { it.first().uppercaseChar() }
            .joinToString("")
            .ifBlank { "?" }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun GroupPersonRow(
    person: GroupPerson,
    onClick: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UsosAvatar(photoUrl = person.photoUrl, displayName = person.displayName, size = 34.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            text = person.displayName,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        if (onClick != null) {
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "Zobacz profil",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun PersonProfileDialog(
    profile: PersonProfile,
    isLoading: Boolean,
    matchingGeneralTeacher: PeiGroupEntry? = null,
    onOpenGeneralSchedule: (PeiGroupEntry) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UsosAvatar(photoUrl = profile.photoUrl, displayName = profile.displayName, size = 54.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(profile.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val roleText = listOfNotNull(profile.staffStatus, profile.studentStatus).joinToString(" • ")
                    if (roleText.isNotBlank()) {
                        Text(roleText, style = MaterialTheme.typography.labelSmall, color = PrzGold)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Pobieranie profilu z USOS...", style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (!profile.email.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${profile.email}"))
                                runCatching { context.startActivity(intent) }
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp), tint = PrzGold)
                        Spacer(Modifier.width(8.dp))
                        Text(profile.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    }
                } else if (!isLoading) {
                    Text(
                        "Adres e-mail jest ukryty lub wymaga ponownego zalogowania w zakładce Konto.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!profile.department.isNullOrBlank() || !profile.position.isNullOrBlank()) {
                    HorizontalDivider()
                    profile.department?.takeIf { it.isNotBlank() }?.let { dept ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Apartment, contentDescription = null, modifier = Modifier.size(16.dp), tint = PrzGold)
                            Spacer(Modifier.width(8.dp))
                            Text(dept, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    profile.position?.takeIf { it.isNotBlank() }?.let { pos ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Work, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(8.dp))
                            Text("Stanowisko: $pos", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                if (!profile.phone.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${profile.phone.trim()}"))
                                runCatching { context.startActivity(intent) }
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(18.dp), tint = PrzGold)
                        Spacer(Modifier.width(8.dp))
                        Text(profile.phone, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }

                if (profile.programmes.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Kierunki studiów", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    profile.programmes.forEach { prog ->
                        Text("• $prog", style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (!profile.room.isNullOrBlank()) {
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp), tint = PrzGold)
                        Spacer(Modifier.width(8.dp))
                        Text("Pokój / sala: ${profile.room}", style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (!profile.officeHours.isNullOrBlank()) {
                    LinkifiedText("Konsultacje: ${profile.officeHours}", style = MaterialTheme.typography.bodySmall)
                }

                if (!profile.bio.isNullOrBlank()) {
                    HorizontalDivider()
                    Text("Życiorys naukowy", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(profile.bio, style = MaterialTheme.typography.bodySmall)
                }

                if (!profile.homepageUrl.isNullOrBlank()) {
                    LinkifiedText("Wizytówka / Strona: ${profile.homepageUrl}", style = MaterialTheme.typography.labelSmall)
                }

                if (matchingGeneralTeacher != null) {
                    HorizontalDivider()
                    Button(
                        onClick = { onOpenGeneralSchedule(matchingGeneralTeacher) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Plan zajęć prowadzącego (Plan Ogólny)")
                    }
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

private val urlRegex = Regex("""(https?://[^\s<>]+|www\.[^\s<>]+)""")

@Composable
private fun LinkifiedText(
    text: String,
    style: ComposeTextStyle
) {
    val linkColor = MaterialTheme.colorScheme.primary
    val annotated = remember(text, linkColor) {
        buildAnnotatedString {
            var lastIndex = 0
            for (match in urlRegex.findAll(text)) {
                val start = match.range.first
                if (start > lastIndex) {
                    append(text.substring(lastIndex, start))
                }
                val rawUrl = match.value
                val cleanUrl = rawUrl.trimEnd('.', ',', ';', ')', ']')
                val trailing = rawUrl.substring(cleanUrl.length)
                val targetUrl = if (cleanUrl.startsWith("http", ignoreCase = true)) cleanUrl else "https://$cleanUrl"
                withLink(
                    LinkAnnotation.Url(
                        url = targetUrl,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline
                            )
                        )
                    )
                ) {
                    append(cleanUrl)
                }
                if (trailing.isNotEmpty()) append(trailing)
                lastIndex = match.range.last + 1
            }
            if (lastIndex < text.length) {
                append(text.substring(lastIndex))
            }
        }
    }
    Text(text = annotated, style = style)
}
