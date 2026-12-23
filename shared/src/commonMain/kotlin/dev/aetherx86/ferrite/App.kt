package dev.omakasekim.ferrite

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.omakasekim.ferrite.data.CongestionTable
import dev.omakasekim.ferrite.data.GeoMapData
import dev.omakasekim.ferrite.data.TransitNetwork
import dev.omakasekim.ferrite.platform.Host
import dev.omakasekim.ferrite.platform.LocalHost
import dev.omakasekim.ferrite.platform.LocalReduceMotion
import dev.omakasekim.ferrite.resources.Res
import dev.omakasekim.ferrite.ui.AppRoot
import dev.omakasekim.ferrite.ui.common.Label
import dev.omakasekim.ferrite.ui.common.LocalFonts
import dev.omakasekim.ferrite.ui.common.NoticeCard
import dev.omakasekim.ferrite.ui.common.Palette
import dev.omakasekim.ferrite.ui.common.rememberAppFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Where to open, for links and for recording a demonstration. */
data class StartRequest(
    val station: String? = null,
    val line: String? = null,
    val demo: Boolean = false,
    val tab: String? = null,
    val walkTo: String? = null,
    val walkFrom: String? = null,
    val routeFrom: String? = null,
    val routeTo: String? = null,
    val focus: String? = null,
    val driveFrom: String? = null,
    val driveTo: String? = null,
    /** Station names separated by commas, added to a trip. */
    val trip: String? = null,
    /** "lat,lon,name" endpoints for walking, driving or world transit, and the mode: walk, drive or world. */
    val spotFrom: String? = null,
    val spotTo: String? = null,
    val spotMode: String? = null,
    /** "lat,lon,name", to open the street map there. */
    val around: String? = null,
    val seq: Long = 0L,
)

private var cachedServices: AppServices? = null

@Composable
fun App(host: Host, start: StartRequest = StartRequest()) {
    val fonts = rememberAppFonts()
    var tries by remember { mutableStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    val services by produceState<AppServices?>(cachedServices, tries) {
        if (value == null) {
            failed = false
            for (attempt in 0..3) {
                val loaded = runCatching { withContext(Dispatchers.Default) { loadServices(host) } }.getOrNull()
                if (loaded != null) {
                    cachedServices = loaded
                    value = loaded
                    break
                }
                delay(50)
            }
            failed = value == null
        }
    }
    CompositionLocalProvider(LocalHost provides host, LocalFonts provides fonts, LocalReduceMotion provides host.reduceMotion()) {
        val loaded = services
        if (loaded == null) {
            Box(Modifier.fillMaxSize().background(Palette.Ink).padding(24.dp), contentAlignment = Alignment.Center) {
                if (failed) NoticeCard("노선 데이터를 읽지 못했습니다", "다시 시도해도 같으면 앱을 새로 설치해 주세요.", action = "다시 시도", onAction = { tries++ })
                else Label("불러오는 중", color = Palette.TextDim)
            }
        } else {
            CompositionLocalProvider(LocalServices provides loaded) {
                AppRoot(start)
            }
        }
    }
}

private suspend fun loadServices(host: Host): AppServices {
    val network = TransitNetwork.parse(Res.readBytes("files/network.json").decodeToString())
    val congestion = runCatching { CongestionTable.parse(Res.readBytes("files/congestion.json").decodeToString()) }.getOrNull()
    val geo = runCatching { GeoMapData.parse(Res.readBytes("files/geo.json").decodeToString()) }.getOrNull()
    return AppServices(network, congestion, geo, AppSettings(host.store))
}
