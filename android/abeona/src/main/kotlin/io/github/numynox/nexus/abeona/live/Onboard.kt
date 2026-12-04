package io.github.numynox.nexus.abeona.live

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.github.numynox.nexus.abeona.data.Leg
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * What the train's own Wi-Fi says: the strongest sign that this phone is on
 * a given train, with its speed and next stop. Read from DB's ICE Portal or
 * ÖBB's Railnet while the phone is on that Wi-Fi; neither is a public API,
 * so every field is optional and anything unexpected reads as "not on board"
 * (decisions/2026-11-03-abeona-fare-rules-and-device-signals.md).
 */
data class OnboardStatus(
    /** "ICE Portal" or "ÖBB Railnet", for the hero's small print. */
    val portal: String,
    /** "ICE", "RJX". */
    val trainType: String?,
    /** "25", "860": the number on the board, not the trainset. */
    val trainNumber: String?,
    val speedKmh: Double?,
    val lat: Double?,
    val lon: Double?,
    val nextStop: String?,
    /** The next stop's expected arrival, else its planned one. */
    val nextStopAt: Instant?,
    val nextTrack: String?,
    /** When this was read. */
    val at: Instant,
    /**
     * Why the train is late, as the portal prints it (DB's German text): the
     * first reason given for the next stop not yet passed. ICE Portal only.
     */
    val delayReason: String? = null,
    /** The side the doors open on, by station name as the portal names it. ÖBB Railnet only. */
    val exitSides: Map<String, ExitSide> = emptyMap(),
    /** The trainset ("ICE1166"), which does not change while one rides it. ICE Portal only. */
    val vehicle: String? = null,
    /** The kind of train, from DB's class number ("412" → "ICE 4"). ICE Portal only. */
    val model: String? = null,
) {
    val trainLabel: String? get() = listOfNotNull(trainType, trainNumber).joinToString(" ").ifEmpty { null }
}

/** Which side of the train to get out on, in the direction of travel. */
enum class ExitSide(val word: String) {
    Left("left"),
    Right("right");

    companion object {
        /** "left", "links", "L" and the other side alike, any case; anything else is not known. */
        fun of(value: String?): ExitSide? = when (value?.trim()?.lowercase()) {
            "left", "links", "l" -> Left
            "right", "rechts", "r" -> Right
            else -> null
        }
    }
}

/** "Frankfurt(Main)Hbf" → "frankfurt": a station's town, to match a portal's own name for a stop. */
private fun town(name: String): String =
    name.substringBefore('(').substringBefore(" Hbf").substringBefore(" Hauptbahnhof").trim().lowercase()

/**
 * The side the doors open on at [station], when the train's Wi-Fi says:
 * its name as the portal writes it, the same or the same town.
 */
fun exitSideAt(onboard: OnboardStatus?, station: String): ExitSide? {
    val sides = onboard?.exitSides?.takeIf { it.isNotEmpty() } ?: return null
    sides.entries.firstOrNull { it.key.equals(station, ignoreCase = true) }?.let { return it.value }
    val wanted = town(station).takeIf { it.isNotEmpty() } ?: return null
    return sides.entries.firstOrNull { town(it.key) == wanted }?.value
}

/** Where the phone asks; replaced in screenshot tests. */
fun interface OnboardSource {
    suspend fun status(): OnboardStatus?
}

private val Lenient = Json { ignoreUnknownKeys = true; isLenient = true }

private fun JsonElement?.obj(): JsonObject? = this as? JsonObject
private fun JsonElement?.prim(): JsonPrimitive? = this as? JsonPrimitive
private fun JsonElement?.str(): String? = prim()?.takeIf { it.isString || it.content.isNotBlank() }?.content?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
private fun JsonElement?.num(): Double? = prim()?.let { it.doubleOrNull ?: it.content.trim().replace(',', '.').toDoubleOrNull() }
private fun JsonElement?.long(): Long? = prim()?.longOrNull

