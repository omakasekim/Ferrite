package dev.omakasekim.ferrite

import dev.omakasekim.ferrite.core.Holidays
import dev.omakasekim.ferrite.core.epochOfKst
import dev.omakasekim.ferrite.core.kstOf
import dev.omakasekim.ferrite.data.TransitNetwork
import dev.omakasekim.ferrite.live.BoardPath
import dev.omakasekim.ferrite.live.SeoulArrivalDto
import dev.omakasekim.ferrite.live.SeoulArrivals
import dev.omakasekim.ferrite.live.ServiceEstimator
import dev.omakasekim.ferrite.route.RouteOptions
import dev.omakasekim.ferrite.route.RoutePlanner
import dev.omakasekim.ferrite.route.TransferModel
import dev.omakasekim.ferrite.route.TransferPace
import dev.omakasekim.ferrite.trip.TripDay
import dev.omakasekim.ferrite.trip.TripStop
import dev.omakasekim.ferrite.trip.timeline
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * An independent answer to compare the planner with: every way to ride, tried one by one, with no labels, queues or
 * pruning by station. A train is followed hop by hop, and a change is allowed wherever one is possible.
 */
internal class EveryWay(private val network: TransitNetwork, private val breaks: Map<String, Set<Triple<Int, Int, Int>>>, private val departAtMs: Long?, private val pace: TransferPace) {
    private var best = IntArray(0)

    fun quickestByChanges(from: Int, to: Int, maxTransfers: Int): List<Pair<Int, Int>> {
        best = IntArray(maxTransfers + 1) { Int.MAX_VALUE }
        for (line in network.station(from)!!.lines) board(from, line.id, wait(line.id, 0), 0, to, maxTransfers, setOf(from to line.id))
        var least = Int.MAX_VALUE
        return best.indices.mapNotNull { k -> if (best[k] < least) (k to best[k]).also { least = best[k] } else null }
    }

    private fun wait(line: String, at: Int) = if (departAtMs == null && at == 0) 0 else TransferModel.waitSeconds(line, departAtMs?.plus(at * 1000L))

    private fun board(at: Int, line: String, time: Int, changes: Int, to: Int, max: Int, boarded: Set<Pair<Int, String>>) =
        ride(listOf(at), line, time, changes, to, max, boarded)

    private fun ride(path: List<Int>, line: String, time: Int, changes: Int, to: Int, max: Int, boarded: Set<Pair<Int, String>>) {
        val at = path.last()
        if (at == to) {
            if (time < best[changes]) best[changes] = time
            return
        }
        val cuts = breaks[line].orEmpty()
        fun cut(a: Int, b: Int, c: Int) = Triple(a, b, c) in cuts || Triple(c, b, a) in cuts
        for (hop in network.hopsFrom(line, at)) {
            if (hop.to in path) continue
            if (path.size > 1 && cut(path[path.size - 2], at, hop.to)) continue
            ride(path + hop.to, line, time + hop.seconds, changes, to, max, boarded)
        }
        if (path.size > 1 && changes < max) {
            for (other in network.station(at)!!.lines) {
                if (other.id == line && cuts.none { it.second == at }) continue
                if (at to other.id in boarded) continue
                val platform = time + TransferModel.walkSeconds(network.transferSeconds(at, line, other.id), pace)
                board(at, other.id, platform + TransferModel.waitSeconds(other.id, departAtMs?.plus(platform * 1000L)), changes + 1, to, max, boarded + (at to other.id))
            }
        }
    }
}

