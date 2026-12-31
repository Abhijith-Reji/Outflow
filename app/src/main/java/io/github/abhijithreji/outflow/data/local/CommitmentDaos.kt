package io.github.abhijithreji.outflow.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CommitmentTemplateDao {
    @Query("SELECT * FROM templates ORDER BY status ASC, title ASC, id ASC")
    fun observeAll(): Flow<List<CommitmentTemplateEntity>>

    @Query("SELECT * FROM templates ORDER BY id ASC")
    suspend fun getAll(): List<CommitmentTemplateEntity>

    @Query("SELECT * FROM templates WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CommitmentTemplateEntity?

    @Query("SELECT COUNT(*) FROM templates WHERE category_id = :categoryId")
    suspend fun countByCategory(categoryId: Long): Int

    @Query("SELECT DISTINCT category_id FROM templates")
    suspend fun getReferencedCategoryIds(): List<Long>

    @Insert
    suspend fun insert(entity: CommitmentTemplateEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllExact(entities: List<CommitmentTemplateEntity>)

    @Update
    suspend fun update(entity: CommitmentTemplateEntity)

    @Query("DELETE FROM templates WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM templates")
    suspend fun deleteAll()
}

@Dao
interface ScheduledPaymentDao {
    @Query("SELECT * FROM payments ORDER BY due_date_iso ASC, id ASC")
    fun observeAll(): Flow<List<ScheduledPaymentEntity>>

    @Query("SELECT * FROM payments WHERE template_id = :templateId ORDER BY due_date_iso ASC, id ASC")
    fun observeByTemplate(templateId: Long): Flow<List<ScheduledPaymentEntity>>

    @Query("SELECT * FROM payments ORDER BY id ASC")
    suspend fun getAll(): List<ScheduledPaymentEntity>

    @Query("SELECT * FROM payments WHERE template_id = :templateId ORDER BY due_date_iso ASC, id ASC")
    suspend fun getByTemplate(templateId: Long): List<ScheduledPaymentEntity>

    @Query("SELECT * FROM payments WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScheduledPaymentEntity?

    @Query("SELECT * FROM payments WHERE expense_id = :expenseId LIMIT 1")
    suspend fun getByExpenseId(expenseId: Long): ScheduledPaymentEntity?

    @Query("SELECT COUNT(*) FROM payments WHERE template_id = :templateId AND status = 'PAID'")
    suspend fun countPaidByTemplate(templateId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: ScheduledPaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllExact(entities: List<ScheduledPaymentEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExact(entity: ScheduledPaymentEntity): Long

    @Update
    suspend fun update(entity: ScheduledPaymentEntity)

    @Query("DELETE FROM payments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM payments WHERE template_id = :templateId AND id IN (:ids)")
    suspend fun deleteByIds(templateId: Long, ids: List<Long>)

    @Query("DELETE FROM payments WHERE template_id = :templateId")
    suspend fun deleteByTemplate(templateId: Long)

    @Query("DELETE FROM payments")
    suspend fun deleteAll()
}
