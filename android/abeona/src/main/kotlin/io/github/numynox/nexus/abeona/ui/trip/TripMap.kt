package io.github.numynox.nexus.abeona.ui.trip

import android.graphics.PointF
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.numynox.nexus.abeona.AbeonaApplication
import io.github.numynox.nexus.abeona.BuildConfig
import io.github.numynox.nexus.abeona.data.Leg
import io.github.numynox.nexus.abeona.data.toInstantOrNull
import io.github.numynox.nexus.abeona.domain.ApproachRun
import io.github.numynox.nexus.abeona.domain.LabelInput
import io.github.numynox.nexus.abeona.domain.LabelSpace
import io.github.numynox.nexus.abeona.domain.LineKind
import io.github.numynox.nexus.abeona.domain.MapMarkerInput
import io.github.numynox.nexus.abeona.domain.MapMoment
import io.github.numynox.nexus.abeona.domain.MapPoint
import io.github.numynox.nexus.abeona.domain.MapScene
import io.github.numynox.nexus.abeona.domain.MapStop
import io.github.numynox.nexus.abeona.domain.MarkerKind
import io.github.numynox.nexus.abeona.domain.ScreenDot
import io.github.numynox.nexus.abeona.domain.ScreenPoint
import io.github.numynox.nexus.abeona.domain.StopRole
import io.github.numynox.nexus.abeona.domain.labelRank
import io.github.numynox.nexus.abeona.domain.legPoints
import io.github.numynox.nexus.abeona.domain.mapName
import io.github.numynox.nexus.abeona.domain.placeLabels
import io.github.numynox.nexus.abeona.domain.tripMap
import io.github.numynox.nexus.abeona.domain.viewsTakeTurns
import io.github.numynox.nexus.abeona.ui.AbeonaColors
import io.github.numynox.nexus.abeona.ui.AbeonaType
import io.github.numynox.nexus.abeona.ui.bad
import io.github.numynox.nexus.abeona.ui.burgundy
import io.github.numynox.nexus.abeona.ui.common.PlatformBox
import io.github.numynox.nexus.abeona.ui.common.ShiftedTime
import io.github.numynox.nexus.abeona.ui.muted
import java.time.Instant
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan
import kotlinx.coroutines.delay
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource

/** Full screen: what the camera keeps in view. [Now] follows the moment until the map is panned. */
private enum class Framing(val label: String) { Now("Now"), Ride("This ride"), Trip("Whole trip") }

/** The small map never comes closer than this, so a station stays in its streets. */
private const val MAX_ZOOM = 15.0

private fun hex(color: Color) = "#%06X".format(0xFFFFFF and color.toArgb())

// ── GeoJSON for the scene ─────────────────────────────────────────────────

private fun lineFeatures(scene: MapScene): String = buildJsonObject {
    put("type", "FeatureCollection")
    putJsonArray("features") {
        scene.lines.forEach { line ->
            addJsonObject {
                put("type", "Feature")
                putJsonObject("properties") { put("kind", line.kind.name.lowercase()); put("estimated", line.estimated) }
                putJsonObject("geometry") {
                    put("type", "LineString")
                    putJsonArray("coordinates") { line.points.forEach { p -> addJsonArray { add(p.lon); add(p.lat) } } }
                }
            }
        }
    }
}.toString()

private fun contextFeatures(context: List<Leg>): String = buildJsonObject {
    put("type", "FeatureCollection")
    putJsonArray("features") {
        context.filter { !it.isWalk }.forEach { leg ->
            val points = legPoints(leg)
            if (points.size < 2) return@forEach
            addJsonObject {
                put("type", "Feature")
                putJsonObject("properties") {}
                putJsonObject("geometry") {
                    put("type", "LineString")
                    putJsonArray("coordinates") { points.forEach { p -> addJsonArray { add(p.lon); add(p.lat) } } }
                }
            }
        }
    }
}.toString()

private fun stopFeatures(scene: MapScene): String = buildJsonObject {
    put("type", "FeatureCollection")
    putJsonArray("features") {
        scene.stops.forEachIndexed { i, stop ->
            addJsonObject {
                put("type", "Feature")
                putJsonObject("properties") {
                    put("i", i)
                    put("big", stop.role != StopRole.Stop)
                    put("hl", stop.highlight != null)
                    put("passed", stop.passed)
                    put("end", stop.role == StopRole.End)
                }
                putJsonObject("geometry") {
                    put("type", "Point")
                    putJsonArray("coordinates") { add(stop.lon); add(stop.lat) }
                }
            }
        }
    }
}.toString()

/**
 * The traveller, with what the layers need: hollow when it is only the
 * timetable's estimate, faded when stale, and the fix's accuracy as a circle
 * whose radius in pixels grows with the zoom (r0 at zoom 0, ×2 per level).
 */
private fun markerFeatures(scene: MapScene): String = buildJsonObject {
    put("type", "FeatureCollection")
    putJsonArray("features") {
        scene.marker?.let { m ->
            addJsonObject {
                put("type", "Feature")
                putJsonObject("properties") {
                    put("estimate", m.kind == MarkerKind.Timetable)
                    put("stale", m.stale)
                    m.accuracy?.takeIf { it > 25 }?.let { metres ->
                        // MapLibre's world is 512 px wide at zoom 0.
                        val r0 = metres * 512 / (40_075_016.686 * cos(m.lat * PI / 180))
                        put("r0", r0)
                        put("r22", r0 * 2.0.pow(22))
                    }
                }
                putJsonObject("geometry") {
                    put("type", "Point")
                    putJsonArray("coordinates") { add(m.lon); add(m.lat) }
                }
            }
        }
    }
}.toString()

