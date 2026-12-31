package io.github.abhijithreji.outflow.core.money

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

/**
 * Signed Kotlin Long paise arithmetic, parsing, formatting, and exact ratio rules.
 * Never uses binary floating point for stored money or threshold comparisons.
 */
object Money {
    const val PAISE_PER_RUPEE: Long = 100L
    private val HUNDRED_BIG = BigInteger.valueOf(100L)
    private val EIGHTY_BIG = BigInteger.valueOf(80L)
    private val VALID_INTEGER_GROUPED = Regex("""^\d+(,\d+)*$""")
    private val VALID_INTEGER_PLAIN = Regex("""^\d+$""")

    fun checkedAdd(a: Long, b: Long): Long = Math.addExact(a, b)

    fun checkedSubtract(a: Long, b: Long): Long = Math.subtractExact(a, b)

    fun checkedMultiply(a: Long, b: Long): Long = Math.multiplyExact(a, b)

    fun safeSum(values: Iterable<Long>): Long {
        var total = 0L
        for (value in values) {
            total = checkedAdd(total, value)
        }
        return total
    }

    /**
     * Parses a user-entered INR amount string directly into non-negative `Long` paise.
     * Rejects blanks, negatives, >2 fractional digits, zero (unless [allowZero]), and overflow.
     */
    fun parseRupeesToPaise(raw: String, allowZero: Boolean = false): MoneyParseResult {
        val cleaned = raw.trim().removePrefix("₹").trim()
        if (cleaned.isEmpty()) return MoneyParseResult.Error(MoneyParseError.EMPTY)
        if (cleaned.startsWith("-") || cleaned.startsWith("−")) {
            return MoneyParseResult.Error(MoneyParseError.NEGATIVE)
        }
        if (cleaned.contains('e', ignoreCase = true)) {
            return MoneyParseResult.Error(MoneyParseError.INVALID_FORMAT)
        }

        val parts = cleaned.split('.')
        if (parts.size > 2) return MoneyParseResult.Error(MoneyParseError.INVALID_FORMAT)

        val wholePartRaw = parts[0]
        val fractionRaw = if (parts.size == 2) parts[1] else ""
        if (fractionRaw.length > 2) {
            return MoneyParseResult.Error(MoneyParseError.TOO_MANY_DECIMALS)
        }
        if (fractionRaw.isNotEmpty() && !VALID_INTEGER_PLAIN.matches(fractionRaw)) {
            return MoneyParseResult.Error(MoneyParseError.INVALID_FORMAT)
        }

        val wholeDigits = when {
            wholePartRaw.isEmpty() && fractionRaw.isNotEmpty() -> "0"
            VALID_INTEGER_GROUPED.matches(wholePartRaw) -> wholePartRaw.replace(",", "")
            else -> return MoneyParseResult.Error(MoneyParseError.INVALID_FORMAT)
        }

        val paise = try {
            val wholeRupees = wholeDigits.toLong()
            val wholePaise = checkedMultiply(wholeRupees, PAISE_PER_RUPEE)
            val fractionPaise = when (fractionRaw.length) {
                0 -> 0L
                1 -> fractionRaw.toLong() * 10L
                else -> fractionRaw.toLong()
            }
            checkedAdd(wholePaise, fractionPaise)
        } catch (_: NumberFormatException) {
            return MoneyParseResult.Error(MoneyParseError.OVERFLOW)
        } catch (_: ArithmeticException) {
            return MoneyParseResult.Error(MoneyParseError.OVERFLOW)
        }

        if (paise == 0L && !allowZero) {
            return MoneyParseResult.Error(MoneyParseError.MUST_BE_POSITIVE)
        }
        return MoneyParseResult.Success(paise)
    }

    /**
     * Formats signed paise using Indian digit grouping (`₹1,23,456` or `₹1,23,456.50`).
     * Whole rupees omit trailing `.00`; negative values place Unicode minus (`−`) before `₹`.
     */
    fun formatInr(paise: Long): String {
        val isNegative = paise < 0L
        val abs = BigInteger.valueOf(paise).abs()
        val (rupees, remPaise) = abs.divideAndRemainder(HUNDRED_BIG)
        val grouped = groupIndianDigits(rupees.toString())
        val fraction = if (remPaise.signum() == 0) {
            ""
        } else {
            "." + remPaise.toInt().toString().padStart(2, '0')
        }
        return if (isNegative) "−₹$grouped$fraction" else "₹$grouped$fraction"
    }

