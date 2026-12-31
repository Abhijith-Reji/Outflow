package io.github.abhijithreji.outflow.data.local

import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.CommitmentTemplate
import io.github.abhijithreji.outflow.domain.model.CommitmentType
import io.github.abhijithreji.outflow.domain.model.PaymentStatus
import io.github.abhijithreji.outflow.domain.model.RecurrenceCadence
import io.github.abhijithreji.outflow.domain.model.ScheduledPayment
import io.github.abhijithreji.outflow.domain.model.TemplateStatus

fun CommitmentTemplateEntity.toDomain(): CommitmentTemplate = CommitmentTemplate(
    id = id,
    type = CommitmentType.valueOf(type),
    title = title,
    categoryId = categoryId,
    institution = institution,
    firstTrackedDate = MonthKey.parseIsoDate(firstTrackedDateIso),
    firstStatementMonth = firstStatementMonth?.let(MonthKey::parse),
    scheduleAnchorDate = MonthKey.parseIsoDate(scheduleAnchorDateIso),
    generationBoundaryDate = generationBoundaryDateIso?.let(MonthKey::parseIsoDate),
    cadence = RecurrenceCadence.valueOf(cadence),
    intervalDays = intervalDays,
    nominalDueDay = nominalDueDay,
    nominalStatementDay = nominalStatementDay,
    amountPaise = amountPaise,
    originalPrincipalPaise = originalPrincipalPaise,
    annualRateBps = annualRateBps,
    tenureMonths = tenureMonths,
    priorPaidCount = priorPaidCount,
    openingPrincipalOverridePaise = openingPrincipalOverridePaise,
    priorPrincipalPaidPaise = priorPrincipalPaidPaise,
    priorInterestPaidPaise = priorInterestPaidPaise,
    maturityDate = maturityDateIso?.let(MonthKey::parseIsoDate),
    renewalCount = renewalCount,
    status = TemplateStatus.valueOf(status),
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
)

fun CommitmentTemplate.toEntity(): CommitmentTemplateEntity = CommitmentTemplateEntity(
    id = id,
    type = type.name,
    title = title.trim(),
    categoryId = categoryId,
    institution = institution?.trim()?.takeIf { it.isNotEmpty() },
    firstTrackedDateIso = MonthKey.formatIsoDate(firstTrackedDate),
    firstStatementMonth = firstStatementMonth?.value,
    scheduleAnchorDateIso = MonthKey.formatIsoDate(scheduleAnchorDate),
    generationBoundaryDateIso = generationBoundaryDate?.let(MonthKey::formatIsoDate),
    cadence = cadence.name,
    intervalDays = intervalDays,
    nominalDueDay = nominalDueDay,
    nominalStatementDay = nominalStatementDay,
    amountPaise = amountPaise,
    originalPrincipalPaise = originalPrincipalPaise,
    annualRateBps = annualRateBps,
    tenureMonths = tenureMonths,
    priorPaidCount = priorPaidCount,
    openingPrincipalOverridePaise = openingPrincipalOverridePaise,
    priorPrincipalPaidPaise = priorPrincipalPaidPaise,
    priorInterestPaidPaise = priorInterestPaidPaise,
    maturityDateIso = maturityDate?.let(MonthKey::formatIsoDate),
    renewalCount = renewalCount,
    status = status.name,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
)

fun ScheduledPaymentEntity.toDomain(): ScheduledPayment = ScheduledPayment(
    id = id,
    templateId = templateId,
    occurrenceKey = occurrenceKey,
    installmentNumber = installmentNumber,
    cardStatementMonth = cardStatementMonth?.let(MonthKey::parse),
    dueDate = MonthKey.parseIsoDate(dueDateIso),
    paidDate = paidDateIso?.let(MonthKey::parseIsoDate),
    amountPaise = amountPaise,
    principalPaise = principalPaise,
    interestPaise = interestPaise,
    isEstimated = isEstimated,
    isOverridden = isOverridden,
    status = PaymentStatus.valueOf(status),
    expenseId = expenseId,
    parentInterestPaymentId = parentInterestPaymentId,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
)

fun ScheduledPayment.toEntity(): ScheduledPaymentEntity = ScheduledPaymentEntity(
    id = id,
    templateId = templateId,
    occurrenceKey = occurrenceKey,
    installmentNumber = installmentNumber,
    cardStatementMonth = cardStatementMonth?.value,
    dueDateIso = MonthKey.formatIsoDate(dueDate),
    paidDateIso = paidDate?.let(MonthKey::formatIsoDate),
    amountPaise = amountPaise,
    principalPaise = principalPaise,
    interestPaise = interestPaise,
    isEstimated = isEstimated,
    isOverridden = isOverridden,
    status = status.name,
    expenseId = expenseId,
    parentInterestPaymentId = parentInterestPaymentId,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
)
