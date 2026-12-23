package dev.omakasekim.ferrite

import dev.omakasekim.ferrite.core.epochOfKst
import dev.omakasekim.ferrite.data.TransitNetwork
import dev.omakasekim.ferrite.live.BoardPath
import dev.omakasekim.ferrite.route.RouteOptions
import dev.omakasekim.ferrite.route.RoutePlanner
import dev.omakasekim.ferrite.route.TransferModel
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How trains really run on the shipped network: where they do not run through, how long they take and what they cost. */
class RealServiceTest {
    private val network = TransitNetwork.parse(File("src/commonMain/composeResources/files/network.json").readText())
    private val planner = RoutePlanner(network)

    private fun on(name: String, line: String) = network.stations.single { s -> s.name == name && s.lines.any { it.id == line } }

    /** The quickest trip that only uses one line. */
    private fun alongLine(line: String, from: String, to: String) =
        planner.pareto(on(from, line), on(to, line), RouteOptions(avoidLines = network.lines.map { it.id }.toSet() - line)).first()

    @Test
    fun branchesNeedAChange() {
        val cases = listOf(
            listOf("S5", "둔촌동", "길동", "강동"), listOf("S2", "용답", "뚝섬", "성수"), listOf("S2", "도림천", "문래", "신도림"),
            listOf("S1", "구일", "가산디지털단지", "구로"), listOf("S6", "구산", "역촌", "응암"), listOf("GJ", "신촌", "홍대입구", "가좌"),
        )
        for ((line, from, to, junction) in cases) {
            for ((a, b) in listOf(from to to, to to from)) {
                if (line == "S6" && a == "역촌") continue
                val trip = alongLine(line, a, b)
                assertEquals(1, trip.transferCount, "$line $a to $b")
                assertEquals(junction, trip.transfers.single().station.name)
                assertTrue(trip.transfers.single().waitSeconds > 0)
            }
        }
        for ((line, from, to) in listOf(Triple("S5", "천호", "길동"), Triple("S5", "천호", "둔촌동"), Triple("S1", "신도림", "구일"), Triple("S1", "신도림", "가산디지털단지"), Triple("S2", "건대입구", "뚝섬"), Triple("S6", "구산", "새절"))) {
            assertEquals(0, alongLine(line, from, to).transferCount, "$line $from to $to")
        }
    }

    @Test
    fun aBranchTrainEndsAtItsJunction() {
        val path = BoardPath.build(network, network.line("S2")!!, on("용답", "S2"), on("성수", "S2"))
        assertEquals("성수", path.terminus.name)
    }

    @Test
    fun publishedJourneyTimesAreKept() {
        fun ride(line: String, from: String, to: String) = alongLine(line, from, to).legs.sumOf { it.seconds } / 60.0
        assertEquals(66.0, ride("AR", "서울역", "인천공항2터미널"), 0.5)
        assertEquals(20.0, ride("GA", "수서", "동탄"), 0.5)
        assertEquals(17.0, ride("GA", "서울역", "킨텍스"), 0.5)
        assertEquals(42.0, ride("SN", "신사", "광교"), 0.5)
        assertEquals(37.0, ride("DK", "구미", "서대구"), 0.5)
        assertEquals(50.0, ride("GO", "대곡", "의정부"), 0.5)
    }

    @Test
    fun aFareIsRightOrNotGiven() {
        // Lines with their own fare tables: a distance fare would be too low.
        assertNull(alongLine("GA", "수서", "동탄").fare)
        assertNull(alongLine("SN", "강남", "정자").fare)
        assertNull(alongLine("GO", "대곡", "의정부").fare)
        assertNull(alongLine("AR", "서울역", "인천공항1터미널").fare)
        assertNotNull(alongLine("AR", "서울역", "검암").fare)
        // The Uijeongbu line adds 200 won to the ordinary fare; the Yongin line has added nothing since June 2025.
        assertEquals(1750, alongLine("UJ", "발곡", "의정부시청").fare)
        assertEquals(1550, alongLine("EV", "기흥", "시청·용인대").fare)
    }