/**
 * CARTO's basemap with the websites' key, or OpenStreetMap without one, and
 * empty sources the scene fills (so a new minute moves the train without the
 * style being built again). The looks follow tripmap.ts's line kinds:
 * burgundy behind the traveller, faded ahead, muted for the rides after and
 * the train on its way, bad for what does not run (abeona-design.md §3).
 */
private fun tripStyle(dark: Boolean, ride: Color, walk: Color, broken: Color, ink: Color, quiet: Color): String {
    val key = BuildConfig.CARTO_API_KEY
    val carto = key.isNotBlank()
    val tiles = if (carto) {
        val variant = if (dark) "dark_nolabels" else "light_nolabels"
        listOf("a", "b", "c", "d").joinToString(",") { "\"https://$it.basemaps.cartocdn.com/$variant/{z}/{x}/{y}@2x.png?key=$key\"" }
    } else {
        "\"https://tile.openstreetmap.org/{z}/{x}/{y}.png\""
    }
    // CARTO's place names as tiles of their own, faded over the land and under the route (lib/basemap.ts).
    val names = if (carto) {
        val variant = if (dark) "dark_only_labels" else "light_only_labels"
        listOf("a", "b", "c", "d").joinToString(",") { "\"https://$it.basemaps.cartocdn.com/$variant/{z}/{x}/{y}@2x.png?key=$key\"" }
    } else {
        null
    }
    val attribution = if (carto) "© OpenStreetMap contributors © CARTO" else "© OpenStreetMap contributors"
    // Dark tiles in a dark theme, tuned so roads, water and names still stand out; the web applies the
    // same numbers as a CSS filter (lib/basemap.ts, decisions/2026-11-15-abeona-dark-map.md).
    val basePaint = when {
        !dark -> "{}"
        carto -> """{"raster-brightness-min": 0.16, "raster-brightness-max": 1.0}"""
        else -> """{"raster-brightness-min": 0.81, "raster-brightness-max": 0.09, "raster-hue-rotate": 180, "raster-saturation": -0.5}"""
    }
    val namesPaint = basePaint.removeSuffix("}").let { if (it.trim() == "{") "{" else "$it," } + "\"raster-opacity\": $BASEMAP_LABEL_OPACITY}"
    val namesSource = names?.let { "\"names\": {\"type\": \"raster\", \"tiles\": [$it], \"tileSize\": 256, \"maxzoom\": 20}," } ?: ""
    val namesLayer = names?.let { "{\"id\": \"names\", \"type\": \"raster\", \"source\": \"names\", \"paint\": $namesPaint}," } ?: ""
    // The map's own tone: a casing in it parts the route from the tiles without a glare.
    val ground = if (dark) "#262624" else "#FFFFFF"
    val r = hex(ride)
    val empty = """{"type": "geojson", "data": {"type": "FeatureCollection", "features": []}}"""
    val rides = """["match", ["get", "kind"], ["route", "travelled", "ahead", "later", "cancelled"], true, false]"""
    val cased = """["match", ["get", "kind"], ["route", "travelled", "ahead", "cancelled"], true, false]"""
    val colour = """["match", ["get", "kind"], "later", "${hex(quiet)}", "cancelled", "${hex(broken)}", "$r"]"""
    val opacity = """["match", ["get", "kind"], "ahead", 0.5, "later", 0.6, 1]"""
    val width = """["match", ["get", "kind"], "later", 3, $RIDE_WIDTH]"""
    return """
    {
      "version": 8,
      "sources": {
        "base": {"type": "raster", "tiles": [$tiles], "tileSize": 256, "maxzoom": ${if (carto) 20 else 19}, "attribution": "$attribution"},
        $namesSource
        "$CONTEXT": $empty,
        "$LINES": $empty,
        "$STOPS": $empty,
        "$MARKER": $empty
      },
      "layers": [
        {"id": "base", "type": "raster", "source": "base", "paint": $basePaint},
        $namesLayer
        {"id": "context", "type": "line", "source": "$CONTEXT",
         "layout": {"line-cap": "round", "line-join": "round"},
         "paint": {"line-color": "${hex(quiet)}", "line-width": 2.5, "line-opacity": 0.4}},
        {"id": "approach", "type": "line", "source": "$LINES", "filter": ["==", ["get", "kind"], "approach"],
         "paint": {"line-color": "${hex(quiet)}", "line-width": 2.5, "line-opacity": 0.8, "line-dasharray": [1.6, 2.4]}},
        {"id": "ride-casing", "type": "line", "source": "$LINES", "filter": ["all", $cased, ["!", ["get", "estimated"]]],
         "layout": {"line-cap": "round", "line-join": "round"},
         "paint": {"line-color": "$ground", "line-width": ${RIDE_WIDTH + 2 * CASING}, "line-opacity": 0.9}},
        {"id": "ride", "type": "line", "source": "$LINES", "filter": ["all", $rides, ["!", ["get", "estimated"]]],
         "layout": {"line-cap": "round", "line-join": "round"},
         "paint": {"line-color": $colour, "line-width": $width, "line-opacity": $opacity}},
        {"id": "ride-estimated", "type": "line", "source": "$LINES", "filter": ["all", $rides, ["get", "estimated"]],
         "paint": {"line-color": $colour, "line-width": $width, "line-opacity": $opacity, "line-dasharray": [1.6, 2.4]}},
        {"id": "walk", "type": "line", "source": "$LINES", "filter": ["==", ["get", "kind"], "walk"],
         "paint": {"line-color": "${hex(walk)}", "line-width": 2.5, "line-dasharray": [1, 2.4]}},
        {"id": "$STOP_LAYER", "type": "circle", "source": "$STOPS",
         "paint": {
           "circle-radius": ["case", ["get", "hl"], 6, ["get", "big"], 4.5, 2.5],
           "circle-color": ["case", ["all", ["get", "end"], ["!", ["get", "passed"]]], "${hex(ink)}", "#FFFFFF"],
           "circle-stroke-color": ["case", ["get", "hl"], "$r", ["get", "passed"], "${hex(quiet)}", "${hex(ink)}"],
           "circle-stroke-width": ["case", ["get", "hl"], 2.5, ["get", "big"], 2, 1.5],
           "circle-opacity": ["case", ["get", "passed"], 0.7, 1],
           "circle-stroke-opacity": ["case", ["get", "passed"], 0.7, 1]
         }},
        {"id": "me-accuracy", "type": "circle", "source": "$MARKER", "filter": ["has", "r0"],
         "paint": {
           "circle-radius": ["interpolate", ["exponential", 2], ["zoom"], 0, ["get", "r0"], 22, ["get", "r22"]],
           "circle-color": "$r", "circle-opacity": ["case", ["get", "stale"], 0.04, 0.08],
           "circle-stroke-color": "$r", "circle-stroke-width": 1, "circle-stroke-opacity": ["case", ["get", "stale"], 0.15, 0.3]
         }},
        {"id": "me-halo", "type": "circle", "source": "$MARKER",
         "paint": {"circle-radius": 14, "circle-color": "$r", "circle-opacity": ["case", ["get", "stale"], 0.1, 0.22]}},
        {"id": "me", "type": "circle", "source": "$MARKER",
         "paint": {
           "circle-radius": 6.5,
           "circle-color": ["case", ["get", "estimate"], "#FFFFFF", "$r"],
           "circle-opacity": ["case", ["get", "stale"], 0.45, 1],
           "circle-stroke-color": "#FFFFFF", "circle-stroke-width": 2.5,
           "circle-stroke-opacity": ["case", ["get", "stale"], 0.45, 1]
         }},
        {"id": "me-ring", "type": "circle", "source": "$MARKER", "filter": ["==", ["get", "estimate"], true],
         "paint": {"circle-radius": 6.5, "circle-opacity": 0, "circle-stroke-color": "$r", "circle-stroke-width": 2.5}}
      ]
    }
    """.trimIndent()
}

