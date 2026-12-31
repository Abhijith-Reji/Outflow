package io.github.abhijithreji.outflow.data.repository

import androidx.room.withTransaction
import io.github.abhijithreji.outflow.core.common.OutflowWriteGate
import io.github.abhijithreji.outflow.core.time.MonthKey
import io.github.abhijithreji.outflow.data.local.CategoryEntity
import io.github.abhijithreji.outflow.data.local.ExpenseEntity
import io.github.abhijithreji.outflow.data.local.MonthlySalaryEntity
import io.github.abhijithreji.outflow.data.local.OutflowDatabaseHolder
import io.github.abhijithreji.outflow.data.local.toDomain
import io.github.abhijithreji.outflow.data.local.toEntity
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.model.EntryKind
import io.github.abhijithreji.outflow.domain.model.ExpenseEntry
import io.github.abhijithreji.outflow.domain.model.MonthlySalary
import io.github.abhijithreji.outflow.domain.model.PaymentMethod
import io.github.abhijithreji.outflow.domain.model.PortableSettings
import io.github.abhijithreji.outflow.domain.repository.CategoryRepository
import io.github.abhijithreji.outflow.domain.repository.CategoryWriteResult
import io.github.abhijithreji.outflow.domain.repository.ExpenseRepository
import io.github.abhijithreji.outflow.domain.repository.ExpenseWriteResult
import io.github.abhijithreji.outflow.domain.repository.SalaryRepository
import io.github.abhijithreji.outflow.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SalaryRepositoryImpl @Inject constructor(
    private val holder: OutflowDatabaseHolder,
    private val writeGate: OutflowWriteGate,
) : SalaryRepository {
    override fun observeAll(): Flow<List<MonthlySalary>> =
        holder.requireOpenDatabase().monthlySalaryDao().observeAll().map { rows ->
            rows.map { it.toDomain() }
        }

    override suspend fun ensureInitialized(month: MonthKey): Long? = writeGate.withExclusiveAccess {
        val db = holder.requireOpenDatabase()
        db.withTransaction {
            val dao = db.monthlySalaryDao()
            dao.getByMonth(month.value)?.let { return@withTransaction it.amountPaise }
            val prior = dao.getLatestBefore(month.value) ?: return@withTransaction null
            val inserted = dao.insertIfAbsent(
                MonthlySalaryEntity(
                    monthKey = month.value,
                    amountPaise = prior.amountPaise,
                    updatedAtEpochMs = System.currentTimeMillis(),
                ),
            )
            if (inserted == -1L) dao.getByMonth(month.value)?.amountPaise else prior.amountPaise
        }
    }

    override suspend fun setSalary(month: MonthKey, amountPaise: Long) = writeGate.withExclusiveAccess {
        require(amountPaise >= 0L) { "Salary cannot be negative: $amountPaise" }
        holder.requireOpenDatabase().monthlySalaryDao().upsert(
            MonthlySalaryEntity(
                monthKey = month.value,
                amountPaise = amountPaise,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }
}

@Singleton
class CategoryRepositoryImpl @Inject constructor(
    private val holder: OutflowDatabaseHolder,
    private val writeGate: OutflowWriteGate,
) : CategoryRepository {
    override fun observeAll(): Flow<List<Category>> =
        holder.requireOpenDatabase().categoryDao().observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeActive(): Flow<List<Category>> =
        holder.requireOpenDatabase().categoryDao().observeActive().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getReferencedCategoryIds(): Set<Long> {
        val db = holder.requireOpenDatabase()
        return db.expenseDao().getReferencedCategoryIds().toSet() +
            db.commitmentTemplateDao().getReferencedCategoryIds().toSet()
    }

    override suspend fun isReferenced(categoryId: Long): Boolean {
        val db = holder.requireOpenDatabase()
        return db.expenseDao().countByCategory(categoryId) > 0 ||
            db.commitmentTemplateDao().countByCategory(categoryId) > 0
    }

    override suspend fun hasDuplicateActiveName(
        type: CategoryType,
        name: String,
        excludeId: Long?,
    ): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        return holder.requireOpenDatabase().categoryDao()
            .countActiveByName(type.name, trimmed, excludeId) > 0
    }

    override suspend fun save(
        id: Long?,
        name: String,
        type: CategoryType,
        malayalamLabel: String?,
        iconKey: String,
        colorHex: Long,
        capPaise: Long?,
    ): CategoryWriteResult {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return CategoryWriteResult.Error("Category name cannot be blank.")
        if (capPaise != null && capPaise <= 0L) {
            return CategoryWriteResult.Error("Monthly cap must be greater than ₹0.")
        }

        return writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val catDao = db.categoryDao()
                val duplicate = catDao.countActiveByName(type.name, trimmedName, id) > 0
                val cleanMalayalam = malayalamLabel?.trim()?.takeIf { it.isNotEmpty() }

                if (id == null) {
                    val nextOrder = catDao.nextSortOrder(type.name)
                    val newId = catDao.insert(
                        CategoryEntity(
                            name = trimmedName,
                            type = type.name,
                            malayalamLabel = cleanMalayalam,
                            iconKey = iconKey,
                            colorHex = colorHex,
                            capPaise = capPaise,
                            sortOrder = nextOrder,
                            isArchived = false,
                        ),
                    )
                    CategoryWriteResult.Success(newId, duplicateActiveNameWarning = duplicate)
                } else {
                    val existing = catDao.getById(id)
                        ?: return@withTransaction CategoryWriteResult.Error("Category not found.")
                    val referenced = db.expenseDao().countByCategory(id) > 0 ||
                        db.commitmentTemplateDao().countByCategory(id) > 0
                    if (referenced && existing.type != type.name) {
                        return@withTransaction CategoryWriteResult.Error(
                            "Cannot change category type once referenced by ledger entries or commitments.",
                        )
                    }
                    catDao.update(
                        existing.copy(
                            name = trimmedName,
                            type = type.name,
                            malayalamLabel = cleanMalayalam,
                            iconKey = iconKey,
                            colorHex = colorHex,
                            capPaise = capPaise,
                        ),
                    )
                    CategoryWriteResult.Success(id, duplicateActiveNameWarning = duplicate)
                }
            }
        }
    }

    override suspend fun setArchived(categoryId: Long, archived: Boolean) = writeGate.withExclusiveAccess {
        holder.requireOpenDatabase().categoryDao().setArchived(categoryId, archived)
    }

    override suspend fun swapOrder(firstId: Long, secondId: Long) = writeGate.withExclusiveAccess {
        val db = holder.requireOpenDatabase()
        db.withTransaction {
            val dao = db.categoryDao()
            val first = dao.getById(firstId) ?: return@withTransaction
            val second = dao.getById(secondId) ?: return@withTransaction
            if (first.type != second.type) return@withTransaction
            dao.updateSortOrder(first.id, second.sortOrder)
            dao.updateSortOrder(second.id, first.sortOrder)
        }
    }

    override suspend fun deleteUnused(categoryId: Long): CategoryWriteResult = writeGate.withExclusiveAccess {
        val db = holder.requireOpenDatabase()
        db.withTransaction {
            if (db.expenseDao().countByCategory(categoryId) > 0 ||
                db.commitmentTemplateDao().countByCategory(categoryId) > 0
            ) {
                return@withTransaction CategoryWriteResult.Error(
                    "Referenced categories cannot be deleted. Archive it to preserve history.",
                )
            }
            db.categoryDao().deleteById(categoryId)
            CategoryWriteResult.Success(categoryId)
        }
    }
}

