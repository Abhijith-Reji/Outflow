package io.github.abhijithreji.outflow.data.local

import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.EntryKind
import io.github.abhijithreji.outflow.domain.model.FontScaleOption
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import io.github.abhijithreji.outflow.domain.model.PortableSettings
import io.github.abhijithreji.outflow.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class EntityMappersTest {
    @Test
    fun expenseMappingDerivesMonthKeyFromDate() {
        val entity = ExpenseEntity(
            id = 42L,
            amountPaise = 125050L,
            title = "Groceries",
            categoryId = 1L,
            kind = EntryKind.STANDARD.name,
            paymentMethod = PaymentMethod.UPI.name,
            dateIso = "2026-12-25",
            // Intentionally stale monthKey — mapper must derive from dateIso
            monthKey = "2026-01",
            note = "Weekly basket",
            createdAtEpochMs = 100L,
            updatedAtEpochMs = 200L,
        )
        val domain = entity.toDomain()
        assertEquals(LocalDate.of(2026, 12, 25), domain.date)
        assertEquals(MonthKey(2026, 12), domain.monthKey)
        assertEquals("2026-12", domain.toEntity().monthKey)
    }

    @Test
    fun categoryMappingRoundTripsMalayalamAndCap() {
        val entity = CategoryEntity(
            id = 7L,
            name = "Groceries",
            type = CategoryType.EXPENSE.name,
            malayalamLabel = "പലചരക്ക്",
            iconKey = "shopping_basket",
            colorHex = 0xFFF5BE62,
            capPaise = 700000L,
            sortOrder = 0,
            isArchived = false,
        )
        assertEquals(entity, entity.toDomain().toEntity())
    }

    @Test
    fun settingsMappingHandlesUnknownEnumSafely() {
        val entity = PortableSettingsEntity(
            themeMode = "FUTURE_MODE",
            fontScale = "UNKNOWN",
            showMalayalamLabels = true,
            remindersEnabled = false,
            reminderLeadDays = 2,
            autoLockTimeoutKey = "ONE_MINUTE",
            screenshotBlockingEnabled = true,
            onboardingCompleted = true,
        )
        val domain = entity.toDomain()
        assertEquals(ThemeMode.DARK, domain.themeMode)
        assertEquals(FontScaleOption.DEFAULT, domain.fontScale)
        assertEquals(true, domain.showMalayalamLabels)
        assertEquals(PortableSettings().screenshotBlockingEnabled, domain.screenshotBlockingEnabled)
    }

    @Test
    fun blankNoteAndMalayalamBecomeNull() {
        val entity = CategoryEntity(
            id = 1L,
            name = "Misc",
            type = CategoryType.EXPENSE.name,
            malayalamLabel = "   ",
            iconKey = "category",
            colorHex = 0L,
            capPaise = null,
            sortOrder = 0,
            isArchived = false,
        )
        assertNull(entity.copy(malayalamLabel = null).toDomain().malayalamLabel)
        assertNull(entity.toDomain().copy(malayalamLabel = "   ").toEntity().malayalamLabel)
    }
}
