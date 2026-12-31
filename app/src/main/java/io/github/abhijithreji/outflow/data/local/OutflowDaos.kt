package io.github.abhijithreji.outflow.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MonthlySalaryDao {
    @Query("SELECT * FROM monthly_salaries ORDER BY month_key ASC")
    fun observeAll(): Flow<List<MonthlySalaryEntity>>

    @Query("SELECT * FROM monthly_salaries ORDER BY month_key ASC")
    suspend fun getAll(): List<MonthlySalaryEntity>

    @Query("SELECT * FROM monthly_salaries WHERE month_key = :monthKey LIMIT 1")
    suspend fun getByMonth(monthKey: String): MonthlySalaryEntity?

    @Query("SELECT * FROM monthly_salaries WHERE month_key < :monthKey ORDER BY month_key DESC LIMIT 1")
    suspend fun getLatestBefore(monthKey: String): MonthlySalaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MonthlySalaryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(entity: MonthlySalaryEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllExact(entities: List<MonthlySalaryEntity>)

    @Query("DELETE FROM monthly_salaries")
    suspend fun deleteAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY type ASC, sort_order ASC, name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY type ASC, sort_order ASC, name ASC")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE is_archived = 0 ORDER BY type ASC, sort_order ASC, name ASC")
    fun observeActive(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CategoryEntity?

    @Query(
        "SELECT COUNT(*) FROM categories WHERE type = :type AND is_archived = 0 AND LOWER(TRIM(name)) = LOWER(TRIM(:name)) AND (:excludeId IS NULL OR id != :excludeId)",
    )
    suspend fun countActiveByName(type: String, name: String, excludeId: Long?): Int

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM categories WHERE type = :type")
    suspend fun nextSortOrder(type: String): Int

    @Insert
    suspend fun insert(entity: CategoryEntity): Long

    @Update
    suspend fun update(entity: CategoryEntity)

    @Query("UPDATE categories SET is_archived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("UPDATE categories SET sort_order = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllExact(entities: List<CategoryEntity>)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE month_key = :monthKey ORDER BY date_iso DESC, created_at_epoch_ms DESC, id DESC")
    fun observeByMonth(monthKey: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY date_iso DESC, created_at_epoch_ms DESC, id DESC")
    fun observeAll(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY id ASC")
    suspend fun getAll(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ExpenseEntity?

    @Query("SELECT * FROM expenses WHERE opening_card_template_id = :templateId LIMIT 1")
    suspend fun getByOpeningCardTemplateId(templateId: Long): ExpenseEntity?

    @Query("SELECT COUNT(*) FROM expenses WHERE category_id = :categoryId")
    suspend fun countByCategory(categoryId: Long): Int

    @Query("SELECT DISTINCT category_id FROM expenses")
    suspend fun getReferencedCategoryIds(): List<Long>

    @Insert
    suspend fun insert(entity: ExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExact(entity: ExpenseEntity): Long

    @Update
    suspend fun update(entity: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllExact(entities: List<ExpenseEntity>)

    @Query("DELETE FROM expenses")
    suspend fun deleteAll()
}

@Dao
interface PortableSettingsDao {
    @Query("SELECT * FROM portable_settings WHERE id = 1 LIMIT 1")
    fun observe(): Flow<PortableSettingsEntity?>

    @Query("SELECT * FROM portable_settings WHERE id = 1 LIMIT 1")
    suspend fun get(): PortableSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PortableSettingsEntity)
}
