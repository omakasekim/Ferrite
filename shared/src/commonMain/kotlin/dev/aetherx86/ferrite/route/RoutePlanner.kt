package dev.omakasekim.ferrite.route

import dev.omakasekim.ferrite.core.distanceMeters
import dev.omakasekim.ferrite.data.Line
import dev.omakasekim.ferrite.data.Station
import dev.omakasekim.ferrite.data.TransitNetwork

/** A ride on one line. */
data class Leg(val line: Line, val stations: List<Station>, val seconds: Int) {
    val from: Station get() = stations.first()
    val to: Station get() = stations.last()
    val stops: Int get() = stations.size - 1
}

data class TripTransfer(
    val station: Station,
    val fromLine: Line,
    val toLine: Line,
    /** The walk between platforms. */
    val seconds: Int,
    /** The expected wait for the next train once on its platform. */
    val waitSeconds: Int = TransferModel.AVERAGE_WAIT_SECONDS,
    /** False where no operator has published the walk, and an average one is assumed. */
    val measured: Boolean = true,
) {
    /** A change from one train to another of the same line, where a branch leaves it. */
    val sameLine: Boolean get() = fromLine.id == toLine.id
}

data class Trip(
    val legs: List<Leg>,
    val transfers: List<TripTransfer>,
    /** From reaching the first platform to getting off the last train: [firstWaitSeconds], the rides and the changes. */
    val seconds: Int,
    val meters: Double,
    /** Fare in won by card for an adult, where the fare rules are known. */
    val fare: Int?,
    /** The trip starts, changes or ends at an hour when trains do not usually run. Only known with a start time. */
    val outsideServiceHours: Boolean = false,
    /** The expected wait for the first train. Only known with a start time, and zero without one. */
    val firstWaitSeconds: Int = 0,
    /** A train is boarded late enough in the evening that the last one may have gone. Only known with a start time. */
    val lastTrainNear: Boolean = false,
    /** Part of the trip is on a stretch with only a few trains a day, or about one an hour. */
    val rareService: Boolean = false,
    /** Why [fare] is missing, in words for the screen. */
    val fareNote: String? = null,
) {
    val transferCount: Int get() = transfers.size
}

enum class TripPreference(val label: String, val transferWeightSeconds: Int) {
    FASTEST("최단 시간", 0),
    FEWEST_TRANSFERS("최소 환승", 900),
}

/** One of the trips worth showing: none of the others is both quicker and has fewer changes. */
data class Journey(
    val trip: Trip,
    /** The quickest of the set. */
    val fastest: Boolean,
    /** The one with the fewest changes in the set. */
    val fewestTransfers: Boolean,
) {
    val label: String
        get() = when {
            fastest -> "최단 시간"
            trip.transferCount == 0 -> "환승 없음"
            else -> "환승 ${trip.transferCount}회"
        }
}

/** A [Journey] paired with its resolved departure and arrival timestamps in epoch milliseconds. */
data class TimedJourney(
    val departAtMs: Long,
    val arriveAtMs: Long,
    val journey: Journey,
)

/** Finds trips on the rail network. It runs on the device and needs no connection. */
class RoutePlanner(private val network: TransitNetwork) {
    /**
     * A train of [line] at [station]. On lines where some branches need a change, [via] is the station the train came
     * from, because that decides where it can go next. Anywhere else, and on the platform before boarding, it is [NOWHERE].
     */
    private data class State(val station: Int, val line: String, val via: Int = NOWHERE)

    /** Where the train in [state] can go next. */
    private fun ridesFrom(state: State): List<Pair<State, Int>> {
        val tracked = network.hasBreaks(state.line)
        return network.hopsFrom(state.line, state.station).mapNotNull { hop ->
            if (state.via != NOWHERE && !network.runsThrough(state.line, state.via, state.station, hop.to)) null
            else State(hop.to, state.line, if (tracked) state.station else NOWHERE) to hop.seconds
        }
    }

