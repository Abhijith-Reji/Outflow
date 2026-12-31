package io.github.abhijithreji.outflow.domain.schedule

import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CardCycleEngineTest {

    @Test
    fun dec25StatementWithDueDay10FallsOnJan10NextMonth() {
        assertEquals(
            LocalDate.of(2027, 1, 10),
            CardCycleEngine.dueDateFor(MonthKey.parse("2026-12"), nominalStatementDay = 25, nominalDueDay = 10),
        )
    }

    @Test
    fun dueDayGreaterThanStatementDayStaysInSameMonthAndClampsAfterComparison() {
        assertEquals(
            LocalDate.of(2026, 12, 25),
            CardCycleEngine.dueDateFor(MonthKey.parse("2026-12"), nominalStatementDay = 5, nominalDueDay = 25),
        )
        // Compare nominal 30 > 29 BEFORE clamping => Feb 2026 clamps both to Feb 28!
        assertEquals(
            LocalDate.of(2026, 2, 28),
            CardCycleEngine.statementDateFor(MonthKey.parse("2026-02"), 29),
        )
        assertEquals(
            LocalDate.of(2026, 2, 28),
            CardCycleEngine.dueDateFor(MonthKey.parse("2026-02"), nominalStatementDay = 29, nominalDueDay = 30),
        )
    }

    @Test
    fun generatesCardCyclesIdempotentlyAndValidatesActualDueDate() {
        val card = CommitmentTemplate(
            id = 10L,
            type = CommitmentType.CREDIT_CARD,
            title = "Millennia Card",
            categoryId = 4L,
            firstTrackedDate = LocalDate.of(2026, 11, 5),
            firstStatementMonth = MonthKey.parse("2026-11"),
            scheduleAnchorDate = LocalDate.of(2026, 11, 5),
            nominalStatementDay = 5,
            nominalDueDay = 25,
        )
        val cycles = CardCycleEngine.generateMissingCycles(card, emptyList(), MonthKey.parse("2026-12"))
        assertEquals(listOf("stmt_2026-11", "stmt_2026-12"), cycles.map { it.occurrenceKey })
        assertTrue(CardCycleEngine.isValidActualDueDate(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 5)))
        assertFalse(CardCycleEngine.isValidActualDueDate(LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 5)))
    }
}
