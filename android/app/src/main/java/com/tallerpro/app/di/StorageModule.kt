package com.tallerpro.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.tallerpro.app.data.local.db.MaterialDao
import com.tallerpro.app.data.local.db.TallerDatabase
import com.tallerpro.app.data.local.db.ToolDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object StorageModule {

    @Provides @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("session") }

    @Provides @Singleton
    fun provideDatabase(@ApplicationContext context: Context): TallerDatabase =
        Room.databaseBuilder(context, TallerDatabase::class.java, "tallerpro.db")
            .fallbackToDestructiveMigration(dropAllTables = true) // es caché: se puede reconstruir desde la API
            .build()

    @Provides fun provideToolDao(db: TallerDatabase): ToolDao = db.toolDao()
    @Provides fun provideMaterialDao(db: TallerDatabase): MaterialDao = db.materialDao()

    /** Reloj inyectable: en pruebas se usa uno fijo. */
    @Provides @Singleton fun provideClock(): Clock = Clock.systemDefaultZone()
}
