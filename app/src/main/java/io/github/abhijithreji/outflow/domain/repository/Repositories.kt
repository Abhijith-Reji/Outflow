package io.github.abhijithreji.outflow.domain.repository

import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import io.github.abhijithreji.outflow.domain.model.PortableSettings
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface SalaryRepository {
    fun observeAll(): Flow<List<MonthlySalary>>
    suspend fun ensureInitialized(month: MonthKey): Long?
    suspend fun setSalary(month: MonthKey, amountPaise: Long)
}

sealed interface CategoryWriteResult {
    data class Success(val id: Long, val duplicateActiveNameWarning: Boolean = false) : CategoryWriteResult
    data class Error(val message: String) : CategoryWriteResult
}

interface CategoryRepository {
    fun observeAll(): Flow<List<Category>>
    fun observeActive(): Flow<List<Category>>
    suspend fun getReferencedCategoryIds(): Set<Long>
    suspend fun isReferenced(categoryId: Long): Boolean
    suspend fun hasDuplicateActiveName(type: CategoryType, name: String, excludeId: Long? = null): Boolean
    suspend fun save(
        id: Long?,
        name: String,
        type: CategoryType,
        malayalamLabel: String?,
        iconKey: String,
        colorHex: Long,
        capPaise: Long?,
    ): CategoryWriteResult
    suspend fun setArchived(categoryId: Long, archived: Boolean)
    suspend fun swapOrder(firstId: Long, secondId: Long)
    suspend fun deleteUnused(categoryId: Long): CategoryWriteResult
}

sealed interface ExpenseWriteResult {
    data class Success(val entry: ExpenseEntry) : ExpenseWriteResult
    data class Error(val message: String) : ExpenseWriteResult
}

interface ExpenseRepository {
    fun observeByMonth(month: MonthKey): Flow<List<ExpenseEntry>>
    fun observeAll(): Flow<List<ExpenseEntry>>
    suspend fun getById(id: Long): ExpenseEntry?
    suspend fun createStandard(
        amountPaise: Long,
        title: String,
        categoryId: Long,
        paymentMethod: PaymentMethod,
        date: LocalDate,
        note: String?,
    ): ExpenseWriteResult
    suspend fun updateStandard(
        id: Long,
        amountPaise: Long,
        title: String,
        categoryId: Long,
        paymentMethod: PaymentMethod,
        date: LocalDate,
        note: String?,
    ): ExpenseWriteResult
    suspend fun deleteById(id: Long): ExpenseEntry?
    suspend fun restoreExact(entry: ExpenseEntry): ExpenseWriteResult
}

interface SettingsRepository {
    fun observe(): Flow<PortableSettings>
    suspend fun get(): PortableSettings
    suspend fun update(transform: (PortableSettings) -> PortableSettings)
}
