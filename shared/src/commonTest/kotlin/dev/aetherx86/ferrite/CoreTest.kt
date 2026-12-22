package dev.omakasekim.ferrite

import dev.omakasekim.ferrite.audio.BoardSound
import dev.omakasekim.ferrite.audio.SoundSynth
import dev.omakasekim.ferrite.core.LatLng
import dev.omakasekim.ferrite.core.bearingDegrees
import dev.omakasekim.ferrite.core.distanceMeters
import dev.omakasekim.ferrite.core.epochOfKst
import dev.omakasekim.ferrite.core.initialOf
import dev.omakasekim.ferrite.core.kstOf
import dev.omakasekim.ferrite.core.nextKstAt
import dev.omakasekim.ferrite.airport.Flights
import dev.omakasekim.ferrite.core.searchScore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CoreTest {
    @Test
    fun searchFindsNamesByInitialSounds() {
        assertEquals('ㅅ', initialOf('삼'))
        assertEquals(0, searchScore("삼각지", "삼각지"))
        assertNotNull(searchScore("삼각지", "ㅅㄱㅈ"))
        assertNotNull(searchScore("삼각지", "삼ㄱ"))
        assertNotNull(searchScore("구로디지털단지", "디지털"))
        assertNull(searchScore("삼각지", "ㅅㅅ"))
        assertNull(searchScore("삼각지", ""))
    }

    @Test
    fun exactBeatsPrefixBeatsMiddle() {
        val exact = searchScore("강남", "강남")!!
        val prefix = searchScore("강남구청", "강남")!!
        val middle = searchScore("신강남", "강남")!!
        assertTrue(exact < prefix && prefix < middle)
    }

    @Test
    fun koreanTimeRoundTripsAndCrossesMidnight() {
        val at = epochOfKst(2026, 10, 31, 17, 58, 55)
        val time = kstOf(at)
        assertEquals(listOf(2026, 10, 31, 17, 58, 55), listOf(time.year, time.month, time.day, time.hour, time.minute, time.second))
        assertEquals("토", time.weekdayName)
        val late = kstOf(epochOfKst(2026, 11, 2, 0, 30, 0))
        // Half past midnight on Monday still belongs to Sunday's service.
        assertEquals(0, late.weekday)
        assertEquals(6, late.serviceWeekday)
        assertEquals(1470, late.serviceMinute)
    }

    @Test
    fun leapDaysAndYearEndsAreRight() {
        val leap = kstOf(epochOfKst(2028, 2, 29, 12, 0, 0))
        assertEquals(2 to 29, leap.month to leap.day)
        val next = kstOf(epochOfKst(2026, 12, 31, 23, 59, 59) + 1000)
        assertEquals(listOf(2027, 1, 1), listOf(next.year, next.month, next.day))
    }

    @Test
    fun distancesAndBearingsMatchKnownValues() {
        val seoul = LatLng(37.5547, 126.9707)
        val busan = LatLng(35.1152, 129.0422)
        val km = distanceMeters(seoul, busan) / 1000
        assertTrue(km in 315.0..335.0, "$km")
        assertTrue(bearingDegrees(seoul, LatLng(38.0, 126.9707)) < 1.0)
        assertTrue(kotlin.math.abs(bearingDegrees(seoul, LatLng(37.5547, 127.5)) - 90) < 1.0)
    }

    @Test
    fun soundsAreAudibleAndNeverClip() {
        for (sound in BoardSound.entries) {
            val samples = SoundSynth.render(sound)
            assertTrue(samples.size > SoundSynth.SAMPLE_RATE, sound.name)
            val peak = samples.maxOf { kotlin.math.abs(it.toInt()) }
            assertTrue(peak in 3000..31000, "$sound peaks at $peak")
        }
    }

    @Test
    fun wavHeaderDescribesTheSamples() {
        val samples = ShortArray(100) { it.toShort() }
        val wav = SoundSynth.toWav(samples)
        assertEquals(244, wav.size)
        assertEquals("RIFF", wav.copyOfRange(0, 4).decodeToString())
        assertEquals("data", wav.copyOfRange(36, 40).decodeToString())
    }

    @Test
    fun departurePresetsPickTheNextTimeTheClockShowsThem() {
        // Friday 20:00 in Korea: 08:00 has passed today, so it is Saturday morning, and 23:00 is still tonight.
        val friday8pm = epochOfKst(2026, 12, 25, 20, 0, 0)
        assertEquals(epochOfKst(2026, 12, 26, 8, 0, 0), nextKstAt(friday8pm, 8, 0))
        assertEquals(epochOfKst(2026, 12, 25, 23, 0, 0), nextKstAt(friday8pm, 23, 0))
        // Late at night the 01:00 preset is the coming one, not the one that started this day.
        val late = epochOfKst(2026, 12, 31, 23, 30, 0)
        assertEquals(epochOfKst(2027, 1, 1, 1, 0, 0), nextKstAt(late, 1, 0))
        // A preset matching the current minute stays today.
        assertEquals(epochOfKst(2026, 12, 25, 18, 30, 0), nextKstAt(epochOfKst(2026, 12, 25, 18, 30, 20), 18, 30))
    }

    @Test
    fun flightBoardWindowDoesNotWrapPastMidnight() {
        assertEquals("1415", Flights.fromTime(epochOfKst(2026, 12, 25, 15, 15, 0)))
        assertEquals("0000", Flights.fromTime(epochOfKst(2026, 12, 25, 0, 30, 0)))
        assertEquals("0000", Flights.fromTime(epochOfKst(2026, 12, 25, 1, 0, 0)))
        assertEquals("0001", Flights.fromTime(epochOfKst(2026, 12, 25, 1, 1, 0)))
    }
}
