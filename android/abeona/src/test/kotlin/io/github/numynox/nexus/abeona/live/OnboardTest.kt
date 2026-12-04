package io.github.numynox.nexus.abeona.live

import io.github.numynox.nexus.abeona.data.Leg
import io.github.numynox.nexus.abeona.data.LegMode
import io.github.numynox.nexus.abeona.data.StopTime
import io.github.numynox.nexus.abeona.data.Stopover
import io.github.numynox.nexus.abeona.data.Trip
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The on-board portals' answers as their public descriptions show them. They
 * are not public APIs: what matters is that the known shape reads, and that
 * anything else reads as "not on board", never as a crash.
 */
class OnboardTest {
    private val at = Instant.parse("2026-11-03T10:40:00Z")

    private val iceStatus = """
        {"connection":true,"serviceLevel":"AVAILABLE_SERVICE","gpsStatus":"VALID","internet":"HIGH",
         "latitude":49.98,"longitude":9.14,"tileY":-102,"tileX":134,"series":"411","serverTime":1793702400000,
         "speed":247.0,"trainType":"ICE","tzn":"ICE1166","wagonClass":"SECOND","connectivity":{"currentState":"HIGH"}}
    """.trimIndent()

    private val iceTrip = """
        {"trip":{"tripDate":"2026-11-03","trainType":"ICE","vzn":"25","actualPosition":40000,"distanceFromLastStop":1000,
         "stopInfo":{"scheduledNext":"8000260_00","actualNext":"8000260_00","actualLast":"8000010_00","finalStationName":"Wien Hbf"},
         "stops":[
          {"station":{"evaNr":"8000105_00","name":"Frankfurt(Main)Hbf"},"timetable":{"scheduledDepartureTime":1793700000000},"track":{"scheduled":"8","actual":"8"},"info":{"passed":true}},
          {"station":{"evaNr":"8000260_00","name":"Würzburg Hbf"},"timetable":{"scheduledArrivalTime":1793704080000,"actualArrivalTime":1793704500000,"arrivalDelay":"+7"},"track":{"scheduled":"4","actual":"5"},"info":{"passed":false}}
         ]}}
    """.trimIndent()

    @Test
    fun readsTheIcePortal() {
        val status = parseIcePortal(iceStatus, iceTrip, at)!!
        assertEquals("ICE 25", status.trainLabel)
        assertEquals(247.0, status.speedKmh!!, 0.01)
        assertEquals("Würzburg Hbf", status.nextStop)
        assertEquals(Instant.ofEpochMilli(1793704500000), status.nextStopAt)
        assertEquals("5", status.nextTrack)
    }

    @Test
    fun theStatusAloneIsEnoughToBeOnBoard() {
        val status = parseIcePortal(iceStatus, null, at)!!
        assertEquals("ICE", status.trainType)
        assertNull(status.trainNumber)
        assertNull(status.nextStop)
    }

    @Test
    fun newerPortalsNameTheTrainInTheStatus() {
        // Seen on ICE 683 (trainset 9025), 2026-12-04: tripInfo/trip answered 404.
        val newer = """
            {"bapServiceStatus":"ACTIVE","connection":true,"serviceLevel":"AVAILABLE_SERVICE","gpsStatus":"VALID",
             "internet":"HIGH","latitude":50.649,"longitude":9.658,"series":"412","serverTime":1796410012995,
             "speed":180.7,"trainType":"ICE","tzn":"ICE9025","vzn":683,"launchTime":"2026-12-04T16:53:00","wagonClass":"FIRST"}
        """.trimIndent()
        val status = parseIcePortal(newer, null, at)!!
        assertEquals("ICE 683", status.trainLabel)
        assertEquals("ICE9025", status.vehicle)
        assertEquals("ICE 4", status.model)
    }

