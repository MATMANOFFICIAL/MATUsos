package pl.edu.prz.usos.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import pl.edu.prz.usos.MainActivity
import pl.edu.prz.usos.R
import pl.edu.prz.usos.data.local.UsosDatabaseHelper
import pl.edu.prz.usos.data.local.UsosRepository
import pl.edu.prz.usos.data.remote.AuthPreferences
import pl.edu.prz.usos.data.remote.IcalParser
import pl.edu.prz.usos.data.remote.UsosApiClient
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        for (id in appWidgetIds) {
            prefs.remove(keyOffset(id))
        }
        prefs.apply()
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        val delta: Int? = when (action) {
            ACTION_PREV_DAY -> -1
            ACTION_NEXT_DAY -> 1
            ACTION_TODAY -> null
            ACTION_REFRESH -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        syncScheduleIntoLocalDb(context.applicationContext)
                    } finally {
                        refreshAllWidgets(context.applicationContext)
                        pendingResult.finish()
                    }
                }
                return
            }
            else -> return
        }

        val currentOffset = getDayOffset(context, appWidgetId)
        val newOffset = if (delta == null) 0 else currentOffset + delta
        setDayOffset(context, appWidgetId, newOffset)

        val manager = AppWidgetManager.getInstance(context)
        updateWidget(context, manager, appWidgetId)
        manager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.lv_schedule)
    }

    companion object {
        const val ACTION_PREV_DAY = "pl.edu.prz.usos.widget.ACTION_PREV_DAY"
        const val ACTION_NEXT_DAY = "pl.edu.prz.usos.widget.ACTION_NEXT_DAY"
        const val ACTION_TODAY = "pl.edu.prz.usos.widget.ACTION_TODAY"
        const val ACTION_REFRESH = "pl.edu.prz.usos.widget.ACTION_REFRESH"

        private const val PREFS_NAME = "usos_widget_prefs"

        private fun keyOffset(appWidgetId: Int) = "day_offset_$appWidgetId"

        fun getDayOffset(context: Context, appWidgetId: Int): Int {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(keyOffset(appWidgetId), 0)
        }

        fun setDayOffset(context: Context, appWidgetId: Int, offset: Int) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(keyOffset(appWidgetId), offset)
                .apply()
        }

        fun refreshAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, manager, id)
                manager.notifyAppWidgetViewDataChanged(id, R.id.lv_schedule)
            }
        }

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val offset = getDayOffset(context, appWidgetId)
            val targetDate = LocalDate.now().plusDays(offset.toLong())
            val dateFmt = DateTimeFormatter.ofPattern("EEE, dd.MM", Locale("pl", "PL"))
            val dateLabel = targetDate.format(dateFmt).replaceFirstChar { it.uppercase() }
            val offsetLabel = formatOffsetLabel(offset)

            val views = RemoteViews(context.packageName, R.layout.widget_schedule)
            val palette = ScheduleWidgetTheme.resolve(context)
            views.setInt(R.id.widget_root, "setBackgroundColor", palette.background)
            views.setInt(R.id.widget_header, "setBackgroundColor", palette.header)
            views.setTextViewText(R.id.tv_widget_date, dateLabel)
            views.setTextViewText(R.id.tv_widget_offset, offsetLabel)
            views.setTextColor(R.id.tv_widget_date, palette.headerText)
            views.setTextColor(R.id.tv_widget_offset, palette.headerSubtext)
            views.setTextColor(R.id.tv_widget_footer, palette.footerText)
            views.setTextColor(R.id.tv_empty, palette.secondaryText)
            views.setInt(R.id.btn_prev_day, "setBackgroundColor", palette.buttonBackground)
            views.setInt(R.id.btn_next_day, "setBackgroundColor", palette.buttonBackground)
            views.setInt(R.id.btn_refresh, "setBackgroundColor", palette.buttonBackground)
            views.setTextColor(R.id.btn_prev_day, palette.buttonText)
            views.setTextColor(R.id.btn_next_day, palette.buttonText)
            views.setTextColor(R.id.btn_refresh, palette.buttonText)

            // Footer from local DB metadata
            val db = UsosDatabaseHelper(context)
            val lastSync = db.getMeta("last_schedule_sync", "0").toLongOrNull() ?: 0L
            val footer = if (lastSync > 0L) {
                val tf = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
                "Kopia lokalna • synchr. ${tf.format(Date(lastSync))}"
            } else {
                "Kopia lokalna • USOS PRz"
            }
            views.setTextViewText(R.id.tv_widget_footer, footer)

            // Navigation PendingIntents (supports unlimited days forward/backward!)
            views.setOnClickPendingIntent(R.id.btn_prev_day, buildActionIntent(context, appWidgetId, ACTION_PREV_DAY, 2))
            views.setOnClickPendingIntent(R.id.btn_today, buildActionIntent(context, appWidgetId, ACTION_TODAY, 3))
            views.setOnClickPendingIntent(R.id.btn_next_day, buildActionIntent(context, appWidgetId, ACTION_NEXT_DAY, 4))
            views.setOnClickPendingIntent(R.id.btn_refresh, buildActionIntent(context, appWidgetId, ACTION_REFRESH, 6))

            // RemoteViewsService for the scrollable schedule list
            val serviceIntent = Intent(context, ScheduleWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(EXTRA_DAY_OFFSET, offset)
                data = Uri.parse("usosprz://widget/$appWidgetId/$offset")
            }
            views.setRemoteAdapter(R.id.lv_schedule, serviceIntent)
            views.setEmptyView(R.id.lv_schedule, R.id.tv_empty)

            // Clicking an item, empty view, or footer always opens Plan zajęć in the app
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_PLAN
                putExtra(EXTRA_TARGET_DATE_YMD, targetDate.toString())
                data = Uri.parse("usosprz://widget/open/$appWidgetId/$offset")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openAppPi = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 7,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setPendingIntentTemplate(R.id.lv_schedule, openAppPi)
            views.setOnClickPendingIntent(R.id.tv_empty, openAppPi)
            views.setOnClickPendingIntent(R.id.tv_widget_footer, openAppPi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun buildActionIntent(
            context: Context,
            appWidgetId: Int,
            action: String,
            slot: Int
        ): PendingIntent {
            val intent = Intent(context, ScheduleWidgetProvider::class.java).apply {
                this.action = action
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            return PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + slot,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private suspend fun syncScheduleIntoLocalDb(context: Context) {
            val auth = AuthPreferences(context)
            val repo = UsosRepository(context)
            if (auth.isLoggedIn) {
                runCatching {
                    val events = UsosApiClient(auth).fetchSchedule(daysBack = 7, daysForward = 49)
                    repo.saveSchedule("usos_api", events)
                }
            }
            if (auth.icalUrl.isNotBlank()) {
                runCatching {
                    val events = IcalParser.fetchAndParse(auth.icalUrl)
                    repo.saveSchedule("ical", events)
                }
            }
        }

        fun formatOffsetLabel(offset: Int): String = when (offset) {
            0 -> "Dziś (kliknij, aby wrócić)"
            1 -> "Jutro (+1 dzień)"
            2 -> "Pojutrze (+2 dni)"
            -1 -> "Wczoraj (-1 dzień)"
            -2 -> "Przedwczoraj (-2 dni)"
            else -> if (offset > 0) "Za $offset dni" else "${-offset} dni temu"
        }

        const val EXTRA_DAY_OFFSET = "extra_day_offset"
        const val ACTION_OPEN_PLAN = "pl.edu.prz.usos.widget.ACTION_OPEN_PLAN"
        const val EXTRA_TARGET_DATE_YMD = "extra_target_date_ymd"
    }
}
