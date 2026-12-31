package io.github.abhijithreji.outflow.data.export

import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.accounting.MonthlySummary
import io.github.abhijithreji.outflow.domain.accounting.MonthlySummaryCalculator
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.EntryKind
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.schedule.GoldLoanEngine
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

data class ExportLedgerRow(
    val date: LocalDate,
    val title: String,
    val categoryName: String,
    val categoryType: String,
    val entryKind: String,
    val paymentMethod: String,
    val amountPaise: Long,
    val note: String,
)

data class ExportCommitmentRow(
    val commitmentTitle: String,
    val commitmentType: String,
    val status: String,
    val dueDate: LocalDate,
    val paidDate: LocalDate?,
    val amountPaise: Long?,
    val progressLabel: String,
    val principalPaise: Long?,
    val interestPaise: Long?,
    val notesLabel: String,
)

data class MonthComparisonPoint(
    val monthKey: MonthKey,
    val salaryPaise: Long?,
    val spentPaise: Long,
    val savedPaise: Long,
    val stillDuePaise: Long,
)

data class ReportExportSnapshot(
    val month: MonthKey,
    val summary: MonthlySummary,
    val categoriesById: Map<Long, Category>,
    val ledgerRows: List<ExportLedgerRow>,
    val commitmentRows: List<ExportCommitmentRow>,
    val showMalayalamLabels: Boolean,
)

/**
 * Pure JVM builder ensuring Home, Reports, Excel, and CSV share the exact same
 * monthly calculation and consistent snapshot semantics (PRD §2 & §5).
 */
object ReportSnapshotBuilder {

    fun formatPlainDecimalInr(paise: Long): String =
        BigDecimal.valueOf(paise)
            .movePointLeft(2)
            .setScale(2, RoundingMode.UNNECESSARY)
            .toPlainString()

    fun buildExportSnapshot(
        month: MonthKey,
        salaries: List<MonthlySalary>,
        categories: List<Category>,
        monthEntries: List<ExpenseEntry>,
        templates: List<CommitmentTemplate>,
        allPayments: List<ScheduledPayment>,
        showMalayalamLabels: Boolean,
    ): ReportExportSnapshot {
        val categoriesById = categories.associateBy { it.id }
        val templatesById = templates.associateBy { it.id }
        val monthStart = month.startDate()

        val paymentsByTemplate = allPayments.groupBy { it.templateId }
        val pendingNonCard = buildList {
            for (t in templates) {
                if (t.type == CommitmentType.CREDIT_CARD) continue
                val tPayments = paymentsByTemplate[t.id].orEmpty()
                if (t.type == CommitmentType.GOLD_LOAN) {
                    for (s in GoldLoanEngine.summarizeInterestDues(tPayments)) {
                        if (s.effectiveStatus == PaymentStatus.PENDING) {
                            add(t to s.scheduledDue.copy(amountPaise = s.remainingInterestPaise))
                        }
                    }
                } else {
                    for (p in tPayments) {
                        if (p.status == PaymentStatus.PENDING) add(t to p)
                    }
                }
            }
        }
        val stillDuePaise = pendingNonCard
            .filter { MonthKey.fromDate(it.second.dueDate) == month }
            .sumOf { it.second.amountPaise ?: 0L }
        val earlierOverduePaise = pendingNonCard
            .filter { it.second.dueDate < monthStart }
            .sumOf { it.second.amountPaise ?: 0L }

        val pendingCardInMonth = allPayments.filter { p ->
            val t = templatesById[p.templateId]
            t != null && t.type == CommitmentType.CREDIT_CARD &&
                p.status == PaymentStatus.PENDING &&
                MonthKey.fromDate(p.dueDate) == month
        }
        val cardDueKnownPaise = pendingCardInMonth.sumOf { it.amountPaise ?: 0L }
        val cardUnknownCount = pendingCardInMonth.count { it.amountPaise == null }

        val salaryPaise = MonthlySummaryCalculator.resolveSalaryPaise(month, salaries)
        val summary = MonthlySummaryCalculator.calculate(
            month = month,
            salaryPaise = salaryPaise,
            entries = monthEntries,
            categoriesById = categoriesById,
            stillDuePaise = stillDuePaise,
            cardDueKnownPaise = cardDueKnownPaise,
            cardUnknownCount = cardUnknownCount,
            earlierOverduePaise = earlierOverduePaise,
        )

        val ledgerRows = monthEntries
            .filter { MonthKey.fromDate(it.date) == month }
            .sortedWith(compareBy<ExpenseEntry> { it.date }.thenBy { it.createdAtEpochMs }.thenBy { it.id })
            .map { entry ->
                val cat = categoriesById[entry.categoryId]
                ExportLedgerRow(
                    date = entry.date,
                    title = entry.title,
                    categoryName = cat?.displayName(showMalayalamLabels) ?: "Unknown",
                    categoryType = cat?.type?.label ?: "",
                    entryKind = entry.kind.name,
                    paymentMethod = entry.paymentMethod.label,
                    amountPaise = entry.amountPaise,
                    note = entry.note.orEmpty(),
                )
            }

        val commitmentRows = allPayments
            .filter { p ->
                MonthKey.fromDate(p.dueDate) == month ||
                    (p.paidDate != null && MonthKey.fromDate(p.paidDate) == month)
            }
            .sortedWith(compareBy<ScheduledPayment> { it.dueDate }.thenBy { it.id })
            .mapNotNull { p ->
                val tmpl = templatesById[p.templateId] ?: return@mapNotNull null
                val progress = when {
                    tmpl.tenureMonths != null && p.installmentNumber != null ->
                        "${p.installmentNumber}/${tmpl.tenureMonths}"
                    tmpl.type == CommitmentType.CREDIT_CARD && p.cardStatementMonth != null ->
                        p.cardStatementMonth.displayLabel()
                    else -> ""
                }
                val labels = buildList {
                    if (GoldLoanEngine.isPartPayment(p)) add("Part-payment")
                    if (tmpl.type == CommitmentType.CREDIT_CARD && p.status == PaymentStatus.PAID) {
                        add(if (p.amountPaise == 0L) "Zero balance" else "Settlement")
                    }
                    if (p.isEstimated) add("Estimated")
                    if (p.isOverridden) add("Overridden")
                }.joinToString(", ")

                ExportCommitmentRow(
                    commitmentTitle = tmpl.title,
                    commitmentType = tmpl.type.label,
                    status = p.status.name,
                    dueDate = p.dueDate,
                    paidDate = p.paidDate,
                    amountPaise = p.amountPaise,
                    progressLabel = progress,
                    principalPaise = p.principalPaise,
                    interestPaise = p.interestPaise,
                    notesLabel = labels,
                )
            }

        return ReportExportSnapshot(
            month = month,
            summary = summary,
            categoriesById = categoriesById,
            ledgerRows = ledgerRows,
            commitmentRows = commitmentRows,
            showMalayalamLabels = showMalayalamLabels,
        )
    }

