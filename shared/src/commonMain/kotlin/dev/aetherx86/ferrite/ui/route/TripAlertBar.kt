package dev.omakasekim.ferrite.ui.route

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.omakasekim.ferrite.core.nowMillis
import dev.omakasekim.ferrite.platform.LocalHost
import dev.omakasekim.ferrite.route.Trip
import dev.omakasekim.ferrite.ui.common.AppIcon
import dev.omakasekim.ferrite.ui.common.GhostButton
import dev.omakasekim.ferrite.ui.common.Icon
import dev.omakasekim.ferrite.ui.common.Label
import dev.omakasekim.ferrite.ui.common.Palette
import kotlinx.coroutines.delay

/**
 * The get-off alert at the foot of every tab. Tunnels hide GPS, so it goes by the clock from the moment it was
 * started, and says so.
 */
@Composable
fun TripAlertBar(alert: TripAlert) {
    val trip = alert.trip ?: return
    val host = LocalHost.current
    var now by remember { mutableLongStateOf(nowMillis()) }
    LaunchedEffect(trip, alert) {
        while (true) {
            now = nowMillis()
            if (alert.dueNow(now)) host.alert()
            delay(1000)
        }
    }
    val elapsed = ((now - alert.startedAtMs) / 1000).toInt()
    Row(
        Modifier.fillMaxWidth().background(Palette.PanelHigh).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(Icon.BELL, Palette.Accent, size = 18.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Label(alertText(trip, tripMoment(trip, elapsed)), size = 14.sp, weight = FontWeight.Bold, maxLines = 3)
            Label(
                if (alert.missed) "앱이 멈춰 있던 동안 알림 때가 지났습니다. 지금 역을 확인해 주세요."
                else "시간으로 추정합니다. 약 1분 전에 소리와 진동으로 알리며, 앱을 화면에 켜 두어야 합니다.",
                size = 12.sp,
                color = if (alert.missed) Palette.Moderate else Palette.TextSoft,
                maxLines = 4,
            )
        }
        Spacer(Modifier.width(8.dp))
        GhostButton("끄기", { alert.stop() })
    }
}

internal fun alertText(trip: Trip, moment: TripMoment): String = when (moment) {
    is TripMoment.Riding -> "${trip.legs[moment.leg].to.name}에서 내립니다 \u00B7 약 ${formatDuration(moment.secondsLeft)} 후 추정"
    is TripMoment.Changing -> "${trip.transfers[moment.transfer].toLine.name}(으)로 갈아탈 시간입니다"
    TripMoment.Arrived -> "도착할 시간이 되었습니다"
}