private const val CONTEXT = "context-source"
private const val LINES = "lines-source"
private const val STOPS = "stops-source"
private const val MARKER = "me-source"
private const val STOP_LAYER = "stops"

/** A ride's line, in dp; its casing adds [CASING] either side (the web's RIDE_WIDTH and CASING). */
private const val RIDE_WIDTH = 3.5
private const val CASING = 1.5

/** How strongly the basemap's own place names show (lib/basemap.ts BASEMAP_LABEL_OPACITY). */
private const val BASEMAP_LABEL_OPACITY = 0.7

// ── The composable ────────────────────────────────────────────────────────

/**
 * The trip on a map (abeona-design.md §9, Map; domain/TripMapModel.kt). Off
 * the travel day ([moment] Overview) the whole route. On it the route as the
 * journey bar draws it, the stops that matter now named, the traveller
 * ([marker]) with a direction, and the train to catch on its way here
 * ([approach]); the small map frames what the moment is about. It is a still
 * preview that takes no gestures, so it never steals a scroll; a tap opens it
 * full screen, where it follows the traveller until panned, frames the ride
 * or the whole trip on request, names every stop, and a tapped stop shows its
 * time and platform. [context] is drawn muted under the legs (the trip under
 * an alternative); [expandable] false keeps it a still picture.
 */