    /**
     * Formats a standard Ledger row amount without a `−` prefix per PRD §3 UX convention.
     */
    fun formatInrPlainPositive(paise: Long): String {
        require(paise >= 0L) { "Ledger standard row amount must be non-negative: $paise" }
        return formatInr(paise)
    }

    /**
     * Formats paise as an ungrouped string suitable for editable rupee input fields.
     */
    fun formatEditableRupees(paise: Long): String {
        require(paise >= 0L) { "Editable amount must be non-negative: $paise" }
        val rupees = paise / PAISE_PER_RUPEE
        val rem = paise % PAISE_PER_RUPEE
        return if (rem == 0L) rupees.toString() else "$rupees.${rem.toString().padStart(2, '0')}"
    }

    /**
     * Formats paise as ungrouped INR decimal with always two fractional digits (for CSV export).
     */
    fun formatCsvDecimal(paise: Long): String {
        val isNegative = paise < 0L
        val abs = BigInteger.valueOf(paise).abs()
        val (rupees, remPaise) = abs.divideAndRemainder(HUNDRED_BIG)
        val prefix = if (isNegative) "-" else ""
        return "$prefix$rupees.${remPaise.toInt().toString().padStart(2, '0')}"
    }

    /**
     * Evaluates category cap utilization using exact integer comparisons before rounding.
     * - Under 80%: [CapStatus.NORMAL]
     * - 80% through just under 100%: [CapStatus.WARNING]
     * - At or above 100%: [CapStatus.OVER_CAP]
     */
    fun evaluateCap(actualPaise: Long, capPaise: Long): CapUsage {
        require(actualPaise >= 0L) { "Actual amount must be non-negative: $actualPaise" }
        require(capPaise > 0L) { "Cap must be positive: $capPaise" }

        val actual = BigInteger.valueOf(actualPaise)
        val cap = BigInteger.valueOf(capPaise)
        val status = when {
            actual >= cap -> CapStatus.OVER_CAP
            actual.multiply(HUNDRED_BIG) >= cap.multiply(EIGHTY_BIG) -> CapStatus.WARNING
            else -> CapStatus.NORMAL
        }
        val roundedPercent = BigDecimal(actual)
            .multiply(BigDecimal(100))
            .divide(BigDecimal(cap), 0, RoundingMode.HALF_UP)
            .toInt()
        return CapUsage(
            actualPaise = actualPaise,
            capPaise = capPaise,
            status = status,
            percentWhole = roundedPercent,
            progressFraction = if (capPaise == 0L) 0f else (actualPaise.toDouble() / capPaise.toDouble()).toFloat().coerceIn(0f, 1f),
        )
    }

    /**
     * Computes exact rounded percentage of salary (half up), or `null` when salary is missing or zero.
     */
    fun percentOfSalary(amountPaise: Long, salaryPaise: Long?): Int? {
        if (salaryPaise == null || salaryPaise <= 0L) return null
        return BigDecimal.valueOf(amountPaise)
            .multiply(BigDecimal(100))
            .divide(BigDecimal.valueOf(salaryPaise), 0, RoundingMode.HALF_UP)
            .toInt()
    }

    private fun groupIndianDigits(digits: String): String {
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val prefix = digits.dropLast(3)
        val groupedPrefix = buildString {
            var remaining = prefix.length
            var index = 0
            while (remaining > 0) {
                val chunkLen = if (remaining % 2 == 1) 1 else 2
                if (isNotEmpty()) append(',')
                append(prefix.substring(index, index + chunkLen))
                index += chunkLen
                remaining -= chunkLen
            }
        }
        return "$groupedPrefix,$lastThree"
    }
}

sealed interface MoneyParseResult {
    data class Success(val paise: Long) : MoneyParseResult
    data class Error(val reason: MoneyParseError) : MoneyParseResult
}

enum class MoneyParseError {
    EMPTY,
    NEGATIVE,
    INVALID_FORMAT,
    TOO_MANY_DECIMALS,
    MUST_BE_POSITIVE,
    OVERFLOW,
}

enum class CapStatus {
    NORMAL,
    WARNING,
    OVER_CAP,
}

data class CapUsage(
    val actualPaise: Long,
    val capPaise: Long,
    val status: CapStatus,
    val percentWhole: Int,
    val progressFraction: Float,
) {
    val displayPercent: String get() = "$percentWhole%"
}
