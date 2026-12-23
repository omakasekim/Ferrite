package dev.omakasekim.ferrite.ui.route

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.omakasekim.ferrite.route.Trip

/** Where a trip should be by the clock. */
sealed interface TripMoment {
    data class Riding(val leg: Int, val secondsLeft: Int) : TripMoment
    data class Changing(val transfer: Int) : TripMoment
    data object Arrived : TripMoment
}

fun tripMoment(trip: Trip, elapsedSeconds: Int): TripMoment {
    var cursor = 0
    trip.legs.forEachIndexed { index, leg ->
        cursor += leg.seconds
        if (elapsedSeconds < cursor) return TripMoment.Riding(index, cursor - elapsedSeconds)
        val transfer = trip.transfers.getOrNull(index) ?: return@forEachIndexed
        cursor += transfer.seconds + transfer.waitSeconds
        if (elapsedSeconds < cursor) return TripMoment.Changing(index)
    }
    return TripMoment.Arrived
}

/**
 * The get-off alert. It lives with the app, not with the screen that started it, so looking at the map or a board
 * does not end it.
 */
class TripAlert {
    var trip by mutableStateOf<Trip?>(null)
        private set
    var startedAtMs = 0L
        private set

    /** A stop's alert came due while the app could not run, so it was not given in time. */
    var missed by mutableStateOf(false)
        private set
    private val handled = HashSet<Int>()

    fun start(trip: Trip, nowMs: Long) {
        handled.clear()
        missed = false
        startedAtMs = nowMs
        this.trip = trip
    }

    fun stop() {
        trip = null
        missed = false
        handled.clear()
    }

    /** True once for each stop to get off at, shortly before it. */
    fun dueNow(nowMs: Long): Boolean {
        val trip = trip ?: return false
        val elapsed = ((nowMs - startedAtMs) / 1000).toInt()
        var start = 0
        var due = false
        trip.legs.forEachIndexed { index, leg ->
            val end = start + leg.seconds
            if (elapsed >= maxOf(start, end - WARN_SECONDS) && handled.add(index)) {
                if (elapsed <= end) {
                    due = true
                    missed = false
                } else {
                    missed = true
                }
            }
            start = end + (trip.transfers.getOrNull(index)?.let { it.seconds + it.waitSeconds } ?: 0)
        }
        return due
    }

    companion object {
        const val WARN_SECONDS = 70
    }
}
