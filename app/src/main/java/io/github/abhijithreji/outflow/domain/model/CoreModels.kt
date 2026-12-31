package io.github.abhijithreji.outflow.domain.model

import io.github.abhijithreji.outflow.core.time.MonthKey
import java.time.LocalDate

enum class CategoryType(val label: String) {
    EXPENSE("Expense"),
    COMMITMENT("Commitment"),
    SAVINGS("Savings"),
}

enum class EntryKind {
    STANDARD,
    SETTLEMENT,
}

enum class PaymentMethod(val label: String) {
    UPI("UPI"),
    CASH("Cash"),
    CREDIT_CARD("Credit Card"),
    DEBIT_CARD("Debit Card"),
    BANK_TRANSFER("Bank Transfer"),
}

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM,
}

enum class FontScaleOption(val scale: Float) {
    DEFAULT(1.0f),
    LARGE(1.15f),
    LARGEST(1.30f),
}

data class MonthlySalary(
    val monthKey: MonthKey,
    val amountPaise: Long,
    val updatedAtEpochMs: Long,
) {
    init {
        require(amountPaise >= 0L) { "Salary cannot be negative: $amountPaise" }
    }
}

data class Category(
    val id: Long,
    val name: String,
    val type: CategoryType,
    val malayalamLabel: String? = null,
    val iconKey: String,
    val colorHex: Long,
    val capPaise: Long? = null,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
) {
    init {
        require(name.isNotBlank()) { "Category name cannot be blank" }
        require(capPaise == null || capPaise > 0L) { "Category cap must be positive: $capPaise" }
    }

    fun displayName(showMalayalam: Boolean): String {
        val ml = malayalamLabel?.takeIf { it.isNotBlank() }
        return if (showMalayalam && ml != null) "$name ($ml)" else name
    }
}

data class ExpenseEntry(
    val id: Long,
    val amountPaise: Long,
    val title: String,
    val categoryId: Long,
    val kind: EntryKind = EntryKind.STANDARD,
    val paymentMethod: PaymentMethod,
    val date: LocalDate,
    val monthKey: MonthKey = MonthKey.fromDate(date),
    val note: String? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val openingCardTemplateId: Long? = null,
) {
    init {
        require(amountPaise > 0L) { "Ledger entry amount must be positive: $amountPaise" }
        require(title.isNotBlank()) { "Ledger entry title cannot be blank" }
        require(monthKey == MonthKey.fromDate(date)) {
            "Derived monthKey $monthKey does not match date $date"
        }
    }
}

data class PortableSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val fontScale: FontScaleOption = FontScaleOption.DEFAULT,
    val showMalayalamLabels: Boolean = false,
    val remindersEnabled: Boolean = false,
    val reminderLeadDays: Int = 2,
    val autoLockTimeoutKey: String = "ONE_MINUTE",
    val screenshotBlockingEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
)

/**
 * Exact 15 starter categories specified in PRD §3.
 */
object StarterCategories {
    data class SeedCategory(
        val name: String,
        val type: CategoryType,
        val malayalamLabel: String,
        val iconKey: String,
        val colorHex: Long,
    )

    val all: List<SeedCategory> = listOf(
        // EXPENSE (8)
        SeedCategory("Groceries", CategoryType.EXPENSE, "പലചരക്ക്", "shopping_basket", 0xFFF5BE62),
        SeedCategory("Food & Dining", CategoryType.EXPENSE, "ഭക്ഷണം", "restaurant", 0xFF81C995),
        SeedCategory("Fuel", CategoryType.EXPENSE, "ഇന്ധനം", "local_gas_station", 0xFF78909C),
        SeedCategory("Utilities", CategoryType.EXPENSE, "യൂട്ടിലിറ്റി ബില്ലുകൾ", "bolt", 0xFF90CAF9),
        SeedCategory("Shopping", CategoryType.EXPENSE, "ഷോപ്പിംഗ്", "shopping_bag", 0xFFF28B82),
        SeedCategory("Health", CategoryType.EXPENSE, "ആരോഗ്യം", "medical_services", 0xFF80CBC4),
        SeedCategory("Credit Card Fees", CategoryType.EXPENSE, "കാർഡ് ഫീസ്", "credit_card", 0xFFCE93D8),
        SeedCategory("Misc", CategoryType.EXPENSE, "മറ്റുള്ളവ", "category", 0xFFB0B5BD),
        // COMMITMENT (5)
        SeedCategory("Home Loan / EMI", CategoryType.COMMITMENT, "ഭവന വായ്പ", "home", 0xFF8AB4F8),
        SeedCategory("Personal Loan EMI", CategoryType.COMMITMENT, "വ്യക്തിഗത വായ്പ", "account_balance", 0xFF7986CB),
        SeedCategory("Gold Loan Interest", CategoryType.COMMITMENT, "സ്വർണ്ണ വായ്പ പലിശ", "savings", 0xFFFFD54F),
        SeedCategory("Credit Card", CategoryType.COMMITMENT, "ക്രെഡിറ്റ് കാർഡ്", "payment", 0xFF90A4AE),
        SeedCategory("Custom Bills", CategoryType.COMMITMENT, "മറ്റ് ബില്ലുകൾ", "receipt_long", 0xFFA1887F),
        // SAVINGS (2)
        SeedCategory("Recurring Deposit", CategoryType.SAVINGS, "റിക്കറിംഗ് ഡെപ്പോസിറ്റ്", "account_balance_wallet", 0xFF81C995),
        SeedCategory("Emergency Savings", CategoryType.SAVINGS, "അടിയന്തിര സമ്പാദ്യം", "shield", 0xFF4DB6AC),
    )
}
