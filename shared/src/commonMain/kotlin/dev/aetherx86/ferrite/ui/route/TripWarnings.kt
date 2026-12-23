package dev.omakasekim.ferrite.ui.route

import dev.omakasekim.ferrite.core.kstOf
import dev.omakasekim.ferrite.route.Trip

/** Something about a trip its times do not show. In Korean and then English, since missing a last train is costly. */
class TripWarning(val title: String, val body: String)

fun tripWarnings(trip: Trip, departAtMs: Long): List<TripWarning> = buildList {
    if (trip.outsideServiceHours) {
        add(
            TripWarning(
                "열차가 다니지 않을 수 있습니다",
                "출발, 환승이나 도착 시각이 평소 운행 시간 밖입니다. 첫차와 막차 시각을 확인해 주세요.\n" +
                    "Trains may not be running at these times. Check the first and last trains.",
            ),
        )
    } else if (trip.lastTrainNear) {
        add(
            TripWarning(
                "막차 시각을 확인해 주세요",
                "이 앱에는 역별 막차 시간표가 없습니다. 환승할 열차가 이미 끊겼을 수 있습니다.\n" +
                    "The last train may already have gone. This app has no last train times.",
            ),
        )
    }
    if (trip.rareService) {
        add(
            TripWarning(
                "열차가 드문 구간이 있습니다",
                "하루 몇 번이나 한 시간에 한 번쯤만 다니는 구간을 지납니다. 기다리는 시간이 훨씬 길 수 있으니 시간표를 확인해 주세요.\n" +
                    "Trains are rare on part of this trip. The wait can be much longer, so check the timetable.",
            ),
        )
    }
    val day = kstOf(departAtMs)
    // The service day counts a public holiday as a Sunday. After midnight it is still the day before.
    val weekday = if (day.hour < 3) (day.weekday + 6) % 7 else day.weekday
    if (day.serviceWeekday == 6 && weekday != 6) {
        add(
            TripWarning(
                "공휴일 운행 기준입니다",
                "공휴일이라 일요일 배차 간격으로 계산했습니다. 임시 공휴일은 반영하지 못합니다.\n" +
                    "It is a public holiday, so this uses Sunday intervals.",
            ),
        )
    }
}

/** The fare, or that it is not known. It is never left out, because a missing fare reads as a free one. */
fun fareText(trip: Trip): String {
    val fare = trip.fare ?: return listOfNotNull("요금 모름(fare unknown)", trip.fareNote).joinToString(": ")
    return "약 ${formatWon(fare)}원"
}
