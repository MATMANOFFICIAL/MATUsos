package pl.edu.prz.usos.notifications

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import pl.edu.prz.usos.data.local.AppSettingsPreferences
import pl.edu.prz.usos.data.local.UsosRepository
import pl.edu.prz.usos.data.model.ScheduleEvent
import pl.edu.prz.usos.data.remote.AuthPreferences
import pl.edu.prz.usos.data.remote.IcalParser
import pl.edu.prz.usos.data.remote.UsosApiClient
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

class UsosSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!isInternetAvailable(context)) {
            return Result.retry()
        }

        val auth = AuthPreferences(context)
        val settings = AppSettingsPreferences(context)
        val notif = settings.notifications.value
        val syncCfg = settings.syncSettings.value
        val apiClient = UsosApiClient(auth)

        // 1. Check USOS PRz server availability (only once per downtime / once per uptime)
        val serverUp = apiClient.pingServer()
        if (!serverUp) {
            if (!settings.isUsosDown) {
                settings.isUsosDown = true
                if (notif.notifyUsosDown) {
                    NotificationHelper.notifyUsosDown(context)
                }
            }
            return Result.success()
        } else if (settings.isUsosDown) {
            settings.isUsosDown = false
            if (notif.notifyUsosUp) {
                NotificationHelper.notifyUsosUp(context)
            }
        }

        // 2. Sync data and compare against local cache for change notifications
        val repo = UsosRepository(context)
        val today = LocalDate.now()
        val end14 = today.plusDays(14)
        val fmt = DateTimeFormatter.ISO_LOCAL_DATE
        val todayStr = today.format(fmt)
        val end14Str = end14.format(fmt)

        val oldSchedule14 = repo.getLocalScheduleSnapshot()
            .filter { it.dateYmd in todayStr..end14Str }
            .map { scheduleSignature(it) }
            .toSet()

        val oldGrades = repo.getLocalGradesSnapshot().associateBy({ it.id }, { it.valueSymbol })
        val oldTestsSnapshot = repo.getLocalTestsSnapshot()
        val oldTests = oldTestsSnapshot.associateBy({ it.id }, { "${it.points}|${it.grade}|${it.dateYmd}" })
        val oldTestsScore = oldTestsSnapshot.associateBy({ it.id }, { "${it.points}|${it.grade}" })

        if (auth.isLoggedIn) {
            if (syncCfg.syncSchedule) {
                runCatching {
                    val sched = apiClient.fetchSchedule(daysBack = 7, daysForward = 49)
                    repo.saveSchedule("usos_api", sched)

                    if (notif.notifyScheduleChange && oldSchedule14.isNotEmpty()) {
                        val newSchedule14 = sched.events.filter { it.dateYmd in todayStr..end14Str }
                            .map { scheduleSignature(it) }
                            .toSet()
                        if (newSchedule14 != oldSchedule14) {
                            NotificationHelper.notifyScheduleChanged(
                                context,
                                "Zmiana w planie zajęć (najbliższe 2 tygodnie)",
                                "Wykryto aktualizację w Twoim planie zajęć na kolejne 14 dni. Kopia lokalna została odświeżona."
                            )
                        }
                    }
                }
            }

            if (syncCfg.syncGrades) {
                runCatching {
                    val grades = apiClient.fetchGrades()
                    repo.saveGrades(grades)
                    if (notif.notifyGrades && oldGrades.isNotEmpty()) {
                        val newOnes = grades.filter { oldGrades[it.id] != it.valueSymbol }
                        if (newOnes.isNotEmpty()) {
                            val summary = newOnes.take(3).joinToString(", ") { "${it.courseName}: ${it.valueSymbol}" }
                            NotificationHelper.notifyNewGrades(
                                context,
                                "Nowa ocena w USOS (${newOnes.size})",
                                summary
                            )
                        }
                    }
                }
            }

            if (syncCfg.syncTests) {
                runCatching {
                    val tests = apiClient.fetchTests()
                    if (tests.isNotEmpty()) {
                        repo.saveSyncedTests(tests)
                        if (notif.notifyTests && oldTests.isNotEmpty()) {
                            val changed = tests.filter { t ->
                                if (notif.notifyTestsOnlyGraded) {
                                    val hasScore = !t.grade.isNullOrBlank() || t.points != null
                                    hasScore && oldTestsScore[t.id] != "${t.points}|${t.grade}"
                                } else {
                                    oldTests[t.id] != "${t.points}|${t.grade}|${t.dateYmd}"
                                }
                            }
                            if (changed.isNotEmpty()) {
                                val summary = changed.take(3).joinToString(", ") { "${it.courseName}: ${it.title}" }
                                NotificationHelper.notifyNewTests(
                                    context,
                                    "Aktualizacja sprawdzianów (${changed.size})",
                                    summary
                                )
                            }
                        }
                    }
                }
            }

            if (syncCfg.syncGroups) {
                runCatching {
                    val groups = apiClient.fetchGroups()
                    if (groups.isNotEmpty()) {
                        repo.saveGroups(groups)
                    }
                }
            }
        } else if (auth.icalUrl.isNotBlank() && syncCfg.syncSchedule) {
            runCatching {
                val sched = IcalParser.fetchAndParse(auth.icalUrl)
                repo.saveSchedule("ical", sched)
                if (notif.notifyScheduleChange && oldSchedule14.isNotEmpty()) {
                    val newSchedule14 = sched.filter { it.dateYmd in todayStr..end14Str }
                        .map { scheduleSignature(it) }
                        .toSet()
                    if (newSchedule14 != oldSchedule14) {
                        NotificationHelper.notifyScheduleChanged(
                            context,
                            "Zmiana w planie zajęć (iCal)",
                            "Wykryto zmianę w planie zajęć na najbliższe 2 tygodnie."
                        )
                    }
                }
            }
        }

        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "matusos_periodic_sync"

        fun scheduleSignature(e: ScheduleEvent): String =
            "${e.dateYmd}|${e.startTime}|${e.endTime}|${e.courseName}|${e.room}|${e.classType}"

        fun isInternetAvailable(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }

        fun schedulePeriodic(context: Context) {
            val wm = WorkManager.getInstance(context.applicationContext)
            val syncCfg = AppSettingsPreferences(context).syncSettings.value
            if (syncCfg.intervalMinutes <= 0) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val interval = syncCfg.intervalMinutes.coerceAtLeast(15).toLong()
            val netType = if (syncCfg.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(netType)
                .build()
            val req = PeriodicWorkRequestBuilder<UsosSyncWorker>(interval, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }

        fun runNow(context: Context) {
            val req = OneTimeWorkRequestBuilder<UsosSyncWorker>().build()
            WorkManager.getInstance(context.applicationContext).enqueue(req)
        }
    }
}
