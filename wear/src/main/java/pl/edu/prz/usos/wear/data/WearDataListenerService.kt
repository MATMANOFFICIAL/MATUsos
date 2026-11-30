package pl.edu.prz.usos.wear.data

import androidx.wear.tiles.TileService
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService
import pl.edu.prz.usos.wear.tile.ScheduleTileService

class WearDataListenerService : WearableListenerService() {

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val store = WearLocalStore(applicationContext)
        var updated = false

        for (event in dataEvents) {
            if (event.type == DataEvent.TYPE_CHANGED && event.dataItem.uri.path == "/matusos/sync") {
                val map = DataMapItem.fromDataItem(event.dataItem).dataMap
                store.saveSyncPayload(
                    scheduleJson = map.getString("schedule_json"),
                    gradesJson = map.getString("grades_json"),
                    themeJson = map.getString("theme_json"),
                    dataHash = map.getString("data_hash"),
                    updatedAt = map.getLong("updated_at", System.currentTimeMillis())
                )
                updated = true
            }
        }

        if (updated) {
            TileService.getUpdater(applicationContext)
                .requestUpdate(ScheduleTileService::class.java)
        }
    }
}
