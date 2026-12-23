package dev.omakasekim.ferrite.route

import dev.omakasekim.ferrite.core.kstOf
import dev.omakasekim.ferrite.data.TransitNetwork
import dev.omakasekim.ferrite.live.ServiceEstimator
import kotlin.math.roundToInt

/** How much time to allow for walking between platforms. */
enum class TransferPace(val label: String, val walkFactor: Double, val bufferSeconds: Int) {
    NORMAL("보통 걸음", 1.0, 0),

    /** For a slower walk, a pram, luggage or anyone who would rather not hurry: walks take half as long again, plus a minute. */
    RELAXED("여유 있게 환승", 1.5, 60),
}

/** What a rail trip search should assume. */
data class RouteOptions(
    /**
     * When the trip starts, in epoch milliseconds. With it, each wait is worked out from how often the next line runs
     * at the moment you reach its platform. Without it, every wait is a flat average.
     */
    val departAtMs: Long? = null,
    val pace: TransferPace = TransferPace.NORMAL,
    /** The most changes a trip may have. More than four is never a sensible way across one city's network. */
    val maxTransfers: Int = 4,
    /** Line IDs that the search must not board (for example during a line disruption or crowding). */
    val avoidLines: Set<String> = emptySet(),
)

/** The cost of changing trains: the walk between platforms, and the wait for the next train. */
object TransferModel {
    /** The flat wait used when the time of travel is not known, and the one the planner has always used. */
    const val AVERAGE_WAIT_SECONDS = 180

    /** Half an hour: the average wait for a train an hour. Some of these stations have fewer still. */
    const val RARE_WAIT_SECONDS = 1800

    /** From 22:30, boarding a train is worth checking against the last one. */
    const val LAST_TRAIN_WATCH_MINUTE = 22 * 60 + 30

    /** When trains start to come more often, in minutes of the day. */
    private val RUSH_STARTS = intArrayOf(7 * 60, 18 * 60)

    /** The measured walk, slowed down for the chosen pace. */
    fun walkSeconds(measuredSeconds: Int, pace: TransferPace): Int =
        (measuredSeconds * pace.walkFactor).roundToInt() + pace.bufferSeconds

    /**
     * The expected wait for a train on [lineId], arriving on the platform at [atMs] with no timetable in hand: half
     * the line's usual interval at that hour and day, which is the average wait for trains that come at even
     * intervals. Just before a rush hour the wait is never longer than waiting for the rush hour's trains would be, so
     * reaching a platform earlier never means leaving it later. Outside the hours trains run this still gives the off-peak figure, and [inService] tells the two apart.
     */
    fun waitSeconds(lineId: String, atMs: Long?): Int {
        if (atMs == null) return AVERAGE_WAIT_SECONDS
        val time = kstOf(atMs)
        val weekday = time.serviceWeekday
        val wait = ServiceEstimator.intervalMinutes(lineId, weekday, time.serviceMinute) * 60 / 2
        val second = time.serviceMinute * 60 + time.second
        val rush = RUSH_STARTS.firstOrNull { it * 60 > second } ?: return wait
        return minOf(wait, rush * 60 - second + ServiceEstimator.intervalMinutes(lineId, weekday, rush) * 60 / 2)
    }

    /** The wait to start a trip at [stationId], where some lines only call about once an hour or less. */
    fun waitAt(network: TransitNetwork, lineId: String, stationId: Int, atMs: Long?): Int {
        val usual = waitSeconds(lineId, atMs)
        return if (atMs != null && network.isRare(lineId, stationId)) maxOf(usual, RARE_WAIT_SECONDS) else usual
    }

    /** Whether trains usually run at this moment. */
    fun inService(atMs: Long): Boolean =
        kstOf(atMs).let { it.serviceMinute in ServiceEstimator.FIRST_MINUTE..ServiceEstimator.lastMinute(it.serviceWeekday) }

    /** Whether a ride ending at this moment ends before trains usually stop for the night. */
    fun stillRunning(atMs: Long): Boolean =
        kstOf(atMs).let { it.serviceMinute in ServiceEstimator.FIRST_MINUTE..ServiceEstimator.endMinute(it.serviceWeekday) }

    /** Whether the last train may already have gone. Lines, stations and directions differ, and the app has no timetable. */
    fun lastTrainNear(atMs: Long): Boolean = kstOf(atMs).serviceMinute >= LAST_TRAIN_WATCH_MINUTE
}
