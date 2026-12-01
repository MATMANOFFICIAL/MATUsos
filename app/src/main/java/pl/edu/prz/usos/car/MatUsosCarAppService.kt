package pl.edu.prz.usos.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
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
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class MatUsosCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator {
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    }

    override fun onCreateSession(): Session {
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
        } catch (e: Exception) {
            MessageTemplate.Builder("Błąd planu: ${e.message ?: "nieznany"}")
                .setTitle("MATUsos")
                .setHeaderAction(Action.APP_ICON)
                .build()
        }
    }

    private fun buildScheduleTemplate(): Template {
        val db = UsosDatabaseHelper(carContext)
        val targetDate = LocalDate.now().plusDays(dayOffset.toLong())
        val ymd = targetDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val events = db.getScheduleForDate(ymd)

        val dateLabel = targetDate.format(DateTimeFormatter.ofPattern("EEE dd.MM", Locale("pl", "PL")))
            .replaceFirstChar { it.uppercase() }
        val offsetTag = when (dayOffset) {
            0 -> "Dziś"
            1 -> "Jutro"
            -1 -> "Wczoraj"
            else -> if (dayOffset > 0) "+${dayOffset}d" else "${dayOffset}d"
        }

        val listBuilder = ItemList.Builder()
            .setNoItemsMessage("Brak zajęć: $dateLabel ($offsetTag)")

        for (e in events.take(6)) {
            val prefix = if (e.isOngoingNow()) "TERAZ • " else ""
            val loc = listOf(e.building, e.room).filter { it.isNotBlank() }.joinToString(", ")
            val subtitle = listOf(e.classType, loc).filter { it.isNotBlank() }.joinToString(" • ")
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("$prefix${e.startTime}-${e.endTime} • ${e.courseName}")
                    .addText(subtitle.ifBlank { "Kopia lokalna" })
                    .build()
            )
        }

        // ACTIONS_CONSTRAINTS_SIMPLE allows max 1 custom title -> use icons without titles
        val prevIcon = CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_car_prev)).build()
        val nextIcon = CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_car_next)).build()

        val actionStrip = ActionStrip.Builder()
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
            .build()

        return ListTemplate.Builder()
            .setTitle("Plan: $dateLabel ($offsetTag)")
            .setHeaderAction(Action.APP_ICON)
            .setActionStrip(actionStrip)
            .setSingleList(listBuilder.build())
            .build()
    }
}