/** A train number without its padding: "0597" → "597". */
private fun number(value: String?): String? = value?.filter { it.isDigit() }?.trimStart('0')?.ifEmpty { null }

/**
 * DB's ICE Portal: `api1/rs/status` (speed, position, train type; on newer
 * portals also the train number, `vzn`) and its trip answer: `api1/rs/trip`
 * on newer portals (flat, [parseNewerTrip]), `api1/rs/tripInfo/trip` on older
 * ones. Null unless the status looks like one, so a captive portal or an
 * unrelated answer is never "on board".
 */
fun parseIcePortal(statusJson: String, tripJson: String?, at: Instant): OnboardStatus? {
    val status = runCatching { Lenient.parseToJsonElement(statusJson).obj() }.getOrNull() ?: return null
    val speed = status["speed"].num()
    val lat = status["latitude"].num()
    val lon = status["longitude"].num()
    if (speed == null && lat == null) return null
    val answer = tripJson?.let { runCatching { Lenient.parseToJsonElement(it).obj() }.getOrNull() }
    answer?.takeIf { "trip" !in it && it["stops"] is JsonArray }?.let { return parseNewerTrip(status, it, at) }
    val trip = answer?.get("trip").obj()
    val nextEva = trip?.get("stopInfo").obj()?.let { it["actualNext"].str() ?: it["scheduledNext"].str() }
    val stops = (trip?.get("stops") as? JsonArray).orEmpty().mapNotNull { it.obj() }
    val next = stops.firstOrNull { it["station"].obj()?.get("evaNr").str() == nextEva }
        ?: stops.firstOrNull { it["info"].obj()?.get("passed")?.prim()?.content == "false" }
    val timetable = next?.get("timetable").obj()
    val arrivalMs = timetable?.let { it["actualArrivalTime"].long() ?: it["scheduledArrivalTime"].long() }
    // Why it is late: the next stop's reasons, the first one, as printed.
    val reason = (next?.get("delayReasons") as? JsonArray).orEmpty().firstNotNullOfOrNull { it.obj()?.get("text").str() }
    return OnboardStatus(
        portal = "ICE Portal",
        trainType = trip?.get("trainType").str() ?: status["trainType"].str(),
        trainNumber = number(trip?.get("vzn").str()) ?: number(status["vzn"].str()),
        speedKmh = speed,
        lat = lat,
        lon = lon,
        nextStop = next?.get("station").obj()?.get("name").str(),
        nextStopAt = arrivalMs?.let(Instant::ofEpochMilli),
        nextTrack = next?.get("track").obj()?.let { it["actual"].str() ?: it["scheduled"].str() },
        at = at,
        delayReason = reason,
        vehicle = status["tzn"].str(),
        model = iceModel(status["series"].str()),
    )
}

/** DB's ICE classes by the name passengers know them by; null for one not listed. */
fun iceModel(series: String?): String? = when (series?.trim()) {
    "401" -> "ICE 1"
    "402" -> "ICE 2"
    "403", "406", "407" -> "ICE 3"
    "408" -> "ICE 3neo"
    "411", "415" -> "ICE T"
    "412" -> "ICE 4"
    else -> null
}

/**
 * The newer portal's `api1/rs/trip`: the train ("displayValue": "ICE 683",
 * "vzn") and its stops in order, each with ISO times and platforms, the next
 * one by index ("actualNextStop").
 */
