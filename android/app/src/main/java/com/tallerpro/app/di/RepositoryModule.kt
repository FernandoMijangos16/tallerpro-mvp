package com.tallerpro.app.di

import com.tallerpro.app.data.repository.*
import com.tallerpro.app.domain.repository.*
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Une cada interfaz del dominio con su implementación de data. */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds @Singleton abstract fun session(impl: SessionRepositoryImpl): SessionRepository
    @Binds @Singleton abstract fun auth(impl: AuthRepositoryImpl): AuthRepository
    @Binds @Singleton abstract fun devices(impl: DeviceRepositoryImpl): DeviceRepository
    @Binds @Singleton abstract fun contact(impl: ContactRepositoryImpl): ContactRepository
    @Binds @Singleton abstract fun tools(impl: ToolRepositoryImpl): ToolRepository
    @Binds @Singleton abstract fun loans(impl: LoanRepositoryImpl): LoanRepository
    @Binds @Singleton abstract fun projects(impl: ProjectRepositoryImpl): ProjectRepository
    @Binds @Singleton abstract fun materials(impl: MaterialRepositoryImpl): MaterialRepository
    @Binds @Singleton abstract fun requests(impl: RequestRepositoryImpl): RequestRepository
    @Binds @Singleton abstract fun network(impl: NetworkMonitorImpl): NetworkMonitor
}

/** Hardware: también detrás de interfaces del dominio. */
@Module
@InstallIn(SingletonComponent::class)
abstract class HardwareModule {
    @Binds @Singleton abstract fun camera(impl: CameraRepositoryImpl): CameraRepository
    @Binds @Singleton abstract fun location(impl: LocationRepositoryImpl): LocationRepository
    @Binds @Singleton abstract fun speech(impl: SpeechRepositoryImpl): SpeechRepository
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ValidationModule {
    @Binds abstract fun email(impl: com.tallerpro.app.presentation.auth.AndroidEmailValidator): com.tallerpro.app.presentation.auth.EmailValidator
}
