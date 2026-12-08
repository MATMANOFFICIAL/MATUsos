package pl.edu.prz.usos.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pl.edu.prz.usos.data.remote.AuthPreferences
import pl.edu.prz.usos.data.remote.UsosApiClient
import pl.edu.prz.usos.ui.theme.LocalAppHeaderColors
import pl.edu.prz.usos.ui.theme.PrzGold
import pl.edu.prz.usos.ui.theme.PrzNavy
import java.io.File

private data class MapBuildingPin(
    val id: String,
    val name: String,
    val campus: String,
    val address: String,
    val lat: Double,
    val lng: Double
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BuildingsMapScreen(
    authPrefs: AuthPreferences,
    onOpenBuildingRooms: (buildingId: String, buildingName: String) -> Unit = { _, _ -> },
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apiClient = remember { UsosApiClient(authPrefs) }

    var allPins by remember { mutableStateOf<List<MapBuildingPin>>(emptyList()) }
    var selectedCampus by remember { mutableStateOf("Wszystkie") }
    var isSatellite by remember { mutableStateOf(false) }
    var selectedPin by remember { mutableStateOf<MapBuildingPin?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    BackHandler {
        if (selectedPin != null) {
            selectedPin = null
        } else {
            onBack()
        }
    }

    fun parsePins(raw: String): List<MapBuildingPin> = runCatching {
        val arr = JSONArray(raw.trim())
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val loc = obj.optJSONObject("location") ?: continue
                val lat = loc.optDouble("lat", Double.NaN)
                val lng = loc.optDouble("long", Double.NaN)
                if (lat.isNaN() || lng.isNaN()) continue
                val id = obj.optString("id", "").trim()
                val nameObj = obj.optJSONObject("name")
                val name = nameObj?.optString("pl", "")?.ifBlank { nameObj.optString("en", "") }.orEmpty().ifBlank { id }
                val campusObj = obj.optJSONObject("campus_name")
                val campus = campusObj?.optString("pl", "")?.ifBlank { campusObj.optString("en", "") }.orEmpty()
                val address = obj.optString("postal_address", "").takeIf { it != "null" }.orEmpty()
                add(
                    MapBuildingPin(
                        id = id,
                        name = name,
                        campus = campus.ifBlank { "Inne" },
                        address = address,
                        lat = lat,
                        lng = lng
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun loadMapData(forceRefresh: Boolean = false) {
        scope.launch {
            isLoading = true
            errorMessage = null
            val cacheFile = File(context.filesDir, "buildings_map_cache_v2.json")
            try {
                val raw = if (!forceRefresh && cacheFile.exists()) {
                    withContext(Dispatchers.IO) { cacheFile.readText() }
                } else {
                    val fetched = apiClient.fetchModuleJson(
                        "services/geo/building_index",
                        mapOf("fields" to "id|name|location|postal_address|campus_name")
                    )
                    withContext(Dispatchers.IO) { cacheFile.writeText(fetched) }
                    fetched
                }
                allPins = parsePins(raw)
                if (allPins.isEmpty() && cacheFile.exists() && forceRefresh) {
                    val cached = withContext(Dispatchers.IO) { cacheFile.readText() }
                    allPins = parsePins(cached)
                }
            } catch (e: Exception) {
                val cached = withContext(Dispatchers.IO) {
                    if (cacheFile.exists()) cacheFile.readText() else null
                }
                if (cached != null) {
                    allPins = parsePins(cached)
                    errorMessage = "Tryb offline — używam zapisanej kopii mapy"
                } else if (allPins.isEmpty()) {
                    errorMessage = e.message ?: "Nie udało się pobrać współrzędnych budynków"
                }
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        loadMapData(forceRefresh = false)
    }

    val campuses = remember(allPins) {
        listOf("Wszystkie") + allPins.map { it.campus }.distinct().sorted()
    }
    val visiblePins = remember(allPins, selectedCampus) {
        if (selectedCampus == "Wszystkie") allPins
        else allPins.filter { it.campus == selectedCampus }
    }

    val mapHtml = remember(visiblePins, isSatellite) {
        val jsonArr = JSONArray()
        visiblePins.forEach { p ->
            jsonArr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("campus", p.campus)
                    put("address", p.address)
                    put("lat", p.lat)
                    put("lng", p.lng)
                }
            )
        }
        buildSelfContainedGoogleMapHtml(jsonArr.toString(), isSatellite)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val header = LocalAppHeaderColors.current
        Surface(color = header.background, contentColor = header.content, shadowElevation = 4.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mapa budynków PRz", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "${visiblePins.size} budynków na mapie Google",
                        style = MaterialTheme.typography.bodySmall,
                        color = PrzGold
                    )
                }
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                } else {
                    IconButton(onClick = { loadMapData(forceRefresh = true) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Odśwież mapę")
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = isSatellite,
                onClick = { isSatellite = !isSatellite },
                label = {
                    Text(
                        if (isSatellite) "Satelita" else "Mapa Google",
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PrzGold,
                    selectedLabelColor = PrzNavy
                )
            )
            campuses.forEach { campus ->
                FilterChip(
                    selected = selectedCampus == campus,
                    onClick = {
                        selectedCampus = campus
                        selectedPin = null
                    },
                    label = { Text(campus, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
        }

        if (errorMessage != null) {
            Text(
                text = errorMessage!!,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadsImagesAutomatically = true
                        setBackgroundColor(android.graphics.Color.parseColor("#E8ECEF"))
                        webViewClient = WebViewClient()
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onPinSelected(id: String) {
                                    scope.launch {
                                        selectedPin = allPins.firstOrNull { it.id == id }
                                    }
                                }
                            },
                            "AndroidMapBridge"
                        )
                    }
                },
                update = { webView ->
                    val hash = mapHtml.hashCode()
                    if (webView.tag != hash) {
                        webView.tag = hash
                        webView.loadDataWithBaseURL(
                            "https://maps.google.com/",
                            mapHtml,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                }
            )

            selectedPin?.let { pin ->
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(10.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Apartment,
                                contentDescription = null,
                                tint = PrzGold,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pin.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Kod: ${pin.id} • ${pin.campus}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PrzGold
                                )
                            }
                            IconButton(onClick = { selectedPin = null }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Zamknij")
                            }
                        }

                        if (pin.address.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.LocationOn,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = pin.address,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val geoUri = Uri.parse("geo:${pin.lat},${pin.lng}?q=${pin.lat},${pin.lng}(${Uri.encode(pin.name)})")
                                    val mapsIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
                                        setPackage("com.google.android.apps.maps")
                                    }
                                    val opened = runCatching { context.startActivity(mapsIntent) }.isSuccess
                                    if (!opened) {
                                        val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=${pin.lat},${pin.lng}")
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, webUri)) }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = PrzNavy, contentColor = Color.White)
                            ) {
                                Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Wyznacz trasę", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = { onOpenBuildingRooms(pin.id, pin.name) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Szczegóły / sale", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildSelfContainedGoogleMapHtml(pinsJson: String, satellite: Boolean): String {
    val lyrs = if (satellite) "y" else "m"
    return """
<!DOCTYPE html>
<html>
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <style>
    * { box-sizing: border-box; user-select: none; -webkit-user-select: none; }
    html, body { margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden; background: #e8ecef; font-family: sans-serif; }
    #map { position: relative; width: 100%; height: 100%; overflow: hidden; touch-action: none; }
    #tiles, #markers { position: absolute; left: 0; top: 0; width: 100%; height: 100%; }
    .tile { position: absolute; width: 256px; height: 256px; pointer-events: none; }
    .pin {
      position: absolute;
      width: 28px;
      height: 36px;
      margin-left: -14px;
      margin-top: -34px;
      cursor: pointer;
      display: flex;
      align-items: center;
      justify-content: center;
    }
    .pin svg { filter: drop-shadow(0 2px 3px rgba(0,0,0,0.4)); }
    .controls {
      position: absolute;
      right: 12px;
      top: 12px;
      display: flex;
      flex-direction: column;
      gap: 6px;
      z-index: 20;
    }
    .ctrl-btn {
      width: 40px;
      height: 40px;
      border-radius: 8px;
      border: 1px solid rgba(0,0,0,0.18);
      background: rgba(255,255,255,0.95);
      color: #0E1D3B;
      font-size: 22px;
      font-weight: 700;
      box-shadow: 0 2px 6px rgba(0,0,0,0.2);
    }
    .attribution {
      position: absolute;
      left: 8px;
      bottom: 6px;
      font-size: 10px;
      color: #333;
      background: rgba(255,255,255,0.75);
      padding: 2px 6px;
      border-radius: 4px;
      z-index: 15;
    }
  </style>
</head>
<body>
  <div id="map">
    <div id="tiles"></div>
    <div id="markers"></div>
    <div class="controls">
      <button class="ctrl-btn" onclick="zoomBy(1)">+</button>
      <button class="ctrl-btn" onclick="zoomBy(-1)">−</button>
    </div>
    <div class="attribution">Google Maps</div>
  </div>
  <script>
    var pins = $pinsJson;
    var mapEl = document.getElementById('map');
    var tilesEl = document.getElementById('tiles');
    var markersEl = document.getElementById('markers');

    var centerLat = 50.0185;
    var centerLng = 21.9850;
    var zoom = 15;

    if (pins.length > 0) {
      var minLat = 90, maxLat = -90, minLng = 180, maxLng = -180;
      for (var i = 0; i < pins.length; i++) {
        if (pins[i].lat < minLat) minLat = pins[i].lat;
        if (pins[i].lat > maxLat) maxLat = pins[i].lat;
        if (pins[i].lng < minLng) minLng = pins[i].lng;
        if (pins[i].lng > maxLng) maxLng = pins[i].lng;
      }
      centerLat = (minLat + maxLat) / 2;
      centerLng = (minLng + maxLng) / 2;
      var span = Math.max(maxLat - minLat, maxLng - minLng);
      if (span > 0.35) zoom = 10;
      else if (span > 0.12) zoom = 12;
      else if (span > 0.04) zoom = 14;
      else zoom = 16;
    }

    function latLngToWorld(lat, lng, z) {
      var scale = 256 * Math.pow(2, z);
      var x = (lng + 180) / 360 * scale;
      var sinLat = Math.sin(lat * Math.PI / 180);
      var y = (0.5 - Math.log((1 + sinLat) / (1 - sinLat)) / (4 * Math.PI)) * scale;
      return { x: x, y: y };
    }

    function worldToLatLng(wx, wy, z) {
      var scale = 256 * Math.pow(2, z);
      var lng = wx / scale * 360 - 180;
      var n = Math.PI - 2 * Math.PI * wy / scale;
      var lat = 180 / Math.PI * Math.atan(0.5 * (Math.exp(n) - Math.exp(-n)));
      return { lat: lat, lng: lng };
    }

    var tileCache = {};

    function render() {
      var w = mapEl.clientWidth || window.innerWidth;
      var h = mapEl.clientHeight || window.innerHeight;
      var c = latLngToWorld(centerLat, centerLng, zoom);
      var topLeftX = c.x - w / 2;
      var topLeftY = c.y - h / 2;

      var minTileX = Math.floor(topLeftX / 256);
      var maxTileX = Math.floor((topLeftX + w) / 256);
      var minTileY = Math.floor(topLeftY / 256);
      var maxTileY = Math.floor((topLeftY + h) / 256);
      var maxIdx = Math.pow(2, zoom);

      tilesEl.innerHTML = '';
      for (var tx = minTileX; tx <= maxTileX; tx++) {
        for (var ty = minTileY; ty <= maxTileY; ty++) {
          if (ty < 0 || ty >= maxIdx) continue;
          var wrappedX = ((tx % maxIdx) + maxIdx) % maxIdx;
          var key = zoom + '/' + wrappedX + '/' + ty;
          var img = tileCache[key];
          if (!img) {
            img = document.createElement('img');
            img.className = 'tile';
            var sub = 'mt' + ((wrappedX + ty) & 3);
            img.src = 'https://' + sub + '.google.com/vt/lyrs=$lyrs&x=' + wrappedX + '&y=' + ty + '&z=' + zoom + '&hl=pl';
            tileCache[key] = img;
          }
          img.style.left = Math.round(tx * 256 - topLeftX) + 'px';
          img.style.top = Math.round(ty * 256 - topLeftY) + 'px';
          tilesEl.appendChild(img);
        }
      }

      markersEl.innerHTML = '';
      for (var i = 0; i < pins.length; i++) {
        var p = pins[i];
        var pt = latLngToWorld(p.lat, p.lng, zoom);
        var sx = pt.x - topLeftX;
        var sy = pt.y - topLeftY;
        if (sx < -40 || sx > w + 40 || sy < -40 || sy > h + 40) continue;
        var el = document.createElement('div');
        el.className = 'pin';
        el.style.left = Math.round(sx) + 'px';
        el.style.top = Math.round(sy) + 'px';
        el.innerHTML = '<svg width="26" height="34" viewBox="0 0 24 32"><path d="M12 0C5.37 0 0 5.37 0 12c0 9 12 20 12 20s12-11 12-20c0-6.63-5.37-12-12-12z" fill="#D32F2F" stroke="#FFFFFF" stroke-width="1.5"/><circle cx="12" cy="12" r="4.5" fill="#FFFFFF"/></svg>';
        (function(pinId) {
          el.onclick = function(ev) {
            ev.stopPropagation();
            if (window.AndroidMapBridge) AndroidMapBridge.onPinSelected(pinId);
          };
        })(p.id);
        markersEl.appendChild(el);
      }
    }

    function zoomBy(delta) {
      var next = Math.max(8, Math.min(19, zoom + delta));
      if (next !== zoom) {
        zoom = next;
        render();
      }
    }

    var dragging = false;
    var lastX = 0, lastY = 0;
    var pinchDist = 0;

    mapEl.addEventListener('touchstart', function(e) {
      if (e.touches.length === 1) {
        dragging = true;
        lastX = e.touches[0].clientX;
        lastY = e.touches[0].clientY;
      } else if (e.touches.length === 2) {
        dragging = false;
        var dx = e.touches[0].clientX - e.touches[1].clientX;
        var dy = e.touches[0].clientY - e.touches[1].clientY;
        pinchDist = Math.hypot(dx, dy);
      }
    }, { passive: true });

    mapEl.addEventListener('touchmove', function(e) {
      if (e.touches.length === 1 && dragging) {
        var nx = e.touches[0].clientX;
        var ny = e.touches[0].clientY;
        var dx = nx - lastX;
        var dy = ny - lastY;
        lastX = nx;
        lastY = ny;
        var c = latLngToWorld(centerLat, centerLng, zoom);
        var updated = worldToLatLng(c.x - dx, c.y - dy, zoom);
        centerLat = updated.lat;
        centerLng = updated.lng;
        render();
      } else if (e.touches.length === 2 && pinchDist > 0) {
        var ndx = e.touches[0].clientX - e.touches[1].clientX;
        var ndy = e.touches[0].clientY - e.touches[1].clientY;
        var newDist = Math.hypot(ndx, ndy);
        if (newDist > pinchDist * 1.35) {
          pinchDist = newDist;
          zoomBy(1);
        } else if (newDist < pinchDist * 0.72) {
          pinchDist = newDist;
          zoomBy(-1);
        }
      }
    }, { passive: true });

    mapEl.addEventListener('touchend', function() { dragging = false; }, { passive: true });

    window.addEventListener('resize', render);
    setTimeout(render, 50);
    render();
  </script>
</body>
</html>
""".trimIndent()
}
