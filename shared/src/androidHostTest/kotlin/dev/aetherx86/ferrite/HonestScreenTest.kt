package dev.omakasekim.ferrite

import androidx.compose.ui.graphics.Color
import dev.omakasekim.ferrite.airport.Flights
import dev.omakasekim.ferrite.airport.Movement
import dev.omakasekim.ferrite.bus.BusArrival
import dev.omakasekim.ferrite.core.epochOfKst
import dev.omakasekim.ferrite.data.TransitNetwork
import dev.omakasekim.ferrite.live.Approach
import dev.omakasekim.ferrite.live.ArrivalFeed
import dev.omakasekim.ferrite.live.BoardEngine
import dev.omakasekim.ferrite.live.BoardPath
import dev.omakasekim.ferrite.live.FeedException
import dev.omakasekim.ferrite.live.FeedSource
import dev.omakasekim.ferrite.live.ServiceEstimator
import dev.omakasekim.ferrite.route.RouteOptions
import dev.omakasekim.ferrite.route.RoutePlanner
import dev.omakasekim.ferrite.ui.board.BoardDisplay
import dev.omakasekim.ferrite.ui.board.platformDisplayOf
import dev.omakasekim.ferrite.ui.board.spokenBoard
import dev.omakasekim.ferrite.ui.common.Palette
import dev.omakasekim.ferrite.ui.common.busSeconds
import dev.omakasekim.ferrite.ui.common.contrastOn
import dev.omakasekim.ferrite.ui.common.problemText
import dev.omakasekim.ferrite.ui.common.relativeLuminance
import dev.omakasekim.ferrite.ui.common.statusLabel
import dev.omakasekim.ferrite.ui.route.TripAlert
import dev.omakasekim.ferrite.ui.route.TripMoment
import dev.omakasekim.ferrite.ui.route.fareText
import dev.omakasekim.ferrite.ui.route.tripMoment
import dev.omakasekim.ferrite.ui.route.tripWarnings
import dev.omakasekim.ferrite.ui.walk.walkCaution
import dev.omakasekim.ferrite.walk.WalkProfile
import dev.omakasekim.ferrite.walk.WalkRoute
import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a board says about a train nobody has reported, and whether the words on it can be read. */
class HonestScreenTest {
    private val network = TransitNetwork.parse(File("src/commonMain/composeResources/files/network.json").readText())
    private val station = network.named("삼각지")!!
    private val path = BoardPath.allFrom(network, network.line("S4")!!, station).first()
    private val now = 1_800_000_000_000L

    private fun display(source: FeedSource, secondsAway: Int): BoardDisplay {
        val number = if (source == FeedSource.ESTIMATE) null else "4014"
        val trains = listOf(secondsAway, secondsAway + 300).map { Approach(number, path.terminus.name, now + it * 1000L) }
        return BoardDisplay.of(BoardEngine(path).frame(ArrivalFeed(source, trains, now), now), path, source) { "" }
    }

    @Test
    fun anEstimatedTrainIsNeverSaidToBeMovingOrEntering() {
        for (seconds in listOf(3, 10, 40, 80, 200)) {
            val shown = display(FeedSource.ESTIMATE, seconds)
            assertTrue("추정" in shown.pill, "at $seconds s the board says '${shown.pill}'")
            assertTrue("진입" !in shown.pill && "접근" !in shown.pill && "출발" !in shown.pill, shown.pill)
        }
        assertEquals("열차 진입 중", display(FeedSource.LIVE, 3).pill)
        assertEquals("시연 · 열차 진입 중", display(FeedSource.DEMO, 3).pill)
    }

    @Test
    fun anEstimateIsNotCountedInSeconds() {
        assertEquals("1" to "분", display(FeedSource.ESTIMATE, 47).let { it.value to it.unit })
        assertEquals("47" to "초", display(FeedSource.LIVE, 47).let { it.value to it.unit })
    }

    private fun contrast(a: Color, b: Color): Float {
        val (low, high) = listOf(a.relativeLuminance(), b.relativeLuminance()).sorted()
        return (high + 0.05f) / (low + 0.05f)
    }

    @Test
    fun everyTextColorCanBeReadOnEveryPanel() {
        for (text in listOf(Palette.Text, Palette.TextSoft, Palette.TextDim, Palette.TextFaint)) {
            for (behind in listOf(Palette.Ink, Palette.InkRaised, Palette.Panel, Palette.PanelHigh)) {
                assertTrue(contrast(text, behind) >= 4.5f, "$text on $behind is ${contrast(text, behind)}")
            }
        }
    }

