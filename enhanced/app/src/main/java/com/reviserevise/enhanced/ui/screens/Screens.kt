package com.reviserevise.enhanced.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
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
import com.reviserevise.enhanced.data.media.ImportImageResult
import com.reviserevise.enhanced.data.media.TopicImageStore
import com.reviserevise.enhanced.data.repository.CompletedRevisionToken
import com.reviserevise.enhanced.data.repository.SaveTopicResult
import com.reviserevise.enhanced.domain.ai.AggregatedDigest
import com.reviserevise.enhanced.domain.ai.CloudAiContract
import com.reviserevise.enhanced.domain.ai.LocalModelCatalog
import com.reviserevise.enhanced.domain.ai.SummaryDigestEngine
import com.reviserevise.enhanced.domain.model.AiExecutionMode
import com.reviserevise.enhanced.domain.model.SummaryStatus
import com.reviserevise.enhanced.domain.model.SummaryStyle
import com.reviserevise.enhanced.domain.model.TopicRevisionBadge
import com.reviserevise.enhanced.domain.model.TopicWithSchedule
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import com.reviserevise.enhanced.ui.components.FullScreenImageViewerDialog
import com.reviserevise.enhanced.ui.components.TopicImageStrip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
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
    DUE_FIRST("Due First")
}

private fun copyPlainText(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun shareTopic(
    context: Context,
    title: String,
    bodyText: String,
    imageUris: ArrayList<Uri>
) {
    val shareIntent = when {
        imageUris.isEmpty() -> Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, bodyText)
        }
        imageUris.size == 1 -> Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, bodyText)
            putExtra(Intent.EXTRA_STREAM, imageUris.first())
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        else -> Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, bodyText)
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, imageUris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
    runCatching {
        context.startActivity(Intent.createChooser(shareIntent, "Share topic"))
    }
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
    onPersistDigestCache: (String, String, String) -> Unit,
    onRefreshDigestCache: (String, List<TopicWithSchedule>) -> AggregatedDigest,
    onGenerateMissingSummaries: (List<TopicWithSchedule>) -> Unit,
    onOpenTopic: (String) -> Unit,
    onOpenManage: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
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
    val addedTodayTopics = remember(topics, today) {
        topics.filter { it.topic.createdDate == today }
    }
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

    val addedTodayDigest = remember(addedTodayTopics) {
        SummaryDigestEngine.aggregateDigest("Today's New Topics", addedTodayTopics)
    }
    val revisionTodayDigest = remember(actionable) {
        SummaryDigestEngine.aggregateDigest("Today's Revisions", actionable)
    }

    var openDigestType by rememberSaveable { mutableStateOf<String?>(null) }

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
        bottomBar = {
            HomeBottomDock(
                totalTopicsCount = topics.size,
                addedDigest = addedTodayDigest,
                revisionDigest = revisionTodayDigest,
                onOpenManage = onOpenManage,
                onOpenAddedDigest = {
                    val key = SummaryDigestEngine.buildScopedStateKey(
                        SummaryDigestEngine.TYPE_ADDED_TODAY,
                        addedTodayTopics
                    )
                    onPersistDigestCache(SummaryDigestEngine.TYPE_ADDED_TODAY, addedTodayDigest.body, key)
                    openDigestType = SummaryDigestEngine.TYPE_ADDED_TODAY
                },
                onOpenRevisionDigest = {
                    val key = SummaryDigestEngine.buildScopedStateKey(
                        SummaryDigestEngine.TYPE_REVISION_TODAY,
                        actionable
                    )
                    onPersistDigestCache(SummaryDigestEngine.TYPE_REVISION_TODAY, revisionTodayDigest.body, key)
                    openDigestType = SummaryDigestEngine.TYPE_REVISION_TODAY
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(16.dp),
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = 0.45f),
                            spotColor = Color.Black.copy(alpha = 0.6f)
                        ),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    shadowElevation = 0.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Today's Snapshot",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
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

            // High-contrast, taller inline topic insertion toggle on the Home screen
            item {
                InlineAddTopicCard(
                    imageStore = imageStore,
                    onSave = { title, bullets, imagePaths, onOutcome ->
                        onAddTopic(title, bullets, imagePaths) { result ->
                            onOutcome(result)
                            if (result is SaveTopicResult.Success) {
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        message = "Topic \"$title\" saved",
                                        duration = SnackbarDuration.Short
                                    )
                                }
                            }
                        }
                    }
                )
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
                                else "No revisions due right now. Add a topic above to build your daily revision habit.",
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
                    val subtitle = buildString {
                        append(RevisionScheduleCalculator.badgeLabel(badge))
                        append(" • Added ")
                        append(item.topic.createdDate.format(displayDateFmt))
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

    openDigestType?.let { digestType ->
        val isAdded = digestType == SummaryDigestEngine.TYPE_ADDED_TODAY
        val targetTopics = if (isAdded) addedTodayTopics else actionable
        val digest = if (isAdded) addedTodayDigest else revisionTodayDigest

        DigestSummaryDialog(
            digest = digest,
            onCopy = {
                copyPlainText(context, digest.title, digest.body)
                scope.launch {
                    snackbarHostState.showSnackbar("AI summary copied", duration = SnackbarDuration.Short)
                }
            },
            onRefresh = {
                onRefreshDigestCache(digestType, targetTopics)
            },
            onGenerateMissing = {
                onGenerateMissingSummaries(targetTopics)
            },
            onDismiss = { openDigestType = null }
        )
    }
}

