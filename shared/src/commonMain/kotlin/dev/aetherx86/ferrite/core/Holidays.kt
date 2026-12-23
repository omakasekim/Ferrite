package dev.omakasekim.ferrite.core

/**
 * Korea's public holidays, when trains run their Sunday timetable.
 *
 * Fixed days, and the days given in place of one that falls on a weekend or on another holiday, follow the rules in
 * force since 2026, when Labour Day and Constitution Day became public holidays. The days that follow the moon are a
 * table up to [LAST_YEAR]. Holidays declared for a single occasion are not known, except elections already dated.
 */
object Holidays {
    const val FIRST_YEAR = 2026

    /** Later years have no lunar holidays here, so nothing is claimed about them. */
    const val LAST_YEAR = 2040

    /** Lunar New Year's Day, Buddha's Birthday and Chuseok, as month * 100 + day, from [FIRST_YEAR]. */
    private val LUNAR = arrayOf(
        intArrayOf(217, 524, 925), intArrayOf(207, 513, 915), intArrayOf(127, 502, 1003), intArrayOf(213, 520, 922),
        intArrayOf(203, 509, 912), intArrayOf(123, 528, 1001), intArrayOf(211, 516, 919), intArrayOf(131, 506, 908),
        intArrayOf(219, 525, 927), intArrayOf(208, 515, 916), intArrayOf(128, 503, 1004), intArrayOf(215, 522, 924),
        intArrayOf(204, 511, 913), intArrayOf(124, 430, 1002), intArrayOf(212, 518, 921),
    )

    /** Year * 10000 + month * 100 + day. */
    private val ELECTIONS = listOf(20260603, 20280412)

    private val days: Set<Long> by lazy { (FIRST_YEAR..LAST_YEAR).flatMapTo(HashSet()) { ofYear(it) } }

    fun isHoliday(year: Int, month: Int, day: Int): Boolean = isHoliday(daysFromCivil(year, month, day))

    /** @param epochDay days since 1 January 1970 */
    internal fun isHoliday(epochDay: Long): Boolean = epochDay in days

    private fun ofYear(year: Int): Set<Long> {
        fun at(monthDay: Int) = daysFromCivil(year, monthDay / 100, monthDay % 100)
        val (newYear, buddha, chuseok) = LUNAR[year - FIRST_YEAR].map(::at)
        val long = listOf(newYear, chuseok).map { listOf(it - 1, it, it + 1) }
        // New Year's Day and Memorial Day give no day in their place.
        val plain = listOf(at(101), at(606)) + ELECTIONS.filter { it / 10000 == year }.map { at(it % 10000) }
        val single = listOf(at(301), at(501), at(505), buddha, at(717), at(815), at(1003), at(1009), at(1225))
        val named = plain + single + long.flatten()
        val out = named.toHashSet()
        fun giveDayAfter(last: Long) {
            var next = last + 1
            while (next in out || weekdayOf(next) >= 5) next++
            out += next
        }
        // The three-day holidays only make up for a Sunday or another holiday, the single ones for a Saturday too.
        val owed = long.filter { block -> block.any { day -> weekdayOf(day) == 6 || single.contains(day) } }.map { it.last() } +
            single.filter { day -> weekdayOf(day) >= 5 }
        owed.sorted().forEach(::giveDayAfter)
        // Two single holidays on one day.
        single.groupingBy { it }.eachCount().filter { it.value > 1 }.keys.forEach(::giveDayAfter)
        return out
    }
}