    /** The lines to change to from [state], which at a branch includes its own. */
    private fun changesFrom(state: State): List<String> =
        network.station(state.station)?.lines.orEmpty().map { it.id }
            .filter { it != state.line || (state.via != NOWHERE && network.isJunction(it, state.station)) }

    /** How a search reached a state: by riding from [parent] in the same round, or by changing lines in the round before. */
    private class Label(val time: Int, val parent: State?, val ride: Boolean, val walk: Int = 0, val wait: Int = 0)

    /** One step of a found trip, in order. */
    private sealed class Step {
        class Ride(val line: String, val from: Int, val to: Int, val seconds: Int) : Step()
        class Change(val station: Int, val fromLine: String, val toLine: String, val walk: Int, val wait: Int) : Step()
    }

    /**
     * The single best trip for a preference, weighing each change by the preference. Every change costs the measured
     * walk and a flat average wait, as it always has.
     */
    fun plan(from: Station, to: Station, preference: TripPreference): Trip? {
        if (from.id == to.id || from.lines.isEmpty() || to.lines.isEmpty()) return null
        val best = HashMap<State, Int>()
        val parent = HashMap<State, State>()
        val queue = BinaryHeap()
        for (line in from.lines) {
            val state = State(from.id, line.id)
            best[state] = 0
            queue.push(0, state)
        }
        var goal: State? = null
        while (true) {
            val (cost, state) = queue.pop() ?: break
            if (cost > (best[state] ?: Int.MAX_VALUE)) continue
            if (state.station == to.id) {
                goal = state
                break
            }
            for ((next, seconds) in ridesFrom(state)) {
                relax(next, cost + seconds, state, best, parent, queue)
            }
            for (other in changesFrom(state)) {
                val walk = network.transferSeconds(state.station, state.line, other)
                relax(State(state.station, other), cost + walk + TransferModel.AVERAGE_WAIT_SECONDS + preference.transferWeightSeconds, state, best, parent, queue)
            }
        }
        val end = goal ?: return null
        val states = generateSequence(end) { parent[it] }.toList().reversed()
        val steps = ArrayList<Step>()
        for ((a, b) in states.zipWithNext()) {
            if (a.station != b.station) {
                val seconds = network.secondsBetween(a.line, a.station, b.station) ?: 0
                steps += Step.Ride(a.line, a.station, b.station, seconds)
            } else {
                val walk = network.transferSeconds(b.station, a.line, b.line)
                steps += Step.Change(b.station, a.line, b.line, walk, TransferModel.AVERAGE_WAIT_SECONDS)
            }
        }
        return assemble(steps, null)
    }

    /** The different trips worth showing. Identical answers appear once. */
    fun options(from: Station, to: Station): List<Pair<TripPreference, Trip>> {
        val out = ArrayList<Pair<TripPreference, Trip>>()
        for (preference in TripPreference.entries) {
            val trip = plan(from, to, preference) ?: continue
            if (out.none { it.second.legs.map { l -> l.line.id to l.stations.map { s -> s.id } } == trip.legs.map { l -> l.line.id to l.stations.map { s -> s.id } } }) {
                out += preference to trip
            }
        }
        return out
    }