@Composable
fun TripMap(
    legs: List<Leg>,
    modifier: Modifier = Modifier,
    moment: MapMoment = MapMoment.Overview,
    legIndex: Int? = null,
    now: Instant = Instant.now(),
    marker: MapMarkerInput? = null,
    approach: ApproachRun? = null,
    context: List<Leg> = emptyList(),
    expandable: Boolean = true,
) {
    val scene = remember(legs, moment, legIndex, now, marker, approach) { tripMap(legs, moment, legIndex, now, marker, approach) }
    val live = moment != MapMoment.Overview && moment != MapMoment.Arrived
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    // What the camera frames, small and full screen alike. On the travel day the views take turns
    // (Now, This ride, Whole trip) until one is chosen from the menu or the map is panned.
    var view by rememberSaveable { mutableStateOf(Framing.Now) }
    var touring by rememberSaveable { mutableStateOf(true) }
    // Waiting at the station, changing and close to getting off, the cycle holds on "Now" to follow.
    val turns = viewsTakeTurns(moment, legs, legIndex, now)
    LaunchedEffect(turns) { if (!turns && touring) view = Framing.Now }
    val tours = live && expandable && touring && turns
    LaunchedEffect(tours) {
        if (!tours) return@LaunchedEffect
        while (true) {
            delay(TOUR_MILLIS)
            view = Framing.entries[(view.ordinal + 1) % Framing.entries.size]
        }
    }
    val shown = if (live && expandable) view else Framing.Now
    val shape = RoundedCornerShape(24.dp)
    Box(modifier.clip(shape)) {
        RouteMap(scene, context, Modifier.fillMaxSize(), interactive = false, full = false, view = shown, following = true, live = live, closeUp = expandable)
        if (expandable) {
            // Over the map view, which would otherwise take the touch itself.
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(onClickLabel = "Open the map full screen") { fullScreen = true },
            )
            // A Surface takes every touch on it, so the button opens the map itself;
            // without onClick a tap on it went nowhere. The map behind already says
            // "Open the map full screen" to a screen reader, so the button says nothing.
            Surface(
                onClick = { fullScreen = true },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(36.dp).clearAndSetSemantics { },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.OpenInFull, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
            // On the travel day: what the small map frames, and the menu to choose or cycle.
            if (live) {
                ViewMenu(
                    view, touring, following = true,
                    onView = {
                        view = it
                        touring = false
                    },
                    onCycle = { touring = true },
                    modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                )
            }
        }
    }
    if (fullScreen) {
        var following by rememberSaveable { mutableStateOf(true) }
        var selected by remember { mutableStateOf<MapStop?>(null) }
        // Where the controls are, so the camera keeps the route clear of them.
        var controls by remember { mutableStateOf<Rect?>(null) }
        // A new view while touring frames afresh.
        LaunchedEffect(view) { if (touring) following = true }
        Dialog(
            onDismissRequest = { fullScreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                RouteMap(
                    scene, context, Modifier.fillMaxSize(), interactive = true, full = true, view = view, following = following, live = live, controls = controls,
                    onPanned = {
                        following = false
                        touring = false
                    },
                    onStop = { selected = it },
                )
                FilledTonalIconButton(
                    onClick = { fullScreen = false },
                    modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(16.dp),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close the map")
                }
                Column(
                    Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp).onGloballyPositioned { controls = it.boundsInRoot() },
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (live) {
                        ViewMenu(
                            view, touring, following,
                            onView = {
                                view = it
                                following = true
                                touring = false
                            },
                            onCycle = {
                                touring = true
                                following = true
                            },
                        )
                    } else if (!following) {
                        Surface(
                            onClick = { following = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Recentre", style = AbeonaType.meta)
                            }
                        }
                    }
                }
                selected?.let { stop ->
                    StopSheet(stop, onClose = { selected = null }, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
                }
            }
        }
    }
}

/** How long each view stands while the views take turns. */
private const val TOUR_MILLIS = 8_000L

/**
 * The one control over the map: a chip naming what the camera frames (with
 * the cycle icon while the views take turns, the locate icon once panned)
 * that opens a menu: "Cycle views", then Now, This ride and Whole trip.
 * Choosing a view stops the cycle and frames it again.
 */
@Composable
private fun ViewMenu(view: Framing, touring: Boolean, following: Boolean, onView: (Framing) -> Unit, onCycle: () -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Surface(
            onClick = { open = true },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 2.dp,
            modifier = Modifier.semantics {
                contentDescription = "Map view: ${view.label}"
                stateDescription = when {
                    !following -> "Moved by hand"
                    touring -> "Cycling through the views"
                    else -> "Fixed"
                }
            },
        ) {
            Row(Modifier.padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    when {
                        !following -> Icons.Rounded.MyLocation
                        touring -> Icons.Rounded.Repeat
                        else -> view.icon
                    },
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (touring && following) burgundy.container else LocalContentColor.current,
                )
                Text(view.label, style = AbeonaType.meta.copy(fontWeight = FontWeight.SemiBold))
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = RoundedCornerShape(16.dp)) {
            DropdownMenuItem(
                text = { Text("Cycle views") },
                leadingIcon = { Icon(Icons.Rounded.Repeat, contentDescription = null) },
                trailingIcon = { if (touring) Icon(Icons.Rounded.Check, contentDescription = "On") },
                onClick = {
                    open = false
                    onCycle()
                },
            )
            HorizontalDivider()
            Framing.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    leadingIcon = { Icon(option.icon, contentDescription = null) },
                    trailingIcon = { if (!touring && option == view) Icon(Icons.Rounded.Check, contentDescription = "Shown") },
                    onClick = {
                        open = false
                        onView(option)
                    },
                )
            }
        }
    }
}

private val Framing.icon: ImageVector
    get() = when (this) {
        Framing.Now -> Icons.Rounded.MyLocation
        Framing.Ride -> Icons.Rounded.Train
        Framing.Trip -> Icons.Rounded.Route
    }

/** A tapped stop in the row grid: the time there, its name and how far ahead, the platform. */
@Composable
private fun StopSheet(stop: MapStop, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 2.dp, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.width(52.dp)) {
                ShiftedTime(stop.planned.toInstantOrNull(), stop.current.toInstantOrNull() ?: stop.planned.toInstantOrNull(), AbeonaType.title)
            }
            Column(Modifier.weight(1f)) {
                Text(stop.name, style = AbeonaType.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val where = when {
                    stop.stopsAway == 1 -> "Next stop"
                    stop.stopsAway != null -> "${stop.stopsAway} stops"
                    stop.passed -> "Passed"
                    else -> null
                }
                where?.let { Text(it, style = AbeonaType.meta, color = muted) }
            }
            PlatformBox(stop.plannedPlatform, stop.platform)
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
        }
    }
}

/**
 * The camera's points: [view]'s moment, ride or whole trip; off the travel day
 * the whole trip. "Now" is close up (on board here and the next stop) wherever
 * the views can be chosen; a map without them frames the moment, which on board
 * is the whole ride. Otherwise "Now" and "This ride" would look the same.
 */
