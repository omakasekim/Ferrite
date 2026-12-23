package dev.omakasekim.ferrite.live

/** Where a board's numbers come from. Shown on screen, so nothing passes for what it is not. */
enum class FeedSource {
    /** Reported by the operator for this train, just now. */
    LIVE,

    /** Worked out from typical service intervals, because no live report is available here. */
    ESTIMATE,

    /** Scripted, for showing what the board does. */
    DEMO,
}

/** One train on its way to one platform. */
data class Approach(
    /** Null when no one has reported which train this is. */
    val trainNumber: String?,
    val destination: String,
    val arrivalAtMs: Long,
    val express: Boolean = false,
    val lastTrain: Boolean = false,
    /** The operator said where this train is but not when it comes, so [arrivalAtMs] is worked out from the distance. */
    val timeEstimated: Boolean = false,
)

/** The label a train deserves. A reported train with no reported time is only an estimate of when it comes. */
fun FeedSource.of(train: Approach?): FeedSource =
    if (this == FeedSource.LIVE && train?.timeEstimated == true) FeedSource.ESTIMATE else this

data class ArrivalFeed(
    val source: FeedSource,
    val trains: List<Approach>,
    /** When this information was produced. */
    val atMs: Long,
)
