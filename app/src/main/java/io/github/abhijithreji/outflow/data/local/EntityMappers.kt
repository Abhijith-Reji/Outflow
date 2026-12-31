package io.github.abhijithreji.outflow.data.local

import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.EntryKind
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.FontScaleOption
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import io.github.abhijithreji.outflow.domain.model.PortableSettings
import io.github.abhijithreji.outflow.domain.model.ThemeMode

fun MonthlySalaryEntity.toDomain(): MonthlySalary = MonthlySalary(
    monthKey = MonthKey.parse(monthKey),
    amountPaise = amountPaise,
    updatedAtEpochMs = updatedAtEpochMs,
)

fun MonthlySalary.toEntity(): MonthlySalaryEntity = MonthlySalaryEntity(
    monthKey = monthKey.value,
    amountPaise = amountPaise,
    updatedAtEpochMs = updatedAtEpochMs,
)

fun CategoryEntity.toDomain(): Category = Category(
    id = id,
    name = name,
    type = CategoryType.valueOf(type),
    malayalamLabel = malayalamLabel,
    iconKey = iconKey,
    colorHex = colorHex,
    capPaise = capPaise,
    sortOrder = sortOrder,
    isArchived = isArchived,
)

fun Category.toEntity(): CategoryEntity = CategoryEntity(
    id = id,
    name = name.trim(),
    type = type.name,
    malayalamLabel = malayalamLabel?.trim()?.takeIf { it.isNotEmpty() },
    iconKey = iconKey,
    colorHex = colorHex,
    capPaise = capPaise,
    sortOrder = sortOrder,
    isArchived = isArchived,
)

fun ExpenseEntity.toDomain(): ExpenseEntry {
    val parsedDate = MonthKey.parseIsoDate(dateIso)
    return ExpenseEntry(
        id = id,
        amountPaise = amountPaise,
        title = title,
        categoryId = categoryId,
        kind = EntryKind.valueOf(kind),
        paymentMethod = PaymentMethod.valueOf(paymentMethod),
        date = parsedDate,
        // Always derive monthKey from the local date per PRD §2.
        monthKey = MonthKey.fromDate(parsedDate),
        note = note,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        openingCardTemplateId = openingCardTemplateId,
    )
}

fun ExpenseEntry.toEntity(): ExpenseEntity = ExpenseEntity(
    id = id,
    amountPaise = amountPaise,
    title = title.trim(),
    categoryId = categoryId,
    kind = kind.name,
    paymentMethod = paymentMethod.name,
    dateIso = MonthKey.formatIsoDate(date),
    monthKey = MonthKey.fromDate(date).value,
    note = note?.trim()?.takeIf { it.isNotEmpty() },
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
    openingCardTemplateId = openingCardTemplateId,
)

fun PortableSettingsEntity.toDomain(): PortableSettings = PortableSettings(
    themeMode = runCatching { ThemeMode.valueOf(themeMode) }.getOrDefault(ThemeMode.DARK),
    fontScale = runCatching { FontScaleOption.valueOf(fontScale) }.getOrDefault(FontScaleOption.DEFAULT),
    showMalayalamLabels = showMalayalamLabels,
    remindersEnabled = remindersEnabled,
    reminderLeadDays = reminderLeadDays,
    autoLockTimeoutKey = autoLockTimeoutKey,
    screenshotBlockingEnabled = screenshotBlockingEnabled,
    onboardingCompleted = onboardingCompleted,
)

fun PortableSettings.toEntity(): PortableSettingsEntity = PortableSettingsEntity(
    id = PortableSettingsEntity.SINGLETON_ID,
    themeMode = themeMode.name,
    fontScale = fontScale.name,
    showMalayalamLabels = showMalayalamLabels,
    remindersEnabled = remindersEnabled,
    reminderLeadDays = reminderLeadDays,
    autoLockTimeoutKey = autoLockTimeoutKey,
    screenshotBlockingEnabled = screenshotBlockingEnabled,
    onboardingCompleted = onboardingCompleted,
)
