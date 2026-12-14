package pl.edu.prz.usos.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import pl.edu.prz.usos.R
import pl.edu.prz.usos.data.local.UsosDatabaseHelper
import pl.edu.prz.usos.data.model.ScheduleEvent
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class ScheduleWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        return ScheduleRemoteViewsFactory(applicationContext, appWidgetId)
    }
}

private class ScheduleRemoteViewsFactory(
    private val context: Context,
    private val appWidgetId: Int
) : RemoteViewsService.RemoteViewsFactory {

    private val db = UsosDatabaseHelper(context)
    private var items: List<ScheduleEvent> = emptyList()

    override fun onCreate() {
        loadFromLocalDb()
    }

    override fun onDataSetChanged() {
        loadFromLocalDb()
    }

    private fun loadFromLocalDb() {
        val offset = ScheduleWidgetProvider.getDayOffset(context, appWidgetId)
        val targetDate = LocalDate.now().plusDays(offset.toLong())
        val ymd = targetDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        items = db.getScheduleForDate(ymd)
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_schedule_item)
        if (position !in items.indices) return views

        val event = items[position]
        val isOngoing = event.isOngoingNow()
        val palette = ScheduleWidgetTheme.resolve(context)
        views.setInt(
            R.id.widget_item_root,
            "setBackgroundColor",
            if (isOngoing) palette.ongoingBackground else palette.itemBackground
        )
        views.setTextViewText(R.id.tv_item_start, event.startTime)
        views.setTextViewText(R.id.tv_item_end, event.endTime)
        views.setTextViewText(R.id.tv_item_name, event.courseName)
        views.setTextColor(R.id.tv_item_start, palette.timeText)
        views.setTextColor(R.id.tv_item_end, palette.secondaryText)
        views.setTextColor(R.id.tv_item_name, palette.primaryText)
        views.setTextColor(R.id.tv_item_details, palette.secondaryText)

        val roomLabel = event.room.takeIf { it.isNotBlank() }?.let { "Sala $it" }
        val location = listOfNotNull(roomLabel, event.building.takeIf { it.isNotBlank() }).joinToString(" • ")
        val details = listOf(event.classType, location).filter { it.isNotBlank() }.joinToString(" • ")
        views.setTextViewText(R.id.tv_item_details, details)

        views.setOnClickFillInIntent(R.id.widget_item_root, Intent())
        return views
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = true
}
