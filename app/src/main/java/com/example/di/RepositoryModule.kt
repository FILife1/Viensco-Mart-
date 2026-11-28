package com.example.di

import com.example.data.repository.AccountingRepository
import com.example.data.repository.AccountingRepositoryImpl
import com.example.data.repository.AuditRepository
import com.example.data.repository.AuditRepositoryImpl
import com.example.data.repository.AuthRepository
import com.example.data.repository.AuthRepositoryImpl
import com.example.data.repository.InventoryRepository
import com.example.data.repository.InventoryRepositoryImpl
import com.example.data.repository.PosRepository
import com.example.data.repository.PosRepositoryImpl
import com.example.data.repository.SettingsRepository
import com.example.data.repository.SettingsRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindInventoryRepository(impl: InventoryRepositoryImpl): InventoryRepository

    @Binds
    @Singleton
    abstract fun bindPosRepository(impl: PosRepositoryImpl): PosRepository

    @Binds
    @Singleton
    abstract fun bindAccountingRepository(impl: AccountingRepositoryImpl): AccountingRepository

    @Binds
    @Singleton
    abstract fun bindAuditRepository(impl: AuditRepositoryImpl): AuditRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository
}
