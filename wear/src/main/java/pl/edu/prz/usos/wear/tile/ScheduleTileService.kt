package pl.edu.prz.usos.wear.tile

import android.content.Context
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER
import androidx.wear.protolayout.LayoutElementBuilders.HORIZONTAL_ALIGN_START
import androidx.wear.protolayout.LayoutElementBuilders.Row
import androidx.wear.protolayout.LayoutElementBuilders.Text
import androidx.wear.protolayout.LayoutElementBuilders.VERTICAL_ALIGN_CENTER
import androidx.wear.protolayout.ModifiersBuilders.Background
import androidx.wear.protolayout.ModifiersBuilders.Border
import androidx.wear.protolayout.ModifiersBuilders.Clickable
import androidx.wear.protolayout.ModifiersBuilders.Corner
import androidx.wear.protolayout.ModifiersBuilders.Modifiers
import androidx.wear.protolayout.ModifiersBuilders.Padding
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.protolayout.TimelineBuilders.TimelineEntry
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import pl.edu.prz.usos.wear.MainActivity
import pl.edu.prz.usos.wear.data.ResolvedWearPalette
import pl.edu.prz.usos.wear.data.WearLocalStore
import pl.edu.prz.usos.wear.data.WearScheduleEvent
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class ScheduleTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<Tile> {
        val prefs = applicationContext.getSharedPreferences("matusos_wear_tile", Context.MODE_PRIVATE)
        var dayOffset = prefs.getInt("day_offset", 0)
        var scrollIndex = prefs.getInt("scroll_index", -1)

        val store = WearLocalStore(applicationContext)
        var resetScrollToFocus = false

        when (requestParams.currentState.lastClickableId) {
            "prev_day" -> {
                dayOffset -= 1
                resetScrollToFocus = true
            }
            "next_day" -> {
                dayOffset += 1
                resetScrollToFocus = true
            }
            "today" -> {
                dayOffset = 0
                resetScrollToFocus = true
            }
            "scroll_up" -> {
                scrollIndex = (scrollIndex - 1).coerceAtLeast(0)
            }
            "scroll_down" -> {
                scrollIndex = scrollIndex + 1
            }
        }

        val palette = store.getThemeConfig().resolvePalette()
        val targetDate = LocalDate.now().plusDays(dayOffset.toLong())
        val ymd = targetDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val events = store.getScheduleForDate(ymd)

        val windowSize = 3
        val maxStart = (events.size - windowSize).coerceAtLeast(0)

        if (resetScrollToFocus || scrollIndex < 0) {
            val ongoingIdx = events.indexOfFirst { it.isOngoingNow() }
            val focusIdx = if (ongoingIdx >= 0) {
                ongoingIdx
            } else if (dayOffset == 0) {
                val now = LocalTime.now()
                events.indexOfFirst {
                    runCatching { now.isBefore(LocalTime.parse(it.endTime)) }.getOrDefault(false)
                }.takeIf { it >= 0 } ?: 0
            } else {
                0
            }
            // Center the ongoing/focus class in the middle slot (index 1 of 0..2)
            scrollIndex = (focusIdx - 1).coerceIn(0, maxStart)
        } else {
            scrollIndex = scrollIndex.coerceIn(0, maxStart)
        }

        prefs.edit()
            .putInt("day_offset", dayOffset)
            .putInt("scroll_index", scrollIndex)
            .apply()

        val dateLabel = targetDate.format(DateTimeFormatter.ofPattern("EEE dd.MM", Locale("pl", "PL")))
            .replaceFirstChar { it.uppercase() }
        val offsetBadge = when (dayOffset) {
            0 -> "Dziś"
            1 -> "Jutro"
            -1 -> "Wczoraj"
            else -> if (dayOffset > 0) "+${dayOffset}d" else "${dayOffset}d"
        }

        val layout = buildLayout(dateLabel, offsetBadge, events, scrollIndex, windowSize, palette)
        val tile = Tile.Builder()
            .setResourcesVersion("1")
            .setFreshnessIntervalMillis(900_000L)
            .setTileTimeline(
                Timeline.Builder()
                    .addTimelineEntry(
                        TimelineEntry.Builder()
                            .setLayout(LayoutElementBuilders.Layout.Builder().setRoot(layout).build())
                            .build()
                    )
                    .build()
            )
            .build()

        return Futures.immediateFuture(tile)
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest
    ): ListenableFuture<ResourceBuilders.Resources> {
        return Futures.immediateFuture(
            ResourceBuilders.Resources.Builder().setVersion("1").build()
        )
    }

    private fun buildLayout(
        dateLabel: String,
        offsetBadge: String,
        events: List<WearScheduleEvent>,
        scrollIndex: Int,
        windowSize: Int,
        palette: ResolvedWearPalette
    ): LayoutElementBuilders.LayoutElement {
        val col = Column.Builder()
            .setWidth(expand())
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)

        // Header row with horizontal padding so ‹ and › arrows sit closer to center
        val headerRow = Row.Builder()
            .setWidth(expand())
            .setVerticalAlignment(VERTICAL_ALIGN_CENTER)
            .setModifiers(
                Modifiers.Builder()
                    .setPadding(Padding.Builder().setStart(dp(22f)).setEnd(dp(22f)).build())
                    .build()
            )
            .addContent(navButton("‹", "prev_day", palette))
            .addContent(
                Column.Builder()
                    .setWidth(expand())
                    .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)
                    .setModifiers(
                        Modifiers.Builder()
                            .setClickable(loadAction("today"))
                            .build()
                    )
                    .addContent(
                        Text.Builder()
                            .setText(dateLabel)
                            .setFontStyle(
                                LayoutElementBuilders.FontStyle.Builder()
                                    .setSize(sp(13f))
                                    .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                                    .setColor(argb(palette.textPrimaryArgb))
                                    .build()
                            )
                            .build()
                    )
                    .addContent(
                        Text.Builder()
                            .setText(offsetBadge)
                            .setFontStyle(
                                LayoutElementBuilders.FontStyle.Builder()
                                    .setSize(sp(10f))
                                    .setColor(argb(palette.primaryArgb))
                                    .build()
                            )
                            .build()
                    )
                    .build()
            )
            .addContent(navButton("›", "next_day", palette))
            .build()

        col.addContent(headerRow)
        col.addContent(Box.Builder().setHeight(dp(3f)).setWidth(dp(1f)).build())

        if (events.isEmpty()) {
            col.addContent(
                Text.Builder()
                    .setText("Brak zajęć")
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(13f))
                            .setColor(argb(palette.textSecondaryArgb))
                            .build()
                    )
                    .build()
            )
        } else {
            val canScrollUp = scrollIndex > 0
            val canScrollDown = scrollIndex + windowSize < events.size

            if (canScrollUp) {
                col.addContent(scrollBarButton("▲", "scroll_up", palette))
                col.addContent(Box.Builder().setHeight(dp(2f)).setWidth(dp(1f)).build())
            }

            val visibleSlice = events.subList(scrollIndex, (scrollIndex + windowSize).coerceAtMost(events.size))
            for (e in visibleSlice) {
                col.addContent(eventCard(e, palette))
                col.addContent(Box.Builder().setHeight(dp(3f)).setWidth(dp(1f)).build())
            }

            if (canScrollDown) {
                col.addContent(scrollBarButton("▼", "scroll_down", palette))
            }
        }

        return Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(VERTICAL_ALIGN_CENTER)
            .setModifiers(
                Modifiers.Builder()
                    .setBackground(Background.Builder().setColor(argb(palette.bgArgb)).build())
                    .setPadding(Padding.Builder().setAll(dp(10f)).build())
                    .build()
            )
            .addContent(col.build())
            .build()
    }

    private fun navButton(label: String, id: String, palette: ResolvedWearPalette): LayoutElementBuilders.LayoutElement {
        return Box.Builder()
            .setWidth(dp(26f))
            .setHeight(dp(26f))
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(VERTICAL_ALIGN_CENTER)
            .setModifiers(
                Modifiers.Builder()
                    .setBackground(
                        Background.Builder()
                            .setColor(argb(palette.surfaceArgb))
                            .setCorner(Corner.Builder().setRadius(dp(13f)).build())
                            .build()
                    )
                    .setClickable(loadAction(id))
                    .build()
            )
            .addContent(
                Text.Builder()
                    .setText(label)
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(15f))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .setColor(argb(palette.primaryArgb))
                            .build()
                    )
                    .build()
            )
            .build()
    }

    private fun scrollBarButton(label: String, id: String, palette: ResolvedWearPalette): LayoutElementBuilders.LayoutElement {
        return Box.Builder()
            .setWidth(dp(44f))
            .setHeight(dp(16f))
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(VERTICAL_ALIGN_CENTER)
            .setModifiers(
                Modifiers.Builder()
                    .setBackground(
                        Background.Builder()
                            .setColor(argb(palette.surfaceArgb))
                            .setCorner(Corner.Builder().setRadius(dp(8f)).build())
                            .build()
                    )
                    .setClickable(loadAction(id))
                    .build()
            )
            .addContent(
                Text.Builder()
                    .setText(label)
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(10f))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .setColor(argb(palette.primaryArgb))
                            .build()
                    )
                    .build()
            )
            .build()
    }

    private fun eventCard(e: WearScheduleEvent, palette: ResolvedWearPalette): LayoutElementBuilders.LayoutElement {
        val isOngoing = e.isOngoingNow()
        val roomInfo = if (e.room.isNotBlank()) " • ${e.room}" else ""
        val timePrefix = if (isOngoing) "● TERAZ  " else ""
        val modBuilder = Modifiers.Builder()
            .setBackground(
                Background.Builder()
                    .setColor(argb(palette.surfaceArgb))
                    .setCorner(Corner.Builder().setRadius(dp(8f)).build())
                    .build()
            )
            .setPadding(
                Padding.Builder()
                    .setStart(dp(8f))
                    .setEnd(dp(8f))
                    .setTop(dp(4f))
                    .setBottom(dp(4f))
                    .build()
            )
        if (isOngoing) {
            modBuilder.setBorder(
                Border.Builder()
                    .setWidth(dp(1.5f))
                    .setColor(argb(palette.primaryArgb))
                    .build()
            )
        }

        return Column.Builder()
            .setWidth(expand())
            .setHorizontalAlignment(HORIZONTAL_ALIGN_START)
            .setModifiers(modBuilder.build())
            .addContent(
                Text.Builder()
                    .setText("$timePrefix${e.startTime}-${e.endTime}$roomInfo")
                    .setMaxLines(1)
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(10f))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .setColor(argb(palette.primaryArgb))
                            .build()
                    )
                    .build()
            )
            .addContent(
                Text.Builder()
                    .setText(e.courseName)
                    .setMaxLines(1)
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(11f))
                            .setColor(argb(palette.textPrimaryArgb))
                            .build()
                    )
                    .build()
            )
            .build()
    }

    private fun loadAction(id: String): Clickable =
        Clickable.Builder()
            .setId(id)
            .setOnClick(ActionBuilders.LoadAction.Builder().build())
            .build()

    private fun sp(value: Float) =
        androidx.wear.protolayout.DimensionBuilders.sp(value)
}
