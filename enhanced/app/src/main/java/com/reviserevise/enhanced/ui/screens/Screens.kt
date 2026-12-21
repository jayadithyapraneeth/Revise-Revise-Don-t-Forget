package com.reviserevise.enhanced.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.reviserevise.enhanced.data.repository.SaveTopicResult
import com.reviserevise.enhanced.domain.ai.AiInferenceCoordinator
import com.reviserevise.enhanced.domain.ai.AiInferenceOutcome
import com.reviserevise.enhanced.domain.model.AiExecutionMode
import com.reviserevise.enhanced.domain.model.TopicRevisionBadge
import com.reviserevise.enhanced.domain.model.TopicWithSchedule
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val displayDateFmt = DateTimeFormatter.ofPattern("dd MMM yyyy")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    topics: List<TopicWithSchedule>,
    today: LocalDate,
    onAddTopic: (String, String, (SaveTopicResult) -> Unit) -> Unit,
    onCompleteTopic: (String) -> Unit,
    onOpenTopic: (String) -> Unit,
    onOpenManage: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val stats = remember(topics, today) {
        RevisionScheduleCalculator.computeDashboardStats(topics.map { it.schedule }, today)
    }
    val allDone = RevisionScheduleCalculator.isAllDoneForToday(stats)
    val actionable = remember(topics, today) {
        topics.filter {
            val badge = RevisionScheduleCalculator.badgeFor(it.schedule, today)
            badge == TopicRevisionBadge.OVERDUE || badge == TopicRevisionBadge.DUE_TODAY
        }
    }
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Revise & Revise") },
                actions = {
                    IconButton(onClick = onOpenManage) {
                        Icon(Icons.Default.List, contentDescription = "Manage Topics")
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
            contentPadding = PaddingValues(16.dp),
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
                items(actionable, key = { it.topic.id }) { item ->
                    val badge = RevisionScheduleCalculator.badgeFor(item.schedule, today)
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
                            IconButton(onClick = { onCompleteTopic(item.topic.id) }) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Mark revision complete")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddTopicDialog(
            onDismiss = { showAddDialog = false },
            onSave = { title, bullets, setError ->
                onAddTopic(title, bullets) { result ->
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
    onDismiss: () -> Unit,
    onSave: (String, String, (String) -> Unit) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var bullets by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add New Topic") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                if (error != null) {
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(title, bullets) { error = it } }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageTopicsScreen(
    topics: List<TopicWithSchedule>,
    today: LocalDate,
    onBack: () -> Unit,
    onOpenTopic: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf<TopicRevisionBadge?>(null) }

    val filtered = remember(topics, query, selectedFilter, today) {
        topics.filter { item ->
            val matchesQuery = query.isBlank() ||
                item.topic.title.contains(query, ignoreCase = true) ||
                item.topic.bulletPoints.contains(query, ignoreCase = true)
            val badge = RevisionScheduleCalculator.badgeFor(item.schedule, today)
            val matchesFilter = selectedFilter == null || badge == selectedFilter
            matchesQuery && matchesFilter
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("All Topics") },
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
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.topic.id }) { item ->
                    val badge = RevisionScheduleCalculator.badgeFor(item.schedule, today)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenTopic(item.topic.id) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(item.topic.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${RevisionScheduleCalculator.badgeLabel(badge)} • Added ${item.topic.createdDate.format(displayDateFmt)}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadTopicScreen(
    item: TopicWithSchedule?,
    today: LocalDate,
    aiCoordinator: AiInferenceCoordinator,
    aiMode: AiExecutionMode,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onComplete: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var aiMessage by remember { mutableStateOf<String?>(null) }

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

        val badge = RevisionScheduleCalculator.badgeFor(item.schedule, today)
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
                    color = MaterialTheme.colorScheme.primary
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
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Revision Schedule (Day 1 / 3 / 7 / 14)", style = MaterialTheme.typography.labelLarge)
                        Text("Day 1 (Study): ${item.schedule.dateAdded.format(displayDateFmt)}")
                        Text("Day 3 (+2): ${item.schedule.firstDate.format(displayDateFmt)} — ${item.schedule.firstStatus}")
                        Text("Day 7 (+6): ${item.schedule.secondDate.format(displayDateFmt)} — ${item.schedule.secondStatus}")
                        Text("Day 14 (+13): ${item.schedule.thirdDate.format(displayDateFmt)} — ${item.schedule.thirdStatus}")
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onComplete, enabled = canComplete) {
                        Text(if (canComplete) "Mark Revision Complete" else "Not Due Today")
                    }
                    OutlinedButton(onClick = {
                        scope.launch {
                            aiMessage = when (val outcome = aiCoordinator.summarize(item.topic.title, item.topic.bulletPoints, aiMode)) {
                                is AiInferenceOutcome.Success -> outcome.result.summary
                                is AiInferenceOutcome.Unavailable -> outcome.reason
                                is AiInferenceOutcome.Error -> outcome.message
                            }
                        }
                    }) {
                        Text("AI Summary")
                    }
                }
            }
            if (aiMessage != null) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Assistant Note (does not edit your saved notes)", style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.height(4.dp))
                            Text(aiMessage.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTopicScreen(
    item: TopicWithSchedule?,
    onBack: () -> Unit,
    onSave: (String, String, (SaveTopicResult) -> Unit) -> Unit,
    onDelete: () -> Unit
) {
    if (item == null) {
        onBack()
        return
    }
    var title by remember(item.topic.id) { mutableStateOf(item.topic.title) }
    var bullets by remember(item.topic.id) { mutableStateOf(item.topic.bulletPoints) }
    var error by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Edit Topic") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onDelete) {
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
            if (error != null) {
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            }
            Button(onClick = {
                onSave(title, bullets) { res ->
                    when (res) {
                        is SaveTopicResult.Success -> onBack()
                        SaveTopicResult.EmptyFields -> error = "Title and notes are required."
                        SaveTopicResult.DuplicateTitle -> error = "A topic with this title already exists."
                    }
                }
            }) {
                Text("Save Changes")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentMode: AiExecutionMode,
    currentEndpoint: String,
    onBack: () -> Unit,
    onSaveSettings: (AiExecutionMode, String) -> Unit
) {
    var mode by remember { mutableStateOf(currentMode) }
    var endpoint by remember { mutableStateOf(currentEndpoint) }
    var savedNotice by remember { mutableStateOf(false) }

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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("AI Processing Mode (Local-First)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { mode = AiExecutionMode.LOCAL_ONLY }) {
                RadioButton(selected = mode == AiExecutionMode.LOCAL_ONLY, onClick = { mode = AiExecutionMode.LOCAL_ONLY })
                Text("Local on-device only (default, works offline)")
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { mode = AiExecutionMode.PREFER_CLOUD_OFFLOAD }) {
                RadioButton(selected = mode == AiExecutionMode.PREFER_CLOUD_OFFLOAD, onClick = { mode = AiExecutionMode.PREFER_CLOUD_OFFLOAD })
                Text("Optional Cloud AI offload (for lower latency when online)")
            }
            OutlinedTextField(
                value = endpoint,
                onValueChange = { endpoint = it; savedNotice = false },
                label = { Text("Optional HTTPS Cloud AI Server URL") },
                placeholder = { Text("Not required — leave blank for offline-only") },
                singleLine = true,
                enabled = mode == AiExecutionMode.PREFER_CLOUD_OFFLOAD,
                modifier = Modifier.fillMaxWidth()
            )
            Button(onClick = {
                onSaveSettings(mode, endpoint)
                savedNotice = true
            }) {
                Text("Save Settings")
            }
            if (savedNotice) {
                Text("Settings saved locally.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
