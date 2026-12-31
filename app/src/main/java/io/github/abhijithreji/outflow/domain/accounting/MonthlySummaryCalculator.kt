package io.github.abhijithreji.outflow.domain.accounting

import io.github.abhijithreji.outflow.core.money.CapUsage
import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.EntryKind
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import java.time.LocalDate

data class CategoryCapSummary(
    val category: Category,
    val usage: CapUsage,
)

data class MonthlySummary(
    val monthKey: MonthKey,
    val salaryPaise: Long?,
    val spentPaise: Long,
    val savedPaise: Long,
    val stillDuePaise: Long,
    val safeToSpendPaise: Long?,
    val settlementTotalPaise: Long,
    val cardDueKnownPaise: Long,
    val cardUnknownCount: Int,
    val earlierOverduePaise: Long,
    val categoryTotalsPaise: Map<Long, Long>,
    val capSummaries: List<CategoryCapSummary>,
) {
    val isSalaryMissing: Boolean get() = salaryPaise == null
    val isNegativeBudget: Boolean get() = safeToSpendPaise != null && safeToSpendPaise < 0L
}

data class DailyLedgerGroup(
    val date: LocalDate,
    val spentPaise: Long,
    val savedPaise: Long,
    val entries: List<ExpenseEntry>,
)

data class LedgerFilter(
    val query: String = "",
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val categoryIds: Set<Long> = emptySet(),
    val categoryTypes: Set<CategoryType> = emptySet(),
    val paymentMethods: Set<PaymentMethod> = emptySet(),
    val includeSettlements: Boolean = true,
) {
    val hasActiveFilters: Boolean
        get() = query.isNotBlank() ||
            startDate != null ||
            endDate != null ||
            categoryIds.isNotEmpty() ||
            categoryTypes.isNotEmpty() ||
            paymentMethods.isNotEmpty() ||
            !includeSettlements
}

/**
 * Single monthly accounting calculator reused across Home, Reports, and exports (PRD §2).
 */
object MonthlySummaryCalculator {

    /**
     * Resolves [targetMonth] salary: exact saved value if present, else closest earlier saved
     * value, else `null` (kept distinct from explicit `0L`).
     */
    fun resolveSalaryPaise(targetMonth: MonthKey, salaries: List<MonthlySalary>): Long? {
        salaries.firstOrNull { it.monthKey == targetMonth }?.let { return it.amountPaise }
        return salaries
            .filter { it.monthKey < targetMonth }
            .maxByOrNull { it.monthKey }
            ?.amountPaise
    }

    fun calculate(
        month: MonthKey,
        salaryPaise: Long?,
        entries: List<ExpenseEntry>,
        categoriesById: Map<Long, Category>,
        stillDuePaise: Long = 0L,
        cardDueKnownPaise: Long = 0L,
        cardUnknownCount: Int = 0,
        earlierOverduePaise: Long = 0L,
    ): MonthlySummary {
        var spentPaise = 0L
        var savedPaise = 0L
        var settlementTotalPaise = 0L
        val categoryTotals = mutableMapOf<Long, Long>()

        for (entry in entries) {
            if (MonthKey.fromDate(entry.date) != month) continue
            if (entry.kind == EntryKind.SETTLEMENT) {
                settlementTotalPaise = Money.checkedAdd(settlementTotalPaise, entry.amountPaise)
                continue
            }
            val category = categoriesById[entry.categoryId] ?: continue
            val prevCatTotal = categoryTotals[category.id] ?: 0L
            categoryTotals[category.id] = Money.checkedAdd(prevCatTotal, entry.amountPaise)
            when (category.type) {
                CategoryType.EXPENSE, CategoryType.COMMITMENT -> {
                    spentPaise = Money.checkedAdd(spentPaise, entry.amountPaise)
                }
                CategoryType.SAVINGS -> {
                    savedPaise = Money.checkedAdd(savedPaise, entry.amountPaise)
                }
            }
        }

        val safeToSpendPaise = salaryPaise?.let { salary ->
            val outflows = Money.checkedAdd(Money.checkedAdd(spentPaise, savedPaise), stillDuePaise)
            Money.checkedSubtract(salary, outflows)
        }

        val capSummaries = categoriesById.values
            .filter { it.capPaise != null && (!it.isArchived || (categoryTotals[it.id] ?: 0L) > 0L) }
            .sortedWith(compareBy<Category> { it.sortOrder }.thenBy { it.name })
            .map { category ->
                CategoryCapSummary(
                    category = category,
                    usage = Money.evaluateCap(
                        actualPaise = categoryTotals[category.id] ?: 0L,
                        capPaise = category.capPaise!!,
                    ),
                )
            }

        return MonthlySummary(
            monthKey = month,
            salaryPaise = salaryPaise,
            spentPaise = spentPaise,
            savedPaise = savedPaise,
            stillDuePaise = stillDuePaise,
            safeToSpendPaise = safeToSpendPaise,
            settlementTotalPaise = settlementTotalPaise,
            cardDueKnownPaise = cardDueKnownPaise,
            cardUnknownCount = cardUnknownCount,
            earlierOverduePaise = earlierOverduePaise,
            categoryTotalsPaise = categoryTotals,
            capSummaries = capSummaries,
        )
    }