    @Test
    fun readsTheNewerPortalsTrip() {
        // Seen on ICE 683, 2026-12-04: api1/rs/trip, flat, the next stop by index (shortened to three stops).
        val status = """{"latitude":49.6,"longitude":10.6,"series":"412","speed":180.7,"trainType":"ICE","tzn":"ICE9025","vzn":683}"""
        val trip = """
            {"displayValue":"ICE 683","vzn":"683","actualFirstStop":0,"actualLastStop":2,"actualNextStop":2,"progress":86,"stops":[
             {"eventType":"DEPARTURE","stationName":"Hamburg Dammtor","stationEvaNumber":"8002548","scheduledTime":"2026-12-04T15:53:00Z","actualTime":"2026-12-04T15:53:00Z","scheduledPlatform":"4","actualPlatform":"4","cancelled":false,"additional":false,"passengerChangeAllowed":true,"notifications":[]},
             {"eventType":"ARRIVAL","stationName":"Würzburg Hbf","stationEvaNumber":"8000260","scheduledTime":"2026-12-04T19:28:00Z","actualTime":"2026-12-04T19:25:16Z","scheduledPlatform":"4","actualPlatform":"4","cancelled":false,"additional":false,"passengerChangeAllowed":true,"notifications":[]},
             {"eventType":"ARRIVAL","stationName":"Nürnberg Hbf","stationEvaNumber":"8000284","scheduledTime":"2026-12-04T20:25:00Z","actualTime":"2026-12-04T20:27:00Z","scheduledPlatform":"9","actualPlatform":"10","cancelled":false,"additional":false,"passengerChangeAllowed":true,"notifications":[]}
            ]}
        """.trimIndent()
        val read = parseIcePortal(status, trip, at)!!
        assertEquals("ICE 683", read.trainLabel)
        assertEquals("Nürnberg Hbf", read.nextStop)
        assertEquals(Instant.parse("2026-12-04T20:27:00Z"), read.nextStopAt)
        assertEquals("10", read.nextTrack)
        assertEquals("ICE 4", read.model)
        assertEquals(180.7, read.speedKmh!!, 0.01)
    }

    private val newerTrip = """
        {"displayValue":"ICE 683","vzn":"683","actualNextStop":1,"stops":[
         {"eventType":"ARRIVAL","stationName":"Würzburg Hbf","stationEvaNumber":"8000260","scheduledTime":"2026-12-04T19:28:00Z","actualTime":"2026-12-04T19:25:16Z","scheduledPlatform":"4","actualPlatform":"4","cancelled":false},
         {"eventType":"ARRIVAL","stationName":"Nürnberg Hbf","stationEvaNumber":"8000284","scheduledTime":"2026-12-04T20:25:00Z","actualTime":"2026-12-04T20:31:00Z","scheduledPlatform":"9","actualPlatform":"10","cancelled":false}
        ]}
    """.trimIndent()
    private val newerStatus = """{"gpsStatus":"VALID","latitude":49.6,"longitude":10.6,"speed":180.7,"trainType":"ICE","tzn":"ICE9025","vzn":683}"""

    private fun ice683(refreshedAt: String?) = Trip(
        id = "t", householdId = "h", originName = "Hamburg Hbf", destinationName = "Nürnberg Hbf",
        plannedDeparture = "2026-12-04T16:02:00Z", plannedArrival = "2026-12-04T20:25:00Z", refreshedAt = refreshedAt,
        legs = listOf(
            Leg(
                mode = LegMode.Train, lineName = "ICE 683", product = "ICE",
                from = StopTime(name = "Hamburg Hbf", planned = "2026-12-04T16:02:00Z"),
                to = StopTime(id = "8000284", name = "Nürnberg Hbf", planned = "2026-12-04T20:25:00Z", current = "2026-12-04T20:25:00Z", platform = "9"),
                stopovers = listOf(Stopover(id = "8000260", name = "Würzburg Hbf", plannedArrival = "2026-12-04T19:28:00Z", plannedDeparture = "2026-12-04T19:30:00Z")),
            ),
        ),
    )