    @Test
    fun wordsOnALineColorUseWhicheverInkReadsBetter() {
        for (line in network.lines) {
            val color = Color(line.colorArgb)
            val best = maxOf(contrast(Palette.Ink, color), contrast(Palette.Text, color))
            assertEquals(best, contrast(contrastOn(color), color), 0.001f, line.name)
        }
    }

    @Test
    fun theArrivalPageOfAnEstimateDoesNotSayATrainIsHere() {
        fun page(source: FeedSource) = Approach(null, path.terminus.name, now - 3_000).let { train ->
            platformDisplayOf(BoardEngine(path).frame(ArrivalFeed(source, listOf(train), now), now), path, now, source)!!
        }
        assertEquals("도착 추정", page(FeedSource.ESTIMATE).headline)
        assertTrue(page(FeedSource.ESTIMATE).notice.none { "문" in it || "안전선" in it })
        assertEquals("당역 도착", page(FeedSource.LIVE).headline)
    }

    @Test
    fun aScreenReaderHearsWhereTheNumberComesFrom() {
        for ((source, word) in mapOf(FeedSource.LIVE to "실시간", FeedSource.ESTIMATE to "추정", FeedSource.DEMO to "시연")) {
            val spoken = spokenBoard(display(source, 185), path, source, 185)
            assertTrue(word in spoken && "삼각지" in spoken && "3분" in spoken, spoken)
        }
        // It does not change every second, or it would never stop talking.
        assertEquals(
            spokenBoard(display(FeedSource.LIVE, 40), path, FeedSource.LIVE, 40),
            spokenBoard(display(FeedSource.LIVE, 25), path, FeedSource.LIVE, 25),
        )
    }

    @Test
    fun aNetworkErrorNeverShowsTheAddressOrTheKey() {
        val key = "SECRETKEY123"
        val network = IOException("unexpected end of stream on http://swopenapi.seoul.go.kr/api/subway/$key/json")
        assertEquals("연결 확인", problemText(network, "연결 확인", key))
        assertEquals("인증키 (키) 오류", problemText(FeedException("인증키 $key 오류"), "연결 확인", key))
    }

    @Test
    fun aFlightWithNoStatusIsNotCalledOnTime() {
        val flight = Flights.demo(Movement.DEPARTURE, now).first { it.status.isBlank() }
        assertEquals("예정", statusLabel(flight))
        assertEquals("시각 변경", statusLabel(flight.copy(estimated = "0001", scheduled = "0000")))
        assertEquals("결항", statusLabel(flight.copy(status = "결항")))
    }

    @Test
    fun aBusCountsDownFromItsReport() {
        val bus = BusArrival("110A", "", 95, 1, "", true)
        assertEquals(95, busSeconds(bus, now, now))
        assertEquals(65, busSeconds(bus, now, now + 30_000))
        assertEquals(0, busSeconds(bus, now, now + 300_000))
        assertNull(busSeconds(bus.copy(seconds = null), now, now))
    }

    @Test
    fun aStepFreeOrBrightWalkSaysWhatItCannotPromise() {
        fun route(profile: WalkProfile, stairs: Int) = WalkRoute(profile, emptyList(), 0.0, 0, stairs, 0, emptyList())
        assertTrue("승강기" in walkCaution(route(WalkProfile.STEP_FREE, 0))!!)
        assertTrue("계단이 2곳" in walkCaution(route(WalkProfile.STEP_FREE, 2))!!)
        assertTrue("확인되지 않았습니다" in walkCaution(route(WalkProfile.BRIGHT, 0))!!)
        assertNull(walkCaution(route(WalkProfile.FASTEST, 3)))
    }

    private fun trip() = RoutePlanner(network).journeys(network.named("삼각지")!!, network.named("강남")!!, RouteOptions(departAtMs = now)).first { it.trip.transfers.isNotEmpty() }.trip