    fun filterEntries(
        month: MonthKey,
        entries: List<ExpenseEntry>,
        categoriesById: Map<Long, Category>,
        filter: LedgerFilter,
    ): List<ExpenseEntry> {
        val needle = filter.query.trim().lowercase()
        val monthStart = month.startDate()
        val monthEnd = month.endDate()
        val effStart = filter.startDate?.coerceIn(monthStart, monthEnd) ?: monthStart
        val effEnd = filter.endDate?.coerceIn(monthStart, monthEnd) ?: monthEnd

        return entries.filter { entry ->
            if (MonthKey.fromDate(entry.date) != month) return@filter false
            if (!filter.includeSettlements && entry.kind == EntryKind.SETTLEMENT) return@filter false
            if (entry.date < effStart || entry.date > effEnd) return@filter false
            if (filter.categoryIds.isNotEmpty() && entry.categoryId !in filter.categoryIds) return@filter false
            if (filter.paymentMethods.isNotEmpty() && entry.paymentMethod !in filter.paymentMethods) return@filter false
            if (filter.categoryTypes.isNotEmpty()) {
                val type = categoriesById[entry.categoryId]?.type ?: return@filter false
                if (type !in filter.categoryTypes) return@filter false
            }
            if (needle.isNotEmpty()) {
                val inTitle = entry.title.lowercase().contains(needle)
                val inNote = entry.note?.lowercase()?.contains(needle) == true
                if (!inTitle && !inNote) return@filter false
            }
            true
        }
    }

    /**
     * Groups entries by transaction date newest first with stable ordering within a day.
     * Daily Spent and Saved include only displayed `STANDARD` entries.
     */
    fun groupByDateNewestFirst(
        entries: List<ExpenseEntry>,
        categoriesById: Map<Long, Category>,
    ): List<DailyLedgerGroup> {
        return entries
            .groupBy { it.date }
            .toSortedMap(compareByDescending { it })
            .map { (date, dayEntries) ->
                var spent = 0L
                var saved = 0L
                for (entry in dayEntries) {
                    if (entry.kind == EntryKind.SETTLEMENT) continue
                    when (categoriesById[entry.categoryId]?.type) {
                        CategoryType.EXPENSE, CategoryType.COMMITMENT ->
                            spent = Money.checkedAdd(spent, entry.amountPaise)
                        CategoryType.SAVINGS ->
                            saved = Money.checkedAdd(saved, entry.amountPaise)
                        null -> Unit
                    }
                }
                DailyLedgerGroup(
                    date = date,
                    spentPaise = spent,
                    savedPaise = saved,
                    entries = dayEntries.sortedWith(
                        compareByDescending<ExpenseEntry> { it.createdAtEpochMs }.thenByDescending { it.id },
                    ),
                )
            }
    }
}