    @Test
    fun theTrainsTimesStandInWhileTheTimetablesAreStale() {
        val read = parseIcePortal(newerStatus, newerTrip, Instant.parse("2026-12-04T19:40:00Z"))!!
        val stale = withTrainTimes(ice683("2026-12-04T19:30:00Z"), read).legs[0]
        assertEquals("2026-12-04T20:31:00Z", stale.to.current)
        assertEquals("10", stale.to.platform)
        // One time a stop: the departure keeps its planned two minutes behind the arrival.
        assertEquals("2026-12-04T19:27:16Z", stale.stopovers[0].departure)
        val fresh = ice683("2026-12-04T19:38:00Z")
        assertEquals(fresh, withTrainTimes(fresh, read))
    }

    @Test
    fun aStopTheTrainCancelsIsCancelledEvenWithFreshTimes() {
        val cancelled = newerTrip.replace(""""actualPlatform":"10","cancelled":false""", """"actualPlatform":"10","cancelled":true""")
        val read = parseIcePortal(newerStatus, cancelled, Instant.parse("2026-12-04T19:40:00Z"))!!
        val leg = withTrainTimes(ice683("2026-12-04T19:38:00Z"), read).legs[0]
        assertEquals(true, leg.to.cancelled)
        assertEquals("2026-12-04T20:25:00Z", leg.to.current)
    }

    @Test
    fun anInvalidFixIsNoPosition() {
        val read = parseIcePortal(newerStatus.replace("VALID", "INVALID"), newerTrip, at)!!
        assertNull(read.lat)
        assertEquals(180.7, read.speedKmh!!, 0.01)
    }

    @Test
    fun anUnlistedClassHasNoModel() {
        assertEquals("ICE T", iceModel("411"))
        assertNull(iceModel("999"))
        assertNull(iceModel(null))
    }

    @Test
    fun theTrainsetIsReadFromTheStatus() {
        assertEquals("ICE1166", parseIcePortal(iceStatus, null, at)!!.vehicle)
    }

    @Test
    fun aLostTripAnswerKeepsTheTrainNumber() {
        val (first, known) = withKnownTrain(parseIcePortal(iceStatus, iceTrip, at), null)
        assertEquals("ICE 25", first!!.trainLabel)
        // The next poll's trip answer timed out: the status alone still names ICE 25.
        val (second, stillKnown) = withKnownTrain(parseIcePortal(iceStatus, null, at.plusSeconds(15)), known)
        assertEquals("ICE 25", second!!.trainLabel)
        assertEquals(known, stillKnown)
    }

    @Test
    fun anotherTrainsetOrAnOldNumberIsNotKept() {
        val (_, known) = withKnownTrain(parseIcePortal(iceStatus, iceTrip, at), null)
        val otherSet = parseIcePortal(iceStatus.replace("ICE1166", "ICE9018"), null, at.plusSeconds(60))
        assertNull(withKnownTrain(otherSet, known).first!!.trainNumber)
        val late = parseIcePortal(iceStatus, null, at.plus(KNOWN_TRAIN_FOR).plusSeconds(1))
        assertNull(withKnownTrain(late, known).first!!.trainNumber)
        assertNull(withKnownTrain(late, known).second)
    }

    @Test
    fun offTheWifiTheNumberWaits() {
        val (_, known) = withKnownTrain(parseIcePortal(iceStatus, iceTrip, at), null)
        val (status, kept) = withKnownTrain(null, known)
        assertNull(status)
        assertEquals(known, kept)
    }

    @Test
    fun aCaptivePortalOrAnythingElseIsNotOnBoard() {
        assertNull(parseIcePortal("<html>Login</html>", null, at))
        assertNull(parseIcePortal("{\"error\":\"nope\"}", null, at))
        assertNull(parseRailnet("[]", null, at))
    }

