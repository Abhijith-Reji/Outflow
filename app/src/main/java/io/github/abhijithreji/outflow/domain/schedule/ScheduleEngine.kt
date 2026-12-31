package io.github.abhijithreji.outflow.domain.schedule

import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.RecurrenceCadence
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.model.TemplateStatus
import java.time.LocalDate
import java.time.YearMonth

data class GeneratedOccurrence(
    val occurrenceKey: String,
    val installmentNumber: Int?,
    val dueDate: LocalDate,
    val amountPaise: Long,
)

data class TermsEditPreview(
    val firstAffectedDueDate: LocalDate?,
    val replacedPendingIds: List<Long>,
    val preservedOccurrencesCount: Int,
    val newAnchorDate: LocalDate?,
    val previewDates: List<LocalDate>,
)

/**
 * Pure local-calendar scheduling rules for Phase 3A/3B templates (PRD §4).
 * Always derives dates from the schedule anchor so month-end clamping never drifts
 * (e.g. dueDay=31 resolves to Feb 28 2026, Feb 29 2028, and back to Mar 31 in both years).
 */
object ScheduleEngine {

    fun clampDayToMonth(yearMonth: YearMonth, nominalDay: Int): LocalDate {
        require(nominalDay in 1..31) { "Nominal day must be 1..31: $nominalDay" }
        return yearMonth.atDay(nominalDay.coerceAtMost(yearMonth.lengthOfMonth()))
    }

    /**
     * Computes the exact date [stepIndex] periods after [anchorDate] for the given [cadence].
     */
    fun dateAtStep(
        anchorDate: LocalDate,
        cadence: RecurrenceCadence,
        nominalDueDay: Int?,
        intervalDays: Int?,
        stepIndex: Int,
    ): LocalDate {
        require(stepIndex >= 0) { "Step index must be non-negative: $stepIndex" }
        return if (cadence == RecurrenceCadence.CUSTOM_DAYS) {
            val interval = requireNotNull(intervalDays) { "intervalDays required for CUSTOM_DAYS" }
            require(interval > 0) { "intervalDays must be positive: $interval" }
            anchorDate.plusDays(interval.toLong() * stepIndex.toLong())
        } else {
            val monthsStep = requireNotNull(cadence.monthsStep)
            val anchorYm = YearMonth.from(anchorDate)
            val targetYm = anchorYm.plusMonths(monthsStep * stepIndex.toLong())
            val day = nominalDueDay ?: anchorDate.dayOfMonth
            clampDayToMonth(targetYm, day)
        }
    }

    fun isValidInitialFirstDue(
        firstDue: LocalDate,
        cadence: RecurrenceCadence,
        nominalDueDay: Int?,
    ): Boolean {
        if (cadence == RecurrenceCadence.CUSTOM_DAYS) return true
        val day = nominalDueDay ?: return true
        return firstDue == clampDayToMonth(YearMonth.from(firstDue), day)
    }

