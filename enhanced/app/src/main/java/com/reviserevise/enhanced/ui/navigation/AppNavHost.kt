package com.reviserevise.enhanced.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.reviserevise.enhanced.MindReminderApp
import com.reviserevise.enhanced.background.NotificationHelper
import com.reviserevise.enhanced.data.backup.LocalBackupManager
import com.reviserevise.enhanced.data.backup.ParseBackupResult
import com.reviserevise.enhanced.data.repository.SaveTopicResult
import com.reviserevise.enhanced.domain.ai.SummaryDigestEngine
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import com.reviserevise.enhanced.ui.screens.DashboardScreen
import com.reviserevise.enhanced.ui.screens.DeletedTopicsScreen
import com.reviserevise.enhanced.ui.screens.EditTopicScreen
import com.reviserevise.enhanced.ui.screens.ManageTopicsScreen
import com.reviserevise.enhanced.ui.screens.ReadTopicScreen
import com.reviserevise.enhanced.ui.screens.SettingsScreen
import com.reviserevise.enhanced.widget.RevisionWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private object Routes {
    const val DASHBOARD = "dashboard"
    const val MANAGE = "manage"
    const val DELETED = "deleted"
    const val SETTINGS = "settings"
    const val READ = "read/{topicId}"
    const val EDIT = "edit/{topicId}"
    fun read(topicId: String) = "read/$topicId"
    fun edit(topicId: String) = "edit/$topicId"
}