    /**
     * Every trip that is not beaten on both time and changes, quickest first, so each one after the first trades a
     * few minutes for fewer changes.
     *
     * The search goes in rounds, the way timetable planners do: round k finds the quickest way to every platform with
     * exactly k changes, starting from where round k - 1 left off, and only keeps what beats every earlier round. A
     * round that cannot improve on the destination stops early. Each change costs the walk at [RouteOptions.pace]
     * and the wait for the next line, which depends on the hour when [RouteOptions.departAtMs] is given.
     */
    fun pareto(from: Station, to: Station, options: RouteOptions = RouteOptions()): List<Trip> {
        if (from.id == to.id || from.lines.isEmpty() || to.lines.isEmpty()) return emptyList()
        val rounds = ArrayList<HashMap<State, Label>>()
        val bestAny = HashMap<State, Int>()
        var bestTarget = Int.MAX_VALUE
        val found = ArrayList<Pair<Int, State>>()
        var seeds: Map<State, Label> = from.lines
            .filter { it.id !in options.avoidLines }
            .associate {
                val wait = options.departAtMs?.let { at -> TransferModel.waitAt(network, it.id, from.id, at) } ?: 0
                State(from.id, it.id) to Label(wait, null, ride = false, wait = wait)
            }
        for (round in 0..options.maxTransfers.coerceIn(0, MAX_ROUNDS)) {
            if (seeds.isEmpty()) break
            val labels = HashMap<State, Label>()
            val settled = ArrayList<State>()
            val queue = BinaryHeap()
            for ((state, label) in seeds) {
                if (label.time < bestTarget && label.time < (bestAny[state] ?: Int.MAX_VALUE)) {
                    labels[state] = label
                    queue.push(label.time, state)
                }
            }
            var arrival: State? = null
            while (true) {
                val (time, state) = queue.pop() ?: break
                if (time > labels.getValue(state).time) continue
                if (state.station == to.id) {
                    // Anything still queued is no quicker, so it cannot lead anywhere worth going.
                    arrival = state
                    break
                }
                settled += state
                for ((next, seconds) in ridesFrom(state)) {
                    val t = time + seconds
                    if (t >= bestTarget || t >= (bestAny[next] ?: Int.MAX_VALUE)) continue
                    if (t < (labels[next]?.time ?: Int.MAX_VALUE)) {
                        labels[next] = Label(t, state, ride = true)
                        queue.push(t, next)
                    }
                }
            }
            rounds += labels
            if (arrival != null) {
                bestTarget = labels.getValue(arrival).time
                found += round to arrival
            }
            for (state in settled) {
                val t = labels.getValue(state).time
                if (t < (bestAny[state] ?: Int.MAX_VALUE)) bestAny[state] = t
            }
            val nextSeeds = HashMap<State, Label>()
            for (state in settled) {
                val label = labels.getValue(state)
                // Changing twice in a row at one station is never better than changing once.
                if (!label.ride) continue
                for (other in changesFrom(state)) {
                    if (other in options.avoidLines) continue
                    val walk = TransferModel.walkSeconds(network.transferSeconds(state.station, state.line, other), options.pace)
                    val onPlatform = label.time + walk
                    val wait = TransferModel.waitAt(network, other, state.station, options.departAtMs?.plus(onPlatform * 1000L))
                    val t = onPlatform + wait
                    val next = State(state.station, other)
                    if (t < bestTarget && t < (nextSeeds[next]?.time ?: Int.MAX_VALUE)) {
                        nextSeeds[next] = Label(t, state, ride = false, walk = walk, wait = wait)
                    }
                }
            }
            seeds = nextSeeds
        }
        return found.map { (round, end) ->
            val (steps, firstWait) = stepsTo(rounds, round, end)
            assemble(steps, options.departAtMs, firstWait)
        }.sortedBy { it.seconds }
    }

    /**
     * The trips worth offering: the [pareto] set without any that take far longer than the quickest, which no one
     * would choose to save a change. A trip is kept while it takes at most [MIN_EXTRA_SECONDS] or half as long again
     * as the quickest, whichever is more.
     */
    fun journeys(from: Station, to: Station, options: RouteOptions = RouteOptions()): List<Journey> {
        val front = pareto(from, to, options)
        if (front.isEmpty()) return emptyList()
        val quickest = front.first().seconds
        val limit = quickest + maxOf(MIN_EXTRA_SECONDS, quickest / 2)
        val kept = front.filter { it.seconds <= limit }
        val fewest = kept.minOf { it.transferCount }
        return kept.mapIndexed { index, trip -> Journey(trip, fastest = index == 0, fewestTransfers = trip.transferCount == fewest) }
    }

