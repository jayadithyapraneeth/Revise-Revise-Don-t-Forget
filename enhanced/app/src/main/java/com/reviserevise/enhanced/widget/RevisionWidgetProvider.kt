package com.reviserevise.enhanced.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.reviserevise.enhanced.MainActivity
import com.reviserevise.enhanced.R
import com.reviserevise.enhanced.data.local.EnhancedRevisionDatabase
import com.reviserevise.enhanced.data.repository.TopicRepository
import com.reviserevise.enhanced.domain.schedule.RevisionScheduleCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Fixes original widget defects:
 * - Shows BOTH overdue and due-today uncompleted topics (excludes already completed topics)
 * - Uses direct PendingIntent.getActivity() when tapping the widget card
 * - Uses goAsync() so Room queries complete safely off the main thread
 * - Hides Prev/Next buttons and clears stale PendingIntents when <= 1 actionable topic exists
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
        if (action != ACTION_NEXT && action != ACTION_PREVIOUS) return

        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        val prefs = context.getSharedPreferences(widgetPrefsName(widgetId), Context.MODE_PRIVATE)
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

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        for (widgetId in appWidgetIds) {
            context.deleteSharedPreferences(widgetPrefsName(widgetId))
        }
    }

    companion object {
        private const val ACTION_NEXT = "com.reviserevise.enhanced.ACTION_NEXT"
        private const val ACTION_PREVIOUS = "com.reviserevise.enhanced.ACTION_PREVIOUS"
        private const val EXTRA_WIDGET_ID = "extra_widget_id"
        private const val KEY_INDEX = "current_index"

        private fun widgetPrefsName(widgetId: Int) = "widget_state_$widgetId"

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
            val actionable = RevisionWidgetState.filterActionable(repo.getAllTopics(), today)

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

            val showNav = RevisionWidgetState.showNavigationControls(actionable.size)
            val navVisibility = if (showNav) View.VISIBLE else View.GONE
            views.setViewVisibility(R.id.widget_prev, navVisibility)
            views.setViewVisibility(R.id.widget_next, navVisibility)

            if (actionable.isEmpty()) {
                views.setTextViewText(R.id.widget_badge, "Caught up")
                views.setTextViewText(R.id.widget_counter, "0/0")
                views.setTextViewText(R.id.widget_title, "All caught up")
                views.setTextViewText(R.id.widget_body, "No due or overdue revisions right now.")
                views.setOnClickPendingIntent(R.id.widget_prev, null)
                views.setOnClickPendingIntent(R.id.widget_next, null)
            } else {
                val prefs = context.getSharedPreferences(widgetPrefsName(widgetId), Context.MODE_PRIVATE)
                val index = RevisionWidgetState.wrapIndex(prefs.getInt(KEY_INDEX, 0), actionable.size)
                prefs.edit().putInt(KEY_INDEX, index).apply()

                val item = actionable[index]
                val badge = RevisionScheduleCalculator.badgeFor(item.schedule, today)
                views.setTextViewText(R.id.widget_badge, RevisionScheduleCalculator.badgeLabel(badge))
                views.setTextViewText(R.id.widget_counter, "${index + 1}/${actionable.size}")
                views.setTextViewText(R.id.widget_title, item.topic.title)
                views.setTextViewText(R.id.widget_body, item.topic.bulletPoints)

                if (showNav) {
                    views.setOnClickPendingIntent(R.id.widget_prev, navPendingIntent(context, ACTION_PREVIOUS, widgetId, 1))
                    views.setOnClickPendingIntent(R.id.widget_next, navPendingIntent(context, ACTION_NEXT, widgetId, 2))
                } else {
                    views.setOnClickPendingIntent(R.id.widget_prev, null)
                    views.setOnClickPendingIntent(R.id.widget_next, null)
                }
            }

            appWidgetManager.updateAppWidget(widgetId, views)
        }

        private fun navPendingIntent(context: Context, action: String, widgetId: Int, salt: Int): PendingIntent {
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
