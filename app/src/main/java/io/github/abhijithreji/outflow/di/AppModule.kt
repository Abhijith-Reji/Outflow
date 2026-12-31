package io.github.abhijithreji.outflow.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.abhijithreji.outflow.core.time.DateProvider
import io.github.abhijithreji.outflow.core.time.SystemDateProvider
import io.github.abhijithreji.outflow.data.repository.CategoryRepositoryImpl
import io.github.abhijithreji.outflow.data.repository.CommitmentRepositoryImpl
import io.github.abhijithreji.outflow.data.repository.ExpenseRepositoryImpl
import io.github.abhijithreji.outflow.data.repository.SalaryRepositoryImpl
import io.github.abhijithreji.outflow.data.repository.SettingsRepositoryImpl
import io.github.abhijithreji.outflow.domain.repository.CategoryRepository
import io.github.abhijithreji.outflow.domain.repository.CommitmentRepository
import io.github.abhijithreji.outflow.domain.repository.ExpenseRepository
import io.github.abhijithreji.outflow.domain.repository.SalaryRepository
import io.github.abhijithreji.outflow.domain.repository.SettingsRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindSalaryRepository(impl: SalaryRepositoryImpl): SalaryRepository

    @Binds
    @Singleton
    abstract fun bindCategoryRepository(impl: CategoryRepositoryImpl): CategoryRepository

    @Binds
    @Singleton
    abstract fun bindExpenseRepository(impl: ExpenseRepositoryImpl): ExpenseRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindCommitmentRepository(impl: CommitmentRepositoryImpl): CommitmentRepository
}

@Module
@InstallIn(SingletonComponent::class)
object TimeModule {
    @Provides
    @Singleton
    fun provideDateProvider(): DateProvider = SystemDateProvider()
}