    @Test
    fun readsRailnet() {
        val combined = """
            {"trainType":"RJX","tripNumber":"0860","destination":{"de":"Zürich HB","en":"Zurich HB"},
             "nextStation":{"name":{"de":"Linz Hbf","en":"Linz Hbf"},"arrival":{"scheduled":"12:34","forecast":"12:36"},"track":{"de":"3"}}}
        """.trimIndent()
        val status = parseRailnet(combined, "187.5", at)!!
        assertEquals("RJX 860", status.trainLabel)
        assertEquals(187.5, status.speedKmh!!, 0.01)
        assertEquals("Linz Hbf", status.nextStop)
        assertEquals("3", status.nextTrack)
        assertEquals(Instant.parse("2026-11-03T11:36:00Z"), status.nextStopAt)
    }

    /** Why the train is late: the next stop's first reason, as DB prints it. A stop passed has its own, old ones. */
    @Test
    fun readsTheDelayReasonOfTheNextStop() {
        val trip = """
            {"trip":{"trainType":"ICE","vzn":"25","stopInfo":{"actualNext":"8000260_00"},
             "stops":[
              {"station":{"evaNr":"8000105_00","name":"Frankfurt(Main)Hbf"},"info":{"passed":true},"delayReasons":[{"code":"43","text":"Verspätung eines vorausfahrenden Zuges"}]},
              {"station":{"evaNr":"8000260_00","name":"Würzburg Hbf"},"info":{"passed":false},"delayReasons":[{"code":"80","text":"Reparatur an einer Weiche"},{"code":"43","text":"Verspätung eines vorausfahrenden Zuges"}]}
             ]}}
        """.trimIndent()
        assertEquals("Reparatur an einer Weiche", parseIcePortal(iceStatus, trip, at)!!.delayReason)
        // None given: none.
        assertNull(parseIcePortal(iceStatus, iceTrip, at)!!.delayReason)
    }

    /** Which side the doors open on, by station: the words Railnet uses, any case; anything else is not known. */
    @Test
    fun readsTheExitSides() {
        val combined = """
            {"trainType":"RJX","tripNumber":"860",
             "stations":[
              {"name":{"de":"Linz Hbf","en":"Linz Hbf"},"exitSide":"right"},
              {"name":"St. Pölten Hbf","exitSide":"Links"},
              {"name":"Wien Meidling","exitSide":"R"},
              {"name":"Wien Hbf","exitSide":"both"},
              {"name":"Salzburg Hbf"}
             ]}
        """.trimIndent()
        val status = parseRailnet(combined, null, at)!!
        assertEquals(
            mapOf("Linz Hbf" to ExitSide.Right, "St. Pölten Hbf" to ExitSide.Left, "Wien Meidling" to ExitSide.Right),
            status.exitSides,
        )
        assertEquals(ExitSide.Left, exitSideAt(status, "St. Pölten Hbf"))
        // The timetable's name for the same station.
        assertEquals(ExitSide.Right, exitSideAt(status, "Linz(Donau)Hbf"))
        assertNull(exitSideAt(status, "Wien Hbf"))
        assertNull(exitSideAt(null, "Linz Hbf"))
    }

    @Test
    fun matchesTheRideByNumberAndType() {
        fun ride(name: String, product: String) = Leg(mode = LegMode.Train, lineName = name, product = product, from = StopTime(name = "a"), to = StopTime(name = "b"))
        val legs = listOf(ride("RE 4", "RE"), Leg(mode = LegMode.Walk, from = StopTime(name = "b"), to = StopTime(name = "b")), ride("ICE 25", "ICE"))
        val status = parseIcePortal(iceStatus, iceTrip, at)
        assertEquals(2, matchOnboardLeg(legs, status))
        assertNull(matchOnboardLeg(legs, status?.copy(trainNumber = "26")))
        assertNull(matchOnboardLeg(legs, status?.copy(trainType = "IC", trainNumber = "4")))
        assertNull(matchOnboardLeg(legs, null))
    }
}