    /**
     * Generates missing occurrences idempotently through [throughDate], plus the first
     * upcoming occurrence after [throughDate] when [includeNextUpcoming] is true so active
     * commitments stay visible between cycles (PRD §4).
     */
    fun generateOccurrences(
        template: CommitmentTemplate,
        existing: List<ScheduledPayment>,
        throughDate: LocalDate,
        includeNextUpcoming: Boolean = true,
        maxSafetyCount: Int = 600,
    ): List<GeneratedOccurrence> {
        if (template.status != TemplateStatus.ACTIVE) return emptyList()
        if (template.type == CommitmentType.CREDIT_CARD) return emptyList()
        if (template.amountPaise <= 0L) return emptyList()

        val existingKeys = existing.mapTo(HashSet()) { it.occurrenceKey }
        val existingDates = existing.mapTo(HashSet()) { it.dueDate }
        val boundary = template.generationBoundaryDate
        val results = mutableListOf<GeneratedOccurrence>()

        val startOrdinal = if (template.isFinite) template.priorPaidCount + 1 else 1
        val maxOrdinal = if (template.isFinite) template.tenureMonths ?: 0 else Int.MAX_VALUE
        if (template.isFinite && startOrdinal > maxOrdinal) return emptyList()

        // Track how many installments exist at or before the anchor step so finite edits preserve ordinals.
        val anchorOrdinalOffset = if (template.isFinite) {
            existing
                .filter { boundary != null && it.dueDate < boundary && it.installmentNumber != null }
                .maxOfOrNull { it.installmentNumber!! }
                ?.let { (it + 1) - startOrdinal }
                ?.coerceAtLeast(0)
                ?: 0
        } else {
            0
        }

        var step = 0
        var upcomingAddedAfterThrough = false
        while (step < maxSafetyCount) {
            val dueDate = dateAtStep(
                anchorDate = template.scheduleAnchorDate,
                cadence = template.cadence,
                nominalDueDay = template.nominalDueDay,
                intervalDays = template.intervalDays,
                stepIndex = step,
            )

            if (template.maturityDate != null && dueDate > template.maturityDate) break

            val ordinal = if (template.isFinite) startOrdinal + anchorOrdinalOffset + step else null
            if (template.isFinite && ordinal != null && ordinal > maxOrdinal) break

            val key = if (template.isFinite && ordinal != null) {
                "inst_$ordinal"
            } else {
                "sched_${MonthKey.formatIsoDate(dueDate)}"
            }

            val respectsBoundary = boundary == null || dueDate >= boundary
            val alreadyExists = key in existingKeys || (!template.isFinite && dueDate in existingDates)

            if (dueDate > throughDate) {
                if (respectsBoundary && !alreadyExists && includeNextUpcoming && !upcomingAddedAfterThrough) {
                    results.add(
                        GeneratedOccurrence(
                            occurrenceKey = key,
                            installmentNumber = ordinal,
                            dueDate = dueDate,
                            amountPaise = template.amountPaise,
                        ),
                    )
                    upcomingAddedAfterThrough = true
                }
                if (includeNextUpcoming && (upcomingAddedAfterThrough || respectsBoundary)) break
                if (!includeNextUpcoming) break
            } else if (respectsBoundary && !alreadyExists) {
                results.add(
                    GeneratedOccurrence(
                        occurrenceKey = key,
                        installmentNumber = ordinal,
                        dueDate = dueDate,
                        amountPaise = template.amountPaise,
                    ),
                )
            }
            step++
        }
        return results
    }

    /**
     * Previews a terms edit (amount, cadence, or due day): keeps past dues and any PAID,
     * CANCELLED, or manually overridden occurrences intact, and replaces subsequent untouched
     * pending occurrences from the first affected due onward (PRD §4).
     */
    fun previewTermsEdit(
        current: CommitmentTemplate,
        existing: List<ScheduledPayment>,
        newAmountPaise: Long,
        newCadence: RecurrenceCadence,
        newNominalDueDay: Int?,
        newIntervalDays: Int?,
        today: LocalDate,
        previewCount: Int = 4,
    ): TermsEditPreview {
        val sorted = existing.sortedBy { it.dueDate }
        val replaceable = sorted.filter { payment ->
            payment.status == PaymentStatus.PENDING &&
                !payment.isOverridden &&
                payment.expenseId == null &&
                payment.dueDate >= today
        }
        val preservedCount = sorted.size - replaceable.size
        val firstAffected = replaceable.firstOrNull()?.dueDate
        val anchorYm = YearMonth.from(firstAffected ?: today)
        val newAnchor = if (newCadence == RecurrenceCadence.CUSTOM_DAYS) {
            firstAffected ?: today
        } else {
            val day = newNominalDueDay ?: current.nominalDueDay ?: (firstAffected ?: today).dayOfMonth
            clampDayToMonth(anchorYm, day)
        }

        val maxPreview = if (current.isFinite && current.tenureMonths != null) {
            val highestPreservedInst = sorted
                .filter { it !in replaceable && it.installmentNumber != null }
                .maxOfOrNull { it.installmentNumber!! }
                ?: current.priorPaidCount
            (current.tenureMonths - highestPreservedInst).coerceIn(0, previewCount)
        } else {
            previewCount
        }

        val previewDates = (0 until maxPreview).map { idx ->
            dateAtStep(
                anchorDate = newAnchor,
                cadence = newCadence,
                nominalDueDay = newNominalDueDay,
                intervalDays = newIntervalDays,
                stepIndex = idx,
            )
        }

        return TermsEditPreview(
            firstAffectedDueDate = firstAffected ?: newAnchor,
            replacedPendingIds = replaceable.map { it.id },
            preservedOccurrencesCount = preservedCount,
            newAnchorDate = newAnchor,
            previewDates = previewDates,
        )
    }
}