@Composable
fun AppNavHost(app: MindReminderApp) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val allTopics by app.repository.observeAllTopics().collectAsState(initial = emptyList())
    val deletedTopics by app.repository.observeDeletedTopics().collectAsState(initial = emptyList())
    val pinnedIds by app.pinnedTopicIds.collectAsState()
    val activeGeneratingTopicId by app.activeGeneratingTopicId.collectAsState()
    val summaryFeedbackByTopic by app.summaryFeedbackByTopic.collectAsState()
    var today by remember { mutableStateOf(LocalDate.now()) }
    val completedTodayIds by app.repository.observeCompletedTodayTopicIds(today).collectAsState(initial = emptySet())

    // Refresh current calendar day and overdue rollovers whenever the app returns to foreground
    // (fixes stale "today" if the process stayed alive past midnight).
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val now = LocalDate.now()
                today = now
                scope.launch {
                    app.repository.refreshOverdueStatuses(now)
                    RevisionWidgetProvider.refreshAll(app)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val safePopFrom: (String) -> Unit = { expectedRoute ->
        if (navController.currentDestination?.route == expectedRoute &&
            navController.previousBackStackEntry != null
        ) {
            navController.popBackStack()
        }
    }

    LaunchedEffect(today) {
        app.repository.refreshOverdueStatuses(today)
    }

    NavHost(navController = navController, startDestination = Routes.DASHBOARD) {
        composable(Routes.DASHBOARD) {
            DashboardScreen(
                topics = allTopics,
                completedTodayIds = completedTodayIds,
                today = today,
                imageStore = app.imageStore,
                onAddTopic = { title, bullets, imagePaths, onResult ->
                    scope.launch {
                        val res = app.repository.createTopic(title, bullets, today, imagePaths)
                        if (res is SaveTopicResult.Success) {
                            RevisionWidgetProvider.refreshAll(app)
                            if (app.isAutoSummarizeEnabled()) {
                                app.enqueueTopicSummary(res.topicId, title, bullets, today)
                            }
                        }
                        onResult(res)
                    }
                },
                onCompleteTopic = { topicId, onCompleted ->
                    scope.launch {
                        val token = app.repository.completeNextRevisionWithUndo(topicId, today)
                        if (token != null) {
                            RevisionWidgetProvider.refreshAll(app)
                            onCompleted(token)
                        }
                    }
                },
                onUndoCompletion = { token ->
                    scope.launch {
                        app.repository.undoCompletedRevision(token, today)
                        RevisionWidgetProvider.refreshAll(app)
                    }
                },
                onPersistDigestCache = { type, text, stateKey ->
                    scope.launch(Dispatchers.IO) {
                        app.repository.saveCachedDigest(type, text, stateKey, today)
                    }
                },
                onRefreshDigestCache = { type, targetTopics ->
                    val digest = SummaryDigestEngine.aggregateDigest(
                        title = if (type == SummaryDigestEngine.TYPE_ADDED_TODAY) "Today's New Topics" else "Today's Revisions",
                        targetTopics = targetTopics
                    )
                    val stateKey = SummaryDigestEngine.buildScopedStateKey(type, targetTopics)
                    scope.launch(Dispatchers.IO) {
                        app.repository.saveCachedDigest(type, digest.body, stateKey, today)
                    }
                    digest
                },
                onGenerateMissingSummaries = { targetTopics ->
                    app.enqueueMissingSummaries(targetTopics, today)
                },
                onOpenTopic = { topicId -> navController.navigate(Routes.read(topicId)) },
                onOpenManage = { navController.navigate(Routes.MANAGE) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) }
            )
        }

        composable(Routes.MANAGE) {
            ManageTopicsScreen(
                topics = allTopics,
                completedTodayIds = completedTodayIds,
                pinnedIds = pinnedIds,
                deletedCount = deletedTopics.size,
                today = today,
                onBack = { safePopFrom(Routes.MANAGE) },
                onOpenTopic = { topicId -> navController.navigate(Routes.read(topicId)) },
                onOpenDeleted = { navController.navigate(Routes.DELETED) }
            )
        }

        composable(Routes.DELETED) {
            DeletedTopicsScreen(
                deletedTopics = deletedTopics,
                onBack = { safePopFrom(Routes.DELETED) },
                onRestore = { deleted, onResult ->
                    scope.launch {
                        val res = app.repository.restoreDeletedTopic(deleted, today)
                        if (res is SaveTopicResult.Success) {
                            RevisionWidgetProvider.refreshAll(app)
                        }
                        onResult(res)
                    }
                },
                onDeleteForever = { topicId ->
                    scope.launch {
                        app.repository.permanentlyDeleteFromTrash(topicId)
                    }
                }
            )
        }

        composable(
            route = Routes.READ,
            arguments = listOf(navArgument("topicId") { type = NavType.StringType })
        ) { entry ->
            val topicId = entry.arguments?.getString("topicId").orEmpty()
            val item = allTopics.firstOrNull { it.topic.id == topicId }
            val isPinned = topicId in pinnedIds
            val isActivelyGenerating = activeGeneratingTopicId == topicId
            val summaryFeedback = summaryFeedbackByTopic[topicId]

            ReadTopicScreen(
                item = item,
                completedTodayIds = completedTodayIds,
                today = today,
                imageStore = app.imageStore,
                isPinned = isPinned,
                isActivelyGenerating = isActivelyGenerating,
                summaryFeedback = summaryFeedback,
                onBack = { safePopFrom(Routes.READ) },
                onEdit = { navController.navigate(Routes.edit(topicId)) },
                onTogglePin = { app.togglePinTopic(topicId) },
                onComplete = {
                    scope.launch {
                        app.repository.completeNextRevision(topicId, today)
                        RevisionWidgetProvider.refreshAll(app)
                    }
                },
                onGenerateSummary = {
                    item?.let {
                        app.enqueueTopicSummary(it.topic.id, it.topic.title, it.topic.bulletPoints, today)
                    }
                },
                onCancelSummary = {
                    app.cancelTopicSummary(topicId)
                },
                onClearSummary = {
                    app.clearSummaryFeedback(topicId)
                    scope.launch {
                        app.repository.clearTopicSummary(topicId)
                    }
                }
            )
        }

        composable(
            route = Routes.EDIT,
            arguments = listOf(navArgument("topicId") { type = NavType.StringType })
        ) { entry ->
            val topicId = entry.arguments?.getString("topicId").orEmpty()
            val item = allTopics.firstOrNull { it.topic.id == topicId }
            EditTopicScreen(
                item = item,
                imageStore = app.imageStore,
                onBack = { safePopFrom(Routes.EDIT) },
                onSave = { title, bullets, updatedPaths, removedPaths, onResult ->
                    scope.launch {
                        val res = app.repository.updateTopic(topicId, title, bullets, updatedPaths)
                        if (res is SaveTopicResult.Success) {
                            app.cleanupDeletedTopicArtifacts(removedPaths)
                            if (app.isAutoSummarizeEnabled()) {
                                app.enqueueTopicSummary(topicId, title, bullets, today)
                            }
                        }
                        onResult(res)
                    }
                },
                onDelete = {
                    scope.launch {
                        val orphaned = withContext(Dispatchers.IO) {
                            app.repository.deleteTopicWithUndoSnapshot(topicId)
                        }
                        if (navController.currentDestination?.route == Routes.EDIT) {
                            navController.popBackStack(Routes.DASHBOARD, inclusive = false)
                        }
                        app.cleanupDeletedTopicArtifacts(orphaned, deletedTopicId = topicId)
                    }
                }
            )
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                currentMode = app.getAiExecutionMode(),
                currentEndpoint = app.getOptionalCloudEndpoint().orEmpty(),
                currentAutoSummarize = app.isAutoSummarizeEnabled(),
                currentSummaryStyle = app.getSummaryStyle(),
                currentRemindersEnabled = app.areRemindersEnabled(),
                currentReminderHour = app.getReminderHour(),
                currentReminderMinute = app.getReminderMinute(),
                deletedCount = deletedTopics.size,
                modelManager = app.modelManager,
                cloudProvider = app.cloudProvider,
                onBack = { safePopFrom(Routes.SETTINGS) },
                onOpenDeleted = { navController.navigate(Routes.DELETED) },
                onSaveSettings = { mode, endpoint ->
                    app.setAiExecutionMode(mode)
                    app.setOptionalCloudEndpoint(endpoint)
                },
                onSaveAutoSummarize = { enabled ->
                    app.setAutoSummarizeEnabled(enabled)
                },
                onSaveSummaryStyle = { style ->
                    app.setSummaryStyle(style)
                },
                onSaveReminderSettings = { enabled, hour, minute ->
                    app.setReminderSettings(enabled, hour, minute)
                },
                onBuildBackupJson = {
                    withContext(Dispatchers.IO) {
                        val topics = app.repository.getAllTopics()
                        LocalBackupManager.serializeToJson(topics, today.toString()) to topics.size
                    }
                },
                onRestoreBackupJson = { json ->
                    when (val parsed = LocalBackupManager.parseFromJson(json)) {
                        is ParseBackupResult.Error -> parsed.message
                        is ParseBackupResult.Success -> {
                            val summary = app.repository.restoreFromBackup(parsed.records, today)
                            RevisionWidgetProvider.refreshAll(app)
                            "Restored ${summary.restoredCount} topic(s), skipped ${summary.skippedDuplicateCount} duplicate(s)."
                        }
                    }
                },
                onSeedDebugTopics = {
                    val added = app.repository.seedDebugWidgetTestTopics(today)
                    RevisionWidgetProvider.refreshAll(app)
                    added
                },
                onClearDebugTopics = {
                    val removed = app.repository.clearDebugWidgetTestTopics()
                    RevisionWidgetProvider.refreshAll(app)
                    removed
                },
                onSendTestNotification = {
                    withContext(Dispatchers.IO) {
                        NotificationHelper.createChannel(app)
                        app.repository.refreshOverdueStatuses(today)
                        val topics = app.repository.getAllTopics()
                        val completedIds = app.database.scheduleDao().getCompletedTopicIdsForDate(today.toString()).toSet()
                        val stats = RevisionScheduleCalculator.computeDashboardStats(
                            topics.map { it.schedule },
                            today,
                            completedIds
                        )
                        val dueTitles = topics
                            .filter {
                                RevisionScheduleCalculator.isOverdue(it.schedule, today) ||
                                    RevisionScheduleCalculator.isDueToday(it.schedule, today)
                            }
                            .map { it.topic.title }
                        if (dueTitles.isEmpty()) {
                            "No due or overdue topics right now. Tap \"Insert 3 Due Topics\" first."
                        } else {
                            val posted = NotificationHelper.showDailyDigest(
                                context = app,
                                dueCount = stats.dueTodayCount,
                                overdueCount = stats.overdueCount,
                                titles = dueTitles
                            )
                            if (posted) {
                                "Notification posted! Pull down your notification shade to inspect it."
                            } else {
                                "Could not post notification. Enable notification permission in Android Settings first."
                            }
                        }
                    }
                },
                onReleaseModel = { fileName ->
                    app.llamaBridge.releaseModel(fileName)
                }
            )
        }
    }
}