@Singleton
class ExpenseRepositoryImpl @Inject constructor(
    private val holder: OutflowDatabaseHolder,
    private val writeGate: OutflowWriteGate,
) : ExpenseRepository {
    override fun observeByMonth(month: MonthKey): Flow<List<ExpenseEntry>> =
        holder.requireOpenDatabase().expenseDao().observeByMonth(month.value).map { rows ->
            rows.map { it.toDomain() }
        }

    override fun observeAll(): Flow<List<ExpenseEntry>> =
        holder.requireOpenDatabase().expenseDao().observeAll().map { rows ->
            rows.map { it.toDomain() }
        }

    override suspend fun getById(id: Long): ExpenseEntry? =
        holder.requireOpenDatabase().expenseDao().getById(id)?.toDomain()

    override suspend fun createStandard(
        amountPaise: Long,
        title: String,
        categoryId: Long,
        paymentMethod: PaymentMethod,
        date: LocalDate,
        note: String?,
    ): ExpenseWriteResult {
        val trimmedTitle = title.trim()
        if (amountPaise <= 0L) return ExpenseWriteResult.Error("Amount must be greater than ₹0.")
        if (trimmedTitle.isEmpty()) return ExpenseWriteResult.Error("Title cannot be blank.")

        return writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val category = db.categoryDao().getById(categoryId)
                    ?: return@withTransaction ExpenseWriteResult.Error("Selected category not found.")
                if (category.isArchived) {
                    return@withTransaction ExpenseWriteResult.Error("Archived categories cannot be used for new entries.")
                }
                val now = System.currentTimeMillis()
                val entity = ExpenseEntity(
                    amountPaise = amountPaise,
                    title = trimmedTitle,
                    categoryId = categoryId,
                    kind = EntryKind.STANDARD.name,
                    paymentMethod = paymentMethod.name,
                    dateIso = MonthKey.formatIsoDate(date),
                    monthKey = MonthKey.fromDate(date).value,
                    note = note?.trim()?.takeIf { it.isNotEmpty() },
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                )
                val id = db.expenseDao().insert(entity)
                ExpenseWriteResult.Success(entity.copy(id = id).toDomain())
            }
        }
    }

    override suspend fun updateStandard(
        id: Long,
        amountPaise: Long,
        title: String,
        categoryId: Long,
        paymentMethod: PaymentMethod,
        date: LocalDate,
        note: String?,
    ): ExpenseWriteResult {
        val trimmedTitle = title.trim()
        if (amountPaise <= 0L) return ExpenseWriteResult.Error("Amount must be greater than ₹0.")
        if (trimmedTitle.isEmpty()) return ExpenseWriteResult.Error("Title cannot be blank.")

        return writeGate.withExclusiveAccess {
            val db = holder.requireOpenDatabase()
            db.withTransaction {
                val existing = db.expenseDao().getById(id)
                    ?: return@withTransaction ExpenseWriteResult.Error("Entry not found.")
                if (db.scheduledPaymentDao().getByExpenseId(id) != null) {
                    return@withTransaction ExpenseWriteResult.Error("Edit this linked payment from its commitment editor.")
                }
                if (existing.kind != EntryKind.STANDARD.name) {
                    return@withTransaction ExpenseWriteResult.Error("Settlement entries must be edited from their card statement.")
                }
                val category = db.categoryDao().getById(categoryId)
                    ?: return@withTransaction ExpenseWriteResult.Error("Selected category not found.")
                if (category.isArchived && categoryId != existing.categoryId) {
                    return@withTransaction ExpenseWriteResult.Error("Cannot move entry to an archived category.")
                }
                val updated = existing.copy(
                    amountPaise = amountPaise,
                    title = trimmedTitle,
                    categoryId = categoryId,
                    paymentMethod = paymentMethod.name,
                    dateIso = MonthKey.formatIsoDate(date),
                    monthKey = MonthKey.fromDate(date).value,
                    note = note?.trim()?.takeIf { it.isNotEmpty() },
                    updatedAtEpochMs = System.currentTimeMillis(),
                )
                db.expenseDao().update(updated)
                ExpenseWriteResult.Success(updated.toDomain())
            }
        }
    }

    override suspend fun deleteById(id: Long): ExpenseEntry? = writeGate.withExclusiveAccess {
        val db = holder.requireOpenDatabase()
        db.withTransaction {
            if (db.scheduledPaymentDao().getByExpenseId(id) != null) {
                return@withTransaction null
            }
            val existing = db.expenseDao().getById(id) ?: return@withTransaction null
            db.expenseDao().deleteById(id)
            existing.toDomain()
        }
    }

    override suspend fun restoreExact(entry: ExpenseEntry): ExpenseWriteResult = writeGate.withExclusiveAccess {
        val db = holder.requireOpenDatabase()
        try {
            db.withTransaction {
                db.expenseDao().insertExact(entry.toEntity())
                ExpenseWriteResult.Success(entry)
            }
        } catch (t: Throwable) {
            ExpenseWriteResult.Error("Unable to undo delete because the entry conflicts with newer data.")
        }
    }
}

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val holder: OutflowDatabaseHolder,
    private val writeGate: OutflowWriteGate,
) : SettingsRepository {
    override fun observe(): Flow<PortableSettings> =
        holder.requireOpenDatabase().portableSettingsDao().observe().map { entity ->
            entity?.toDomain() ?: PortableSettings()
        }

    override suspend fun get(): PortableSettings =
        holder.requireOpenDatabase().portableSettingsDao().get()?.toDomain() ?: PortableSettings()

    override suspend fun update(transform: (PortableSettings) -> PortableSettings) = writeGate.withExclusiveAccess {
        val db = holder.requireOpenDatabase()
        db.withTransaction {
            val dao = db.portableSettingsDao()
            val current = dao.get()?.toDomain() ?: PortableSettings()
            dao.upsert(transform(current).toEntity())
        }
    }
}
