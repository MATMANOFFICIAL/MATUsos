package pl.edu.prz.usos.car

import android.content.Intent
import android.util.Log
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.validation.HostValidator
import androidx.core.graphics.drawable.IconCompat
import pl.edu.prz.usos.R
import pl.edu.prz.usos.data.local.UsosDatabaseHelper
import pl.edu.prz.usos.data.model.ScheduleEvent
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class MatUsosCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator {
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    }

    override fun onCreateSession(sessionInfo: SessionInfo): Session {
        return createScheduleSession()
    }

    override fun onCreateSession(): Session {
        return createScheduleSession()
    }

    private fun createScheduleSession(): Session {
        return object : Session() {
            override fun onCreateScreen(intent: Intent): Screen {
                return CarScheduleScreen(carContext)
            }
        }
    }
}

class CarScheduleScreen(carContext: CarContext) : Screen(carContext) {

    private var dayOffset: Int = 0

    override fun onGetTemplate(): Template {
        return try {
            buildScheduleTemplate()
        } catch (t: Throwable) {
            Log.e("MatUsosCar", "Error building schedule template: ${t.message}", t)
            buildFallbackTemplate(t.localizedMessage ?: t.javaClass.simpleName)
        }
    }

    private fun buildScheduleTemplate(): Template {
        val db = UsosDatabaseHelper(carContext.applicationContext)
        val targetDate = LocalDate.now().plusDays(dayOffset.toLong())
        val ymd = targetDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val events = try {
            db.getScheduleForDate(ymd)
        } catch (e: Throwable) {
            Log.e("MatUsosCar", "DB query error", e)
            emptyList<ScheduleEvent>()
        }

        val dateLabel = targetDate.format(DateTimeFormatter.ofPattern("EEE dd.MM", Locale.forLanguageTag("pl-PL")))
            .replaceFirstChar { it.uppercase() }
        val offsetTag = when (dayOffset) {
            0 -> "Dziś"
            1 -> "Jutro"
            -1 -> "Wczoraj"
            else -> if (dayOffset > 0) "+${dayOffset}d" else "${dayOffset}d"
        }

        val listBuilder = ItemList.Builder()
            .setNoItemsMessage("Brak zajęć: $dateLabel ($offsetTag)")

        // 1. If not today, provide an easy 1-click row to return to today
        if (dayOffset != 0) {
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("↺ Wróć na Dziś")
                    .addText("Aktualnie przeglądasz: $dateLabel ($offsetTag)")
                    .setOnClickListener {
                        dayOffset = 0
                        invalidate()
                    }
                    .build()
            )
        }

        if (events.isEmpty()) {
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("Brak zaplanowanych zajęć")
                    .addText("$dateLabel ($offsetTag) • Zmień dzień poniżej")
                    .build()
            )
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("◄ Poprzedni dzień")
                    .addText(targetDate.minusDays(1).format(DateTimeFormatter.ofPattern("EEE dd.MM", Locale.forLanguageTag("pl-PL"))))
                    .setOnClickListener {
                        dayOffset -= 1
                        invalidate()
                    }
                    .build()
            )
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("Następny dzień ►")
                    .addText(targetDate.plusDays(1).format(DateTimeFormatter.ofPattern("EEE dd.MM", Locale.forLanguageTag("pl-PL"))))
                    .setOnClickListener {
                        dayOffset += 1
                        invalidate()
                    }
                    .build()
            )
        } else {
            // Android Auto limit is 6 rows
            val maxClasses = if (dayOffset != 0) 5 else 6
            val displayedEvents = events.take(maxClasses)
            for (e in displayedEvents) {
                val prefix = if (e.isOngoingNow()) "TERAZ • " else ""
                val loc = listOf(e.building, e.room).filter { it.isNotBlank() }.joinToString(", ")
                val subtitle = listOf(e.classType, loc).filter { it.isNotBlank() }.joinToString(" • ")
                val title = "$prefix${e.startTime}-${e.endTime} • ${e.courseName}".ifBlank { "Zajęcia" }
                listBuilder.addItem(
                    Row.Builder()
                        .setTitle(title)
                        .addText(subtitle.ifBlank { "Kopia lokalna" })
                        .build()
                )
            }
        }

        // ActionStrip with icons (0 custom titles, strictly complies with ACTIONS_CONSTRAINTS_SIMPLE)
        val actionStripBuilder = ActionStrip.Builder()
        try {
            val prevIcon = CarIcon.Builder(
                IconCompat.createWithResource(carContext, R.drawable.ic_car_prev)
            ).build()
            val nextIcon = CarIcon.Builder(
                IconCompat.createWithResource(carContext, R.drawable.ic_car_next)
            ).build()

            actionStripBuilder
                .addAction(
                    Action.Builder()
                        .setIcon(prevIcon)
                        .setOnClickListener {
                            dayOffset -= 1
                            invalidate()
                        }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(nextIcon)
                        .setOnClickListener {
                            dayOffset += 1
                            invalidate()
                        }
                        .build()
                )
        } catch (t: Throwable) {
            Log.w("MatUsosCar", "Could not build ActionStrip with icons", t)
        }

        val templateBuilder = ListTemplate.Builder()
            .setTitle("Plan: $dateLabel ($offsetTag)")
            .setHeaderAction(Action.APP_ICON)
            .setSingleList(listBuilder.build())

        try {
            val strip = actionStripBuilder.build()
            if (strip.actions.isNotEmpty()) {
                templateBuilder.setActionStrip(strip)
            }
        } catch (t: Throwable) {
            Log.w("MatUsosCar", "ActionStrip validation failed, omitting ActionStrip", t)
        }

        return templateBuilder.build()
    }

    private fun buildFallbackTemplate(errorMsg: String): Template {
        val mb = MessageTemplate.Builder("Błąd ładowania planu: $errorMsg\nDotknij poniżej, aby spróbować ponownie.")
            .setTitle("Plan zajęć MATUsos")
            .setHeaderAction(Action.APP_ICON)

        try {
            mb.addAction(
                Action.Builder()
                    .setTitle("Odśwież")
                    .setOnClickListener {
                        dayOffset = 0
                        invalidate()
                    }
                    .build()
            )
        } catch (t: Throwable) {
            Log.w("MatUsosCar", "Could not add action to fallback template", t)
        }

        return mb.build()
    }
}
