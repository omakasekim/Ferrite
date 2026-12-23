package dev.omakasekim.ferrite

import dev.omakasekim.ferrite.airport.Flights
import dev.omakasekim.ferrite.airport.Movement
import dev.omakasekim.ferrite.bus.BusFeed
import dev.omakasekim.ferrite.bus.BusFeedException
import dev.omakasekim.ferrite.core.epochOfKst
import dev.omakasekim.ferrite.core.kstOf
import dev.omakasekim.ferrite.live.FeedException
import dev.omakasekim.ferrite.live.SeoulArrivalDto
import dev.omakasekim.ferrite.live.SeoulArrivals
import dev.omakasekim.ferrite.platform.KeyValueStore
import dev.omakasekim.ferrite.transit.WorldTransit
import dev.omakasekim.ferrite.trip.TripPlan
import dev.omakasekim.ferrite.trip.TripStore
import dev.omakasekim.ferrite.walk.WalkProfile
import dev.omakasekim.ferrite.walk.WalkGraph
import dev.omakasekim.ferrite.walk.WalkRouter
import dev.omakasekim.ferrite.walk.WalkService
import dev.omakasekim.ferrite.core.LatLng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Late, damaged and missing answers must never come out as facts. All feed answers here are invented. */
class HonestDataTest {
    private val now = epochOfKst(2026, 12, 22, 14, 0, 0)

    private fun row(text: String, seconds: String = "180", at: String = "2026-12-22 13:59:50", code: String = "99", message: String = "", kind: String? = "일반") =
        SeoulArrivalDto(subwayId = "1075", trainLineNm = text, barvlDt = seconds, recptnDt = at, arvlCd = code, arvlMsg2 = message, btrainSttus = kind, bstatnNm = "왕십리", btrainNo = "1")

    private fun approaches(vararg rows: SeoulArrivalDto, next: String = "매탄권선") = SeoulArrivals.approaches(rows.toList(), 1075, next, now)

    @Test
    fun holidaysRunTheSundayService() {
        fun day(y: Int, m: Int, d: Int, h: Int = 12) = kstOf(epochOfKst(y, m, d, h, 0, 0)).serviceWeekday
        assertEquals(6, day(2026, 12, 25))
        assertEquals(6, day(2026, 12, 26, 1), "the small hours belong to Christmas")
        assertEquals(3, day(2026, 12, 25, 1), "the small hours belong to Thursday")
        assertEquals(4, kstOf(epochOfKst(2026, 12, 25, 12, 0, 0)).weekday, "the calendar still says Friday")
    }

    @Test
    fun anOldReportIsNotCountedFromNow() {
        assertEquals(1, approaches(row("왕십리행 - 매탄권선방면")).size)
        assertTrue(approaches(row("왕십리행 - 매탄권선방면", at = "2026-12-22 13:30:00")).isEmpty())
        assertTrue(approaches(row("왕십리행 - 매탄권선방면", at = "")).isEmpty())
    }

    @Test
    fun aReportWithNoTimeAndNoPlaceGivesNoTime() {
        assertTrue(approaches(row("왕십리행 - 매탄권선방면", seconds = "0", message = "운행 정보 확인 중")).isEmpty())
    }

    @Test
    fun aDirectionIsNotMistakenForALongerName() {
        val away = row("왕십리행 - 수원시청방면")
        assertTrue(approaches(away, next = "수원").isEmpty())
        assertEquals(1, approaches(away, next = "수원시청").size)
        assertEquals(1, approaches(row("왕십리행 - 총신대입구(이수)방면"), next = "이수").size)
    }

    @Test
    fun aBlankTrainKindIsNotAnExpress() {
        assertFalse(approaches(row("왕십리행 - 매탄권선방면", kind = "")).single().express)
        assertTrue(approaches(row("왕십리행 - 매탄권선방면", kind = "급행")).single().express)
    }

    @Test
    fun anUnreadableArrivalAnswerIsAFailure() {
        for (text in listOf("{}", "<html>", "", "{\"realtimeArrivalList\":[{")) assertFailsWith<FeedException>(text) { SeoulArrivals.parse(text) }
    }

    @Test
    fun aRefusedBusRequestIsNotAnEmptyStop() {
        val refused = """{"response":{"header":{"resultCode":"22","resultMsg":"LIMITED NUMBER OF SERVICE REQUESTS EXCEEDS ERROR"}}}"""
        assertFailsWith<BusFeedException> { BusFeed.parseNationalArrivals(refused) }
        for (text in listOf("{}", "[]", "nonsense{")) {
            assertFailsWith<BusFeedException>(text) { BusFeed.parseNationalArrivals(text) }
            assertFailsWith<BusFeedException>(text) { BusFeed.parseSeoulArrivals(text) }
        }
        assertTrue(BusFeed.parseNationalArrivals("""{"response":{"header":{"resultCode":"00"},"body":{"items":""}}}""").isEmpty())
    }