class BranchSearchTest {
    /** Lines that fork, with some of the ways through each fork needing a change. */
    private fun forkedNetwork(random: Random): Pair<TransitNetwork, Map<String, Set<Triple<Int, Int, Int>>>> {
        val count = 8 + random.nextInt(3)
        val breaks = HashMap<String, Set<Triple<Int, Int, Int>>>()
        val ids = listOf("S2", "S5", "GJ", "GO").take(2 + random.nextInt(3))
        val lines = ids.map { id ->
            val stops = (1..count).shuffled(random).take(4 + random.nextInt(3))
            val edges = stops.zipWithNext().dropLast(1).toMutableList()
            // The last station hangs off one in the middle, which makes a fork there.
            val fork = 1 + random.nextInt(stops.size - 3 + 1).coerceAtMost(stops.size - 3)
            edges += stops[fork] to stops.last()
            val around = edges.filter { stops[fork] in it.toList() }.map { if (it.first == stops[fork]) it.second else it.first }.distinct()
            val cuts = around.flatMapIndexed { i, a -> around.drop(i + 1).map { b -> Triple(a, stops[fork], b) } }.filter { random.nextBoolean() }.toSet()
            breaks[id] = cuts
            """{"id":"$id","name":"$id","short":"x","color":"#102030","region":"capital","cars":4,""" +
                """"edges":[${edges.joinToString(",") { (a, b) -> "[$a,$b,${60 + random.nextInt(500)}]" }}],"breaks":[${cuts.joinToString(",") { "[${it.first},${it.second},${it.third}]" }}]}"""
        }
        val stations = (1..count).joinToString(",") { """{"id":$it,"name":"역$it","lat":37.${10 + it},"lon":127.0,"x":$it,"y":1,"region":"capital"}""" }
        val walks = (1..count).flatMap { s -> ids.flatMap { a -> ids.map { b -> Triple(s, a, b) } } }.filter { it.second <= it.third && random.nextInt(3) == 0 }
        val transfers = walks.joinToString(",") { (s, a, b) -> """{"s":$s,"a":"$a","b":"$b","m":1,"sec":${random.nextInt(400)}}""" }
        return TransitNetwork.parse("""{"regions":[],"lines":[${lines.joinToString(",")}],"stations":[$stations],"runs":{},"transfers":[$transfers]}""") to breaks
    }

    @Test
    fun forksAndHoursMatchEveryWayTriedByHand() {
        val random = Random(20261224)
        val starts = listOf(null, epochOfKst(2026, 12, 22, 6, 52, 0), epochOfKst(2026, 12, 22, 8, 55, 0), epochOfKst(2026, 12, 22, 17, 50, 0), epochOfKst(2026, 12, 25, 12, 0, 0), epochOfKst(2026, 12, 22, 23, 50, 0))
        var compared = 0
        var withChangeOnOneLine = 0
        repeat(300) {
            val (network, breaks) = forkedNetwork(random)
            assertEquals(emptyList(), network.issues)
            val planner = RoutePlanner(network)
            val ids = network.stations.filter { it.lines.isNotEmpty() }.map { it.id }
            repeat(4) {
                val from = ids.random(random)
                val to = ids.random(random)
                if (from == to) return@repeat
                val at = starts.random(random)
                val pace = TransferPace.entries.random(random)
                val trips = planner.pareto(network.station(from)!!, network.station(to)!!, RouteOptions(departAtMs = at, pace = pace, maxTransfers = 3))
                // GO is the only line with a wait that depends on the station, and none are marked here.
                val expected = EveryWay(network, breaks, at, pace).quickestByChanges(from, to, 3)
                assertEquals(expected, trips.map { it.transferCount to it.seconds }.sortedBy { it.first }, "$from to $to at $at")
                withChangeOnOneLine += trips.count { trip -> trip.transfers.any { it.sameLine } }
                compared++
            }
        }
        assertTrue(compared > 800, "$compared")
        assertTrue(withChangeOnOneLine > 20, "$withChangeOnOneLine")
    }

    @Test
    fun aViaStationOnABranchNeedsTheChangeToo() {
        val network = TransitNetwork.parse(
            """{"regions":[],"lines":[{"id":"S5","name":"5","short":"5","color":"#102030","region":"capital","cars":8,"edges":[[1,2,120],[2,3,120],[2,4,120]],"breaks":[[3,2,4]]}],
            "stations":[${(1..4).joinToString(",") { """{"id":$it,"name":"역$it","lat":37.${10 + it},"lon":127.0,"x":$it,"y":1,"region":"capital"}""" }}],"runs":{},"transfers":[{"s":2,"a":"S5","b":"S5","m":19,"sec":16}]}""",
        )
        val planner = RoutePlanner(network)
        fun s(id: Int) = network.station(id)!!
        val branch = planner.planVia(s(3), listOf(s(2)), s(4))!!
        assertEquals(1, branch.transferCount)
        assertEquals(240 + 16 + 180, branch.seconds)
        assertEquals(planner.pareto(s(3), s(4)).single().seconds, branch.seconds)
        // Going back the way you came is never the same train.
        assertEquals(1, planner.planVia(s(1), listOf(s(3)), s(2))!!.transferCount)
        assertEquals(0, planner.planVia(s(1), listOf(s(2)), s(3))!!.transferCount)
    }

