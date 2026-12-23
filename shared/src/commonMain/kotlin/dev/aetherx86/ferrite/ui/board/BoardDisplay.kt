package dev.omakasekim.ferrite.ui.board

import dev.omakasekim.ferrite.live.Approach
import dev.omakasekim.ferrite.live.BoardFrame
import dev.omakasekim.ferrite.live.BoardPath
import dev.omakasekim.ferrite.live.FeedSource
import dev.omakasekim.ferrite.live.Phase
import dev.omakasekim.ferrite.live.of
import dev.omakasekim.ferrite.ui.common.waitParts
import dev.omakasekim.ferrite.ui.common.waitText

/** Just the words and numbers on a board, so the page only recomposes when one of them changes. */
data class BoardDisplay(
    val pill: String,
    val cornerLabel: String,
    val destination: String,
    val detail: String,
    val trainNumber: String?,
    val value: String,
    val unit: String,
    val valueIsUrgent: Boolean,
    val switched: Boolean,
    val trainKey: Long,
    val noService: Boolean,
) {
    companion object {
        fun of(frame: BoardFrame, path: BoardPath, feedSource: FeedSource, englishOf: (String) -> String): BoardDisplay {
            // While the arrival color spreads or recedes, the page underneath already shows the following train.
            val focus = if (frame.atPlatform != null && frame.phase in setOf(Phase.ARRIVED, Phase.CLOSING)) frame.following else frame.focus
            val source = feedSource.of(focus)
            val seconds = if (focus == null) 0 else frame.secondsToFocusOf(focus)
            val (value, unit) = waitParts(seconds, source)
            val previous = path.upstream.firstOrNull()?.name
            val phase = if (frame.atPlatform != null && frame.phase in setOf(Phase.ARRIVED, Phase.CLOSING)) Phase.WAITING else frame.phase
            // Nobody has reported an estimated train, so the board does not say what it is doing.
            val estimated = source == FeedSource.ESTIMATE
            val pill = if (estimated) {
                if (focus != null && phase != Phase.WAITING) "곧 도착 추정" else "다음 열차 추정"
            } else when (phase) {
                Phase.PREVIOUS_DEPARTED -> if (previous != null) "$previous 출발" else "출발"
                Phase.APPROACHING -> "열차 접근 중"
                Phase.ENTERING -> "열차 진입 중"
                else -> "다음 열차"
            }
            val corner = if (estimated) "추정 시간" else if (phase == Phase.WAITING) "다음 열차까지" else "도착까지"
            val english = focus?.let { englishOf(it.destination) }.orEmpty()
            val detail = buildList {
                if (english.isNotEmpty()) add(english)
                when {
                    focus == null -> add("운행 정보 없음")
                    focus.trainNumber != null -> add(buildString {
                        append("열차 ${focus.trainNumber}")
                        if (focus.express) append(" 급행")
                        if (focus.lastTrain) append(" 막차")
                        if (focus.timeEstimated) append(" (시각 추정)")
                    })
                    source == FeedSource.ESTIMATE -> add("배차 간격 기준 추정")
                }
            }.joinToString(" • ")
            return BoardDisplay(
                // The small tag further down is easy to miss next to a number this large.
                pill = if (source == FeedSource.DEMO) "시연 · $pill" else pill,
                cornerLabel = corner,
                destination = focus?.destination?.let { "${it}행" } ?: "${path.terminus.name}행",
                detail = detail,
                trainNumber = focus?.trainNumber,
                value = if (focus == null) "-" else value,
                unit = if (focus == null) "" else unit,
                valueIsUrgent = focus != null && seconds <= 5 && unit == "초",
                switched = frame.justSwitched,
                trainKey = focus?.arrivalAtMs ?: 0L,
                noService = focus == null,
            )
        }
    }
}

private fun BoardFrame.secondsToFocusOf(train: Approach): Int {
    if (train === focus) return secondsToFocus
    val reference = focus ?: return 0
    return secondsToFocus + ((train.arrivalAtMs - reference.arrivalAtMs) / 1000).toInt()
}

/** What the arrival color page says. */
data class PlatformDisplay(
    val destination: String,
    val trainNumber: String?,
    val closing: Boolean,
    val nextLine: String,
    val trainKey: Long,
    /** The biggest words on the page, one to a line in portrait. */
    val headline: String,
    val notice: List<String>,
    /** Nobody reported this train. It is only when one usually comes. */
    val estimated: Boolean,
)

/** One sentence for a screen reader, which changes no more than once a minute. */
fun spokenBoard(display: BoardDisplay, path: BoardPath, source: FeedSource, secondsLeft: Int): String {
    val origin = when (source) {
        FeedSource.LIVE -> "실시간"
        FeedSource.ESTIMATE -> "추정, 실제와 다를 수 있음"
        FeedSource.DEMO -> "시연, 실제 열차가 아님"
    }
    val wait = when {
        display.noService -> "운행 정보 없음"
        secondsLeft < 60 -> if (source == FeedSource.ESTIMATE) "약 1분" else "1분 이내"
        else -> waitText(secondsLeft, source)
    }
    val toward = path.next?.let { "${it.name} 방면, " }.orEmpty()
    return "${path.here.name}, ${path.line.name}, $toward${display.destination}, $wait, $origin"
}

fun platformDisplayOf(frame: BoardFrame, path: BoardPath, nowMs: Long, feedSource: FeedSource): PlatformDisplay? {
    val train = frame.atPlatform ?: return null
    val source = feedSource.of(train)
    val closing = frame.platformPhase == Phase.CLOSING
    val estimated = source == FeedSource.ESTIMATE
    val headline = if (estimated) "도착 추정" else if (closing) "곧 출발" else "당역 도착"
    val notice = when {
        estimated -> listOf("실제 열차를", "확인해 주세요")
        closing -> listOf("문이 닫힙니다", "무리하게 타지 마세요")
        else -> listOf("안전선 뒤로", "물러서 주세요")
    }
    fun shown(nextLine: String) =
        PlatformDisplay("${train.destination}행", train.trainNumber?.let { if (source == FeedSource.DEMO) "시연 $it" else it }, closing, nextLine, train.arrivalAtMs, headline, notice, estimated)
    val next = frame.following ?: return shown("")
    val seconds = ((next.arrivalAtMs - nowMs) / 1000).toInt().coerceAtLeast(0)
    val nextLine = buildString {
        append("다음 열차")
        next.trainNumber?.let { append(" $it") }
        append(" · ${waitText(seconds, feedSource.of(next))} 후")
    }
    return shown(nextLine)
}