    @Test
    fun aFlightDelayedPastMidnightStaysLast() {
        val text = """{"response":{"body":{"items":[{"flightId":"LATE","scheduleDateTime":"2350","estimatedDateTime":"0020"},{"flightId":"NOON","scheduleDateTime":"1200","estimatedDateTime":"1200"}]}}}"""
        assertEquals(listOf("NOON", "LATE"), Flights.parse(text, Movement.DEPARTURE).map { it.number })
    }

    @Test
    fun aCancelledServiceIsNotOffered() {
        fun trip(cancelled: Boolean) = """{"duration":600,"startTime":"2026-12-22T05:00:00Z","endTime":"2026-12-22T05:10:00Z","legs":[{"mode":"BUS","duration":600,"cancelled":$cancelled}]}"""
        assertEquals(1, WorldTransit.parse("""{"itineraries":[${trip(true)},${trip(false)}]}""").size)
    }

    private class MemoryStore(val values: HashMap<String, String?> = HashMap()) : KeyValueStore {
        override fun getString(key: String) = values[key]
        override fun putString(key: String, value: String?) { values[key] = value }
    }

    @Test
    fun storedTripsSurviveUpdatesAndDamage() {
        val old = MemoryStore(hashMapOf("trip" to """{"days":[{"stops":[{"name":"서울역","lat":37.55,"lon":126.97}]}]}"""))
        assertEquals("서울역", TripStore(old).load().days.single().stops.single().name)
        val newer = MemoryStore(hashMapOf("trip" to """{"days":[{"stops":[{"name":"서울역","lat":37.55,"lon":126.97,"stayMinutes":null,"colour":"red"}]}],"version":9}"""))
        assertEquals(60, TripStore(newer).load().days.single().stops.single().stayMinutes)
        // The screen always shows a day, so a plan has at least one.
        assertEquals(1, TripStore(MemoryStore(hashMapOf("trip" to """{"days":[]}"""))).load().days.size)
        // A plan that cannot be read is put aside before the next save writes over it.
        val damaged = MemoryStore(hashMapOf("trip" to "{\"days\":[{\"sto"))
        val store = TripStore(damaged)
        assertEquals(TripPlan(), store.load())
        store.save(TripPlan())
        assertTrue(damaged.values.values.any { it == "{\"days\":[{\"sto" })
    }

    @Test
    fun aStepFreeRouteWithStepsIsRefused() {
        val answer = """{"trip":{"summary":{"length":0.1,"time":80},"legs":[{"shape":"_p~iF~ps|U_ulLnnqC","maneuvers":[{"type":1,"instruction":"출발","length":0.05,"begin_shape_index":0},{"type":40,"instruction":"계단을 오르세요","length":0.05,"begin_shape_index":0}]}]}}"""
        assertEquals(1, WalkService.parse(answer, WalkProfile.FASTEST).stairs)
        assertFailsWith<Exception> { WalkService.parse(answer, WalkProfile.STEP_FREE) }
    }

    /** A lit main road that bends away, against a plain road that is nearly straight. */
    @Test
    fun theBrightRouteIsTheOneItsOwnCostsPrefer() {
        fun way(id: Int, nodes: List<Pair<Int, LatLng>>, tags: String) =
            """{"type":"way","id":$id,"nodes":[${nodes.joinToString(",") { "${it.first}" }}],"geometry":[${nodes.joinToString(",") { """{"lat":${it.second.lat},"lon":${it.second.lon}}""" }}],"tags":{$tags}}"""
        val a = 1 to LatLng(37.5, 127.0)
        val b = 4 to LatLng(37.5, 127.01)
        val bend = 2 to LatLng(37.5024, 127.001)
        val middle = 3 to LatLng(37.5, 127.005)
        val graph = WalkGraph.parse("""{"elements":[${way(1, listOf(a, bend, b), "\"highway\":\"primary\",\"lit\":\"yes\"")},${way(2, listOf(a, middle, b), "\"highway\":\"unclassified\"")}]}""")
        val route = WalkRouter.route(graph, a.second, b.second, WalkProfile.BRIGHT)!!
        assertTrue(route.points.any { it.lat > 37.502 }, "a lit main road costs 0.81 a metre over 27% more metres, the plain one 1.05")
    }
}