    /**
     * Plans a rail trip from [from] to [to] passing through every waypoint in [via] in order.
     * Consecutive segments that stay on the same line are merged cleanly; line changes at a
     * waypoint include the measured transfer walk and hour-aware wait.
     */
    fun planVia(
        from: Station,
        via: List<Station>,
        to: Station,
        options: RouteOptions = RouteOptions(),
    ): Trip? {
        val stops = buildList {
            add(from)
            for (station in via) {
                if (last().id != station.id) add(station)
            }
            if (last().id != to.id) add(to)
        }
        if (stops.size < 2) return null
        if (stops.size == 2) return journeys(stops[0], stops[1], options).firstOrNull()?.trip

        val mergedLegs = ArrayList<Leg>()
        val mergedTransfers = ArrayList<TripTransfer>()
        var elapsed = 0
        var firstWait = 0

        for ((start, end) in stops.zipWithNext()) {
            val segDepart = options.departAtMs?.plus(elapsed * 1000L)
            val segTrip = journeys(start, end, options.copy(departAtMs = segDepart)).firstOrNull()?.trip ?: return null
            val prevLeg = mergedLegs.lastOrNull()
            val firstLeg = segTrip.legs.firstOrNull() ?: return null
            if (prevLeg != null) {
                // The same train carries on only if it runs that way. Otherwise, as when going back, there is a change.
                val before = prevLeg.stations[prevLeg.stations.size - 2].id
                if (prevLeg.line.id == firstLeg.line.id && network.runsThrough(firstLeg.line.id, before, start.id, firstLeg.stations[1].id)) {
                    val combinedStations = prevLeg.stations + firstLeg.stations.drop(1)
                    mergedLegs[mergedLegs.lastIndex] = Leg(prevLeg.line, combinedStations, prevLeg.seconds + firstLeg.seconds)
                    mergedLegs.addAll(segTrip.legs.drop(1))
                } else {
                    val walk = TransferModel.walkSeconds(network.transferSeconds(start.id, prevLeg.line.id, firstLeg.line.id), options.pace)
                    val atPlatform = options.departAtMs?.plus((elapsed + walk) * 1000L)
                    val wait = TransferModel.waitAt(network, firstLeg.line.id, start.id, atPlatform)
                    mergedTransfers += TripTransfer(start, prevLeg.line, firstLeg.line, walk, wait, network.transferMeasured(start.id, prevLeg.line.id, firstLeg.line.id))
                    elapsed += walk + wait
                    mergedLegs.addAll(segTrip.legs)
                }
            } else {
                firstWait = segTrip.firstWaitSeconds
                elapsed += firstWait
                mergedLegs.addAll(segTrip.legs)
            }
            mergedTransfers.addAll(segTrip.transfers)
            elapsed += segTrip.seconds - segTrip.firstWaitSeconds
        }
        return tripOf(mergedLegs, mergedTransfers, firstWait, options.departAtMs)
    }

    /**
     * Computes latest departure times for each Pareto option so that arrival is at or before [arriveByMs].
     * Uses bounded fixed-point refinement to account for hour-dependent transfer waits. Every plan returned is the
     * trip the planner gives when leaving at its departure time, and arrives on time; an option that cannot be made
     * to fit within the refinement steps is left out.
     */
    fun arriveBy(
        from: Station,
        to: Station,
        arriveByMs: Long,
        options: RouteOptions = RouteOptions(),
    ): List<TimedJourney> {
        val baseline = journeys(from, to, options.copy(departAtMs = null))
        if (baseline.isEmpty()) return emptyList()
        var depart = arriveByMs - baseline.first().trip.seconds * 1000L
        var best = journeys(from, to, options.copy(departAtMs = depart))
        for (step in 0 until 4) {
            val top = best.firstOrNull() ?: return emptyList()
            val candidate = arriveByMs - top.trip.seconds * 1000L
            if (candidate == depart) break
            depart = candidate
            best = journeys(from, to, options.copy(departAtMs = depart))
        }
        return best.mapNotNull { journey ->
            var d = arriveByMs - journey.trip.seconds * 1000L
            var latest: TimedJourney? = null
            for (step in 0 until 6) {
                val refreshed = journeys(from, to, options.copy(departAtMs = d))
                    .firstOrNull { it.trip.transferCount == journey.trip.transferCount }
                    ?: break
                val arrival = d + refreshed.trip.seconds * 1000L
                if (arrival <= arriveByMs) {
                    if (latest == null || d > latest.departAtMs) latest = TimedJourney(departAtMs = d, arriveAtMs = arrival, journey = refreshed)
                    if (arriveByMs - arrival < 60_000L) break
                    val later = arriveByMs - refreshed.trip.seconds * 1000L
                    if (later <= d) break
                    d = later
                } else {
                    // Leaving at d runs late, because the waits got longer: leave earlier by as much.
                    d -= arrival - arriveByMs
                }
            }
            latest
        }
    }

