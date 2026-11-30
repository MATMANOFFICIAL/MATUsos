package pl.edu.prz.usos.wear

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import pl.edu.prz.usos.data.local.AppSettingsPreferences
import pl.edu.prz.usos.data.local.UsosRepository
import pl.edu.prz.usos.data.remote.AuthPreferences
import pl.edu.prz.usos.data.remote.IcalParser
import pl.edu.prz.usos.data.remote.UsosApiClient

class PhoneWearListenerService : WearableListenerService() {

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path == WearSyncBridge.PATH_REFRESH_REQUEST) {
            val watchHash = messageEvent.data.toString(Charsets.UTF_8).trim()
            val sourceNodeId = messageEvent.sourceNodeId

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val auth = AuthPreferences(applicationContext)
                    val syncCfg = AppSettingsPreferences(applicationContext).syncSettings.value
                    val repo = UsosRepository(applicationContext)
                    val api = UsosApiClient(auth)

                    if (auth.isLoggedIn) {
                        if (syncCfg.syncSchedule) {
                            runCatching { repo.saveSchedule("usos_api", api.fetchSchedule(7, 49)) }
                        }
                        if (syncCfg.syncGrades) {
                            runCatching { repo.saveGrades(api.fetchGrades()) }
                        }
                        if (syncCfg.syncTests) {
                            runCatching {
                                val t = api.fetchTests()
                                if (t.isNotEmpty()) repo.saveSyncedTests(t)
                            }
                        }
                        if (syncCfg.syncGroups) {
                            runCatching {
                                val g = api.fetchGroups()
                                if (g.isNotEmpty()) repo.saveGroups(g)
                            }
                        }
                    } else if (auth.icalUrl.isNotBlank() && syncCfg.syncSchedule) {
                        runCatching { repo.saveSchedule("ical", IcalParser.fetchAndParse(auth.icalUrl)) }
                    }
                } finally {
                    val pushed = WearSyncBridge.pushAllToWatch(
                        context = applicationContext,
                        remoteWatchHash = watchHash.ifBlank { null }
                    )
                    val ackMsg = if (pushed) "updated" else "unchanged"
                    Wearable.getMessageClient(applicationContext).sendMessage(
                        sourceNodeId,
                        WearSyncBridge.PATH_REFRESH_ACK,
                        ackMsg.toByteArray(Charsets.UTF_8)
                    )
                }
            }
        }
    }
}