@Composable
private fun HomeBottomDock(
    totalTopicsCount: Int,
    addedDigest: AggregatedDigest,
    revisionDigest: AggregatedDigest,
    onOpenManage: () -> Unit,
    onOpenAddedDigest: () -> Unit,
    onOpenRevisionDigest: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 18.dp,
                    shape = RoundedCornerShape(16.dp),
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.5f),
                    spotColor = Color.Black.copy(alpha = 0.65f)
                ),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 0.dp,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onOpenManage,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 80.dp)
                        .shadow(
                            elevation = 6.dp,
                            shape = RoundedCornerShape(12.dp),
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = 0.35f),
                            spotColor = Color.Black.copy(alpha = 0.5f)
                        )
                        .semantics { contentDescription = "Browse and manage all $totalTopicsCount saved topics" },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    tonalElevation = 2.dp,
                    shadowElevation = 0.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 10.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Browse All Topics",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (totalTopicsCount == 0) "No topics yet"
                                else "$totalTopicsCount topic(s) • Read & edit",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.width(108.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactDigestDockButton(
                        label = "Added",
                        countText = if (addedDigest.totalCount == 0) "0"
                        else "${addedDigest.readyCount}/${addedDigest.totalCount}",
                        isGenerating = addedDigest.generatingCount > 0,
                        accessibilityLabel = "AI summary for topics added today",
                        onClick = onOpenAddedDigest
                    )
                    CompactDigestDockButton(
                        label = "Revisions",
                        countText = if (revisionDigest.totalCount == 0) "0"
                        else "${revisionDigest.readyCount}/${revisionDigest.totalCount}",
                        isGenerating = revisionDigest.generatingCount > 0,
                        accessibilityLabel = "AI summary for today's revisions",
                        onClick = onOpenRevisionDigest
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactDigestDockButton(
    label: String,
    countText: String,
    isGenerating: Boolean,
    accessibilityLabel: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .shadow(
                elevation = 6.dp,
                shape = RoundedCornerShape(10.dp),
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.35f),
                spotColor = Color.Black.copy(alpha = 0.5f)
            )
            .semantics { contentDescription = "$accessibilityLabel ($countText)" },
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        tonalElevation = 2.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isGenerating) {
                CircularProgressIndicator(
                    strokeWidth = 1.5.dp,
                    modifier = Modifier.size(12.dp),
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            } else {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = if (isGenerating) "..." else countText,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun DigestSummaryDialog(
    digest: AggregatedDigest,
    onCopy: () -> Unit,
    onRefresh: () -> Unit,
    onGenerateMissing: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(digest.title, modifier = Modifier.weight(1f))
                Row {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh summary")
                    }
                    IconButton(onClick = onCopy) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy AI summary")
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (digest.totalCount > 0) {
                    Text(
                        text = "${digest.readyCount}/${digest.totalCount} topic(s) summarized",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = digest.body,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (digest.missingTopicIds.isNotEmpty()) {
                    OutlinedButton(onClick = onGenerateMissing) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Generate Missing (${digest.missingTopicIds.size})")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun StatBlock(label: String, value: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun InlineAddTopicCard(
    imageStore: TopicImageStore,
    onSave: (String, String, List<String>, (SaveTopicResult) -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf("") }
    var content by rememberSaveable { mutableStateOf("") }
    var imagePaths by rememberSaveable(stateSaver = stringListSaver) { mutableStateOf(emptyList()) }
    var isImportingImage by remember { mutableStateOf(false) }
    var importProgressLabel by remember { mutableStateOf("Attaching...") }
    var pendingCameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            isImportingImage = true
            error = null
            scope.launch {
                val addedPaths = mutableListOf<String>()
                var lastError: String? = null
                uris.forEachIndexed { idx, uri ->
                    importProgressLabel = if (uris.size > 1) {
                        "Attaching ${idx + 1}/${uris.size}..."
                    } else {
                        "Attaching..."
                    }
                    when (val result = imageStore.importFromUri(uri)) {
                        is ImportImageResult.Success -> addedPaths.add(result.path)
                        is ImportImageResult.Error -> lastError = result.reason
                    }
                }
                if (addedPaths.isNotEmpty()) {
                    imagePaths = imagePaths + addedPaths
                }
                if (lastError != null) {
                    error = if (uris.size > 1) {
                        "Attached ${addedPaths.size}/${uris.size} images. $lastError"
                    } else {
                        lastError
                    }
                }
                importProgressLabel = "Attaching..."
                isImportingImage = false
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val tempFile = pendingCameraPath?.let { File(it) }
        val capturedUri = pendingCameraUri ?: tempFile?.let { Uri.fromFile(it) }
        pendingCameraUri = null
        pendingCameraPath = null
        if (success && capturedUri != null) {
            isImportingImage = true
            error = null
            scope.launch {
                when (val result = imageStore.importFromUri(capturedUri)) {
                    is ImportImageResult.Success -> imagePaths = imagePaths + result.path
                    is ImportImageResult.Error -> error = result.reason
                }
                tempFile?.delete()
                isImportingImage = false
            }
        } else {
            tempFile?.delete()
        }
    }

    val resetComposer: (Boolean) -> Unit = { deleteImages ->
        if (deleteImages && imagePaths.isNotEmpty()) {
            val toDelete = imagePaths
            scope.launch { imageStore.deleteFiles(toDelete) }
        }
        title = ""
        content = ""
        imagePaths = emptyList()
        error = null
        isExpanded = false
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (isExpanded) 3.dp else 1.dp,
        shadowElevation = if (isExpanded) 4.dp else 2.dp,
        border = BorderStroke(
            width = 1.5.dp,
            color = if (isExpanded) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            }
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .clickable {
                        if (!isImportingImage) isExpanded = !isExpanded
                    }
                    .heightIn(min = 68.dp)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Add New Topic",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = if (isExpanded) "Fill in details below and tap Save" else "Toggle to add a topic & images",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                    )
                }
                Switch(
                    checked = isExpanded,
                    enabled = !isImportingImage,
                    onCheckedChange = { isExpanded = it }
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; error = null },
                        label = { Text("Topic title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it; error = null },
                        label = { Text("Points to remember") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            enabled = !isImportingImage,
                            onClick = {
                                val target = imageStore.createCameraCaptureUri()
                                if (target == null) {
                                    error = "Could not open camera storage."
                                } else {
                                    pendingCameraPath = target.first.absolutePath
                                    pendingCameraUri = target.second
                                    cameraLauncher.launch(target.second)
                                }
                            }
                        ) {
                            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Camera")
                        }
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
                                Text(importProgressLabel)
                            } else {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Gallery")
                            }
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = !isImportingImage,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onSave(title, content, imagePaths) { result ->
                                    when (result) {
                                        is SaveTopicResult.Success -> resetComposer(false)
                                        SaveTopicResult.EmptyFields -> error = "Topic title and content are required."
                                        SaveTopicResult.DuplicateTitle -> error = "A topic with this title already exists."
                                    }
                                }
                            }
                        ) {
                            Text("Save Topic")
                        }
                        TextButton(
                            enabled = !isImportingImage,
                            onClick = { resetComposer(true) }
                        ) {
                            Text("Clear")
                        }
                    }
                }
            }
        }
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
fun ManageTopicsScreen(
    topics: List<TopicWithSchedule>,
    completedTodayIds: Set<String>,
    pinnedIds: Set<String>,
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
            TopicSortOrder.DUE_FIRST -> filtered.sortedWith(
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
                label = { Text("Search topic title or content") },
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
                        val isPinned = item.topic.id in pinnedIds
                        val imgSuffix = if (item.imagePaths.isNotEmpty()) " • ${item.imagePaths.size} image(s)" else ""
                        val pinSuffix = if (isPinned) " • Pinned" else ""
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
                                        "${RevisionScheduleCalculator.badgeLabel(badge)} • Added ${item.topic.createdDate.format(displayDateFmt)}$pinSuffix$imgSuffix",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (badge == TopicRevisionBadge.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isPinned) {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = "Pinned to widget",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp).padding(end = 4.dp)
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
                "Recover deleted topics here. Attached images are removed from device storage when a topic is deleted.",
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
    completedTodayIds: Set<String>,
    today: LocalDate,
    imageStore: TopicImageStore,
    isPinned: Boolean,
    isActivelyGenerating: Boolean,
    summaryFeedback: String?,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onTogglePin: () -> Boolean,
    onComplete: () -> Unit,
    onGenerateSummary: () -> Unit,
    onCancelSummary: () -> Unit,
    onClearSummary: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var showShareDialog by remember { mutableStateOf(false) }

    val isGenerating = isActivelyGenerating || item?.topic?.summaryStatus == SummaryStatus.GENERATING

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    title = {
                        Text(
                            text = item?.topic?.title ?: "Topic",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        if (item != null) {
                            IconButton(onClick = {
                                val nowPinned = onTogglePin()
                                scope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar(
                                        message = if (nowPinned) "Pinned to home widget" else "Unpinned from home widget",
                                        duration = SnackbarDuration.Short
                                    )
                                }
                            }) {
                                Icon(
                                    imageVector = if (isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = if (isPinned) "Unpin from widget" else "Pin to widget",
                                    tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(onClick = { showShareDialog = true }) {
                                Icon(Icons.Default.Share, contentDescription = "Share topic")
                            }
                            IconButton(onClick = onEdit) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit topic")
                            }
                        }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))
            }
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Habit-focused metadata strip: ONLY status pill and insertion date chip
            item {
                val isOverdue = badge == TopicRevisionBadge.OVERDUE
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isOverdue) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (isOverdue) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                        border = BorderStroke(
                            1.dp,
                            if (isOverdue) MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        )
                    ) {
                        Text(
                            text = RevisionScheduleCalculator.badgeLabel(badge),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = "Added ${item.topic.createdDate.format(displayDateFmt)}",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Primary reading surface: elevated Topic Content card with tinted header strip & Copy button
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = 8.dp,
                            shape = RoundedCornerShape(16.dp),
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = 0.35f),
                            spotColor = Color.Black.copy(alpha = 0.5f)
                        ),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    shadowElevation = 0.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                                .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Topic Content",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            IconButton(onClick = {
                                val textOnly = "${item.topic.title.trim()}\n\n${item.topic.bulletPoints.trim()}"
                                copyPlainText(context, item.topic.title, textOnly)
                                scope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar("Topic content copied", duration = SnackbarDuration.Short)
                                }
                            }) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy topic content",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                        Text(
                            text = item.topic.bulletPoints,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            if (item.imagePaths.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Attached Images (${item.imagePaths.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tap to zoom & add caption",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TopicImageStrip(
                                imagePaths = item.imagePaths,
                                imageStore = imageStore,
                                onImageClick = { viewerIndex = it }
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onComplete,
                        enabled = canComplete,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                    ) {
                        Text(if (canComplete) "Mark Revision Complete" else "Not Due Today")
                    }
                    if (isGenerating) {
                        FilledTonalButton(
                            onClick = onCancelSummary,
                            modifier = Modifier.heightIn(min = 44.dp)
                        ) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel")
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onGenerateSummary,
                            modifier = Modifier.heightIn(min = 44.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("AI Summary")
                        }
                    }
                }
            }

            val savedSummary = item.topic.summaryText
            val hasSummaryCard = !savedSummary.isNullOrBlank() || isGenerating || !summaryFeedback.isNullOrBlank()
            if (hasSummaryCard) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(
                                elevation = 5.dp,
                                shape = RoundedCornerShape(16.dp),
                                clip = false,
                                ambientColor = Color.Black.copy(alpha = 0.25f),
                                spotColor = Color.Black.copy(alpha = 0.4f)
                            ),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shadowElevation = 0.dp,
                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val updatedLabel = item.topic.summaryUpdatedDate?.let { " • ${it.format(displayDateFmt)}" }.orEmpty()
                                val header = if (isGenerating) {
                                    "AI Summary — Generating..."
                                } else {
                                    "AI Summary$updatedLabel"
                                }
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = header,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                if (!savedSummary.isNullOrBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = {
                                            val summaryCopy = buildString {
                                                append(savedSummary.trim())
                                                if (!item.topic.assignments.isNullOrBlank()) {
                                                    append("\n\nUpcoming Assignments:\n")
                                                    append(item.topic.assignments.trim())
                                                }
                                                if (!item.topic.pendingTasks.isNullOrBlank()) {
                                                    append("\n\nPending Tasks:\n")
                                                    append(item.topic.pendingTasks.trim())
                                                }
                                                if (!item.topic.subjects.isNullOrBlank()) {
                                                    append("\n\nSubjects:\n")
                                                    append(item.topic.subjects.trim())
                                                }
                                            }
                                            copyPlainText(context, "${item.topic.title} — AI Summary", summaryCopy)
                                            scope.launch {
                                                snackbarHostState.currentSnackbarData?.dismiss()
                                                snackbarHostState.showSnackbar("AI summary copied", duration = SnackbarDuration.Short)
                                            }
                                        }) {
                                            Icon(
                                                imageVector = Icons.Default.ContentCopy,
                                                contentDescription = "Copy AI summary",
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                        TextButton(onClick = onClearSummary) {
                                            Text("Clear")
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.16f))
                            if (isGenerating && savedSummary.isNullOrBlank()) {
                                Text(
                                    "Running in the background — you can switch screens while this finishes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                )
                            } else if (!savedSummary.isNullOrBlank()) {
                                Text(savedSummary, style = MaterialTheme.typography.bodyMedium)
                                if (!item.topic.assignments.isNullOrBlank()) {
                                    Text("Upcoming Assignments", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Text(item.topic.assignments, style = MaterialTheme.typography.bodySmall)
                                }
                                if (!item.topic.pendingTasks.isNullOrBlank()) {
                                    Text("Pending Tasks", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Text(item.topic.pendingTasks, style = MaterialTheme.typography.bodySmall)
                                }
                                if (!item.topic.subjects.isNullOrBlank()) {
                                    Text("Subjects Covered", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Text(item.topic.subjects, style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    "Read-only summary (never edits your saved topic content).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f)
                                )
                            } else if (!summaryFeedback.isNullOrBlank()) {
                                Text(
                                    summaryFeedback,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (item != null && showShareDialog) {
        var includeImages by remember { mutableStateOf(item.imagePaths.isNotEmpty()) }
        AlertDialog(
            onDismissRequest = { showShareDialog = false },
            title = { Text("Share Topic") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Share \"${item.topic.title}\" and its content with another app.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (item.imagePaths.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { includeImages = !includeImages },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = includeImages,
                                onCheckedChange = { includeImages = it }
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Include attached images (${item.imagePaths.size})",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    } else {
                        Text(
                            "No images attached to this topic (text only).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val shareText = "${item.topic.title.trim()}\n\n${item.topic.bulletPoints.trim()}"
                    val uris = if (includeImages && item.imagePaths.isNotEmpty()) {
                        imageStore.getShareableImageUris(item.imagePaths)
                    } else {
                        ArrayList()
                    }
                    shareTopic(context, item.topic.title, shareText, uris)
                    showShareDialog = false
                }) {
                    Text("Share")
                }
            },
            dismissButton = {
                TextButton(onClick = { showShareDialog = false }) { Text("Cancel") }
            }
        )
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
    var importProgressLabel by remember { mutableStateOf("Attaching...") }
    var pendingCameraPath by rememberSaveable(item.topic.id) { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            isImportingImage = true
            error = null
            scope.launch {
                val addedPaths = mutableListOf<String>()
                var lastError: String? = null
                uris.forEachIndexed { idx, uri ->
                    importProgressLabel = if (uris.size > 1) {
                        "Attaching ${idx + 1}/${uris.size}..."
                    } else {
                        "Attaching..."
                    }
                    when (val result = imageStore.importFromUri(uri)) {
                        is ImportImageResult.Success -> addedPaths.add(result.path)
                        is ImportImageResult.Error -> lastError = result.reason
                    }
                }
                if (addedPaths.isNotEmpty()) {
                    imagePaths = imagePaths + addedPaths
                    newlyAddedPaths = newlyAddedPaths + addedPaths
                }
                if (lastError != null) {
                    error = if (uris.size > 1) {
                        "Attached ${addedPaths.size}/${uris.size} images. $lastError"
                    } else {
                        lastError
                    }
                }
                importProgressLabel = "Attaching..."
                isImportingImage = false
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val tempFile = pendingCameraPath?.let { File(it) }
        val capturedUri = pendingCameraUri ?: tempFile?.let { Uri.fromFile(it) }
        pendingCameraUri = null
        pendingCameraPath = null
        if (success && capturedUri != null) {
            isImportingImage = true
            error = null
            scope.launch {
                when (val result = imageStore.importFromUri(capturedUri)) {
                    is ImportImageResult.Success -> {
                        imagePaths = imagePaths + result.path
                        newlyAddedPaths = newlyAddedPaths + result.path
                    }
                    is ImportImageResult.Error -> error = result.reason
                }
                tempFile?.delete()
                isImportingImage = false
            }
        } else {
            tempFile?.delete()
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
                label = { Text("Topic title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = bullets,
                onValueChange = { bullets = it; error = null },
                label = { Text("Points to remember") },
                minLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = !isImportingImage,
                    onClick = {
                        val target = imageStore.createCameraCaptureUri()
                        if (target == null) {
                            error = "Could not open camera storage."
                        } else {
                            pendingCameraPath = target.first.absolutePath
                            pendingCameraUri = target.second
                            cameraLauncher.launch(target.second)
                        }
                    }
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Camera")
                }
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
                        Text(importProgressLabel)
                    } else {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Gallery")
                    }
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
                            SaveTopicResult.EmptyFields -> error = "Topic title and content are required."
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
                Text("\"${item.topic.title}\" can be recovered later from Deleted Topics. Attached image files will be removed from device storage.")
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
    currentAutoSummarize: Boolean,
    currentSummaryStyle: SummaryStyle,
    currentRemindersEnabled: Boolean,
    currentReminderHour: Int,
    currentReminderMinute: Int,
    deletedCount: Int,
    modelManager: LocalModelManager,
    cloudProvider: RemoteCloudAiProvider,
    onBack: () -> Unit,
    onOpenDeleted: () -> Unit,
    onSaveSettings: (AiExecutionMode, String) -> Unit,
    onSaveAutoSummarize: (Boolean) -> Unit,
    onSaveSummaryStyle: (SummaryStyle) -> Unit,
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
    var autoSummarize by remember { mutableStateOf(currentAutoSummarize) }
    var summaryStyle by remember { mutableStateOf(currentSummaryStyle) }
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
                        "AI summaries are strictly read-only and never overwrite your saved topic content.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Text("AI Summary Preferences", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-summarize on save/edit", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Queues a background AI summary whenever you add or edit a topic. Runs while the app is open.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = autoSummarize,
                            onCheckedChange = {
                                autoSummarize = it
                                onSaveAutoSummarize(it)
                            }
                        )
                    }
                    HorizontalDivider()
                    Text("Summary Style", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    SummaryStyle.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    summaryStyle = option
                                    onSaveSummaryStyle(option)
                                },
                            verticalAlignment = Alignment.Top
                        ) {
                            RadioButton(
                                selected = summaryStyle == option,
                                onClick = {
                                    summaryStyle = option
                                    onSaveSummaryStyle(option)
                                }
                            )
                            Column(modifier = Modifier.weight(1f).padding(top = 10.dp)) {
                                Text(option.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    option.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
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
                "Exports saved topics, AI summaries, and revision states as JSON using Android's file picker. Images stay stored safely on-device.",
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
                        "Local-first & offline-ready: your topics, images, revision states, and optional GGUF models stay strictly on this device with no account or tracking.",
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
            text = { Text("Remove \"$fileName\" from app storage to free up space? Your saved topics will not be affected.") },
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