    private fun stepsTo(rounds: List<Map<State, Label>>, round: Int, end: State): Pair<List<Step>, Int> {
        val steps = ArrayList<Step>()
        var k = round
        var state = end
        val firstWait: Int
        while (true) {
            val label = rounds[k].getValue(state)
            val parent = label.parent
            if (parent == null) {
                firstWait = label.wait
                break
            }
            if (label.ride) {
                val before = rounds[k].getValue(parent)
                steps += Step.Ride(state.line, parent.station, state.station, label.time - before.time)
            } else {
                k--
                steps += Step.Change(state.station, parent.line, state.line, label.walk, label.wait)
            }
            state = parent
        }
        steps.reverse()
        return steps to firstWait
    }

    private fun relax(
        next: State,
        cost: Int,
        from: State,
        best: HashMap<State, Int>,
        parent: HashMap<State, State>,
        queue: BinaryHeap,
    ) {
        if (cost < (best[next] ?: Int.MAX_VALUE)) {
            best[next] = cost
            parent[next] = from
            queue.push(cost, next)
        }
    }

    private fun assemble(steps: List<Step>, departAtMs: Long?, firstWait: Int = 0): Trip {
        val legs = ArrayList<Leg>()
        val transfers = ArrayList<TripTransfer>()
        var legLine: String? = null
        var legStations = ArrayList<Station>()
        var legSeconds = 0
        fun flush() {
            val line = legLine
            if (line != null && legStations.size > 1) legs += Leg(network.line(line)!!, legStations, legSeconds)
            legLine = null
            legStations = ArrayList()
            legSeconds = 0
        }
        for (step in steps) {
            when (step) {
                is Step.Ride -> {
                    if (legLine != step.line) {
                        flush()
                        legLine = step.line
                        legStations.add(network.station(step.from)!!)
                    }
                    legStations.add(network.station(step.to)!!)
                    legSeconds += step.seconds
                }
                is Step.Change -> {
                    flush()
                    transfers += TripTransfer(network.station(step.station)!!, network.line(step.fromLine)!!, network.line(step.toLine)!!, step.walk, step.wait, network.transferMeasured(step.station, step.fromLine, step.toLine))
                }
            }
        }
        flush()
        return tripOf(legs, transfers, firstWait, departAtMs)
    }

    /** Adds a trip up, and looks along it for what a rider should be told. */
    private fun tripOf(legs: List<Leg>, transfers: List<TripTransfer>, firstWait: Int, departAtMs: Long?): Trip {
        var clock = 0
        var outside = false
        var late = false
        for ((index, leg) in legs.withIndex()) {
            val change = if (index > 0) transfers[index - 1] else null
            clock += change?.seconds ?: 0
            if (departAtMs != null) {
                val boarding = departAtMs + clock * 1000L
                if (!TransferModel.inService(boarding)) outside = true
                if (TransferModel.lastTrainNear(boarding)) late = true
            }
            clock += (change?.waitSeconds ?: firstWait) + leg.seconds
            if (departAtMs != null && !TransferModel.stillRunning(departAtMs + clock * 1000L)) outside = true
        }
        val rare = legs.any { leg -> leg.stations.any { network.isRare(leg.line.id, it.id) } }
        val meters = legs.sumOf { leg -> leg.stations.zipWithNext().sumOf { (a, b) -> distanceMeters(a.location, b.location) } } * TRACK_FACTOR
        val (fare, note) = fareOf(legs, meters)
        return Trip(legs, transfers, clock, meters, fare, outside, firstWait, late, rare, note)
    }

