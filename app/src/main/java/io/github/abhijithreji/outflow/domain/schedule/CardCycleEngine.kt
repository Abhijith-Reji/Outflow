package io.github.abhijithreji.outflow.domain.schedule

import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.model.TemplateStatus
import java.time.LocalDate
import java.time.YearMonth

data class GeneratedCardCycle(
    val occurrenceKey: String,
    val statementMonth: MonthKey,
    val statementDate: LocalDate,
    val dueDate: LocalDate,
)

/**
 * Pure local-calendar cycle rules for Credit Cards (PRD §4):
 * - A cycle belongs to its statement month (`stmt_YYYY-MM`).
 * - Compare configured nominal due day and nominal statement day BEFORE clamping:
 *   if `dueDay > statementDay`, due date is in the same month; otherwise next month.
 * - Statement amount starts `null` (unknown) — no estimated card statements.
 */
object CardCycleEngine {

    fun statementDateFor(statementMonth: MonthKey, nominalStatementDay: Int): LocalDate =
        ScheduleEngine.clampDayToMonth(statementMonth.toYearMonth(), nominalStatementDay)

    fun dueDateFor(
        statementMonth: MonthKey,
        nominalStatementDay: Int,
        nominalDueDay: Int,
    ): LocalDate {
        require(nominalStatementDay in 1..31) { "Statement day must be 1..31: $nominalStatementDay" }
        require(nominalDueDay in 1..31) { "Due day must be 1..31: $nominalDueDay" }
        // Compare nominal configured days BEFORE clamping (PRD §4).
        val dueYm: YearMonth = if (nominalDueDay > nominalStatementDay) {
            statementMonth.toYearMonth()
        } else {
            statementMonth.toYearMonth().plusMonths(1)
        }
        return ScheduleEngine.clampDayToMonth(dueYm, nominalDueDay)
    }

    fun occurrenceKeyFor(statementMonth: MonthKey): String = "stmt_${statementMonth.value}"

    fun isValidActualDueDate(
        actualDueDate: LocalDate,
        statementDate: LocalDate,
    ): Boolean = actualDueDate >= statementDate

    fun generateMissingCycles(
        template: CommitmentTemplate,
        existing: List<ScheduledPayment>,
        throughMonth: MonthKey,
        maxSafetyCount: Int = 120,
    ): List<GeneratedCardCycle> {
        if (template.status != TemplateStatus.ACTIVE) return emptyList()
        if (template.type != CommitmentType.CREDIT_CARD) return emptyList()
        val startMonth = template.firstStatementMonth ?: MonthKey.fromDate(template.firstTrackedDate)
        val stmtDay = template.nominalStatementDay ?: template.firstTrackedDate.dayOfMonth
        val dueDay = template.nominalDueDay ?: stmtDay
        val existingKeys = existing.mapTo(HashSet()) { it.occurrenceKey }

        val out = mutableListOf<GeneratedCardCycle>()
        var cursor = startMonth
        var steps = 0
        while (cursor <= throughMonth && steps < maxSafetyCount) {
            val key = occurrenceKeyFor(cursor)
            if (key !in existingKeys) {
                out.add(
                    GeneratedCardCycle(
                        occurrenceKey = key,
                        statementMonth = cursor,
                        statementDate = statementDateFor(cursor, stmtDay),
                        dueDate = dueDateFor(cursor, stmtDay, dueDay),
                    ),
                )
            }
            cursor = cursor.next()
            steps++
        }
        return out
    }
}