private fun cameraPoints(scene: MapScene, view: Framing, closeUp: Boolean, live: Boolean): List<MapPoint> = when {
    !live -> scene.whole
    view == Framing.Now -> if (closeUp) scene.close else scene.frame
    view == Framing.Ride -> scene.ride
    else -> scene.whole
}

@Composable
private fun RouteMap(
    scene: MapScene,
    context: List<Leg>,
    modifier: Modifier,
    interactive: Boolean,
    full: Boolean,
    view: Framing,
    following: Boolean,
    live: Boolean,
    /** "Now" close up: where the views can be chosen (full screen, a map that opens). */
    closeUp: Boolean = full,
    controls: Rect? = null,
    onPanned: () -> Unit = {},
    onStop: (MapStop) -> Unit = {},
) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val navigation = WindowInsets.navigationBars.getBottom(density)
    val margins: (Int, Int) -> IntArray = { w, h -> mapMargins(density, full, w, h, controls, navigation) }
    if ((ctx.applicationContext as? AbeonaApplication)?.mapsAvailable == false) {
        SchematicTripMap(scene, context, modifier, cameraPoints(scene, view, closeUp, live), full, margins)
        return
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val ride = burgundy.container
    val walk = MaterialTheme.colorScheme.outline
    val broken = bad.fill.container
    val quiet = muted
    // Stations in ink, whatever the basemap: the dots are white inside.
    val ink = AbeonaColors.Ink
    val mapView = remember { MapView(ctx).apply { onCreate(null) } }
    var loaded by remember { mutableStateOf<MapLibreMap?>(null) }
    // Moves with the camera, so the names and badges over the map follow it.
    var cameraTick by remember { mutableIntStateOf(0) }
    val currentScene by rememberUpdatedState(scene)
    val panned by rememberUpdatedState(onPanned)
    val tapped by rememberUpdatedState(onStop)

    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    LaunchedEffect(mapView, dark) {
        mapView.getMapAsync { map ->
            map.uiSettings.isCompassEnabled = false
            map.uiSettings.isRotateGesturesEnabled = false
            map.uiSettings.isTiltGesturesEnabled = false
            map.uiSettings.isLogoEnabled = false
            if (!interactive) map.uiSettings.setAllGesturesEnabled(false)
            map.addOnCameraMoveListener { cameraTick++ }
            map.addOnCameraIdleListener { cameraTick++ }
            if (interactive) {
                // A pan or pinch by hand stops following, until "Back to now".
                map.addOnCameraMoveStartedListener { reason ->
                    if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) panned()
                }
                map.addOnMapClickListener { point ->
                    val at = map.projection.toScreenLocation(point)
                    val reach = with(density) { 20.dp.toPx() }
                    val hit = map.queryRenderedFeatures(RectF(at.x - reach, at.y - reach, at.x + reach, at.y + reach), STOP_LAYER).firstOrNull()
                    val index = hit?.getNumberProperty("i")?.toInt()
                    index?.let { currentScene.stops.getOrNull(it) }?.let { tapped(it); true } ?: false
                }
            }
            map.setStyle(Style.Builder().fromJson(tripStyle(dark, ride, walk, broken, ink, quiet))) { loaded = map }
        }
    }

    // The scene into the sources: each minute, without building the style again.
    LaunchedEffect(loaded, scene, context) {
        val style = loaded?.style ?: return@LaunchedEffect
        style.getSourceAs<GeoJsonSource>(CONTEXT)?.setGeoJson(contextFeatures(context))
        style.getSourceAs<GeoJsonSource>(LINES)?.setGeoJson(lineFeatures(scene))
        style.getSourceAs<GeoJsonSource>(STOPS)?.setGeoJson(stopFeatures(scene))
        style.getSourceAs<GeoJsonSource>(MARKER)?.setGeoJson(markerFeatures(scene))
        cameraTick++
    }

    // The camera: the small map always frames the moment; full screen it follows while following.
    val target = cameraPoints(scene, view, closeUp, live)
    val targetKey = target.joinToString(";") { "%.3f,%.3f".format(java.util.Locale.ROOT, it.lon, it.lat) } + "|$view|$following|${controls?.bottom?.toInt()}|${controls?.left?.toInt()}"
    LaunchedEffect(loaded, targetKey) {
        val map = loaded ?: return@LaunchedEffect
        if (full && !following) return@LaunchedEffect
        if (target.isEmpty()) return@LaunchedEffect
        val first = map.cameraPosition.target == null || map.cameraPosition.zoom < 1.0
        mapView.doOnLayout {
            val camera: CameraPosition? = if (target.size == 1) {
                CameraPosition.Builder().target(LatLng(target[0].lat, target[0].lon)).zoom(MAX_ZOOM).build()
            } else {
                val bounds = LatLngBounds.Builder().includes(target.map { LatLng(it.lat, it.lon) }).build()
                map.getCameraForLatLngBounds(bounds, margins(mapView.width, mapView.height))?.let {
                    CameraPosition.Builder(it).zoom(minOf(it.zoom, MAX_ZOOM)).build()
                }
            }
            camera?.let {
                val update = CameraUpdateFactory.newCameraPosition(it)
                if (first) map.moveCamera(update) else map.easeCamera(update, 600)
            }
        }
    }

    Box(modifier) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
        loaded?.let { map ->
            // Read with the tick, and handed over as the camera itself: the overlay's
            // inputs then change with every pan, not only with the zoom, so Compose
            // places it again instead of skipping it.
            val camera = cameraTick.let { map.cameraPosition }
            MapOverlay(scene, full, camera) { lat, lon -> map.projection.toScreenLocation(LatLng(lat, lon)) }
        }
    }
}

