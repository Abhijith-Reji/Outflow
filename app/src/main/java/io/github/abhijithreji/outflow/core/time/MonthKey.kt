package io.github.abhijithreji.outflow.core.time

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Local calendar month key formatted as `YYYY-MM`.
 * Stored dates never shift with device time zone changes.
 */
data class MonthKey(val year: Int, val month: Int) : Comparable<MonthKey> {
    init {
        require(year in 1900..9999) { "Year out of supported range: $year" }
        require(month in 1..12) { "Month must be 1..12: $month" }
    }

    val value: String
        get() = "%04d-%02d".format(Locale.ROOT, year, month)

    fun toYearMonth(): YearMonth = YearMonth.of(year, month)

    fun startDate(): LocalDate = LocalDate.of(year, month, 1)

    fun endDate(): LocalDate = toYearMonth().atEndOfMonth()

    fun previous(): MonthKey = plusMonths(-1)

    fun next(): MonthKey = plusMonths(1)

    fun plusMonths(delta: Long): MonthKey {
        val ym = toYearMonth().plusMonths(delta)
        return MonthKey(ym.year, ym.monthValue)
    }

    /**
     * Returns [count] consecutive months ending at this month, ordered oldest first.
     */
    fun endingWindow(count: Int): List<MonthKey> {
        require(count > 0) { "Window count must be positive: $count" }
        return (count - 1 downTo 0).map { offset -> plusMonths(-offset.toLong()) }
    }

    fun displayLabel(): String = toYearMonth().format(DISPLAY_MONTH_FORMAT)

    fun shortLabel(): String = toYearMonth().format(SHORT_MONTH_FORMAT)

    override fun compareTo(other: MonthKey): Int =
        compareValuesBy(this, other, MonthKey::year, MonthKey::month)

    override fun toString(): String = value

    companion object {
        private val VALUE_REGEX = Regex("""^(\d{4})-(\d{2})$""")
        private val DISPLAY_MONTH_FORMAT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
        private val SHORT_MONTH_FORMAT = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
        val ISO_DATE: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

        fun fromDate(date: LocalDate): MonthKey = MonthKey(date.year, date.monthValue)

        fun parse(raw: String): MonthKey {
            val match = VALUE_REGEX.matchEntire(raw.trim())
                ?: throw IllegalArgumentException("Invalid month key: $raw")
            return MonthKey(match.groupValues[1].toInt(), match.groupValues[2].toInt())
        }

        fun formatIsoDate(date: LocalDate): String = date.format(ISO_DATE)

        fun parseIsoDate(raw: String): LocalDate = LocalDate.parse(raw.trim(), ISO_DATE)
    }
}

interface DateProvider {
    fun today(): LocalDate
}

class SystemDateProvider : DateProvider {
    override fun today(): LocalDate = LocalDate.now()
}