    /**
     * The capital area's distance fare: a base charge for the first 10 km, then a step every 5 km up to 50 km, and
     * every 8 km beyond that. Other cities, and lines with fare tables of their own, use rules that are not modelled, so
     * they get no figure but a reason.
     */
    private fun fareOf(legs: List<Leg>, meters: Double): Pair<Int?, String?> {
        if (legs.any { it.line.region != "capital" }) return null to "이 도시의 요금은 계산하지 않습니다"
        val own = legs.firstOrNull { leg -> leg.line.id in OWN_FARE_LINES || (leg.line.id == "AR" && leg.stations.any { it.name in AIRPORT_FARE_STATIONS }) }
        if (own != null) return null to "${own.line.name}은 요금이 따로 있어 계산하지 않습니다"
        val km = meters / 1000
        var fare = BASE_FARE
        if (km > 10) fare += STEP_FARE * ceilDiv(minOf(km, 50.0) - 10, 5.0)
        if (km > 50) fare += STEP_FARE * ceilDiv(km - 50, 8.0)
        if (legs.any { it.line.id == "UJ" }) fare += UIJEONGBU_EXTRA
        return fare to null
    }

    private fun ceilDiv(value: Double, step: Double): Int = kotlin.math.ceil(value / step).toInt()

    private class BinaryHeap {
        private val items = ArrayList<Pair<Int, State>>()

        fun push(cost: Int, state: State) {
            items.add(cost to state)
            var i = items.lastIndex
            while (i > 0) {
                val parent = (i - 1) / 2
                if (items[parent].first <= items[i].first) break
                val t = items[parent]; items[parent] = items[i]; items[i] = t
                i = parent
            }
        }

        fun pop(): Pair<Int, State>? {
            if (items.isEmpty()) return null
            val top = items[0]
            val last = items.removeAt(items.lastIndex)
            if (items.isNotEmpty()) {
                items[0] = last
                var i = 0
                while (true) {
                    val l = i * 2 + 1
                    val r = l + 1
                    var smallest = i
                    if (l < items.size && items[l].first < items[smallest].first) smallest = l
                    if (r < items.size && items[r].first < items[smallest].first) smallest = r
                    if (smallest == i) break
                    val t = items[smallest]; items[smallest] = items[i]; items[i] = t
                    i = smallest
                }
            }
            return top
        }
    }

    companion object {
        /** A slower trip is still offered while it takes at most this much longer than the quickest, in seconds. */
        const val MIN_EXTRA_SECONDS = 20 * 60

        /** A hard ceiling on changes, whatever a caller asks for, so a search always ends quickly. */
        const val MAX_ROUNDS = 8

        private const val BASE_FARE = 1550
        private const val STEP_FARE = 100

        /** Charged on top on the Uijeongbu light rail since 28 June 2025. */
        private const val UIJEONGBU_EXTRA = 200

        /** Lines that add charges by section, or do not share the capital area's fare at all. */
        private val OWN_FARE_LINES = setOf("SN", "GA", "GO")

        /** The airport railroad past Cheongna has its own fares. */
        private val AIRPORT_FARE_STATIONS = setOf("영종", "운서", "공항화물청사", "인천공항1터미널", "인천공항2터미널")

        /** Not a station id: those start at 0. */
        private const val NOWHERE = -1

        /** Track is a little longer than a straight line between stations. */
        private const val TRACK_FACTOR = 1.08
    }
}
