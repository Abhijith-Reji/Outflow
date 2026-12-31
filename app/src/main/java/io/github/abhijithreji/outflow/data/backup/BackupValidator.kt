package io.github.abhijithreji.outflow.data.backup

import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.EntryKind
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.FontScaleOption
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.PortableSettings
import io.github.abhijithreji.outflow.domain.model.RecurrenceCadence
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.model.TemplateStatus
import io.github.abhijithreji.outflow.domain.model.ThemeMode
import java.time.Instant

/**
 * Validates versioned backup payloads (bounds, enums, money, dates, and relational links)
 * before a restore preview is shown or any database write occurs (PRD §6 & §8).
 * Migrates schema v1 payloads in memory to schema v2.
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
        if (payload.dataSchemaVersion !in BackupConstants.MIN_DATA_SCHEMA_VERSION..BackupConstants.CURRENT_DATA_SCHEMA_VERSION) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.UNSUPPORTED_VERSION,
                "Unsupported backup data schema version (${payload.dataSchemaVersion}). Update Outflow to restore it.",
            )
        }
        if (payload.appVersion.isBlank()) {
            return failInvalidData("Backup app version metadata is missing.")
        }
        if (runCatching { Instant.parse(payload.exportedAtUtc) }.isFailure) {
            return failInvalidData("Backup timestamp is invalid.")
        }

        val records = payload.records
        if (payload.dataSchemaVersion == 1 && (records.templates.isNotEmpty() || records.payments.isNotEmpty())) {
            return failInvalidData("Schema v1 backup cannot contain commitment template or payment records.")
        }
        if (records.monthlySalaries.size > BackupConstants.MAX_SALARIES ||
            records.categories.size > BackupConstants.MAX_CATEGORIES ||
            records.templates.size > BackupConstants.MAX_TEMPLATES ||
            records.expenses.size > BackupConstants.MAX_EXPENSES ||
            records.payments.size > BackupConstants.MAX_PAYMENTS
        ) {
            return BackupDecodeResult.Failure(
                BackupErrorCode.PAYLOAD_TOO_LARGE,
                "Backup record counts exceed supported limits.",
            )
        }

        // 1. Validate monthly salaries
        val seenMonths = HashSet<String>(records.monthlySalaries.size)
        val salaries = ArrayList<MonthlySalary>(records.monthlySalaries.size)
        for (dto in records.monthlySalaries) {
            val monthKey = runCatching { MonthKey.parse(dto.monthKey) }.getOrNull()
                ?: return failInvalidData("Invalid salary month key: '${dto.monthKey}'.")
            if (!seenMonths.add(monthKey.value)) {
                return failInvalidData("Duplicate salary entry for month ${monthKey.value}.")
            }
            if (dto.amountPaise < 0L) return failInvalidData("Salary cannot be negative for ${monthKey.value}.")
            if (dto.updatedAtEpochMs < 0L) return failInvalidData("Invalid salary timestamp for ${monthKey.value}.")
            salaries.add(MonthlySalary(monthKey, dto.amountPaise, dto.updatedAtEpochMs))
        }

        // 2. Validate categories
        val categoryIds = HashSet<Long>(records.categories.size)
        val categoriesById = HashMap<Long, Category>(records.categories.size)
        val categories = ArrayList<Category>(records.categories.size)
        for (dto in records.categories) {
            if (dto.id <= 0L) return failInvalidData("Category ID must be positive.")
            if (!categoryIds.add(dto.id)) return failInvalidData("Duplicate category ID ${dto.id}.")
            val trimmedName = dto.name.trim()
            if (trimmedName.isEmpty()) return failInvalidData("Category ${dto.id} has a blank name.")
            val type = enumOrNull<CategoryType>(dto.type)
                ?: return failInvalidData("Invalid category type '${dto.type}' on category ${dto.id}.")
            if (dto.iconKey.isBlank()) return failInvalidData("Category ${dto.id} is missing an icon key.")
            if (dto.capPaise != null && dto.capPaise <= 0L) {
                return failInvalidData("Category cap must be positive on category ${dto.id}.")
            }
            val cat = Category(
                id = dto.id,
                name = trimmedName,
                type = type,
                malayalamLabel = dto.malayalamLabel?.trim()?.takeIf { it.isNotEmpty() },
                iconKey = dto.iconKey,
                colorHex = dto.colorHex,
                capPaise = dto.capPaise,
                sortOrder = dto.sortOrder,
                isArchived = dto.isArchived,
            )
            categories.add(cat)
            categoriesById[cat.id] = cat
        }

        // 3. Validate commitment templates
        val templatesById = HashMap<Long, CommitmentTemplate>(records.templates.size)
        val templates = ArrayList<CommitmentTemplate>(records.templates.size)
        for (dto in records.templates) {
            if (dto.id <= 0L) return failInvalidData("Template ID must be positive.")
            if (dto.id in templatesById) return failInvalidData("Duplicate template ID ${dto.id}.")
            val type = enumOrNull<CommitmentType>(dto.type)
                ?: return failInvalidData("Invalid commitment type '${dto.type}' on template ${dto.id}.")
            val trimmedTitle = dto.title.trim()
            if (trimmedTitle.isEmpty()) return failInvalidData("Template ${dto.id} has a blank title.")
            val category = categoriesById[dto.categoryId]
                ?: return BackupDecodeResult.Failure(
                    BackupErrorCode.INVALID_LINK,
                    "Template ${dto.id} references missing category ${dto.categoryId}.",
                )
            val catOk = when (type) {
                CommitmentType.LOAN_EMI, CommitmentType.GOLD_LOAN, CommitmentType.CREDIT_CARD ->
                    category.type == CategoryType.COMMITMENT
                CommitmentType.RD -> category.type == CategoryType.SAVINGS
                CommitmentType.CUSTOM -> category.type == CategoryType.COMMITMENT || category.type == CategoryType.SAVINGS
            }
            if (!catOk) {
                return BackupDecodeResult.Failure(
                    BackupErrorCode.INVALID_LINK,
                    "Template ${dto.id} category type (${category.type.name}) does not match ${type.name}.",
                )
            }
            val cadence = enumOrNull<RecurrenceCadence>(dto.cadence)
                ?: return failInvalidData("Invalid cadence '${dto.cadence}' on template ${dto.id}.")
            val status = enumOrNull<TemplateStatus>(dto.status)
                ?: return failInvalidData("Invalid status '${dto.status}' on template ${dto.id}.")
            if (cadence == RecurrenceCadence.CUSTOM_DAYS && (dto.intervalDays == null || dto.intervalDays <= 0)) {
                return failInvalidData("Template ${dto.id} requires positive interval_days.")
            }
            if (dto.nominalDueDay != null && dto.nominalDueDay !in 1..31) {
                return failInvalidData("Template ${dto.id} nominal_due_day out of range.")
            }
            if (dto.amountPaise < 0L) return failInvalidData("Template ${dto.id} amount cannot be negative.")
            if (dto.priorPaidCount < 0) return failInvalidData("Template ${dto.id} prior_paid_count cannot be negative.")
            if (dto.tenureMonths != null && (dto.tenureMonths <= 0 || dto.priorPaidCount > dto.tenureMonths)) {
                return failInvalidData("Template ${dto.id} tenure/prior_paid_count invariant violated.")
            }
            val firstDate = runCatching { MonthKey.parseIsoDate(dto.firstTrackedDateIso) }.getOrNull()
                ?: return failInvalidData("Invalid first_tracked_date_iso on template ${dto.id}.")
            val anchorDate = runCatching { MonthKey.parseIsoDate(dto.scheduleAnchorDateIso) }.getOrNull()
                ?: return failInvalidData("Invalid schedule_anchor_date_iso on template ${dto.id}.")
            val boundaryDate = dto.generationBoundaryDateIso?.let {
                runCatching { MonthKey.parseIsoDate(it) }.getOrNull()
                    ?: return failInvalidData("Invalid generation_boundary_date_iso on template ${dto.id}.")
            }
            val firstStmtMonth = dto.firstStatementMonth?.let {
                runCatching { MonthKey.parse(it) }.getOrNull()
                    ?: return failInvalidData("Invalid first_statement_month on template ${dto.id}.")
            }
            val maturityDate = dto.maturityDateIso?.let {
                runCatching { MonthKey.parseIsoDate(it) }.getOrNull()
                    ?: return failInvalidData("Invalid maturity_date_iso on template ${dto.id}.")
            }
            if (type == CommitmentType.GOLD_LOAN && (dto.originalPrincipalPaise == null || dto.originalPrincipalPaise <= 0L)) {
                return failInvalidData("Gold loan template ${dto.id} requires positive original_principal_paise.")
            }
            val template = CommitmentTemplate(
                id = dto.id,
                type = type,
                title = trimmedTitle,
                categoryId = dto.categoryId,
                institution = dto.institution?.trim()?.takeIf { it.isNotEmpty() },
                firstTrackedDate = firstDate,
                firstStatementMonth = firstStmtMonth,
                scheduleAnchorDate = anchorDate,
                generationBoundaryDate = boundaryDate,
                cadence = cadence,
                intervalDays = dto.intervalDays,
                nominalDueDay = dto.nominalDueDay,
                nominalStatementDay = dto.nominalStatementDay,
                amountPaise = dto.amountPaise,
                originalPrincipalPaise = dto.originalPrincipalPaise,
                annualRateBps = dto.annualRateBps,
                tenureMonths = dto.tenureMonths,
                priorPaidCount = dto.priorPaidCount,
                openingPrincipalOverridePaise = dto.openingPrincipalOverridePaise,
                priorPrincipalPaidPaise = dto.priorPrincipalPaidPaise,
                priorInterestPaidPaise = dto.priorInterestPaidPaise,
                maturityDate = maturityDate,
                renewalCount = dto.renewalCount,
                status = status,
                createdAtEpochMs = dto.createdAtEpochMs,
                updatedAtEpochMs = dto.updatedAtEpochMs,
            )
            templates.add(template)
            templatesById[template.id] = template
        }

        // 4. Validate ledger entries & FK references
        val expenseIds = HashSet<Long>(records.expenses.size)
        val seenOpeningCards = HashSet<Long>()
        val expenses = ArrayList<ExpenseEntry>(records.expenses.size)
        for (dto in records.expenses) {
            if (dto.id <= 0L) return failInvalidData("Ledger entry ID must be positive.")
            if (!expenseIds.add(dto.id)) return failInvalidData("Duplicate ledger entry ID ${dto.id}.")
            if (dto.amountPaise <= 0L) return failInvalidData("Ledger entry ${dto.id} amount must be positive.")
            val trimmedTitle = dto.title.trim()
            if (trimmedTitle.isEmpty()) return failInvalidData("Ledger entry ${dto.id} has a blank title.")
            if (dto.categoryId !in categoryIds) {
                return BackupDecodeResult.Failure(
                    BackupErrorCode.INVALID_LINK,
                    "Ledger entry ${dto.id} references missing category ${dto.categoryId}.",
                )
            }
            if (dto.openingCardTemplateId != null) {
                val card = templatesById[dto.openingCardTemplateId]
                if (card == null || card.type != CommitmentType.CREDIT_CARD) {
                    return BackupDecodeResult.Failure(
                        BackupErrorCode.INVALID_LINK,
                        "Ledger entry ${dto.id} opening_card_template_id must reference a CREDIT_CARD template.",
                    )
                }
                if (!seenOpeningCards.add(dto.openingCardTemplateId)) {
                    return BackupDecodeResult.Failure(
                        BackupErrorCode.INVALID_LINK,
                        "Duplicate opening balance entry for card template ${dto.openingCardTemplateId}.",
                    )
                }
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
                    openingCardTemplateId = dto.openingCardTemplateId,
                ),
            )
        }

        // 5. Validate scheduled payments & link invariants (including gold parent-link checks per PRD §8)
        val paymentsById = HashMap<Long, ScheduledPayment>(records.payments.size)
        val seenOccurrenceKeys = HashSet<Pair<Long, String>>()
        val seenLinkedExpenses = HashSet<Long>()
        val payments = ArrayList<ScheduledPayment>(records.payments.size)
        for (dto in records.payments) {
            if (dto.id <= 0L) return failInvalidData("Payment ID must be positive.")
            if (dto.id in paymentsById) return failInvalidData("Duplicate payment ID ${dto.id}.")
            if (dto.templateId !in templatesById) {
                return BackupDecodeResult.Failure(
                    BackupErrorCode.INVALID_LINK,
                    "Payment ${dto.id} references missing template ${dto.templateId}.",
                )
            }
            if (dto.occurrenceKey.isBlank()) return failInvalidData("Payment ${dto.id} has blank occurrence_key.")
            if (!seenOccurrenceKeys.add(dto.templateId to dto.occurrenceKey)) {
                return failInvalidData("Duplicate occurrence_key '${dto.occurrenceKey}' on template ${dto.templateId}.")
            }
            val status = enumOrNull<PaymentStatus>(dto.status)
                ?: return failInvalidData("Invalid status '${dto.status}' on payment ${dto.id}.")
            val dueDate = runCatching { MonthKey.parseIsoDate(dto.dueDateIso) }.getOrNull()
                ?: return failInvalidData("Invalid due_date_iso on payment ${dto.id}.")
            val paidDate = dto.paidDateIso?.let {
                runCatching { MonthKey.parseIsoDate(it) }.getOrNull()
                    ?: return failInvalidData("Invalid paid_date_iso on payment ${dto.id}.")
            }
            val cardStmtMonth = dto.cardStatementMonth?.let {
                runCatching { MonthKey.parse(it) }.getOrNull()
                    ?: return failInvalidData("Invalid card_statement_month on payment ${dto.id}.")
            }
            if (dto.amountPaise != null && dto.amountPaise < 0L) {
                return failInvalidData("Payment ${dto.id} amount cannot be negative.")
            }
            if (dto.expenseId != null) {
                if (dto.expenseId !in expenseIds) {
                    return BackupDecodeResult.Failure(
                        BackupErrorCode.INVALID_LINK,
                        "Payment ${dto.id} references missing ledger entry ${dto.expenseId}.",
                    )
                }
                if (!seenLinkedExpenses.add(dto.expenseId)) {
                    return BackupDecodeResult.Failure(
                        BackupErrorCode.INVALID_LINK,
                        "Multiple payments reference ledger entry ${dto.expenseId}.",
                    )
                }
            }
            val payment = ScheduledPayment(
                id = dto.id,
                templateId = dto.templateId,
                occurrenceKey = dto.occurrenceKey,
                installmentNumber = dto.installmentNumber,
                cardStatementMonth = cardStmtMonth,
                dueDate = dueDate,
                paidDate = paidDate,
                amountPaise = dto.amountPaise,
                principalPaise = dto.principalPaise,
                interestPaise = dto.interestPaise,
                isEstimated = dto.isEstimated,
                isOverridden = dto.isOverridden,
                status = status,
                expenseId = dto.expenseId,
                parentInterestPaymentId = dto.parentInterestPaymentId,
                createdAtEpochMs = dto.createdAtEpochMs,
                updatedAtEpochMs = dto.updatedAtEpochMs,
            )
            payments.add(payment)
            paymentsById[payment.id] = payment
        }

        // Second pass: resolve gold part-payment parent links even if listed before their parent (PRD §6 & §8).
        for (payment in payments) {
            val parentId = payment.parentInterestPaymentId ?: continue
            val childTemplate = templatesById[payment.templateId]!!
            if (childTemplate.type != CommitmentType.GOLD_LOAN) {
                return BackupDecodeResult.Failure(
                    BackupErrorCode.INVALID_LINK,
                    "Payment ${payment.id} has parent_interest_payment_id but is not on a GOLD_LOAN template.",
                )
            }
            val parent = paymentsById[parentId]
                ?: return BackupDecodeResult.Failure(
                    BackupErrorCode.INVALID_LINK,
                    "Gold part-payment ${payment.id} references missing parent $parentId.",
                )
            if (parent.id == payment.id) {
                return BackupDecodeResult.Failure(
                    BackupErrorCode.INVALID_LINK,
                    "Gold part-payment ${payment.id} cannot reference itself as parent.",
                )
            }
            if (parent.templateId != payment.templateId) {
                return BackupDecodeResult.Failure(
                    BackupErrorCode.INVALID_LINK,
                    "Gold part-payment ${payment.id} parent must belong to the same template.",
                )
            }
            if (parent.parentInterestPaymentId != null || !parent.occurrenceKey.startsWith("sched_")) {
                return BackupDecodeResult.Failure(
                    BackupErrorCode.INVALID_LINK,
                    "Gold part-payment ${payment.id} parent must be a scheduled interest due.",
                )
            }
        }

        // 6. Validate portable settings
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
            templateCount = templates.size,
            paymentCount = payments.size,
        )
        return BackupDecodeResult.Success(
            ValidatedBackup(
                preview = preview,
                salaries = salaries,
                categories = categories,
                templates = templates,
                expenses = expenses,
                payments = payments,
                portableSettings = settings,
            ),
        )
    }

    private fun failInvalidData(message: String): BackupDecodeResult.Failure =
        BackupDecodeResult.Failure(BackupErrorCode.INVALID_DATA, message)

    private inline fun <reified T : Enum<T>> enumOrNull(value: String): T? =
        enumValues<T>().firstOrNull { it.name == value }
}
