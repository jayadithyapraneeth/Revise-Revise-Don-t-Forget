package com.reviserevise.enhanced.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.reviserevise.enhanced.BuildConfig
import com.reviserevise.enhanced.background.ModelDownloadWorker
import com.reviserevise.enhanced.data.ai.CloudConnectionResult
import com.reviserevise.enhanced.data.ai.ImportModelResult
import com.reviserevise.enhanced.data.ai.LocalModelManager
import com.reviserevise.enhanced.data.ai.RemoteCloudAiProvider
import com.reviserevise.enhanced.data.local.DeletedTopicEntity
import com.reviserevise.enhanced.data.local.RevisionHistoryEntity
import com.reviserevise.enhanced.data.media.ImportImageResult
import com.reviserevise.enhanced.data.media.TopicImageStore
import com.reviserevise.enhanced.data.repository.CompletedRevisionToken
import com.reviserevise.enhanced.data.repository.SaveTopicResult
import com.reviserevise.enhanced.domain.ai.AiInferenceCoordinator
import com.reviserevise.enhanced.domain.ai.AiInferenceOutcome
import com.reviserevise.enhanced.domain.ai.CloudAiContract
import com.reviserevise.enhanced.domain.ai.LocalModelCatalog
import com.reviserevise.enhanced.domain.model.AiExecutionMode
import com.reviserevise.enhanced.domain.model.RevisionStage
import com.reviserevise.enhanced.domain.model.RevisionStatus
import com.reviserevise.enhanced.domain.model.TopicRevisionBadge
import com.reviserevise.enhanced.domain.model.TopicWithSchedule
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import com.reviserevise.enhanced.ui.components.FullScreenImageViewerDialog
import com.reviserevise.enhanced.ui.components.TopicImageStrip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val displayDateFmt = DateTimeFormatter.ofPattern("dd MMM yyyy")
private val displayTimeFmt = DateTimeFormatter.ofPattern("h:mm a")

private val stringListSaver = listSaver<List<String>, String>(
    save = { it },
    restore = { it.toList() }
)

private enum class TopicSortOrder(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    TITLE("Title A–Z"),
    NEXT_DUE("Next Due")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    topics: List<TopicWithSchedule>,
    completedTodayIds: Set<String>,
    today: LocalDate,
    imageStore: TopicImageStore,
    onAddTopic: (String, String, List<String>, (SaveTopicResult) -> Unit) -> Unit,
    onCompleteTopic: (String, (CompletedRevisionToken) -> Unit) -> Unit,
    onUndoCompletion: (CompletedRevisionToken) -> Unit,
    onOpenTopic: (String) -> Unit,
    onOpenManage: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val stats = remember(topics, today, completedTodayIds) {
        RevisionScheduleCalculator.computeDashboardStats(
            topics.map { it.schedule },
            today,
            completedTodayIds
        )
    }
    val allDone = RevisionScheduleCalculator.isAllDoneForToday(stats)
    val actionable = remember(topics, today, completedTodayIds) {
        topics.filter {
            val badge = RevisionScheduleCalculator.badgeFor(it.schedule, today, completedTodayIds)
            badge == TopicRevisionBadge.OVERDUE || badge == TopicRevisionBadge.DUE_TODAY
        }
    }
    val recentTopics = remember(topics) {
        topics
            .sortedWith(compareByDescending<TopicWithSchedule> { it.topic.createdDate }.thenBy { it.topic.title.lowercase() })
            .take(5)
    }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Revise & Revise") },
                actions = {
                    IconButton(onClick = onOpenManage) {
                        Icon(Icons.Default.List, contentDescription = "Browse all topics")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Add topic")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Today's Snapshot", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            StatBlock("Due Today", stats.dueTodayCount)
                            StatBlock("Overdue", stats.overdueCount)
                            StatBlock("Done Today", stats.completedTodayCount)
                            StatBlock("Added Today", stats.addedTodayCount)
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenManage() }
                        .semantics { contentDescription = "Browse and manage all ${topics.size} saved topics" },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Browse All Topics",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = if (topics.isEmpty()) "No topics saved yet — tap + to add one"
                                else "${topics.size} topic(s) • Read, search, sort & edit",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            item {
                Text(
                    text = if (allDone) "Today's Revisions — All Done" else "Due & Overdue Revisions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (actionable.isEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                if (allDone) "You finished all revisions scheduled for today."
                                else "No revisions due right now. Add a topic to schedule Day 3 (+2), Day 7 (+6), and Day 14 (+13).",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            } else {
                items(actionable, key = { "due_${it.topic.id}" }) { item ->
                    val badge = RevisionScheduleCalculator.badgeFor(item.schedule, today, completedTodayIds)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenTopic(item.topic.id) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.topic.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    RevisionScheduleCalculator.badgeLabel(badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (badge == TopicRevisionBadge.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = {
                                onCompleteTopic(item.topic.id) { token ->
                                    scope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        val result = snackbarHostState.showSnackbar(
                                            message = "Marked \"${item.topic.title}\" complete",
                                            actionLabel = "Undo",
                                            duration = SnackbarDuration.Short
                                        )
                                        if (result == SnackbarResult.ActionPerformed) {
                                            onUndoCompletion(token)
                                        }
                                    }
                                }
                            }) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Mark revision complete")
                            }
                        }
                    }
                }
            }

            if (recentTopics.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recently Added",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (topics.size > recentTopics.size) {
                            TextButton(onClick = onOpenManage) {
                                Text("See all")
                            }
                        }
                    }
                }
                items(recentTopics, key = { "recent_${it.topic.id}" }) { item ->
                    val badge = RevisionScheduleCalculator.badgeFor(item.schedule, today, completedTodayIds)
                    val nextDate = RevisionScheduleCalculator.nextPendingDate(item.schedule)
                    val subtitle = buildString {
                        append(RevisionScheduleCalculator.badgeLabel(badge))
                        if (nextDate != null) {
                            append(" • Next: ")
                            append(nextDate.format(displayDateFmt))
                        }
                        if (item.imagePaths.isNotEmpty()) {
                            append(" • ")
                            append(item.imagePaths.size)
                            append(" image(s)")
                        }
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenTopic(item.topic.id) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.topic.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Open topic",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddTopicDialog(
            imageStore = imageStore,
            onDismiss = { showAddDialog = false },
            onSave = { title, bullets, imagePaths, setError ->
                onAddTopic(title, bullets, imagePaths) { result ->
                    when (result) {
                        is SaveTopicResult.Success -> showAddDialog = false
                        SaveTopicResult.EmptyFields -> setError("Title and notes are required.")
                        SaveTopicResult.DuplicateTitle -> setError("A topic with this title already exists.")
                    }
                }
            }
        )
    }
}