/**
 * What sits over the map, placed by its projection: the stops' names, the
 * traveller's direction and the train on its way. Drawn in Compose with the
 * app's type, so the map needs no font server.
 */
@Composable
private fun MapOverlay(scene: MapScene, full: Boolean, camera: CameraPosition, place: (Double, Double) -> PointF) {
    val density = LocalDensity.current
    val zoom = camera.zoom
    val inset = with(density) { 6.dp.roundToPx() }
    // Named: what matters now on the small map; every stop full screen, the passed-by ones once zoomed in.
    val shown = scene.stops.withIndex().filter { (_, stop) -> stop.named || (full && (stop.role != StopRole.Stop || zoom >= 10.0)) }
    Box(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        // The names, where placeLabels finds room: beside the stop, clear of the route, the dots and each other.
        Layout(content = { shown.forEach { (_, stop) -> StopLabel(stop) } }, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
            val names = measurables.map { it.measure(androidx.compose.ui.unit.Constraints()) }
            fun at(lat: Double, lon: Double) = place(lat, lon).let { ScreenPoint(it.x, it.y) }
            val lines = scene.lines.map { line -> line.points.map { at(it.lat, it.lon) } }
            val dots = scene.stops.map { s -> at(s.lat, s.lon).let { ScreenDot(it.x, it.y, stopRadius(s).dp.toPx()) } }
            val marks = listOfNotNull(
                scene.marker?.let { m -> at(m.lat, m.lon).let { ScreenDot(it.x, it.y, 16.dp.toPx()) } },
                scene.train?.let { t -> at(t.lat, t.lon).let { ScreenDot(it.x, it.y, 15.dp.toPx()) } },
            )
            val inputs = shown.mapIndexed { k, (i, stop) ->
                val p = at(stop.lat, stop.lon)
                val gap = labelGap(stop).dp.toPx()
                LabelInput(i, p.x, p.y, names[k].width.toFloat(), names[k].height.toFloat(), gap, labelRank(stop), stop.highlight != null, mapName(stop.name))
            }
            val space = LabelSpace(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), inset.toFloat(), lines, dots, marks)
            val places = placeLabels(inputs, space).associateBy { it.id }
            layout(constraints.maxWidth, constraints.maxHeight) {
                shown.forEachIndexed { k, (i, _) -> places[i]?.let { names[k].place(it.left, it.top) } }
            }
        }
        scene.marker?.let { m ->
            m.heading?.let { heading ->
                val at = place(m.lat, m.lon)
                DirectionArrow(heading, faded = m.stale, modifier = Modifier.centeredAt(at, with(density) { 44.dp.roundToPx() }))
            }
        }
        scene.train?.let { train ->
            val at = place(train.lat, train.lon)
            TrainBadge(Modifier.centeredAt(at, with(density) { 30.dp.roundToPx() }))
        }
    }
}

/** How far names keep from a stop's centre, in dp, its ring included: the one that matters now largest, then the ends and changes. */
private fun stopRadius(stop: MapStop): Int = if (stop.highlight != null) 8 else if (stop.role != StopRole.Stop) 6 else 4

/** Between a stop and its name, in dp. */
private fun labelGap(stop: MapStop): Int = if (stop.highlight != null) 9 else if (stop.role != StopRole.Stop) 7 else 5

/**
 * The room the camera keeps around the route, in px as left, top, right,
 * bottom: enough for a name above the top stop and below the bottom one;
 * full screen clear of the [controls] (under them upright, beside them on a
 * phone on its side), the close button and the navigation bar (the web's
 * margins() in TripMap.svelte).
 */
private fun mapMargins(density: Density, full: Boolean, width: Int, height: Int, controls: Rect?, navigation: Int): IntArray = with(density) {
    // Under the view chip (12 + 32) with room for a name above the top stop.
    if (!full) return intArrayOf(32.dp.roundToPx(), 60.dp.roundToPx(), 32.dp.roundToPx(), 40.dp.roundToPx())
    val below = controls?.bottom?.toInt() ?: 140.dp.roundToPx()
    val beside = controls?.let { width - it.left.toInt() } ?: 300.dp.roundToPx()
    if (width > height) {
        intArrayOf(80.dp.roundToPx(), 56.dp.roundToPx(), beside + 32.dp.roundToPx(), navigation + 56.dp.roundToPx())
    } else {
        intArrayOf(48.dp.roundToPx(), below + 32.dp.roundToPx(), 48.dp.roundToPx(), navigation + 72.dp.roundToPx())
    }
}

/** Places a child of [size] px centred on [at]. */
private fun Modifier.centeredAt(at: PointF, size: Int) = layout { measurable, _ ->
    val p = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(size, size))
    layout(0, 0) { p.place(at.x.roundToInt() - size / 2, at.y.roundToInt() - size / 2) }
}

/** How a stop's name is set on the map. */
private val nameStyle = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.12.sp)

/**
 * A stop's name: text with a halo in the map's tone, like the map's own
 * names but in the app's type and ink; the stop that matters now as a
 * burgundy chip (abeona-design.md §4, Map).
 */
