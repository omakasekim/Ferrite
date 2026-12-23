package dev.omakasekim.ferrite.ui.common

import dev.omakasekim.ferrite.airport.Flight
import dev.omakasekim.ferrite.airport.FlightFeedException
import dev.omakasekim.ferrite.bus.BusArrival
import dev.omakasekim.ferrite.bus.BusFeedException
import dev.omakasekim.ferrite.live.FeedException
import dev.omakasekim.ferrite.live.FeedSource
import dev.omakasekim.ferrite.live.countdownParts

/** How long a report stays worth showing when no newer one arrives. After this it is dropped, not shown as current. */
const val REPORT_LIFETIME_MS = 120_000L

/** The wait as a number and a unit. An estimate is never given in seconds, because nobody knows it that closely. */
fun waitParts(seconds: Int, source: FeedSource): Pair<String, String> =
    countdownParts(if (source == FeedSource.ESTIMATE) seconds.coerceAtLeast(60) else seconds)

/** The wait in a line of text, with "about" in front of an estimate. */
fun waitText(seconds: Int, source: FeedSource): String {
    if (source != FeedSource.ESTIMATE && seconds <= 0) return "도착"
    val (value, unit) = waitParts(seconds, source)
    return if (source == FeedSource.ESTIMATE) "약 $value$unit" else "$value$unit"
}

/**
 * What to tell someone when a request failed. Only the services' own answers are passed on: a network error's text
 * is English and can hold the whole address, and the address holds the key.
 */
fun problemText(error: Throwable, fallback: String, key: String = ""): String {
    val answer = when (error) {
        is FeedException, is BusFeedException, is FlightFeedException -> error.message
        else -> null
    }
    if (answer.isNullOrBlank()) return fallback
    return if (key.isBlank()) answer else answer.replace(key, "(키)")
}

/** A flight's status in words. The service leaves it blank for most flights, which does not mean they are on time. */
fun statusLabel(flight: Flight): String = when {
    flight.status.isNotBlank() -> flight.status
    flight.isDelayed -> "시각 변경"
    else -> "예정"
}

/** Seconds until a bus comes, counted down from the report. Null when the report gave no time. */
fun busSeconds(arrival: BusArrival, reportedAtMs: Long, nowMs: Long): Int? =
    arrival.seconds?.let { (it - ((nowMs - reportedAtMs) / 1000).toInt()).coerceAtLeast(0) }