private fun parseNewerTrip(status: JsonObject, trip: JsonObject, at: Instant): OnboardStatus {
    val stops = (trip["stops"] as? JsonArray).orEmpty().mapNotNull { it.obj() }
    val next = trip["actualNextStop"].long()?.toInt()?.let { stops.getOrNull(it) }
    val time = next?.let { it["actualTime"].str() ?: it["scheduledTime"].str() }?.let { runCatching { Instant.parse(it) }.getOrNull() }
    val reason = (next?.get("notifications") as? JsonArray).orEmpty()
        .firstNotNullOfOrNull { it.str() ?: it.obj()?.let { n -> n["text"].str() ?: n["message"].str() } }
    return OnboardStatus(
        portal = "ICE Portal",
        trainType = status["trainType"].str() ?: trip["displayValue"].str()?.substringBefore(' ')?.takeIf { it.any(Char::isLetter) },
        trainNumber = number(trip["vzn"].str()) ?: number(status["vzn"].str()),
        speedKmh = status["speed"].num(),
        lat = status["latitude"].num(),
        lon = status["longitude"].num(),
        nextStop = next?.get("stationName").str(),
        nextStopAt = time,
        nextTrack = next?.let { it["actualPlatform"].str() ?: it["scheduledPlatform"].str() },
        at = at,
        delayReason = reason,
        vehicle = status["tzn"].str(),
        model = iceModel(status["series"].str()),
    )
}

/** The last train a portal named with its number, so one lost answer does not lose it. */
data class KnownTrain(val portal: String, val vehicle: String?, val type: String?, val number: String, val at: Instant)

/** How long a train number the portal gave stands in for one it did not. */
val KNOWN_TRAIN_FOR: Duration = Duration.ofMinutes(30)

/**
 * [status] with the train number filled in from [known] when the portal left
 * it out (its trip answer is the slow one and can time out on a busy train),
 * and what to remember next. Only for the same portal and trainset (or type,
 * where the portal names no trainset), and for [KNOWN_TRAIN_FOR].
 */
fun withKnownTrain(status: OnboardStatus?, known: KnownTrain?): Pair<OnboardStatus?, KnownTrain?> {
    if (status == null) return null to known
    status.trainNumber?.let { number ->
        return status to KnownTrain(status.portal, status.vehicle, status.trainType, number, status.at)
    }
    val k = known ?: return status to null
    val sameTrain = k.portal == status.portal &&
        (k.vehicle == null || status.vehicle == null || k.vehicle == status.vehicle) &&
        (k.type == null || status.trainType == null || k.type.equals(status.trainType, ignoreCase = true))
    val recent = !status.at.isBefore(k.at) && Duration.between(k.at, status.at) <= KNOWN_TRAIN_FOR
    if (!sameTrain || !recent) return status to null
    return status.copy(trainNumber = k.number, trainType = status.trainType ?: k.type) to k
}

/** A Railnet name: a plain string or {"de": …, "en": …}. */
private fun JsonElement?.label(): String? = str() ?: obj()?.let { it["en"].str() ?: it["de"].str() ?: it.values.firstOrNull().str() }

/** "12:34" today in Austria, or an ISO instant. */
private fun railnetTime(value: String?, today: LocalDate, zone: ZoneId): Instant? {
    val v = value ?: return null
    runCatching { return Instant.parse(v) }
    return runCatching { LocalTime.parse(v).atDate(today).atZone(zone).toInstant() }.getOrNull()
}

/**
 * ÖBB's Railnet: `assets/media/fis/combined.json` (train, next station) and
 * `api/speed`. Null unless the train is named.
 */
fun parseRailnet(combinedJson: String, speedText: String?, at: Instant): OnboardStatus? {
    val fis = runCatching { Lenient.parseToJsonElement(combinedJson).obj() }.getOrNull() ?: return null
    val type = fis["trainType"].str()
    val number = number(fis["tripNumber"].str() ?: fis["trainNumber"].str())
    if (type == null && number == null) return null
    val zone = ZoneId.of("Europe/Vienna")
    val next = fis["nextStation"].obj()
    val arrival = next?.get("arrival").obj()
    val speed = speedText?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: fis["speed"].num() ?: fis["latestSpeed"].num()
    return OnboardStatus(
        portal = "ÖBB Railnet",
        trainType = type,
        trainNumber = number,
        speedKmh = speed,
        lat = fis["latitude"].num(),
        lon = fis["longitude"].num(),
        nextStop = next?.get("name").label(),
        nextStopAt = railnetTime(arrival?.get("forecast").str() ?: arrival?.get("scheduled").str(), at.atZone(zone).toLocalDate(), zone),
        nextTrack = next?.get("track").label(),
        at = at,
        exitSides = exitSides(fis),
    )
}