    @Test
    fun theGetOffAlertComesOnceBeforeEachStop() {
        val trip = trip()
        val alert = TripAlert().apply { start(trip, now) }
        val total = trip.legs.sumOf { it.seconds } + trip.transfers.sumOf { it.seconds + it.waitSeconds }
        val due = (0..total + 60).filter { alert.dueNow(now + it * 1000L) }
        assertEquals(trip.legs.size, due.size)
        assertEquals(trip.legs.first().seconds - TripAlert.WARN_SECONDS, due.first())
        assertFalse(alert.missed)
        assertEquals(TripMoment.Arrived, tripMoment(trip, total))
    }

    @Test
    fun anAlertThatCouldNotBeGivenInTimeIsOwnedUpTo() {
        val trip = trip()
        val alert = TripAlert().apply { start(trip, now) }
        // The phone slept through the first stop. Ringing now would point at the wrong station.
        assertFalse(alert.dueNow(now + (trip.legs.first().seconds + 30) * 1000L))
        assertTrue(alert.missed)
        alert.stop()
        assertFalse(alert.missed || alert.dueNow(now))
    }

    @Test
    fun savedKeysAreLeftOutOfBackupsAndTransfers() {
        val manifest = File("../androidApp/src/main/AndroidManifest.xml").readText()
        assertTrue("android:allowBackup=\"false\"" in manifest)
        assertTrue("android:dataExtractionRules=\"@xml/data_extraction_rules\"" in manifest)
        val rules = File("../androidApp/src/main/res/xml/data_extraction_rules.xml").readText()
        for (section in listOf("cloud-backup", "device-transfer")) {
            assertTrue("<exclude domain=\"sharedpref\" />" in rules.substringAfter("<$section>").substringBefore("</$section>"), section)
        }
    }

    @Test
    fun aReportedTrainWithNoReportedTimeIsShownAsAnEstimate() {
        val train = Approach("4014", path.terminus.name, now + 40_000, timeEstimated = true)
        val frame = BoardEngine(path).frame(ArrivalFeed(FeedSource.LIVE, listOf(train), now), now)
        val shown = BoardDisplay.of(frame, path, FeedSource.LIVE) { "" }
        assertEquals("분", shown.unit)
        assertTrue("추정" in shown.pill, shown.pill)
        val here = train.copy(arrivalAtMs = now - 3_000)
        val standing = BoardEngine(path).frame(ArrivalFeed(FeedSource.LIVE, listOf(here), now), now)
        assertEquals("도착 추정", platformDisplayOf(standing, path, now, FeedSource.LIVE)!!.headline)
    }

    @Test
    fun aMissingFareIsSaidToBeUnknown() {
        val known = trip()
        assertTrue(fareText(known).endsWith("원"))
        val shinbundang = RoutePlanner(network).journeys(network.named("강남")!!, network.named("판교")!!, RouteOptions(departAtMs = now)).first().trip
        assertNull(shinbundang.fare)
        assertTrue("요금 모름" in fareText(shinbundang) && "unknown" in fareText(shinbundang), fareText(shinbundang))
        assertTrue("0원" !in fareText(shinbundang))
    }

    @Test
    fun everyWarningIsInKoreanAndEnglish() {
        val plain = trip().copy(outsideServiceHours = false, lastTrainNear = false, rareService = false)
        val weekday = epochOfKst(2026, 12, 22, 12, 0, 0)
        val christmas = epochOfKst(2026, 12, 25, 12, 0, 0)
        assertTrue(tripWarnings(plain, weekday).isEmpty())
        val all = listOf(
            tripWarnings(plain.copy(outsideServiceHours = true), weekday),
            tripWarnings(plain.copy(lastTrainNear = true), weekday),
            tripWarnings(plain.copy(rareService = true), weekday),
            tripWarnings(plain, christmas),
        ).map { it.single() }
        assertEquals(4, all.map { it.title }.toSet().size)
        for (warning in all) {
            val (korean, english) = warning.body.split("\n")
            assertTrue(korean.any { it in '가'..'힣' } && english.none { it in '가'..'힣' }, warning.body)
        }
        // A plain Sunday is not a holiday.
        assertTrue(tripWarnings(plain, epochOfKst(2026, 12, 20, 12, 0, 0)).isEmpty())
    }

    @Test
    fun anEstimatedTrainKeepsItsArrivalTimeFromOneFrameToTheNext() {
        val noon = epochOfKst(2026, 12, 22, 12, 0, 0)
        val arrivals = (0L..900L step 50).map { ServiceEstimator.next(path, noon + it).trains.first().arrivalAtMs }.toSet()
        assertEquals(1, arrivals.size)
    }
}
