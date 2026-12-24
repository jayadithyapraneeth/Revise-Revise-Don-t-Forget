package com.reviserevise.enhanced.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import com.reviserevise.enhanced.MainActivity
import com.reviserevise.enhanced.MindReminderApp
import com.reviserevise.enhanced.R
import com.reviserevise.enhanced.data.local.EnhancedRevisionDatabase
import com.reviserevise.enhanced.data.repository.TopicRepository
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Fixes original widget defects and adds pinned-topic mode + text-only copy:
 * - Shows BOTH overdue and due-today uncompleted topics in DUE mode
 * - Switches to user-pinned topics when tapping the Pin icon
 * - Copies the currently displayed topic's text only (works in both DUE and PINNED modes)
 * - Uses goAsync() so Room queries complete safely off the main thread
 * - Hides Prev/Next buttons and clears stale PendingIntents when <= 1 item exists
 * - Cleans up per-widget SharedPreferences when widgets are removed from the home screen
 */
class RevisionWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                for (widgetId in appWidgetIds) {
                    updateSingle(context, appWidgetManager, widgetId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action != ACTION_NEXT &&
            action != ACTION_PREVIOUS &&
            action != ACTION_TOGGLE_PIN_MODE &&
            action != ACTION_COPY
        ) return

        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        val prefs = context.getSharedPreferences(widgetPrefsName(widgetId), Context.MODE_PRIVATE)
        when (action) {
            ACTION_NEXT, ACTION_PREVIOUS -> {
                val delta = if (action == ACTION_NEXT) 1 else -1
                prefs.edit().putInt(KEY_INDEX, prefs.getInt(KEY_INDEX, 0) + delta).apply()
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        updateSingle(context, AppWidgetManager.getInstance(context), widgetId)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            ACTION_TOGGLE_PIN_MODE -> {
                val currentMode = loadMode(prefs)
                val nextMode = if (currentMode == WidgetMode.DUE) WidgetMode.PINNED else WidgetMode.DUE
                prefs.edit()
                    .putString(KEY_MODE, nextMode.name)
                    .putInt(KEY_INDEX, 0)
                    .apply()
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        updateSingle(context, AppWidgetManager.getInstance(context), widgetId)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            ACTION_COPY -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val db = EnhancedRevisionDatabase.getInstance(context)
                        val repo = TopicRepository(db)
                        val today = LocalDate.now()
                        val mode = loadMode(prefs)
                        val items = loadItemsForMode(context, repo, mode, today)
                        if (items.isNotEmpty()) {
                            val index = RevisionWidgetState.wrapIndex(prefs.getInt(KEY_INDEX, 0), items.size)
                            val item = items[index]
                            val copyText = RevisionWidgetState.formatCopyText(item)
                            Handler(Looper.getMainLooper()).post {
                                runCatching {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText(item.topic.title, copyText))
                                    Toast.makeText(context, "Topic copied", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        for (widgetId in appWidgetIds) {
            context.deleteSharedPreferences(widgetPrefsName(widgetId))
        }
    }

    companion object {
        private const val ACTION_NEXT = "com.reviserevise.enhanced.ACTION_NEXT"
        private const val ACTION_PREVIOUS = "com.reviserevise.enhanced.ACTION_PREVIOUS"
        private const val ACTION_TOGGLE_PIN_MODE = "com.reviserevise.enhanced.ACTION_TOGGLE_PIN_MODE"
        private const val ACTION_COPY = "com.reviserevise.enhanced.ACTION_COPY"
        private const val EXTRA_WIDGET_ID = "extra_widget_id"
        private const val KEY_INDEX = "current_index"
        private const val KEY_MODE = "widget_mode"

        private fun widgetPrefsName(widgetId: Int) = "widget_state_$widgetId"

        private fun loadMode(prefs: android.content.SharedPreferences): WidgetMode {
            val raw = prefs.getString(KEY_MODE, WidgetMode.DUE.name)
            return runCatching { WidgetMode.valueOf(raw.orEmpty()) }.getOrDefault(WidgetMode.DUE)
        }

        private suspend fun loadItemsForMode(
            context: Context,
            repo: TopicRepository,
            mode: WidgetMode,
            today: LocalDate
        ) = when (mode) {
            WidgetMode.DUE -> RevisionWidgetState.filterActionable(repo.getAllTopics(), today)
            WidgetMode.PINNED -> {
                val appPrefs = context.getSharedPreferences(MindReminderApp.PREFS_NAME, Context.MODE_PRIVATE)
                val pinnedIds = appPrefs.getStringSet(MindReminderApp.KEY_PINNED_TOPIC_IDS, emptySet())
                    ?.toSet()
                    .orEmpty()
                RevisionWidgetState.filterPinned(repo.getAllTopics(), pinnedIds)
            }
        }

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, RevisionWidgetProvider::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch {
                for (id in ids) updateSingle(context, manager, id)
            }
        }

        private suspend fun updateSingle(
            context: Context,
            appWidgetManager: AppWidgetManager,
            widgetId: Int
        ) {
            val db = EnhancedRevisionDatabase.getInstance(context)
            val repo = TopicRepository(db)
            val today = LocalDate.now()
            val prefs = context.getSharedPreferences(widgetPrefsName(widgetId), Context.MODE_PRIVATE)
            val mode = loadMode(prefs)
            val items = loadItemsForMode(context, repo, mode, today)

            val views = RemoteViews(context.packageName, R.layout.revision_widget)
            val openAppIntent = PendingIntent.getActivity(
                context,
                widgetId,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppIntent)
            views.setOnClickPendingIntent(R.id.widget_pin_toggle, actionPendingIntent(context, ACTION_TOGGLE_PIN_MODE, widgetId, 3))
            views.setInt(R.id.widget_pin_toggle, "setImageAlpha", if (mode == WidgetMode.PINNED) 255 else 115)

            val showNav = RevisionWidgetState.showNavigationControls(items.size)
            val navVisibility = if (showNav) View.VISIBLE else View.GONE
            views.setViewVisibility(R.id.widget_prev, navVisibility)
            views.setViewVisibility(R.id.widget_next, navVisibility)

            if (items.isEmpty()) {
                if (mode == WidgetMode.PINNED) {
                    views.setTextViewText(R.id.widget_badge, "Pinned")
                    views.setTextViewText(R.id.widget_counter, "0/0")
                    views.setTextViewText(R.id.widget_title, "No pinned topics")
                    views.setTextViewText(R.id.widget_body, "Open any topic and tap the pin icon to keep it here.")
                } else {
                    views.setTextViewText(R.id.widget_badge, "Caught up")
                    views.setTextViewText(R.id.widget_counter, "0/0")
                    views.setTextViewText(R.id.widget_title, "All caught up")
                    views.setTextViewText(R.id.widget_body, "No due or overdue revisions right now.")
                }
                views.setViewVisibility(R.id.widget_copy, View.GONE)
                views.setOnClickPendingIntent(R.id.widget_copy, null)
                views.setOnClickPendingIntent(R.id.widget_prev, null)
                views.setOnClickPendingIntent(R.id.widget_next, null)
            } else {
                val index = RevisionWidgetState.wrapIndex(prefs.getInt(KEY_INDEX, 0), items.size)
                prefs.edit().putInt(KEY_INDEX, index).apply()

                val item = items[index]
                val badgeText = if (mode == WidgetMode.PINNED) {
                    "Pinned"
                } else {
                    val badge = RevisionScheduleCalculator.badgeFor(item.schedule, today)
                    RevisionScheduleCalculator.badgeLabel(badge)
                }
                views.setTextViewText(R.id.widget_badge, badgeText)
                views.setTextViewText(R.id.widget_counter, "${index + 1}/${items.size}")
                views.setTextViewText(R.id.widget_title, item.topic.title)
                views.setTextViewText(R.id.widget_body, item.topic.bulletPoints)
                views.setViewVisibility(R.id.widget_copy, View.VISIBLE)
                views.setOnClickPendingIntent(R.id.widget_copy, actionPendingIntent(context, ACTION_COPY, widgetId, 4))

                if (showNav) {
                    views.setOnClickPendingIntent(R.id.widget_prev, actionPendingIntent(context, ACTION_PREVIOUS, widgetId, 1))
                    views.setOnClickPendingIntent(R.id.widget_next, actionPendingIntent(context, ACTION_NEXT, widgetId, 2))
                } else {
                    views.setOnClickPendingIntent(R.id.widget_prev, null)
                    views.setOnClickPendingIntent(R.id.widget_next, null)
                }
            }

            appWidgetManager.updateAppWidget(widgetId, views)
        }

        private fun actionPendingIntent(context: Context, action: String, widgetId: Int, salt: Int): PendingIntent {
            val intent = Intent(context, RevisionWidgetProvider::class.java).apply {
                this.action = action
                putExtra(EXTRA_WIDGET_ID, widgetId)
            }
            return PendingIntent.getBroadcast(
                context,
                widgetId * 10 + salt,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }
    }
}
