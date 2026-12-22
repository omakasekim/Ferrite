package dev.omakasekim.ferrite

import dev.omakasekim.ferrite.core.epochOfKst
import dev.omakasekim.ferrite.data.TransitNetwork
import dev.omakasekim.ferrite.route.RouteOptions
import dev.omakasekim.ferrite.route.RoutePlanner
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Arrive-by plans on the shipped network, around the hours where headways change. */
class ArriveByPropertyTest {
    private val network = TransitNetwork.parse(File("src/commonMain/composeResources/files/network.json").readText())
    private val planner = RoutePlanner(network)

    @Test
    fun everyPlanArrivesInTimeAndMatchesAReplanAtItsDeparture() {
        val random = Random(1222)
        val capital = network.stations.filter { it.region == "capital" && it.lines.isNotEmpty() }
        val hours = listOf(5 to 50, 6 to 40, 7 to 5, 9 to 20, 9 to 45, 18 to 0, 20 to 10, 21 to 30, 23 to 50)
        var checked = 0
        repeat(150) {
            val from = capital[random.nextInt(capital.size)]
            val to = capital[random.nextInt(capital.size)]
            val (h, m) = hours[random.nextInt(hours.size)]
            val day = 21 + random.nextInt(7)
            val target = epochOfKst(2026, 12, day, h, m, 0)
            for (plan in planner.arriveBy(from, to, target)) {
                assertTrue(plan.arriveAtMs <= target, "${from.name}->${to.name} at $h:$m arrives ${(plan.arriveAtMs - target) / 1000}s late")
                val replanned = planner.journeys(from, to, RouteOptions(departAtMs = plan.departAtMs))
                    .firstOrNull { it.trip.transferCount == plan.journey.trip.transferCount }
                assertNotNull(replanned, "${from.name}->${to.name} at $h:$m: no ${plan.journey.trip.transferCount}-change trip when leaving at the planned time")
                assertEquals(replanned.trip.seconds, plan.journey.trip.seconds, "${from.name}->${to.name} at $h:$m: plan does not match its departure")
                assertEquals(plan.departAtMs + plan.journey.trip.seconds * 1000L, plan.arriveAtMs)
                checked++
            }
        }
        assertTrue(checked > 100)
    }
}