    /**
     * Builds the 6-month comparison ending at [selectedMonth], resolving missing salaries
     * by lookup only (never writes DB rows per PRD §2 & §5).
     */
    fun buildSixMonthComparison(
        selectedMonth: MonthKey,
        salaries: List<MonthlySalary>,
        categories: List<Category>,
        allEntries: List<ExpenseEntry>,
        templates: List<CommitmentTemplate>,
        allPayments: List<ScheduledPayment>,
    ): List<MonthComparisonPoint> {
        val categoriesById = categories.associateBy { it.id }
        val paymentsByTemplate = allPayments.groupBy { it.templateId }
        val pendingNonCard = buildList {
            for (t in templates) {
                if (t.type == CommitmentType.CREDIT_CARD) continue
                val tPayments = paymentsByTemplate[t.id].orEmpty()
                if (t.type == CommitmentType.GOLD_LOAN) {
                    for (s in GoldLoanEngine.summarizeInterestDues(tPayments)) {
                        if (s.effectiveStatus == PaymentStatus.PENDING) {
                            add(s.scheduledDue.copy(amountPaise = s.remainingInterestPaise))
                        }
                    }
                } else {
                    for (p in tPayments) {
                        if (p.status == PaymentStatus.PENDING) add(p)
                    }
                }
            }
        }

        val months = selectedMonth.endingWindow(6)
        return months.map { m ->
            val salary = MonthlySummaryCalculator.resolveSalaryPaise(m, salaries)
            val entries = allEntries.filter { MonthKey.fromDate(it.date) == m }
            val stillDue = pendingNonCard
                .filter { MonthKey.fromDate(it.dueDate) == m }
                .sumOf { it.amountPaise ?: 0L }
            val summary = MonthlySummaryCalculator.calculate(
                month = m,
                salaryPaise = salary,
                entries = entries,
                categoriesById = categoriesById,
                stillDuePaise = stillDue,
            )
            MonthComparisonPoint(
                monthKey = m,
                salaryPaise = salary,
                spentPaise = summary.spentPaise,
                savedPaise = summary.savedPaise,
                stillDuePaise = summary.stillDuePaise,
            )
        }
    }

    /**
     * Standard spending categories (`EXPENSE` + `COMMITMENT`) only for the Spending Donut.
     */
    fun spendingBreakdownByCategory(
        summary: MonthlySummary,
        categoriesById: Map<Long, Category>,
    ): List<Pair<Category, Long>> = summary.categoryTotalsPaise.entries
        .mapNotNull { (catId, paise) ->
            val cat = categoriesById[catId] ?: return@mapNotNull null
            if (paise <= 0L || cat.type == CategoryType.SAVINGS) null else cat to paise
        }
        .sortedByDescending { it.second }
}