/** Railnet's `stations[].exitSide`, by station name: only the sides it names plainly. */
private fun exitSides(fis: JsonObject): Map<String, ExitSide> =
    (fis["stations"] as? JsonArray).orEmpty().mapNotNull { it.obj() }.mapNotNull { station ->
        val name = station["name"].label() ?: return@mapNotNull null
        val side = ExitSide.of(station["exitSide"].str()) ?: return@mapNotNull null
        name to side
    }.toMap()

/**
 * The ride of [legs] the on-board Wi-Fi names: same train number, and the
 * same type when both are known ("ICE 25" for ICE + 25). Null when none fits.
 */
fun matchOnboardLeg(legs: List<Leg>, status: OnboardStatus?): Int? {
    val wanted = number(status?.trainNumber) ?: return null
    val type = status?.trainType?.uppercase()
    return legs.indices.firstOrNull { i ->
        val leg = legs[i]
        if (leg.isWalk) return@firstOrNull false
        val name = leg.lineName ?: return@firstOrNull false
        val legNumber = number(name.substringAfterLast(' ').takeIf { ' ' in name } ?: name.dropWhile { !it.isDigit() })
        val legType = leg.product?.uppercase()
        legNumber == wanted && (type == null || legType == null || legType == type || type.startsWith(legType) || legType.startsWith(type))
    }
}

/**
 * Asks the portals over the Wi-Fi network itself — a train's Wi-Fi often has
 * no validated internet, so Android would send ordinary requests over mobile
 * data, where the portals do not answer. Short timeouts, at most one portal
 * answering, every failure is "not on board".
 */
class OnboardWifi(private val context: Context) : OnboardSource {
    override suspend fun status(): OnboardStatus? = withContext(Dispatchers.IO) {
        val network = wifi() ?: return@withContext null
        val now = Instant.now()
        val read = runCatching {
            get(network, ICE_STATUS)?.let { status ->
                // The newer portal's trip first; the older one answers it with 404 at once.
                val trip = get(network, ICE_TRIP, TRIP_TIMEOUT_MS) ?: get(network, ICE_TRIP_OLDER, TRIP_TIMEOUT_MS)
                parseIcePortal(status, trip, now)
            }
        }.getOrNull() ?: runCatching {
            get(network, RAILNET_COMBINED)?.let { combined -> parseRailnet(combined, get(network, RAILNET_SPEED), now) }
        }.getOrNull()
        synchronized(this@OnboardWifi) {
            val (status, next) = withKnownTrain(read, known)
            known = next
            status
        }
    }

    /** The train last named with its number (withKnownTrain); shared by everything that asks. */
    private var known: KnownTrain? = null

    private fun wifi(): Network? {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
        @Suppress("DEPRECATION")
        return manager.allNetworks.firstOrNull { manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
    }

    private fun get(network: Network, url: String, timeout: Int = TIMEOUT_MS): String? {
        val connection = network.openConnection(URL(url)) as HttpURLConnection
        return try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = timeout
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode != 200) return null
            connection.inputStream.bufferedReader().use { it.readText().take(MAX_CHARS) }
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val TIMEOUT_MS = 2_500
        /** The trip answer carries every stop and comes slowly on a busy train: it gets longer. */
        private const val TRIP_TIMEOUT_MS = 6_000
        private const val MAX_CHARS = 512 * 1024
        const val ICE_STATUS = "https://iceportal.de/api1/rs/status"
        const val ICE_TRIP = "https://iceportal.de/api1/rs/trip"
        const val ICE_TRIP_OLDER = "https://iceportal.de/api1/rs/tripInfo/trip"
        const val RAILNET_COMBINED = "https://railnet.oebb.at/assets/media/fis/combined.json"
        const val RAILNET_SPEED = "https://railnet.oebb.at/api/speed"
    }
}