    @Test
    fun leavingEarlierNeverMeansWaitingUntilLater() {
        for (line in listOf("S2", "GO", "GJ", "AR")) {
            var leaves = 0L
            for (second in 0 until 24 * 3600 step 30) {
                val at = epochOfKst(2026, 12, 22, 3, 0, 0) + second * 1000L
                if (kstOf(at).hour in 9..17 || kstOf(at).hour >= 20 || kstOf(at).hour < 5) { leaves = 0; continue }
                val next = at + TransferModel.waitSeconds(line, at) * 1000L
                if (kstOf(at).hour < 8 || kstOf(at).hour == 18) assertTrue(next >= leaves, "$line at ${kstOf(at)}")
                leaves = next
            }
        }
    }

    @Test
    fun holidaysMatchTheOfficialCalendar() {
        // From the calendar data published by the Korea Astronomy and Space Science Institute. Sundays are left out of it.
        val official = mapOf(
            2027 to listOf(101, 206, 207, 208, 209, 301, 501, 503, 505, 513, 606, 717, 719, 815, 816, 914, 915, 916, 1003, 1004, 1009, 1011, 1225, 1227),
            2028 to listOf(101, 126, 127, 128, 301, 412, 501, 502, 505, 606, 717, 815, 1002, 1003, 1004, 1005, 1009, 1225),
            // Labour Day and Constitution Day were added to that year's list by a later law.
            2026 to listOf(101, 216, 217, 218, 301, 302, 501, 505, 524, 525, 603, 606, 717, 815, 817, 924, 925, 926, 1003, 1005, 1009, 1225),
        )
        for ((year, days) in official) {
            val ours = (1..12).flatMap { m -> (1..31).filter { d -> kstOf(epochOfKst(year, m, d, 12, 0, 0)).month == m && Holidays.isHoliday(year, m, d) }.map { m * 100 + it } }
            assertEquals(days, ours, "$year")
        }
        assertFalse(Holidays.isHoliday(2025, 12, 25), "nothing is claimed outside the table")
    }

    private val line = TransitNetwork.parse(
        """{"regions":[],"lines":[{"id":"S4","name":"4","short":"4","color":"#102030","region":"capital","cars":8,"edges":[[1,2,3600],[2,3,3600],[3,4,120]]}],
        "stations":[${(1..4).joinToString(",") { """{"id":$it,"name":"역$it","lat":37.${10 + it},"lon":127.0,"x":$it,"y":1,"region":"capital"}""" }}],"runs":{},"transfers":[]}""",
    )
    private val farPath = BoardPath.build(line, line.line("S4")!!, line.station(3)!!, line.station(4)!!)

    @Test
    fun estimatedTrainsKeepToTheServiceDay() {
        // Two hours down the line, the first train of the day still comes just after service starts.
        val first = kstOf(ServiceEstimator.next(farPath, epochOfKst(2026, 12, 22, 5, 0, 0), 1).trains.single().arrivalAtMs)
        assertEquals(5, first.hour)
        assertTrue(first.minute >= 30)
        // On Christmas night no train is expected after midnight, and on a weekday none after one.
        for ((day, end) in listOf(26 to 0, 24 to 60)) {
            val midnight = epochOfKst(2026, 12, day, 0, 0, 0)
            for (minute in -60..150) {
                val at = kstOf(ServiceEstimator.next(farPath, midnight + minute * 60_000L, 1).trains.single().arrivalAtMs)
                assertTrue(at.hour >= 5 || at.minuteOfDay <= end, "$at")
            }
        }
    }

    @Test
    fun aTimeWorkedOutFromTheDistanceIsMarked() {
        fun row(seconds: String, message: String, code: String = "99") = SeoulArrivalDto(subwayId = "1004", trainLineNm = "진접행 - 회현방면", barvlDt = seconds, recptnDt = "2026-12-22 13:59:50", arvlCd = code, arvlMsg2 = message)
        val now = epochOfKst(2026, 12, 22, 14, 0, 0)
        assertTrue(SeoulArrivals.toApproach(row("0", "[4]번째 전역 (이촌)"), now)!!.timeEstimated)
        assertFalse(SeoulArrivals.toApproach(row("150", "[2]번째 전역 (이촌)"), now)!!.timeEstimated)
        assertFalse(SeoulArrivals.toApproach(row("0", "3분 20초 후"), now)!!.timeEstimated)
    }

    @Test
    fun aDayPlanSaysWhenAJourneyTimeIsMissing() {
        val day = TripDay(listOf(TripStop("가", 37.5, 127.0), TripStop("나", 37.6, 127.0), TripStop("다", 37.7, 127.0)))
        assertEquals(listOf(true, true, false), timeline(day, listOf(600)).map { it.timeKnown })
        assertTrue(timeline(day, listOf(600, 600)).all { it.timeKnown })
    }
}