    @Test
    fun aTripThatOutlastsTheServiceDayIsFlagged() {
        // Christmas Eve 2026 is a Thursday. Leaving at 00:10 for a ride of over an hour ends after the last trains stop.
        val late = planner.journeys(on("대화", "S3"), on("오금", "S3"), RouteOptions(departAtMs = epochOfKst(2026, 12, 24, 0, 10, 0)))
        assertTrue(late.all { it.trip.outsideServiceHours })
        // At weekends trains stop around midnight.
        val weekend = planner.journeys(on("대화", "S3"), on("백석", "S3"), RouteOptions(departAtMs = epochOfKst(2026, 12, 20, 0, 10, 0)))
        assertTrue(weekend.all { it.trip.outsideServiceHours })
    }

    /**
     * The whole network relaxed over and over until nothing gets quicker, one round for each change. It keeps a time for
     * every stretch of track in each direction, and shares nothing with the planner but the network and the waits.
     */
    private fun relaxedUntilStill(from: Int, to: Int, at: Long, maxTransfers: Int): List<Pair<Int, Int>> {
        class Track(val line: String, val a: Int, val b: Int, val seconds: Int)
        val tracks = network.lines.flatMap { line -> network.stations.flatMap { s -> network.hopsFrom(line.id, s.id).map { Track(line.id, it.from, it.to, it.seconds) } } }
        val into = tracks.withIndex().groupBy { it.value.line to it.value.b }
        var boarding: Map<Pair<Int, String>, Int> = network.station(from)!!.lines.associate { (from to it.id) to TransferModel.waitAt(network, it.id, from, at) }
        var least = Int.MAX_VALUE
        val out = ArrayList<Pair<Int, Int>>()
        for (round in 0..maxTransfers) {
            val time = IntArray(tracks.size) { i -> boarding[tracks[i].a to tracks[i].line]?.plus(tracks[i].seconds) ?: Int.MAX_VALUE }
            do {
                var changed = false
                for ((i, track) in tracks.withIndex()) {
                    for ((j, before) in into[track.line to track.a].orEmpty()) {
                        if (time[j] == Int.MAX_VALUE || before.a == track.b || !network.runsThrough(track.line, before.a, track.a, track.b)) continue
                        if (time[j] + track.seconds < time[i]) { time[i] = time[j] + track.seconds; changed = true }
                    }
                }
            } while (changed)
            val arrival = tracks.indices.filter { tracks[it].b == to }.minOfOrNull { time[it] } ?: Int.MAX_VALUE
            if (arrival < least) { least = arrival; out += round to arrival }
            val next = HashMap<Pair<Int, String>, Int>()
            for ((i, track) in tracks.withIndex()) {
                if (time[i] == Int.MAX_VALUE) continue
                for (line in network.station(track.b)!!.lines) {
                    if (line.id == track.line && !network.isJunction(line.id, track.b)) continue
                    val platform = time[i] + network.transferSeconds(track.b, track.line, line.id)
                    val ready = platform + TransferModel.waitAt(network, line.id, track.b, at + platform * 1000L)
                    next.merge(track.b to line.id, ready, ::minOf)
                }
            }
            boarding = next
        }
        return out
    }

    @Test
    fun theShippedNetworkMatchesAnIndependentSearch() {
        val random = Random(1224)
        val regions = network.stations.groupBy { it.region }
        val hours = listOf(epochOfKst(2026, 12, 22, 6, 40, 0), epochOfKst(2026, 12, 22, 8, 30, 0), epochOfKst(2026, 12, 25, 12, 0, 0), epochOfKst(2026, 12, 22, 23, 0, 0))
        repeat(60) { i ->
            val pool = regions.getValue(if (i % 4 == 0) listOf("busan", "daegu").random(random) else "capital")
            val from = pool.random(random)
            val to = pool.random(random)
            if (from.id == to.id) return@repeat
            val at = hours.random(random)
            val trips = planner.pareto(from, to, RouteOptions(departAtMs = at))
            assertEquals(relaxedUntilStill(from.id, to.id, at, 4), trips.map { it.transferCount to it.seconds }.sortedBy { it.first }, "${from.name} to ${to.name}")
        }
    }
}