@Composable
private fun StatBlock(label: String, value: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun AddTopicDialog(
    imageStore: TopicImageStore,
    onDismiss: () -> Unit,
    onSave: (String, String, List<String>, (String) -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    var title by rememberSaveable { mutableStateOf("") }
    var bullets by rememberSaveable { mutableStateOf("") }
    var imagePaths by rememberSaveable(stateSaver = stringListSaver) { mutableStateOf(emptyList()) }
    var isImportingImage by remember { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isImportingImage = true
            error = null
            scope.launch {
                when (val result = imageStore.importFromUri(uri)) {
                    is ImportImageResult.Success -> imagePaths = imagePaths + result.path
                    is ImportImageResult.Error -> error = result.reason
                }
                isImportingImage = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!isImportingImage) {
                if (imagePaths.isNotEmpty()) scope.launch { imageStore.deleteFiles(imagePaths) }
                onDismiss()
            }
        },
        title = { Text("Add New Topic") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; error = null },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bullets,
                    onValueChange = { bullets = it; error = null },
                    label = { Text("Points to remember") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    enabled = !isImportingImage,
                    onClick = {
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ) {
                    if (isImportingImage) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Attaching...")
                    } else {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                        Text("Attach Image")
                    }
                }
                TopicImageStrip(
                    imagePaths = imagePaths,
                    imageStore = imageStore,
                    onImageClick = { viewerIndex = it },
                    onRemoveClick = { index ->
                        val removed = imagePaths[index]
                        imagePaths = imagePaths.filterIndexed { i, _ -> i != index }
                        scope.launch { imageStore.deleteFiles(listOf(removed)) }
                    }
                )
                if (error != null) {
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isImportingImage,
                onClick = { onSave(title, bullets, imagePaths) { error = it } }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isImportingImage,
                onClick = {
                    if (imagePaths.isNotEmpty()) scope.launch { imageStore.deleteFiles(imagePaths) }
                    onDismiss()
                }
            ) { Text("Cancel") }
        }
    )

    viewerIndex?.let { index ->
        FullScreenImageViewerDialog(
            imagePaths = imagePaths,
            initialIndex = index,
            imageStore = imageStore,
            title = title,
            onDismiss = { viewerIndex = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageTopicsScreen(
    topics: List<TopicWithSchedule>,
    completedTodayIds: Set<String>,
    deletedCount: Int,
    today: LocalDate,
    onBack: () -> Unit,
    onOpenTopic: (String) -> Unit,
    onOpenDeleted: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf<TopicRevisionBadge?>(null) }
    var sortOrder by remember { mutableStateOf(TopicSortOrder.NEWEST) }

    val filteredAndSorted = remember(topics, query, selectedFilter, sortOrder, today, completedTodayIds) {
        val filtered = topics.filter { item ->
            val matchesQuery = query.isBlank() ||
                item.topic.title.contains(query, ignoreCase = true) ||
                item.topic.bulletPoints.contains(query, ignoreCase = true)
            val badge = RevisionScheduleCalculator.badgeFor(item.schedule, today, completedTodayIds)
            val matchesFilter = selectedFilter == null || badge == selectedFilter
            matchesQuery && matchesFilter
        }
        when (sortOrder) {
            TopicSortOrder.NEWEST -> filtered.sortedWith(
                compareByDescending<TopicWithSchedule> { it.topic.createdDate }.thenBy { it.topic.title.lowercase() }
            )
            TopicSortOrder.OLDEST -> filtered.sortedWith(
                compareBy<TopicWithSchedule> { it.topic.createdDate }.thenBy { it.topic.title.lowercase() }
            )
            TopicSortOrder.TITLE -> filtered.sortedBy { it.topic.title.lowercase() }
            TopicSortOrder.NEXT_DUE -> filtered.sortedWith(
                compareBy<TopicWithSchedule> { RevisionScheduleCalculator.nextPendingDate(it.schedule) ?: LocalDate.MAX }
                    .thenBy { it.topic.title.lowercase() }
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("All Topics (${topics.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onOpenDeleted) {
                        if (deletedCount > 0) {
                            BadgedBox(badge = { Badge { Text(deletedCount.toString()) } }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Deleted topics ($deletedCount)")
                            }
                        } else {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Deleted topics")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search title or notes") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text("Filter", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedFilter == null,
                        onClick = { selectedFilter = null },
                        label = { Text("All") }
                    )
                }
                items(TopicRevisionBadge.entries) { badge ->
                    FilterChip(
                        selected = selectedFilter == badge,
                        onClick = { selectedFilter = badge },
                        label = { Text(RevisionScheduleCalculator.badgeLabel(badge)) }
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Sort", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TopicSortOrder.entries) { option ->
                    FilterChip(
                        selected = sortOrder == option,
                        onClick = { sortOrder = option },
                        label = { Text(option.label) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (filteredAndSorted.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = if (topics.isEmpty()) "No topics saved yet."
                            else "No topics match your current search or filter.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filteredAndSorted, key = { it.topic.id }) { item ->
                        val badge = RevisionScheduleCalculator.badgeFor(item.schedule, today, completedTodayIds)
                        val nextDate = RevisionScheduleCalculator.nextPendingDate(item.schedule)
                        val imgSuffix = if (item.imagePaths.isNotEmpty()) " • ${item.imagePaths.size} image(s)" else ""
                        val nextSuffix = if (nextDate != null) " • Next ${nextDate.format(displayDateFmt)}" else ""
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenTopic(item.topic.id) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.topic.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${RevisionScheduleCalculator.badgeLabel(badge)} • Added ${item.topic.createdDate.format(displayDateFmt)}$nextSuffix$imgSuffix",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (badge == TopicRevisionBadge.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Read topic",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeletedTopicsScreen(
    deletedTopics: List<DeletedTopicEntity>,
    onBack: () -> Unit,
    onRestore: (DeletedTopicEntity, (SaveTopicResult) -> Unit) -> Unit,
    onDeleteForever: (String) -> Unit
) {
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var pendingDeleteForever by remember { mutableStateOf<DeletedTopicEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Deleted Topics") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Recover deleted topic notes here. Images are removed from device storage when a topic is deleted.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (statusMessage != null) {
                Text(statusMessage.orEmpty(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (deletedTopics.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("Trash is empty.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(deletedTopics, key = { it.id }) { deleted ->
                        val deletedDate = remember(deleted.deletedAtMs) {
                            Instant.ofEpochMilli(deleted.deletedAtMs)
                                .atZone(ZoneId.systemDefault())
                                .toLocalDate()
                                .format(displayDateFmt)
                        }
                        val addedFormatted = remember(deleted.createdDate) {
                            runCatching { LocalDate.parse(deleted.createdDate).format(displayDateFmt) }
                                .getOrDefault(deleted.createdDate)
                        }
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(deleted.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = deleted.bulletPoints,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Added $addedFormatted • Deleted $deletedDate",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        onRestore(deleted) { result ->
                                            statusMessage = when (result) {
                                                is SaveTopicResult.Success -> "Restored \"${deleted.title}\"."
                                                SaveTopicResult.DuplicateTitle -> "Cannot restore \"${deleted.title}\" because an active topic already has that title."
                                                SaveTopicResult.EmptyFields -> "Cannot restore empty topic."
                                            }
                                        }
                                    }) {
                                        Icon(Icons.Default.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Restore")
                                    }
                                    TextButton(onClick = { pendingDeleteForever = deleted }) {
                                        Text("Delete Forever", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteForever?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteForever = null },
            title = { Text("Delete permanently?") },
            text = { Text("\"${target.title}\" will be removed permanently from Deleted Topics and cannot be recovered.") },
            confirmButton = {
                Button(onClick = {
                    onDeleteForever(target.id)
                    statusMessage = "Permanently deleted \"${target.title}\"."
                    pendingDeleteForever = null
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteForever = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadTopicScreen(
    item: TopicWithSchedule?,
    history: List<RevisionHistoryEntity>,
    completedTodayIds: Set<String>,
    today: LocalDate,
    imageStore: TopicImageStore,
    aiCoordinator: AiInferenceCoordinator,
    aiMode: AiExecutionMode,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onComplete: () -> Unit,
    onSaveSummary: (String) -> Unit,
    onClearSummary: () -> Unit,
    onCancelSummary: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var aiMessage by remember(item?.topic?.id) { mutableStateOf(item?.topic?.summaryText) }
    var aiSource by remember(item?.topic?.id) {
        mutableStateOf(
            if (!item?.topic?.summaryText.isNullOrBlank()) {
                val updated = item?.topic?.summaryUpdatedDate?.format(displayDateFmt)
                if (updated != null) "Saved $updated" else "Saved locally"
            } else {
                null
            }
        )
    }
    var isSummarizing by remember { mutableStateOf(false) }
    var summaryJob by remember { mutableStateOf<Job?>(null) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(item?.topic?.summaryText, item?.topic?.summaryUpdatedDate) {
        if (!isSummarizing && aiMessage.isNullOrBlank() && !item?.topic?.summaryText.isNullOrBlank()) {
            aiMessage = item?.topic?.summaryText
            val updated = item?.topic?.summaryUpdatedDate?.format(displayDateFmt)
            aiSource = if (updated != null) "Saved $updated" else "Saved locally"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(item?.topic?.title ?: "Topic") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (item != null) {
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit topic")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (item == null) {
            Column(modifier = Modifier.padding(padding).padding(16.dp)) {
                Text("Topic not found.")
            }
            return@Scaffold
        }

        val badge = RevisionScheduleCalculator.badgeFor(item.schedule, today, completedTodayIds)
        val canComplete = badge == TopicRevisionBadge.DUE_TODAY || badge == TopicRevisionBadge.OVERDUE

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "Status: ${RevisionScheduleCalculator.badgeLabel(badge)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (badge == TopicRevisionBadge.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Notes", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        Text(item.topic.bulletPoints, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            if (item.imagePaths.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Attached Images (tap to view, swipe to switch)", style = MaterialTheme.typography.labelLarge)
                        TopicImageStrip(
                            imagePaths = item.imagePaths,
                            imageStore = imageStore,
                            onImageClick = { viewerIndex = it }
                        )
                    }
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Revision Schedule (Day 1 / 3 / 7 / 14)", style = MaterialTheme.typography.labelLarge)
                        Text(
                            "Day 1 (Study): ${item.schedule.dateAdded.format(displayDateFmt)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        ScheduleStageRow(
                            label = "Day 3 (+2)",
                            date = item.schedule.firstDate,
                            status = item.schedule.firstStatus
                        )
                        ScheduleStageRow(
                            label = "Day 7 (+6)",
                            date = item.schedule.secondDate,
                            status = item.schedule.secondStatus
                        )
                        ScheduleStageRow(
                            label = "Day 14 (+13)",
                            date = item.schedule.thirdDate,
                            status = item.schedule.thirdStatus
                        )
                        Text(
                            "Fixed schedule: uncompleted stages roll over automatically as Overdue until revised.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onComplete, enabled = canComplete) {
                        Text(if (canComplete) "Mark Revision Complete" else "Not Due Today")
                    }
                    if (isSummarizing) {
                        OutlinedButton(
                            onClick = {
                                onCancelSummary()
                                summaryJob?.cancel()
                                summaryJob = null
                                isSummarizing = false
                                aiSource = null
                                aiMessage = "Summary generation cancelled."
                            }
                        ) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel")
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                isSummarizing = true
                                summaryJob = scope.launch {
                                    try {
                                        when (val outcome = aiCoordinator.summarize(item.topic.title, item.topic.bulletPoints, aiMode)) {
                                            is AiInferenceOutcome.Success -> {
                                                aiSource = outcome.result.source
                                                aiMessage = outcome.result.summary
                                                onSaveSummary(outcome.result.summary)
                                            }
                                            is AiInferenceOutcome.Unavailable -> {
                                                aiSource = null
                                                aiMessage = outcome.reason
                                            }
                                            is AiInferenceOutcome.Error -> {
                                                aiSource = null
                                                aiMessage = outcome.message
                                            }
                                        }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } finally {
                                        isSummarizing = false
                                        summaryJob = null
                                    }
                                }
                            }
                        ) {
                            Text("AI Summary")
                        }
                    }
                }
            }
            if (aiMessage != null) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val header = if (aiSource != null) {
                                    "Assistant Note — $aiSource"
                                } else {
                                    "Assistant Note"
                                }
                                Text(
                                    text = "$header (does not edit your saved notes)",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        aiMessage = null
                                        aiSource = null
                                        onClearSummary()
                                    }
                                ) {
                                    Text("Clear")
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(aiMessage.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Revision History", style = MaterialTheme.typography.labelLarge)
                        }
                        if (history.isEmpty()) {
                            Text(
                                "No completed revisions logged yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            history.forEach { entry ->
                                val stageTitle = runCatching {
                                    RevisionScheduleCalculator.stageLabel(RevisionStage.valueOf(entry.stage))
                                }.getOrDefault(entry.stage)
                                val formattedDate = runCatching {
                                    LocalDate.parse(entry.completedDate).format(displayDateFmt)
                                }.getOrDefault(entry.completedDate)
                                Text(
                                    "• $stageTitle — completed $formattedDate",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (item != null && viewerIndex != null) {
        FullScreenImageViewerDialog(
            imagePaths = item.imagePaths,
            initialIndex = viewerIndex ?: 0,
            imageStore = imageStore,
            title = item.topic.title,
            onDismiss = { viewerIndex = null }
        )
    }
}

@Composable
private fun ScheduleStageRow(
    label: String,
    date: LocalDate,
    status: RevisionStatus
) {
    val statusText = when (status) {
        RevisionStatus.COMPLETED -> "Completed"
        RevisionStatus.OVERDUE -> "Overdue"
        RevisionStatus.SCHEDULED -> "Scheduled"
    }
    val statusColor = when (status) {
        RevisionStatus.COMPLETED -> MaterialTheme.colorScheme.primary
        RevisionStatus.OVERDUE -> MaterialTheme.colorScheme.error
        RevisionStatus.SCHEDULED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$label: ${date.format(displayDateFmt)}",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = statusColor
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTopicScreen(
    item: TopicWithSchedule?,
    imageStore: TopicImageStore,
    onBack: () -> Unit,
    onSave: (String, String, List<String>, List<String>, (SaveTopicResult) -> Unit) -> Unit,
    onDelete: () -> Unit
) {
    var isDeleting by remember { mutableStateOf(false) }

    if (isDeleting) {
        Scaffold(
            topBar = {
                TopAppBar(title = { Text("Deleting...") })
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text("Moving topic to Deleted Topics...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        return
    }

    if (item == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Edit Topic") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("Topic not found.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val scope = rememberCoroutineScope()
    var title by rememberSaveable(item.topic.id) { mutableStateOf(item.topic.title) }
    var bullets by rememberSaveable(item.topic.id) { mutableStateOf(item.topic.bulletPoints) }
    var imagePaths by rememberSaveable(item.topic.id, stateSaver = stringListSaver) { mutableStateOf(item.imagePaths) }
    var removedExistingPaths by rememberSaveable(item.topic.id, stateSaver = stringListSaver) { mutableStateOf(emptyList()) }
    var newlyAddedPaths by rememberSaveable(item.topic.id, stateSaver = stringListSaver) { mutableStateOf(emptyList()) }
    var isImportingImage by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isImportingImage = true
            error = null
            scope.launch {
                when (val result = imageStore.importFromUri(uri)) {
                    is ImportImageResult.Success -> {
                        imagePaths = imagePaths + result.path
                        newlyAddedPaths = newlyAddedPaths + result.path
                    }
                    is ImportImageResult.Error -> error = result.reason
                }
                isImportingImage = false
            }
        }
    }

    val cancelWithCleanup: () -> Unit = {
        if (newlyAddedPaths.isNotEmpty()) {
            scope.launch { imageStore.deleteFiles(newlyAddedPaths) }
        }
        onBack()
    }

    BackHandler(enabled = !isImportingImage && !isDeleting) {
        cancelWithCleanup()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Edit Topic") },
                navigationIcon = {
                    IconButton(onClick = cancelWithCleanup) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete topic")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it; error = null },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = bullets,
                onValueChange = { bullets = it; error = null },
                label = { Text("Bullet Points") },
                minLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                enabled = !isImportingImage,
                onClick = {
                    imagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            ) {
                if (isImportingImage) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Attaching...")
                } else {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text("Add Image")
                }
            }
            TopicImageStrip(
                imagePaths = imagePaths,
                imageStore = imageStore,
                onImageClick = { viewerIndex = it },
                onRemoveClick = { index ->
                    val removed = imagePaths[index]
                    imagePaths = imagePaths.filterIndexed { i, _ -> i != index }
                    if (removed in newlyAddedPaths) {
                        newlyAddedPaths = newlyAddedPaths - removed
                        scope.launch { imageStore.deleteFiles(listOf(removed)) }
                    } else {
                        removedExistingPaths = removedExistingPaths + removed
                    }
                }
            )
            if (error != null) {
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            }
            Button(
                enabled = !isImportingImage,
                onClick = {
                    onSave(title, bullets, imagePaths, removedExistingPaths) { res ->
                        when (res) {
                            is SaveTopicResult.Success -> onBack()
                            SaveTopicResult.EmptyFields -> error = "Title and notes are required."
                            SaveTopicResult.DuplicateTitle -> error = "A topic with this title already exists."
                        }
                    }
                }
            ) {
                Text("Save Changes")
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Move topic to Deleted Topics?") },
            text = {
                Text("\"${item.topic.title}\" notes can be recovered later from Deleted Topics. Attached image files will be removed from device storage.")
            },
            confirmButton = {
                Button(
                    enabled = !isDeleting,
                    onClick = {
                        isDeleting = true
                        showDeleteConfirm = false
                        onDelete()
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    viewerIndex?.let { index ->
        FullScreenImageViewerDialog(
            imagePaths = imagePaths,
            initialIndex = index,
            imageStore = imageStore,
            title = title,
            onDismiss = { viewerIndex = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentMode: AiExecutionMode,
    currentEndpoint: String,
    currentRemindersEnabled: Boolean,
    currentReminderHour: Int,
    currentReminderMinute: Int,
    deletedCount: Int,
    modelManager: LocalModelManager,
    cloudProvider: RemoteCloudAiProvider,
    onBack: () -> Unit,
    onOpenDeleted: () -> Unit,
    onSaveSettings: (AiExecutionMode, String) -> Unit,
    onSaveReminderSettings: (Boolean, Int, Int) -> Unit,
    onBuildBackupJson: suspend () -> Pair<String, Int>,
    onRestoreBackupJson: suspend (String) -> String,
    onSeedDebugTopics: suspend () -> Int,
    onClearDebugTopics: suspend () -> Int,
    onSendTestNotification: suspend () -> String,
    onReleaseModel: suspend (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(currentMode) }
    var endpoint by remember { mutableStateOf(currentEndpoint) }
    var remindersEnabled by remember { mutableStateOf(currentRemindersEnabled) }
    var reminderHour by remember { mutableIntStateOf(currentReminderHour) }
    var reminderMinute by remember { mutableIntStateOf(currentReminderMinute) }
    var showTimePicker by remember { mutableStateOf(false) }
    var reminderSavedNotice by remember { mutableStateOf(false) }
    var hasNotificationPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    var savedNotice by remember { mutableStateOf(false) }
    var serverTestStatus by remember { mutableStateOf<String?>(null) }
    var isTestingServer by remember { mutableStateOf(false) }
    var serverTestError by remember { mutableStateOf(false) }
    var backupStatus by remember { mutableStateOf<String?>(null) }
    var debugStatus by remember { mutableStateOf<String?>(null) }

    var installedModels by remember { mutableStateOf(modelManager.getInstalledModels()) }
    var activeModelName by remember { mutableStateOf(modelManager.getActiveModelFileName()) }
    var freeBytes by remember { mutableStateOf(modelManager.availableStorageBytes()) }
    val abiSupported = remember { modelManager.isAbiSupported() }
    var modelStatus by remember { mutableStateOf<String?>(null) }
    var isImportingModel by remember { mutableStateOf(false) }
    var importProgress by remember { mutableIntStateOf(0) }
    var pendingDeleteModel by remember { mutableStateOf<String?>(null) }
    var sawActiveDownload by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val workInfos by remember(context) {
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(ModelDownloadWorker.UNIQUE_WORK_NAME)
    }.collectAsState(initial = emptyList())
    val activeDownload = workInfos.firstOrNull {
        it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
    }
    val latestDownload = workInfos.firstOrNull()

    LaunchedEffect(activeDownload != null) {
        if (activeDownload != null) sawActiveDownload = true
    }

    LaunchedEffect(latestDownload?.id, latestDownload?.state) {
        if (!sawActiveDownload) return@LaunchedEffect
        when (latestDownload?.state) {
            WorkInfo.State.SUCCEEDED -> {
                installedModels = modelManager.getInstalledModels()
                activeModelName = modelManager.getActiveModelFileName()
                freeBytes = modelManager.availableStorageBytes()
                val name = latestDownload.outputData.getString(ModelDownloadWorker.KEY_FILE_NAME) ?: "model"
                modelStatus = "Downloaded and verified \"$name\"."
                sawActiveDownload = false
            }
            WorkInfo.State.FAILED -> {
                modelStatus = latestDownload.outputData.getString(ModelDownloadWorker.KEY_ERROR)
                    ?: "Model download failed."
                sawActiveDownload = false
            }
            WorkInfo.State.CANCELLED -> {
                modelStatus = "Model download cancelled."
                sawActiveDownload = false
            }
            else -> Unit
        }
    }

    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isImportingModel = true
            importProgress = 0
            modelStatus = "Importing and verifying GGUF file..."
            scope.launch {
                when (val res = modelManager.importFromUri(uri) { pct -> importProgress = pct }) {
                    is ImportModelResult.Success -> {
                        modelManager.setActiveModelFileName(res.model.fileName)
                        installedModels = modelManager.getInstalledModels()
                        activeModelName = modelManager.getActiveModelFileName()
                        freeBytes = modelManager.availableStorageBytes()
                        modelStatus = "Imported \"${res.model.fileName}\" (${LocalModelCatalog.formatBytes(res.model.sizeBytes)}). Set as active model."
                    }
                    is ImportModelResult.Error -> modelStatus = res.reason
                }
                isImportingModel = false
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val message = runCatching {
                    val (json, count) = onBuildBackupJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } ?: error("Unable to open destination file.")
                    }
                    "Exported $count topic(s) to local JSON backup."
                }.getOrElse { "Export failed: ${it.message ?: "unknown error"}" }
                backupStatus = message
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val message = runCatching {
                    val json = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            input.bufferedReader(Charsets.UTF_8).readText()
                        } ?: error("Unable to open selected file.")
                    }
                    onRestoreBackupJson(json)
                }.getOrElse { "Restore failed: ${it.message ?: "unknown error"}" }
                backupStatus = message
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("On-Device AI Model (Offline)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (abiSupported) "Device compatible (64-bit CPU detected)"
                        else "Incompatible CPU (32-bit only — on-device GGUF requires 64-bit)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (abiSupported) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "Free storage: ${LocalModelCatalog.formatBytes(freeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (installedModels.isEmpty()) {
                        Text("No local GGUF model installed yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        installedModels.forEach { model ->
                            val isSelected = model.fileName == activeModelName
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        modelManager.setActiveModelFileName(model.fileName)
                                        activeModelName = model.fileName
                                        modelStatus = "Active model set to \"${model.fileName}\"."
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        modelManager.setActiveModelFileName(model.fileName)
                                        activeModelName = model.fileName
                                        modelStatus = "Active model set to \"${model.fileName}\"."
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(model.fileName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${LocalModelCatalog.formatBytes(model.sizeBytes)} • ${if (model.isValidGgufHeader) "Valid GGUF header" else "Invalid header"}${if (isSelected) " • Active" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (model.isValidGgufHeader) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                    )
                                }
                                IconButton(onClick = { pendingDeleteModel = model.fileName }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete model ${model.fileName}")
                                }
                            }
                        }
                    }

                    if (activeDownload != null) {
                        val pct = activeDownload.progress.getInt(ModelDownloadWorker.KEY_PROGRESS, 0)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Downloading starter model... $pct%", style = MaterialTheme.typography.labelMedium)
                            LinearProgressIndicator(
                                progress = { (pct / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedButton(onClick = { ModelDownloadWorker.cancel(context) }) {
                                Text("Cancel Download")
                            }
                        }
                    } else if (isImportingModel) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Importing GGUF file... $importProgress%", style = MaterialTheme.typography.labelMedium)
                            LinearProgressIndicator(
                                progress = { (importProgress / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = abiSupported,
                                onClick = {
                                    modelStatus = "Starting HTTPS download for ${LocalModelCatalog.starterModel.displayName}..."
                                    ModelDownloadWorker.enqueue(context, LocalModelCatalog.starterModel)
                                }
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Download")
                            }
                            OutlinedButton(
                                enabled = abiSupported,
                                onClick = { modelPickerLauncher.launch(arrayOf("*/*")) }
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import .gguf")
                            }
                        }
                    }

                    if (modelStatus != null) {
                        Text(modelStatus.orEmpty(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        "AI summaries are strictly read-only and never overwrite your saved notes.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Text("AI Processing Mode (Local-First)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Offline on-device processing is primary. Cloud offload is an optional HTTPS server for lower latency — no account or login is required, and failures fall back to offline mode automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { mode = AiExecutionMode.LOCAL_ONLY; savedNotice = false }) {
                RadioButton(selected = mode == AiExecutionMode.LOCAL_ONLY, onClick = { mode = AiExecutionMode.LOCAL_ONLY; savedNotice = false })
                Text("Local on-device only (default, works offline)")
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { mode = AiExecutionMode.PREFER_CLOUD_OFFLOAD; savedNotice = false }) {
                RadioButton(selected = mode == AiExecutionMode.PREFER_CLOUD_OFFLOAD, onClick = { mode = AiExecutionMode.PREFER_CLOUD_OFFLOAD; savedNotice = false })
                Text("Optional Cloud AI offload (for lower latency when online)")
            }
            val endpointTrimmed = endpoint.trim()
            val showEndpointError = mode == AiExecutionMode.PREFER_CLOUD_OFFLOAD &&
                endpointTrimmed.isNotEmpty() &&
                CloudAiContract.normalizeBaseUrl(endpointTrimmed) == null
            OutlinedTextField(
                value = endpoint,
                onValueChange = {
                    endpoint = it
                    savedNotice = false
                    serverTestStatus = null
                },
                label = { Text("Optional HTTPS Cloud AI Server URL") },
                placeholder = { Text("e.g. https://your-server.example.com") },
                supportingText = if (showEndpointError) {
                    { Text("Must start with https:// and contain a valid host (no http:// or spaces).") }
                } else {
                    { Text("Leave blank for offline-only operation.") }
                },
                isError = showEndpointError,
                singleLine = true,
                enabled = mode == AiExecutionMode.PREFER_CLOUD_OFFLOAD,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !showEndpointError,
                    onClick = {
                        val normalized = if (endpointTrimmed.isEmpty()) "" else CloudAiContract.normalizeBaseUrl(endpointTrimmed).orEmpty()
                        endpoint = normalized
                        onSaveSettings(mode, normalized)
                        savedNotice = true
                    }
                ) {
                    Text("Save Settings")
                }
                OutlinedButton(
                    enabled = mode == AiExecutionMode.PREFER_CLOUD_OFFLOAD && !isTestingServer && endpointTrimmed.isNotEmpty() && !showEndpointError,
                    onClick = {
                        isTestingServer = true
                        serverTestStatus = null
                        scope.launch {
                            when (val result = cloudProvider.testConnection(endpointTrimmed)) {
                                is CloudConnectionResult.Reachable -> {
                                    serverTestError = false
                                    serverTestStatus = result.message
                                }
                                is CloudConnectionResult.InvalidUrl -> {
                                    serverTestError = true
                                    serverTestStatus = result.reason
                                }
                                is CloudConnectionResult.Unreachable -> {
                                    serverTestError = true
                                    serverTestStatus = result.reason
                                }
                            }
                            isTestingServer = false
                        }
                    }
                ) {
                    if (isTestingServer) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Testing...")
                    } else {
                        Text("Test Server")
                    }
                }
            }
            if (savedNotice) {
                Text("Settings saved locally.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            if (serverTestStatus != null) {
                Text(
                    serverTestStatus.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (serverTestError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Text("Daily Reminders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable daily digest notification", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("Reminds you once a day when topics are due or overdue.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = remindersEnabled,
                            onCheckedChange = {
                                remindersEnabled = it
                                onSaveReminderSettings(it, reminderHour, reminderMinute)
                                reminderSavedNotice = true
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reminder time: ${LocalTime.of(reminderHour, reminderMinute).format(displayTimeFmt)}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Runs daily around this time (Android battery optimization may delay it slightly when idle).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            enabled = remindersEnabled,
                            onClick = { showTimePicker = true }
                        ) {
                            Text("Change Time")
                        }
                    }
                    if (!hasNotificationPermission && remindersEnabled) {
                        Text(
                            "Notifications are currently blocked for this app. Enable them in Android settings to receive reminders.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        OutlinedButton(onClick = {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                            runCatching { context.startActivity(intent) }
                        }) {
                            Text("Open Notification Settings")
                        }
                    }
                    if (reminderSavedNotice) {
                        Text(
                            "Reminder scheduled for ${LocalTime.of(reminderHour, reminderMinute).format(displayTimeFmt)}.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Text("Local Backup & Restore", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Exports topics, notes, AI summaries, and exact Day 1 / 3 / 7 / 14 schedules as JSON using Android's file picker. Images stay stored safely on-device.",
                style = MaterialTheme.typography.bodySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    exportLauncher.launch("revise-revise-backup-${LocalDate.now()}.json")
                }) {
                    Text("Export Backup")
                }
                OutlinedButton(onClick = {
                    importLauncher.launch(arrayOf("application/json", "text/plain"))
                }) {
                    Text("Restore Backup")
                }
            }
            if (backupStatus != null) {
                Text(backupStatus.orEmpty(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Text("Recovery", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedButton(onClick = onOpenDeleted) {
                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (deletedCount > 0) "Deleted Topics ($deletedCount)" else "Deleted Topics")
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Text("About & Privacy", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Revise & Revise • Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Local-first & offline-ready: your topics, images, schedules, and optional GGUF models stay strictly on this device with no account or tracking.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (BuildConfig.DEBUG) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text("Debug Testing (Debug Builds Only)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Adds 3 sample topics (1 overdue, 2 due today) for testing the Due list, widget < / > cycling, and daily reminder notification without uninstalling the app. Hidden in release APKs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scope.launch {
                            val added = onSeedDebugTopics()
                            debugStatus = if (added > 0) {
                                "Added $added sample due/overdue topic(s). Check your home screen, widget, or preview notification!"
                            } else {
                                "Sample test topics are already present."
                            }
                        }
                    }) {
                        Text("Insert 3 Due Topics")
                    }
                    OutlinedButton(onClick = {
                        scope.launch {
                            val removed = onClearDebugTopics()
                            debugStatus = "Removed $removed sample test topic(s)."
                        }
                    }) {
                        Text("Clear Test Topics")
                    }
                }
                OutlinedButton(onClick = {
                    scope.launch {
                        debugStatus = onSendTestNotification()
                    }
                }) {
                    Text("Preview Notification Now")
                }
                if (debugStatus != null) {
                    Text(debugStatus.orEmpty(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    pendingDeleteModel?.let { fileName ->
        AlertDialog(
            onDismissRequest = { pendingDeleteModel = null },
            title = { Text("Delete local model?") },
            text = { Text("Remove \"$fileName\" from app storage to free up space? Your topics and notes will not be affected.") },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        onReleaseModel(fileName)
                        modelManager.deleteModel(fileName)
                        installedModels = modelManager.getInstalledModels()
                        activeModelName = modelManager.getActiveModelFileName()
                        freeBytes = modelManager.availableStorageBytes()
                        modelStatus = "Deleted \"$fileName\"."
                    }
                    pendingDeleteModel = null
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteModel = null }) { Text("Cancel") }
            }
        )
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = reminderHour,
            initialMinute = reminderMinute,
            is24Hour = DateFormat.is24HourFormat(context)
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Set daily reminder time") },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                Button(onClick = {
                    reminderHour = timePickerState.hour
                    reminderMinute = timePickerState.minute
                    onSaveReminderSettings(remindersEnabled, reminderHour, reminderMinute)
                    reminderSavedNotice = true
                    showTimePicker = false
                }) {
                    Text("Set Time")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