@Composable
private fun StopLabel(stop: MapStop, modifier: Modifier = Modifier) {
    val name = mapName(stop.name)
    if (stop.highlight != null) {
        Surface(shape = CircleShape, color = burgundy.container, contentColor = burgundy.content, shadowElevation = 2.dp, modifier = modifier.alpha(if (stop.passed) 0.6f else 1f)) {
            Text(name, style = nameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp).widthIn(max = 200.dp))
        }
        return
    }
    val halo = mapGround()
    Box(modifier.alpha(if (stop.passed) 0.6f else 1f).padding(horizontal = 2.dp)) {
        Text(name, style = nameStyle.copy(color = halo, drawStyle = Stroke(width = with(LocalDensity.current) { 3.dp.toPx() }, join = StrokeJoin.Round)), maxLines = 1)
        Text(name, style = nameStyle.copy(drawStyle = Fill), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

/** The map's own tone, which casings and halos are drawn in. */
@Composable
private fun mapGround(): Color = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF262624) else Color.White

@Composable
private fun DirectionArrow(heading: Int, faded: Boolean, modifier: Modifier) {
    val fill = burgundy.container
    Canvas(modifier.alpha(if (faded) 0.45f else 1f)) {
        rotate(heading.toFloat()) {
            val c = size.width / 2
            val tip = Path().apply {
                moveTo(c, 5.dp.toPx())
                lineTo(c + 5.dp.toPx(), 13.dp.toPx())
                lineTo(c - 5.dp.toPx(), 13.dp.toPx())
                close()
            }
            drawPath(tip, Color.White, style = Stroke(2.5.dp.toPx(), join = StrokeJoin.Round))
            drawPath(tip, fill)
        }
    }
}

/** The train to catch, on its way here: a badge (abeona-design.md §7), the glyph in the muted ring of a part still ahead. */
@Composable
private fun TrainBadge(modifier: Modifier) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 3.dp, border = androidx.compose.foundation.BorderStroke(2.dp, muted), modifier = modifier) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Train, contentDescription = null, tint = muted, modifier = Modifier.size(16.dp))
        }
    }
}

// ── Without MapLibre ──────────────────────────────────────────────────────

