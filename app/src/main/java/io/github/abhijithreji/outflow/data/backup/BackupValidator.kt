package io.github.abhijithreji.outflow.data.backup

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
import java.time.Instant

/**
 * Validates versioned backup payloads (bounds, enums, money, dates, and relational links)
 * before a restore preview is shown or any database write occurs (PRD §6 & §8).
 */
object BackupValidator {

    fun validatePayload(
        payload: BackupPayloadDto,
        format: BackupFormat,
    ): BackupDecodeResult {
        if (payload.format != BackupConstants.PLAIN_FORMAT_ID) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.INVALID_FORMAT,
                "This file is not a recognized Outflow backup.",
            )
        }
        if (payload.formatVersion != BackupConstants.CURRENT_FORMAT_VERSION) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.UNSUPPORTED_VERSION,
                "Unsupported backup format version (${payload.formatVersion}). Update Outflow to restore it.",
            )
        }
        if (payload.dataSchemaVersion != BackupConstants.CURRENT_DATA_SCHEMA_VERSION) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.UNSUPPORTED_VERSION,
                "Unsupported backup data schema version (${payload.dataSchemaVersion}). Update Outflow to restore it.",
            )
        }
        if (payload.appVersion.isBlank()) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.INVALID_DATA,
                "Backup app version metadata is missing.",
            )
        }
        if (runCatching { Instant.parse(payload.exportedAtUtc) }.isFailure) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.INVALID_DATA,
                "Backup timestamp is invalid.",
            )
        }

        val records = payload.records
        if (records.monthlySalaries.size > BackupConstants.MAX_SALARIES ||
            records.categories.size > BackupConstants.MAX_CATEGORIES ||
            records.expenses.size > BackupConstants.MAX_EXPENSES
        ) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.PAYLOAD_TOO_LARGE,
                "Backup record counts exceed supported limits.",
            )
        }

        // Validate monthly salaries
        val seenMonths = HashSet<String>(records.monthlySalaries.size)
        val salaries = ArrayList<MonthlySalary>(records.monthlySalaries.size)
        for (dto in records.monthlySalaries) {
            val monthKey = runCatching { MonthKey.parse(dto.monthKey) }.getOrNull()
                ?: return failInvalidData("Invalid salary month key: '${dto.monthKey}'.")
            if (!seenMonths.add(monthKey.value)) {
                return failInvalidData("Duplicate salary entry for month ${monthKey.value}.")
            }
            if (dto.amountPaise < 0L) {
                return failInvalidData("Salary cannot be negative for ${monthKey.value}.")
            }
            if (dto.updatedAtEpochMs < 0L) {
                return failInvalidData("Invalid salary timestamp for ${monthKey.value}.")
            }
            salaries.add(MonthlySalary(monthKey, dto.amountPaise, dto.updatedAtEpochMs))
        }

        // Validate categories
        val categoryIds = HashSet<Long>(records.categories.size)
        val categories = ArrayList<Category>(records.categories.size)
        for (dto in records.categories) {
            if (dto.id <= 0L) {
                return failInvalidData("Category ID must be positive.")
            }
            if (!categoryIds.add(dto.id)) {
                return failInvalidData("Duplicate category ID ${dto.id}.")
            }
            val trimmedName = dto.name.trim()
            if (trimmedName.isEmpty()) {
                return failInvalidData("Category ${dto.id} has a blank name.")
            }
            val type = enumOrNull<CategoryType>(dto.type)
                ?: return failInvalidData("Invalid category type '${dto.type}' on category ${dto.id}.")
            if (dto.iconKey.isBlank()) {
                return failInvalidData("Category ${dto.id} is missing an icon key.")
            }
            if (dto.capPaise != null && dto.capPaise <= 0L) {
                return failInvalidData("Category cap must be positive on category ${dto.id}.")
            }
            categories.add(
                Category(
                    id = dto.id,
                    name = trimmedName,
                    type = type,
                    malayalamLabel = dto.malayalamLabel?.trim()?.takeIf { it.isNotEmpty() },
                    iconKey = dto.iconKey,
                    colorHex = dto.colorHex,
                    capPaise = dto.capPaise,
                    sortOrder = dto.sortOrder,
                    isArchived = dto.isArchived,
                ),
            )
        }

        // Validate ledger entries & FK references
        val expenseIds = HashSet<Long>(records.expenses.size)
        val expenses = ArrayList<ExpenseEntry>(records.expenses.size)
        for (dto in records.expenses) {
            if (dto.id <= 0L) {
                return failInvalidData("Ledger entry ID must be positive.")
            }
            if (!expenseIds.add(dto.id)) {
                return failInvalidData("Duplicate ledger entry ID ${dto.id}.")
            }
            if (dto.amountPaise <= 0L) {
                return failInvalidData("Ledger entry ${dto.id} amount must be positive.")
            }
            val trimmedTitle = dto.title.trim()
            if (trimmedTitle.isEmpty()) {
                return failInvalidData("Ledger entry ${dto.id} has a blank title.")
            }
            if (dto.categoryId !in categoryIds) {
                return BackupDecodeResult.Failure(
                    BackupErrorCode.INVALID_LINK,
                    "Ledger entry ${dto.id} references missing category ${dto.categoryId}.",
                )
            }
            if (dto.openingCardTemplateId != null) {
                return BackupDecodeResult.Failure(
                    BackupErrorCode.INVALID_LINK,
                    "Ledger entry ${dto.id} references a card template not present in schema v1.",
                )
            }
            val kind = enumOrNull<EntryKind>(dto.kind)
                ?: return failInvalidData("Invalid entry kind '${dto.kind}' on entry ${dto.id}.")
            val method = enumOrNull<PaymentMethod>(dto.paymentMethod)
                ?: return failInvalidData("Invalid payment method '${dto.paymentMethod}' on entry ${dto.id}.")
            val date = runCatching { MonthKey.parseIsoDate(dto.dateIso) }.getOrNull()
                ?: return failInvalidData("Invalid entry date '${dto.dateIso}' on entry ${dto.id}.")
            val derivedMonth = MonthKey.fromDate(date)
            if (dto.monthKey != derivedMonth.value) {
                return failInvalidData(
                    "Entry ${dto.id} month key '${dto.monthKey}' does not match date '${dto.dateIso}'.",
                )
            }
            if (dto.createdAtEpochMs < 0L || dto.updatedAtEpochMs < 0L) {
                return failInvalidData("Invalid timestamps on ledger entry ${dto.id}.")
            }
            expenses.add(
                ExpenseEntry(
                    id = dto.id,
                    amountPaise = dto.amountPaise,
                    title = trimmedTitle,
                    categoryId = dto.categoryId,
                    kind = kind,
                    paymentMethod = method,
                    date = date,
                    monthKey = derivedMonth,
                    note = dto.note?.trim()?.takeIf { it.isNotEmpty() },
                    createdAtEpochMs = dto.createdAtEpochMs,
                    updatedAtEpochMs = dto.updatedAtEpochMs,
                    openingCardTemplateId = null,
                ),
            )
        }

        // Validate portable settings
        val sDto = records.portableSettings
        val themeMode = enumOrNull<ThemeMode>(sDto.themeMode)
            ?: return failInvalidData("Invalid theme mode '${sDto.themeMode}'.")
        val fontScale = enumOrNull<FontScaleOption>(sDto.fontScale)
            ?: return failInvalidData("Invalid font scale '${sDto.fontScale}'.")
        if (sDto.reminderLeadDays !in 0..30) {
            return failInvalidData("Invalid reminder lead days: ${sDto.reminderLeadDays}.")
        }
        if (sDto.autoLockTimeoutKey.isBlank()) {
            return failInvalidData("Auto-lock timeout setting is blank.")
        }
        val settings = PortableSettings(
            themeMode = themeMode,
            fontScale = fontScale,
            showMalayalamLabels = sDto.showMalayalamLabels,
            remindersEnabled = sDto.remindersEnabled,
            reminderLeadDays = sDto.reminderLeadDays,
            autoLockTimeoutKey = sDto.autoLockTimeoutKey,
            screenshotBlockingEnabled = sDto.screenshotBlockingEnabled,
            onboardingCompleted = sDto.onboardingCompleted,
        )

        val preview = BackupPreview(
            format = format,
            appVersion = payload.appVersion,
            dataSchemaVersion = payload.dataSchemaVersion,
            exportedAtUtc = payload.exportedAtUtc,
            salaryCount = salaries.size,
            categoryCount = categories.size,
            expenseCount = expenses.size,
        )
        return BackupDecodeResult.Success(
            ValidatedBackup(
                preview = preview,
                salaries = salaries,
                categories = categories,
                expenses = expenses,
                portableSettings = settings,
            ),
        )
    }

    private fun failInvalidData(message: String): BackupDecodeResult.Failure =
        BackupDecodeResult.Failure(BackupErrorCode.INVALID_DATA, message)

    private inline fun <reified T : Enum<T>> enumOrNull(value: String): T? =
        enumValues<T>().firstOrNull { it.name == value }
}
