package io.github.abhijithreji.outflow.core.time

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class MonthKeyTest {
    @Test
    fun parsesFormatsAndRollsAcrossYears() {
        val dec = MonthKey.parse("2026-12")
        assertEquals("2026-12", dec.value)
        assertEquals(MonthKey(2027, 1), dec.next())
        assertEquals(MonthKey(2025, 12), MonthKey(2026, 1).previous())
        assertEquals(dec, MonthKey.fromDate(LocalDate.of(2026, 12, 25)))
        assertEquals(LocalDate.of(2026, 12, 1), dec.startDate())
        assertEquals(LocalDate.of(2026, 12, 31), dec.endDate())
    }

    @Test
    fun endingWindowReturnsSixConsecutiveMonthsOldestFirst() {
        val window = MonthKey(2026, 12).endingWindow(6)
        assertEquals(
            listOf(
                MonthKey(2026, 7),
                MonthKey(2026, 8),
                MonthKey(2026, 9),
                MonthKey(2026, 10),
                MonthKey(2026, 11),
                MonthKey(2026, 12),
            ),
            window,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidMonth() {
        MonthKey.parse("2026-13")
    }
}