/** The scene drawn by coordinates on a soft grid where MapLibre cannot run (the screenshot tests): no tiles, same shapes and names. */
@Composable
private fun SchematicTripMap(scene: MapScene, context: List<Leg>, modifier: Modifier, frame: List<MapPoint>, full: Boolean, margins: (Int, Int) -> IntArray) {
    val background = MaterialTheme.colorScheme.surfaceContainer
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val water = MaterialTheme.colorScheme.surfaceContainerHighest
    val ride = burgundy.container
    val broken = bad.fill.container
    val walk = MaterialTheme.colorScheme.outline
    val quiet = muted
    val surface = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurface
    val strongText = burgundy.content
    val ground = mapGround()
    val measurer = rememberTextMeasurer()
    Canvas(modifier.background(background)) {
        val step = 36.dp.toPx()
        var x = 0f
        while (x < size.width) { drawLine(grid, Offset(x, 0f), Offset(x, size.height)); x += step }
        var y = 0f
        while (y < size.height) { drawLine(grid, Offset(0f, y), Offset(size.width, y)); y += step }
        // A river, so it reads as a map.
        val river = Path().apply {
            moveTo(0f, size.height * 0.7f)
            cubicTo(size.width * 0.3f, size.height * 0.55f, size.width * 0.5f, size.height * 0.95f, size.width, size.height * 0.8f)
        }
        drawPath(river, water, style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round))

        // Web Mercator, so the shape matches the real map's; the camera's points fill the box, a single one at street level.
        fun mercatorY(lat: Double) = ln(tan(PI / 4 + Math.toRadians(lat) / 2))
        val all = frame.ifEmpty { scene.whole }
        if (all.isEmpty()) return@Canvas
        val minX = all.minOf { it.lon }; val maxX = all.maxOf { it.lon }
        val minY = all.minOf { mercatorY(it.lat) }; val maxY = all.maxOf { mercatorY(it.lat) }
        val (left, top, right, bottom) = margins(size.width.toInt(), size.height.toInt()).toList()
        val street = 0.01
        val spanX = (maxX - minX).coerceAtLeast(street) * PI / 180
        val spanY = (maxY - minY).coerceAtLeast(street * PI / 180)
        val roomX = size.width - left - right
        val roomY = size.height - top - bottom
        val scale = minOf(roomX / spanX, roomY / spanY).toFloat()
        val midX = (minX + maxX) / 2 * PI / 180
        val midY = (minY + maxY) / 2
        fun place(p: MapPoint) = Offset(
            left + roomX / 2 + ((p.lon * PI / 180 - midX)).toFloat() * scale,
            top + roomY / 2 - (mercatorY(p.lat) - midY).toFloat() * scale,
        )
        fun path(points: List<MapPoint>) = Path().apply {
            val o = points.map(::place)
            moveTo(o[0].x, o[0].y); o.drop(1).forEach { lineTo(it.x, it.y) }
        }
        context.filter { !it.isWalk }.forEach { leg ->
            val pts = legPoints(leg)
            if (pts.size >= 2) drawPath(path(pts), quiet.copy(alpha = 0.4f), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
        scene.lines.forEach { line ->
            if (line.points.size < 2) return@forEach
            val p = path(line.points)
            when (line.kind) {
                LineKind.Walk -> drawPath(p, walk, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx()))))
                LineKind.Approach -> drawPath(p, quiet.copy(alpha = 0.8f), style = Stroke(2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 7.dp.toPx()))))
                else -> {
                    val colour = when (line.kind) {
                        LineKind.Cancelled -> broken
                        LineKind.Later -> quiet.copy(alpha = 0.6f)
                        LineKind.Ahead -> ride.copy(alpha = 0.5f)
                        else -> ride
                    }
                    val width = if (line.kind == LineKind.Later) 3.dp.toPx() else RIDE_WIDTH.toFloat().dp.toPx()
                    if (line.estimated) {
                        drawPath(p, colour, style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 12.dp.toPx()))))
                    } else {
                        if (line.kind != LineKind.Later) drawPath(p, ground.copy(alpha = 0.9f), style = Stroke(width + (2 * CASING).toFloat().dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(p, colour, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            }
        }
        scene.stops.forEach { stop ->
            val c = place(MapPoint(stop.lon, stop.lat))
            val big = stop.role != StopRole.Stop
            val radius = (if (stop.highlight != null) 6f else if (big) 4.5f else 2.5f).dp.toPx()
            val ring = if (stop.highlight != null) ride else if (stop.passed) quiet else ink
            val fill = if (stop.role == StopRole.End && !stop.passed) ink else surface
            drawCircle(fill, radius = radius, center = c)
            drawCircle(ring, radius = radius, center = c, style = Stroke((if (stop.highlight != null) 2.5f else if (big) 2f else 1.5f).dp.toPx()))
        }
        scene.train?.let { t ->
            val c = place(MapPoint(t.lon, t.lat))
            drawCircle(surface, radius = 15.dp.toPx(), center = c)
            drawCircle(quiet, radius = 15.dp.toPx(), center = c, style = Stroke(2.dp.toPx()))
            drawRoundRect(quiet, topLeft = Offset(c.x - 5.dp.toPx(), c.y - 6.dp.toPx()), size = androidx.compose.ui.geometry.Size(10.dp.toPx(), 11.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
        }
        scene.marker?.let { m ->
            val c = place(MapPoint(m.lon, m.lat))
            val a = if (m.stale) 0.45f else 1f
            drawCircle(ride.copy(alpha = 0.22f * a), radius = 14.dp.toPx(), center = c)
            if (m.kind == MarkerKind.Timetable) {
                drawCircle(surface, radius = 6.5.dp.toPx(), center = c)
                drawCircle(ride, radius = 6.5.dp.toPx(), center = c, style = Stroke(2.5.dp.toPx()))
            } else {
                drawCircle(Color.White.copy(alpha = a), radius = 7.75.dp.toPx(), center = c)
                drawCircle(ride.copy(alpha = a), radius = 5.25.dp.toPx(), center = c)
            }
            m.heading?.let { h ->
                rotate(h.toFloat(), pivot = c) {
                    val tip = Path().apply {
                        moveTo(c.x, c.y - 17.dp.toPx())
                        lineTo(c.x + 5.dp.toPx(), c.y - 9.dp.toPx())
                        lineTo(c.x - 5.dp.toPx(), c.y - 9.dp.toPx())
                        close()
                    }
                    drawPath(tip, ride.copy(alpha = a))
                }
            }
        }
        // The names, as the map overlay places them (placeLabels).
        val shown = scene.stops.withIndex().filter { (_, stop) -> stop.named || (full && stop.role != StopRole.Stop) }
        val texts = shown.map { (_, stop) ->
            measurer.measure(mapName(stop.name), nameStyle.copy(color = if (stop.highlight != null) strongText else ink))
        }
        // The halos as layouts of their own: drawText's colour does not reach a layout's own spans.
        val halos = shown.map { (_, stop) -> measurer.measure(mapName(stop.name), nameStyle.copy(color = ground, drawStyle = Stroke(3.dp.toPx(), join = StrokeJoin.Round))) }
        fun at(p: MapPoint) = place(p).let { ScreenPoint(it.x, it.y) }
        val inputs = shown.mapIndexed { k, (i, stop) ->
            val p = at(MapPoint(stop.lon, stop.lat))
            val chip = stop.highlight != null
            LabelInput(i, p.x, p.y, texts[k].size.width + (if (chip) 16 else 4).dp.toPx(), texts[k].size.height + (if (chip) 2 else 0).dp.toPx(), labelGap(stop).dp.toPx(), labelRank(stop), stop.highlight != null, mapName(stop.name))
        }
        val space = LabelSpace(
            size.width, size.height, 6.dp.toPx(),
            scene.lines.map { line -> line.points.map(::at) },
            scene.stops.map { s -> at(MapPoint(s.lon, s.lat)).let { ScreenDot(it.x, it.y, stopRadius(s).dp.toPx()) } },
            listOfNotNull(
                scene.marker?.let { m -> at(MapPoint(m.lon, m.lat)).let { ScreenDot(it.x, it.y, 16.dp.toPx()) } },
                scene.train?.let { t -> at(MapPoint(t.lon, t.lat)).let { ScreenDot(it.x, it.y, 15.dp.toPx()) } },
            ),
        )
        val places = placeLabels(inputs, space).associateBy { it.id }
        shown.forEachIndexed { k, (i, stop) ->
            val spot = places[i] ?: return@forEachIndexed
            val w = inputs[k].width
            val h = inputs[k].height
            val alpha = if (stop.passed) 0.6f else 1f
            if (stop.highlight != null) {
                drawRoundRect(ride.copy(alpha = alpha), topLeft = Offset(spot.left.toFloat(), spot.top.toFloat()), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
                drawText(texts[k], topLeft = Offset(spot.left + 8.dp.toPx(), spot.top + 1.dp.toPx()), alpha = alpha)
            } else {
                val at = Offset(spot.left + 2.dp.toPx(), spot.top.toFloat())
                drawText(halos[k], topLeft = at, alpha = alpha)
                // Fill said again: the halo's stroke otherwise stays on the shared text paint.
                drawText(texts[k], topLeft = at, alpha = alpha, drawStyle = Fill)
            }
        }
    }
}
